package com.getqxchat.ui.i18n

import com.getqxchat.ui.screens.ChatRowAction

// The chat row's menu and what it asks before it erases anything.
// Drafts for fr, es, ru and pl that need a native review.

data class ChatListStrings(
    val action: (ChatRowAction) -> String,
    val pinned: String,
    val markedUnread: String,
    val archived: (Int) -> String,
    val backToChats: String,
    val clearTitle: (String) -> String,
    val clearBody: (String) -> String,
    val deleteTitle: (String) -> String,
    val deleteBody: (String) -> String,
    val leaveTitle: (String) -> String,
    val leaveBody: String,
    val cancel: String,
)

val EnglishChatList = ChatListStrings(
    action = {
        when (it) {
            ChatRowAction.Pin -> "Pin"
            ChatRowAction.Unpin -> "Unpin"
            ChatRowAction.MarkUnread -> "Mark as unread"
            ChatRowAction.MarkRead -> "Mark as read"
            ChatRowAction.Archive -> "Archive"
            ChatRowAction.Unarchive -> "Unarchive"
            ChatRowAction.Clear -> "Clear history"
            ChatRowAction.Delete -> "Delete chat"
            ChatRowAction.Leave -> "Leave group"
        }
    },
    pinned = "Pinned",
    markedUnread = "Marked as unread",
    archived = { "Archived · $it" },
    backToChats = "Back to chats",
    clearTitle = { "Clear the history with $it?" },
    clearBody = { "The messages are erased on this device only. $it keeps their copy, and the chat stays in your list." },
    deleteTitle = { "Delete the chat with $it?" },
    deleteBody = { "The contact and the messages are removed from this device. $it keeps their copy. To write again you add each other again." },
    leaveTitle = { "Leave $it?" },
    leaveBody = "You stop receiving its messages. The members keep the messages you sent. To come back someone has to invite you.",
    cancel = "Cancel",
)

val FrenchChatList = ChatListStrings(
    action = {
        when (it) {
            ChatRowAction.Pin -> "Épingler"
            ChatRowAction.Unpin -> "Désépingler"
            ChatRowAction.MarkUnread -> "Marquer comme non lu"
            ChatRowAction.MarkRead -> "Marquer comme lu"
            ChatRowAction.Archive -> "Archiver"
            ChatRowAction.Unarchive -> "Désarchiver"
            ChatRowAction.Clear -> "Effacer l’historique"
            ChatRowAction.Delete -> "Supprimer la discussion"
            ChatRowAction.Leave -> "Quitter le groupe"
        }
    },
    pinned = "Épinglée",
    markedUnread = "Marquée comme non lue",
    archived = { "Archivées · $it" },
    backToChats = "Retour aux discussions",
    clearTitle = { "Effacer l’historique avec $it ?" },
    clearBody = { "Les messages sont effacés sur cet appareil seulement. $it garde sa copie, et la discussion reste dans ta liste." },
    deleteTitle = { "Supprimer la discussion avec $it ?" },
    deleteBody = { "Le contact et les messages sont retirés de cet appareil. $it garde sa copie. Pour t’écrire de nouveau, il faudra t’ajouter à nouveau." },
    leaveTitle = { "Quitter $it ?" },
    leaveBody = "Tu ne recevras plus ses messages. Les membres gardent les messages que tu as envoyés. Pour revenir, quelqu’un devra t’inviter.",
    cancel = "Annuler",
)

