// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.localization.englishStrings
import dev.ambivalenton.openv.ui.theme.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** "Perlmutt & Schiller", "Kintsugi & Keramik" and "Himmel & Horizont": surfaces whose light follows their position. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LivingMaterialTest {
    private val collections = mapOf(AppThemeGroup.PEARL to DesignLanguage.PEARL, AppThemeGroup.KINTSUGI to DesignLanguage.GLAZE,
        AppThemeGroup.SKY to DesignLanguage.SKY)
    private val themes = AppTheme.entries.filter { it.language.living }

    private fun tones(t: AppTheme): LivingTones {
        val s = appThemeScheme(t)
        return LivingTones(t.language, t.dark, s.surfaceContainer, s.primary, s.secondary)
    }

    private fun render(t: AppTheme, origin: Offset, size: Size = Size(360f, 180f)): Bitmap {
        val image = Bitmap.createBitmap(size.width.toInt(), size.height.toInt(), Bitmap.Config.ARGB_8888)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image.asImageBitmap()), size) {
            LivingSurface(tones(t), size, 1f).run { draw(origin, Size(411f, 891f)) }
        }
        return image
    }

    private fun contrast(a: Int, b: Int): Double {
        val la = spreadLuminance(a.toLong() and 0xffffffffL); val lb = spreadLuminance(b.toLong() and 0xffffffffL)
        return (maxOf(la, lb) + .05) / (minOf(la, lb) + .05)
    }

    @Test fun threeCollectionsWithTheirOwnMaterial() {
        val grouped = groupedAppThemes().toMap()
        collections.forEach { (group, language) ->
            val members = grouped.getValue(group)
            assertEquals(group.name, 6, members.size)
            assertTrue(group.name, members.all { it.language == language })
            assertTrue(group.name, members.any { it.dark } && members.any { !it.dark })
            assertEquals(group.name, 6, members.map { it.defaultColors() }.distinct().size)
            assertEquals(group.name, 6, members.map { it.headFont to it.bodyFont }.distinct().size)
            assertNotNull(group.name, englishStrings[group.title]); assertNotNull(group.name, englishStrings[group.description])
        }
        assertEquals(18, themes.size)
        themes.forEach {
            assertNotNull(it.name, englishStrings[it.titleKey]); assertNotNull(it.name, englishStrings[it.detailKey])
            assertTrue(it.name, contrast(it.accent.toInt(), it.surface.toInt()) >= 4.5)
            assertTrue(it.name, contrast(it.secondary.toInt(), it.surface.toInt()) >= 4.5)
        }
    }

    /** Measured on the drawn surface, wherever it stands: text reaches 4.5:1, accents (bold or large) 3.5:1. */
    @Test fun textStaysReadableOnEveryMaterial() {
        themes.forEach { t ->
            val s = appThemeScheme(t)
            for (y in listOf(0f, 300f, 700f)) {
                val image = render(t, Offset(24f, y))
                // The text area: inside the card's 16 dp padding.
                for (py in 16 until 164 step 4) for (px in 16 until 344 step 8) {
                    val under = image.getPixel(px, py)
                    val gold = t.language == DesignLanguage.GLAZE && (px > 270 && py < 56 || px < 72 && py > 132)
                    if (gold) continue
                    assertTrue("${t.name} text at $px,$py/$y", contrast(s.onSurface.toArgb(), under) >= 4.5)
                    assertTrue("${t.name} accent at $px,$py/$y: ${contrast(s.primary.toArgb(), under)}", contrast(s.primary.toArgb(), under) >= 3.5)
                }
            }
        }
    }

    /** The same place gives the same picture; another place moves the light. */
    @Test fun lightFollowsThePositionOnly() {
        listOf(AppTheme.PEARL_OYSTER, AppTheme.GLAZE_COBALT, AppTheme.SKY_ALPENGLOW).forEach { t ->
            val here = render(t, Offset(24f, 200f))
            assertTrue(t.name, here.sameAs(render(t, Offset(24f, 200f))))
            assertFalse(t.name, here.sameAs(render(t, Offset(24f, 420f))))
        }
    }

    /** The film repeats without a seam, so no edge ever runs through a card. */
    @Test fun theFilmHasNoSeam() {
        themes.filter { it.language == DesignLanguage.PEARL }.forEach { t ->
            val field = pearlField(tones(t)).asAndroidBitmap()
            fun step(a: Int, b: Int) = maxOf(kotlin.math.abs(android.graphics.Color.red(a) - android.graphics.Color.red(b)),
                kotlin.math.abs(android.graphics.Color.green(a) - android.graphics.Color.green(b)), kotlin.math.abs(android.graphics.Color.blue(a) - android.graphics.Color.blue(b)))
            for (y in 0 until field.height) assertTrue(t.name, step(field.getPixel(0, y), field.getPixel(field.width - 1, y)) <= 24)
            for (x in 0 until field.width) assertTrue(t.name, step(field.getPixel(x, 0), field.getPixel(x, field.height - 1)) <= 24)
        }
    }

    /** Own colours keep working: the material is derived from the scheme, also from greys. */
    @Test fun anyColoursGiveAMaterial() {
        for (language in collections.values) for (dark in listOf(true, false)) for (c in listOf(Color.Gray, Color.Red, Color.Yellow, Color.Black, Color.White)) {
            val t = LivingTones(language, dark, if (dark) Color(0xFF101010) else Color.White, c, c)
            val size = Size(200f, 140f)
            val image = Bitmap.createBitmap(200, 140, Bitmap.Config.ARGB_8888)
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image.asImageBitmap()), size) {
                LivingSurface(t, size, 1f).run { draw(Offset.Zero, size) }
            }
            assertEquals(255, android.graphics.Color.alpha(image.getPixel(100, 70)))
        }
    }
}
