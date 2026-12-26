@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.getqxchat.desktop

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import com.getqxchat.ui.screens.QxSheet
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.state.AppModel
import com.getqxchat.ui.state.CallKind
import com.getqxchat.ui.state.CallStage
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.theme.SpaceTokens

/** Window-wide keys of the desktop app; the bindings follow common chat and meeting apps. */
class Shortcuts(private val model: AppModel<*>) {
    var helpOpen: Boolean by mutableStateOf(false)

    /** Returns true when the key was used. */
    fun handle(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        return handle(event.key, ctrl = event.isCtrlPressed, shift = event.isShiftPressed, alt = event.isAltPressed)
    }

    fun handle(key: Key, ctrl: Boolean, shift: Boolean, alt: Boolean): Boolean {
        val chats = model.state.value as? Phase.Chats ?: return false
        if (key == Key.Escape) return back(chats)
        val call = chats.call?.stage
        val inCall = call == CallStage.Active || call == CallStage.Outgoing
        when {
            ctrl && shift && key == Key.M && inCall -> model.toggleMic()
            ctrl && shift && key == Key.O && inCall -> model.toggleCamera()
            ctrl && shift && key == Key.H && call != null -> model.hangUp()
            ctrl && shift && key == Key.C && call == null -> model.startCall(CallKind.Voice)
            ctrl && shift && key == Key.U && call == null -> model.startCall(CallKind.Video)
            ctrl && !shift && key == Key.N -> model.openInvite()
            ctrl && !shift && key == Key.K -> model.requestSearch()
            ctrl && !shift && key == Key.Comma -> model.openSettings()
            ctrl && !shift && key == Key.Slash -> helpOpen = true
            alt && key == Key.DirectionDown -> step(chats, 1)
            alt && key == Key.DirectionUp -> step(chats, -1)
            else -> return false
        }
        return true
    }

    /** Closes the topmost layer: help, a sheet, settings, a call not running, then the conversation. */
    private fun back(chats: Phase.Chats): Boolean {
        val call = chats.call?.stage
        when {
            helpOpen -> helpOpen = false
            chats.safety != null -> model.closeSafetyNumber()
            chats.invite != null -> model.closeInvite()
            chats.settings != null -> model.closeSettings()
            call == CallStage.PreJoin || call == CallStage.Ended -> model.closeCall()
            chats.open != null -> model.closeConversation()
            else -> return false
        }
        return true
    }

    /** Opens the conversation [delta] places away in the list, wrapping around. */
    private fun step(chats: Phase.Chats, delta: Int) {
        val contacts = chats.contacts
        if (contacts.isEmpty()) return
        val i = contacts.indexOfFirst { it.id == chats.open?.contact?.id }
        val next = if (i < 0) 0 else (i + delta).mod(contacts.size)
        model.openConversation(contacts[next].id)
    }
}

/** The keys as they are typed, with what they do. */
val shortcutKeys: List<Pair<String, (ShortcutStrings) -> String>> = listOf(
    "Ctrl+N" to { it.invite },
    "Ctrl+K" to { it.search },
    "Ctrl+," to { it.settings },
    "Alt+Down" to { it.next },
    "Alt+Up" to { it.previous },
    "Ctrl+Shift+C" to { it.voice },
    "Ctrl+Shift+U" to { it.video },
    "Ctrl+Shift+M" to { it.mute },
    "Ctrl+Shift+O" to { it.camera },
    "Ctrl+Shift+H" to { it.hangUp },
    "Esc" to { it.back },
    "Ctrl+/" to { it.title },
)

const val ShortcutsTag = "shortcuts"

/** The shortcuts help, a bottom sheet like every transient surface (no modal dialogs). */
@Composable
fun ShortcutsSheet(onClose: () -> Unit, strings: ShortcutStrings = ShortcutStrings.forLanguage(Locale.current.language)) {
    QxSheet(onClose, Modifier.testTag(ShortcutsTag)) { ShortcutsContent(onClose, strings) }
}

