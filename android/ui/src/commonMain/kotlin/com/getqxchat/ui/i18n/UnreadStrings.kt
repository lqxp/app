package com.getqxchat.ui.i18n

/** The new-messages divider, the pill that counts what is below and the jump to a replied message. */
data class UnreadStrings(
    val newMessages: (count: Int) -> String,
    val latest: String,
    val openOriginal: String,
)

val EnglishUnread = UnreadStrings(
    newMessages = { if (it == 1) "1 new message" else "$it new messages" },
    latest = "Latest messages",
    openOriginal = "Show the original message",
)

val FrenchUnread = UnreadStrings(
    newMessages = { if (it == 1) "1 nouveau message" else "$it nouveaux messages" },
    latest = "Derniers messages",
    openOriginal = "Afficher le message d’origine",
)

val SpanishUnread = UnreadStrings(
    newMessages = { if (it == 1) "1 mensaje nuevo" else "$it mensajes nuevos" },
    latest = "Últimos mensajes",
    openOriginal = "Mostrar el mensaje original",
)

val RussianUnread = UnreadStrings(
    newMessages = { "Новых сообщений: $it" },
    latest = "Последние сообщения",
    openOriginal = "Показать исходное сообщение",
)

val PolishUnread = UnreadStrings(
    newMessages = {
        when {
            it == 1 -> "1 nowa wiadomość"
            it % 10 in 2..4 && it % 100 !in 12..14 -> "$it nowe wiadomości"
            else -> "$it nowych wiadomości"
        }
    },
    latest = "Najnowsze wiadomości",
    openOriginal = "Pokaż oryginalną wiadomość",
)
