package com.deckmusic.app.data.source

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CustomSourceParserTest {

    @Test
    fun parseScript_standardLxHeader_extractsMetadataAndChannels() {
        val script = """
            /*!
             * @name 裤佬SVIP音源
             * @description 免费开源音乐解析
             * @version 2.1.0
             * @author 裤佬
             */
            const sources = {
                kw: {
                    name: '酷我音乐',
                    type: 'music',
                    qualitys: ['128k', '320k', 'flac', 'flac24bit'],
                },
                wy: {
                    name: '网易云音乐',
                    type: 'music',
                    qualitys: ['128k', '320k'],
                },
                tx: {
                    name: 'QQ音乐',
                    type: 'music',
                    qualitys: ['128k', '320k', 'flac'],
                }
            };
        """.trimIndent()

        val result = CustomSourceParser.parseScript(script, "https://example.com/test.js")
        assertTrue(result is ParseResult.Success)

        val success = result as ParseResult.Success
        val source = success.source

        assertEquals("裤佬SVIP音源", source.name)
        assertEquals("2.1.0", source.version)
        assertEquals("裤佬", source.author)
        assertEquals(3, source.channels.size)

        val kw = source.channels.find { it.key == "kw" }
        assertNotNull(kw)
        assertEquals("酷我音乐 (KW)", kw?.name)
        assertEquals(listOf("128k", "320k", "flac", "flac24bit"), kw?.qualitys)
    }

    @Test
    fun parseScript_emptyOrMinified_fallsBackGracefully() {
        val script = """
            const api = 'https://mcp.nianxinxz.com';
            function search() { return 'kw'; }
        """.trimIndent()

        val result = CustomSourceParser.parseScript(script, "https://example.com/custom.js")
        assertTrue(result is ParseResult.Success)

        val success = result as ParseResult.Success
        val source = success.source
        assertEquals("custom.js", source.name)
        assertTrue(source.channels.isNotEmpty())
    }
}
