package com.deckmusic.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * 安全区域脚手架组件。
 *
 * 将 [content] 包裹在一个填充满父容器的 [Box] 内，并自动应用系统栏（状态栏、导航栏）
 * 与刘海屏（display cutout）的安全区域 padding，避免内容被遮挡。
 *
 * 该组件不接收任何尺寸参数；如需在内部追加 padding，应通过
 * `dimensionResource(R.dimen.xxx)` 引用尺寸资源，禁止像素硬编码。
 *
 * Requirements: 11.4, 11.5, 11.6
 */
@Composable
fun SafeAreaScaffold(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
    ) {
        content()
    }
}
