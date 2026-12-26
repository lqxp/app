package com.getqxchat.ui.i18n

import com.getqxchat.ui.state.Problem

/** The unlock methods of this device: first run, lock screen and settings. */
data class UnlockStrings(
    val pin: String,
    val biometric: String,
    /** The passphrase chosen beside another method. */
    val passphraseBackup: String,
    val passphraseRule: String,
    val pinRule: String,
    val newPin: String,
    val newPinAgain: String,
    val enterPin: String,
    /** In the empty field of the lock screen. */
    val yourPassphrase: String,
    val openFingerprint: String,
    /** Where the phone may use the face, or cannot say. */
    val openBiometric: String,
    val retryBiometric: String,
    /** These two only where it is a fingerprint. */
    val biometricCancelled: String,
    val biometricLost: String,
    val oneMoment: String,
    val digitsTyped: (Int) -> String,
    val deleteDigit: String,
    val pinWaits: String,
    val pinNextTry: String,
    val triesLeft: (Int) -> String,
    val title: String,
    val passphraseMissing: String,
    val passphraseMissingBody: String,
    val passphraseLostBody: String,
    val later: String,
    val changePassphrase: String,
    val changePin: String,
    val oldScreenLock: String,
    val confirm: String,
    val confirmSystem: String,
    val currentPassphrase: String,
    val erase: String,
    val eraseNever: String,
    val eraseAfter: (Int) -> String,
    val eraseNote: String,
    /** The problems of this feature; null for the others. */
    val problem: (Problem) -> String?,
    /** The same ones on a page of the vault: a few words for the title, then one sentence where it helps. */
    val said: (Problem) -> Said?,
)

/** What went wrong: [title] takes the place of the page's own. */
data class Said(val title: String, val sentence: String? = null)