@Composable
fun ShortcutsContent(onClose: () -> Unit, strings: ShortcutStrings) {
    Column(Modifier.fillMaxWidth().padding(horizontal = SpaceTokens.XLarge).padding(bottom = SpaceTokens.XLarge)) {
        Text(strings.title, style = MaterialTheme.typography.headlineSmallEmphasized, modifier = Modifier.padding(bottom = SpaceTokens.Medium))
        shortcutKeys.forEach { (keys, label) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label(strings), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = MaterialTheme.shapes.small) {
                    Text(
                        keys,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = SpaceTokens.Medium, vertical = SpaceTokens.XSmall),
                    )
                }
            }
        }
        TextButton(onClick = onClose, modifier = Modifier.align(Alignment.End)) { Text(LocalStrings.current.calls.close) }
    }
}

/** The words of the shortcuts help; the rest of the app's words are in the shared UI module. */
data class ShortcutStrings(
    val title: String,
    val invite: String,
    val search: String,
    val settings: String,
    val next: String,
    val previous: String,
    val voice: String,
    val video: String,
    val mute: String,
    val camera: String,
    val hangUp: String,
    val back: String,
) {
    companion object {
        fun forLanguage(language: String): ShortcutStrings = when (language.lowercase().substringBefore('-')) {
            "fr" -> ShortcutsFr
            "es" -> ShortcutsEs
            "ru" -> ShortcutsRu
            "pl" -> ShortcutsPl
            else -> ShortcutsEn
        }
    }
}

val ShortcutsEn = ShortcutStrings(
    title = "Keyboard shortcuts",
    invite = "Invite someone",
    search = "Search messages",
    settings = "Settings",
    next = "Next conversation",
    previous = "Previous conversation",
    voice = "Start a voice call",
    video = "Start a video call",
    mute = "Mute or unmute",
    camera = "Camera on or off",
    hangUp = "Hang up",
    back = "Close or go back",
)

val ShortcutsFr = ShortcutStrings(
    title = "Raccourcis clavier",
    invite = "Inviter quelqu'un",
    search = "Rechercher des messages",
    settings = "Paramètres",
    next = "Conversation suivante",
    previous = "Conversation précédente",
    voice = "Lancer un appel vocal",
    video = "Lancer un appel vidéo",
    mute = "Couper ou activer le micro",
    camera = "Caméra active ou coupée",
    hangUp = "Raccrocher",
    back = "Fermer ou revenir",
)

val ShortcutsEs = ShortcutStrings(
    title = "Atajos de teclado",
    invite = "Invitar a alguien",
    search = "Buscar mensajes",
    settings = "Ajustes",
    next = "Conversación siguiente",
    previous = "Conversación anterior",
    voice = "Iniciar una llamada de voz",
    video = "Iniciar una videollamada",
    mute = "Silenciar o activar micrófono",
    camera = "Encender o apagar la cámara",
    hangUp = "Colgar",
    back = "Cerrar o volver",
)

val ShortcutsRu = ShortcutStrings(
    title = "Сочетания клавиш",
    invite = "Пригласить",
    search = "Поиск сообщений",
    settings = "Настройки",
    next = "Следующий чат",
    previous = "Предыдущий чат",
    voice = "Голосовой звонок",
    video = "Видеозвонок",
    mute = "Микрофон вкл./выкл.",
    camera = "Камера вкл./выкл.",
    hangUp = "Завершить звонок",
    back = "Закрыть или назад",
)

val ShortcutsPl = ShortcutStrings(
    title = "Skróty klawiszowe",
    invite = "Zaproś kogoś",
    search = "Szukaj wiadomości",
    settings = "Ustawienia",
    next = "Następna rozmowa",
    previous = "Poprzednia rozmowa",
    voice = "Rozpocznij połączenie głosowe",
    video = "Rozpocznij wideorozmowę",
    mute = "Wycisz lub włącz mikrofon",
    camera = "Kamera włączona lub wyłączona",
    hangUp = "Rozłącz",
    back = "Zamknij lub wróć",
)
