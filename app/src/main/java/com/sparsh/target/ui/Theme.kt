package com.sparsh.target.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparsh.target.data.EntryType

val Canvas = Color(0xFFF8FAFC)
val CardWhite = Color(0xFFFFFFFF)
val Border = Color(0xFFE2E8F0)
val Emerald = Color(0xFF10B981)
val Coral = Color(0xFFEF4444)
val Ink = Color(0xFF0F172A)
val Slate = Color(0xFF475569)

fun typeColor(t: EntryType): Color = if (t == EntryType.REVENUE) Emerald else Coral

private fun TextStyle.tn() = copy(fontFeatureSettings = "tnum")

private val base = Typography()

/** Tabular numerals on every text style, so every figure aligns. */
private val AppTypography = Typography(
    displayLarge = base.displayLarge.tn(), displayMedium = base.displayMedium.tn(), displaySmall = base.displaySmall.tn(),
    headlineLarge = base.headlineLarge.tn(), headlineMedium = base.headlineMedium.tn(), headlineSmall = base.headlineSmall.tn(),
    titleLarge = base.titleLarge.tn(), titleMedium = base.titleMedium.tn(), titleSmall = base.titleSmall.tn(),
    bodyLarge = base.bodyLarge.tn(), bodyMedium = base.bodyMedium.tn(), bodySmall = base.bodySmall.tn(),
    labelLarge = base.labelLarge.tn(), labelMedium = base.labelMedium.tn(), labelSmall = base.labelSmall.tn(),
)

private val Scheme = lightColorScheme(
    primary = Ink, onPrimary = Color.White,
    secondary = Slate, onSecondary = Color.White,
    background = Canvas, onBackground = Ink,
    surface = CardWhite, onSurface = Ink,
    surfaceVariant = Canvas, onSurfaceVariant = Slate,
    surfaceTint = Color.Transparent,
    outline = Border, outlineVariant = Border,
    error = Coral, onError = Color.White,
    surfaceContainer = CardWhite, surfaceContainerHigh = CardWhite, surfaceContainerHighest = CardWhite,
    surfaceContainerLow = CardWhite, surfaceContainerLowest = CardWhite,
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, typography = AppTypography, content = content)
}

@Composable
fun Panel(modifier: Modifier = Modifier, border: Color = Border, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = CardWhite,
        border = BorderStroke(1.dp, border),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(Modifier.padding(14.dp), content = content)
    }
}

@Composable
fun Label(text: String, color: Color = Slate) {
    Text(text, color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp)
}

@Composable
fun Btn(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Ink,
    outlined: Boolean = false,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(10.dp)
    if (outlined) {
        OutlinedButton(
            onClick, modifier, enabled, shape = shape,
            border = BorderStroke(1.dp, if (enabled) color else Border),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = color),
        ) { Text(text, fontWeight = FontWeight.SemiBold) }
    } else {
        Button(
            onClick, modifier, enabled, shape = shape,
            colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White),
        ) { Text(text, fontWeight = FontWeight.SemiBold) }
    }
}