val EnglishUnlock = UnlockStrings(
    pin = "PIN code",
    biometric = "Fingerprint or face",
    passphraseBackup = "Backup passphrase",
    passphraseRule = "At least 12 characters",
    pinRule = "6 to 12 digits",
    newPin = "Choose a code",
    newPinAgain = "Type it again",
    enterPin = "Your code",
    yourPassphrase = "Your passphrase",
    openFingerprint = "Open with your fingerprint",
    openBiometric = "Open with your fingerprint or face",
    retryBiometric = "Tap to try again",
    biometricCancelled = "Fingerprint cancelled",
    biometricLost = "Fingerprint lost",
    oneMoment = "One moment",
    digitsTyped = { "Digits typed: $it" },
    deleteDigit = "Delete the last digit",
    pinWaits = "Too many wrong tries",
    pinNextTry = "Next try in",
    triesLeft = { n -> if (n == 1) "1 more try, then this account’s data on this device is erased." else "$n more tries, then this account’s data on this device is erased." },
    title = "Unlocking QxChat",
    passphraseMissing = "Not set: your messages depend on the phone’s lock",
    passphraseMissingBody = "If this device’s lock changes, only a passphrase still opens your messages.",
    passphraseLostBody = "Your passphrase no longer opens QxChat on this device. Choose a new one: it lets you in if your other way to unlock stops working.",
    later = "Later",
    changePassphrase = "Change the passphrase",
    changePin = "Change the PIN code",
    oldScreenLock = "The way you unlock today. Turn on fingerprint or face to replace it.",
    confirm = "Type your current passphrase to confirm.",
    confirmSystem = "Confirm the way you unlock today.",
    currentPassphrase = "Current passphrase",
    erase = "Erase data after wrong tries",
    eraseNever = "Never",
    eraseAfter = { "$it tries" },
    eraseNote = "After that many wrong tries in a row, this account’s messages and keys on this device are erased for good. Anyone holding the device can cause it.",
    problem = {
        when (it) {
            Problem.WrongPin -> "Wrong PIN code."
            Problem.WeakPin -> "Too easy to guess. Avoid runs such as 123456."
            Problem.PinsDiffer -> "The two PIN codes differ. Start again."
            Problem.OnlyPassphrase -> "Too many wrong tries. Only your passphrase opens QxChat now."
            Problem.LastTry -> "One more wrong try would erase this account’s data on this device, so it is not possible here. End the call or lock QxChat first."
            Problem.NotCounted -> "Wrong passphrase. The try could not be counted, so nothing is erased. Free some storage."
            Problem.CountStuck -> "A try could not be counted, so it could not erase anything. Free some storage."
            Problem.KeyNotGiven -> "This device did not give the key that goes with your passphrase. Try again; if it lasts, restart the device."
            Problem.Erased -> "Too many wrong tries: this account’s data on this device was erased. Create new protection, then sign in or recover your account."
            Problem.MethodLost -> "This way of unlocking stopped working: the lock or the fingerprints of this device may have changed. Open QxChat another way, then turn it on again in the settings."
            Problem.PassphraseLost -> "Your passphrase no longer opens QxChat on this device. Choose a new one in the settings."
            Problem.NoSecureHardware -> "This phone has no secure chip for a PIN code. Use your passphrase."
            else -> null
        }
    },
    said = {
        when (it) {
            Problem.WrongPin -> Said("Wrong code")
            Problem.WrongPassphrase -> Said("Wrong passphrase")
            Problem.OnlyPassphrase -> Said("Too many tries", "Only your passphrase opens QxChat now.")
            Problem.LastTry -> Said("Last try", "One more mistake would erase this account’s data on this device. End the call or lock QxChat first.")
            Problem.NotCounted -> Said("Wrong passphrase", "This device is full: the try was not counted, nothing is erased.")
            Problem.CountStuck -> Said("Try again", "This device is full: a try was not counted, nothing is erased.")
            Problem.KeyNotGiven -> Said("Try again", "This device did not give the key. If it goes on, restart it.")
            Problem.MethodLost -> Said("Open another way", "This device’s lock or fingerprints may have changed.")
            Problem.PassphraseLost -> Said("Passphrase lost", "It no longer opens QxChat on this device. Choose a new one in the settings.")
            Problem.Erased -> Said("Everything is erased", "Too many tries: this account’s data on this device is gone.")
            Problem.WeakPin -> Said("Too easy to guess", "Avoid runs such as 123456.")
            Problem.PinsDiffer -> Said("The two codes differ")
            Problem.WeakPassphrase -> Said("Too easy to guess", "Take several words, or letters with digits and symbols.")
            Problem.NoSecureHardware -> Said("No code here", "This phone has no secure chip for a code. Use your passphrase.")
            else -> null
        }
    },
)

