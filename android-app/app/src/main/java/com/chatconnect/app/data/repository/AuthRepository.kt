package com.chatconnect.app.data.repository

import com.chatconnect.app.data.local.SessionManager
import com.chatconnect.app.data.model.ApiEnvelope
import com.chatconnect.app.data.model.AuthResponse
import com.chatconnect.app.data.model.ChangePasswordRequest
import com.chatconnect.app.data.model.FcmTokenRequest
import com.chatconnect.app.data.model.ForgotPasswordRequest
import com.chatconnect.app.data.model.LoginRequest
import com.chatconnect.app.data.model.MobileOtpRequest
import com.chatconnect.app.data.model.MobileVerifyRequest
import com.chatconnect.app.data.model.RegisterRequest
import com.chatconnect.app.data.model.ResetPasswordRequest
import com.chatconnect.app.data.model.UpdateProfileRequest
import com.chatconnect.app.data.model.UserDto
import com.chatconnect.app.data.remote.ChatWebSocketClient
import com.chatconnect.app.data.remote.NetworkModule
import com.chatconnect.app.util.ResultState
import com.google.gson.Gson
import retrofit2.Response

class RepositoryErrorParser(private val gson: Gson) {
    fun parseError(response: Response<*>): Pair<String?, String> {
        val raw = runCatching { response.errorBody()?.string() }.getOrNull()
        if (!raw.isNullOrBlank()) {
            val envelope = runCatching { gson.fromJson(raw, ApiEnvelope::class.java) }.getOrNull()
            if (!envelope?.message.isNullOrBlank()) {
                return envelope?.code to envelope!!.message!!
            }
        }
        val fallback = when (response.code()) {
            401 -> "Session expired or invalid credentials."
            403 -> "You are not authorized to perform this action."
            404 -> "Requested resource was not found."
            409 -> "An account with those details already exists."
            in 500..599 -> "Server error. Please try again shortly."
            else -> "Request failed (HTTP ${response.code()})."
        }
        return null to fallback
    }

    fun parseThrowable(ex: Throwable): String {
        return when (ex) {
            is java.net.UnknownHostException -> "Cannot reach server. Check your internet connection or server URL."
            is java.net.ConnectException -> "Connection refused by server. Ensure backend is running."
            is java.net.SocketTimeoutException -> "Connection timed out. Please try again."
            is javax.net.ssl.SSLException -> "Secure TLS connection failed. Verify server HTTPS certificate."
            else -> "Network error occurred. Please try again."
        }
    }
}

