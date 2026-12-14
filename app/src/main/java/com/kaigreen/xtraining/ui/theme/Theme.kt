package com.kaigreen.xtraining.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.kaigreen.xtraining.data.AppSkin
import com.kaigreen.xtraining.data.AppearanceMode
import java.util.Locale

data class XtPalette(
    val isDark: Boolean,
    val skin: AppSkin,
    val accent: Color,
    val onAccent: Color,
    val bg: Color,
    val card: Color,
    val cardBorder: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val inputBg: Color,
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

    val BrandButtonGradient = Brush.horizontalGradient(
        colors = listOf(Color(0xFFFF4D6D), Color(0xFFF43F6E), Color(0xFFFF2D55))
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
        "weight" -> if (isDark) Color(0xFF30D158) else Color(0xFF1F9D68)
        "volume" -> if (isDark) Color(0xFFFFD60A) else Color(0xFF79A81E)
        "pr" -> if (isDark) Color(0xFFFF9F0A) else Color(0xFFE57A1F)
        "streak" -> if (isDark) Color(0xFFFF9F0A) else Color(0xFFF07C00)
        "supplements" -> if (completed) {
            if (isDark) Color(0xFF30D158) else Color(0xFF1F9D68)
        } else {
            if (isDark) Color(0xFF64D2FF) else Color(0xFF2E7CF6)
        }
        "sleep" -> if (isDark) Color(0xFFBF5AF2) else Color(0xFF6E56CF)
        "steps" -> if (isDark) Color(0xFFFF9F0A) else Color(0xFFE57A1F)
        "diet" -> if (isDark) Color(0xFF64D2FF) else Color(0xFF2E7CF6)
        else -> if (isDark) Color(0xFFF43F6E) else Color(0xFFF43F6E)
    }

    fun tileSurface(kind: String, isDark: Boolean): Color {
        if (isDark) return Color(0xFF1C1C1E)
        return when (kind) {
            "weight" -> Color(0xFFE2F3EC)
            "volume" -> Color(0xFFEDF5D9)
            "pr" -> Color(0xFFFCECE1)
            "streak" -> Color(0xFFFDF1DF)
            "supplements" -> Color(0xFFE8EEF9)
            "sleep" -> Color(0xFFEFEAFF)
            "steps" -> Color(0xFFFDF0E2)
            "diet" -> Color(0xFFE7F2FB)
            else -> Color.White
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
    val accent = XtColors.accentFor(skin)
    return if (isDark) {
        XtPalette(
            isDark = true,
            skin = skin,
            accent = accent,
            onAccent = Color.White,
            bg = Color(0xFF000000),
            card = Color(0xFF1C1C1E),
            cardBorder = Color.White.copy(alpha = 0.08f),
            divider = Color.White.copy(alpha = 0.09f),
            textPrimary = Color(0xFFF5F5F7),
            textSecondary = Color(0xFFA0A0A8),
            textTertiary = Color(0xFF6E6E76),
            inputBg = Color.White.copy(alpha = 0.08f),
            inputBorder = Color.White.copy(alpha = 0.14f),
            trendUp = Color(0xFF30D158),
            trendDown = Color(0xFFFF453A),
            ambientMint = Color(0xFF224A38).copy(alpha = 0.24f),
            ambientCream = Color(0xFF5C1D2E).copy(alpha = 0.26f)
        )
    } else {
        XtPalette(
            isDark = false,
            skin = skin,
            accent = accent,
            onAccent = Color.White,
            bg = Color(0xFFF4F3F7),
            card = Color(0xFFFFFFFF),
            cardBorder = Color.Black.copy(alpha = 0.05f),
            divider = Color.Black.copy(alpha = 0.07f),
            textPrimary = Color(0xFF111114),
            textSecondary = Color(0xFF6B6B73),
            textTertiary = Color(0xFF9A9AA3),
            inputBg = Color.Black.copy(alpha = 0.045f),
            inputBorder = Color.Black.copy(alpha = 0.08f),
            trendUp = Color(0xFF34C759),
            trendDown = Color(0xFFFF3B30),
            ambientMint = Color(0xFFBFEAD9).copy(alpha = 0.55f),
            ambientCream = Color(0xFFFCE6D2).copy(alpha = 0.55f)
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

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            background = palette.bg,
            surface = palette.card,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary,
            surfaceVariant = Color(0xFF262629),
            onSurfaceVariant = palette.textSecondary
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            background = palette.bg,
            surface = palette.card,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary,
            surfaceVariant = Color(0xFFEBEAEF),
            onSurfaceVariant = palette.textSecondary
        )
    }

    CompositionLocalProvider(
        LocalXtPalette provides palette,
        LocalIsChinese provides isChinese
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = XtTypography,
            content = content
        )
    }
}
