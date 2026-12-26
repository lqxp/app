package com.getqxchat.ui.i18n

import com.getqxchat.ui.core.Lost

/** Forward, pin, ticks and message info, "not sent yet" and delete for me. */
data class ActsStrings(
    val forward: String,
    val forwardTitle: String,
    val forwarded: String,
    /** The message cannot be forwarded: view-once, expired or deleted. */
    val forwardRefused: String,
    val forwardFileToGroup: String,
    val forwardMost: String,
    val forwardSend: (n: Int) -> String,
    val forwardFailed: String,
    val pin: String,
    val unpin: String,
    /** Star / saved messages: this device's own mark. */
    val save: String,
    val unsave: String,
    val pinnedOf: (n: Int, of: Int) -> String,
    val sentAt: String,
    val delivered: String,
    val deliveredAt: String,
    val readAt: String,
    val notYet: String,
    val arrivalNote: String,
    val seenByHeader: String,
    val notSentYet: (minutes: Int) -> String,
    val lost: (Lost) -> String,
    val tryNow: String,
    val deleteForMe: String,
    val deletedForMe: String,
    val undo: String,
)

val EnglishActs = ActsStrings(
    forward = "Forward",
    forwardTitle = "Forward to",
    forwarded = "Forwarded",
    forwardRefused = "This message cannot be forwarded: it is view-once, expired or deleted.",
    forwardFileToGroup = "Files cannot go to groups yet",
    forwardMost = "Up to 8 chats at once",
    forwardSend = { "Send to $it" },
    forwardFailed = "Not forwarded. Check the chats and try again.",
    pin = "Pin",
    unpin = "Unpin",
    save = "Save",
    unsave = "Unsave",
    pinnedOf = { n, of -> "Pinned message $n of $of" },
    sentAt = "Sent",
    delivered = "Delivered",
    deliveredAt = "Delivered",
    readAt = "Read",
    notYet = "Not yet",
    arrivalNote = "Times are when this device received the receipt, not the other person’s clock.",
    seenByHeader = "Seen by",
    notSentYet = { "Not sent yet · $it min" },
    lost = {
        when (it) {
            Lost.Message -> "Not sent: it waited too long for the new key to be confirmed."
            Lost.Edit -> "Change not sent: the other person still sees the earlier text."
            Lost.Delete -> "Not deleted for the other person, who still has this message."
            Lost.MaybeMessage -> "May not have arrived: it was sent, but nothing confirmed it."
            Lost.Unknown -> "Something about this message did not reach the other person. Update QxChat to see what."
        }
    },
    tryNow = "Try now",
    deleteForMe = "Delete for me",
    deletedForMe = "Deleted on this device",
    undo = "Undo",
)

val FrenchActs = ActsStrings(
    forward = "Transférer",
    forwardTitle = "Transférer à",
    forwarded = "Transféré",
    forwardRefused = "Ce message ne peut pas être transféré : il est à vue unique, expiré ou supprimé.",
    forwardFileToGroup = "Les fichiers ne vont pas encore vers les groupes",
    forwardMost = "Jusqu’à 8 discussions à la fois",
    forwardSend = { "Envoyer à $it" },
    forwardFailed = "Non transféré. Vérifie les discussions et réessaie.",
    pin = "Épingler",
    unpin = "Désépingler",
    save = "Enregistrer",
    unsave = "Ne plus enregistrer",
    pinnedOf = { n, of -> "Message épinglé $n sur $of" },
    sentAt = "Envoyé",
    delivered = "Remis",
    deliveredAt = "Remis",
    readAt = "Lu",
    notYet = "Pas encore",
    arrivalNote = "Ces heures sont celles où cet appareil a reçu l’accusé, pas l’horloge de l’autre personne.",
    seenByHeader = "Vu par",
    notSentYet = { "Pas encore envoyé · $it min" },
    lost = {
        when (it) {
            Lost.Message -> "Non envoyé : l’attente de la confirmation de la nouvelle clé a été trop longue."
            Lost.Edit -> "Modification non envoyée : l’autre personne voit encore l’ancien texte."
            Lost.Delete -> "Non supprimé chez l’autre personne, qui a encore ce message."
            Lost.MaybeMessage -> "Peut-être pas arrivé : envoyé, mais rien ne l’a confirmé."
            Lost.Unknown -> "Une partie de ce message n’est pas arrivée chez l’autre personne. Mets QxChat à jour pour savoir laquelle."
        }
    },
    tryNow = "Réessayer maintenant",
    deleteForMe = "Supprimer pour moi",
    deletedForMe = "Supprimé sur cet appareil",
    undo = "Annuler",
)

