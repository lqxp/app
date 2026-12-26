package com.getqxchat.ui.i18n

import androidx.compose.runtime.staticCompositionLocalOf
import com.getqxchat.ui.core.ConfigFault
import com.getqxchat.ui.core.UnlockMethod
import com.getqxchat.ui.state.Problem

/**
 * Every user-visible string, one instance per language. A string missing
 * in a language is a compile error: each instance names every parameter.
 */
data class Strings(
    val appName: String,
    val tagline: String,
    val modeSignIn: String,
    val modeCreate: String,
    val modeRecover: String,
    val fieldLogin: String,
    val fieldPassword: String,
    val fieldDisplayName: String,
    val fieldWords: String,
    val fieldNewPassword: String,
    val loginHint: String,
    /** First run with Tor off: what the server sees. */
    val ipNotice: String,
    val wordsHint: String,
    val actionSignIn: String,
    val actionCreate: String,
    val actionRecover: String,
    val provingWork: (percent: Int) -> String,
    val working: String,
    val recoveryTitle: String,
    val recoveryBody: String,
    val recoveryWritten: String,
    val confirmTitle: String,
    val confirmBody: String,
    val wordNumber: (n: Int) -> String,
    val actionConfirm: String,
    val actionBack: String,
    val chatsTitle: String,
    val connecting: String,
    val online: String,
    val offline: String,
    val emptyTitle: String,
    val emptyBody: String,
    val newContact: String,
    val verified: String,
    val notVerified: String,
    val messagePlaceholder: String,
    val send: String,
    val sendSilently: String,
    /** A voice note, photo or file the core refused, waiting above the composer. */
    val notSent: String,
    val unsentVoice: String,
    val unsentImage: String,
    val unsentFile: String,
    val sendAgain: String,
    val dropUnsent: String,
    val sending: String,
    val sent: String,
    val confirmed: String,
    val emptyConversation: String,
    val verify: String,
    val unverifiedBanner: (name: String) -> String,
    val withheldBanner: (name: String) -> String,
    val gotIt: String,
    val splitViewBanner: String,
    val resume: String,
    val alarmBanner: String,
    val dismiss: String,
    val inviteTitle: String,
    val shareTitle: String,
    val shareBody: String,
    val getCode: String,
    val codeExpires: (minutes: Int, seconds: Int) -> String,
    val codeExpired: String,
    val joinTitle: String,
    val fieldCode: String,
    val join: String,
    val safetyTitle: (name: String) -> String,
    val safetyBody: (name: String) -> String,
    val theyMatch: String,
    val close: String,
    val problem: (Problem) -> String,
    val unavailableTitle: String,
    val configRefused: (ConfigFault) -> String,
    val unavailable: String,
    val notProduction: String,
    val newerData: String,
    val unsupportedMessage: String,
    val vaultTitle: String,
    val methodName: (UnlockMethod) -> String,
    val keyringBody: String,
    val passphraseBody: String,
    val fieldPassphrase: String,
    val fieldPassphraseAgain: String,
    val actionContinue: String,
    val lockedTitle: String,
    val actionUnlock: String,
    /** Title of the system fingerprint or screen lock prompt. */
    val unlockPrompt: String,
    val corruptedTitle: String,
    val startOver: String,
    val unsignedTitle: String,
    val unsignedBody: String,
    val chat: ChatStrings,
    val settings: SettingsStrings,
    val calls: CallStrings,
    val ui: UiStrings,
    val theme: ThemeStrings,
    val profile: ProfileStrings,
    val ownProfile: OwnProfileStrings,
    val groups: GroupStrings,
    val account: AccountStrings,
    val home: HomeStrings,
    val chatList: ChatListStrings,
    val tree: TreeStrings,
    val tor: TorStrings,
    val unread: UnreadStrings = EnglishUnread,
    val acts: ActsStrings = EnglishActs,
    val saved: SavedStrings = EnglishSaved,
    val callLog: CallLogStrings = EnglishCallLog,
    val callView: CallViewStrings = EnglishCallView,
    val groupCall: GroupCallStrings = EnglishGroupCall,
    val richMath: RichMathStrings = EnglishRichMath,
    val md: MdStrings = EnglishMd,
    val opsec: OpsecStrings = EnglishOpsec,
    val unlock: UnlockStrings = EnglishUnlock,
    val arrival: ArrivalStrings = EnglishArrival,
    val unreadable: UnreadableStrings = EnglishUnreadable,
    val pile: PileStrings = EnglishPile,
) {
    companion object {
        /** The strings of a BCP 47 language code; English when not translated. */
        fun forLanguage(language: String): Strings = when (language.lowercase().substringBefore('-')) {
            "fr" -> French
            "es" -> Spanish
            "ru" -> Russian
            "pl" -> Polish
            "br" -> Breton
            else -> English
        }
    }
}

val LocalStrings = staticCompositionLocalOf { English }

private fun twoDigits(n: Int) = n.toString().padStart(2, '0')

