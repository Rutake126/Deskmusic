package com.deckmusic.app.data.source.provider.codec

import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * QQ 音乐请求数据签名策略接口。
 * 解耦签名算法，便于后续随着官方协议演进进行无缝拓展与热更新。
 */
interface QQSignProvider {
    fun sign(data: String): String
}

@Singleton
class LegacyQQSignProvider @Inject constructor() : QQSignProvider {

    companion object {
        private const val ALPHABET = "abcdefghijklmnopqrstuvwxyz0123456789"
        private const val SIGN_SALT = "CJBPACrRuNy7"

        fun md5Hex(input: String): String {
            val md = MessageDigest.getInstance("MD5")
            val digest = md.digest(input.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }

    override fun sign(data: String): String {
        val randomPart = (1..12).map { ALPHABET.random() }.joinToString("")
        return "zza$randomPart${md5Hex("$SIGN_SALT$data")}"
    }
}
