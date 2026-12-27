@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.getqxchat.ui.screens

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.UiStrings
import com.getqxchat.ui.theme.CornerTokens
import com.getqxchat.ui.theme.SizeTokens
import com.getqxchat.ui.theme.SpaceTokens
import com.getqxchat.ui.theme.WindowTokens

/** The main destinations, Chats first and Settings last. */
enum class Destination { Chats, Channels, Calls, People, Settings }

/** Width classes of the window (breakpoints from the tokens). */
enum class WidthClass { Compact, Medium, Expanded, Large, ExtraLarge }

fun widthClass(width: Dp): WidthClass = when {
    width < WindowTokens.Medium -> WidthClass.Compact
    width < WindowTokens.Expanded -> WidthClass.Medium
    width < WindowTokens.Large -> WidthClass.Expanded
    width < WindowTokens.ExtraLarge -> WidthClass.Large
    else -> WidthClass.ExtraLarge
}

fun UiStrings.destination(d: Destination): String = when (d) {
    Destination.Chats -> navChats
    Destination.Channels -> navChannels
    Destination.Calls -> navCalls
    Destination.People -> navPeople
    Destination.Settings -> navSettings
}

/** The list beside a page, and its page's corners. */
private val ListWidth = 392.dp
internal val PageMargin = 8.dp
internal val PageCorner = 22.dp
private val TopBar = 48.dp

/**
 * List-detail layout across width classes: one pane with a bar at the bottom on phones (the detail
 * pushed over the list), the rail from medium, list and detail side by side from expanded. The detail
 * stays when the window shrinks; a placeholder fills it when nothing is chosen.
 */
@Composable
fun AdaptiveHome(
    destination: Destination,
    navigate: (Destination) -> Unit,
    newChat: () -> Unit,
    list: @Composable (Modifier, WidthClass) -> Unit,
    detail: (@Composable (Modifier, WidthClass) -> Unit)?,
    modifier: Modifier = Modifier,
    /** Where the content pane's centre lies, in a two-pane window (sheets centre on it). */
    contentCentre: (androidx.compose.ui.unit.Dp) -> Unit = {},
    me: Me = Me(""),
    openMe: () -> Unit = {},
    /** New messages in all chats that are not muted. */
    unread: Int = 0,
    /** What the open tab of the phone's bar belongs to; the page's own ground when unspecified. */
    ground: Color = Color.Unspecified,
    /** The colour the open page lies on, behind the system's bars too. */
    page: Color = Color.Unspecified,
    /** On a computer the list takes the whole window beside the rail. */
    whole: Boolean = false,
    /** On a computer the page beside the list has no ground of its own: what it shows hangs from the window's edges. */
    bare: Boolean = false,
    /** At the end of the window's top bar on a computer: the icon of an update ready to install. Null takes no room. */
    top: (@Composable () -> Unit)? = null,
) = BoxWithConstraints(modifier.fillMaxSize()) {
    val width = widthClass(maxWidth)
    val scheme = MaterialTheme.colorScheme
    if (width == WidthClass.Compact) {
        val ime = WindowInsets.ime
        val density = LocalDensity.current
        val typing by remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }
        // The page shrinks to what the keyboard leaves.
        Column(Modifier.fillMaxSize().background(if (detail != null) page.takeOrElse { scheme.surface } else scheme.surface).imePadding()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                // The one place that keeps the pages clear of the system's bars; the page's colour goes on behind
                // them. The chats alone draw up to the top themselves, and the phone's bar down to the bottom.
                val clear = Modifier.fillMaxSize().windowInsetsPadding(
                    when {
                        detail != null -> WindowInsets.safeDrawing
                        destination == Destination.Chats -> WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
                        else -> WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
                    },
                )
                if (detail != null) detail(clear, width) else list(clear, width)
            }
            if (detail == null && !typing) PhoneBar(destination, navigate, ground.takeOrElse { scheme.surface }, unread)
        }
        return@BoxWithConstraints
    }
    Column(Modifier.fillMaxSize().background(scheme.surfaceContainer).windowInsetsPadding(WindowInsets.safeDrawing)) {
        if (top != null) Box(Modifier.fillMaxWidth().height(TopBar).padding(end = PageMargin), contentAlignment = Alignment.CenterEnd) { top() }
        Row(Modifier.weight(1f).fillMaxWidth()) {
            Rail(destination, navigate, newChat, me, openMe, unread)
            when {
                whole -> list(Modifier.weight(1f).fillMaxHeight(), width)
                width == WidthClass.Medium -> if (detail != null) Page(Modifier.weight(1f), page) { detail(Modifier.fillMaxSize(), width) } else list(Modifier.weight(1f).fillMaxHeight(), width)
                else -> {
                    // The open row ends where the page begins, in the same colour.
                    val density = LocalDensity.current
                    list(Modifier.width(ListWidth).fillMaxHeight(), width)
                    Page(
                        Modifier.weight(1f).onGloballyPositioned {
                            with(density) { contentCentre((it.positionInRoot().x + it.size.width / 2f).toDp()) }
                        },
                        page, bare,
                    ) {
                        if (detail != null) detail(Modifier.fillMaxSize(), width) else DetailPlaceholder(destination)
                    }
                }
            }
        }
    }
}

/** The page beside the list, on its own [colour]. */
@Composable
private fun Page(modifier: Modifier, colour: Color, bare: Boolean = false, content: @Composable () -> Unit) {
    Box(
        if (bare) modifier.fillMaxHeight() else modifier
            .fillMaxHeight()
            .padding(top = PageMargin, end = PageMargin, bottom = PageMargin)
            .clip(RoundedCornerShape(PageCorner))
            .background(colour.takeOrElse { MaterialTheme.colorScheme.surface }),
    ) { content() }
}

@Composable
private fun DetailPlaceholder(destination: Destination) {
    val s = LocalStrings.current.ui
    // Only the chats and the settings have something to say here; elsewhere the page stays empty.
    val hint = when (destination) {
        Destination.Chats -> s.pickChat
        Destination.Settings -> s.pickSection
        else -> return
    }
    Column(
        Modifier.fillMaxSize().padding(SpaceTokens.XXLarge),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            hint,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** Title row of a list pane: headline, then actions at the end. */
@Composable
fun PaneTitle(title: String, modifier: Modifier = Modifier, actions: @Composable () -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().heightIn(min = SizeTokens.AppBar).padding(start = SpaceTokens.Large, end = SpaceTokens.XSmall),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FitText(title, MaterialTheme.typography.headlineSmallEmphasized, Modifier.weight(1f))
        actions()
    }
}

/** Empty state: teach in one line, then one primary action. */
@Composable
fun EmptyState(icon: ImageVector, title: String, body: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(
        modifier.fillMaxWidth().padding(SpaceTokens.XXLarge),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(SpaceTokens.Medium),
    ) {
        Box(
            Modifier.size(SizeTokens.AvatarXL).clip(RoundedCornerShape(CornerTokens.ExtraLargeIncreased)).background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(SizeTokens.IconL)) }
        Text(title, style = MaterialTheme.typography.titleLargeEmphasized, textAlign = TextAlign.Center)
        Text(body, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        action?.invoke()
    }
}
