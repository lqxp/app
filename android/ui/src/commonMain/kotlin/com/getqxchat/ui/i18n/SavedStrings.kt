package com.getqxchat.ui.i18n

/** "Saved messages": the sheet over every chat, opened from the chat list. */
data class SavedStrings(
    val title: String,
    val close: String,
    val empty: String,
    val failed: String,
    /** What a row shows when the message has no text (a file, a poll). */
    val message: String,
    /** A row's accessible name: opens the message in its chat. */
    val open: (name: String) -> String,
)

val EnglishSaved = SavedStrings(
    title = "Saved messages",
    close = "Close",
    empty = "No saved messages yet. Star a message to find it here.",
    failed = "The saved messages could not be read.",
    message = "Message",
    open = { name -> "Open the message in $name" },
)

val FrenchSaved = SavedStrings(
    title = "Messages enregistrés",
    close = "Fermer",
    empty = "Aucun message enregistré pour l’instant. Marque un message d’une étoile pour le retrouver ici.",
    failed = "Impossible de lire les messages enregistrés.",
    message = "Message",
    open = { name -> "Ouvrir le message dans $name" },
)

val SpanishSaved = SavedStrings(
    title = "Mensajes guardados",
    close = "Cerrar",
    empty = "No hay mensajes guardados. Marca un mensaje con una estrella para encontrarlo aquí.",
    failed = "No se pudieron leer los mensajes guardados.",
    message = "Mensaje",
    open = { name -> "Abrir el mensaje en $name" },
)

val RussianSaved = SavedStrings(
    title = "Сохранённые сообщения",
    close = "Закрыть",
    empty = "Нет сохранённых сообщений. Отметьте сообщение звездой, чтобы найти его здесь.",
    failed = "Не удалось прочитать сохранённые сообщения.",
    message = "Сообщение",
    open = { name -> "Открыть сообщение в чате $name" },
)

val PolishSaved = SavedStrings(
    title = "Zapisane wiadomości",
    close = "Zamknij",
    empty = "Brak zapisanych wiadomości. Oznacz wiadomość gwiazdką, aby ją tu znaleźć.",
    failed = "Nie udało się odczytać zapisanych wiadomości.",
    message = "Wiadomość",
    open = { name -> "Otwórz wiadomość w czacie $name" },
)
