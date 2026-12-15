package com.kaigreen.xtraining.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.kaigreen.xtraining.data.AppSkin
import com.kaigreen.xtraining.data.AppearanceMode
import java.util.Locale

/**
 * Pixel (Material 3) 色调体系：
 * 以用户选中的主题色（XtColors.accentFor(skin)）作为种子色派生白天/夜间 M3 色板，
 * 不使用系统壁纸 dynamicColor，保证每台安卓手机观感一致且昼夜高对比。
 */
data class XtPalette(
    val isDark: Boolean,
    val skin: AppSkin,
    val accent: Color,
    val onAccent: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val secondaryContainer: Color,
    val onSecondaryContainer: Color,
    val bg: Color,
    val card: Color,              // M3 surfaceContainer
    val cardHigh: Color,          // M3 surfaceContainerHigh
    val cardBorder: Color,        // 仅用于玻璃底栏/大X卡；Pixel 卡片不画描边
    val divider: Color,           // M3 outlineVariant (1dp)
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val inputBg: Color,           // Filled TextField 容器底色
    val inputBorder: Color,
    val trendUp: Color,
    val trendDown: Color,
    val ambientMint: Color,
    val ambientCream: Color
)

object XtColors {
    val HeroOrange = Color(0xFFFF7A2F)
    val HeroPink = Color(0xFFF43F6E)
    val HeroPurple = Color(0xFF9B2C9B)
    val HeroCardBg = Color(0xFF121216)

    val HeroXGradient = Brush.linearGradient(
        colors = listOf(HeroOrange, HeroPink, HeroPurple)
    )

    fun accentFor(skin: AppSkin): Color = when (skin) {
        AppSkin.INS -> Color(0xFFF43F6E)
        AppSkin.X -> Color(0xFF1D9BF0)
        AppSkin.TIKTOK -> Color(0xFFFE2C55)
        AppSkin.SUNSET -> Color(0xFFFF5E3A)
        AppSkin.MINT -> Color(0xFF00A37A)
        AppSkin.OCEAN -> Color(0xFF3A5BFF)
    }

    fun tileForeground(kind: String, isDark: Boolean, completed: Boolean = false): Color = when (kind) {
        "weight" -> if (isDark) Color(0xFF4ADE80) else Color(0xFF188656)
        "volume" -> if (isDark) Color(0xFFFACC15) else Color(0xFF6B8E1A)
        "pr" -> if (isDark) Color(0xFFFB923C) else Color(0xFFD06A14)
        "streak" -> if (isDark) Color(0xFFFB923C) else Color(0xFFD96B00)
        "supplements" -> if (completed) {
            if (isDark) Color(0xFF4ADE80) else Color(0xFF188656)
        } else {
            if (isDark) Color(0xFF60A5FA) else Color(0xFF2268D8)
        }
        "sleep" -> if (isDark) Color(0xFFC084FC) else Color(0xFF6448C4)
        "steps" -> if (isDark) Color(0xFFFB923C) else Color(0xFFD06A14)
        "diet" -> if (isDark) Color(0xFF38BDF8) else Color(0xFF2268D8)
        else -> Color(0xFFF43F6E)
    }

    fun tileSurface(kind: String, isDark: Boolean, fallbackSurfaceContainer: Color): Color {
        if (isDark) {
            val tint = tileForeground(kind, isDark = true)
            return lerp(fallbackSurfaceContainer, tint, 0.08f)
        }
        return when (kind) {
            "weight" -> Color(0xFFE7F4EE)
            "volume" -> Color(0xFFF0F5E0)
            "pr" -> Color(0xFFFBEFE6)
            "streak" -> Color(0xFFFDF2E4)
            "supplements" -> Color(0xFFEBF0FA)
            "sleep" -> Color(0xFFF1EDFC)
            "steps" -> Color(0xFFFCF1E6)
            "diet" -> Color(0xFFE9F3FB)
            else -> fallbackSurfaceContainer
        }
    }

    val PetalColors: Map<String, Color> = mapOf(
        "胸" to Color(0xFFFF2D55),
        "肩" to Color(0xFFFF9F0A),
        "背" to Color(0xFFFFD60A),
        "腿" to Color(0xFF30D158),
        "手臂" to Color(0xFF40C8E0),
        "腹肌" to Color(0xFFBF5AF2)
    )
}

val LocalXtPalette = staticCompositionLocalOf {
    buildPalette(isDark = true, skin = AppSkin.INS)
}

val LocalIsChinese = staticCompositionLocalOf {
    Locale.getDefault().language.startsWith("zh")
}

