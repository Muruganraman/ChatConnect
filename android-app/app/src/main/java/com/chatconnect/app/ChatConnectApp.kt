package com.chatconnect.app

import android.app.Application
import com.chatconnect.app.data.call.CallManager
import com.chatconnect.app.data.local.LocalCacheManager
import com.chatconnect.app.data.local.SessionManager
import com.chatconnect.app.data.remote.ChatWebSocketClient
import com.chatconnect.app.data.remote.NetworkModule
import com.chatconnect.app.data.repository.AuthRepository
import com.chatconnect.app.data.repository.ChatRepository

class ChatConnectApp : Application() {

    lateinit var sessionManager: SessionManager
        private set
    lateinit var networkModule: NetworkModule
        private set
    lateinit var localCacheManager: LocalCacheManager
        private set
    lateinit var webSocketClient: ChatWebSocketClient
        private set
    lateinit var callManager: CallManager
        private set
    lateinit var authRepository: AuthRepository
        private set
    lateinit var chatRepository: ChatRepository
        private set

    override fun onCreate() {
        super.onCreate()
        sessionManager = SessionManager(this)
        networkModule = NetworkModule(sessionManager)
        localCacheManager = LocalCacheManager(this, networkModule.gson)
        webSocketClient = ChatWebSocketClient(
            okHttpClient = networkModule.okHttpClient,
            gson = networkModule.gson,
            sessionManager = sessionManager
        )
        callManager = CallManager(this, webSocketClient, localCacheManager)
        authRepository = AuthRepository(networkModule, sessionManager, webSocketClient)
        chatRepository = ChatRepository(networkModule)
    }
}
