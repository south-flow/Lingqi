package com.zero.profile001.ui.util

/** 屏幕工具函数：提供尺寸换算与显示区域辅助方法。 */

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// 工具用来px 转 dp

@Composable
private fun screenWidthPx() = LocalResources.current.displayMetrics.widthPixels

@Composable
private fun screenWidthDp() = LocalConfiguration.current.screenWidthDp

@Composable
private fun density() = LocalDensity.current.density

private const val DesignWidth = 1080f // 设计稿宽度

@Composable
private fun ratioPx() = screenWidthPx() / DesignWidth

@Composable
private fun ratioDp() = screenWidthDp() / DesignWidth

@Composable
fun Float.px() = (this * ratioPx() / density()).dp

@Composable
fun Int.px() = this.toFloat().px()

@Composable
fun Float.realPx() = (this * ratioDp()).dp

@Composable
fun Int.realPx() = this.toFloat().realPx()

@Composable
fun Float.textPx() = (this * ratioPx() / density()).sp

@Composable
fun Int.textPx() = this.toFloat().textPx()