fun buildPalette(isDark: Boolean, skin: AppSkin): XtPalette {
    val seed = XtColors.accentFor(skin)
    return if (isDark) {
        val primary = lerp(seed, Color.White, 0.14f)
        val bg = Color(0xFF100E11)
        val surfaceContainer = lerp(Color(0xFF1D1B20), seed, 0.055f)
        val surfaceContainerHigh = lerp(Color(0xFF28252C), seed, 0.085f)
        val primaryContainer = lerp(Color(0xFF2B2127), seed, 0.34f)
        val onPrimaryContainer = lerp(seed, Color.White, 0.80f)
        val secondaryContainer = lerp(Color(0xFF2B2830), seed, 0.16f)
        val onSecondaryContainer = lerp(seed, Color.White, 0.85f)
        XtPalette(
            isDark = true,
            skin = skin,
            accent = primary,
            onAccent = Color.White,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            bg = bg,
            card = surfaceContainer,
            cardHigh = surfaceContainerHigh,
            cardBorder = Color.White.copy(alpha = 0.09f),
            divider = lerp(Color(0xFF3A363F), seed, 0.08f),
            textPrimary = Color(0xFFF3EFF4),
            textSecondary = Color(0xFFB8B0BE),
            textTertiary = Color(0xFF7D7685),
            inputBg = surfaceContainerHigh,
            inputBorder = lerp(Color(0xFF514B57), seed, 0.12f),
            trendUp = Color(0xFF4ADE80),
            trendDown = Color(0xFFFF6B6B),
            ambientMint = Color.Transparent,
            ambientCream = Color.Transparent
        )
    } else {
        val primary = lerp(seed, Color(0xFF1B0A10), 0.08f)
        val bg = lerp(Color(0xFFFAF8FA), seed, 0.018f)
        val surfaceContainer = lerp(Color(0xFFF3EFF4), seed, 0.048f)
        val surfaceContainerHigh = lerp(Color(0xFFECE6EE), seed, 0.075f)
        val primaryContainer = lerp(Color.White, seed, 0.18f)
        val onPrimaryContainer = lerp(seed, Color.Black, 0.56f)
        val secondaryContainer = lerp(Color(0xFFEDE7F0), seed, 0.12f)
        val onSecondaryContainer = lerp(seed, Color.Black, 0.52f)
        XtPalette(
            isDark = false,
            skin = skin,
            accent = primary,
            onAccent = Color.White,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            bg = bg,
            card = surfaceContainer,
            cardHigh = surfaceContainerHigh,
            cardBorder = Color.Black.copy(alpha = 0.06f),
            divider = lerp(Color(0xFFDCD5E0), seed, 0.07f),
            textPrimary = Color(0xFF1A171D),
            textSecondary = Color(0xFF5D5664),
            textTertiary = Color(0xFF8B8393),
            inputBg = surfaceContainerHigh,
            inputBorder = lerp(Color(0xFFC5BCCB), seed, 0.12f),
            trendUp = Color(0xFF1E9E52),
            trendDown = Color(0xFFD93025),
            ambientMint = Color.Transparent,
            ambientCream = Color.Transparent
        )
    }
}

private fun buildM3ColorScheme(p: XtPalette): ColorScheme {
    return if (p.isDark) {
        darkColorScheme(
            primary = p.accent,
            onPrimary = p.onAccent,
            primaryContainer = p.primaryContainer,
            onPrimaryContainer = p.onPrimaryContainer,
            secondary = p.accent,
            onSecondary = p.onAccent,
            secondaryContainer = p.secondaryContainer,
            onSecondaryContainer = p.onSecondaryContainer,
            background = p.bg,
            onBackground = p.textPrimary,
            surface = p.bg,
            onSurface = p.textPrimary,
            surfaceVariant = p.cardHigh,
            onSurfaceVariant = p.textSecondary,
            surfaceContainerLowest = Color(0xFF0A090B),
            surfaceContainerLow = lerp(p.bg, p.card, 0.5f),
            surfaceContainer = p.card,
            surfaceContainerHigh = p.cardHigh,
            surfaceContainerHighest = lerp(p.cardHigh, Color.White, 0.05f),
            outline = p.inputBorder,
            outlineVariant = p.divider,
            error = p.trendDown
        )
    } else {
        lightColorScheme(
            primary = p.accent,
            onPrimary = p.onAccent,
            primaryContainer = p.primaryContainer,
            onPrimaryContainer = p.onPrimaryContainer,
            secondary = p.accent,
            onSecondary = p.onAccent,
            secondaryContainer = p.secondaryContainer,
            onSecondaryContainer = p.onSecondaryContainer,
            background = p.bg,
            onBackground = p.textPrimary,
            surface = p.bg,
            onSurface = p.textPrimary,
            surfaceVariant = p.cardHigh,
            onSurfaceVariant = p.textSecondary,
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = lerp(p.bg, p.card, 0.55f),
            surfaceContainer = p.card,
            surfaceContainerHigh = p.cardHigh,
            surfaceContainerHighest = lerp(p.cardHigh, Color.Black, 0.04f),
            outline = p.inputBorder,
            outlineVariant = p.divider,
            error = p.trendDown
        )
    }
}

private val XtTypography = Typography(
    displaySmall = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal),
    labelSmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun XTrainingTheme(
    appearance: AppearanceMode = AppearanceMode.SYSTEM,
    skin: AppSkin = AppSkin.INS,
    forceDark: Boolean? = null,
    forceChinese: Boolean? = null,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = forceDark ?: when (appearance) {
        AppearanceMode.SYSTEM -> systemDark
        AppearanceMode.LIGHT -> false
        AppearanceMode.DARK -> true
    }
    val palette = buildPalette(isDark = isDark, skin = skin)
    val isChinese = forceChinese ?: Locale.getDefault().language.startsWith("zh")

    CompositionLocalProvider(
        LocalXtPalette provides palette,
        LocalIsChinese provides isChinese
    ) {
        MaterialTheme(
            colorScheme = buildM3ColorScheme(palette),
            typography = XtTypography,
            content = content
        )
    }
}
