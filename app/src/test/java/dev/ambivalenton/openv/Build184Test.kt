// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.ui.components.*
import dev.ambivalenton.openv.ui.screens.InfoHelpContent
import dev.ambivalenton.openv.ui.screens.LegalDocumentSheet
import dev.ambivalenton.openv.ui.theme.OpenVTheme
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Build 184 · the Ambivalenton mark on the info page and in the imprint, and the links after the repository rename. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build184Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun capture(name: String) = compose.runOnIdle {
        val view = android.view.inspector.WindowInspector.getGlobalWindowViews().lastOrNull { it.isShown && it.width > 0 && it.height > 0 }
            ?: compose.activity.window.decorView
        val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(image))
        val file = File("../audit/build184/$name.png"); file.parentFile!!.mkdirs()
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }; image.recycle()
    }

    private fun infoPage(settings: AppSettings) = compose.setContent { OpenVTheme(settings) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                InfoHelpContent({}, {}, {}, {}, {})
            }
        }
    } }

    @Test fun theInfoPageEndsWithTheMarkThatOpensThePublishersPage() {
        infoPage(AppSettings(quietMode = true))
        val mark = compose.onNodeWithTag("ambivalenton-wordmark-info").performScrollTo().assertIsDisplayed()
        val node = mark.fetchSemanticsNode()
        assertEquals(listOf("Ambivalenton"), node.config.getOrNull(SemanticsProperties.ContentDescription))
        assertEquals("Webseite von Ambivalenton öffnen", node.config.getOrNull(SemanticsActions.OnClick)?.label)
        // A logo, not body text: one word for TalkBack, no separate "A" and "mbivalenton".
        compose.onNodeWithText("mbivalenton", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Entwickelt von").assertIsDisplayed()
        // Large enough to tap, and the letters fit on a narrow phone.
        assertTrue(node.boundsInRoot.height / node.layoutInfo.density.density >= 48f)
        capture("info-light")
        mark.performClick()
        val started = shadowOf(compose.activity.application).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, started.action)
        assertEquals("https://ambivalenton.github.io/", started.dataString)
    }

    @Test fun theMarkReadsOnADarkPage() {
        infoPage(AppSettings(quietMode = true, themeMode = ThemeMode.DARK))
        compose.onNodeWithTag("ambivalenton-wordmark-info").performScrollTo().assertIsDisplayed()
        capture("info-dark")
    }

    @Test fun theImprintOpensWithTheMark() {
        compose.setContent { OpenVTheme(AppSettings(quietMode = true)) { LegalDocumentSheet("legal") {} } }
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("ambivalenton-wordmark-legal").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("ambivalenton-wordmark-legal").assertIsDisplayed().assertHasClickAction()
        capture("imprint")
        // Only the imprint carries it; the other documents stay as they were.
    }

    @Test fun otherDocumentsHaveNoMark() {
        compose.setContent { OpenVTheme(AppSettings(quietMode = true)) { LegalDocumentSheet("privacy") {} } }
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("help-document-list").fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithTag("ambivalenton-wordmark-legal").assertCountEquals(0)
    }

    @Test fun theLogoIsOpaqueInsideWithItsMeasuredProportions() {
        val options = BitmapFactory.Options().apply { inScaled = false }
        val logo = BitmapFactory.decodeResource(compose.activity.resources, R.drawable.ambivalenton_logo, options)
        assertEquals(AMBIVALENTON_LOGO_WIDTH_EM / AMBIVALENTON_LOGO_HEIGHT_EM, logo.width.toFloat() / logo.height, .01f)
        // The supplied file kept the pastel body at about 20 % opacity; on dark pages it vanished. The legs are solid now.
        val leg = logo.getPixel((logo.width * .2f).toInt(), (logo.height * .62f).toInt())
        assertEquals(255, android.graphics.Color.alpha(leg))
        // The counter of the A and the corners stay transparent.
        assertEquals(0, android.graphics.Color.alpha(logo.getPixel(logo.width / 2, (logo.height * .3f).toInt())))
        assertEquals(0, android.graphics.Color.alpha(logo.getPixel(2, 2)))
        logo.recycle()
    }

    @Test fun linksFollowTheRenamedRepository() {
        assertEquals("https://ambivalenton.github.io/open-v/privacy/", AppPublication.privacyUrl)
        assertEquals("https://github.com/Ambivalenton/open-v", AppPublication.sourceCodeUrl)
        assertEquals("https://ambivalenton.github.io/", AppPublication.publisherWebsite)
        for (asset in listOf("legal/privacy.txt", "legal/en/privacy.txt")) {
            val text = compose.activity.assets.open(asset).bufferedReader().use { it.readText() }
            assertFalse(asset, "openv-release" in text)
            assertTrue(asset, "ambivalenton.github.io/open-v/privacy/" in text)
        }
    }
}