val SpanishChatList = ChatListStrings(
    action = {
        when (it) {
            ChatRowAction.Pin -> "Fijar"
            ChatRowAction.Unpin -> "Desfijar"
            ChatRowAction.MarkUnread -> "Marcar como no leído"
            ChatRowAction.MarkRead -> "Marcar como leído"
            ChatRowAction.Archive -> "Archivar"
            ChatRowAction.Unarchive -> "Desarchivar"
            ChatRowAction.Clear -> "Borrar historial"
            ChatRowAction.Delete -> "Eliminar chat"
            ChatRowAction.Leave -> "Salir del grupo"
        }
    },
    pinned = "Fijado",
    markedUnread = "Marcado como no leído",
    archived = { "Archivados · $it" },
    backToChats = "Volver a los chats",
    clearTitle = { "¿Borrar el historial con $it?" },
    clearBody = { "Los mensajes se borran solo en este dispositivo. $it conserva su copia y el chat sigue en tu lista." },
    deleteTitle = { "¿Eliminar el chat con $it?" },
    deleteBody = { "El contacto y los mensajes se quitan de este dispositivo. $it conserva su copia. Para volver a escribiros tendréis que añadiros de nuevo." },
    leaveTitle = { "¿Salir de $it?" },
    leaveBody = "Dejarás de recibir sus mensajes. Los miembros conservan los mensajes que enviaste. Para volver, alguien tendrá que invitarte.",
    cancel = "Cancelar",
)

val RussianChatList = ChatListStrings(
    action = {
        when (it) {
            ChatRowAction.Pin -> "Закрепить"
            ChatRowAction.Unpin -> "Открепить"
            ChatRowAction.MarkUnread -> "Отметить непрочитанным"
            ChatRowAction.MarkRead -> "Отметить прочитанным"
            ChatRowAction.Archive -> "В архив"
            ChatRowAction.Unarchive -> "Вернуть из архива"
            ChatRowAction.Clear -> "Очистить историю"
            ChatRowAction.Delete -> "Удалить чат"
            ChatRowAction.Leave -> "Выйти из группы"
        }
    },
    pinned = "Закреплён",
    markedUnread = "Отмечен непрочитанным",
    archived = { "Архив · $it" },
    backToChats = "Назад к чатам",
    clearTitle = { "Очистить историю с $it?" },
    clearBody = { "Сообщения стираются только на этом устройстве. У $it остаётся своя копия, а чат остаётся в твоём списке." },
    deleteTitle = { "Удалить чат с $it?" },
    deleteBody = { "Контакт и сообщения удаляются с этого устройства. У $it остаётся своя копия. Чтобы писать снова, нужно добавить друг друга заново." },
    leaveTitle = { "Выйти из $it?" },
    leaveBody = "Сообщения группы больше не будут приходить. У участников останутся твои сообщения. Чтобы вернуться, нужно приглашение.",
    cancel = "Отмена",
)

val PolishChatList = ChatListStrings(
    action = {
        when (it) {
            ChatRowAction.Pin -> "Przypnij"
            ChatRowAction.Unpin -> "Odepnij"
            ChatRowAction.MarkUnread -> "Oznacz jako nieprzeczytane"
            ChatRowAction.MarkRead -> "Oznacz jako przeczytane"
            ChatRowAction.Archive -> "Archiwizuj"
            ChatRowAction.Unarchive -> "Przywróć z archiwum"
            ChatRowAction.Clear -> "Wyczyść historię"
            ChatRowAction.Delete -> "Usuń czat"
            ChatRowAction.Leave -> "Opuść grupę"
        }
    },
    pinned = "Przypięty",
    markedUnread = "Oznaczony jako nieprzeczytany",
    archived = { "Zarchiwizowane · $it" },
    backToChats = "Wróć do czatów",
    clearTitle = { "Wyczyścić historię z $it?" },
    clearBody = { "Wiadomości są usuwane tylko na tym urządzeniu. $it zachowuje swoją kopię, a czat zostaje na liście." },
    deleteTitle = { "Usunąć czat z $it?" },
    deleteBody = { "Kontakt i wiadomości są usuwane z tego urządzenia. $it zachowuje swoją kopię. Aby znów pisać, trzeba dodać się ponownie." },
    leaveTitle = { "Opuścić $it?" },
    leaveBody = "Przestaniesz otrzymywać wiadomości grupy. Członkowie zachowują wiadomości, które wysłano. Aby wrócić, ktoś musi cię zaprosić.",
    cancel = "Anuluj",
)