val FrenchUnlock = UnlockStrings(
    pin = "Code",
    biometric = "Empreinte ou visage",
    passphraseBackup = "Phrase secrète de secours",
    passphraseRule = "Au moins 12 caractères",
    pinRule = "6 à 12 chiffres",
    newPin = "Choisis un code",
    newPinAgain = "Encore une fois",
    enterPin = "Ton code",
    yourPassphrase = "Ta phrase secrète",
    openFingerprint = "Ouvrir avec ton empreinte",
    openBiometric = "Ouvrir avec ton empreinte ou ton visage",
    retryBiometric = "Toucher pour réessayer",
    biometricCancelled = "Empreinte annulée",
    biometricLost = "Empreinte perdue",
    oneMoment = "Un instant",
    digitsTyped = { "Chiffres tapés : $it" },
    deleteDigit = "Effacer le dernier chiffre",
    pinWaits = "Trop d’erreurs",
    pinNextTry = "Prochain essai dans",
    triesLeft = { n -> if (n == 1) "Encore 1 essai, puis les données de ce compte sur cet appareil sont effacées." else "Encore $n essais, puis les données de ce compte sur cet appareil sont effacées." },
    title = "Déverrouillage de QxChat",
    passphraseMissing = "Non définie : tes messages dépendent du verrou du téléphone",
    passphraseMissingBody = "Si le verrouillage de cet appareil change, seule une phrase secrète ouvrira encore tes messages.",
    passphraseLostBody = "Ta phrase secrète n’ouvre plus QxChat sur cet appareil. Choisis-en une nouvelle : elle te laissera entrer si ton autre façon de déverrouiller cesse de marcher.",
    later = "Plus tard",
    changePassphrase = "Changer la phrase secrète",
    changePin = "Changer le code PIN",
    oldScreenLock = "Ta façon actuelle de déverrouiller. Active l’empreinte ou le visage pour la remplacer.",
    confirm = "Tape ta phrase secrète actuelle pour confirmer.",
    confirmSystem = "Confirme avec ta façon actuelle de déverrouiller.",
    currentPassphrase = "Phrase secrète actuelle",
    erase = "Effacer les données après des erreurs",
    eraseNever = "Jamais",
    eraseAfter = { "$it essais" },
    eraseNote = "Après ce nombre d’erreurs de suite, les messages et les clés de ce compte sur cet appareil sont effacés pour de bon. Toute personne qui tient l’appareil peut le provoquer.",
    problem = {
        when (it) {
            Problem.WrongPin -> "Code PIN incorrect."
            Problem.WeakPin -> "Trop facile à deviner. Évite les suites comme 123456."
            Problem.PinsDiffer -> "Les deux codes PIN diffèrent. Recommence."
            Problem.OnlyPassphrase -> "Trop d’erreurs. Seule ta phrase secrète ouvre QxChat maintenant."
            Problem.LastTry -> "Une erreur de plus effacerait les données de ce compte sur cet appareil : ce n’est pas possible ici. Termine l’appel ou verrouille d’abord QxChat."
            Problem.NotCounted -> "Phrase secrète incorrecte. L’essai n’a pas pu être compté, donc rien n’est effacé. Libère de l’espace."
            Problem.CountStuck -> "Un essai n’a pas pu être compté : il ne pouvait rien effacer. Libère de l’espace."
            Problem.KeyNotGiven -> "Cet appareil n’a pas donné la clé qui va avec ta phrase secrète. Réessaie ; si cela dure, redémarre l’appareil."
            Problem.Erased -> "Trop d’erreurs : les données de ce compte sur cet appareil ont été effacées. Crée une nouvelle protection, puis connecte-toi ou récupère ton compte."
            Problem.MethodLost -> "Cette façon de déverrouiller ne marche plus : le verrouillage ou les empreintes de cet appareil ont pu changer. Ouvre QxChat autrement, puis réactive-la dans les réglages."
            Problem.PassphraseLost -> "Ta phrase secrète n’ouvre plus QxChat sur cet appareil. Choisis-en une nouvelle dans les réglages."
            Problem.NoSecureHardware -> "Ce téléphone n’a pas de puce sécurisée pour un code PIN. Utilise ta phrase secrète."
            else -> null
        }
    },
    said = {
        when (it) {
            Problem.WrongPin -> Said("Code faux")
            Problem.WrongPassphrase -> Said("Phrase fausse")
            Problem.OnlyPassphrase -> Said("Trop d’erreurs", "Seule ta phrase secrète ouvre QxChat maintenant.")
            Problem.LastTry -> Said("Dernier essai", "Une erreur de plus effacerait les données de ce compte sur cet appareil. Termine l’appel ou verrouille d’abord QxChat.")
            Problem.NotCounted -> Said("Phrase fausse", "Cet appareil est plein : l’essai n’est pas compté, rien ne s’efface.")
            Problem.CountStuck -> Said("Réessaie", "Cet appareil est plein : un essai n’a pas été compté, rien ne s’efface.")
            Problem.KeyNotGiven -> Said("Réessaie", "Cet appareil n’a pas donné la clé. Si ça dure, redémarre-le.")
            Problem.MethodLost -> Said("Ouvre autrement", "Le verrouillage ou les empreintes de cet appareil ont pu changer.")
            Problem.PassphraseLost -> Said("Phrase perdue", "Elle n’ouvre plus QxChat sur cet appareil. Choisis-en une nouvelle dans les réglages.")
            Problem.Erased -> Said("Tout est effacé", "Trop d’erreurs : les données de ce compte sur cet appareil ont disparu.")
            Problem.WeakPin -> Said("Trop facile à deviner", "Évite les suites comme 123456.")
            Problem.PinsDiffer -> Said("Les deux codes diffèrent")
            Problem.WeakPassphrase -> Said("Trop facile à deviner", "Prends plusieurs mots, ou des lettres avec des chiffres et des signes.")
            Problem.NoSecureHardware -> Said("Pas de code ici", "Ce téléphone n’a pas de puce sécurisée pour un code. Utilise ta phrase secrète.")
            else -> null
        }
    },
)

