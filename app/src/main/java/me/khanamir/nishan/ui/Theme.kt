package me.khanamir.nishan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.khanamir.nishan.R

val Mukta = FontFamily(Font(R.font.mukta_regular), Font(R.font.mukta_semibold, FontWeight.SemiBold), Font(R.font.mukta_bold, FontWeight.Bold))
val Rajdhani = FontFamily(Font(R.font.rajdhani_semibold, FontWeight.SemiBold), Font(R.font.rajdhani_bold, FontWeight.Bold))

/** The camera is always dark so the picture is judged correctly. */
object Cam {
    val bg = Color(0xFF0B1316); val panel = Color(0xFF16252A); val line = Color(0xFF2B3F45)
    val text = Color(0xFFEDF3F2); val dim = Color(0xFFA3B5B8); val orange = Color(0xFFFF6A2B)
    val good = Color(0xFF6FD3A0); val warn = Color(0xFFFFC857)
}

private val light = lightColorScheme(
    primary = Color(0xFF0E5A62), onPrimary = Color.White, primaryContainer = Color(0xFFD2E8E8), onPrimaryContainer = Color(0xFF0A3B41),
    secondary = Color(0xFFC2410C), onSecondary = Color.White, secondaryContainer = Color(0xFFD2E8E8), onSecondaryContainer = Color(0xFF0A3B41),
    background = Color(0xFFF1F5F3), onBackground = Color(0xFF13262C), surface = Color(0xFFF1F5F3), onSurface = Color(0xFF13262C),
    surfaceVariant = Color(0xFFE1E9E7), onSurfaceVariant = Color(0xFF4A5E64), surfaceContainer = Color.White, surfaceContainerLow = Color.White,
    surfaceContainerHigh = Color.White, surfaceContainerHighest = Color(0xFFE1E9E7), outline = Color(0xFF7B8E92), outlineVariant = Color(0xFFCBD7D5), error = Color(0xFFB3261E))
private val dark = darkColorScheme(
    primary = Color(0xFF86D0D2), onPrimary = Color(0xFF06363B), primaryContainer = Color(0xFF1E4A50), onPrimaryContainer = Color(0xFFD2E8E8),
    secondary = Color(0xFFFF9466), onSecondary = Color(0xFF47160A), secondaryContainer = Color(0xFF1E4A50), onSecondaryContainer = Color(0xFFD2E8E8),
    background = Color(0xFF0F1A1E), onBackground = Color(0xFFE8EFEE), surface = Color(0xFF0F1A1E), onSurface = Color(0xFFE8EFEE),
    surfaceVariant = Color(0xFF22343A), onSurfaceVariant = Color(0xFFABBDC0), surfaceContainer = Color(0xFF17262B), surfaceContainerLow = Color(0xFF17262B),
    surfaceContainerHigh = Color(0xFF1C2D33), surfaceContainerHighest = Color(0xFF22343A), outline = Color(0xFF7B8E92), outlineVariant = Color(0xFF2B3F45))

private fun st(size: Int, line: Int, w: FontWeight = FontWeight.Normal) = TextStyle(fontFamily = Mukta, fontSize = size.sp, lineHeight = line.sp, fontWeight = w)
private val type = Typography(
    headlineMedium = st(26, 32, FontWeight.Bold), headlineSmall = st(22, 28, FontWeight.Bold), titleLarge = st(20, 26, FontWeight.Bold),
    titleMedium = st(17, 23, FontWeight.SemiBold), titleSmall = st(15, 20, FontWeight.SemiBold), bodyLarge = st(16, 23), bodyMedium = st(15, 21),
    bodySmall = st(13, 18), labelLarge = st(15, 20, FontWeight.SemiBold), labelMedium = st(13, 17, FontWeight.SemiBold), labelSmall = st(12, 16, FontWeight.SemiBold))

@Composable fun NishanTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = if (isSystemInDarkTheme()) dark else light, typography = type,
    shapes = Shapes(small = RoundedCornerShape(8.dp), medium = RoundedCornerShape(12.dp), large = RoundedCornerShape(16.dp)), content = content)

@Composable fun Bar(title: String, onBack: () -> Unit, sub: String? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        actions()
    }
}

/** A row of choices where exactly one is on. */
@Composable fun <T> Choice(options: List<T>, value: T, label: (T) -> String, modifier: Modifier = Modifier, onPick: (T) -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(modifier.clip(RoundedCornerShape(10.dp)).background(c.surfaceVariant).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (o in options) {
            val on = o == value
            Box(Modifier.weight(1f).heightIn(min = 42.dp).clip(RoundedCornerShape(8.dp)).background(if (on) c.primary else Color.Transparent)
                .clickable(role = Role.RadioButton) { onPick(o) }.semantics { selected = on }.padding(horizontal = 6.dp, vertical = 8.dp), Alignment.Center) {
                Text(label(o), style = MaterialTheme.typography.labelLarge, color = if (on) c.onPrimary else c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
