@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.getqxchat.ui.screens

import com.getqxchat.ui.theme.BadgeArt
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.UiStrings
import com.getqxchat.ui.theme.CornerTokens
import com.getqxchat.ui.theme.FamilyIcons
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.SpaceTokens
import com.getqxchat.ui.theme.extraColors
import com.getqxchat.ui.state.LocalV1Scope

/** Where a badge sits on the badges page. */
enum class BadgeShelf { Trust, Expression, Verification, KerAndBots }

/**
 * The badge catalogue (v2). Trust badges are issued by the server
 * and cannot be bought; expression badges are for show; the two never look
 * alike. Verification marks and the Kêr and bot marks are shown next to
 * others, never held by you. Strings follow this order.
 */
enum class BadgeKind(val id: String, val shelf: BadgeShelf, val reserved: Boolean = false) {
    Staff("staff", BadgeShelf.Trust),
    Seniority("seniority", BadgeShelf.Trust),
    Moderator("moderator", BadgeShelf.Trust),
    System("system", BadgeShelf.Trust, reserved = true),
    EarlyUser("early-user", BadgeShelf.Expression),
    BugHunter("bug-hunter", BadgeShelf.Expression),
    Contributor("contributor", BadgeShelf.Expression),
    GoldenBugHunter("golden-bug-hunter", BadgeShelf.Expression),
    Artist("artist", BadgeShelf.Expression),
    Vip("vip", BadgeShelf.Expression),
    ServerAdmin("server-admin", BadgeShelf.Trust),
    Translator("translator", BadgeShelf.Expression),
    Verified("verified", BadgeShelf.Verification),
    CheckedAuto("checked-auto", BadgeShelf.Verification),
    KeyChanged("key-changed", BadgeShelf.Verification),
    KerVerified("ker-verified", BadgeShelf.KerAndBots),
    Bot("bot", BadgeShelf.KerAndBots),
    BotCertified("bot-certified", BadgeShelf.KerAndBots),
    Alpha("alpha", BadgeShelf.Expression),
    ;

    val trust: Boolean get() = shelf != BadgeShelf.Expression
}

/** QxChat's own art, one file for light and dark; the redrawn 16-grid file up to 18 dp. The verification states are the icons' shields. */
fun BadgeKind.art(size: Dp): ImageVector {
    val small = size <= 18.dp
    return when (this) {
        BadgeKind.Staff -> if (small) BadgeArt.Staff16 else BadgeArt.Staff
        BadgeKind.Seniority -> if (small) BadgeArt.Seniority16 else BadgeArt.Seniority
        BadgeKind.Moderator -> if (small) BadgeArt.Moderator16 else BadgeArt.Moderator
        BadgeKind.System -> if (small) BadgeArt.System16 else BadgeArt.System
        BadgeKind.EarlyUser -> if (small) BadgeArt.EarlyUser16 else BadgeArt.EarlyUser
        BadgeKind.BugHunter -> if (small) BadgeArt.BugHunter16 else BadgeArt.BugHunter
        BadgeKind.Contributor -> if (small) BadgeArt.Contributor16 else BadgeArt.Contributor
        BadgeKind.GoldenBugHunter -> if (small) BadgeArt.GoldenBugHunter16 else BadgeArt.GoldenBugHunter
        BadgeKind.Artist -> if (small) BadgeArt.Artist16 else BadgeArt.Artist
        BadgeKind.Vip -> if (small) BadgeArt.Vip16 else BadgeArt.Vip
        BadgeKind.ServerAdmin -> if (small) BadgeArt.ServerAdmin16 else BadgeArt.ServerAdmin
        BadgeKind.Translator -> if (small) BadgeArt.Translator16 else BadgeArt.Translator
        BadgeKind.Verified -> QxIcons.Verified
        BadgeKind.CheckedAuto -> QxIcons.Verified
        BadgeKind.KeyChanged -> QxIcons.Warning
        BadgeKind.KerVerified -> if (small) BadgeArt.KerVerified16 else BadgeArt.KerVerified
        BadgeKind.Bot -> if (small) BadgeArt.Bot16 else BadgeArt.Bot
        BadgeKind.BotCertified -> if (small) BadgeArt.BotCertified16 else BadgeArt.BotCertified
        BadgeKind.Alpha -> if (small) BadgeArt.Alpha16 else BadgeArt.Alpha
    }
}

private val Grayscale = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/**
 * The badge drawn from its art. The colours are fixed brand colours, not the
 * user's theme, so a theme cannot imitate a trust mark. Never animated.
 * Not held: grey at 55 % opacity.
 * On a coloured sheet, where those colours do not read: in the sheet's one ink
 * when small, on a neutral plate from 32 dp.
 */
