// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.BuildConfig
import dev.ambivalenton.openv.R
import dev.ambivalenton.openv.data.model.AppPublication
import dev.ambivalenton.openv.data.model.TimetableServices
import dev.ambivalenton.openv.launcher.LauncherIconManager
import dev.ambivalenton.openv.localization.tr
import dev.ambivalenton.openv.ui.components.*
import dev.ambivalenton.openv.ui.components.AppText as Text
import dev.ambivalenton.openv.ui.theme.appCorner

/**
 * The page introduces the app (symbol, version, promises), then lists help, taking part and legal texts openly:
 * nothing has to be unfolded to be found. An arrow opens a text in the app, the outward arrow leaves the app.
 */
@Composable
internal fun InfoHelpContent(onDocument: (String) -> Unit, onGlossary: () -> Unit,
                             onTutorials: () -> Unit, onSetup: () -> Unit, onEasterEgg: () -> Unit) {
    val context = LocalContext.current
    AboutHeader(onEasterEgg)
    HelpGroup(tr("Hilfe & Anleitungen")) {
        HelpEntry(R.drawable.ic_help_guide, tr("So nutzt du Öpen-V"),
            tr("Schritt für Schritt vom ersten Favoriten bis zur Reisebegleitung."), "help-open-guide") { onDocument("help") }
        HelpEntry(R.drawable.ic_help_glossary, tr("Begriffe kurz erklärt"), tr("Das kleine Wörterbuch zur App."),
            "help-open-glossary", action = onGlossary)
        HelpEntry(R.drawable.ic_help_reach, tr("Wo funktioniert Öpen-V?"),
            tr("Haltestellen deutschlandweit, Fahrplan und Echtzeit vom %1\$s.", TimetableServices.active.shortName),
            "help-open-coverage") { onDocument("coverage") }
    }
    SettingsDisclosure(tr("Noch einmal entdecken"), "help-restart", tr("Bedienhinweise und Einrichtung")) {
        TextButton(onTutorials) { Text(tr("Bedienhinweise erneut zeigen")) }
        TextButton(onSetup) { Text(tr("Einrichtung erneut öffnen")) }
    }
    HelpGroup(tr("Mitmachen")) {
        HelpEntry(R.drawable.ic_help_code, tr("Quellcode ansehen"), tr("Offen auf GitHub: lesen, prüfen, verbessern."),
            "help-open-source", external = true) { openPublicationLink(context, AppPublication.sourceCodeUrl) }
        HelpEntry(R.drawable.ic_help_feedback, tr("Fehler melden oder Idee teilen"),
            tr("Öffentlich auf GitHub, bitte ohne persönliche Daten."), "help-open-feedback", external = true) {
            openPublicationLink(context, AppPublication.feedbackUrl)
        }
        HelpEntry(R.drawable.ic_help_mail, tr("Support kontaktieren"), AppPublication.supportEmail, "help-open-support",
            external = true) { openPublicationLink(context, "mailto:" + AppPublication.supportEmail) }
    }
    HelpGroup(tr("Rechtliches")) {
        HelpEntry(R.drawable.ic_help_imprint, tr("Impressum & Nutzung"),
            tr("Wer hinter der App steht und was die Auskunft leisten kann."), "help-open-publisher") { onDocument("legal") }
        HelpEntry(R.drawable.ic_help_privacy, tr("Datenschutzerklärung"),
            tr("Welche Daten auf deinem Gerät bleiben und was Dienste erhalten."), "help-open-privacy") { onDocument("privacy") }
        HelpEntry(R.drawable.ic_help_licence, tr("Lizenzen & Datenquellen"),
            tr("Freie Software, Schriften, Karten und Fahrplandaten."), "help-open-licenses") { onDocument("licenses") }
    }
    // Build 184: the publisher's mark closes the page; a tap opens ambivalenton.github.io.
    Column(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(tr("Entwickelt von"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        AmbivalentonWordmark("info")
        Text(tr("Der Code von Öpen-V steht unter GPL-3.0-or-later. Für Daten und Dienste Dritter gelten eigene Bedingungen."),
            Modifier.widthIn(max = 420.dp).padding(top = 4.dp, bottom = 8.dp).testTag("help-about"), textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The app's symbol as chosen by the person, its name (a tap keeps its secret), the version and what it promises. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AboutHeader(onEasterEgg: () -> Unit) {
    val context = LocalContext.current
    val logo = LocalCurrentAppLogo.current ?: remember(context) { LauncherIconManager(context).current() }
    val ink = MaterialTheme.colorScheme.onPrimaryContainer
    Surface(Modifier.fillMaxWidth().testTag("help-header"), shape = appCorner(28.dp),
        color = MaterialTheme.colorScheme.primaryContainer, contentColor = ink) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                NativeAppLogoImage(logo, 64, null, Modifier.size(64.dp).clip(RoundedCornerShape(28)))
                Column(Modifier.weight(1f)) {
                    Box(Modifier.clickable(role = Role.Button, onClick = onEasterEgg).heightIn(min = 48.dp),
                        contentAlignment = Alignment.CenterStart) {
                        FittedText("Öpen-V", style = MaterialTheme.typography.headlineMedium, color = ink, maxLines = 1)
                    }
                    Text(tr("Version %1\$s · Build %2\$s", BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                        style = MaterialTheme.typography.labelLarge, color = ink)
                }
            }
            Text(tr("Bus und Bahn, so persönlich wie dein Alltag."), style = MaterialTheme.typography.titleMedium, color = ink)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (promise in listOf(tr("Quelloffen"), tr("Werbefrei"), tr("Ohne Konto"), tr("Ohne Tracking")))
                    Surface(shape = appCorner(12.dp), color = Color.Transparent, contentColor = ink,
                        border = BorderStroke(1.dp, ink.copy(alpha = .4f))) {
                        Text(promise, Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelMedium, color = ink)
                    }
            }
        }
    }
}

@Composable
private fun HelpGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    GroupHeading(title, Modifier.padding(top = 10.dp))
    SettingsCard { Column(Modifier.padding(vertical = 6.dp), content = content) }
}

@Composable
private fun HelpEntry(icon: Int, title: String, detail: String, tag: String, external: Boolean = false, action: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val leaves = tr("Öffnet eine andere App")
    Row(Modifier.fillMaxWidth().testTag(tag).clickable(role = Role.Button, onClick = action)
        .heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Surface(Modifier.size(40.dp), shape = appCorner(14.dp), color = colors.secondaryContainer, contentColor = colors.onSecondaryContainer) {
            Box(contentAlignment = Alignment.Center) { AppIcon(icon, null, Modifier.size(22.dp)) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        AppIcon(if (external) R.drawable.ic_external else R.drawable.ic_chevron_right, if (external) leaves else null,
            Modifier.size(20.dp), tint = colors.onSurfaceVariant)
    }
}
