package com.evansappstudio.doapp.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.evansappstudio.doapp.R
import com.evansappstudio.doapp.alarm.ReminderSource
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Do's colour tokens. [Light] is the design pass; [Dark] keeps the same roles
 * (alarm red only for overdue, nagging and buy; amber catalogue and blue assistant chips)
 * with every text pair at 4.5:1 or better ([DoContrast], checked by DarkThemeContrastTest).
 */
data class DoPalette(
    val ground: Color,
    val ink: Color,
    val secondary: Color,
    val surface: Color,
    val line: Color,
    /** Only for overdue, nagging and the buy button. */
    val alarm: Color,
    val onAlarm: Color,
    val catalogueInk: Color,
    val catalogueGround: Color,
    val assistantInk: Color,
    val assistantGround: Color,
    val youInk: Color,
    val youGround: Color,
    val dark: Boolean,
) {
    /** Text on background pairs that must pass 4.5:1. */
    fun textPairs(): Map<String, Pair<Color, Color>> = mapOf(
        "ink on ground" to (ink to ground),
        "ink on surface" to (ink to surface),
        "secondary on ground" to (secondary to ground),
        "secondary on surface" to (secondary to surface),
        "alarm on ground" to (alarm to ground),
        "alarm on surface" to (alarm to surface),
        "on alarm" to (onAlarm to alarm),
        "catalogue chip" to (catalogueInk to catalogueGround),
        "assistant chip" to (assistantInk to assistantGround),
        "you chip" to (youInk to youGround),
    )

    companion object {
        val Light = DoPalette(
            ground = Color(0xFFF7F8FA),
            ink = Color(0xFF111827),
            secondary = Color(0xFF4B5563),
            surface = Color(0xFFFFFFFF),
            line = Color(0xFFE5E7EB),
            alarm = Color(0xFFC2391B),
            onAlarm = Color(0xFFFFFFFF),
            catalogueInk = Color(0xFF7A3E0B),
            catalogueGround = Color(0xFFFCEFD9),
            assistantInk = Color(0xFF1E4FA0),
            assistantGround = Color(0xFFE8EFFB),
            youInk = Color(0xFF374151),
            youGround = Color(0xFFEEF0F3),
            dark = false,
        )

        val Dark = DoPalette(
            ground = Color(0xFF0F1115),
            ink = Color(0xFFF3F4F6),
            secondary = Color(0xFFB4BAC4),
            surface = Color(0xFF1A1D23),
            line = Color(0xFF2E333B),
            alarm = Color(0xFFFF8A6B),
            onAlarm = Color(0xFF2A0A02),
            catalogueInk = Color(0xFFF7C98A),
            catalogueGround = Color(0xFF3A2610),
            assistantInk = Color(0xFFA9C4F5),
            assistantGround = Color(0xFF16284A),
            youInk = Color(0xFFD1D5DB),
            youGround = Color(0xFF2A2E36),
            dark = true,
        )
    }
}