val English = Strings(
    appName = "QxChat",
    tagline = "Messages only you and your contacts can read.",
    modeSignIn = "Sign in",
    modeCreate = "Create",
    modeRecover = "Recover",
    fieldLogin = "Login",
    fieldPassword = "Password",
    fieldDisplayName = "Display name",
    fieldWords = "Recovery words",
    fieldNewPassword = "New password",
    loginHint = "Never shown to anyone, not even your contacts.",
    ipNotice = "Without Tor, the server sees this device’s IP address, as with the web client. Your contacts never see it. You can turn Tor on here or later in Settings, Network and data.",
    wordsHint = "The 24 words, separated by spaces.",
    actionSignIn = "Sign in",
    actionCreate = "Create account",
    actionRecover = "Recover account",
    provingWork = { "Proving this device is not a bot: $it %" },
    working = "Working",
    recoveryTitle = "Your recovery words",
    recoveryBody = "Write these 24 words on paper, in order. They are the only way back into your account if you lose this device or your password. Nobody else has them, not even us.",
    recoveryWritten = "I wrote them down",
    confirmTitle = "Check your words",
    confirmBody = "Type the words at these positions.",
    wordNumber = { "Word $it" },
    actionConfirm = "Confirm",
    actionBack = "Back",
    chatsTitle = "Chats",
    connecting = "Connecting",
    online = "Connected",
    offline = "Offline, retrying",
    emptyTitle = "No conversations yet",
    emptyBody = "Exchange a short code with someone to start an end-to-end encrypted conversation.",
    newContact = "New contact",
    verified = "Verified",
    notVerified = "Not verified",
    messagePlaceholder = "Message",
    send = "Send",
    sendSilently = "Send silently",
    notSent = "Not sent",
    unsentVoice = "Voice message",
    unsentImage = "Photo",
    unsentFile = "File",
    sendAgain = "Send again",
    dropUnsent = "Delete what was not sent",
    sending = "Sending",
    sent = "Sent",
    confirmed = "Confirmed",
    emptyConversation = "No messages yet.",
    verify = "Verify",
    unverifiedBanner = { "You have not verified $it yet. Compare safety numbers to make sure nobody is in between." },
    withheldBanner = { "A message from $it did not reach this device. The server may have held it back." },
    gotIt = "Got it",
    splitViewBanner = "The server showed this device two different histories. New messages are paused until you resume.",
    resume = "Resume",
    alarmBanner = "A check on the server’s answers failed. Your messages stay encrypted.",
    dismiss = "Dismiss",
    inviteTitle = "New contact",
    shareTitle = "Share a code",
    shareBody = "Give this code to your contact. It works once, for 10 minutes.",
    getCode = "Get a code",
    codeExpires = { m, s -> "Expires in $m:${twoDigits(s)}" },
    codeExpired = "Expired",
    joinTitle = "Enter a code",
    fieldCode = "Code",
    join = "Join",
    safetyTitle = { "Safety number with $it" },
    safetyBody = { "Compare these digits with $it, in person or on a call. If they match, nobody is reading in between." },
    theyMatch = "They match",
    close = "Close",
    problem = {
        when (it) {
            Problem.WrongCredentials -> "Wrong login or password."
            Problem.LoginTaken -> "This login is taken."
            Problem.WrongWords -> "Those words do not match."
            Problem.CodeNotFound -> "This code is unknown, used or expired."
            Problem.Network -> "Cannot reach the server. Check the connection and try again."
            Problem.Quota -> "Too many attempts. Wait a little, then try again."
            Problem.Busy -> "The app is busy. Try again."
            Problem.KeyUnconfirmed -> "Not sent: this contact’s key changed and you have not confirmed it."
            Problem.MissingFields -> "Fill in every field."
            Problem.Unexpected -> "Something went wrong. Try again."
            Problem.UpdateNeeded -> EnglishTalk.updateNeeded
            Problem.WrongPassphrase -> "Wrong passphrase."
            Problem.WeakPassphrase -> "Too easy to guess. Use at least 12 characters: several words, or letters with digits and symbols."
            Problem.PassphrasesDiffer -> "The two passphrases differ"
            Problem.UnlockCancelled -> "Unlock cancelled"
            Problem.SaveFailed -> "Could not save on this device. Free some storage; the app tries again."
            Problem.ReadFailed -> "This device could not read its storage. Nothing was deleted. Try again, or restart the device."
            else -> EnglishUnlock.problem(it) ?: EnglishArrival.problem(it).orEmpty()
        }
    },
    unavailableTitle = "Cannot start",
    configRefused = {
        when (it) {
            ConfigFault.Invalid -> "The server’s configuration is not accepted: it is not validly signed or names no witness. The app will not connect to it."
            ConfigFault.Rollback -> "The server sent an older configuration than one this device already saw. The app will not connect to it."
            ConfigFault.KeyChanged -> "The server’s signing key changed without the expected proof. The app will not connect to it."
            ConfigFault.Expired -> "The server’s configuration has expired. Update the app or try again later."
            ConfigFault.SplitView -> "The server showed this device a configuration others do not see. The app will not connect to it."
            ConfigFault.NotLogged -> "The server’s configuration is not in the public log. The app will not connect to it."
        }
    },
    unavailable = "The app could not start. Nothing was deleted. Try again; if this continues, restart the device or update the app.",
    notProduction = "This build has no production server configuration and cannot be used.",
    newerData = "The data on this device was saved by a newer version of QxChat. Update the app.",
    unsupportedMessage = "This message needs a newer version of QxChat.",
    vaultTitle = "Protect this device",
    methodName = {
        when (it) {
            UnlockMethod.DeviceCredential -> "Screen lock"
            UnlockMethod.Keyring -> "System keyring"
            UnlockMethod.Passphrase -> "Passphrase"
            UnlockMethod.Pin -> EnglishUnlock.pin
            UnlockMethod.Biometric -> EnglishUnlock.biometric
        }
    },
    keyringBody = "Opens by itself while you are signed in to this computer.",
    passphraseBody = "If you forget it, the messages on this device are lost.",
    fieldPassphrase = "Passphrase",
    fieldPassphraseAgain = "Once more",
    actionContinue = "Continue",
    lockedTitle = "QxChat is locked",
    actionUnlock = "Open",
    unlockPrompt = "Unlock QxChat",
    corruptedTitle = "Saved data cannot be read",
    startOver = "Recover with my words",
    unsignedTitle = "Not a signed release",
    unsignedBody = "This copy of QxChat is not a signed, published release (test or development build). Do not use it for real conversations.",
    chat = EnglishChat,
    settings = EnglishSettings,
    calls = EnglishCalls,
    ui = EnglishUi,
    theme = EnglishTheme,
    profile = EnglishProfile,
    ownProfile = EnglishOwnProfile,
    groups = EnglishGroups,
    account = EnglishAccount,
    home = EnglishHome,
    chatList = EnglishChatList,
    tree = EnglishTree,
    tor = EnglishTor,
)

