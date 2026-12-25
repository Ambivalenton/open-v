// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.*

/*
 * The input surfaces of the pages (start chip, destination field, date and time, "Abfahrt | Ankunft") in the design's
 * own construction. They are filled fields everywhere; designs that build with contours also draw theirs here, so a
 * field and a card of the same design look made of the same material.
 */

/** Contour of an input field, or null where the design's fields are plain fills. */
@Composable fun fieldBorder():BorderStroke? {
    val scheme=MaterialTheme.colorScheme
    val frame=appFrame()
    if(frame.language!=ThemeLanguage.STANDARD) return when(frame.language) {
        ThemeLanguage.NEO_BRUTAL->BorderStroke(2.dp,scheme.outline)
        ThemeLanguage.OUTLINE,ThemeLanguage.SOFT_RELIEF,ThemeLanguage.BENTO,ThemeLanguage.JAPANDI,ThemeLanguage.GLOW_EDGE->frame.border
        else->null
    }
    val ink=languageInk()
    return when(ink.language) {
        DesignLanguage.BRUTAL,DesignLanguage.PIXEL->BorderStroke(2.dp,scheme.onSurface)
        DesignLanguage.INK->BorderStroke(1.25.dp,scheme.onSurface)
        DesignLanguage.EDITORIAL->BorderStroke(.8.dp,scheme.onSurface.copy(alpha=.38f))
        DesignLanguage.TERMINAL,DesignLanguage.NEON->BorderStroke(1.dp,scheme.primary.copy(alpha=.55f))
        DesignLanguage.ORNATE->BorderStroke(1.dp,ornateGilt(ornateMetal(scheme.primary,scheme.secondary)))
        DesignLanguage.OUTLINE,DesignLanguage.GLASS,DesignLanguage.CHROME,DesignLanguage.PEARL,DesignLanguage.GLAZE,DesignLanguage.SKY->ink.border()
        else->null
    }
}

/** The same contour as one colour, for Material text fields: they draw their line themselves, around the floating label. */
@Composable fun fieldLineColor():Color {
    val border=fieldBorder() ?: return Color.Transparent
    val scheme=MaterialTheme.colorScheme
    if(appFrame().language==ThemeLanguage.SOFT_RELIEF) return scheme.outline.copy(alpha=.22f)
    return (border.brush as? SolidColor)?.value
        ?: if(languageInk().language==DesignLanguage.ORNATE) ornateMetal(scheme.primary,scheme.secondary) else scheme.outline.copy(alpha=.35f)
}

/** Draws [border] just inside [shape], above the field's fill and content. */
fun Modifier.fieldContour(border:BorderStroke?,shape:Shape):Modifier=if(border==null) this else drawWithContent {
    drawContent()
    val path=Path().apply {addOutline(shape.createOutline(size,layoutDirection,this@drawWithContent))}
    clipPath(path) {drawPath(path,border.brush,style=Stroke(border.width.toPx()*2f))}
}

/** Contour of the design, and the raised edge of "Sanftes Relief", on an input field. */
@Composable fun Modifier.appField(shape:Shape):Modifier {
    val frame=appFrame()
    val raised=(frame.shadow as? ReliefShadow)?.let {frame.copy(shadow=it.copy(distance=3.dp))}
    return (if(raised!=null) appFrameShadow(raised,shape) else this).fieldContour(fieldBorder(),shape)
}
