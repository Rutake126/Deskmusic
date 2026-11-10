package com.deckmusic.app.ui.settings.components

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Deckmusic 设置界面规范 Design Tokens (v1.0)
 * 严格对齐《Deckmusic 设置界面设计规范》§5、§6、§7、§10、§11
 */
object SettingsTokens {
    // 间距规范 (§5)
    val ScreenHorizontalPadding = 20.dp
    val PageTopPadding = 36.dp
    val SectionSpacing = 28.dp
    val SectionTitleToContainer = 12.dp
    val ContainerSpacing = 24.dp
    val ItemHorizontalPadding = 20.dp
    val ItemVerticalPadding = 14.dp

    // 点击触控与尺寸规范 (§11, §71)
    val MinTouchTargetSize = 48.dp
    val RowMinHeight = 64.dp
    val RowStandardHeight = 72.dp
    val IconSize = 24.dp

    // 圆角形状规范 (§7)
    val MainContainerCornerRadius = 20.dp
    val SecondaryContainerCornerRadius = 16.dp
    val DialogCornerRadius = 28.dp
    val BottomSheetTopCornerRadius = 28.dp
    val ButtonCornerRadius = 20.dp
    val ChipCornerRadius = 10.dp

    // 字号规范 (§6)
    val PageTitleFontSize = 32.sp
    val PageTitleLineHeight = 40.sp
    val SectionHeaderFontSize = 14.sp
    val SectionHeaderLineHeight = 20.sp
    val ItemTitleFontSize = 16.sp
    val ItemTitleLineHeight = 24.sp
    val ItemSubtitleFontSize = 14.sp
    val ItemSubtitleLineHeight = 20.sp
    val StatusBadgeFontSize = 13.sp
    val StatusBadgeLineHeight = 18.sp
    val DebugCodeFontSize = 12.sp
    val DebugCodeLineHeight = 16.sp
}
