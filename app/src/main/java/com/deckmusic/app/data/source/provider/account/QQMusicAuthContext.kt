package com.deckmusic.app.data.source.provider.account

import org.json.JSONObject

/**
 * QQ 音乐统一认证与客户端设备上下文。
 *
 * 彻底消除零散解析与状态不一致：
 * 1. 严格规范 UIN 归一化，杜绝 `removePrefix("o")` 产生 `_123456789` 的下划线校验错误。
 * 2. 保证设备 GUID 稳定持久化。
 * 3. 动态计算 self-consistent 的 loginFlag（严禁未登录时传 1 或已登录时传 0）。
 * 4. 提供彻底脱敏的结构化诊断日志，坚决不暴露敏感 Token 与 Cookie。
 */
enum class AuthenticationState {
    UNKNOWN,
    GUEST,
    LOGGED_IN,
    EXPIRED,
    INVALID,
}

/**
 * QQ 音乐统一认证与客户端设备上下文。
 *
 * 彻底消除零散解析与状态不一致：
 * 1. 严格规范 UIN 归一化，杜绝 `removePrefix("o")` 产生 `_123456789` 的下划线校验错误。
 * 2. 保证设备 GUID 稳定持久化。
 * 3. 动态计算 self-consistent 的 loginFlag（严禁未登录时传 1 或已登录时传 0）。
 * 4. 引入 AuthenticationState 与 authSessionId，精准区分 GUEST 与 LOGGED_IN 并实现缓存隔离。
 * 5. 提供彻底脱敏的结构化诊断日志，坚决不暴露敏感 Token 与 Cookie。
 */
