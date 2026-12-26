package com.getqxchat.ui.i18n

/** A chat's notification content and the screen privacy rows where the platform cannot honour them. */
data class OpsecStrings(
    val notifyLabel: String,
    val notifyHidden: String,
    val notifySender: String,
    val notifyFull: String,
    val notifyHint: String,
    val notifyMaximum: String,
    val androidOnly: String,
    val memoryOnlyUnavailable: String,
)

val EnglishOpsec = OpsecStrings(
    notifyLabel = "Notifications of this chat",
    notifyHidden = "Hidden",
    notifySender = "Sender",
    notifyFull = "Full",
    notifyHint = "Hidden says \"New message\". Sender adds the name, Full the start of the message. The lock screen shows the same.",
    notifyMaximum = "The Maximum privacy profile shows only \"New message\".",
    androidOnly = "Only in the Android app: this computer cannot stop it.",
    memoryOnlyUnavailable = "Not available yet: the encrypted vault is still written to disk.",
)

val FrenchOpsec = OpsecStrings(
    notifyLabel = "Notifications de ce chat",
    notifyHidden = "Masqué",
    notifySender = "Expéditeur",
    notifyFull = "Complet",
    notifyHint = "Masqué affiche « Nouveau message ». Expéditeur ajoute le nom, Complet le début du message. L’écran de verrouillage montre la même chose.",
    notifyMaximum = "Le profil de confidentialité Maximum affiche seulement « Nouveau message ».",
    androidOnly = "Seulement dans l’application Android : cet ordinateur ne peut pas l’empêcher.",
    memoryOnlyUnavailable = "Pas encore disponible : le coffre chiffré est toujours écrit sur le disque.",
)

val SpanishOpsec = OpsecStrings(
    notifyLabel = "Notificaciones de este chat",
    notifyHidden = "Oculto",
    notifySender = "Remitente",
    notifyFull = "Completo",
    notifyHint = "Oculto muestra «Mensaje nuevo». Remitente añade el nombre y Completo el inicio del mensaje. La pantalla de bloqueo muestra lo mismo.",
    notifyMaximum = "El perfil de privacidad Máximo solo muestra «Mensaje nuevo».",
    androidOnly = "Solo en la app de Android: este ordenador no puede impedirlo.",
    memoryOnlyUnavailable = "Aún no disponible: la bóveda cifrada sigue escribiéndose en el disco.",
)

val RussianOpsec = OpsecStrings(
    notifyLabel = "Уведомления этого чата",
    notifyHidden = "Скрыто",
    notifySender = "Отправитель",
    notifyFull = "Полностью",
    notifyHint = "«Скрыто» показывает «Новое сообщение». «Отправитель» добавляет имя, «Полностью» — начало сообщения. На экране блокировки то же самое.",
    notifyMaximum = "Профиль конфиденциальности «Максимальный» показывает только «Новое сообщение».",
    androidOnly = "Только в приложении для Android: этот компьютер не может это запретить.",
    memoryOnlyUnavailable = "Пока недоступно: зашифрованное хранилище по-прежнему записывается на диск.",
)

val PolishOpsec = OpsecStrings(
    notifyLabel = "Powiadomienia z tego czatu",
    notifyHidden = "Ukryte",
    notifySender = "Nadawca",
    notifyFull = "Pełne",
    notifyHint = "Ukryte pokazuje „Nowa wiadomość”. Nadawca dodaje nazwę, Pełne początek wiadomości. Ekran blokady pokazuje to samo.",
    notifyMaximum = "Profil prywatności Maksymalny pokazuje tylko „Nowa wiadomość”.",
    androidOnly = "Tylko w aplikacji na Androida: ten komputer nie może tego zablokować.",
    memoryOnlyUnavailable = "Jeszcze niedostępne: zaszyfrowany sejf jest nadal zapisywany na dysku.",
)
