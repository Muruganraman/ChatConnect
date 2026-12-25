package com.chatconnect.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.chatconnect.app.BuildConfig
import com.chatconnect.app.data.model.UserDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.chatConnectDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "chatconnect_prefs"
)

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

data class SessionState(
    val token: String? = null,
    val userId: Long? = null,
    val username: String = "",
    val email: String = "",
    val mobileNumber: String = "",
    val serverBaseUrl: String = BuildConfig.DEFAULT_BASE_URL,
    val themeMode: ThemeMode = ThemeMode.SYSTEM
) {
    val isAuthenticated: Boolean
        get() = !token.isNullOrBlank() && userId != null
}

class SessionManager(private val context: Context) {

    private object Keys {
        val ENCRYPTED_TOKEN = stringPreferencesKey("encrypted_jwt_token")
        val USER_ID = longPreferencesKey("user_id")
        val USERNAME = stringPreferencesKey("username")
        val EMAIL = stringPreferencesKey("email")
        val MOBILE = stringPreferencesKey("mobile_number")
        val SERVER_URL = stringPreferencesKey("server_base_url")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }

    @Volatile
    private var cachedToken: String? = null

    @Volatile
    private var cachedBaseUrl: String = BuildConfig.DEFAULT_BASE_URL

    val sessionFlow: Flow<SessionState> = context.chatConnectDataStore.data.map { prefs ->
        val encrypted = prefs[Keys.ENCRYPTED_TOKEN]
        val token = encrypted?.let { TokenCryptoHelper.decrypt(it) }
        val baseUrl = prefs[Keys.SERVER_URL]?.takeIf { it.isNotBlank() } ?: BuildConfig.DEFAULT_BASE_URL
        val theme = prefs[Keys.THEME_MODE]?.let { name ->
            runCatching { ThemeMode.valueOf(name) }.getOrNull()
        } ?: ThemeMode.SYSTEM

        cachedToken = token
        cachedBaseUrl = baseUrl

        SessionState(
            token = token,
            userId = prefs[Keys.USER_ID],
            username = prefs[Keys.USERNAME].orEmpty(),
            email = prefs[Keys.EMAIL].orEmpty(),
            mobileNumber = prefs[Keys.MOBILE].orEmpty(),
            serverBaseUrl = baseUrl,
            themeMode = theme
        )
    }

    fun getCurrentToken(): String? = cachedToken

    fun getCurrentBaseUrl(): String = cachedBaseUrl

    suspend fun loadInitialSession(): SessionState = sessionFlow.first()

    suspend fun saveAuthSession(token: String, user: UserDto) {
        cachedToken = token
        val encrypted = TokenCryptoHelper.encrypt(token)
        context.chatConnectDataStore.edit { prefs ->
            prefs[Keys.ENCRYPTED_TOKEN] = encrypted
            prefs[Keys.USER_ID] = user.id
            prefs[Keys.USERNAME] = user.username
            prefs[Keys.EMAIL] = user.email.orEmpty()
            prefs[Keys.MOBILE] = user.mobileNumber
        }
    }

    suspend fun updateCurrentUser(user: UserDto) {
        context.chatConnectDataStore.edit { prefs ->
            prefs[Keys.USER_ID] = user.id
            prefs[Keys.USERNAME] = user.username
            prefs[Keys.EMAIL] = user.email.orEmpty()
            prefs[Keys.MOBILE] = user.mobileNumber
        }
    }

    suspend fun clearSession() {
        cachedToken = null
        context.chatConnectDataStore.edit { prefs ->
            prefs.remove(Keys.ENCRYPTED_TOKEN)
            prefs.remove(Keys.USER_ID)
            prefs.remove(Keys.USERNAME)
            prefs.remove(Keys.EMAIL)
            prefs.remove(Keys.MOBILE)
        }
    }

    suspend fun setServerBaseUrl(url: String) {
        val clean = url.trim().trimEnd('/')
        cachedBaseUrl = clean
        context.chatConnectDataStore.edit { prefs ->
            prefs[Keys.SERVER_URL] = clean
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.chatConnectDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }
}
