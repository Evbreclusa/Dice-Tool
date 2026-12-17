package com.yuanbao.trpgtoolbox.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import com.yuanbao.trpgtoolbox.R

/** 取自美术素材的取色：深墨蓝底、做旧古铜金、羊皮纸浅字 */
object Palette {
    val Ink = Color(0xFF0B1622)
    val Surface = Color(0xFF142233)
    val Brass = Color(0xFFC9A227)
    val BrassDim = Color(0xFF8C6A4A)
    val Parchment = Color(0xFFE8DCC0)
    val Muted = Color(0xFFBDB096)
    val Teal = Color(0xFF7FA8A0)
    val Error = Color(0xFFE08A7A)
    val PanelBg = Color(0xFF142233)
}

private val Scheme = darkColorScheme(
    primary = Palette.Brass,
    onPrimary = Color(0xFF1A1408),
    primaryContainer = Color(0xFF3A3016),
    onPrimaryContainer = Color(0xFFF0DFA8),
    secondary = Color(0xFFA98C5F),
    onSecondary = Color(0xFF1A1408),
    secondaryContainer = Color(0xFF39301E),
    onSecondaryContainer = Color(0xFFE5D4B0),
    tertiary = Palette.Teal,
    onTertiary = Color(0xFF0B1622),
    tertiaryContainer = Color(0xFF1E3B3A),
    onTertiaryContainer = Color(0xFFC6E4DE),
    background = Palette.Ink,
    onBackground = Palette.Parchment,
    surface = Palette.Surface,
    onSurface = Palette.Parchment,
    surfaceVariant = Color(0xFF1E3044),
    onSurfaceVariant = Palette.Muted,
    outline = Color(0xFF6B5B3A),
    error = Palette.Error,
    onError = Color(0xFF1A0A08)
)

@Composable
fun AppTheme(bigText: Boolean = false, content: @Composable () -> Unit) {
    val base = Typography()
    val typo = if (bigText) Typography(
        bodyLarge = TextStyle(fontSize = 22.sp),
        bodyMedium = TextStyle(fontSize = 19.sp),
        bodySmall = TextStyle(fontSize = 16.sp),
        titleLarge = TextStyle(fontSize = 26.sp),
        titleMedium = TextStyle(fontSize = 23.sp),
        titleSmall = TextStyle(fontSize = 20.sp),
        labelLarge = TextStyle(fontSize = 18.sp)
    ) else base
    // 素材为暗色铜版风格，固定暗色方案；全局文字色兜底为羊皮纸浅色，杜绝黑字
    MaterialTheme(colorScheme = Scheme, typography = typo) {
        CompositionLocalProvider(LocalContentColor provides Palette.Parchment) {
            content()
        }
    }
}

/**
 * 全 App 唯一背景层：暗纹底图 + 一层固定深色遮罩。
 * 各页面不再自己叠半透明底色，避免局部忽明忽暗导致文字看不清。
 */
@Composable
fun AppSurface(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(Palette.Ink)) {
        Image(
            painter = painterResource(R.drawable.bg_parchment),
            contentDescription = null,
            modifier = Modifier.fillMaxSize().alpha(0.42f),
            contentScale = ContentScale.Crop
        )
        Box(Modifier.fillMaxSize().background(Palette.Ink.copy(alpha = 0.55f)))
        content()
    }
}