val SpanishUnlock = UnlockStrings(
    pin = "Código",
    biometric = "Huella o cara",
    passphraseBackup = "Frase de contraseña de respaldo",
    passphraseRule = "Al menos 12 caracteres",
    pinRule = "De 6 a 12 cifras",
    newPin = "Elige un código",
    newPinAgain = "Escríbelo otra vez",
    enterPin = "Tu código",
    yourPassphrase = "Tu frase de contraseña",
    openFingerprint = "Abrir con tu huella",
    openBiometric = "Abrir con tu huella o tu cara",
    retryBiometric = "Toca para reintentar",
    biometricCancelled = "Huella cancelada",
    biometricLost = "Huella perdida",
    oneMoment = "Un momento",
    digitsTyped = { "Cifras escritas: $it" },
    deleteDigit = "Borrar la última cifra",
    pinWaits = "Demasiados errores",
    pinNextTry = "Próximo intento en",
    triesLeft = { n -> if (n == 1) "1 intento más y se borran los datos de esta cuenta en este dispositivo." else "$n intentos más y se borran los datos de esta cuenta en este dispositivo." },
    title = "Desbloqueo de QxChat",
    passphraseMissing = "Sin definir: tus mensajes dependen del bloqueo del teléfono",
    passphraseMissingBody = "Si cambia el bloqueo de este dispositivo, solo una frase de contraseña seguirá abriendo tus mensajes.",
    passphraseLostBody = "Tu frase de contraseña ya no abre QxChat en este dispositivo. Elige una nueva: te dejará entrar si tu otra forma de desbloquear deja de funcionar.",
    later = "Más tarde",
    changePassphrase = "Cambiar la frase de contraseña",
    changePin = "Cambiar el código PIN",
    oldScreenLock = "Tu forma actual de desbloquear. Activa la huella o la cara para sustituirla.",
    confirm = "Escribe tu frase de contraseña actual para confirmar.",
    confirmSystem = "Confirma con tu forma actual de desbloquear.",
    currentPassphrase = "Frase de contraseña actual",
    erase = "Borrar los datos tras varios errores",
    eraseNever = "Nunca",
    eraseAfter = { "$it intentos" },
    eraseNote = "Tras esa cantidad de errores seguidos, los mensajes y las claves de esta cuenta en este dispositivo se borran para siempre. Cualquiera que tenga el dispositivo puede provocarlo.",
    problem = {
        when (it) {
            Problem.WrongPin -> "Código PIN incorrecto."
            Problem.WeakPin -> "Demasiado fácil de adivinar. Evita series como 123456."
            Problem.PinsDiffer -> "Los dos códigos PIN no coinciden. Empieza de nuevo."
            Problem.OnlyPassphrase -> "Demasiados errores. Ahora solo tu frase de contraseña abre QxChat."
            Problem.LastTry -> "Un error más borraría los datos de esta cuenta en este dispositivo, así que aquí no es posible. Termina la llamada o bloquea antes QxChat."
            Problem.NotCounted -> "Frase de contraseña incorrecta. El intento no se pudo contar, así que no se borra nada. Libera espacio."
            Problem.CountStuck -> "Un intento no se pudo contar, así que no podía borrar nada. Libera espacio."
            Problem.KeyNotGiven -> "Este dispositivo no dio la clave que acompaña a tu frase de contraseña. Inténtalo de nuevo; si continúa, reinicia el dispositivo."
            Problem.Erased -> "Demasiados errores: los datos de esta cuenta en este dispositivo se han borrado. Crea una nueva protección y después inicia sesión o recupera tu cuenta."
            Problem.MethodLost -> "Esta forma de desbloquear ya no funciona: puede que hayan cambiado el bloqueo o las huellas de este dispositivo. Abre QxChat de otra forma y vuelve a activarla en los ajustes."
            Problem.PassphraseLost -> "Tu frase de contraseña ya no abre QxChat en este dispositivo. Elige una nueva en los ajustes."
            Problem.NoSecureHardware -> "Este teléfono no tiene un chip seguro para un código PIN. Usa tu frase de contraseña."
            else -> null
        }
    },
    said = {
        when (it) {
            Problem.WrongPin -> Said("Código incorrecto")
            Problem.WrongPassphrase -> Said("Frase incorrecta")
            Problem.OnlyPassphrase -> Said("Demasiados errores", "Ahora solo tu frase de contraseña abre QxChat.")
            Problem.LastTry -> Said("Último intento", "Un error más borraría los datos de esta cuenta en este dispositivo. Termina la llamada o bloquea antes QxChat.")
            Problem.NotCounted -> Said("Frase incorrecta", "Este dispositivo está lleno: el intento no cuenta y no se borra nada.")
            Problem.CountStuck -> Said("Inténtalo de nuevo", "Este dispositivo está lleno: un intento no contó y no se borra nada.")
            Problem.KeyNotGiven -> Said("Inténtalo de nuevo", "Este dispositivo no dio la clave. Si sigue así, reinícialo.")
            Problem.MethodLost -> Said("Abre de otra forma", "Puede que hayan cambiado el bloqueo o las huellas de este dispositivo.")
            Problem.PassphraseLost -> Said("Frase perdida", "Ya no abre QxChat en este dispositivo. Elige una nueva en los ajustes.")
            Problem.Erased -> Said("Todo está borrado", "Demasiados errores: los datos de esta cuenta en este dispositivo ya no están.")
            Problem.WeakPin -> Said("Demasiado fácil", "Evita series como 123456.")
            Problem.PinsDiffer -> Said("Los dos códigos no coinciden")
            Problem.WeakPassphrase -> Said("Demasiado fácil", "Usa varias palabras, o letras con cifras y símbolos.")
            Problem.NoSecureHardware -> Said("Aquí no hay código", "Este teléfono no tiene un chip seguro para un código. Usa tu frase de contraseña.")
            else -> null
        }
    },
)

