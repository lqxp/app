package com.getqxchat.ui.i18n

import com.getqxchat.ui.core.CallOutcome

// The call history: rows, the row's sheet and the "clear" question.
// Drafts for fr, es, ru and pl that need a native review.

data class CallLogStrings(
    /** "Missed voice call", "Outgoing video call"…: missed, outgoing, video. */
    val kind: (Boolean, Boolean, Boolean) -> String,
    val outcome: (CallOutcome) -> String,
    val unknown: String,
    val callBack: (String, Boolean) -> String,
    val voiceCall: String,
    val videoCall: String,
    val delete: String,
    val clear: String,
    val clearTitle: String,
    val clearBody: String,
    val clearYes: String,
    val cancel: String,
    val localOnly: String,
    val disappears: (String) -> String,
)

val EnglishCallLog = CallLogStrings(
    kind = { missed, outgoing, video ->
        val what = if (video) "video call" else "voice call"
        when {
            missed -> "Missed $what"
            outgoing -> "Outgoing $what"
            else -> "Incoming $what"
        }
    },
    outcome = {
        when (it) {
            CallOutcome.Declined -> "Declined"
            CallOutcome.Cancelled -> "Cancelled"
            CallOutcome.NoAnswer -> "No answer"
            CallOutcome.Elsewhere -> "Answered on another device"
            CallOutcome.Failed -> "Did not connect"
            CallOutcome.Talked, CallOutcome.Missed -> ""
        }
    },
    unknown = "Unknown contact",
    callBack = { name, video -> if (video) "Video call $name" else "Voice call $name" },
    voiceCall = "Voice call",
    videoCall = "Video call",
    delete = "Delete from history",
    clear = "Clear",
    clearTitle = "Clear call history?",
    clearBody = "Every call leaves this device’s history. Your contacts keep theirs.",
    clearYes = "Clear history",
    cancel = "Cancel",
    localOnly = "Your call history stays on this device. It is never sent to the server or to your contacts.",
    disappears = { "Disappears at $it, like the chat’s messages." },
)

val FrenchCallLog = CallLogStrings(
    kind = { missed, outgoing, video ->
        val what = if (video) "Appel vidéo" else "Appel vocal"
        when {
            missed -> "$what manqué"
            outgoing -> "$what émis"
            else -> "$what reçu"
        }
    },
    outcome = {
        when (it) {
            CallOutcome.Declined -> "Refusé"
            CallOutcome.Cancelled -> "Annulé"
            CallOutcome.NoAnswer -> "Pas de réponse"
            CallOutcome.Elsewhere -> "Répondu sur un autre appareil"
            CallOutcome.Failed -> "Non connecté"
            CallOutcome.Talked, CallOutcome.Missed -> ""
        }
    },
    unknown = "Contact inconnu",
    callBack = { name, video -> if (video) "Appel vidéo à $name" else "Appel vocal à $name" },
    voiceCall = "Appel vocal",
    videoCall = "Appel vidéo",
    delete = "Supprimer de l’historique",
    clear = "Effacer",
    clearTitle = "Effacer l’historique des appels ?",
    clearBody = "Tous les appels quittent l’historique de cet appareil. Tes contacts gardent le leur.",
    clearYes = "Effacer l’historique",
    cancel = "Annuler",
    localOnly = "Ton historique d’appels reste sur cet appareil. Il n’est jamais envoyé au serveur ni à tes contacts.",
    disappears = { "Disparaît à $it, comme les messages de la discussion." },
)