val French = Strings(
    appName = "QxChat",
    tagline = "Des messages que seuls toi et tes contacts pouvez lire.",
    modeSignIn = "Connexion",
    modeCreate = "Créer",
    modeRecover = "Récupérer",
    fieldLogin = "Identifiant",
    fieldPassword = "Mot de passe",
    fieldDisplayName = "Nom affiché",
    fieldWords = "Mots de récupération",
    fieldNewPassword = "Nouveau mot de passe",
    loginHint = "Jamais montré à personne, pas même à tes contacts.",
    ipNotice = "Sans Tor, le serveur voit l’adresse IP de cet appareil, comme avec le client web. Tes contacts ne la voient jamais. Tu peux activer Tor ici ou plus tard dans Paramètres, Réseau et données.",
    wordsHint = "Les 24 mots, séparés par des espaces.",
    actionSignIn = "Se connecter",
    actionCreate = "Créer le compte",
    actionRecover = "Récupérer le compte",
    provingWork = { "Preuve que cet appareil n’est pas un robot : $it %" },
    working = "En cours",
    recoveryTitle = "Tes mots de récupération",
    recoveryBody = "Note ces 24 mots sur papier, dans l’ordre. Ils sont le seul moyen de retrouver ton compte si tu perds cet appareil ou ton mot de passe. Personne d’autre ne les a, pas même nous.",
    recoveryWritten = "Je les ai notés",
    confirmTitle = "Vérifie tes mots",
    confirmBody = "Tape les mots à ces positions.",
    wordNumber = { "Mot $it" },
    actionConfirm = "Confirmer",
    actionBack = "Retour",
    chatsTitle = "Discussions",
    connecting = "Connexion",
    online = "Connecté",
    offline = "Hors ligne, nouvel essai",
    emptyTitle = "Aucune discussion",
    emptyBody = "Échange un code court avec quelqu’un pour commencer une discussion chiffrée de bout en bout.",
    newContact = "Nouveau contact",
    verified = "Vérifié",
    notVerified = "Non vérifié",
    messagePlaceholder = "Message",
    send = "Envoyer",
    sendSilently = "Envoyer sans son",
    notSent = "Non envoyé",
    unsentVoice = "Message vocal",
    unsentImage = "Photo",
    unsentFile = "Fichier",
    sendAgain = "Renvoyer",
    dropUnsent = "Supprimer ce qui n’a pas été envoyé",
    sending = "Envoi",
    sent = "Envoyé",
    confirmed = "Confirmé",
    emptyConversation = "Aucun message pour l’instant.",
    verify = "Vérifier",
    unverifiedBanner = { "Tu n’as pas encore vérifié $it. Compare vos numéros de sécurité pour être sûrs que personne n’est entre vous." },
    withheldBanner = { "Un message de $it n’est pas arrivé sur cet appareil. Le serveur l’a peut-être retenu." },
    gotIt = "Compris",
    splitViewBanner = "Le serveur a montré deux historiques différents à cet appareil. Les nouveaux messages sont en pause jusqu’à la reprise.",
    resume = "Reprendre",
    alarmBanner = "Une vérification des réponses du serveur a échoué. Tes messages restent chiffrés.",
    dismiss = "Fermer",
    inviteTitle = "Nouveau contact",
    shareTitle = "Partager un code",
    shareBody = "Donne ce code à ton contact. Il sert une fois, pendant 10 minutes.",
    getCode = "Obtenir un code",
    codeExpires = { m, s -> "Expire dans $m:${twoDigits(s)}" },
    codeExpired = "Expiré",
    joinTitle = "Saisir un code",
    fieldCode = "Code",
    join = "Rejoindre",
    safetyTitle = { "Numéro de sécurité avec $it" },
    safetyBody = { "Compare ces chiffres avec $it, en personne ou lors d’un appel. S’ils sont identiques, personne ne lit entre vous." },
    theyMatch = "Ils sont identiques",
    close = "Fermer",
    problem = {
        when (it) {
            Problem.WrongCredentials -> "Identifiant ou mot de passe incorrect."
            Problem.LoginTaken -> "Cet identifiant est déjà pris."
            Problem.WrongWords -> "Ces mots ne correspondent pas."
            Problem.CodeNotFound -> "Ce code est inconnu, déjà utilisé ou expiré."
            Problem.Network -> "Le serveur est injoignable. Vérifie la connexion et réessaie."
            Problem.Quota -> "Trop de tentatives. Attends un peu, puis réessaie."
            Problem.Busy -> "L’application est occupée. Réessaie."
            Problem.KeyUnconfirmed -> "Non envoyé : la clé de ce contact a changé et tu ne l’as pas confirmée."
            Problem.MissingFields -> "Remplis tous les champs."
            Problem.Unexpected -> "Une erreur est survenue. Réessaie."
            Problem.UpdateNeeded -> FrenchTalk.updateNeeded
            Problem.WrongPassphrase -> "Phrase secrète incorrecte."
            Problem.WeakPassphrase -> "Trop facile à deviner. Utilise au moins 12 caractères : plusieurs mots, ou des lettres avec des chiffres et des symboles."
            Problem.PassphrasesDiffer -> "Les deux phrases diffèrent"
            Problem.UnlockCancelled -> "Déverrouillage annulé"
            Problem.SaveFailed -> "Enregistrement impossible sur cet appareil. Libère de l’espace ; l’application réessaie."
            Problem.ReadFailed -> "Cet appareil n’a pas pu lire son stockage. Rien n’a été supprimé. Réessaie, ou redémarre l’appareil."
            else -> FrenchUnlock.problem(it) ?: FrenchArrival.problem(it).orEmpty()
        }
    },
    unavailableTitle = "Démarrage impossible",
    configRefused = {
        when (it) {
            ConfigFault.Invalid -> "La configuration du serveur n’est pas acceptée : elle n’est pas signée correctement ou ne nomme aucun témoin. L’application ne s’y connectera pas."
            ConfigFault.Rollback -> "Le serveur a envoyé une configuration plus ancienne qu’une déjà vue par cet appareil. L’application ne s’y connectera pas."
            ConfigFault.KeyChanged -> "La clé de signature du serveur a changé sans la preuve attendue. L’application ne s’y connectera pas."
            ConfigFault.Expired -> "La configuration du serveur a expiré. Mets l’application à jour ou réessaie plus tard."
            ConfigFault.SplitView -> "Le serveur a montré à cet appareil une configuration que les autres ne voient pas. L’application ne s’y connectera pas."
            ConfigFault.NotLogged -> "La configuration du serveur n’est pas dans le journal public. L’application ne s’y connectera pas."
        }
    },
    unavailable = "L’application n’a pas pu démarrer. Rien n’a été supprimé. Réessaie ; si cela continue, redémarre l’appareil ou mets l’application à jour.",
    notProduction = "Cette version n’a pas de configuration de serveur de production et ne peut pas être utilisée.",
    newerData = "Les données de cet appareil ont été enregistrées par une version plus récente de QxChat. Mets l’application à jour.",
    unsupportedMessage = "Ce message demande une version plus récente de QxChat.",
    vaultTitle = "Protéger cet appareil",
    methodName = {
        when (it) {
            UnlockMethod.DeviceCredential -> "Verrouillage de l’écran"
            UnlockMethod.Keyring -> "Trousseau du système"
            UnlockMethod.Passphrase -> "Phrase secrète"
            UnlockMethod.Pin -> FrenchUnlock.pin
            UnlockMethod.Biometric -> FrenchUnlock.biometric
        }
    },
    keyringBody = "S’ouvre tout seul tant que ta session est ouverte sur cet ordinateur.",
    passphraseBody = "Si tu l’oublies, les messages de cet appareil sont perdus.",
    fieldPassphrase = "Phrase secrète",
    fieldPassphraseAgain = "Encore une fois",
    actionContinue = "Continuer",
    lockedTitle = "QxChat est verrouillé",
    actionUnlock = "Ouvrir",
    unlockPrompt = "Déverrouiller QxChat",
    corruptedTitle = "Données enregistrées illisibles",
    startOver = "Récupérer avec mes mots",
    unsignedTitle = "Pas une version signée",
    unsignedBody = "Cette copie de QxChat n’est pas une version signée et publiée (version de test ou de développement). Ne l’utilise pas pour de vraies conversations.",
    chat = FrenchChat,
    settings = FrenchSettings,
    calls = FrenchCalls,
    ui = FrenchUi,
    theme = FrenchTheme,
    profile = FrenchProfile,
    ownProfile = FrenchOwnProfile,
    groups = FrenchGroups,
    account = FrenchAccount,
    home = FrenchHome,
    chatList = FrenchChatList,
    callLog = FrenchCallLog,
    callView = FrenchCallView,
    groupCall = FrenchGroupCall,
    tree = FrenchTree,
    tor = FrenchTor,
    unread = FrenchUnread,
    opsec = FrenchOpsec,
    unlock = FrenchUnlock,
    pile = FrenchPile,
    arrival = FrenchArrival,
    unreadable = FrenchUnreadable,
    acts = FrenchActs,
    saved = FrenchSaved,
    richMath = FrenchRichMath,
    md = FrenchMd,
)

