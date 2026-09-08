package com.deckmusic.app.data.cover.provider

import com.deckmusic.app.data.cover.model.CoverResult
import com.deckmusic.app.data.cover.model.CoverSearchRequest
import com.deckmusic.app.data.cover.model.CoverSource

interface CoverProvider {
    val source: CoverSource
    suspend fun search(request: CoverSearchRequest): List<CoverResult>
}
