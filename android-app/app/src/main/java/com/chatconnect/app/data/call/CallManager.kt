package com.chatconnect.app.data.call

import android.content.Context
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.chatconnect.app.data.local.LocalCacheManager
import com.chatconnect.app.data.model.CallLogEntry
import com.chatconnect.app.data.model.CallSignalDto
import com.chatconnect.app.data.remote.ChatWebSocketClient
import com.chatconnect.app.data.remote.WsEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import java.time.Instant
import java.util.UUID

enum class CallPhase {
    IDLE,
    OUTGOING,
    INCOMING,
    CONNECTED
}

data class ActiveCallUiState(
    val phase: CallPhase = CallPhase.IDLE,
    val callId: String = "",
    val conversationId: Long = 0L,
    val peerId: Long = 0L,
    val peerName: String = "",
    val callType: String = "AUDIO", // "AUDIO" or "VIDEO"
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val isVideoEnabled: Boolean = true,
    val elapsedSeconds: Long = 0L,
    val statusHint: String = ""
)

class CallManager(
    private val context: Context,
    private val webSocketClient: ChatWebSocketClient,
    private val localCacheManager: LocalCacheManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _callState = MutableStateFlow(ActiveCallUiState())
    val callState: StateFlow<ActiveCallUiState> = _callState.asStateFlow()

    private val _localVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrack: StateFlow<VideoTrack?> = _localVideoTrack.asStateFlow()

    private val _remoteVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val remoteVideoTrack: StateFlow<VideoTrack?> = _remoteVideoTrack.asStateFlow()

    val eglBase: EglBase by lazy { EglBase.create() }

    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null

    private var pendingRemoteOfferSdp: String? = null
    private val pendingIceCandidates = mutableListOf<IceCandidate>()
    private var timerJob: Job? = null
    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var isOutgoingCall = false
    private var callConnectedOnce = false

    init {
        scope.launch {
            webSocketClient.events.collect { event ->
                when (event) {
                    is WsEvent.CallSignal -> handleIncomingSignal(event.eventType, event.signal)
                    is WsEvent.ServerError -> {
                        if (event.code == "PEER_OFFLINE" || event.code == "USER_BLOCKED") {
                            if (_callState.value.phase == CallPhase.OUTGOING) {
                                _callState.value = _callState.value.copy(statusHint = event.message)
                                delay(1200)
                                finishAndLog("MISSED")
                            }
                        }
                    }
                    else -> Unit
                }
            }
        }
    }

    private fun ensureFactory(): PeerConnectionFactory {
        factory?.let { return it }
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context)
                .createInitializationOptions()
        )
        val created = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglBase.eglBaseContext))
            .createPeerConnectionFactory()
        factory = created
        return created
    }

    fun startCall(
        conversationId: Long,
        peerId: Long,
        peerName: String,
        myName: String,
        callType: String
    ) {
        if (_callState.value.phase != CallPhase.IDLE) return
        val callId = UUID.randomUUID().toString()
        isOutgoingCall = true
        callConnectedOnce = false
        pendingRemoteOfferSdp = null
        pendingIceCandidates.clear()

        val isVideo = callType == "VIDEO"
        _callState.value = ActiveCallUiState(
            phase = CallPhase.OUTGOING,
            callId = callId,
            conversationId = conversationId,
            peerId = peerId,
            peerName = peerName,
            callType = callType,
            isSpeakerOn = isVideo,
            isVideoEnabled = isVideo,
            statusHint = "Calling..."
        )
        applyAudioRouting(speakerOn = isVideo)

        scope.launch {
            webSocketClient.connect()
            setupPeerConnection(conversationId, callId, isVideo)
            val constraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideo) "true" else "false"))
            }
            peerConnection?.createOffer(object : SimpleSdpObserver() {
                override fun onCreateSuccess(desc: SessionDescription) {
                    peerConnection?.setLocalDescription(SimpleSdpObserver(), desc)
                    webSocketClient.sendCallSignal(
                        type = "CALL_OFFER",
                        conversationId = conversationId,
                        callId = callId,
                        callType = callType,
                        callerName = myName,
                        sdp = desc.description
                    )
                }

                override fun onCreateFailure(error: String?) {
                    finishAndLog("MISSED")
                }
            }, constraints)
        }
    }

    fun acceptIncomingCall() {
        val state = _callState.value
        if (state.phase != CallPhase.INCOMING) return
        val offerSdp = pendingRemoteOfferSdp ?: run {
            rejectIncomingCall()
            return
        }
        val isVideo = state.callType == "VIDEO"
        stopRinging()
        applyAudioRouting(speakerOn = isVideo)
        _callState.value = state.copy(phase = CallPhase.CONNECTED, statusHint = "Connecting...")

        setupPeerConnection(state.conversationId, state.callId, isVideo)
        val remoteOffer = SessionDescription(SessionDescription.Type.OFFER, offerSdp)
        peerConnection?.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                flushPendingIce()
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideo) "true" else "false"))
                }
                peerConnection?.createAnswer(object : SimpleSdpObserver() {
                    override fun onCreateSuccess(desc: SessionDescription) {
                        peerConnection?.setLocalDescription(SimpleSdpObserver(), desc)
                        webSocketClient.sendCallSignal(
                            type = "CALL_ANSWER",
                            conversationId = state.conversationId,
                            callId = state.callId,
                            callType = state.callType,
                            sdp = desc.description
                        )
                        markConnected()
                    }
                }, constraints)
            }
        }, remoteOffer)
    }

    fun rejectIncomingCall() {
        val state = _callState.value
        if (state.phase == CallPhase.IDLE) return
        webSocketClient.sendCallSignal(
            type = "CALL_REJECT",
            conversationId = state.conversationId,
            callId = state.callId
        )
        finishAndLog("MISSED")
    }

    fun endCall() {
        val state = _callState.value
        if (state.phase == CallPhase.IDLE) return
        webSocketClient.sendCallSignal(
            type = "CALL_END",
            conversationId = state.conversationId,
            callId = state.callId
        )
        val direction = when {
            isOutgoingCall -> "OUTGOING"
            callConnectedOnce -> "INCOMING"
            else -> "MISSED"
        }
        finishAndLog(direction)
    }

    fun toggleMute() {
        val next = !_callState.value.isMuted
        localAudioTrack?.setEnabled(!next)
        _callState.value = _callState.value.copy(isMuted = next)
    }

    fun toggleSpeaker() {
        val next = !_callState.value.isSpeakerOn
        applyAudioRouting(next)
        _callState.value = _callState.value.copy(isSpeakerOn = next)
    }

    fun toggleVideo() {
        val next = !_callState.value.isVideoEnabled
        _localVideoTrack.value?.setEnabled(next)
        _callState.value = _callState.value.copy(isVideoEnabled = next)
    }

    fun switchCamera() {
        runCatching { videoCapturer?.switchCamera(null) }
    }

    private fun handleIncomingSignal(eventType: String, signal: CallSignalDto) {
        when (eventType) {
            "CALL_OFFER" -> {
                if (_callState.value.phase != CallPhase.IDLE) {
                    webSocketClient.sendCallSignal("CALL_REJECT", signal.conversationId, signal.callId.orEmpty())
                    return
                }
                isOutgoingCall = false
                callConnectedOnce = false
                pendingRemoteOfferSdp = signal.sdp
                pendingIceCandidates.clear()
                _callState.value = ActiveCallUiState(
                    phase = CallPhase.INCOMING,
                    callId = signal.callId.orEmpty(),
                    conversationId = signal.conversationId,
                    peerId = signal.fromUserId,
                    peerName = signal.callerName?.ifBlank { "Chellam User" } ?: "Chellam User",
                    callType = signal.callType ?: "AUDIO",
                    isVideoEnabled = signal.callType == "VIDEO",
                    isSpeakerOn = signal.callType == "VIDEO",
                    statusHint = if (signal.callType == "VIDEO") "Incoming Video Call" else "Incoming Voice Call"
                )
                webSocketClient.sendCallSignal(
                    type = "CALL_RINGING",
                    conversationId = signal.conversationId,
                    callId = signal.callId.orEmpty()
                )
                startRinging()
            }
            "CALL_RINGING" -> {
                if (_callState.value.phase == CallPhase.OUTGOING) {
                    _callState.value = _callState.value.copy(statusHint = "Ringing...")
                }
            }
            "CALL_ANSWER" -> {
                if (_callState.value.phase == CallPhase.OUTGOING && !signal.sdp.isNullOrBlank()) {
                    val answer = SessionDescription(SessionDescription.Type.ANSWER, signal.sdp)
                    peerConnection?.setRemoteDescription(object : SimpleSdpObserver() {
                        override fun onSetSuccess() {
                            flushPendingIce()
                            markConnected()
                        }
                    }, answer)
                }
            }
            "CALL_ICE" -> {
                val cand = signal.candidate ?: return
                val mid = signal.sdpMid ?: "0"
                val idx = signal.sdpMLineIndex ?: 0
                val ice = IceCandidate(mid, idx, cand)
                val pc = peerConnection
                if (pc != null && pc.remoteDescription != null) {
                    pc.addIceCandidate(ice)
                } else {
                    pendingIceCandidates.add(ice)
                }
            }
            "CALL_REJECT" -> {
                if (_callState.value.phase != CallPhase.IDLE) {
                    finishAndLog(if (isOutgoingCall) "OUTGOING" else "MISSED")
                }
            }
            "CALL_END" -> {
                if (_callState.value.phase != CallPhase.IDLE) {
                    val dir = when {
                        isOutgoingCall -> "OUTGOING"
                        callConnectedOnce -> "INCOMING"
                        else -> "MISSED"
                    }
                    finishAndLog(dir)
                }
            }
        }
    }

    private fun setupPeerConnection(conversationId: Long, callId: String, isVideo: Boolean) {
        val pcf = ensureFactory()
        val iceServers = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer()
        )
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }

        val pc = pcf.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate) {
                webSocketClient.sendCallSignal(
                    type = "CALL_ICE",
                    conversationId = conversationId,
                    callId = callId,
                    candidate = candidate.sdp,
                    sdpMid = candidate.sdpMid,
                    sdpMLineIndex = candidate.sdpMLineIndex
                )
            }

            override fun onTrack(transceiver: org.webrtc.RtpTransceiver?) {
                val track = transceiver?.receiver?.track()
                if (track is VideoTrack) {
                    _remoteVideoTrack.value = track
                }
            }

            override fun onAddStream(stream: MediaStream?) {
                stream?.videoTracks?.firstOrNull()?.let { _remoteVideoTrack.value = it }
            }

            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                if (state == PeerConnection.IceConnectionState.CONNECTED) {
                    scope.launch { markConnected() }
                }
            }

            override fun onSignalingChange(s: PeerConnection.SignalingState?) = Unit
            override fun onIceConnectionReceivingChange(b: Boolean) = Unit
            override fun onIceGatheringChange(s: PeerConnection.IceGatheringState?) = Unit
            override fun onIceCandidatesRemoved(c: Array<out IceCandidate>?) = Unit
            override fun onRemoveStream(s: MediaStream?) = Unit
            override fun onDataChannel(d: DataChannel?) = Unit
            override fun onRenegotiationNeeded() = Unit
            override fun onAddTrack(r: RtpReceiver?, s: Array<out MediaStream>?) {
                val track = r?.track()
                if (track is VideoTrack) {
                    _remoteVideoTrack.value = track
                }
            }
        }) ?: return

        peerConnection = pc

        // Audio Track
        audioSource = pcf.createAudioSource(MediaConstraints())
        val aTrack = pcf.createAudioTrack("chellam_audio", audioSource)
        aTrack.setEnabled(true)
        localAudioTrack = aTrack
        pc.addTrack(aTrack, listOf("chellam_stream"))

        // Video Track (optional for VIDEO calls)
        if (isVideo) {
            startCameraCapture(pcf, pc)
        }
    }

    private fun startCameraCapture(pcf: PeerConnectionFactory, pc: PeerConnection) {
        val enumerator = Camera2Enumerator(context)
        val deviceName = enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
            ?: enumerator.deviceNames.firstOrNull()
            ?: return
        val capturer = enumerator.createCapturer(deviceName, null) ?: return
        videoCapturer = capturer
        val helper = SurfaceTextureHelper.create("ChellamCaptureThread", eglBase.eglBaseContext)
        surfaceTextureHelper = helper
        val vSource = pcf.createVideoSource(capturer.isScreencast)
        videoSource = vSource
        capturer.initialize(helper, context, vSource.capturerObserver)
        runCatching { capturer.startCapture(640, 480, 24) }
        val vTrack = pcf.createVideoTrack("chellam_video", vSource)
        vTrack.setEnabled(true)
        _localVideoTrack.value = vTrack
        pc.addTrack(vTrack, listOf("chellam_stream"))
    }

    private fun flushPendingIce() {
        val pc = peerConnection ?: return
        pendingIceCandidates.forEach { pc.addIceCandidate(it) }
        pendingIceCandidates.clear()
    }

    private fun markConnected() {
        if (callConnectedOnce) return
        callConnectedOnce = true
        _callState.value = _callState.value.copy(
            phase = CallPhase.CONNECTED,
            statusHint = "Connected"
        )
        timerJob?.cancel()
        timerJob = scope.launch {
            while (isActive && _callState.value.phase == CallPhase.CONNECTED) {
                delay(1000L)
                _callState.value = _callState.value.copy(
                    elapsedSeconds = _callState.value.elapsedSeconds + 1
                )
            }
        }
    }

    private fun applyAudioRouting(speakerOn: Boolean) {
        runCatching {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = speakerOn
        }
    }

    private fun finishAndLog(direction: String) {
        val snapshot = _callState.value
        timerJob?.cancel()
        timerJob = null
        if (snapshot.conversationId > 0L) {
            scope.launch {
                localCacheManager.appendCallLog(
                    CallLogEntry(
                        id = snapshot.callId.ifBlank { UUID.randomUUID().toString() },
                        conversationId = snapshot.conversationId,
                        peerId = snapshot.peerId,
                        peerName = snapshot.peerName.ifBlank { "User" },
                        callType = snapshot.callType,
                        direction = direction,
                        durationSeconds = snapshot.elapsedSeconds,
                        timestampIso = Instant.now().toString()
                    )
                )
            }
        }
        releaseResources()
        _callState.value = ActiveCallUiState()
    }

    private fun startRinging() {
        stopRinging()
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            val r = RingtoneManager.getRingtone(context, uri)
            ringtone = r
            r?.play()
        }
        runCatching {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            vibrator = vib
            val pattern = longArrayOf(0, 600, 500)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(pattern, 0)
            }
        }
    }

    private fun stopRinging() {
        runCatching { ringtone?.stop() }
        ringtone = null
        runCatching { vibrator?.cancel() }
        vibrator = null
    }

    private fun releaseResources() {
        stopRinging()
        runCatching { videoCapturer?.stopCapture() }
        runCatching { videoCapturer?.dispose() }
        videoCapturer = null
        runCatching { videoSource?.dispose() }
        videoSource = null
        runCatching { surfaceTextureHelper?.dispose() }
        surfaceTextureHelper = null
        runCatching { audioSource?.dispose() }
        audioSource = null
        localAudioTrack = null
        _localVideoTrack.value = null
        _remoteVideoTrack.value = null
        runCatching { peerConnection?.close() }
        runCatching { peerConnection?.dispose() }
        peerConnection = null
        pendingRemoteOfferSdp = null
        pendingIceCandidates.clear()
        runCatching {
            audioManager.mode = AudioManager.MODE_NORMAL
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = false
        }
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(error: String?) = Unit
        override fun onSetFailure(error: String?) = Unit
    }
}