val Spanish = Strings(
    appName = "QxChat",
    tagline = "Mensajes que solo tú y tus contactos podéis leer.",
    modeSignIn = "Entrar",
    modeCreate = "Crear",
    modeRecover = "Recuperar",
    fieldLogin = "Usuario",
    fieldPassword = "Contraseña",
    fieldDisplayName = "Nombre visible",
    fieldWords = "Palabras de recuperación",
    fieldNewPassword = "Nueva contraseña",
    loginHint = "Nunca se muestra a nadie, ni siquiera a tus contactos.",
    ipNotice = "Sin Tor, el servidor ve la dirección IP de este dispositivo, como con el cliente web. Tus contactos nunca la ven. Puedes activar Tor aquí o más tarde en Ajustes, Red y datos.",
    wordsHint = "Las 24 palabras, separadas por espacios.",
    actionSignIn = "Entrar",
    actionCreate = "Crear cuenta",
    actionRecover = "Recuperar cuenta",
    provingWork = { "Demostrando que este dispositivo no es un bot: $it %" },
    working = "Procesando",
    recoveryTitle = "Tus palabras de recuperación",
    recoveryBody = "Escribe estas 24 palabras en papel, en orden. Son la única forma de volver a tu cuenta si pierdes este dispositivo o tu contraseña. Nadie más las tiene, ni siquiera nosotros.",
    recoveryWritten = "Ya las escribí",
    confirmTitle = "Comprueba tus palabras",
    confirmBody = "Escribe las palabras de estas posiciones.",
    wordNumber = { "Palabra $it" },
    actionConfirm = "Confirmar",
    actionBack = "Atrás",
    chatsTitle = "Chats",
    connecting = "Conectando",
    online = "Conectado",
    offline = "Sin conexión, reintentando",
    emptyTitle = "Aún no hay conversaciones",
    emptyBody = "Intercambia un código corto con alguien para empezar una conversación cifrada de extremo a extremo.",
    newContact = "Nuevo contacto",
    verified = "Verificado",
    notVerified = "Sin verificar",
    messagePlaceholder = "Mensaje",
    send = "Enviar",
    sendSilently = "Enviar en silencio",
    notSent = "No enviado",
    unsentVoice = "Mensaje de voz",
    unsentImage = "Foto",
    unsentFile = "Archivo",
    sendAgain = "Enviar de nuevo",
    dropUnsent = "Eliminar lo que no se envió",
    sending = "Enviando",
    sent = "Enviado",
    confirmed = "Confirmado",
    emptyConversation = "Aún no hay mensajes.",
    verify = "Verificar",
    unverifiedBanner = { "Aún no has verificado a $it. Comparad los números de seguridad para aseguraros de que nadie está en medio." },
    withheldBanner = { "Un mensaje de $it no llegó a este dispositivo. Puede que el servidor lo haya retenido." },
    gotIt = "Entendido",
    splitViewBanner = "El servidor mostró a este dispositivo dos historiales distintos. Los mensajes nuevos están en pausa hasta que reanudes.",
    resume = "Reanudar",
    alarmBanner = "Falló una comprobación de las respuestas del servidor. Tus mensajes siguen cifrados.",
    dismiss = "Cerrar",
    inviteTitle = "Nuevo contacto",
    shareTitle = "Compartir un código",
    shareBody = "Da este código a tu contacto. Sirve una vez, durante 10 minutos.",
    getCode = "Obtener un código",
    codeExpires = { m, s -> "Caduca en $m:${twoDigits(s)}" },
    codeExpired = "Caducado",
    joinTitle = "Introducir un código",
    fieldCode = "Código",
    join = "Unirse",
    safetyTitle = { "Número de seguridad con $it" },
    safetyBody = { "Compara estas cifras con $it, en persona o en una llamada. Si coinciden, nadie está leyendo en medio." },
    theyMatch = "Coinciden",
    close = "Cerrar",
    problem = {
        when (it) {
            Problem.WrongCredentials -> "Usuario o contraseña incorrectos."
            Problem.LoginTaken -> "Este usuario ya existe."
            Problem.WrongWords -> "Esas palabras no coinciden."
            Problem.CodeNotFound -> "Este código es desconocido, ya se usó o ha caducado."
            Problem.Network -> "No se puede contactar con el servidor. Comprueba la conexión e inténtalo de nuevo."
            Problem.Quota -> "Demasiados intentos. Espera un poco y vuelve a intentarlo."
            Problem.Busy -> "La aplicación está ocupada. Inténtalo de nuevo."
            Problem.KeyUnconfirmed -> "No enviado: la clave de este contacto cambió y no la has confirmado."
            Problem.MissingFields -> "Rellena todos los campos."
            Problem.Unexpected -> "Algo salió mal. Inténtalo de nuevo."
            Problem.UpdateNeeded -> SpanishTalk.updateNeeded
            Problem.WrongPassphrase -> "Frase de contraseña incorrecta."
            Problem.WeakPassphrase -> "Demasiado fácil de adivinar. Usa al menos 12 caracteres: varias palabras, o letras con cifras y símbolos."
            Problem.PassphrasesDiffer -> "Las dos frases no coinciden"
            Problem.UnlockCancelled -> "Desbloqueo cancelado"
            Problem.SaveFailed -> "No se pudo guardar en este dispositivo. Libera espacio; la aplicación lo vuelve a intentar."
            Problem.ReadFailed -> "Este dispositivo no pudo leer su almacenamiento. No se borró nada. Reinténtalo o reinicia el dispositivo."
            else -> SpanishUnlock.problem(it) ?: SpanishArrival.problem(it).orEmpty()
        }
    },
    unavailableTitle = "No se puede iniciar",
    configRefused = {
        when (it) {
            ConfigFault.Invalid -> "La configuración del servidor no se acepta: no tiene una firma válida o no nombra ningún testigo. La aplicación no se conectará."
            ConfigFault.Rollback -> "El servidor envió una configuración más antigua que una ya vista en este dispositivo. La aplicación no se conectará."
            ConfigFault.KeyChanged -> "La clave de firma del servidor cambió sin la prueba esperada. La aplicación no se conectará."
            ConfigFault.Expired -> "La configuración del servidor ha caducado. Actualiza la aplicación o inténtalo más tarde."
            ConfigFault.SplitView -> "El servidor mostró a este dispositivo una configuración que los demás no ven. La aplicación no se conectará."
            ConfigFault.NotLogged -> "La configuración del servidor no está en el registro público. La aplicación no se conectará."
        }
    },
    unavailable = "La aplicación no pudo iniciarse. No se borró nada. Reinténtalo; si sigue pasando, reinicia el dispositivo o actualiza la aplicación.",
    notProduction = "Esta versión no tiene configuración de servidor de producción y no se puede usar.",
    newerData = "Los datos de este dispositivo los guardó una versión más reciente de QxChat. Actualiza la aplicación.",
    unsupportedMessage = "Este mensaje necesita una versión más reciente de QxChat.",
    vaultTitle = "Proteger este dispositivo",
    methodName = {
        when (it) {
            UnlockMethod.DeviceCredential -> "Bloqueo de pantalla"
            UnlockMethod.Keyring -> "Llavero del sistema"
            UnlockMethod.Passphrase -> "Frase de contraseña"
            UnlockMethod.Pin -> SpanishUnlock.pin
            UnlockMethod.Biometric -> SpanishUnlock.biometric
        }
    },
    keyringBody = "Se abre solo mientras tengas la sesión iniciada en este ordenador.",
    passphraseBody = "Si la olvidas, pierdes los mensajes de este dispositivo.",
    fieldPassphrase = "Frase de contraseña",
    fieldPassphraseAgain = "Otra vez",
    actionContinue = "Continuar",
    lockedTitle = "QxChat está bloqueado",
    actionUnlock = "Abrir",
    unlockPrompt = "Desbloquear QxChat",
    corruptedTitle = "No se pueden leer los datos guardados",
    startOver = "Recuperar con mis palabras",
    unsignedTitle = "No es una versión firmada",
    unsignedBody = "Esta copia de QxChat no es una versión firmada y publicada (compilación de prueba o de desarrollo). No la uses para conversaciones reales.",
    chat = SpanishChat,
    settings = SpanishSettings,
    calls = SpanishCalls,
    ui = SpanishUi,
    theme = SpanishTheme,
    profile = SpanishProfile,
    ownProfile = SpanishOwnProfile,
    groups = SpanishGroups,
    account = SpanishAccount,
    home = SpanishHome,
    chatList = SpanishChatList,
    callLog = SpanishCallLog,
    callView = SpanishCallView,
    groupCall = SpanishGroupCall,
    tree = SpanishTree,
    tor = SpanishTor,
    unread = SpanishUnread,
    opsec = SpanishOpsec,
    unlock = SpanishUnlock,
    pile = SpanishPile,
    arrival = SpanishArrival,
    unreadable = SpanishUnreadable,
    acts = SpanishActs,
    saved = SpanishSaved,
    richMath = SpanishRichMath,
    md = SpanishMd,
)

