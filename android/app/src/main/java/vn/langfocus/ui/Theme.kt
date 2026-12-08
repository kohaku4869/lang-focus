package vn.langfocus.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Same palette as the desktop app: neutral dark, one accent, no gradients. */
object C {
    val bg = Color(0xFF111113)
    val panel = Color(0xFF18181B)
    val panel2 = Color(0xFF1F1F23)
    val border = Color(0xFF27272A)
    val borderStrong = Color(0xFF34343A)
    val text = Color(0xFFEDEDEF)
    val text2 = Color(0xFFA1A1AA)
    val text3 = Color(0xFF71717A)
    val accent = Color(0xFF5B6EE1)
    val accentSoft = Color(0x245B6EE1)
    val success = Color(0xFF3FA877)
    val successSoft = Color(0x1F3FA877)
    val warning = Color(0xFFD29A3A)
    val warningText = Color(0xFFE8C27E)
    val warningSoft = Color(0x1FD29A3A)
    val danger = Color(0xFFE5484D)
    val dangerText = Color(0xFFF08A8D)
    val dangerSoft = Color(0x1FE5484D)
}

private val scheme = darkColorScheme(
    primary = C.accent,
    onPrimary = Color.White,
    secondary = C.accent,
    background = C.bg,
    onBackground = C.text,
    surface = C.panel,
    onSurface = C.text,
    surfaceVariant = C.panel2,
    onSurfaceVariant = C.text2,
    surfaceContainer = C.panel,
    surfaceContainerHigh = C.panel2,
    surfaceContainerLow = Color(0xFF0C0C0E),
    outline = C.borderStrong,
    outlineVariant = C.border,
    error = C.danger,
    secondaryContainer = C.panel2,
    onSecondaryContainer = C.text,
)

private val type = Typography(
    headlineSmall = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    bodySmall = TextStyle(fontSize = 12.5.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun LangTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = scheme, typography = type, content = content)
