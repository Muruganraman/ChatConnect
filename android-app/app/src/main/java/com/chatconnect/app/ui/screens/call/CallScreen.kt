package com.chatconnect.app.ui.screens.call

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.chatconnect.app.data.call.CallManager
import com.chatconnect.app.data.call.CallPhase
import com.chatconnect.app.ui.components.UserAvatar
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

@Composable
fun CallOverlay(callManager: CallManager) {
    val context = LocalContext.current
    val state by callManager.callState.collectAsState()
    val localTrack by callManager.localVideoTrack.collectAsState()
    val remoteTrack by callManager.remoteVideoTrack.collectAsState()

    val acceptPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val micGranted = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (micGranted) {
            callManager.acceptIncomingCall()
        } else {
            callManager.rejectIncomingCall()
        }
    }

    if (state.phase == CallPhase.IDLE) return

    val isVideo = state.callType == "VIDEO"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF064E3B), Color(0xFF0B0F19), Color(0xFF0B0F19))
                )
            )
    ) {
        // Remote Video Fullscreen
        if (isVideo && remoteTrack != null) {
            key(remoteTrack) {
                WebRtcVideoView(
                    eglBase = callManager.eglBase,
                    videoTrack = remoteTrack,
                    mirror = false,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Top Peer Info
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 48.dp, start = 24.dp, end = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!isVideo || remoteTrack == null) {
                UserAvatar(
                    username = state.peerName.ifBlank { "U" },
                    online = state.phase == CallPhase.CONNECTED,
                    showOnlineIndicator = false,
                    size = 108.dp
                )
                Spacer(modifier = Modifier.height(20.dp))
            }
            Text(
                text = state.peerName,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(6.dp))
            val subtitle = when (state.phase) {
                CallPhase.CONNECTED -> formatCallDuration(state.elapsedSeconds)
                else -> state.statusHint.ifBlank {
                    if (isVideo) "Video Call..." else "Voice Call..."
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyLarge,
                color = Color(0xFFA7F3D0)
            )
        }

        // Local PiP Video Preview
        if (isVideo && localTrack != null && state.isVideoEnabled) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 18.dp, end = 16.dp)
                    .size(width = 104.dp, height = 148.dp)
            ) {
                key(localTrack) {
                    WebRtcVideoView(
                        eglBase = callManager.eglBase,
                        videoTrack = localTrack,
                        mirror = true,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // Bottom Controls
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 40.dp, start = 20.dp, end = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (state.phase == CallPhase.INCOMING) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        FilledIconButton(
                            onClick = { callManager.rejectIncomingCall() },
                            colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xFFDC2626)),
                            modifier = Modifier.size(68.dp)
                        ) {
                            Icon(Icons.Rounded.CallEnd, "Decline", tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Decline", color = Color.White, style = MaterialTheme.typography.labelMedium)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        FilledIconButton(
                            onClick = {
                                val required = if (isVideo) {
                                    arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
                                } else {
                                    arrayOf(Manifest.permission.RECORD_AUDIO)
                                }
                                val missing = required.filter {
                                    ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
                                }
                                if (missing.isEmpty()) {
                                    callManager.acceptIncomingCall()
                                } else {
                                    acceptPermissionLauncher.launch(missing.toTypedArray())
                                }
                            },
                            colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xFF10B981)),
                            modifier = Modifier.size(68.dp)
                        ) {
                            Icon(
                                if (isVideo) Icons.Rounded.Videocam else Icons.Rounded.Call,
                                "Accept",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Accept", color = Color.White, style = MaterialTheme.typography.labelMedium)
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(32.dp),
                    color = Color.Black.copy(alpha = 0.55f),
                    modifier = Modifier.padding(bottom = 20.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CallControlButton(
                            icon = if (state.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            active = state.isMuted,
                            onClick = { callManager.toggleMute() }
                        )
                        CallControlButton(
                            icon = Icons.Rounded.VolumeUp,
                            active = state.isSpeakerOn,
                            onClick = { callManager.toggleSpeaker() }
                        )
                        if (isVideo) {
                            CallControlButton(
                                icon = if (state.isVideoEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                                active = !state.isVideoEnabled,
                                onClick = { callManager.toggleVideo() }
                            )
                            CallControlButton(
                                icon = Icons.Rounded.Cameraswitch,
                                active = false,
                                onClick = { callManager.switchCamera() }
                            )
                        }
                    }
                }
                FilledIconButton(
                    onClick = { callManager.endCall() },
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xFFDC2626)),
                    modifier = Modifier.size(68.dp)
                ) {
                    Icon(Icons.Rounded.CallEnd, "End call", tint = Color.White, modifier = Modifier.size(30.dp))
                }
            }
        }
    }
}

@Composable
private fun CallControlButton(icon: ImageVector, active: Boolean, onClick: () -> Unit) {
    FilledIconButton(
        onClick = onClick,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = if (active) Color(0xFF10B981) else Color.White.copy(alpha = 0.16f)
        ),
        modifier = Modifier
            .size(52.dp)
            .clip(CircleShape)
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun WebRtcVideoView(
    eglBase: org.webrtc.EglBase,
    videoTrack: VideoTrack?,
    mirror: Boolean,
    modifier: Modifier = Modifier
) {
    AndroidView(
        factory = { ctx ->
            SurfaceViewRenderer(ctx).apply {
                init(eglBase.eglBaseContext, null)
                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                setMirror(mirror)
                setEnableHardwareScaler(true)
                videoTrack?.addSink(this)
            }
        },
        onRelease = { renderer ->
            runCatching { videoTrack?.removeSink(renderer) }
            runCatching { renderer.release() }
        },
        modifier = modifier
    )
}

private fun formatCallDuration(seconds: Long): String {
    val m = seconds / 60
    val s = seconds % 60
    return "%02d:%02d".format(m, s)
}
