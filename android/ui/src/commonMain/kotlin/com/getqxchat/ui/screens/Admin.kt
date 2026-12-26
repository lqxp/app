@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.getqxchat.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.input.KeyboardType
import com.getqxchat.ui.core.CoreFailure
import com.getqxchat.ui.core.Secret
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.state.AdminState
import com.getqxchat.ui.state.RegistrationMode
import com.getqxchat.ui.state.ReportState
import com.getqxchat.ui.theme.CornerTokens
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.SpaceTokens
import com.getqxchat.ui.theme.extraColors
import com.getqxchat.ui.theme.tabular

/** Calls on the server's admin listener; each may throw [CoreFailure]. */
class AdminActions(
    /** The key is closed by the receiver. */
    val connect: suspend (url: String, key: Secret) -> Unit,
    val accountBadges: suspend (login: String) -> List<String>,
    val grant: suspend (login: String, badge: String) -> Unit,
    val revoke: suspend (login: String, badge: String) -> Unit,
)

/**
 * Server admin. Badges are granted and revoked live, through the admin
 * listener ([grantable]: the catalogue's grantable badges once connected,
 * null before). The 5 tabs come from fixtures (see [AdminState]) until the
 * rest of the admin client is bound; their buttons do nothing yet.
 */
@Composable
internal fun AdminSection(a: AdminState?, grantable: List<String>? = null, actions: AdminActions? = null) {
    if (a == null) {
        BadgeGrants(grantable, actions)
        return
    }
    val h = LocalStrings.current.home
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Text(h.operatorKey(a.operatorKey) + " · " + h.updated(a.updatedAt), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    // The tabs wrap rather than scroll: none is cut at the edge of a phone.
    FlowRow(Modifier.padding(vertical = SpaceTokens.Medium).testTag(Tags.AdminTabs), horizontalArrangement = Arrangement.spacedBy(SpaceTokens.Small)) {
        h.adminTabs.forEachIndexed { i, name ->
            val open = a.reports.count { it.state == ReportState.Open }
            FilterChip(selected = tab == i, onClick = { tab = i }, label = { Text(if (i == 3 && open > 0) "$name  $open" else name) })
        }
    }
    when (tab) {
        0 -> Overview(a)
        1 -> Access(a)
        2 -> Channels(a)
        3 -> Reports(a)
        else -> ServerTab(a, grantable, actions)
    }
    Note(h.neverShown)
}

@Composable
private fun Kpi(icon: ImageVector, label: String, value: String, note: String, modifier: Modifier) {
    Surface(modifier, shape = RoundedCornerShape(CornerTokens.Large), color = MaterialTheme.extraColors.cardIn) {
        Column(Modifier.padding(SpaceTokens.Large)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = SpaceTokens.Small))
            Text(value, style = MaterialTheme.typography.headlineSmall.tabular())
            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Card(title: String, content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxWidth().padding(top = SpaceTokens.Medium), shape = RoundedCornerShape(CornerTokens.Large), color = MaterialTheme.extraColors.cardIn) {
        Column(Modifier.padding(SpaceTokens.Large), verticalArrangement = Arrangement.spacedBy(SpaceTokens.Small)) {
            Text(title, style = MaterialTheme.typography.titleSmallEmphasized)
            content()
        }
    }
}

private fun bytes(n: Long): String = when {
    n >= 1L shl 30 -> "${n / (1L shl 30)} GiB"
    n >= 1L shl 20 -> "${n / (1L shl 20)} MiB"
    else -> "${n / 1024} KiB"
}

@Composable
private fun Overview(a: AdminState) {
    val h = LocalStrings.current.home
    BoxWithConstraints {
        // Two per row on phones, four from medium up.
        val perRow = if (maxWidth < 560.dp) 2 else 4
        val kpis: List<@Composable (Modifier) -> Unit> = listOf(
            { m -> Kpi(QxIcons.Person, h.accounts, a.accounts.toString(), h.registrationName(a.registration), m) },
            { m -> Kpi(QxIcons.Sync, h.liveConnections, (a.liveFeed + a.liveRequests + a.liveCalls).toString(), "${a.liveFeed} · ${a.liveRequests} · ${a.liveCalls}", m) },
            { m -> Kpi(QxIcons.Send, h.depositsPerMinute, a.depositsPerMinute.toString(), h.refused(a.depositsRefused), m) },
            { m -> Kpi(QxIcons.Backup, h.storage, bytes(a.dbBytes), a.objects.toString(), m) },
        )
        Column(verticalArrangement = Arrangement.spacedBy(SpaceTokens.Medium)) {
            for (line in kpis.chunked(perRow)) Row(horizontalArrangement = Arrangement.spacedBy(SpaceTokens.Medium)) { for (k in line) k(Modifier.weight(1f)) }
        }
    }
    Card(h.last24h) {
        val max = (a.hourly.maxOrNull() ?: 0).coerceAtLeast(1)
        Row(Modifier.fillMaxWidth().height(96.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
            for (v in a.hourly) {
                Box(Modifier.weight(1f).fillMaxHeight(v / max.toFloat()).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)).background(MaterialTheme.colorScheme.primary))
            }
        }
    }
    Card(h.health) {
        HealthLine(a.checkpointsOk, h.checkpoints)
        HealthLine(a.witnessesCosigned == a.witnesses, h.witnesses(a.witnessesCosigned, a.witnesses))
        HealthLine(a.authRefusals == 0, "${h.authRefusals}: ${a.authRefusals}")
        Text(a.version, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun HealthLine(ok: Boolean, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SpaceTokens.Small)) {
        Icon(if (ok) QxIcons.Check else QxIcons.Warning, contentDescription = null, tint = if (ok) MaterialTheme.extraColors.success else MaterialTheme.extraColors.warning)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Access(a: AdminState) {
    val h = LocalStrings.current.home
    Label(h.registration)
    ConnectedChoice(RegistrationMode.entries, a.registration, h.registrationName, {})
    Row(Modifier.padding(top = SpaceTokens.Large), horizontalArrangement = Arrangement.spacedBy(SpaceTokens.Small)) {
        FilledTonalButton(onClick = {}) { Text(h.createInvites) }
        OutlinedButton(onClick = {}) { Text(h.revokeAll) }
    }
    Card(h.limits) {
        for ((k, v) in a.limits) Row { Text(k, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f)); Text(v, style = MaterialTheme.typography.bodyMedium.tabular()) }
    }
}

@Composable
private fun Channels(a: AdminState) {
    val h = LocalStrings.current.home
    Card(h.channels) {
        for (c in a.channels) Text("${c.name} · ${c.logSize} · +${c.appendedToday} · ${c.throttled}", style = MaterialTheme.typography.bodyMedium.tabular())
        FilledTonalButton(onClick = {}) { Text(h.appendEntry) }
    }
    Note(h.retractionNote)
}

@Composable
private fun Reports(a: AdminState) {
    val h = LocalStrings.current.home
    Note(h.reporterNote)
    for (r in a.reports) {
        Card("${r.category} · ${r.hour}") {
            StatusPill(h.reportState(r.state))
            Text(r.content, style = MaterialTheme.typography.bodyMedium)
            if (r.state != ReportState.Resolved) {
                Row(horizontalArrangement = Arrangement.spacedBy(SpaceTokens.Small)) {
                    if (r.state == ReportState.Open) FilledTonalButton(onClick = {}) { Text(h.assignToMe) }
                    OutlinedButton(onClick = {}) { Text(h.resolve) }
                }
            }
        }
    }
}

@Composable
private fun ServerTab(a: AdminState, grantable: List<String>?, actions: AdminActions?) {
    val h = LocalStrings.current.home
    val ui = LocalStrings.current.ui
    Card(h.badgeCatalogue) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(SpaceTokens.Small), verticalArrangement = Arrangement.spacedBy(SpaceTokens.Small)) {
            for (b in a.badges) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SpaceTokens.XSmall)) {
                BadgeImage(b, 20.dp)
                Text(ui.badgeName(b), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
    BadgeGrants(grantable, actions)
    Spacer(Modifier.height(SpaceTokens.Medium))
    SegmentedGroup { row { SwitchRow(it, h.maintenance, a.maintenance, {}, supporting = h.maintenanceNote) } }
    Card(h.adminLog) {
        for (e in a.log) Row { Text(e.hour, style = MaterialTheme.typography.labelMedium.tabular(), modifier = Modifier.width(64.dp)); Text("${e.action} · ${e.key}", style = MaterialTheme.typography.bodySmall) }
        OutlinedButton(onClick = {}) { Text(h.verifyChain) }
    }
}

/** The connect form, or the account-badges row once connected. */
@Composable
private fun BadgeGrants(grantable: List<String>?, actions: AdminActions?) {
    if (actions == null) return
    val h = LocalStrings.current.home
    if (grantable == null) {
        ConnectForm(actions)
        return
    }
    var open by remember { mutableStateOf(false) }
    SegmentedGroup(Modifier.padding(top = SpaceTokens.Medium)) {
        row { shapes ->
            SegmentedListItem(
                shapes = shapes, colors = segmentedColors(),
                supportingContent = { Text(h.accountBadgesHint) },
                trailingContent = { FilledTonalButton(onClick = { open = true }, Modifier.testTag(Tags.AccountBadges)) { Text(h.open) } },
            ) { Text(h.accountBadges) }
        }
    }
    if (open) QxSheet({ open = false }, Modifier.testTag(Tags.AccountBadgesSheet)) { AccountBadgesSheet(grantable, actions) }
}

@Composable
private fun ConnectForm(actions: AdminActions) {
    val h = LocalStrings.current.home
    val scope = rememberCoroutineScope()
    var url by rememberSaveable { mutableStateOf("http://127.0.0.1:8092") }
    // Never saveable: the operator key stays in memory only.
    val key = remember { TextFieldState() }
    var busy by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<CoreFailure?>(null) }
    Column(Modifier.padding(top = SpaceTokens.Medium), verticalArrangement = Arrangement.spacedBy(SpaceTokens.Medium)) {
        Note(h.adminConnectHint)
        OutlinedTextField(
            url, { url = it }, Modifier.fillMaxWidth().testTag(Tags.AdminUrl), label = { Text(h.adminUrl) }, singleLine = true, enabled = !busy,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri),
        )
        OutlinedSecureTextField(
            key, Modifier.fillMaxWidth().onlyDots(key).testTag(Tags.AdminKey), label = { Text(h.adminKey) }, supportingText = { Text(h.adminKeyHint) }, enabled = !busy,
        )
        failure?.let { AdminFailure(it) }
        Button(
            onClick = {
                busy = true
                failure = null
                val secret = key.takeSecret()
                scope.launch {
                    try {
                        actions.connect(url.trim(), secret)
                    } catch (f: CoreFailure) {
                        failure = f
                    } finally {
                        secret.close()
                        busy = false
                    }
                }
            },
            enabled = !busy && url.isNotBlank() && key.text.isNotBlank(),
            modifier = Modifier.testTag(Tags.AdminConnect),
        ) { Text(h.adminConnect) }
    }
}

