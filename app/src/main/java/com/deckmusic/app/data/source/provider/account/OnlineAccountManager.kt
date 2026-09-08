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
            )
        }
    )
    val accountsState: StateFlow<Map<OnlinePlatform, ProviderAccountState>> = _accountsState.asStateFlow()

    init {
        scope.launch {
            preferences.data.collect { prefs ->
                val newMap = OnlinePlatform.values().associateWith { platform ->
                    val keyPrefix = "provider_${platform.name.lowercase()}_"
                    val isEnabled = prefs[booleanPreferencesKey("${keyPrefix}enabled")]
                        ?: (platform == OnlinePlatform.QQ)
                    val isLoggedIn = prefs[booleanPreferencesKey("${keyPrefix}logged_in")] ?: false
                    val userName = prefs[stringPreferencesKey("${keyPrefix}user_name")]
                    val cookiesJson = prefs[stringPreferencesKey("${keyPrefix}cookies")]
                    val scopesStr = prefs[stringPreferencesKey("${keyPrefix}scopes")]
                    val scopes = if (scopesStr.isNullOrBlank()) {
                        setOf("search", "recommend", "explore")
                    } else {
                        scopesStr.split(",").map { it.trim() }.filter { it.isNotBlank() && it != "mine" }.toSet()
                    }

                    ProviderAccountState(
                        platform = platform,
                        isEnabled = isEnabled,
                        isLoggedIn = isLoggedIn,
                        userName = userName,
                        cookiesJson = cookiesJson,
                        scopes = scopes,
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
        scope.launch {
            preferences.edit { prefs ->
                val keyPrefix = "provider_${platform.name.lowercase()}_"
                prefs[booleanPreferencesKey("${keyPrefix}logged_in")] = true
                prefs[stringPreferencesKey("${keyPrefix}cookies")] = cookiesJson
                if (!detectedUserName.isNullOrBlank()) {
                    prefs[stringPreferencesKey("${keyPrefix}user_name")] = detectedUserName
                }
            }
        }
    }

    fun logout(platform: OnlinePlatform) {
        scope.launch {
            preferences.edit { prefs ->
                val keyPrefix = "provider_${platform.name.lowercase()}_"
                prefs[booleanPreferencesKey("${keyPrefix}logged_in")] = false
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
                    val wxuin = json.optString("wxuin").removePrefix("o")
                    val uin = json.optString("uin")
                    when {
                        wxuin.isNotBlank() -> "QQ用户 ($wxuin)"
                        uin.isNotBlank() -> "QQ用户 ($uin)"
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
