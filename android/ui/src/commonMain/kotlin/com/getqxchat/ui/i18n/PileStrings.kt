package com.getqxchat.ui.i18n

import com.getqxchat.ui.core.StatusKind

/** Discussions as long as nobody is there: our code, our link, and a friend's link or code; the shell around the list. */
data class PileStrings(
    /** The open sheet of our QR code: what to do with it. */
    val scanMe: String,
    val shareLink: String,
    val copyLink: String,
    val shortCode: String,
    /** No link was made yet and there is no network. */
    val codeComes: String,
    val waiting: String,
    val myCode: String,
    val linkOnce: String,
    val linkCopied: String,
    val pasteLink: String,
    val notALink: String,
    val typeCode: String,
    val newShortCode: String,
    val useCode: String,
    val checkingCode: String,
    val wrongCode: String,
    val codeExpired: String,
    val newCode: String,
    /** Our own short code; the time is "9:41". */
    val validFor: (String) -> String,
    val offline: String,
    val you: String,
    val yesterday: String,
    /** A chat whose messages do not notify. */
    val silent: String,
    val clearSearch: String,
    val status: (StatusKind) -> String,
)

val EnglishPile = PileStrings(
    scanMe = "Let a friend scan this screen.",
    shareLink = "Share the link",
    copyLink = "Copy the link",
    shortCode = "Short code",
    codeComes = "Your code comes with the network.",
    waiting = "Waiting for the network",
    myCode = "My code",
    linkOnce = "Your link works once.",
    linkCopied = "Link copied",
    pasteLink = "Paste an invitation link",
    notALink = "This is not a QxChat invitation link.",
    typeCode = "Type a code",
    newShortCode = "New short code",
    useCode = "Use the code",
    checkingCode = "Checking the code…",
    wrongCode = "This code is unknown, already used or expired. Ask for a new one.",
    codeExpired = "This code has expired.",
    newCode = "New code",
    validFor = { "Valid for $it" },
    offline = "You are offline",
    you = "You",
    yesterday = "Yesterday",
    silent = "Notifications off",
    clearSearch = "Clear",
    status = {
        when (it) {
            StatusKind.Online -> "Available"
            StatusKind.Idle -> "Back soon"
            StatusKind.DoNotDisturb -> "Do not disturb"
            StatusKind.Invisible -> "Invisible"
            StatusKind.Busy, StatusKind.Away -> ""
        }
    },
)

val FrenchPile = PileStrings(
    scanMe = "Fais scanner cet écran à un ami.",
    shareLink = "Partager le lien",
    copyLink = "Copier le lien",
    shortCode = "Code court",
    codeComes = "Ton code arrive avec le réseau.",
    waiting = "En attente du réseau",
    myCode = "Mon code",
    linkOnce = "Ton lien ne sert qu’une fois.",
    linkCopied = "Lien copié",
    pasteLink = "Colle un lien d’invitation",
    notALink = "Ce n’est pas un lien d’invitation QxChat.",
    typeCode = "Saisir un code",
    newShortCode = "Nouveau code court",
    useCode = "Utiliser le code",
    checkingCode = "Vérification du code…",
    wrongCode = "Ce code est inconnu, déjà utilisé ou expiré. Demandes-en un nouveau.",
    codeExpired = "Ce code a expiré.",
    newCode = "Nouveau code",
    validFor = { "Valable encore $it" },
    offline = "Tu es hors ligne",
    you = "Toi",
    yesterday = "Hier",
    silent = "Notifications coupées",
    clearSearch = "Effacer",
    status = {
        when (it) {
            StatusKind.Online -> "Disponible"
            StatusKind.Idle -> "Je reviens"
            StatusKind.DoNotDisturb -> "Ne pas déranger"
            StatusKind.Invisible -> "Invisible"
            StatusKind.Busy, StatusKind.Away -> ""
        }
    },
)

