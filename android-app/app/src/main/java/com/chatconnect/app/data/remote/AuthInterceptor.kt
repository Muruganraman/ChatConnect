package com.chatconnect.app.data.remote

import com.chatconnect.app.data.local.SessionManager
import okhttp3.Interceptor
import okhttp3.Response

class AuthInterceptor(private val sessionManager: SessionManager) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val path = original.url.encodedPath
        val isPublicAuthEndpoint = path.endsWith("/api/auth/login") || path.endsWith("/api/auth/register")

        val token = sessionManager.getCurrentToken()
        val request = if (!isPublicAuthEndpoint && !token.isNullOrBlank()) {
            original.newBuilder()
                .header("Authorization", "Bearer $token")
                .build()
        } else {
            original
        }
        return chain.proceed(request)
    }
}
