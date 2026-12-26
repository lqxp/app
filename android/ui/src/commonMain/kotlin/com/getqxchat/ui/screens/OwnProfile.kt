@file:OptIn(ExperimentalLayoutApi::class)

package com.getqxchat.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.CoreFailure
import com.getqxchat.ui.core.OwnProfile
import com.getqxchat.ui.core.ProfileStatus
import com.getqxchat.ui.core.StatusKind
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.theme.Picture
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.SpaceTokens
import kotlinx.coroutines.launch

/** What the editor of our own profile calls; each may throw [CoreFailure], and the core enforces every bound. */
class OwnProfileActions(
    val load: suspend () -> OwnProfile,
    val save: suspend (OwnProfile) -> Unit,
    val banner: suspend () -> ByteArray?,
    val setBanner: suspend (ByteArray?) -> Unit,
)

/** Accent colours offered; the core takes any 0xRRGGBB. */
private val Accents = listOf(0x2090EA, 0x1B7F5C, 0xB3261E, 0xB26A00, 0x7A5C00, 0x00696E)

/**
 * Our profile, as contacts receive it: the card on top changes while one writes below. Name, pronouns, about,
 * accent colour, status, up to 4 links and the banner. Nothing is checked here: the core refuses what is out
 * of bounds and the page says so.
 */