class AuthRepository(
    private val networkModule: NetworkModule,
    private val sessionManager: SessionManager,
    private val webSocketClient: ChatWebSocketClient
) {
    private val errorParser = RepositoryErrorParser(networkModule.gson)

    suspend fun register(
        username: String,
        email: String,
        mobileNumber: String,
        password: String
    ): ResultState<AuthResponse> {
        return try {
            val response = networkModule.apiService().register(
                RegisterRequest(username.trim(), email.trim(), mobileNumber.trim(), password)
            )
            val body = response.body()
            if (response.isSuccessful && body?.data != null) {
                sessionManager.saveAuthSession(body.data.accessToken, body.data.user)
                webSocketClient.connect()
                ResultState.Success(body.data)
            } else {
                val (code, msg) = errorParser.parseError(response)
                ResultState.Error(msg, code)
            }
        } catch (ex: Exception) {
            ResultState.Error(errorParser.parseThrowable(ex))
        }
    }

    suspend fun login(email: String, password: String): ResultState<AuthResponse> {
        return try {
            val response = networkModule.apiService().login(LoginRequest(email.trim(), password))
            val body = response.body()
            if (response.isSuccessful && body?.data != null) {
                sessionManager.saveAuthSession(body.data.accessToken, body.data.user)
                webSocketClient.connect()
                ResultState.Success(body.data)
            } else {
                val (code, msg) = errorParser.parseError(response)
                ResultState.Error(msg, code)
            }
        } catch (ex: Exception) {
            ResultState.Error(errorParser.parseThrowable(ex))
        }
    }

    suspend fun refreshMe(): ResultState<UserDto> {
        return try {
            val response = networkModule.apiService().getMe()
            val body = response.body()
            if (response.isSuccessful && body?.data != null) {
                sessionManager.updateCurrentUser(body.data)
                ResultState.Success(body.data)
            } else {
                val (code, msg) = errorParser.parseError(response)
                if (response.code() == 401) {
                    webSocketClient.disconnect()
                    sessionManager.clearSession()
                }
                ResultState.Error(msg, code)
            }
        } catch (ex: Exception) {
            ResultState.Error(errorParser.parseThrowable(ex))
        }
    }

    suspend fun logout() {
        runCatching { networkModule.apiService().logout() }
        webSocketClient.disconnect()
        sessionManager.clearSession()
    }

    suspend fun requestPasswordResetOtp(identifier: String): ResultState<String> {
        return try {
            val response = networkModule.apiService().requestPasswordReset(ForgotPasswordRequest(identifier.trim()))
            if (response.isSuccessful) {
                ResultState.Success(response.body()?.message ?: "OTP sent.")
            } else {
                val (code, msg) = errorParser.parseError(response)
                ResultState.Error(msg, code)
            }
        } catch (ex: Exception) {
            ResultState.Error(errorParser.parseThrowable(ex))
        }
    }

    suspend fun resetPasswordWithOtp(identifier: String, otp: String, newPassword: String): ResultState<String> {
        return try {
            val response = networkModule.apiService().resetPassword(
                ResetPasswordRequest(identifier.trim(), otp.trim(), newPassword)
            )
            if (response.isSuccessful) {
                ResultState.Success(response.body()?.message ?: "Password reset successful.")
            } else {
                val (code, msg) = errorParser.parseError(response)
                ResultState.Error(msg, code)
            }
        } catch (ex: Exception) {
            ResultState.Error(errorParser.parseThrowable(ex))
        }
    }

    suspend fun changePassword(currentPassword: String, newPassword: String): ResultState<String> {
        return try {
            val response = networkModule.apiService().changePassword(
                ChangePasswordRequest(currentPassword, newPassword)
            )
            if (response.isSuccessful) {
                ResultState.Success(response.body()?.message ?: "Password changed.")
            } else {
                val (code, msg) = errorParser.parseError(response)
                ResultState.Error(msg, code)
            }
        } catch (ex: Exception) {
            ResultState.Error(errorParser.parseThrowable(ex))
        }
    }

    suspend fun requestMobileOtp(newMobileNumber: String): ResultState<String> {
        return try {
            val response = networkModule.apiService().requestMobileOtp(MobileOtpRequest(newMobileNumber.trim()))
            if (response.isSuccessful) {
                ResultState.Success(response.body()?.message ?: "OTP sent via SMS.")
            } else {
                val (code, msg) = errorParser.parseError(response)
                ResultState.Error(msg, code)
            }
        } catch (ex: Exception) {
            ResultState.Error(errorParser.parseThrowable(ex))
        }
    }

    suspend fun verifyMobileOtp(newMobileNumber: String, otp: String): ResultState<UserDto> {
        return try {
            val response = networkModule.apiService().verifyMobileOtp(
                MobileVerifyRequest(newMobileNumber.trim(), otp.trim())
            )
            val body = response.body()
            if (response.isSuccessful && body?.data != null) {
                sessionManager.updateCurrentUser(body.data)
                ResultState.Success(body.data)
            } else {
                val (code, msg) = errorParser.parseError(response)
                ResultState.Error(msg, code)
            }
        } catch (ex: Exception) {
            ResultState.Error(errorParser.parseThrowable(ex))
        }
    }

    suspend fun updateProfile(avatarUrl: String?, bio: String?): ResultState<UserDto> {
        return try {
            val response = networkModule.apiService().updateProfile(UpdateProfileRequest(avatarUrl, bio))
            val body = response.body()
            if (response.isSuccessful && body?.data != null) {
                sessionManager.updateCurrentUser(body.data)
                ResultState.Success(body.data)
            } else {
                val (code, msg) = errorParser.parseError(response)
                ResultState.Error(msg, code)
            }
        } catch (ex: Exception) {
            ResultState.Error(errorParser.parseThrowable(ex))
        }
    }

    suspend fun deleteAccount(): ResultState<Unit> {
        return try {
            val response = networkModule.apiService().deleteAccount()
            if (response.isSuccessful) {
                webSocketClient.disconnect()
                sessionManager.clearSession()
                ResultState.Success(Unit)
            } else {
                val (code, msg) = errorParser.parseError(response)
                ResultState.Error(msg, code)
            }
        } catch (ex: Exception) {
            ResultState.Error(errorParser.parseThrowable(ex))
        }
    }

    suspend fun registerFcmToken(token: String) {
        runCatching { networkModule.apiService().registerFcmToken(FcmTokenRequest(token)) }
    }
}