/** WCAG 2.1 contrast ratio between two opaque colours. */
object DoContrast {
    fun ratio(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    private fun luminance(color: Color): Double {
        fun channel(c: Float): Double {
            val v = c.toDouble()
            return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
    }
}

val LocalDoPalette = staticCompositionLocalOf { DoPalette.Light }

/**
 * The design pass look. Space Grotesk and Inter would need the downloadable-fonts dependency,
 * so headings use the system sans serif in bold with tighter tracking and body text the system
 * sans serif (Spec 14 call 4). Colours read the palette in force, so every screen follows dark mode.
 */
object DoLook {
    val Ground: Color @Composable @ReadOnlyComposable get() = LocalDoPalette.current.ground
    val Ink: Color @Composable @ReadOnlyComposable get() = LocalDoPalette.current.ink
    val Secondary: Color @Composable @ReadOnlyComposable get() = LocalDoPalette.current.secondary
    val Surface: Color @Composable @ReadOnlyComposable get() = LocalDoPalette.current.surface
    val Line: Color @Composable @ReadOnlyComposable get() = LocalDoPalette.current.line

    /** Only for overdue, nagging and the buy button. */
    val Alarm: Color @Composable @ReadOnlyComposable get() = LocalDoPalette.current.alarm
    val OnAlarm: Color @Composable @ReadOnlyComposable get() = LocalDoPalette.current.onAlarm
    val CatalogueInk: Color @Composable @ReadOnlyComposable get() = LocalDoPalette.current.catalogueInk
    val CatalogueGround: Color @Composable @ReadOnlyComposable get() = LocalDoPalette.current.catalogueGround
    val AssistantInk: Color @Composable @ReadOnlyComposable get() = LocalDoPalette.current.assistantInk
    val AssistantGround: Color @Composable @ReadOnlyComposable get() = LocalDoPalette.current.assistantGround

    /** Spec 14: 48dp touch targets. */
    val MinTouch = 48.dp

    private val Heading = FontFamily.SansSerif
    private val Body = FontFamily.SansSerif

    val typography = Typography(
        headlineSmall = TextStyle(fontFamily = Heading, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 32.sp, letterSpacing = (-0.4).sp),
        titleLarge = TextStyle(fontFamily = Heading, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.3).sp),
        titleMedium = TextStyle(fontFamily = Heading, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp, letterSpacing = (-0.1).sp),
        titleSmall = TextStyle(fontFamily = Heading, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
        bodyLarge = TextStyle(fontFamily = Body, fontSize = 16.sp, lineHeight = 22.sp),
        bodyMedium = TextStyle(fontFamily = Body, fontSize = 14.sp, lineHeight = 20.sp),
        bodySmall = TextStyle(fontFamily = Body, fontSize = 13.sp, lineHeight = 18.sp),
        labelLarge = TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
        labelMedium = TextStyle(fontFamily = Body, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    )

    fun colors(palette: DoPalette) = if (palette.dark) {
        darkColorScheme(
            primary = palette.ink,
            onPrimary = palette.ground,
            secondary = palette.secondary,
            background = palette.ground,
            onBackground = palette.ink,
            surface = palette.surface,
            onSurface = palette.ink,
            surfaceVariant = palette.surface,
            onSurfaceVariant = palette.secondary,
            surfaceContainer = palette.surface,
            surfaceContainerHigh = palette.surface,
            surfaceContainerHighest = palette.line,
            outline = palette.line,
            error = palette.alarm,
            onError = palette.onAlarm,
            errorContainer = palette.catalogueGround,
            onErrorContainer = palette.catalogueInk,
            secondaryContainer = palette.line,
            onSecondaryContainer = palette.ink,
        )
    } else {
        lightColorScheme(
            primary = palette.ink,
            onPrimary = Color.White,
            secondary = palette.secondary,
            background = palette.ground,
            onBackground = palette.ink,
            surface = palette.surface,
            onSurface = palette.ink,
            surfaceVariant = palette.ground,
            onSurfaceVariant = palette.secondary,
            outline = palette.line,
            error = palette.alarm,
            onError = palette.onAlarm,
            errorContainer = palette.catalogueGround,
            onErrorContainer = palette.catalogueInk,
            secondaryContainer = palette.youGround,
            onSecondaryContainer = palette.ink,
        )
    }
}

@Composable
fun DoLookTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val palette = if (dark) DoPalette.Dark else DoPalette.Light
    CompositionLocalProvider(LocalDoPalette provides palette) {
        MaterialTheme(colorScheme = DoLook.colors(palette), typography = DoLook.typography, content = content)
    }
}

/** Where a reminder came from: the amber Catalogue chip. */
@Composable
fun CatalogueChip(modifier: Modifier = Modifier) {
    Tag(stringResource(R.string.sysd_chip), DoLook.CatalogueInk, DoLook.CatalogueGround, modifier)
}

/**
 * Spec 14: a reminder row says where it came from (Catalogue, Assistant); your own carry no chip. Spec 17
 * section E: the Catalogue chip follows [catalogueJob], so a renamed job shows as You.
 */
@Composable
fun SourceChip(source: String, catalogueJob: Boolean, modifier: Modifier = Modifier) {
    val palette = LocalDoPalette.current
    when {
        catalogueJob -> CatalogueChip(modifier)
        ReminderSource.fromName(source) == ReminderSource.AGENT ->
            Tag(stringResource(R.string.chip_assistant), palette.assistantInk, palette.assistantGround, modifier)
        // A reminder you added yourself carries no chip: "You" was noise on every card.
        else -> Unit
    }
}

/** True when [SourceChip] draws something: Catalogue and Assistant reminders, not your own. */
fun hasSourceChip(source: String, catalogueJob: Boolean): Boolean =
    catalogueJob || ReminderSource.fromName(source) == ReminderSource.AGENT

@Composable
fun Tag(text: String, ink: Color, ground: Color, modifier: Modifier = Modifier) {
    Surface(color = ground, shape = RoundedCornerShape(6.dp), modifier = modifier) {
        Text(
            text = text,
            color = ink,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

/** Spec 14: the four tabs. */
enum class DoTab { TODAY, ALL, CATALOGUE, SETTINGS }

@Composable
fun tabLabel(tab: DoTab): String = stringResource(
    when (tab) {
        DoTab.TODAY -> R.string.tab_today
        DoTab.ALL -> R.string.tab_all
        DoTab.CATALOGUE -> R.string.tab_catalogue
        DoTab.SETTINGS -> R.string.tab_settings
    },
)

/** The bottom tabs. [settingsBadge] marks Settings when the health check has a warning. */
@Composable
fun DoTabs(selected: DoTab, settingsBadge: Boolean = false, onSelect: (DoTab) -> Unit) {
    Surface(color = DoLook.Surface) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(color = DoLook.Line)
            Row(modifier = Modifier.fillMaxWidth().height(56.dp)) {
                DoTab.entries.forEach { tab ->
                    val isSelected = tab == selected
                    val label = tabLabel(tab)
                    val badged = tab == DoTab.SETTINGS && settingsBadge
                    val said = if (badged) stringResource(R.string.tab_settings_badge) else label
                    TextButton(
                        onClick = { onSelect(tab) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = DoLook.MinTouch)
                            .semantics {
                                role = Role.Tab
                                this.selected = isSelected
                                contentDescription = said
                            },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = if (badged) "$label •" else label,
                                color = if (badged) DoLook.Alarm else if (isSelected) DoLook.Ink else DoLook.Secondary,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }
    }
}