data class QQMusicAuthContext(
    val loggedIn: Boolean,
    val uin: String?,
    val guid: String,
    val cookiesMap: Map<String, String>,
    val cookieHeader: String,
    val gTk: Long,
    val loginFlag: Int,
    val hasSkey: Boolean,
    val hasPskey: Boolean,
    val hasQQMusicKey: Boolean,
    val hasQmKeyst: Boolean,
    val authenticationState: AuthenticationState = if (loggedIn) AuthenticationState.LOGGED_IN else if (guid.isNotBlank()) AuthenticationState.GUEST else AuthenticationState.UNKNOWN,
    val authSessionId: String = if (loggedIn && !uin.isNullOrBlank() && uin != "0") "${uin}_${loginFlag}" else "guest_${guid.take(8)}",
    val musicId: String? = null,
    val openId: String? = null,
    val euin: String? = null,
) {
    val uinOrZero: String get() = uin?.takeIf { it.isNotBlank() } ?: "0"

    /**
     * 核心 QQ 音乐认证 Key（只读优先级回退）。
     * 优先使用音乐专属 key；QQ 扫码场景下可回退到 p_skey / skey 完成首次鉴权。
     */
    val authKey: String?
        get() = cookiesMap["qm_keyst"]?.takeIf { it.isNotBlank() }
            ?: cookiesMap["qqmusic_key"]?.takeIf { it.isNotBlank() }
            ?: cookiesMap["musickey"]?.takeIf { it.isNotBlank() }
            ?: cookiesMap["psrf_musickey"]?.takeIf { it.isNotBlank() }
            ?: cookiesMap["psrf_qqaccess_token"]?.takeIf { it.isNotBlank() }
            ?: cookiesMap["p_skey"]?.takeIf { it.isNotBlank() }
            ?: cookiesMap["skey"]?.takeIf { it.isNotBlank() }

    /**
     * 安全脱敏的诊断输出字符串。
     */
    fun toDiagnosticString(): String {
        val maskedUin = when {
            uin.isNullOrBlank() || uin == "0" -> "none/0"
            uin.length <= 4 -> "****"
            else -> "${uin.take(3)}****${uin.takeLast(2)}"
        }
        val maskedMusicId = when {
            musicId.isNullOrBlank() || musicId == "0" -> "none"
            musicId.length <= 4 -> "****"
            else -> "${musicId.take(3)}****${musicId.takeLast(2)}"
        }
        val maskedEuin = when {
            euin.isNullOrBlank() -> "none"
            euin.length <= 4 -> "****"
            else -> "${euin.take(3)}****${euin.takeLast(2)}"
        }
        val maskedOpenId = when {
            openId.isNullOrBlank() -> "none"
            openId.length <= 4 -> "****"
            else -> "${openId.take(4)}...${openId.takeLast(4)}"
        }
        val maskedGuid = if (guid.length >= 8) "${guid.take(4)}...${guid.takeLast(4)}" else "****"
        val authKeyPresent = !authKey.isNullOrBlank()
        val authKeyType = when {
            !cookiesMap["qm_keyst"].isNullOrBlank() -> "qm_keyst"
            !cookiesMap["qqmusic_key"].isNullOrBlank() -> "qqmusic_key"
            !cookiesMap["musickey"].isNullOrBlank() -> "musickey"
            !cookiesMap["psrf_musickey"].isNullOrBlank() -> "psrf_musickey"
            !cookiesMap["psrf_qqaccess_token"].isNullOrBlank() -> "psrf_qqaccess_token"
            !cookiesMap["p_skey"].isNullOrBlank() -> "p_skey"
            !cookiesMap["skey"].isNullOrBlank() -> "skey"
            else -> "none"
        }
        return "QQAuthContext(authState=$authenticationState, loggedIn=$loggedIn, uinPresent=${!uin.isNullOrBlank() && uin != "0"}, uinMasked=$maskedUin, musicIdMasked=$maskedMusicId, euinMasked=$maskedEuin, openIdMasked=$maskedOpenId, guidPresent=${guid.isNotBlank()}, guidMasked=$maskedGuid, cookieCount=${cookiesMap.size}, loginFlag=$loginFlag, hasSkey=$hasSkey, hasPskey=$hasPskey, hasQmKeyst=$hasQmKeyst, hasQQMusicKey=$hasQQMusicKey, authKeyType=$authKeyType, authKeyPresent=$authKeyPresent, sessionId=$authSessionId)"
    }

    companion object {
        /**
         * 严格规整 UIN。
         *
         * 规则：
         * 1. 空或空白 -> null
         * 2. 以 "o_" 开头且剩余部分为纯数字 -> 剔除 "o_" (修复产生 "_123456" 的 Bug)
         * 3. 以 "o" 开头且后续为纯数字 -> 剔除 "o"
         * 4. 纯数字 -> 直接使用
         * 5. 包含非数字或格式异常 -> null
         * 6. 全为 0 (如 "0", "0000000000") -> null
         */
        fun normalizeUin(value: String?): String? {
            val raw = value?.trim().orEmpty()
            if (raw.isEmpty()) return null

            val candidate = when {
                raw.startsWith("o_") && raw.removePrefix("o_").all(Char::isDigit) -> {
                    raw.removePrefix("o_").takeIf { it.isNotEmpty() }
                }
                raw.startsWith("o") && raw.drop(1).all(Char::isDigit) -> {
                    raw.drop(1).takeIf { it.isNotEmpty() }
                }
                raw.all(Char::isDigit) -> {
                    raw.takeIf { it.isNotEmpty() }
                }
                else -> null
            }
            return candidate?.takeIf { it != "0" && it.any { c -> c != '0' } }
        }

        /**
         * 按照 wxuin -> uin -> music_uin -> p_uin -> pt2gguin -> listen_uin 顺序提取合法纯数字 UIN。
         */
        fun parseUin(cookies: Map<String, String>): String? {
            return normalizeUin(cookies["wxuin"])
                ?: normalizeUin(cookies["uin"])
                ?: normalizeUin(cookies["music_uin"])
                ?: normalizeUin(cookies["p_uin"])
                ?: normalizeUin(cookies["pt2gguin"])
                ?: normalizeUin(cookies["listen_uin"])
        }

        /**
         * 根据原始 Cookie 字符串与 GUID 解析构建统一的 [QQMusicAuthContext]。
         */
        fun buildFromCookies(
            rawCookiesJsonOrHeader: String?,
            guid: String,
            isExplicitlyLoggedIn: Boolean = false,
        ): QQMusicAuthContext {
            val cookiesMap = mutableMapOf<String, String>()
            val raw = rawCookiesJsonOrHeader?.trim().orEmpty()

            if (raw.startsWith("{") && raw.endsWith("}")) {
                runCatching {
                    val json = JSONObject(raw)
                    val keys = json.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val value = json.optString(key).trim()
                        if (key.isNotBlank()) {
                            cookiesMap[key.trim()] = value
                        }
                    }
                }
            } else if (raw.isNotBlank()) {
                raw.split(";").forEach { part ->
                    val pair = part.trim().split("=", limit = 2)
                    if (pair.size == 2) {
                        val k = pair[0].trim()
                        val v = pair[1].trim()
                        if (k.isNotBlank()) {
                            cookiesMap[k] = v
                        }
                    }
                }
            }

            // 1. 提取 QQ 号（纯数字）
            val extractedUin = parseUin(cookiesMap)

            // 2. 独立提取 QQ 音乐专属 musicid（非 QQ 号）
            val extractedMusicId = cookiesMap["musicid"]?.trim()?.takeIf { it.isNotBlank() && it != "0" }

            // 3. 独立提取 QQ 互联 OpenID
            val extractedOpenId = (cookiesMap["psrf_qqopenid"] ?: cookiesMap["openid"])?.trim()?.takeIf { it.isNotBlank() }

            // 4. 独立提取加密 UIN
            val extractedEuin = cookiesMap["euin"]?.trim()?.takeIf { it.isNotBlank() && it != "0" }

            val hasSkey = !cookiesMap["skey"].isNullOrBlank()
            val hasPskey = !cookiesMap["p_skey"].isNullOrBlank()
            val hasQmKeyst = !cookiesMap["qm_keyst"].isNullOrBlank()
            val hasQQMusicKey = !cookiesMap["qqmusic_key"].isNullOrBlank()

            // 核心认证 Token (只读回退，对齐 QQ 音乐官网：qm_keyst -> qqmusic_key -> musickey -> psrf_musickey -> psrf_qqaccess_token -> p_skey -> skey)
            val candidateToken = cookiesMap["qm_keyst"]?.takeIf { it.isNotBlank() }
                ?: cookiesMap["qqmusic_key"]?.takeIf { it.isNotBlank() }
                ?: cookiesMap["musickey"]?.takeIf { it.isNotBlank() }
                ?: cookiesMap["psrf_musickey"]?.takeIf { it.isNotBlank() }
                ?: cookiesMap["psrf_qqaccess_token"]?.takeIf { it.isNotBlank() }
                ?: cookiesMap["p_skey"]?.takeIf { it.isNotBlank() }
                ?: cookiesMap["skey"]?.takeIf { it.isNotBlank() }
                ?: ""

            // 校验账号标识是否存在（无论是纯数字 UIN、musicid、openId 还是 euin）
            val hasAccountIdentifier = (extractedUin != null && extractedUin != "0")
                || extractedMusicId != null
                || extractedOpenId != null
                || extractedEuin != null

            val hasAuthToken = candidateToken.isNotBlank()
            val effectiveLoggedIn = isExplicitlyLoggedIn && hasAccountIdentifier && hasAuthToken
            val loginFlag = if (effectiveLoggedIn) 1 else 0

            val authState = when {
                effectiveLoggedIn -> AuthenticationState.LOGGED_IN
                guid.isNotBlank() -> AuthenticationState.GUEST
                else -> AuthenticationState.UNKNOWN
            }

            // 标准化拼接发送格式（保留原始 Cookie，不人为篡改）
            val cookieHeader = cookiesMap.entries.joinToString("; ") { "${it.key}=${it.value}" }

            // 计算 g_tk (以 p_skey / skey / candidateToken 为种子)
            val gTkSeed = cookiesMap["p_skey"]?.takeIf { it.isNotBlank() }
                ?: cookiesMap["skey"]?.takeIf { it.isNotBlank() }
                ?: candidateToken
            var hash = 5381L
            if (gTkSeed.isNotBlank()) {
                gTkSeed.forEach { c ->
                    hash = (hash * 33 + c.code) and 0xffff_ffffL
                }
                hash = hash and 0x7fff_ffffL
            }

            val primaryId = extractedUin?.takeIf { it.isNotBlank() && it != "0" }
                ?: extractedMusicId?.takeIf { it.isNotBlank() }
                ?: extractedEuin?.takeIf { it.isNotBlank() }
                ?: extractedOpenId?.takeIf { it.isNotBlank() }
                ?: "none"

            val sessionId = if (effectiveLoggedIn) {
                val tokenDigest = if (candidateToken.isNotBlank()) candidateToken.hashCode().toUInt().toString(16) else "notoken"
                "${primaryId}_$tokenDigest"
            } else {
                "guest_${guid.take(8)}"
            }

            val authKeySource = when {
                !cookiesMap["qm_keyst"].isNullOrBlank() -> "qm_keyst"
                !cookiesMap["qqmusic_key"].isNullOrBlank() -> "qqmusic_key"
                !cookiesMap["musickey"].isNullOrBlank() -> "musickey"
                !cookiesMap["psrf_musickey"].isNullOrBlank() -> "psrf_musickey"
                !cookiesMap["psrf_qqaccess_token"].isNullOrBlank() -> "psrf_qqaccess_token"
                !cookiesMap["p_skey"].isNullOrBlank() -> "p_skey"
                !cookiesMap["skey"].isNullOrBlank() -> "skey"
                else -> "NONE"
            }

            QQLoginDiagnostics.logAuthContextCreate(
                cookieCount = cookiesMap.size,
                keys = cookiesMap.keys.toList(),
                uinPresent = !extractedUin.isNullOrBlank() && extractedUin != "0",
                musicIdPresent = !extractedMusicId.isNullOrBlank(),
                euinPresent = !extractedEuin.isNullOrBlank(),
                openIdPresent = !extractedOpenId.isNullOrBlank(),
                authKeySource = authKeySource,
                authenticationState = authState.name,
                loginFlag = loginFlag,
                isReused = false,
            )

            return QQMusicAuthContext(
                loggedIn = effectiveLoggedIn,
                uin = extractedUin,
                guid = guid,
                cookiesMap = cookiesMap,
                cookieHeader = cookieHeader,
                gTk = hash,
                loginFlag = loginFlag,
                hasSkey = hasSkey,
                hasPskey = hasPskey,
                hasQQMusicKey = hasQQMusicKey,
                hasQmKeyst = hasQmKeyst,
                authenticationState = authState,
                authSessionId = sessionId,
                musicId = extractedMusicId,
                openId = extractedOpenId,
                euin = extractedEuin,
            )
        }
    }
}
