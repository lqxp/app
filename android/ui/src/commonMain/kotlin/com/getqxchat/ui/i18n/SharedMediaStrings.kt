package com.getqxchat.ui.i18n

import com.getqxchat.ui.core.SharedKind

// Shared media of a chat. Drafts for fr, es, ru and pl that need a native review.

data class SharedMediaStrings(
    val title: String,
    val hint: String,
    val tab: (SharedKind) -> String,
    val empty: (SharedKind) -> String,
    val emptyBody: String,
    val linksNote: String,
    val older: String,
    val showInChat: String,
    /** What a file the server no longer has says. */
    val gone: String,
)

private val EnglishSharedMedia = SharedMediaStrings(
    title = "Shared media",
    hint = "Photos, files, links, voice messages",
    tab = { when (it) { SharedKind.Media -> "Photos and videos"; SharedKind.Files -> "Files"; SharedKind.Links -> "Links"; SharedKind.Voice -> "Voice" } },
    empty = {
        when (it) {
            SharedKind.Media -> "No photos or videos here yet"
            SharedKind.Files -> "No files here yet"
            SharedKind.Links -> "No links here yet"
            SharedKind.Voice -> "No voice messages here yet"
        }
    },
    emptyBody = "This lists what is kept on this device. Deleted and disappeared messages are not shown.",
    linksNote = "Links are shown as text. QxChat never loads them. Choose one to see its message.",
    older = "Show older",
    showInChat = "Show in chat",
    gone = "No longer on the server",
)

private val FrenchSharedMedia = SharedMediaStrings(
    title = "Médias partagés",
    hint = "Photos, fichiers, liens, messages vocaux",
    tab = { when (it) { SharedKind.Media -> "Photos et vidéos"; SharedKind.Files -> "Fichiers"; SharedKind.Links -> "Liens"; SharedKind.Voice -> "Vocaux" } },
    empty = {
        when (it) {
            SharedKind.Media -> "Pas encore de photo ni de vidéo ici"
            SharedKind.Files -> "Pas encore de fichier ici"
            SharedKind.Links -> "Pas encore de lien ici"
            SharedKind.Voice -> "Pas encore de message vocal ici"
        }
    },
    emptyBody = "Cette liste montre ce qui est gardé sur cet appareil. Les messages supprimés ou disparus n’y figurent pas.",
    linksNote = "Les liens sont affichés comme du texte. QxChat ne les charge jamais. Choisis-en un pour voir son message.",
    older = "Afficher plus ancien",
    showInChat = "Voir dans la discussion",
    gone = "N’est plus sur le serveur",
)

private val SpanishSharedMedia = SharedMediaStrings(
    title = "Contenido compartido",
    hint = "Fotos, archivos, enlaces, mensajes de voz",
    tab = { when (it) { SharedKind.Media -> "Fotos y vídeos"; SharedKind.Files -> "Archivos"; SharedKind.Links -> "Enlaces"; SharedKind.Voice -> "Voz" } },
    empty = {
        when (it) {
            SharedKind.Media -> "Aún no hay fotos ni vídeos aquí"
            SharedKind.Files -> "Aún no hay archivos aquí"
            SharedKind.Links -> "Aún no hay enlaces aquí"
            SharedKind.Voice -> "Aún no hay mensajes de voz aquí"
        }
    },
    emptyBody = "Esta lista muestra lo que se guarda en este dispositivo. Los mensajes eliminados o desaparecidos no aparecen.",
    linksNote = "Los enlaces se muestran como texto. QxChat nunca los carga. Elige uno para ver su mensaje.",
    older = "Mostrar anteriores",
    showInChat = "Ver en el chat",
    gone = "Ya no está en el servidor",
)

private val RussianSharedMedia = SharedMediaStrings(
    title = "Общие медиа",
    hint = "Фото, файлы, ссылки, голосовые сообщения",
    tab = { when (it) { SharedKind.Media -> "Фото и видео"; SharedKind.Files -> "Файлы"; SharedKind.Links -> "Ссылки"; SharedKind.Voice -> "Голосовые" } },
    empty = {
        when (it) {
            SharedKind.Media -> "Здесь пока нет фото и видео"
            SharedKind.Files -> "Здесь пока нет файлов"
            SharedKind.Links -> "Здесь пока нет ссылок"
            SharedKind.Voice -> "Здесь пока нет голосовых сообщений"
        }
    },
    emptyBody = "Здесь показано то, что хранится на этом устройстве. Удалённые и исчезнувшие сообщения не показываются.",
    linksNote = "Ссылки показаны как текст. QxChat никогда не загружает их. Выбери ссылку, чтобы увидеть её сообщение.",
    older = "Показать более ранние",
    showInChat = "Показать в чате",
    gone = "Больше нет на сервере",
)

private val PolishSharedMedia = SharedMediaStrings(
    title = "Udostępnione multimedia",
    hint = "Zdjęcia, pliki, linki, wiadomości głosowe",
    tab = { when (it) { SharedKind.Media -> "Zdjęcia i filmy"; SharedKind.Files -> "Pliki"; SharedKind.Links -> "Linki"; SharedKind.Voice -> "Głosowe" } },
    empty = {
        when (it) {
            SharedKind.Media -> "Nie ma tu jeszcze zdjęć ani filmów"
            SharedKind.Files -> "Nie ma tu jeszcze plików"
            SharedKind.Links -> "Nie ma tu jeszcze linków"
            SharedKind.Voice -> "Nie ma tu jeszcze wiadomości głosowych"
        }
    },
    emptyBody = "Ta lista pokazuje to, co jest przechowywane na tym urządzeniu. Usuniętych i znikniętych wiadomości tu nie ma.",
    linksNote = "Linki są pokazane jako tekst. QxChat nigdy ich nie wczytuje. Wybierz link, aby zobaczyć jego wiadomość.",
    older = "Pokaż starsze",
    showInChat = "Pokaż w czacie",
    gone = "Nie ma go już na serwerze",
)

/**
 * The shared media strings of a language. Kept beside [Strings], not in
 * it, so this feature adds no field to the five language objects.
 */
val Strings.sharedMedia: SharedMediaStrings
    get() = when {
        this === French -> FrenchSharedMedia
        this === Spanish -> SpanishSharedMedia
        this === Russian -> RussianSharedMedia
        this === Polish -> PolishSharedMedia
        else -> EnglishSharedMedia
    }