val Russian = Strings(
    appName = "QxChat",
    tagline = "Сообщения, которые можете прочитать только ты и твои контакты.",
    modeSignIn = "Вход",
    modeCreate = "Создать",
    modeRecover = "Восстановить",
    fieldLogin = "Логин",
    fieldPassword = "Пароль",
    fieldDisplayName = "Отображаемое имя",
    fieldWords = "Слова восстановления",
    fieldNewPassword = "Новый пароль",
    loginHint = "Никому не показывается, даже твоим контактам.",
    ipNotice = "Без Tor сервер видит IP-адрес этого устройства, как и в веб-клиенте. Твои контакты его никогда не видят. Tor можно включить здесь или позже в Настройках, раздел «Сеть и данные».",
    wordsHint = "24 слова через пробел.",
    actionSignIn = "Войти",
    actionCreate = "Создать аккаунт",
    actionRecover = "Восстановить аккаунт",
    provingWork = { "Проверка, что это устройство не бот: $it %" },
    working = "Выполняется",
    recoveryTitle = "Твои слова восстановления",
    recoveryBody = "Запиши эти 24 слова на бумаге по порядку. Только они вернут доступ к аккаунту, если ты потеряешь это устройство или пароль. Больше они ни у кого нет, даже у нас.",
    recoveryWritten = "Слова записаны",
    confirmTitle = "Проверьте слова",
    confirmBody = "Введи слова на этих позициях.",
    wordNumber = { "Слово $it" },
    actionConfirm = "Подтвердить",
    actionBack = "Назад",
    chatsTitle = "Чаты",
    connecting = "Подключение",
    online = "Подключено",
    offline = "Нет связи, повтор",
    emptyTitle = "Пока нет разговоров",
    emptyBody = "Обменяйся коротким кодом с собеседником, чтобы начать разговор со сквозным шифрованием.",
    newContact = "Новый контакт",
    verified = "Проверен",
    notVerified = "Не проверен",
    messagePlaceholder = "Сообщение",
    send = "Отправить",
    sendSilently = "Отправить без звука",
    notSent = "Не отправлено",
    unsentVoice = "Голосовое сообщение",
    unsentImage = "Фото",
    unsentFile = "Файл",
    sendAgain = "Отправить снова",
    dropUnsent = "Удалить неотправленное",
    sending = "Отправка",
    sent = "Отправлено",
    confirmed = "Подтверждено",
    emptyConversation = "Сообщений пока нет.",
    verify = "Проверить",
    unverifiedBanner = { "Контакт $it ещё не проверен. Сравни коды безопасности, чтобы убедиться, что между вами никого нет." },
    withheldBanner = { "Сообщение от $it не дошло до этого устройства. Возможно, сервер его задержал." },
    gotIt = "Понятно",
    splitViewBanner = "Сервер показал этому устройству две разные истории. Новые сообщения приостановлены, пока ты не продолжишь.",
    resume = "Продолжить",
    alarmBanner = "Проверка ответов сервера не прошла. Твои сообщения по-прежнему зашифрованы.",
    dismiss = "Закрыть",
    inviteTitle = "Новый контакт",
    shareTitle = "Поделиться кодом",
    shareBody = "Передай этот код собеседнику. Он действует один раз в течение 10 минут.",
    getCode = "Получить код",
    codeExpires = { m, s -> "Истекает через $m:${twoDigits(s)}" },
    codeExpired = "Истёк",
    joinTitle = "Ввести код",
    fieldCode = "Код",
    join = "Присоединиться",
    safetyTitle = { "Код безопасности с $it" },
    safetyBody = { "Сравни эти цифры с собеседником ($it) лично или во время звонка. Если они совпадают, никто не читает вашу переписку." },
    theyMatch = "Совпадают",
    close = "Закрыть",
    problem = {
        when (it) {
            Problem.WrongCredentials -> "Неверный логин или пароль."
            Problem.LoginTaken -> "Этот логин уже занят."
            Problem.WrongWords -> "Слова не совпадают."
            Problem.CodeNotFound -> "Код неизвестен, уже использован или истёк."
            Problem.Network -> "Сервер недоступен. Проверь подключение и повтори попытку."
            Problem.Quota -> "Слишком много попыток. Подожди немного и повтори."
            Problem.Busy -> "Приложение занято. Повтори попытку."
            Problem.KeyUnconfirmed -> "Не отправлено: ключ этого контакта изменился и ещё не подтверждён."
            Problem.MissingFields -> "Заполни все поля."
            Problem.Unexpected -> "Что-то пошло не так. Повтори попытку."
            Problem.UpdateNeeded -> RussianTalk.updateNeeded
            Problem.WrongPassphrase -> "Неверная парольная фраза."
            Problem.WeakPassphrase -> "Слишком легко угадать. Используй не менее 12 символов: несколько слов или буквы с цифрами и знаками."
            Problem.PassphrasesDiffer -> "Фразы не совпадают"
            Problem.UnlockCancelled -> "Разблокировка отменена"
            Problem.SaveFailed -> "Не удалось сохранить на устройстве. Освободи место; приложение повторит попытку."
            Problem.ReadFailed -> "Устройство не смогло прочитать данные из памяти. Ничего не удалено. Повтори попытку или перезагрузи устройство."
            else -> RussianUnlock.problem(it) ?: RussianArrival.problem(it).orEmpty()
        }
    },
    unavailableTitle = "Не удаётся запустить",
    configRefused = {
        when (it) {
            ConfigFault.Invalid -> "Конфигурация сервера не принята: она подписана неверно или не называет ни одного свидетеля. Приложение не будет к нему подключаться."
            ConfigFault.Rollback -> "Сервер прислал конфигурацию старее той, что это устройство уже видело. Приложение не будет к нему подключаться."
            ConfigFault.KeyChanged -> "Ключ подписи сервера сменился без ожидаемого подтверждения. Приложение не будет к нему подключаться."
            ConfigFault.Expired -> "Срок действия конфигурации сервера истёк. Обнови приложение или повтори позже."
            ConfigFault.SplitView -> "Сервер показал этому устройству конфигурацию, которую не видят другие. Приложение не будет к нему подключаться."
            ConfigFault.NotLogged -> "Конфигурации сервера нет в публичном журнале. Приложение не будет к нему подключаться."
        }
    },
    unavailable = "Приложение не смогло запуститься. Ничего не удалено. Повтори попытку; если ошибка повторится, перезагрузи устройство или обнови приложение.",
    notProduction = "В этой сборке нет конфигурации рабочего сервера, ею нельзя пользоваться.",
    newerData = "Данные на этом устройстве сохранены более новой версией QxChat. Обнови приложение.",
    unsupportedMessage = "Для этого сообщения нужна более новая версия QxChat.",
    vaultTitle = "Защита устройства",
    methodName = {
        when (it) {
            UnlockMethod.DeviceCredential -> "Блокировка экрана"
            UnlockMethod.Keyring -> "Связка ключей системы"
            UnlockMethod.Passphrase -> "Парольная фраза"
            UnlockMethod.Pin -> RussianUnlock.pin
            UnlockMethod.Biometric -> RussianUnlock.biometric
        }
    },
    keyringBody = "Открывается сам, пока ты в системе на этом компьютере.",
    passphraseBody = "Если ты её забудешь, сообщения на этом устройстве пропадут.",
    fieldPassphrase = "Парольная фраза",
    fieldPassphraseAgain = "Ещё раз",
    actionContinue = "Продолжить",
    lockedTitle = "QxChat заблокирован",
    actionUnlock = "Открыть",
    unlockPrompt = "Разблокировать QxChat",
    corruptedTitle = "Сохранённые данные не читаются",
    startOver = "Восстановить по словам",
    unsignedTitle = "Неподписанная версия",
    unsignedBody = "Эта копия QxChat не является подписанным опубликованным выпуском (тестовая или отладочная сборка). Не используй её для настоящей переписки.",
    chat = RussianChat,
    settings = RussianSettings,
    calls = RussianCalls,
    ui = RussianUi,
    theme = RussianTheme,
    profile = RussianProfile,
    ownProfile = RussianOwnProfile,
    groups = RussianGroups,
    account = RussianAccount,
    home = RussianHome,
    chatList = RussianChatList,
    callLog = RussianCallLog,
    callView = RussianCallView,
    groupCall = RussianGroupCall,
    tree = RussianTree,
    tor = RussianTor,
    unread = RussianUnread,
    opsec = RussianOpsec,
    unlock = RussianUnlock,
    pile = RussianPile,
    arrival = RussianArrival,
    unreadable = RussianUnreadable,
    acts = RussianActs,
    saved = RussianSaved,
    richMath = RussianRichMath,
    md = RussianMd,
)

