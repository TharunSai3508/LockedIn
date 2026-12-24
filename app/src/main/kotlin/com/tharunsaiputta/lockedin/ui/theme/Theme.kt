package com.tharunsaiputta.lockedin.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.tharunsaiputta.lockedin.R

/** The design tokens from plan section 7. */
object Palette {
    val Background = Color(0xFF0E1116)
    val Surface = Color(0xFF161B22)
    val Raised = Color(0xFF1C2128)
    val Trace = Color(0xFF0A0D11)
    val Border = Color(0xFF30363D)
    val SoftBorder = Color(0xFF21262D)

    val Text = Color(0xFFE6EDF3)
    val Body = Color(0xFFC9D1D9)
    val Muted = Color(0xFF8B949E)

    /** The person and the game's own actions. */
    val Human = Color(0xFFF5A524)
    val OnHuman = Color(0xFF1A1206)

    /** Whoever calls the functions. */
    val Agent = Color(0xFF4CC2FF)
    val OnAgent = Color(0xFF04131D)

    val Error = Color(0xFFFF7B72)
    val Success = Color(0xFF3FB950)

    val Lab = Human
    val Manor = Color(0xFFC792EA)
    val Spaceship = Color(0xFF3DDC97)
}

// Screens from other modules can only reach the tokens through the theme, so each one they need has a role here.
private val LockedInColors = darkColorScheme(
    primary = Palette.Human,
    onPrimary = Palette.OnHuman,
    secondary = Palette.Agent,
    onSecondary = Palette.OnAgent,
    tertiary = Palette.Success,
    background = Palette.Background,
    onBackground = Palette.Text,
    surface = Palette.Surface,
    onSurface = Palette.Text,
    surfaceContainerLowest = Palette.Trace,
    surfaceContainerHigh = Palette.Raised,
    onSurfaceVariant = Palette.Muted,
    outline = Palette.Border,
    outlineVariant = Palette.SoftBorder,
    error = Palette.Error,
)

private fun family(resource: Int, vararg weights: Int) = FontFamily(
    weights.map { Font(resource, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it))) },
)

private val SpaceGrotesk = family(R.font.space_grotesk, 700)
private val Inter = family(R.font.inter, 400, 500, 600)
private val JetBrainsMono = family(R.font.jetbrains_mono, 400, 600)

/** The text styles of the design, by role. */
object Type {
    val Display = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 40.sp, lineHeight = 1.05.em)
    val Headline = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 1.15.em)
    val Number = Headline.copy(fontSize = 26.sp)
    val Title = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 1.25.em)

    val Body = TextStyle(fontFamily = Inter, fontSize = 14.sp, lineHeight = 1.5.em)
    val Button = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 14.sp)
    val MainButton = Button.copy(fontWeight = FontWeight.SemiBold)
    val Name = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 1.25.em)
    val Small = TextStyle(fontFamily = Inter, fontSize = 12.sp, lineHeight = 1.4.em)
    val Label = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, letterSpacing = 1.sp)

    val Code = TextStyle(fontFamily = JetBrainsMono, fontSize = 12.sp, lineHeight = 1.45.em)
    val CodeSmall = Code.copy(fontSize = 11.sp)
    val CodeBold = Code.copy(fontWeight = FontWeight.SemiBold)
    val Timer = CodeBold.copy(fontSize = 15.sp)
    val Eyebrow = CodeBold.copy(fontSize = 13.sp, letterSpacing = 3.sp)
}

/** The design is dark only. */
@Composable
fun LockedInTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LockedInColors,
        typography = Typography(
            bodyLarge = Type.Body,
            bodyMedium = Type.Body,
            bodySmall = Type.Small,
            labelLarge = Type.Button,
            labelMedium = Type.Label,
            labelSmall = Type.Code,
            headlineSmall = Type.Title,
        ),
        content = content,
    )
}