val SpanishActs = ActsStrings(
    forward = "Reenviar",
    forwardTitle = "Reenviar a",
    forwarded = "Reenviado",
    forwardRefused = "Este mensaje no se puede reenviar: es de una sola vista, caducó o se borró.",
    forwardFileToGroup = "Los archivos aún no van a grupos",
    forwardMost = "Hasta 8 chats a la vez",
    forwardSend = { "Enviar a $it" },
    forwardFailed = "No se reenvió. Revisa los chats e inténtalo de nuevo.",
    pin = "Fijar",
    unpin = "Desfijar",
    save = "Guardar",
    unsave = "Quitar de guardados",
    pinnedOf = { n, of -> "Mensaje fijado $n de $of" },
    sentAt = "Enviado",
    delivered = "Entregado",
    deliveredAt = "Entregado",
    readAt = "Leído",
    notYet = "Aún no",
    arrivalNote = "Las horas son las de este dispositivo al recibir el acuse, no el reloj de la otra persona.",
    seenByHeader = "Visto por",
    notSentYet = { "Aún sin enviar · $it min" },
    lost = {
        when (it) {
            Lost.Message -> "No enviado: esperó demasiado a que se confirmara la clave nueva."
            Lost.Edit -> "Cambio no enviado: la otra persona sigue viendo el texto anterior."
            Lost.Delete -> "No se eliminó para la otra persona, que aún tiene este mensaje."
            Lost.MaybeMessage -> "Puede que no haya llegado: se envió, pero nada lo confirmó."
            Lost.Unknown -> "Algo de este mensaje no llegó a la otra persona. Actualiza QxChat para saber qué."
        }
    },
    tryNow = "Intentar ahora",
    deleteForMe = "Borrar para mí",
    deletedForMe = "Eliminado en este dispositivo",
    undo = "Deshacer",
)

val RussianActs = ActsStrings(
    forward = "Переслать",
    forwardTitle = "Переслать в",
    forwarded = "Пересланное",
    forwardRefused = "Это сообщение нельзя переслать: оно одноразовое, истекло или удалено.",
    forwardFileToGroup = "Файлы пока нельзя отправлять в группы",
    forwardMost = "Не больше 8 чатов за раз",
    forwardSend = { "Отправить: $it" },
    forwardFailed = "Не переслано. Проверь чаты и повтори.",
    pin = "Закрепить",
    unpin = "Открепить",
    save = "Сохранить",
    unsave = "Убрать из сохранённых",
    pinnedOf = { n, of -> "Закреплённое сообщение $n из $of" },
    sentAt = "Отправлено",
    delivered = "Доставлено",
    deliveredAt = "Доставлено",
    readAt = "Прочитано",
    notYet = "Ещё нет",
    arrivalNote = "Время показывает, когда это устройство получило отчёт, а не часы собеседника.",
    seenByHeader = "Прочитали",
    notSentYet = { "Ещё не отправлено · $it мин" },
    lost = {
        when (it) {
            Lost.Message -> "Не отправлено: подтверждение нового ключа заняло слишком много времени."
            Lost.Edit -> "Правка не отправлена: собеседник по-прежнему видит прежний текст."
            Lost.Delete -> "Не удалено у собеседника: у него осталось это сообщение."
            Lost.MaybeMessage -> "Возможно, не дошло: отправлено, но без подтверждения."
            Lost.Unknown -> "Что-то в этом сообщении не дошло до собеседника. Обнови QxChat, чтобы узнать, что именно."
        }
    },
    tryNow = "Повторить сейчас",
    deleteForMe = "Удалить у меня",
    deletedForMe = "Удалено на этом устройстве",
    undo = "Отменить",
)

val PolishActs = ActsStrings(
    forward = "Przekaż dalej",
    forwardTitle = "Przekaż do",
    forwarded = "Przekazano",
    forwardRefused = "Tej wiadomości nie można przekazać: jest jednorazowa, wygasła lub usunięta.",
    forwardFileToGroup = "Plików nie można jeszcze wysyłać do grup",
    forwardMost = "Do 8 czatów naraz",
    forwardSend = { "Wyślij do: $it" },
    forwardFailed = "Nie przekazano. Sprawdź czaty i spróbuj ponownie.",
    pin = "Przypnij",
    unpin = "Odepnij",
    save = "Zapisz",
    unsave = "Usuń z zapisanych",
    pinnedOf = { n, of -> "Przypięta wiadomość $n z $of" },
    sentAt = "Wysłano",
    delivered = "Dostarczono",
    deliveredAt = "Dostarczono",
    readAt = "Przeczytano",
    notYet = "Jeszcze nie",
    arrivalNote = "Godziny to chwila, gdy to urządzenie dostało potwierdzenie, a nie zegar drugiej osoby.",
    seenByHeader = "Widziane przez",
    notSentYet = { "Jeszcze nie wysłano · $it min" },
    lost = {
        when (it) {
            Lost.Message -> "Nie wysłano: potwierdzenie nowego klucza trwało zbyt długo."
            Lost.Edit -> "Zmiany nie wysłano: druga osoba nadal widzi poprzedni tekst."
            Lost.Delete -> "Nie usunięto u drugiej osoby, która nadal ma tę wiadomość."
            Lost.MaybeMessage -> "Mogło nie dotrzeć: wysłano, ale nic tego nie potwierdziło."
            Lost.Unknown -> "Coś z tej wiadomości nie dotarło do drugiej osoby. Zaktualizuj QxChat, aby sprawdzić co."
        }
    },
    tryNow = "Spróbuj teraz",
    deleteForMe = "Usuń u mnie",
    deletedForMe = "Usunięto na tym urządzeniu",
    undo = "Cofnij",
)