val RussianUnlock = UnlockStrings(
    pin = "Код",
    biometric = "Отпечаток или лицо",
    passphraseBackup = "Запасная парольная фраза",
    passphraseRule = "Не менее 12 символов",
    pinRule = "От 6 до 12 цифр",
    newPin = "Придумай код",
    newPinAgain = "Ещё раз",
    enterPin = "Твой код",
    yourPassphrase = "Твоя парольная фраза",
    openFingerprint = "Открыть отпечатком",
    openBiometric = "Открыть отпечатком или лицом",
    retryBiometric = "Нажми, чтобы повторить",
    biometricCancelled = "Отпечаток отменён",
    biometricLost = "Отпечаток не работает",
    oneMoment = "Минутку",
    digitsTyped = { "Введено цифр: $it" },
    deleteDigit = "Удалить последнюю цифру",
    pinWaits = "Слишком много ошибок",
    pinNextTry = "Следующая попытка через",
    triesLeft = { n -> "Ещё $n ${tries(n, "попытка", "попытки", "попыток")}, затем данные этого аккаунта на устройстве сотрутся." },
    title = "Разблокировка QxChat",
    passphraseMissing = "Не задана: сообщения зависят от блокировки телефона",
    passphraseMissingBody = "Если блокировка этого устройства изменится, сообщения откроет только парольная фраза.",
    passphraseLostBody = "Твоя парольная фраза больше не открывает QxChat на этом устройстве. Задай новую: с ней ты войдёшь, если другой способ разблокировки перестанет работать.",
    later = "Позже",
    changePassphrase = "Изменить парольную фразу",
    changePin = "Изменить PIN-код",
    oldScreenLock = "Твой нынешний способ разблокировки. Включи отпечаток или лицо, чтобы заменить его.",
    confirm = "Введи текущую парольную фразу для подтверждения.",
    confirmSystem = "Подтверди нынешним способом разблокировки.",
    currentPassphrase = "Текущая парольная фраза",
    erase = "Стирать данные после ошибок",
    eraseNever = "Никогда",
    eraseAfter = { "Попыток: $it" },
    eraseNote = "После стольких ошибок подряд сообщения и ключи этого аккаунта на этом устройстве стираются навсегда. Это может вызвать любой, у кого в руках устройство.",
    problem = {
        when (it) {
            Problem.WrongPin -> "Неверный PIN-код."
            Problem.WeakPin -> "Слишком легко угадать. Не используй ряды вроде 123456."
            Problem.PinsDiffer -> "PIN-коды не совпадают. Начни заново."
            Problem.OnlyPassphrase -> "Слишком много ошибок. Теперь QxChat открывает только парольная фраза."
            Problem.LastTry -> "Ещё одна ошибка стёрла бы данные этого аккаунта на этом устройстве, поэтому здесь это невозможно. Сначала заверши звонок или заблокируй QxChat."
            Problem.NotCounted -> "Неверная парольная фраза. Попытку не удалось посчитать, поэтому ничего не стирается. Освободи место."
            Problem.CountStuck -> "Одну попытку не удалось посчитать, поэтому она ничего не могла стереть. Освободи место."
            Problem.KeyNotGiven -> "Устройство не выдало ключ, который нужен вместе с парольной фразой. Попробуй ещё раз; если не поможет, перезапусти устройство."
            Problem.Erased -> "Слишком много ошибок: данные этого аккаунта на этом устройстве стёрты. Настрой защиту заново, затем войди или восстанови аккаунт."
            Problem.MethodLost -> "Этот способ больше не работает: возможно, изменились блокировка или отпечатки на этом устройстве. Открой QxChat иначе, затем включи его снова в настройках."
            Problem.PassphraseLost -> "Твоя парольная фраза больше не открывает QxChat на этом устройстве. Задай новую в настройках."
            Problem.NoSecureHardware -> "В этом телефоне нет защищённого чипа для PIN-кода. Используй парольную фразу."
            else -> null
        }
    },
    said = {
        when (it) {
            Problem.WrongPin -> Said("Неверный код")
            Problem.WrongPassphrase -> Said("Неверная фраза")
            Problem.OnlyPassphrase -> Said("Слишком много ошибок", "Теперь QxChat откроет только парольная фраза.")
            Problem.LastTry -> Said("Последняя попытка", "Ещё одна ошибка сотрёт данные этого аккаунта на этом устройстве. Сначала закончи звонок или заблокируй QxChat.")
            Problem.NotCounted -> Said("Неверная фраза", "Память заполнена: попытка не засчитана, ничего не стёрто.")
            Problem.CountStuck -> Said("Попробуй ещё раз", "Память заполнена: одна попытка не засчитана, ничего не стёрто.")
            Problem.KeyNotGiven -> Said("Попробуй ещё раз", "Устройство не выдало ключ. Если повторится, перезагрузи его.")
            Problem.MethodLost -> Said("Открой иначе", "Возможно, изменились блокировка или отпечатки устройства.")
            Problem.PassphraseLost -> Said("Фраза не работает", "Она больше не открывает QxChat на этом устройстве. Задай новую в настройках.")
            Problem.Erased -> Said("Всё стёрто", "Слишком много ошибок: данных этого аккаунта на этом устройстве больше нет.")
            Problem.WeakPin -> Said("Слишком легко угадать", "Не бери ряды вроде 123456.")
            Problem.PinsDiffer -> Said("Коды не совпадают")
            Problem.WeakPassphrase -> Said("Слишком легко угадать", "Возьми несколько слов или буквы с цифрами и знаками.")
            Problem.NoSecureHardware -> Said("Код здесь не работает", "В этом телефоне нет защищённого чипа для кода. Используй парольную фразу.")
            else -> null
        }
    },
)

