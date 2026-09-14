package com.deckmusic.app.data.source.provider

import android.net.Uri
import com.deckmusic.app.data.model.Song
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import org.json.JSONObject
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class YouTubeSourceTest {

    @BeforeEach
    fun setUp() {
        mockkStatic(Uri::class)
        every { Uri.parse(any()) } answers {
            val s = firstArg<String>()
            val mock = mockk<Uri>(relaxed = true)
            every { mock.toString() } returns s
            mock
        }
    }

    @AfterEach
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun `collectSearchItems extracts real song metadata from musicResponsiveListItemRenderer`() {
        val ytSource = YouTubeSource()

        val jsonString = """
        {
            "contents": {
                "sectionListRenderer": {
                    "contents": [
                        {
                            "musicShelfRenderer": {
                                "contents": [
                                    {
                                        "musicResponsiveListItemRenderer": {
                                            "playlistItemData": {
                                                "videoId": "dQw4w9WgXcQ"
                                            },
                                            "flexColumns": [
                                                {
                                                    "musicResponsiveListItemFlexColumnRenderer": {
                                                        "text": {
                                                            "runs": [
                                                                { "text": "Never Gonna Give You Up" }
                                                            ]
                                                        }
                                                    }
                                                },
                                                {
                                                    "musicResponsiveListItemFlexColumnRenderer": {
                                                        "text": {
                                                            "runs": [
                                                                { "text": "Rick Astley" },
                                                                { "text": " • " },
                                                                { "text": "Whenever You Need Somebody" },
                                                                { "text": " • " },
                                                                { "text": "3:33" }
                                                            ]
                                                        }
                                                    }
                                                }
                                            ],
                                            "thumbnailRenderer": {
                                                "musicThumbnailRenderer": {
                                                    "thumbnail": {
                                                        "thumbnails": [
                                                            { "url": "https://lh3.googleusercontent.com/test_cover=w544-h544" }
                                                        ]
                                                    }
                                                }
                                            }
                                        }
                                    }
                                ]
                            }
                        }
                    ]
                }
            }
        }
        """.trimIndent()

        val root = JSONObject(jsonString)
        val songs = mutableListOf<Song>()
        ytSource.collectSearchItems(root, songs)

        assertEquals(1, songs.size)
        val song = songs[0]
        assertEquals("Never Gonna Give You Up", song.title)
        assertEquals("Rick Astley", song.artist)
        assertEquals("Whenever You Need Somebody · [YTMusic]", song.album)
        assertEquals(213_000L, song.durationMs) // 3*60 + 33 = 213s = 213,000ms
        assertEquals("https://lh3.googleusercontent.com/test_cover=w544-h544", song.albumArtUri?.toString())
        assertEquals("online://ytmusic/dQw4w9WgXcQ", song.sourcePath)
    }

    @Test
    fun `collectSearchItems extracts song metadata from videoRenderer`() {
        val ytSource = YouTubeSource()

        val jsonString = """
        {
            "videoRenderer": {
                "videoId": "kJQP7kiw5Fk",
                "title": {
                    "runs": [
                        { "text": "Despacito" }
                    ]
                },
                "ownerText": {
                    "runs": [
                        { "text": "Luis Fonsi" }
                    ]
                },
                "lengthText": {
                    "simpleText": "4:42"
                },
                "thumbnail": {
                    "thumbnails": [
                        { "url": "https://i.ytimg.com/vi/kJQP7kiw5Fk/hqdefault.jpg" }
                    ]
                }
            }
        }
        """.trimIndent()

        val root = JSONObject(jsonString)
        val songs = mutableListOf<Song>()
        ytSource.collectSearchItems(root, songs)

        assertEquals(1, songs.size)
        val song = songs[0]
        assertEquals("Despacito", song.title)
        assertEquals("Luis Fonsi", song.artist)
        assertEquals(282_000L, song.durationMs) // 4*60 + 42 = 282s = 282,000ms
        assertEquals("online://ytmusic/kJQP7kiw5Fk", song.sourcePath)
    }

    @Test
    fun `SignatureDecipher correctly parses JS actions and decodes signature`() {
        val js = """
            var fA = {
                reverse: function(a) { a.reverse() },
                splice: function(a, b) { a.splice(0, b) },
                swap: function(a, b) { var c = a[0]; a[0] = a[b % a.length]; a[b % a.length] = c }
            };
            function decipher(a) {
                a = a.split("");
                fA.reverse(a);
                fA.splice(a, 2);
                fA.swap(a, 3);
                return a.join("");
            }
        """.trimIndent()

        val decipher = YouTubeSource.SignatureDecipher.parse(js)
        assertNotNull(decipher)

        val decoded = decipher?.decode("abcdefgh")
        assertEquals("cedfba", decoded)
    }

    @Test
    fun `dynamicClientVersion produces valid date-based version format`() {
        val version = YouTubeSource.dynamicClientVersion(1700000000000L)
        assertTrue(version.startsWith("1."))
        assertTrue(version.endsWith(".01.00"))
        assertEquals(16, version.length)
    }
}
