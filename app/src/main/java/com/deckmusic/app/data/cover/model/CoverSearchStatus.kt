package com.deckmusic.app.data.cover.model

sealed class CoverSearchStatus {
    data object Idle : CoverSearchStatus()
    data object Searching : CoverSearchStatus()
    data class Success(val path: String) : CoverSearchStatus()
    data object NotFound : CoverSearchStatus()
    data class Error(val message: String? = null) : CoverSearchStatus()
}