@Composable
fun OwnProfileEditor(actions: OwnProfileActions, modifier: Modifier = Modifier, picture: Picture? = null) {
    val t = LocalStrings.current.ownProfile
    val scope = rememberCoroutineScope()
    var loaded by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var pronouns by remember { mutableStateOf("") }
    var bio by remember { mutableStateOf("") }
    var accent by remember { mutableStateOf<Int?>(null) }
    var status by remember { mutableStateOf<StatusKind?>(null) }
    var statusText by remember { mutableStateOf("") }
    val links = remember { mutableStateListOf<String>() }
    var message by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    var banner by remember { mutableStateOf<ByteArray?>(null) }
    val pick = LocalPlatform.current.pickImage

    LaunchedEffect(Unit) {
        try {
            val p = actions.load()
            name = p.displayName; pronouns = p.pronouns.orEmpty(); bio = p.bio.orEmpty(); accent = p.accent
            status = p.status?.kind; statusText = p.status?.text.orEmpty(); links.clear(); links.addAll(p.links)
            banner = actions.banner()
            loaded = true
        } catch (e: CoreFailure) {
            message = t.refused; failed = true
        }
    }
    if (!loaded) {
        // Loading shows a spinner; a core that cannot read the profile says so instead of a blank sheet.
        Column(modifier.fillMaxWidth().testTag(Tags.OwnProfile), verticalArrangement = Arrangement.spacedBy(SpaceTokens.Medium)) {
            message?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(20.dp).testTag(Tags.OwnProfileMessage)) }
                ?: CircularProgressIndicator(Modifier.padding(20.dp))
        }
        return
    }
    val own = cardSheet(name, picture, accent)
    Column(modifier.fillMaxWidth().testTag(Tags.OwnProfile)) {
        CardTop(name, picture, banner, own, statusText.ifBlank { null }.takeIf { status != null && status != StatusKind.Invisible }, status, MaterialTheme.colorScheme.surface)
        Column(Modifier.padding(horizontal = 12.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Written(name, { name = it }, t.name, Tags.OwnProfileName)
            Written(pronouns, { pronouns = it }, t.pronouns, Tags.OwnProfilePronouns)
            Written(bio, { bio = it }, t.bio, Tags.OwnProfileBio, lines = 6)
            Text(t.bioHint, Modifier.padding(horizontal = 8.dp), color = sheetHere().quiet, style = familyType(14, 550, 1.35f))
        }
        val colours = pileColours(own, 4)
        PileOf(listOf(
            colours[0] to {
                BlockTitle(t.status)
                val name: (StatusKind?) -> String = { k -> when (k) { null -> t.statusNone; StatusKind.Online -> t.online; StatusKind.Idle -> t.idle; StatusKind.DoNotDisturb -> t.dnd; StatusKind.Invisible -> t.invisible; else -> "" } }
                Choices(listOf<StatusKind?>(null) + StatusKind.entries.filter { it <= StatusKind.Invisible }, status, name, { status = it })
                if (status != null && status != StatusKind.Invisible) Written(statusText, { statusText = it }, t.statusText, Tags.OwnProfileStatus)
            },
            colours[1] to {
                BlockTitle(t.links)
                links.forEachIndexed { i, link ->
                    Written(link, { links[i] = it }, "${t.link} ${i + 1}", Tags.ownProfileLink(i)) {
                        IconButton({ links.removeAt(i) }) { Icon(QxIcons.Close, "${t.removeLink} ${i + 1}", tint = sheetHere().ink) }
                    }
                }
                // Four rows is the core's bound: more could only be refused.
                if (links.size < 4) Way(t.addLink, QxIcons.Add, Modifier.testTag(Tags.OwnProfileAddLink), chevron = false) { links.add("") }
                Text(t.linksHint, color = sheetHere().quiet, style = familyType(14, 550, 1.35f))
            },
            colours[2] to {
                BlockTitle(t.accent)
                FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Disc(sheetHere().hollow, t.accentNone, accent == null, QxIcons.Person) { accent = null }
                    for (c in Accents) Disc(Color(0xFF000000.toInt() or c), "#%06x".format(c), accent == c, modifier = Modifier.testTag(Tags.ownProfileAccent(c))) { accent = c }
                }
            },
            colours[3] to {
                BlockTitle(t.banner)
                Text(if (banner != null) t.bannerSet else t.bannerNone, color = sheetHere().ink, style = familyType(16, 550, 1.35f))
                if (pick != null) SheetButton(t.bannerChoose, sheetHere(), QxIcons.Image, full = false, modifier = Modifier.testTag(Tags.OwnProfileBanner)) {
                    scope.launch {
                        val bytes = pick() ?: return@launch
                        try { actions.setBanner(bytes); banner = actions.banner() ?: bytes; failed = false; message = t.saved } catch (e: CoreFailure) { failed = true; message = t.bannerRefused }
                    }
                }
                if (banner != null) SheetButton(t.bannerRemove, sheetHere(), QxIcons.Delete, full = false) {
                    scope.launch { try { actions.setBanner(null); banner = null } catch (e: CoreFailure) { failed = true; message = t.bannerRefused } }
                }
                Text(t.bannerHint, color = sheetHere().quiet, style = familyType(14, 550, 1.35f))
            },
        ))
        Column(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, RoundedCornerShape(topStart = Round, topEnd = Round)).padding(horizontal = 12.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(t.sharing, Modifier.padding(horizontal = 8.dp), color = sheetHere().quiet, style = familyType(14, 550, 1.35f))
            message?.let { Text(it, Modifier.padding(horizontal = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }.testTag(Tags.OwnProfileMessage), color = if (failed) MaterialTheme.colorScheme.error else sheetHere().ink, style = familyType(16, 631, 1.35f)) }
            SheetButton(t.save, sheetHere(), QxIcons.Check, modifier = Modifier.testTag(Tags.OwnProfileSave)) {
                scope.launch {
                    val profile = OwnProfile(
                        displayName = name, bio = bio.ifBlank { null }, pronouns = pronouns.ifBlank { null }, accent = accent,
                        status = status?.let { ProfileStatus(it, statusText.ifBlank { null }.takeIf { _ -> it != StatusKind.Invisible }) },
                        links = links.filter { it.isNotBlank() },
                    )
                    try { actions.save(profile); failed = false; message = t.saved } catch (e: CoreFailure) { failed = true; message = t.refused }
                }
            }
        }
    }
}
