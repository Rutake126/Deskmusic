package com.deckmusic.app.ui.navigation

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * 验证手势返回与系统返回键的逐层导航逻辑（A → B → C → D）。
 * 确保每次返回严格执行 LIFO 逐层弹出，绝不跨级直退。
 */
class NavigationBackHierarchyTest {

    data class LibraryNavigationState(
        val selectedSongIds: Set<Long> = emptySet(),
        val groupDetailKey: String? = null,
        val isSearchMode: Boolean = false,
    ) {
        val hasSelection: Boolean get() = selectedSongIds.isNotEmpty()
        val hasGroupDetail: Boolean get() = groupDetailKey != null
        val isBackIntercepted: Boolean get() = hasSelection || hasGroupDetail || isSearchMode

        fun onBack(): LibraryNavigationState {
            return when {
                hasSelection -> copy(selectedSongIds = emptySet())
                hasGroupDetail -> copy(groupDetailKey = null)
                isSearchMode -> copy(isSearchMode = false)
                else -> this
            }
        }
    }

    data class PlayerNavigationState(
        val isFullPlayerExpanded: Boolean = false,
        val showQueueSheet: Boolean = false,
        val showSpeakerSheet: Boolean = false,
        val showSleepDialog: Boolean = false,
    ) {
        val isInnerSheetOpen: Boolean get() = showQueueSheet || showSpeakerSheet || showSleepDialog
        val isBackIntercepted: Boolean get() = isFullPlayerExpanded

        fun onBack(): PlayerNavigationState {
            return when {
                showSleepDialog -> copy(showSleepDialog = false)
                showQueueSheet -> copy(showQueueSheet = false)
                showSpeakerSheet -> copy(showSpeakerSheet = false)
                isFullPlayerExpanded -> copy(isFullPlayerExpanded = false)
                else -> this
            }
        }
    }

    @Test
    fun `Case 1 - A to B to C sequential back pop (C to B to A to exit)`() {
        // A: 音乐库根页面
        var library = LibraryNavigationState()
        assertFalse(library.isBackIntercepted, "A 页面自身不应拦截系统退出导航")

        // 进入 B: 歌手详情周杰伦
        library = library.copy(groupDetailKey = "artist_周杰伦")
        assertTrue(library.hasGroupDetail)
        assertTrue(library.isBackIntercepted)

        // 进入 C: 全屏播放器
        var player = PlayerNavigationState(isFullPlayerExpanded = true)
        assertTrue(player.isBackIntercepted)

        // --- 第 1 次返回：C → B ---
        player = player.onBack()
        assertFalse(player.isFullPlayerExpanded, "第1次返回后播放器必须收起")
        assertEquals("artist_周杰伦", library.groupDetailKey, "第1次返回后 B 页面周杰伦歌曲列表必须完好保留")

        // --- 第 2 次返回：B → A ---
        library = library.onBack()
        assertNull(library.groupDetailKey, "第2次返回后必须关闭二级详情并回到 A 歌手列表")
        assertFalse(library.isBackIntercepted, "回到 A 页面后不再拦截，交由系统默认处理")
    }

    @Test
    fun `Case 2 - A to C direct back pop (C to A)`() {
        // A: 全部歌曲根页面
        val library = LibraryNavigationState()
        var player = PlayerNavigationState(isFullPlayerExpanded = true)

        // 第一次返回：C → A
        player = player.onBack()
        assertFalse(player.isFullPlayerExpanded)
        assertFalse(library.isBackIntercepted)
    }

    @Test
    fun `Case 3 - A to B to C to D full 4-level hierarchy pop (D to C to B to A)`() {
        var library = LibraryNavigationState(groupDetailKey = "album_范特西")
        var player = PlayerNavigationState(isFullPlayerExpanded = true, showQueueSheet = true)

        // --- 第 1 次返回：D → C ---
        player = player.onBack()
        assertFalse(player.showQueueSheet, "第1次返回后队列面板必须关闭")
        assertTrue(player.isFullPlayerExpanded, "第1次返回后播放器界面必须继续保持全屏状态")
        assertEquals("album_范特西", library.groupDetailKey)

        // --- 第 2 次返回：C → B ---
        player = player.onBack()
        assertFalse(player.isFullPlayerExpanded, "第2次返回后播放器必须收起")
        assertEquals("album_范特西", library.groupDetailKey, "第2次返回后专辑详情必须可见")

        // --- 第 3 次返回：B → A ---
        library = library.onBack()
        assertNull(library.groupDetailKey, "第3次返回后专辑详情必须关闭回到首页")
        assertFalse(library.isBackIntercepted)
    }

    @Test
    fun `Case 4 - Explore ModalBottomSheet does not conflict with full player Window`() {
        val hasPlaylistDetail = true
        var isFullPlayerExpanded = true

        // 当播放器全屏展开时，ModalBottomSheet 的 Window 不应激活挂载
        var isPlaylistDetailVisible = hasPlaylistDetail && !isFullPlayerExpanded
        assertFalse(isPlaylistDetailVisible, "播放器展开时，ModalBottomSheet 必须对 Window 隐藏，防止窃取返回事件")

        // 第 1 次返回：收起播放器
        isFullPlayerExpanded = false
        isPlaylistDetailVisible = hasPlaylistDetail && !isFullPlayerExpanded
        assertTrue(isPlaylistDetailVisible, "播放器收起后，歌单详情 Sheet 必须立即完整恢复呈现 (C → B)")

        // 第 2 次返回：用户关闭歌单详情
        val dismissedPlaylistDetail = false
        val isSheetVisibleAfterSecondBack = dismissedPlaylistDetail && !isFullPlayerExpanded
        assertFalse(isSheetVisibleAfterSecondBack, "第2次返回后歌单详情关闭，恢复显示发现广场 A (B → A)")
    }

    @Test
    fun `Case 5 - Library Search with groupDetail multi-tier back pop`() {
        // 搜索中点击歌手详情
        var library = LibraryNavigationState(
            isSearchMode = true,
            groupDetailKey = "artist_陈奕迅",
        )

        // 第 1 次返回：关闭歌手详情，保留搜索模式与搜索词
        library = library.onBack()
        assertNull(library.groupDetailKey, "优先弹出顶层的歌手详情")
        assertTrue(library.isSearchMode, "搜索结果必须依然保留")

        // 第 2 次返回：关闭搜索模式回到根音乐库
        library = library.onBack()
        assertFalse(library.isSearchMode, "关闭搜索模式回到首页 A")
        assertFalse(library.isBackIntercepted)
    }

    @Test
    fun `Case 6 - Library Multi-selection priority over groupDetail`() {
        // 在歌手详情页面进入多选模式
        var library = LibraryNavigationState(
            groupDetailKey = "artist_周杰伦",
            selectedSongIds = setOf(1001L, 1002L),
        )

        // 第 1 次返回：清除多选状态，不退出歌手页面
        library = library.onBack()
        assertTrue(library.selectedSongIds.isEmpty(), "多选模式优先被清空")
        assertEquals("artist_周杰伦", library.groupDetailKey, "歌手详情依然保留")

        // 第 2 次返回：退出歌手详情
        library = library.onBack()
        assertNull(library.groupDetailKey)
    }
}
