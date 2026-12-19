// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The measured gap between the lower edge of the screen title (with a source line, if
 * shown) and the rule closing the top bar. Screens that start right below the rule can repeat it, so
 * title, rule and content stand at equal distances.
 */
val LocalScreenTitleGap = compositionLocalOf { 16.dp }

/** Distance (dp) the lowest arrival in the comparison chart keeps above the navigation pill. */
internal val CHART_ABOVE_PILL = 10.dp

/**
 * Build 182 · in minimalist mode the duration row of the comparison chart sits this close below the header (before, it
 * repeated the title gap of at least 18 dp, which left an empty strip). A loading wave makes its own room meanwhile.
 */
internal val MINIMAL_CHART_TOP = 6.dp
