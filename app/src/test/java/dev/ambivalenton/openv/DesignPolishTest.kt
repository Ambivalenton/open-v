// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.app.Application
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import dev.ambivalenton.openv.color.utilities.Hct
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.ui.components.clearCapsule
import dev.ambivalenton.openv.ui.components.destinationTones
import dev.ambivalenton.openv.ui.components.selectionTone
import dev.ambivalenton.openv.ui.components.themeSwatches
import dev.ambivalenton.openv.ui.screens.clockFill
import dev.ambivalenton.openv.ui.theme.*
import kotlin.math.abs
import kotlin.math.min
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The finish shared by all designs: readable capsules and warnings, clean colours, shadows without rings. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DesignPolishTest {
    private fun hct(c: Color) = Hct.fromInt(c.toArgb())

    @Test fun warningsStayReadableAndRedInEveryDesign() {
        val weak = mutableListOf<String>()
        for (theme in AppTheme.entries) {
            val s = appThemeScheme(theme)
            val ratio = contrastRatio(s.onErrorContainer, s.errorContainer.compositeOver(s.background))
            if (ratio < 4.4) weak += "${theme.name}: $ratio"
            if (s.errorContainer.red < s.errorContainer.blue && s.errorContainer.red < s.errorContainer.green) weak += "${theme.name}: not a warning"
        }
        assertTrue(weak.joinToString("\n"), weak.isEmpty())
    }

    @Test fun capsuleLabelsAreReadableInEveryDesign() {
        val weak = mutableListOf<String>()
        for (theme in AppTheme.entries) {
            val s = appThemeScheme(theme)
            val bar = s.surfaceContainerHigh.compositeOver(s.background)
            destinationTones(3, bar, theme.language, false, listOf(s.primary, s.tertiary, s.secondary),
                listOf(s.primaryContainer, s.tertiaryContainer, s.secondaryContainer), themeSwatches(theme)).forEachIndexed { i, tone ->
                val ratio = contrastRatio(tone.ink, tone.fill.compositeOver(bar))
                if (ratio < 4.4) weak += "${theme.name} $i: $ratio"
            }
        }
        assertTrue(weak.joinToString("\n"), weak.isEmpty())
    }

    @Test fun theChosenSideOfASwitchStandsOutInEveryDesign() {
        val weak = mutableListOf<String>()
        for (theme in AppTheme.entries) {
            val s = appThemeScheme(theme)
            if (s.primaryContainer == s.surfaceContainerHigh) continue // drawn with an outline instead
            val bar = s.surfaceContainerHigh.compositeOver(s.background)
            val tone = selectionTone(bar, s.primaryContainer.compositeOver(s.background), s.primary)
            if (contrastRatio(tone.fill, bar) < 1.3) weak += "${theme.name}: fill ${contrastRatio(tone.fill, bar)}"
            if (contrastRatio(tone.ink, tone.fill) < 4.4) weak += "${theme.name}: ink ${contrastRatio(tone.ink, tone.fill)}"
        }
        assertTrue(weak.joinToString("\n"), weak.isEmpty())
    }

    @Test fun aYellowCapsuleOnABlueBarStaysYellow() {
        val yellow = Color(0xFFFFD600); val blue = Color(0xFF1B3FAB)
        val capsule = hct(clearCapsule(blue, yellow, true))
        val turn = abs(capsule.hue - hct(yellow).hue).let { min(it, 360 - it) }
        assertTrue("hue moved by $turn", turn < 12)
        assertTrue("chroma ${capsule.chroma}", capsule.chroma > 30)
    }

    @Test fun shadowsOnDarkGroundAreDarkNotGlowing() {
        val accent = Color(0xFFFF7AC6)
        assertTrue(relativeLuminance(tintedShade(accent, true)) < .02)
        assertTrue(relativeLuminance(tintedShade(accent, false)) > relativeLuminance(tintedShade(accent, true)))
    }

    @Test fun aWiderShadowGetsMoreCopiesWithinBounds() {
        assertEquals(6, frameShadowSteps(0f))
        assertTrue(frameShadowSteps(24f) > frameShadowSteps(12f))
        assertEquals(18, frameShadowSteps(400f))
    }

    @Test fun timeCapsulesStandOutFromTheirCard() {
        val pale = Color(0xFFF4F7FB)
        assertTrue(contrastRatio(clockFill(pale, Color(0xFF3B78C9), false), pale) >= 1.2)
        // A strong accent keeps its light tint.
        val strong = clockFill(Color.White, Color.Black, false)
        assertEquals(androidx.compose.ui.graphics.lerp(Color.White, Color.Black, .14f), strong)
    }
}