@Composable
fun BadgeImage(b: BadgeKind, size: Dp, modifier: Modifier = Modifier, held: Boolean = true, contentDescription: String? = null) {
    val ink = LocalSheet.current?.ink ?: LocalToneSheet.current?.ink
    val oneInk = when {
        b.shelf == BadgeShelf.Verification -> ink ?: MaterialTheme.colorScheme.onSurfaceVariant
        size < 32.dp -> ink
        else -> null
    }
    val plated = ink != null && oneInk == null
    val box = modifier.size(size).alpha(if (held) 1f else 0.55f)
    Image(
        rememberVectorPainter(b.art(size)), contentDescription,
        if (plated) box.background(ink!!, RoundedCornerShape(CornerTokens.Medium)).padding(size / 8) else box,
        colorFilter = oneInk?.let { ColorFilter.tint(it) } ?: if (held) null else Grayscale,
    )
}

fun UiStrings.badgeName(b: BadgeKind): String = badgeNames[b.ordinal]

fun UiStrings.badgeHow(b: BadgeKind): String = badgeHows[b.ordinal]

/**
 * All badges, held or not. TODO(qxp-ffi): held badges and where each shows
 * need `QxpClient::badge_list` and the per-chat presentation of the badge
 * branch; until then every badge shows as not held (reserved ones as
 * reserved), which still explains how each is earned.
 */
@Composable
fun BadgesSection(held: Set<BadgeKind> = emptySet()) {
    val s = LocalStrings.current.ui
    if (LocalV1Scope.current.accountBadges) Text(s.badgesIntro, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    fun on(shelf: BadgeShelf) = BadgeKind.entries.filter { it.shelf == shelf }
    if (LocalV1Scope.current.accountBadges) {
        BadgeGroup(QxIcons.Shield, s.trustBadges, s.trustNote, on(BadgeShelf.Trust), held)
        val expression = on(BadgeShelf.Expression)
        BadgeGroup(QxIcons.Workspace, s.expressionBadges, s.heldCount(held.count { it in expression }, expression.size), expression, held)
    }
    BadgeGroup(QxIcons.Verified, s.verificationBadges, s.verificationNote, on(BadgeShelf.Verification), held)
    if (LocalV1Scope.current.publicKer) BadgeGroup(FamilyIcons.Ker, s.kerAndBotBadges, s.kerAndBotNote, on(BadgeShelf.KerAndBots), held)
    if (LocalV1Scope.current.accountBadges) Surface(
        Modifier.fillMaxWidth().padding(top = SpaceTokens.XLarge),
        shape = RoundedCornerShape(CornerTokens.ExtraLarge),
        color = MaterialTheme.extraColors.cardIn,
    ) {
        Row(Modifier.padding(SpaceTokens.Large), horizontalArrangement = Arrangement.spacedBy(SpaceTokens.Medium)) {
            Icon(QxIcons.Info, contentDescription = null)
            Text(s.rareBadgesNote, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun BadgeGroup(icon: ImageVector, title: String, note: String, badges: List<BadgeKind>, held: Set<BadgeKind>) {
    Row(Modifier.fillMaxWidth().padding(top = SpaceTokens.XLarge, bottom = SpaceTokens.Medium), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(SpaceTokens.Small))
        Text(title, style = MaterialTheme.typography.titleMediumEmphasized, modifier = Modifier.weight(1f))
        Text(note, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    // 4 columns from expanded up, 2 on phones.
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 560.dp) 4 else 2
        Column(verticalArrangement = Arrangement.spacedBy(SpaceTokens.Medium)) {
            for (line in badges.chunked(columns)) {
                Row(horizontalArrangement = Arrangement.spacedBy(SpaceTokens.Medium)) {
                    for (b in line) BadgeCard(b, b in held, Modifier.weight(1f))
                    repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun BadgeCard(b: BadgeKind, held: Boolean, modifier: Modifier) {
    val s = LocalStrings.current.ui
    val scheme = MaterialTheme.colorScheme
    val onOthers = b.shelf == BadgeShelf.Verification || b.shelf == BadgeShelf.KerAndBots
    val state = when {
        onOthers -> s.shownOnOthers
        held -> s.hiddenEverywhere
        b.reserved -> s.reserved
        else -> s.notHeld
    }
    Surface(modifier.testTag(Tags.BadgeCard), shape = RoundedCornerShape(CornerTokens.ExtraLarge), color = MaterialTheme.extraColors.cardIn) {
        Column(
            Modifier.padding(SpaceTokens.Large).semantics(mergeDescendants = true) { contentDescription = "${s.badgeName(b)}, $state" },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(SpaceTokens.XSmall),
        ) {
            BadgeImage(b, 56.dp, held = held || onOthers)
            Text(s.badgeName(b), style = MaterialTheme.typography.titleSmallEmphasized, textAlign = TextAlign.Center)
            Text(s.badgeHow(b), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = SpaceTokens.XSmall)) {
                if (!held && !onOthers) {
                    Icon(QxIcons.Lock, contentDescription = null, modifier = Modifier.size(16.dp), tint = scheme.onSurfaceVariant)
                    Spacer(Modifier.width(SpaceTokens.XSmall))
                }
                Text(state, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            }
        }
    }
}
