package com.deckmusic.app.data.source.provider.account

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.deckmusic.app.data.source.provider.OnlinePlatform
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

data class ProviderAccountState(
    val platform: OnlinePlatform,
    val isEnabled: Boolean,
    val isLoggedIn: Boolean,
    val userName: String? = null,
    val cookiesJson: String? = null,
    val scopes: Set<String> = setOf("search", "recommend", "explore"),
    val isVip: Boolean = false,
)

@Singleton
class OnlineAccountManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferences: DataStore<Preferences>,
) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val _accountsState = MutableStateFlow<Map<OnlinePlatform, ProviderAccountState>>(
        OnlinePlatform.values().associateWith { platform ->
            ProviderAccountState(
                platform = platform,
                isEnabled = (platform == OnlinePlatform.QQ), // 默认仅启用 QQ 音乐
                isLoggedIn = false,
                isVip = false,
            )
        }
    )
    val accountsState: StateFlow<Map<OnlinePlatform, ProviderAccountState>> = _accountsState.asStateFlow()

    private val _authVersion = MutableStateFlow(1L)
    val authVersion: StateFlow<Long> = _authVersion.asStateFlow()

    init {
        scope.launch {
            preferences.data.collect { prefs ->
                val newMap = OnlinePlatform.values().associateWith { platform ->
                    val keyPrefix = "provider_${platform.name.lowercase()}_"
                    val isEnabled = prefs[booleanPreferencesKey("${keyPrefix}enabled")]
                        ?: (platform == OnlinePlatform.QQ)
                    val isLoggedIn = prefs[booleanPreferencesKey("${keyPrefix}logged_in")] ?: false
                    val isVip = prefs[booleanPreferencesKey("${keyPrefix}is_vip")] ?: false
                    val userName = prefs[stringPreferencesKey("${keyPrefix}user_name")]
                    val cookiesJson = prefs[stringPreferencesKey("${keyPrefix}cookies")]
                    val scopesStr = prefs[stringPreferencesKey("${keyPrefix}scopes")]
                    val scopes = if (scopesStr.isNullOrBlank()) {
                        setOf("search", "recommend", "explore")
                    } else {
                        scopesStr.split(",").map { it.trim() }.filter { it.isNotBlank() && it != "mine" }.toSet()
                    }

                    if (platform == OnlinePlatform.QQ) {
                        val cookieKeys = try {
                            val obj = JSONObject(cookiesJson ?: "{}")
                            val list = mutableListOf<String>()
                            val it = obj.keys()
                            while (it.hasNext()) list.add(it.next())
                            list.sorted()
                        } catch (_: Exception) {
                            emptyList<String>()
                        }
                        QQLoginDiagnostics.log("[ACCOUNT] DATASTORE_FLOW_EMIT isLoggedIn=$isLoggedIn cookieCount=${cookieKeys.size} cookieKeys=[${cookieKeys.joinToString(", ")}]")
                    }

                    ProviderAccountState(
                        platform = platform,
                        isEnabled = isEnabled,
                        isLoggedIn = isLoggedIn,
                        userName = userName,
                        cookiesJson = cookiesJson,
                        scopes = scopes,
                        isVip = isVip,
                    )
                }
                _accountsState.value = newMap
            }
        }
    }

    fun getAccountState(platform: OnlinePlatform): ProviderAccountState {
        return _accountsState.value[platform] ?: ProviderAccountState(
            platform = platform,
            isEnabled = (platform == OnlinePlatform.QQ),
            isLoggedIn = false,
        )
    }

    fun setPlatformEnabled(platform: OnlinePlatform, enabled: Boolean) {
        scope.launch {
            preferences.edit { prefs ->
                prefs[booleanPreferencesKey("provider_${platform.name.lowercase()}_enabled")] = enabled
            }
        }
    }

    fun setPlatformScopes(platform: OnlinePlatform, scopes: Set<String>) {
        scope.launch {
            preferences.edit { prefs ->
                prefs[stringPreferencesKey("provider_${platform.name.lowercase()}_scopes")] =
                    scopes.joinToString(",")
            }
        }
    }

    fun login(platform: OnlinePlatform, cookiesJson: String, userName: String? = null) {
        val detectedUserName = userName ?: extractUserNameFromCookies(platform, cookiesJson)
        val inputKeys = try {
            val json = JSONObject(cookiesJson)
            val list = mutableListOf<String>()
            val it = json.keys()
            while (it.hasNext()) list.add(it.next())
            list.sorted()
        } catch (_: Exception) {
            emptyList<String>()
        }
        val inputCookieCount = inputKeys.size

        if (platform == OnlinePlatform.QQ) {
            QQLoginDiagnostics.logAccountLoginStart(platform.name, inputCookieCount, inputKeys)
        }

        _authVersion.update { it + 1 }
        scope.launch {
            try {
                preferences.edit { prefs ->
                    val keyPrefix = "provider_${platform.name.lowercase()}_"
                    prefs[booleanPreferencesKey("${keyPrefix}logged_in")] = true
                    prefs[stringPreferencesKey("${keyPrefix}cookies")] = cookiesJson
                    if (!detectedUserName.isNullOrBlank()) {
                        prefs[stringPreferencesKey("${keyPrefix}user_name")] = detectedUserName
                    }
                }
                if (platform == OnlinePlatform.QQ) {
                    QQLoginDiagnostics.logAccountLoginResult(
                        success = true,
                        reason = "DATASTORE_COMMITTED",
                        inputCookieCount = inputCookieCount,
                        normalizedCookieCount = inputCookieCount,
                        storedCookieCount = inputCookieCount,
                    )
                }
            } catch (e: Exception) {
                if (platform == OnlinePlatform.QQ) {
                    QQLoginDiagnostics.logAccountLoginResult(
                        success = false,
                        reason = e.message ?: "DATASTORE_WRITE_FAILED",
                        inputCookieCount = inputCookieCount,
                        normalizedCookieCount = 0,
                        storedCookieCount = 0,
                    )
                }
            }
        }
    }

    fun setAccountVip(platform: OnlinePlatform, isVip: Boolean) {
        _authVersion.update { it + 1 }
        scope.launch {
            preferences.edit { prefs ->
                val keyPrefix = "provider_${platform.name.lowercase()}_"
                prefs[booleanPreferencesKey("${keyPrefix}is_vip")] = isVip
            }
        }
    }

    fun logout(platform: OnlinePlatform) {
        _authVersion.update { it + 1 }
        scope.launch {
            preferences.edit { prefs ->
                val keyPrefix = "provider_${platform.name.lowercase()}_"
                prefs[booleanPreferencesKey("${keyPrefix}logged_in")] = false
                prefs[booleanPreferencesKey("${keyPrefix}is_vip")] = false
                prefs.remove(stringPreferencesKey("${keyPrefix}cookies"))
                prefs.remove(stringPreferencesKey("${keyPrefix}user_name"))
            }
        }
    }

    fun exportCredentials(platform: OnlinePlatform): String {
        val account = getAccountState(platform)
        val obj = JSONObject()
        obj.put("platform", platform.name)
        obj.put("userName", account.userName ?: "")
        obj.put("cookies", account.cookiesJson ?: "{}")
        obj.put("exportTime", System.currentTimeMillis())
        return obj.toString(2)
    }

    fun importCredentials(platform: OnlinePlatform, credentialJson: String): Boolean {
        return try {
            val obj = JSONObject(credentialJson)
            val cookies = if (obj.has("cookies")) obj.getString("cookies") else credentialJson
            val userName = obj.optString("userName").takeIf { it.isNotBlank() }
            login(platform, cookies, userName)
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun extractUserNameFromCookies(platform: OnlinePlatform, cookiesJson: String): String? {
        return try {
            val json = JSONObject(cookiesJson)
            when (platform) {
                OnlinePlatform.QQ -> {
                    val ctx = QQMusicAuthContext.buildFromCookies(cookiesJson, guid = "", isExplicitlyLoggedIn = true)
                    when {
                        !ctx.uin.isNullOrBlank() -> "QQ用户 (${ctx.uin})"
                        !ctx.musicId.isNullOrBlank() -> "QQ音乐用户 (${ctx.musicId})"
                        !ctx.euin.isNullOrBlank() -> "QQ音乐用户 (${ctx.euin.take(4)}...)"
                        else -> "QQ 音乐"
                    }
                }
                OnlinePlatform.NETEASE -> {
                    val nickname = json.optString("nickname")
                    if (nickname.isNotBlank()) nickname else "网易云用户"
                }
                OnlinePlatform.BILIBILI -> {
                    val uid = json.optString("DedeUserID")
                    if (uid.isNotBlank()) "哔哩用户 ($uid)" else "哔哩哔哩"
                }
                OnlinePlatform.YOUTUBE -> "YouTube Music"
                else -> platform.displayName
            }
        } catch (e: Exception) {
            platform.displayName
        }
    }
}