val PolishUnlock = UnlockStrings(
    pin = "Kod",
    biometric = "Odcisk palca lub twarz",
    passphraseBackup = "Zapasowe hasło dostępu",
    passphraseRule = "Co najmniej 12 znaków",
    pinRule = "Od 6 do 12 cyfr",
    newPin = "Wybierz kod",
    newPinAgain = "Wpisz go ponownie",
    enterPin = "Twój kod",
    yourPassphrase = "Twoje hasło dostępu",
    openFingerprint = "Otwórz odciskiem palca",
    openBiometric = "Otwórz odciskiem palca lub twarzą",
    retryBiometric = "Dotknij, by powtórzyć",
    biometricCancelled = "Odcisk anulowany",
    biometricLost = "Odcisk nie działa",
    oneMoment = "Chwileczkę",
    digitsTyped = { "Wpisane cyfry: $it" },
    deleteDigit = "Usuń ostatnią cyfrę",
    pinWaits = "Zbyt wiele błędów",
    pinNextTry = "Następna próba za",
    triesLeft = { n -> "Jeszcze $n ${tries(n, "próba", "próby", "prób")}, potem dane tego konta znikną z tego urządzenia." },
    title = "Odblokowywanie QxChat",
    passphraseMissing = "Nie ustawiono: wiadomości zależą od blokady telefonu",
    passphraseMissingBody = "Jeśli blokada tego urządzenia się zmieni, wiadomości otworzy tylko hasło dostępu.",
    passphraseLostBody = "Twoje hasło dostępu nie otwiera już QxChat na tym urządzeniu. Wybierz nowe: wpuści cię, gdy twój inny sposób odblokowania przestanie działać.",
    later = "Później",
    changePassphrase = "Zmień hasło dostępu",
    changePin = "Zmień kod PIN",
    oldScreenLock = "Twój obecny sposób odblokowywania. Włącz odcisk palca lub twarz, aby go zastąpić.",
    confirm = "Wpisz obecne hasło dostępu, aby potwierdzić.",
    confirmSystem = "Potwierdź obecnym sposobem odblokowywania.",
    currentPassphrase = "Obecne hasło dostępu",
    erase = "Usuwaj dane po błędnych próbach",
    eraseNever = "Nigdy",
    eraseAfter = { "Próby: $it" },
    eraseNote = "Po tylu błędach z rzędu wiadomości i klucze tego konta na tym urządzeniu są usuwane na zawsze. Może to wywołać każdy, kto ma urządzenie w ręku.",
    problem = {
        when (it) {
            Problem.WrongPin -> "Nieprawidłowy kod PIN."
            Problem.WeakPin -> "Zbyt łatwy do odgadnięcia. Unikaj ciągów takich jak 123456."
            Problem.PinsDiffer -> "Kody PIN się różnią. Zacznij od nowa."
            Problem.OnlyPassphrase -> "Zbyt wiele błędów. Teraz QxChat otwiera tylko hasło dostępu."
            Problem.LastTry -> "Jeszcze jeden błąd usunąłby dane tego konta z tego urządzenia, więc tutaj nie jest to możliwe. Najpierw zakończ połączenie lub zablokuj QxChat."
            Problem.NotCounted -> "Nieprawidłowe hasło dostępu. Próby nie udało się policzyć, więc nic nie jest usuwane. Zwolnij miejsce."
            Problem.CountStuck -> "Jednej próby nie udało się policzyć, więc nie mogła nic usunąć. Zwolnij miejsce."
            Problem.KeyNotGiven -> "Urządzenie nie wydało klucza potrzebnego razem z hasłem dostępu. Spróbuj ponownie; jeśli to nie pomoże, uruchom urządzenie ponownie."
            Problem.Erased -> "Zbyt wiele błędów: dane tego konta na tym urządzeniu zostały usunięte. Ustaw nową ochronę, a potem zaloguj się lub odzyskaj konto."
            Problem.MethodLost -> "Ten sposób już nie działa: blokada lub odciski palców na tym urządzeniu mogły się zmienić. Otwórz QxChat inaczej, a potem włącz go ponownie w ustawieniach."
            Problem.PassphraseLost -> "Twoje hasło dostępu nie otwiera już QxChat na tym urządzeniu. Wybierz nowe w ustawieniach."
            Problem.NoSecureHardware -> "Ten telefon nie ma bezpiecznego układu dla kodu PIN. Użyj hasła dostępu."
            else -> null
        }
    },
    said = {
        when (it) {
            Problem.WrongPin -> Said("Zły kod")
            Problem.WrongPassphrase -> Said("Złe hasło")
            Problem.OnlyPassphrase -> Said("Za dużo błędów", "Teraz QxChat otworzy tylko hasło dostępu.")
            Problem.LastTry -> Said("Ostatnia próba", "Jeszcze jeden błąd skasuje dane tego konta z tego urządzenia. Najpierw zakończ rozmowę lub zablokuj QxChat.")
            Problem.NotCounted -> Said("Złe hasło", "Brak miejsca: próba nie została policzona, nic nie znika.")
            Problem.CountStuck -> Said("Spróbuj jeszcze raz", "Brak miejsca: jedna próba nie została policzona, nic nie znika.")
            Problem.KeyNotGiven -> Said("Spróbuj jeszcze raz", "Urządzenie nie podało klucza. Jeśli to trwa, uruchom je ponownie.")
            Problem.MethodLost -> Said("Otwórz inaczej", "Blokada lub odciski na tym urządzeniu mogły się zmienić.")
            Problem.PassphraseLost -> Said("Hasło nie działa", "Nie otwiera już QxChat na tym urządzeniu. Wybierz nowe w ustawieniach.")
            Problem.Erased -> Said("Wszystko skasowane", "Za dużo błędów: danych tego konta nie ma już na tym urządzeniu.")
            Problem.WeakPin -> Said("Zbyt łatwe do odgadnięcia", "Unikaj ciągów takich jak 123456.")
            Problem.PinsDiffer -> Said("Kody się różnią")
            Problem.WeakPassphrase -> Said("Zbyt łatwe do odgadnięcia", "Użyj kilku słów albo liter z cyframi i symbolami.")
            Problem.NoSecureHardware -> Said("Tu nie ma kodu", "Ten telefon nie ma bezpiecznego układu dla kodu. Użyj hasła dostępu.")
            else -> null
        }
    },
)

/** "попытки", "próby": how Russian and Polish count tries; [one] is for 1 alone (at most 20 are ever left). */
private fun tries(n: Int, one: String, few: String, many: String) = if (n == 1) one else if (n in 2..4) few else many