val SpanishPile = PileStrings(
    scanMe = "Deja que un amigo escanee esta pantalla.",
    shareLink = "Compartir el enlace",
    copyLink = "Copiar el enlace",
    shortCode = "Código corto",
    codeComes = "Tu código llega con la red.",
    waiting = "Esperando la red",
    myCode = "Mi código",
    linkOnce = "Tu enlace sirve una sola vez.",
    linkCopied = "Enlace copiado",
    pasteLink = "Pega un enlace de invitación",
    notALink = "No es un enlace de invitación de QxChat.",
    typeCode = "Escribe un código",
    newShortCode = "Nuevo código corto",
    useCode = "Usar el código",
    checkingCode = "Comprobando el código…",
    wrongCode = "Este código es desconocido, ya se usó o caducó. Pide uno nuevo.",
    codeExpired = "Este código ha caducado.",
    newCode = "Nuevo código",
    validFor = { "Válido durante $it" },
    offline = "Estás sin conexión",
    you = "Tú",
    yesterday = "Ayer",
    silent = "Notificaciones desactivadas",
    clearSearch = "Borrar",
    status = {
        when (it) {
            StatusKind.Online -> "Disponible"
            StatusKind.Idle -> "Vuelvo pronto"
            StatusKind.DoNotDisturb -> "No molestar"
            StatusKind.Invisible -> "Invisible"
            StatusKind.Busy, StatusKind.Away -> ""
        }
    },
)

val RussianPile = PileStrings(
    scanMe = "Дай другу отсканировать этот экран.",
    shareLink = "Поделиться ссылкой",
    copyLink = "Скопировать ссылку",
    shortCode = "Короткий код",
    codeComes = "Код появится вместе с сетью.",
    waiting = "Ожидание сети",
    myCode = "Мой код",
    linkOnce = "Твоя ссылка работает один раз.",
    linkCopied = "Ссылка скопирована",
    pasteLink = "Вставь ссылку-приглашение",
    notALink = "Это не ссылка-приглашение QxChat.",
    typeCode = "Введи код",
    newShortCode = "Новый короткий код",
    useCode = "Использовать код",
    checkingCode = "Проверка кода…",
    wrongCode = "Этот код неизвестен, уже использован или истёк. Попроси новый.",
    codeExpired = "Срок действия кода истёк.",
    newCode = "Новый код",
    validFor = { "Действует ещё $it" },
    offline = "Ты не в сети",
    you = "Ты",
    yesterday = "Вчера",
    silent = "Уведомления выключены",
    clearSearch = "Очистить",
    status = {
        when (it) {
            StatusKind.Online -> "На связи"
            StatusKind.Idle -> "Скоро буду"
            StatusKind.DoNotDisturb -> "Не беспокоить"
            StatusKind.Invisible -> "Невидимка"
            StatusKind.Busy, StatusKind.Away -> ""
        }
    },
)

val PolishPile = PileStrings(
    scanMe = "Daj znajomemu zeskanować ten ekran.",
    shareLink = "Udostępnij link",
    copyLink = "Kopiuj link",
    shortCode = "Krótki kod",
    codeComes = "Kod pojawi się razem z siecią.",
    waiting = "Czekam na sieć",
    myCode = "Mój kod",
    linkOnce = "Twój link działa jeden raz.",
    linkCopied = "Link skopiowany",
    pasteLink = "Wklej link z zaproszeniem",
    notALink = "To nie jest link z zaproszeniem do QxChat.",
    typeCode = "Wpisz kod",
    newShortCode = "Nowy krótki kod",
    useCode = "Użyj kodu",
    checkingCode = "Sprawdzanie kodu…",
    wrongCode = "Ten kod jest nieznany, został już użyty albo wygasł. Poproś o nowy.",
    codeExpired = "Ten kod wygasł.",
    newCode = "Nowy kod",
    validFor = { "Ważny jeszcze $it" },
    offline = "Jesteś offline",
    you = "Ty",
    yesterday = "Wczoraj",
    silent = "Powiadomienia wyłączone",
    clearSearch = "Wyczyść",
    status = {
        when (it) {
            StatusKind.Online -> "Mam czas"
            StatusKind.Idle -> "Zaraz wracam"
            StatusKind.DoNotDisturb -> "Nie przeszkadzać"
            StatusKind.Invisible -> "Niewidoczny"
            StatusKind.Busy, StatusKind.Away -> ""
        }
    },
)