@Composable
private fun AdminFailure(f: CoreFailure) = Text(
    LocalStrings.current.home.adminFailure(f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error,
    modifier = Modifier.testTag(Tags.AdminError),
)

/** What the account-badges sheet shows: [held] are the badges of [heldBy], once looked up. */
data class AccountBadgesView(
    val login: String = "",
    val heldBy: String = "",
    val held: List<String>? = null,
    val pick: String? = null,
    val busy: Boolean = false,
    val failure: CoreFailure? = null,
)

@Composable
private fun AccountBadgesSheet(grantable: List<String>, actions: AdminActions) {
    val scope = rememberCoroutineScope()
    var v by remember { mutableStateOf(AccountBadgesView()) }
    fun act(block: suspend (AccountBadgesView) -> AccountBadgesView) {
        val now = v.copy(busy = true, failure = null)
        v = now
        scope.launch {
            v = try {
                block(now).copy(busy = false)
            } catch (f: CoreFailure) {
                v.copy(busy = false, failure = f)
            }
        }
    }
    // Each change reads the account's badges back from the server.
    suspend fun reread(at: AccountBadgesView) = at.copy(held = actions.accountBadges(at.heldBy), pick = null)
    AccountBadgesContent(
        v, grantable,
        login = { v = v.copy(login = it) },
        lookUp = { act { val login = it.login.trim(); reread(it.copy(heldBy = login)) } },
        pick = { v = v.copy(pick = it) },
        grant = { act { actions.grant(it.heldBy, it.pick!!); reread(it) } },
        revoke = { badge -> act { actions.revoke(it.heldBy, badge); reread(it) } },
    )
}

/** The sheet's content, stateless (the screenshots draw it). */
@Composable
fun AccountBadgesContent(
    v: AccountBadgesView,
    grantable: List<String>,
    login: (String) -> Unit,
    lookUp: () -> Unit,
    pick: (String) -> Unit,
    grant: () -> Unit,
    revoke: (String) -> Unit,
) {
    val h = LocalStrings.current.home
    Column(
        Modifier.padding(horizontal = SpaceTokens.XLarge).padding(bottom = SpaceTokens.XLarge).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(SpaceTokens.Medium),
    ) {
        Text(h.accountBadges, style = MaterialTheme.typography.titleLarge)
        Note(h.accountBadgesHint)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SpaceTokens.Small)) {
            OutlinedTextField(
                v.login, login, Modifier.weight(1f).testTag(Tags.AdminLogin),
                label = { Text(h.login) }, supportingText = { Text(h.loginHint) }, singleLine = true, enabled = !v.busy,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii),
            )
            FilledTonalButton(onClick = lookUp, enabled = !v.busy && v.login.isNotBlank(), modifier = Modifier.testTag(Tags.AdminLookUp)) { Text(h.lookUp) }
        }
        v.failure?.let { AdminFailure(it) }
        val held = v.held ?: return@Column
        Label(h.badgesOf(v.heldBy))
        if (held.isEmpty()) Note(h.noBadge)
        if (held.isNotEmpty()) SegmentedGroup {
            for (b in held) row { shapes ->
                SegmentedListItem(
                    shapes = shapes, colors = segmentedColors(),
                    leadingContent = badgeKind(b)?.let { k -> @Composable { BadgeImage(k, 24.dp) } },
                    trailingContent = {
                        OutlinedButton(onClick = { revoke(b) }, enabled = !v.busy, modifier = Modifier.testTag(Tags.adminRevoke(b))) { Text(h.revoke) }
                    },
                ) { BadgeLabel(b) }
            }
        }
        Label(h.grantBadge)
        val free = grantable.filter { it !in held }
        if (free.isEmpty()) {
            Note(h.allHeld)
            return@Column
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(SpaceTokens.Small)) {
            for (b in free) FilterChip(
                selected = v.pick == b, onClick = { pick(b) }, enabled = !v.busy, modifier = Modifier.testTag(Tags.adminBadge(b)),
                leadingIcon = badgeKind(b)?.let { k -> @Composable { BadgeImage(k, 18.dp) } }, label = { BadgeLabel(b) },
            )
        }
        Button(onClick = grant, enabled = !v.busy && v.pick != null, modifier = Modifier.testTag(Tags.AdminGrant)) { Text(h.grant) }
    }
}

/** The badge of a server id, spelled exactly; none otherwise. A server badge never draws a verification mark. */
internal fun badgeKind(id: String): BadgeKind? = BadgeKind.entries.firstOrNull { it.id == id && it.shelf != BadgeShelf.Verification }

@Composable
private fun BadgeLabel(id: String) = Text(badgeKind(id)?.let { LocalStrings.current.ui.badgeName(it) } ?: id)