// No Polish string depends on a count yet: the progress is a percentage
// and the countdown is "m:ss". A future count gets CLDR one/few/many/other.
val Polish = Strings(
    appName = "QxChat",
    tagline = "Wiadomości, które możesz przeczytać tylko ty i twoje kontakty.",
    modeSignIn = "Logowanie",
    modeCreate = "Nowe konto",
    modeRecover = "Odzyskiwanie",
    fieldLogin = "Login",
    fieldPassword = "Hasło",
    fieldDisplayName = "Wyświetlana nazwa",
    fieldWords = "Słowa odzyskiwania",
    fieldNewPassword = "Nowe hasło",
    loginHint = "Nigdy nikomu niepokazywany, nawet twoim kontaktom.",
    ipNotice = "Bez Tora serwer widzi adres IP tego urządzenia, tak jak w kliencie webowym. Twoje kontakty nigdy go nie widzą. Tora możesz włączyć tutaj albo później w Ustawieniach, w sekcji Sieć i dane.",
    wordsHint = "24 słowa oddzielone spacjami.",
    actionSignIn = "Zaloguj się",
    actionCreate = "Utwórz konto",
    actionRecover = "Odzyskaj konto",
    provingWork = { "Sprawdzanie, czy to urządzenie nie jest botem: $it %" },
    working = "Trwa praca",
    recoveryTitle = "Twoje słowa odzyskiwania",
    recoveryBody = "Zapisz te 24 słowa na papierze, w tej kolejności. To jedyny sposób na odzyskanie konta, jeśli zgubisz to urządzenie albo hasło. Nikt inny ich nie ma, nawet my.",
    recoveryWritten = "Mam je zapisane",
    confirmTitle = "Sprawdź swoje słowa",
    confirmBody = "Wpisz słowa z tych pozycji.",
    wordNumber = { "Słowo $it" },
    actionConfirm = "Potwierdź",
    actionBack = "Wstecz",
    chatsTitle = "Czaty",
    connecting = "Łączenie",
    online = "Połączono",
    offline = "Brak połączenia, ponawianie",
    emptyTitle = "Nie masz jeszcze rozmów",
    emptyBody = "Wymień się z kimś krótkim kodem, aby zacząć rozmowę szyfrowaną end-to-end.",
    newContact = "Nowy kontakt",
    verified = "Zweryfikowany",
    notVerified = "Niezweryfikowany",
    messagePlaceholder = "Wiadomość",
    send = "Wyślij",
    sendSilently = "Wyślij bez dźwięku",
    notSent = "Nie wysłano",
    unsentVoice = "Wiadomość głosowa",
    unsentImage = "Zdjęcie",
    unsentFile = "Plik",
    sendAgain = "Wyślij ponownie",
    dropUnsent = "Usuń niewysłane",
    sending = "Wysyłanie",
    sent = "Wysłano",
    confirmed = "Potwierdzono",
    emptyConversation = "Brak wiadomości.",
    verify = "Zweryfikuj",
    unverifiedBanner = { "Nie zweryfikowano jeszcze kontaktu $it. Porównajcie numery bezpieczeństwa, aby mieć pewność, że nikt nie pośredniczy." },
    withheldBanner = { "Wiadomość od kontaktu $it nie dotarła na to urządzenie. Serwer mógł ją zatrzymać." },
    gotIt = "Rozumiem",
    splitViewBanner = "Serwer pokazał temu urządzeniu dwie różne historie. Nowe wiadomości są wstrzymane, dopóki nie wznowisz.",
    resume = "Wznów",
    alarmBanner = "Jedna z kontroli odpowiedzi serwera nie powiodła się. Twoje wiadomości pozostają zaszyfrowane.",
    dismiss = "Zamknij",
    inviteTitle = "Nowy kontakt",
    shareTitle = "Udostępnij kod",
    shareBody = "Przekaż ten kod swojemu kontaktowi. Działa raz, przez 10 minut.",
    getCode = "Pobierz kod",
    codeExpires = { m, s -> "Wygasa za $m:${twoDigits(s)}" },
    codeExpired = "Wygasł",
    joinTitle = "Wpisz kod",
    fieldCode = "Kod",
    join = "Dołącz",
    safetyTitle = { "Numer bezpieczeństwa: $it" },
    safetyBody = { "Porównaj te cyfry z kontaktem $it, osobiście lub podczas rozmowy. Jeśli się zgadzają, nikt nie czyta po drodze." },
    theyMatch = "Zgadzają się",
    close = "Zamknij",
    problem = {
        when (it) {
            Problem.WrongCredentials -> "Nieprawidłowy login lub hasło."
            Problem.LoginTaken -> "Ten login jest zajęty."
            Problem.WrongWords -> "Te słowa się nie zgadzają."
            Problem.CodeNotFound -> "Ten kod jest nieznany, został już użyty lub wygasł."
            Problem.Network -> "Brak połączenia z serwerem. Sprawdź połączenie i spróbuj ponownie."
            Problem.Quota -> "Zbyt wiele prób. Odczekaj chwilę i spróbuj ponownie."
            Problem.Busy -> "Aplikacja jest zajęta. Spróbuj ponownie."
            Problem.KeyUnconfirmed -> "Nie wysłano: klucz tego kontaktu się zmienił i nie został przez ciebie potwierdzony."
            Problem.MissingFields -> "Wypełnij wszystkie pola."
            Problem.Unexpected -> "Coś poszło nie tak. Spróbuj ponownie."
            Problem.UpdateNeeded -> PolishTalk.updateNeeded
            Problem.WrongPassphrase -> "Nieprawidłowe hasło dostępu."
            Problem.WeakPassphrase -> "Zbyt łatwe do odgadnięcia. Użyj co najmniej 12 znaków: kilku słów albo liter z cyframi i symbolami."
            Problem.PassphrasesDiffer -> "Hasła się różnią"
            Problem.UnlockCancelled -> "Odblokowanie anulowane"
            Problem.SaveFailed -> "Nie udało się zapisać danych na tym urządzeniu. Zwolnij trochę miejsca; aplikacja spróbuje ponownie."
            Problem.ReadFailed -> "Urządzenie nie mogło odczytać swojej pamięci. Nic nie usunięto. Spróbuj ponownie albo uruchom urządzenie od nowa."
            else -> PolishUnlock.problem(it) ?: PolishArrival.problem(it).orEmpty()
        }
    },
    unavailableTitle = "Nie można uruchomić",
    configRefused = {
        when (it) {
            ConfigFault.Invalid -> "Konfiguracja serwera nie została przyjęta: nie ma prawidłowego podpisu albo nie wskazuje żadnego świadka. Aplikacja się z nim nie połączy."
            ConfigFault.Rollback -> "Serwer wysłał starszą konfigurację niż ta, którą to urządzenie już widziało. Aplikacja się z nim nie połączy."
            ConfigFault.KeyChanged -> "Klucz podpisu serwera zmienił się bez oczekiwanego dowodu. Aplikacja się z nim nie połączy."
            ConfigFault.Expired -> "Konfiguracja serwera wygasła. Zaktualizuj aplikację lub spróbuj później."
            ConfigFault.SplitView -> "Serwer pokazał temu urządzeniu konfigurację, której nie widzą inni. Aplikacja się z nim nie połączy."
            ConfigFault.NotLogged -> "Konfiguracji serwera nie ma w publicznym rejestrze. Aplikacja się z nim nie połączy."
        }
    },
    unavailable = "Nie udało się uruchomić aplikacji. Nic nie usunięto. Spróbuj ponownie; jeśli to się powtórzy, uruchom urządzenie od nowa albo zaktualizuj aplikację.",
    notProduction = "Ta wersja nie ma konfiguracji serwera produkcyjnego i nie może być używana.",
    newerData = "Dane na tym urządzeniu zapisała nowsza wersja QxChat. Zaktualizuj aplikację.",
    unsupportedMessage = "Ta wiadomość wymaga nowszej wersji QxChat.",
    vaultTitle = "Zabezpiecz to urządzenie",
    methodName = {
        when (it) {
            UnlockMethod.DeviceCredential -> "Blokada ekranu"
            UnlockMethod.Keyring -> "Pęk kluczy systemu"
            UnlockMethod.Passphrase -> "Hasło dostępu"
            UnlockMethod.Pin -> PolishUnlock.pin
            UnlockMethod.Biometric -> PolishUnlock.biometric
        }
    },
    keyringBody = "Otwiera się sam, dopóki trwa Twoja sesja na tym komputerze.",
    passphraseBody = "Jeśli je zapomnisz, stracisz wiadomości z tego urządzenia.",
    fieldPassphrase = "Hasło dostępu",
    fieldPassphraseAgain = "Jeszcze raz",
    actionContinue = "Dalej",
    lockedTitle = "QxChat jest zablokowany",
    actionUnlock = "Otwórz",
    unlockPrompt = "Odblokuj QxChat",
    corruptedTitle = "Nie można odczytać zapisanych danych",
    startOver = "Odzyskaj za pomocą słów",
    unsignedTitle = "To nie jest podpisane wydanie",
    unsignedBody = "Ta kopia QxChat nie jest podpisanym, opublikowanym wydaniem (wersja testowa lub deweloperska). Nie używaj jej do prawdziwych rozmów.",
    chat = PolishChat,
    settings = PolishSettings,
    calls = PolishCalls,
    ui = PolishUi,
    theme = PolishTheme,
    profile = PolishProfile,
    ownProfile = PolishOwnProfile,
    groups = PolishGroups,
    account = PolishAccount,
    home = PolishHome,
    chatList = PolishChatList,
    callLog = PolishCallLog,
    callView = PolishCallView,
    groupCall = PolishGroupCall,
    tree = PolishTree,
    tor = PolishTor,
    unread = PolishUnread,
    opsec = PolishOpsec,
    unlock = PolishUnlock,
    pile = PolishPile,
    arrival = PolishArrival,
    unreadable = PolishUnreadable,
    acts = PolishActs,
    saved = PolishSaved,
    richMath = PolishRichMath,
    md = PolishMd,
)

/**
 * Breton (brezhoneg): the language is listed and chosen like the others, but
 * no string is translated yet, so every one falls back to English until a
 * native speaker writes them.
 */
val Breton = English.copy(ui = EnglishUi.copy(languageName = "Brezhoneg"))