val SpanishCallLog = CallLogStrings(
    kind = { missed, outgoing, video ->
        val what = if (video) "Videollamada" else "Llamada de voz"
        when {
            missed -> "$what perdida"
            outgoing -> "$what saliente"
            else -> "$what recibida"
        }
    },
    outcome = {
        when (it) {
            CallOutcome.Declined -> "Rechazada"
            CallOutcome.Cancelled -> "Cancelada"
            CallOutcome.NoAnswer -> "Sin respuesta"
            CallOutcome.Elsewhere -> "Respondida en otro dispositivo"
            CallOutcome.Failed -> "No se conectó"
            CallOutcome.Talked, CallOutcome.Missed -> ""
        }
    },
    unknown = "Contacto desconocido",
    callBack = { name, video -> if (video) "Videollamada a $name" else "Llamar a $name" },
    voiceCall = "Llamada de voz",
    videoCall = "Videollamada",
    delete = "Eliminar del historial",
    clear = "Borrar",
    clearTitle = "¿Borrar el historial de llamadas?",
    clearBody = "Todas las llamadas salen del historial de este dispositivo. Tus contactos conservan el suyo.",
    clearYes = "Borrar historial",
    cancel = "Cancelar",
    localOnly = "Tu historial de llamadas se queda en este dispositivo. Nunca se envía al servidor ni a tus contactos.",
    disappears = { "Desaparece a las $it, como los mensajes del chat." },
)

val RussianCallLog = CallLogStrings(
    kind = { missed, outgoing, video ->
        when {
            missed -> if (video) "Пропущенный видеозвонок" else "Пропущенный голосовой звонок"
            outgoing -> if (video) "Исходящий видеозвонок" else "Исходящий голосовой звонок"
            else -> if (video) "Входящий видеозвонок" else "Входящий голосовой звонок"
        }
    },
    outcome = {
        when (it) {
            CallOutcome.Declined -> "Отклонён"
            CallOutcome.Cancelled -> "Отменён"
            CallOutcome.NoAnswer -> "Нет ответа"
            CallOutcome.Elsewhere -> "Принят на другом устройстве"
            CallOutcome.Failed -> "Не удалось соединить"
            CallOutcome.Talked, CallOutcome.Missed -> ""
        }
    },
    unknown = "Неизвестный контакт",
    callBack = { name, video -> if (video) "Видеозвонок: $name" else "Позвонить: $name" },
    voiceCall = "Голосовой звонок",
    videoCall = "Видеозвонок",
    delete = "Удалить из истории",
    clear = "Очистить",
    clearTitle = "Очистить историю звонков?",
    clearBody = "Все звонки удалятся из истории этого устройства. У твоих контактов останется своя.",
    clearYes = "Очистить историю",
    cancel = "Отмена",
    localOnly = "История звонков хранится только на этом устройстве. Она никогда не отправляется на сервер или твоим контактам.",
    disappears = { "Исчезнет в $it, как сообщения чата." },
)

val PolishCallLog = CallLogStrings(
    kind = { missed, outgoing, video ->
        val what = if (video) "połączenie wideo" else "połączenie głosowe"
        when {
            missed -> "Nieodebrane $what"
            outgoing -> "Wychodzące $what"
            else -> "Przychodzące $what"
        }
    },
    outcome = {
        when (it) {
            CallOutcome.Declined -> "Odrzucone"
            CallOutcome.Cancelled -> "Anulowane"
            CallOutcome.NoAnswer -> "Brak odpowiedzi"
            CallOutcome.Elsewhere -> "Odebrane na innym urządzeniu"
            CallOutcome.Failed -> "Nie połączono"
            CallOutcome.Talked, CallOutcome.Missed -> ""
        }
    },
    unknown = "Nieznany kontakt",
    callBack = { name, video -> if (video) "Połączenie wideo: $name" else "Zadzwoń: $name" },
    voiceCall = "Połączenie głosowe",
    videoCall = "Połączenie wideo",
    delete = "Usuń z historii",
    clear = "Wyczyść",
    clearTitle = "Wyczyścić historię połączeń?",
    clearBody = "Wszystkie połączenia znikną z historii tego urządzenia. Twoje kontakty zachowają swoją.",
    clearYes = "Wyczyść historię",
    cancel = "Anuluj",
    localOnly = "Historia połączeń zostaje na tym urządzeniu. Nigdy nie trafia na serwer ani do Twoich kontaktów.",
    disappears = { "Zniknie o $it, jak wiadomości czatu." },
)
