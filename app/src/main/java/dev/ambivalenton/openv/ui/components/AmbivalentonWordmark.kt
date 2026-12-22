// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.ambivalenton.openv.R
import dev.ambivalenton.openv.data.model.AppPublication
import dev.ambivalenton.openv.localization.tr
import dev.ambivalenton.openv.ui.theme.themeFontFamily

/**
 * Build 184 · the publisher's mark as on ambivalenton.github.io: the ribbon "A" of the Ambivalenton logo
 * stands in for the first letter, followed by "mbivalenton" in the bundled Libre Baskerville (OFL).
 * The proportions were measured on the publisher's page: the A is [AMBIVALENTON_LOGO_HEIGHT_EM] tall and
 * reaches [AMBIVALENTON_LOGO_DROP_EM] below the baseline. The mark keeps its size with the system font
 * scale (it is a logo, read out as one word) and only shrinks when the width runs short.
 * A tap opens the publisher's page in the browser; nothing is loaded before that.
 */
@Composable
internal fun AmbivalentonWordmark(place: String, modifier: Modifier = Modifier, size: Dp = AMBIVALENTON_WORDMARK_SIZE,
                                  color: Color = MaterialTheme.colorScheme.onSurface) {
    val context = LocalContext.current
    val family = themeFontFamily(AMBIVALENTON_FONT) ?: FontFamily.Serif
    val largest = with(LocalDensity.current) { size.toSp() }
    val text = remember { buildAnnotatedString { appendInlineContent(LOGO_ID, "A"); append("mbivalenton") } }
    val logo = remember {
        mapOf(LOGO_ID to InlineTextContent(Placeholder(AMBIVALENTON_LOGO_WIDTH_EM.em, AMBIVALENTON_LOGO_HEIGHT_EM.em,
            PlaceholderVerticalAlign.AboveBaseline)) {
            Image(painterResource(R.drawable.ambivalenton_logo), null, Modifier.fillMaxSize()
                .graphicsLayer { translationY = this.size.height * AMBIVALENTON_LOGO_DROP_EM / AMBIVALENTON_LOGO_HEIGHT_EM })
        })
    }
    val label = tr("Webseite von Ambivalenton öffnen")
    Box(modifier.testTag("ambivalenton-wordmark-$place").clip(MaterialTheme.shapes.medium)
        .clickable(onClickLabel = label, role = Role.Button) { openPublicationLink(context, AppPublication.publisherWebsite) }
        .semantics { contentDescription = "Ambivalenton" }
        .heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
        AppText(text, Modifier.clearAndSetSemantics {}, color = color,
            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = largest, stepSize = .5.sp),
            fontWeight = FontWeight.SemiBold, fontFamily = family, maxLines = 1, softWrap = false, inlineContent = logo)
    }
}

/** Font size of the mark: the letters after the A. */
internal val AMBIVALENTON_WORDMARK_SIZE = 22.dp
internal const val AMBIVALENTON_FONT = "librebaskerville"
/** The cropped logo is 1882 × 1575 px; at 1.72 em tall it is 2.06 em wide. */
internal const val AMBIVALENTON_LOGO_HEIGHT_EM = 1.72f
internal const val AMBIVALENTON_LOGO_WIDTH_EM = AMBIVALENTON_LOGO_HEIGHT_EM * 1882f / 1575f
internal const val AMBIVALENTON_LOGO_DROP_EM = .12f
private const val LOGO_ID = "ambivalenton-a"
