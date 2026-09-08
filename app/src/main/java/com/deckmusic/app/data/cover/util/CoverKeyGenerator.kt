package com.deckmusic.app.data.cover.util

import java.security.MessageDigest
import java.util.Locale

object CoverKeyGenerator {

    fun generate(artist: String?, title: String, album: String?): String {
        val normArtist = MusicMetadataNormalizer.normalizeArtist(artist).lowercase(Locale.ROOT)
        val normTitle = MusicMetadataNormalizer.normalizeTitle(title).lowercase(Locale.ROOT)
        val normAlbum = MusicMetadataNormalizer.normalizeAlbum(album).lowercase(Locale.ROOT)

        val rawKey = "artist=$normArtist|title=$normTitle|album=$normAlbum"
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest(rawKey.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
