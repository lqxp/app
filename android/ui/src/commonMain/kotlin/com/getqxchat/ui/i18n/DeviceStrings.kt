package com.getqxchat.ui.i18n

// Linked devices: the end of a pairing and the revocation of a
// device. Drafts for fr, es, ru and pl that need a native review.

data class DeviceStrings(
    /** The account's device, once the user picked the code: the new device is being added. */
    val adding: String,
    /** The account's device, once the new device is in. Says honestly when it gets what. */
    val linked: String,
    val revoke: String,
    val revokeTitle: (name: String) -> String,
    val revokeBody: (name: String) -> String,
    val cancel: String,
    /** The line after the newest message copied from another device when this one was linked. */
    val imported: (device: String) -> String,
    val importedUnnamed: String,
)

private val EnglishDevices = DeviceStrings(
    adding = "Confirmed. Adding the new device to your devices…",
    linked = "The new device is linked. Your contacts' names reach it within ten minutes, your chats one by one within a few hours. A one-to-one chat brings its last seven days of messages; a group starts from now.",
    revoke = "Revoke",
    revokeTitle = { "Revoke $it?" },
    revokeBody = { "$it leaves your devices and your chats. From now on it can no longer read anything new. To use it again, link it again." },
    imported = { "Messages above copied from $it" },
    importedUnnamed = "Messages above copied from your other device",
    cancel = "Cancel",
)

private val FrenchDevices = DeviceStrings(
    adding = "Confirmé. Ajout du nouvel appareil à tes appareils…",
    linked = "Le nouvel appareil est associé. Les noms de tes contacts lui parviennent dans les dix minutes, tes discussions une à une dans les heures qui suivent. Une discussion à deux apporte ses sept derniers jours de messages ; un groupe commence maintenant.",
    revoke = "Révoquer",
    revokeTitle = { "Révoquer $it ?" },
    revokeBody = { "$it quitte tes appareils et tes discussions. Il ne peut plus rien lire de nouveau à partir de maintenant. Pour l’utiliser de nouveau, associe-le de nouveau." },
    imported = { "Messages ci-dessus copiés depuis $it" },
    importedUnnamed = "Messages ci-dessus copiés depuis ton autre appareil",
    cancel = "Annuler",
)

private val SpanishDevices = DeviceStrings(
    adding = "Confirmado. Añadiendo el dispositivo nuevo a tus dispositivos…",
    linked = "El dispositivo nuevo está vinculado. Los nombres de tus contactos le llegan en diez minutos, tus chats uno a uno en unas horas. Un chat de dos trae sus últimos siete días de mensajes; un grupo empieza ahora.",
    revoke = "Revocar",
    revokeTitle = { "¿Revocar $it?" },
    revokeBody = { "$it sale de tus dispositivos y de tus chats. Desde ahora ya no puede leer nada nuevo. Para volver a usarlo, vincúlalo de nuevo." },
    imported = { "Mensajes de arriba copiados desde $it" },
    importedUnnamed = "Mensajes de arriba copiados desde tu otro dispositivo",
    cancel = "Cancelar",
)

private val RussianDevices = DeviceStrings(
    adding = "Подтверждено. Добавляем новое устройство к твоим устройствам…",
    linked = "Новое устройство привязано. Имена контактов появятся на нём в течение десяти минут, чаты — по одному в течение нескольких часов. Личный чат приносит сообщения за последние семь дней; группа начинается с этого момента.",
    revoke = "Отозвать",
    revokeTitle = { "Отозвать $it?" },
    revokeBody = { "$it покидает твои устройства и твои чаты. С этого момента оно не может читать ничего нового. Чтобы снова им пользоваться, привяжи его заново." },
    imported = { "Сообщения выше скопированы с устройства $it" },
    importedUnnamed = "Сообщения выше скопированы с другого твоего устройства",
    cancel = "Отмена",
)

private val PolishDevices = DeviceStrings(
    adding = "Potwierdzono. Dodawanie nowego urządzenia do twoich urządzeń…",
    linked = "Nowe urządzenie jest połączone. Nazwy kontaktów dotrą do niego w ciągu dziesięciu minut, czaty po kolei w ciągu kilku godzin. Czat jeden na jeden przynosi wiadomości z ostatnich siedmiu dni; grupa zaczyna się od teraz.",
    revoke = "Odwołaj",
    revokeTitle = { "Odwołać $it?" },
    revokeBody = { "$it opuszcza twoje urządzenia i twoje czaty. Od teraz nie może czytać niczego nowego. Aby znów go używać, połącz je ponownie." },
    imported = { "Wiadomości powyżej skopiowane z urządzenia $it" },
    importedUnnamed = "Wiadomości powyżej skopiowane z twojego drugiego urządzenia",
    cancel = "Anuluj",
)

/**
 * The linked-device strings of a language. Kept beside [Strings], not in
 * it, so this feature adds no field to the five language objects.
 */
val Strings.linkedDevices: DeviceStrings
    get() = when {
        this === French -> FrenchDevices
        this === Spanish -> SpanishDevices
        this === Russian -> RussianDevices
        this === Polish -> PolishDevices
        else -> EnglishDevices
    }
