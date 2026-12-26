package com.getqxchat.ui.i18n

import com.getqxchat.ui.core.AlarmGroup
import com.getqxchat.ui.core.AutoDownload
import com.getqxchat.ui.core.ChannelRemoval
import com.getqxchat.ui.core.ExpiryTimer
import com.getqxchat.ui.core.NotifyContent
import com.getqxchat.ui.core.PrivacyProfile
import com.getqxchat.ui.core.ThemeChoice
import com.getqxchat.ui.screens.EmojiCategory
import com.getqxchat.ui.state.CallKind
import com.getqxchat.ui.state.CallTransport

// The strings of the chat list, conversation, settings and call screens,
// grouped per screen; like Strings, every language names every parameter.

data class ChatStrings(
    val conversationsTitle: String,
    val inviteSomeone: String,
    val settings: String,
    val announcements: String,
    val publicBadge: String,
    val noConversations: String,
    val today: String,
    val edited: String,
    val reply: String,
    val thread: String,
    val threadReplies: (count: Int) -> String,
    val replyingTo: (name: String) -> String,
    val cancelReply: String,
    val you: String,
    val emoji: String,
    val searchEmoji: String,
    val noEmoji: String,
    val emojiCategory: (EmojiCategory) -> String,
    val emojiRecent: String,
    val skinTone: String,
    val skinToneDefault: String,
    val emojiSuggestions: String,
    /** Language of the CLDR emoji names (files/emoji/names-<lang>.tsv). */
    val emojiNames: String,
    val reacted: (emoji: String, count: Int) -> String,
    val voiceCall: String,
    val videoCall: String,
    val safetyNumber: String,
    val more: String,
    val safetyBody: (name: String) -> String,
    val scanTheirCode: String,
    val signedNote: String,
    val safetyMismatch: String,
    val quoteUnavailable: String,
    val channelNotice: String,
    val channelReadOnly: String,
    val removedBy: (ChannelRemoval) -> String,
    val channelSplitView: String,
    val readAgain: String,
    val channelWithheld: String,
    val channelStale: String,
    val noPosts: String,
    val inReply: String,
    val verifiedPost: String,
    val alarmTitle: String,
    val alarm: (AlarmGroup) -> String,
)

data class SettingsStrings(
    val title: String,
    val account: String,
    val login: String,
    val identityKey: String,
    val configNumber: String,
    val identityNote: String,
    val privacy: String,
    val profile: (PrivacyProfile) -> String,
    val profileNote: String,
    val typing: String,
    val readReceipts: String,
    val disappearing: String,
    val disappearingValue: (ExpiryTimer) -> String,
    val mediaDownload: String,
    val mediaValue: (AutoDownload) -> String,
    val notificationsShow: String,
    val notificationValue: (NotifyContent) -> String,
    val voiceQuality: String,
    val kbits: (Int) -> String,
    val thisDevice: String,
    val thisDeviceNote: String,
    val deviceNotifications: String,
    val theme: String,
    val themeName: (ThemeChoice) -> String,
    val callTransport: String,
    val transportName: (CallTransport) -> String,
    val transportNote: (CallTransport) -> String,
)

data class CallStrings(
    val callTitle: (name: String) -> String,
    val preJoinBody: String,
    val dtxNotice: String,
    val cancel: String,
    val callNow: String,
    val calling: (name: String) -> String,
    val incoming: (name: String) -> String,
    val kind: (CallKind) -> String,
    val accept: String,
    val decline: String,
    val inCallWith: (name: String) -> String,
    val postQuantum: String,
    val weakConnection: String,
    val serverSeesIp: String,
    val viaTor: String,
    val you: String,
    val shareScreen: String,
    val stopSharing: String,
    val mute: String,
    val unmute: String,
    val cameraOff: String,
    val cameraOn: String,
    val chat: String,
    val more: String,
    val hangUp: String,
    val ended: String,
    val lasted: (duration: String) -> String,
    val close: String,
    val peerMuted: String,
    val waitingRoom: String,
    val waitingForHost: String,
    val admit: String,
    val deny: String,
    val remove: String,
    val muteAll: String,
    val waiting: String,
)

val EnglishChat = ChatStrings(
    conversationsTitle = "Conversations",
    inviteSomeone = "Invite someone",
    settings = "Settings",
    announcements = "Announcements",
    publicBadge = "Public",
    noConversations = "No conversations yet.",
    today = "Today",
    edited = "edited",
    reply = "Reply",
    thread = "Thread",
    threadReplies = { if (it == 1) "1 reply" else "$it replies" },
    replyingTo = { "Replying to $it" },
    cancelReply = "Cancel reply",
    you = "You",
    emoji = "Emoji",
    searchEmoji = "Search emoji…",
    noEmoji = "No emoji found.",
    emojiCategory = {
        when (it) {
            EmojiCategory.Smileys -> "Smileys and emotion"
            EmojiCategory.People -> "People and body"
            EmojiCategory.Animals -> "Animals and nature"
            EmojiCategory.Food -> "Food and drink"
            EmojiCategory.Travel -> "Travel and places"
            EmojiCategory.Activities -> "Activities"
            EmojiCategory.Objects -> "Objects"
            EmojiCategory.Symbols -> "Symbols"
            EmojiCategory.Flags -> "Flags"
        }
    },
    emojiRecent = "Recently used",
    skinTone = "Skin tone",
    skinToneDefault = "Default skin tone",
    emojiSuggestions = "Emoji suggestions",
    emojiNames = "en",
    reacted = { e, n -> "$e, $n" },
    voiceCall = "Voice call",
    videoCall = "Video call",
    safetyNumber = "Safety number",
    more = "More options",
    safetyBody = { "Compare these words or digits with $it, in person or on a call, or scan each other’s code. If they match, nobody is intercepting your conversation." },
    scanTheirCode = "Scan their code",
    signedNote = "Messages are signed: a recipient can prove that you wrote them.",
    safetyMismatch = "The codes do not match. Do not mark this contact as verified; check that you scanned the right person, and be careful what you share.",
    quoteUnavailable = "Original message unavailable",
    channelNotice = "Public channel. Anyone can read it, including the server operator.",
    channelReadOnly = "Only moderators post here.",
    removedBy = { if (it == ChannelRemoval.Moderator) "Removed by a moderator" else "Removed by the channel owner" },
    channelSplitView = "The server showed this channel differently to different people. Posts are paused.",
    readAgain = "Read the channel again",
    channelWithheld = "Some posts the server signed have not arrived yet. Later posts wait until they do.",
    channelStale = "The channel’s witnesses have not confirmed it for over an hour. The posts shown may be out of date.",
    noPosts = "No posts yet.",
    inReply = "In reply to an earlier post",
    verifiedPost = "verified",
    alarmTitle = "Security alert",
    alarm = {
        when (it) {
            AlarmGroup.KeyLog -> "The server’s public key log failed a check. Your messages stay encrypted."
            AlarmGroup.Feed -> "The server’s message feed failed a check. Your messages stay encrypted."
            AlarmGroup.Config -> "The server’s configuration failed a check."
            AlarmGroup.Release -> "This version of the app failed a check against the public release log."
            AlarmGroup.Backup -> "A newer backup of this account was seen before: the server served an older one. Nothing was restored."
            AlarmGroup.Invite -> "An invitation failed a check and was refused."
            AlarmGroup.Removed -> "You were removed from a conversation."
            AlarmGroup.Channel -> "The announcements channel failed a check."
            AlarmGroup.Attachment -> "A file did not match what its sender sent. It was not opened."
            AlarmGroup.Other -> "A check on the server’s answers failed. Your messages stay encrypted."
        }
    },
)

val FrenchChat = ChatStrings(
    conversationsTitle = "Conversations",
    inviteSomeone = "Inviter quelqu’un",
    settings = "Paramètres",
    announcements = "Annonces",
    publicBadge = "Public",
    noConversations = "Aucune conversation pour l’instant.",
    today = "Aujourd’hui",
    edited = "modifié",
    reply = "Répondre",
    thread = "Fil de discussion",
    threadReplies = { if (it == 1) "1 réponse" else "$it réponses" },
    replyingTo = { "Réponse à $it" },
    cancelReply = "Annuler la réponse",
    you = "Toi",
    emoji = "Émoji",
    searchEmoji = "Rechercher un émoji…",
    noEmoji = "Aucun émoji trouvé.",
    emojiCategory = {
        when (it) {
            EmojiCategory.Smileys -> "Smileys et émotions"
            EmojiCategory.People -> "Personnes et corps"
            EmojiCategory.Animals -> "Animaux et nature"
            EmojiCategory.Food -> "Nourriture et boissons"
            EmojiCategory.Travel -> "Voyages et lieux"
            EmojiCategory.Activities -> "Activités"
            EmojiCategory.Objects -> "Objets"
            EmojiCategory.Symbols -> "Symboles"
            EmojiCategory.Flags -> "Drapeaux"
        }
    },
    emojiRecent = "Récemment utilisés",
    skinTone = "Teinte de peau",
    skinToneDefault = "Teinte par défaut",
    emojiSuggestions = "Suggestions d’emoji",
    emojiNames = "fr",
    reacted = { e, n -> "$e, $n" },
    voiceCall = "Appel vocal",
    videoCall = "Appel vidéo",
    safetyNumber = "Numéro de sécurité",
    more = "Plus d’options",
    safetyBody = { "Compare ces mots ou ces chiffres avec $it, en personne ou pendant un appel, ou scanne son code. S’ils correspondent, personne n’intercepte votre conversation." },
    scanTheirCode = "Scanner son code",
    signedNote = "Les messages sont signés : un destinataire peut prouver que tu les as écrits.",
    safetyMismatch = "Les codes ne correspondent pas. Ne marque pas ce contact comme vérifié ; vérifie que tu as scanné la bonne personne et fais attention à ce que tu partages.",
    quoteUnavailable = "Message d’origine indisponible",
    channelNotice = "Canal public. Tout le monde peut le lire, y compris l’opérateur du serveur.",
    channelReadOnly = "Seuls les modérateurs publient ici.",
    removedBy = { if (it == ChannelRemoval.Moderator) "Retiré par un modérateur" else "Retiré par le propriétaire du canal" },
    channelSplitView = "Le serveur a montré ce canal différemment selon les personnes. Les publications sont en pause.",
    readAgain = "Relire le canal",
    channelWithheld = "Des publications signées par le serveur ne sont pas encore arrivées. Les suivantes attendent qu’elles arrivent.",
    channelStale = "Les témoins du canal ne l’ont pas confirmé depuis plus d’une heure. Les publications affichées peuvent être dépassées.",
    noPosts = "Aucune publication pour l’instant.",
    inReply = "En réponse à une publication précédente",
    verifiedPost = "vérifié",
    alarmTitle = "Alerte de sécurité",
    alarm = {
        when (it) {
            AlarmGroup.KeyLog -> "Le journal public des clés du serveur a échoué à une vérification. Tes messages restent chiffrés."
            AlarmGroup.Feed -> "Le flux de messages du serveur a échoué à une vérification. Tes messages restent chiffrés."
            AlarmGroup.Config -> "La configuration du serveur a échoué à une vérification."
            AlarmGroup.Release -> "Cette version de l’application a échoué à une vérification dans le journal public des versions."
            AlarmGroup.Backup -> "Une sauvegarde plus récente de ce compte a déjà été vue : le serveur en a servi une plus ancienne. Rien n’a été restauré."
            AlarmGroup.Invite -> "Une invitation a échoué à une vérification et a été refusée."
            AlarmGroup.Removed -> "Tu as été retiré d’une conversation."
            AlarmGroup.Channel -> "Le canal d’annonces a échoué à une vérification."
            AlarmGroup.Attachment -> "Un fichier ne correspondait pas à celui envoyé. Il n’a pas été ouvert."
            AlarmGroup.Other -> "Une vérification des réponses du serveur a échoué. Tes messages restent chiffrés."
        }
    },
)

val SpanishChat = ChatStrings(
    conversationsTitle = "Conversaciones",
    inviteSomeone = "Invitar a alguien",
    settings = "Ajustes",
    announcements = "Anuncios",
    publicBadge = "Público",
    noConversations = "Aún no hay conversaciones.",
    today = "Hoy",
    edited = "editado",
    reply = "Responder",
    thread = "Hilo",
    threadReplies = { if (it == 1) "1 respuesta" else "$it respuestas" },
    replyingTo = { "Respondiendo a $it" },
    cancelReply = "Cancelar respuesta",
    you = "Tú",
    emoji = "Emoji",
    searchEmoji = "Buscar emoji…",
    noEmoji = "No se encontró ningún emoji.",
    emojiCategory = {
        when (it) {
            EmojiCategory.Smileys -> "Caras y emociones"
            EmojiCategory.People -> "Personas y cuerpo"
            EmojiCategory.Animals -> "Animales y naturaleza"
            EmojiCategory.Food -> "Comida y bebida"
            EmojiCategory.Travel -> "Viajes y lugares"
            EmojiCategory.Activities -> "Actividades"
            EmojiCategory.Objects -> "Objetos"
            EmojiCategory.Symbols -> "Símbolos"
            EmojiCategory.Flags -> "Banderas"
        }
    },
    emojiRecent = "Usados recientemente",
    skinTone = "Tono de piel",
    skinToneDefault = "Tono predeterminado",
    emojiSuggestions = "Sugerencias de emoji",
    emojiNames = "es",
    reacted = { e, n -> "$e, $n" },
    voiceCall = "Llamada de voz",
    videoCall = "Videollamada",
    safetyNumber = "Número de seguridad",
    more = "Más opciones",
    safetyBody = { "Compara estas palabras o cifras con $it, en persona o en una llamada, o escanead vuestros códigos. Si coinciden, nadie intercepta vuestra conversación." },
    scanTheirCode = "Escanear su código",
    signedNote = "Los mensajes están firmados: un destinatario puede demostrar que los escribiste tú.",
    safetyMismatch = "Los códigos no coinciden. No marques este contacto como verificado; comprueba que has escaneado a la persona correcta y ten cuidado con lo que compartes.",
    quoteUnavailable = "Mensaje original no disponible",
    channelNotice = "Canal público. Cualquiera puede leerlo, incluido el operador del servidor.",
    channelReadOnly = "Solo los moderadores publican aquí.",
    removedBy = { if (it == ChannelRemoval.Moderator) "Retirado por un moderador" else "Retirado por el propietario del canal" },
    channelSplitView = "El servidor mostró este canal de forma distinta a distintas personas. Las publicaciones están en pausa.",
    readAgain = "Volver a leer el canal",
    channelWithheld = "Algunas publicaciones firmadas por el servidor aún no han llegado. Las siguientes esperan a que lleguen.",
    channelStale = "Los testigos del canal no lo confirman desde hace más de una hora. Las publicaciones mostradas pueden estar desactualizadas.",
    noPosts = "Aún no hay publicaciones.",
    inReply = "En respuesta a una publicación anterior",
    verifiedPost = "verificado",
    alarmTitle = "Alerta de seguridad",
    alarm = {
        when (it) {
            AlarmGroup.KeyLog -> "El registro público de claves del servidor no superó una comprobación. Tus mensajes siguen cifrados."
            AlarmGroup.Feed -> "El flujo de mensajes del servidor no superó una comprobación. Tus mensajes siguen cifrados."
            AlarmGroup.Config -> "La configuración del servidor no superó una comprobación."
            AlarmGroup.Release -> "Esta versión de la aplicación no superó una comprobación en el registro público de versiones."
            AlarmGroup.Backup -> "Ya se vio una copia de seguridad más reciente de esta cuenta: el servidor entregó una más antigua. No se restauró nada."
            AlarmGroup.Invite -> "Una invitación no superó una comprobación y se rechazó."
            AlarmGroup.Removed -> "Te quitaron de una conversación."
            AlarmGroup.Channel -> "El canal de anuncios no superó una comprobación."
            AlarmGroup.Attachment -> "Un archivo no coincidía con el enviado. No se abrió."
            AlarmGroup.Other -> "Falló una comprobación de las respuestas del servidor. Tus mensajes siguen cifrados."
        }
    },
)

val RussianChat = ChatStrings(
    conversationsTitle = "Чаты",
    inviteSomeone = "Пригласить",
    settings = "Настройки",
    announcements = "Объявления",
    publicBadge = "Публичный",
    noConversations = "Пока нет чатов.",
    today = "Сегодня",
    edited = "изменено",
    reply = "Ответить",
    thread = "Ветка",
    threadReplies = {
        val word = if (it % 10 == 1 && it % 100 != 11) "ответ" else if (it % 10 in 2..4 && it % 100 !in 12..14) "ответа" else "ответов"
        "$it $word"
    },
    replyingTo = { "Ответ: $it" },
    cancelReply = "Отменить ответ",
    you = "Ты",
    emoji = "Эмодзи",
    searchEmoji = "Поиск эмодзи…",
    noEmoji = "Эмодзи не найдены.",
    emojiCategory = {
        when (it) {
            EmojiCategory.Smileys -> "Смайлики и эмоции"
            EmojiCategory.People -> "Люди и тело"
            EmojiCategory.Animals -> "Животные и природа"
            EmojiCategory.Food -> "Еда и напитки"
            EmojiCategory.Travel -> "Путешествия и места"
            EmojiCategory.Activities -> "Занятия"
            EmojiCategory.Objects -> "Предметы"
            EmojiCategory.Symbols -> "Символы"
            EmojiCategory.Flags -> "Флаги"
        }
    },
    emojiRecent = "Недавние",
    skinTone = "Оттенок кожи",
    skinToneDefault = "Оттенок по умолчанию",
    emojiSuggestions = "Подсказки эмодзи",
    emojiNames = "ru",
    reacted = { e, n -> "$e, $n" },
    voiceCall = "Голосовой звонок",
    videoCall = "Видеозвонок",
    safetyNumber = "Код безопасности",
    more = "Ещё",
    safetyBody = { "Сравни эти слова или цифры с собеседником ($it) лично или во время звонка либо отсканируй код собеседника. Если они совпадают, вашу переписку никто не перехватывает." },
    scanTheirCode = "Сканировать код",
    signedNote = "Сообщения подписаны: получатель может доказать, что их автор — ты.",
    safetyMismatch = "Коды не совпадают. Не отмечай контакт как проверенный; убедись, что это код нужного человека, и будь осторожнее с тем, чем делишься.",
    quoteUnavailable = "Исходное сообщение недоступно",
    channelNotice = "Публичный канал. Его может читать любой, включая оператора сервера.",
    channelReadOnly = "Публикуют здесь только модераторы.",
    removedBy = { if (it == ChannelRemoval.Moderator) "Удалено модератором" else "Удалено владельцем канала" },
    channelSplitView = "Сервер показал этот канал разным людям по-разному. Публикации приостановлены.",
    readAgain = "Прочитать канал заново",
    channelWithheld = "Некоторые подписанные сервером публикации ещё не пришли. Следующие ждут, пока они не придут.",
    channelStale = "Свидетели канала не подтверждали его больше часа. Показанные публикации могут быть устаревшими.",
    noPosts = "Публикаций пока нет.",
    inReply = "В ответ на более раннюю публикацию",
    verifiedPost = "проверено",
    alarmTitle = "Предупреждение безопасности",
    alarm = {
        when (it) {
            AlarmGroup.KeyLog -> "Публичный журнал ключей сервера не прошёл проверку. Твои сообщения остаются зашифрованными."
            AlarmGroup.Feed -> "Лента сообщений сервера не прошла проверку. Твои сообщения остаются зашифрованными."
            AlarmGroup.Config -> "Конфигурация сервера не прошла проверку."
            AlarmGroup.Release -> "Эта версия приложения не прошла проверку по публичному журналу версий."
            AlarmGroup.Backup -> "Ранее уже была видна более новая резервная копия этого аккаунта: сервер выдал более старую. Ничего не восстановлено."
            AlarmGroup.Invite -> "Приглашение не прошло проверку и отклонено."
            AlarmGroup.Removed -> "Тебя удалили из чата."
            AlarmGroup.Channel -> "Канал объявлений не прошёл проверку."
            AlarmGroup.Attachment -> "Файл не совпал с отправленным и не был открыт."
            AlarmGroup.Other -> "Проверка ответов сервера не пройдена. Твои сообщения остаются зашифрованными."
        }
    },
)

val PolishChat = ChatStrings(
    conversationsTitle = "Rozmowy",
    inviteSomeone = "Zaproś kogoś",
    settings = "Ustawienia",
    announcements = "Ogłoszenia",
    publicBadge = "Publiczny",
    noConversations = "Nie ma jeszcze rozmów.",
    today = "Dzisiaj",
    edited = "edytowano",
    reply = "Odpowiedz",
    thread = "Wątek",
    threadReplies = { if (it == 1) "1 odpowiedź" else "$it odpowiedzi" },
    replyingTo = { "Odpowiedź do: $it" },
    cancelReply = "Anuluj odpowiedź",
    you = "Ty",
    emoji = "Emoji",
    searchEmoji = "Szukaj emoji…",
    noEmoji = "Nie znaleziono emoji.",
    emojiCategory = {
        when (it) {
            EmojiCategory.Smileys -> "Buźki i emocje"
            EmojiCategory.People -> "Ludzie i ciało"
            EmojiCategory.Animals -> "Zwierzęta i przyroda"
            EmojiCategory.Food -> "Jedzenie i napoje"
            EmojiCategory.Travel -> "Podróże i miejsca"
            EmojiCategory.Activities -> "Aktywności"
            EmojiCategory.Objects -> "Przedmioty"
            EmojiCategory.Symbols -> "Symbole"
            EmojiCategory.Flags -> "Flagi"
        }
    },
    emojiRecent = "Ostatnio używane",
    skinTone = "Odcień skóry",
    skinToneDefault = "Domyślny odcień",
    emojiSuggestions = "Podpowiedzi emoji",
    emojiNames = "pl",
    reacted = { e, n -> "$e, $n" },
    voiceCall = "Połączenie głosowe",
    videoCall = "Połączenie wideo",
    safetyNumber = "Numer bezpieczeństwa",
    more = "Więcej opcji",
    safetyBody = { "Porównaj te słowa lub cyfry z $it osobiście lub podczas rozmowy albo zeskanujcie swoje kody. Jeśli się zgadzają, nikt nie przechwytuje waszej rozmowy." },
    scanTheirCode = "Zeskanuj kod",
    signedNote = "Wiadomości są podpisane: odbiorca może udowodnić, że pochodzą od ciebie.",
    safetyMismatch = "Kody się nie zgadzają. Nie oznaczaj tego kontaktu jako zweryfikowanego; sprawdź, czy zeskanowano kod właściwej osoby, i uważaj, czym się dzielisz.",
    quoteUnavailable = "Pierwotna wiadomość jest niedostępna",
    channelNotice = "Kanał publiczny. Każdy może go czytać, także operator serwera.",
    channelReadOnly = "Tylko moderatorzy publikują tutaj.",
    removedBy = { if (it == ChannelRemoval.Moderator) "Usunięte przez moderatora" else "Usunięte przez właściciela kanału" },
    channelSplitView = "Serwer pokazał ten kanał różnym osobom inaczej. Wpisy są wstrzymane.",
    readAgain = "Przeczytaj kanał ponownie",
    channelWithheld = "Część wpisów podpisanych przez serwer jeszcze nie dotarła. Późniejsze czekają, aż dotrą.",
    channelStale = "Świadkowie kanału nie potwierdzili go od ponad godziny. Wyświetlane posty mogą być nieaktualne.",
    noPosts = "Na razie brak wpisów.",
    inReply = "W odpowiedzi na wcześniejszy wpis",
    verifiedPost = "zweryfikowano",
    alarmTitle = "Alert bezpieczeństwa",
    alarm = {
        when (it) {
            AlarmGroup.KeyLog -> "Publiczny dziennik kluczy serwera nie przeszedł kontroli. Twoje wiadomości pozostają zaszyfrowane."
            AlarmGroup.Feed -> "Strumień wiadomości serwera nie przeszedł kontroli. Twoje wiadomości pozostają zaszyfrowane."
            AlarmGroup.Config -> "Konfiguracja serwera nie przeszła kontroli."
            AlarmGroup.Release -> "Ta wersja aplikacji nie przeszła kontroli w publicznym dzienniku wydań."
            AlarmGroup.Backup -> "Wcześniej widziano nowszą kopię zapasową tego konta: serwer podał starszą. Nic nie przywrócono."
            AlarmGroup.Invite -> "Zaproszenie nie przeszło kontroli i zostało odrzucone."
            AlarmGroup.Removed -> "Usunięto cię z rozmowy."
            AlarmGroup.Channel -> "Kanał ogłoszeń nie przeszedł kontroli."
            AlarmGroup.Attachment -> "Plik nie zgadzał się z wysłanym. Nie został otwarty."
            AlarmGroup.Other -> "Kontrola odpowiedzi serwera nie powiodła się. Twoje wiadomości pozostają zaszyfrowane."
        }
    },
)

val EnglishSettings = SettingsStrings(
    title = "Settings",
    account = "Account",
    login = "Login",
    identityKey = "Identity key of your devices",
    configNumber = "Configuration number",
    identityNote = "Only your own devices use this key; your contacts never see it. To check a contact, compare the safety number of your conversation with them.",
    privacy = "Privacy",
    profile = { if (it == PrivacyProfile.Standard) "Standard" else "Maximum" },
    profileNote = "Choosing a profile resets the switches below.",
    typing = "Show when I am typing",
    readReceipts = "Send read receipts",
    disappearing = "Disappearing messages for new conversations",
    disappearingValue = {
        when (it) {
            ExpiryTimer.Off -> "Off"
            ExpiryTimer.Min1 -> "1 minute"
            ExpiryTimer.Min5 -> "5 minutes"
            ExpiryTimer.Hour1 -> "1 hour"
            ExpiryTimer.Hour8 -> "8 hours"
            ExpiryTimer.Day1 -> "1 day"
            ExpiryTimer.Week1 -> "1 week"
            ExpiryTimer.Week4 -> "4 weeks"
        }
    },
    mediaDownload = "Download media automatically",
    mediaValue = {
        when (it) {
            AutoDownload.Always -> "Always"
            AutoDownload.WifiOnly -> "Wi-Fi only"
            AutoDownload.Never -> "Never"
        }
    },
    notificationsShow = "Notifications show",
    notificationValue = {
        when (it) {
            NotifyContent.NewMessageOnly -> "\"New message\" only"
            NotifyContent.Off -> "Nothing"
        }
    },
    voiceQuality = "Voice quality",
    kbits = { "$it kbit/s" },
    thisDevice = "This device",
    thisDeviceNote = "These settings stay on this device and are never sent.",
    deviceNotifications = "Notifications on this device",
    theme = "Appearance",
    themeName = {
        when (it) {
            ThemeChoice.System -> "System"
            ThemeChoice.Light -> "Light"
            ThemeChoice.Dark -> "Dark"
        }
    },
    callTransport = "Calls connect",
    transportName = { if (it == CallTransport.Direct) "Direct connection" else "Connection through Tor" },
    transportNote = {
        when (it) {
            CallTransport.Direct -> "Fastest. The server sees this device’s IP address; your contacts never do."
            CallTransport.Tor -> "The server does not see your IP address, but calls lag: over Tor most calls miss the delay target."
        }
    },
)

val FrenchSettings = SettingsStrings(
    title = "Paramètres",
    account = "Compte",
    login = "Identifiant",
    identityKey = "Clé d’identité de tes appareils",
    configNumber = "Numéro de configuration",
    identityNote = "Seuls tes propres appareils utilisent cette clé ; tes contacts ne la voient jamais. Pour vérifier un contact, compare le numéro de sécurité de votre conversation avec lui.",
    privacy = "Confidentialité",
    profile = { if (it == PrivacyProfile.Standard) "Standard" else "Maximum" },
    profileNote = "Choisir un profil réinitialise les options ci-dessous.",
    typing = "Montrer quand j’écris",
    readReceipts = "Envoyer les accusés de lecture",
    disappearing = "Messages éphémères pour les nouvelles conversations",
    disappearingValue = {
        when (it) {
            ExpiryTimer.Off -> "Non"
            ExpiryTimer.Min1 -> "1 minute"
            ExpiryTimer.Min5 -> "5 minutes"
            ExpiryTimer.Hour1 -> "1 heure"
            ExpiryTimer.Hour8 -> "8 heures"
            ExpiryTimer.Day1 -> "1 jour"
            ExpiryTimer.Week1 -> "1 semaine"
            ExpiryTimer.Week4 -> "4 semaines"
        }
    },
    mediaDownload = "Télécharger les médias automatiquement",
    mediaValue = {
        when (it) {
            AutoDownload.Always -> "Toujours"
            AutoDownload.WifiOnly -> "Wi-Fi seul"
            AutoDownload.Never -> "Jamais"
        }
    },
    notificationsShow = "Les notifications montrent",
    notificationValue = {
        when (it) {
            NotifyContent.NewMessageOnly -> "« Nouveau message » seulement"
            NotifyContent.Off -> "Rien"
        }
    },
    voiceQuality = "Qualité de la voix",
    kbits = { "$it kbit/s" },
    thisDevice = "Cet appareil",
    thisDeviceNote = "Ces réglages restent sur cet appareil et ne sont jamais envoyés.",
    deviceNotifications = "Notifications sur cet appareil",
    theme = "Apparence",
    themeName = {
        when (it) {
            ThemeChoice.System -> "Système"
            ThemeChoice.Light -> "Clair"
            ThemeChoice.Dark -> "Sombre"
        }
    },
    callTransport = "Connexion des appels",
    transportName = { if (it == CallTransport.Direct) "Connexion directe" else "Connexion par Tor" },
    transportNote = {
        when (it) {
            CallTransport.Direct -> "La plus rapide. Le serveur voit l’adresse IP de cet appareil ; tes contacts jamais."
            CallTransport.Tor -> "Le serveur ne voit pas ton adresse IP, mais les appels ont du retard : par Tor, la plupart dépassent le délai visé."
        }
    },
)

val SpanishSettings = SettingsStrings(
    title = "Ajustes",
    account = "Cuenta",
    login = "Usuario",
    identityKey = "Clave de identidad de tus dispositivos",
    configNumber = "Número de configuración",
    identityNote = "Solo tus propios dispositivos usan esta clave; tus contactos nunca la ven. Para verificar un contacto, compara el número de seguridad de vuestra conversación.",
    privacy = "Privacidad",
    profile = { if (it == PrivacyProfile.Standard) "Estándar" else "Máximo" },
    profileNote = "Elegir un perfil restablece las opciones de abajo.",
    typing = "Mostrar cuando escribo",
    readReceipts = "Enviar confirmaciones de lectura",
    disappearing = "Mensajes temporales en conversaciones nuevas",
    disappearingValue = {
        when (it) {
            ExpiryTimer.Off -> "No"
            ExpiryTimer.Min1 -> "1 minuto"
            ExpiryTimer.Min5 -> "5 minutos"
            ExpiryTimer.Hour1 -> "1 hora"
            ExpiryTimer.Hour8 -> "8 horas"
            ExpiryTimer.Day1 -> "1 día"
            ExpiryTimer.Week1 -> "1 semana"
            ExpiryTimer.Week4 -> "4 semanas"
        }
    },
    mediaDownload = "Descargar archivos automáticamente",
    mediaValue = {
        when (it) {
            AutoDownload.Always -> "Siempre"
            AutoDownload.WifiOnly -> "Solo Wi-Fi"
            AutoDownload.Never -> "Nunca"
        }
    },
    notificationsShow = "Las notificaciones muestran",
    notificationValue = {
        when (it) {
            NotifyContent.NewMessageOnly -> "Solo «Mensaje nuevo»"
            NotifyContent.Off -> "Nada"
        }
    },
    voiceQuality = "Calidad de voz",
    kbits = { "$it kbit/s" },
    thisDevice = "Este dispositivo",
    thisDeviceNote = "Estos ajustes se quedan en este dispositivo y nunca se envían.",
    deviceNotifications = "Notificaciones en este dispositivo",
    theme = "Apariencia",
    themeName = {
        when (it) {
            ThemeChoice.System -> "Sistema"
            ThemeChoice.Light -> "Claro"
            ThemeChoice.Dark -> "Oscuro"
        }
    },
    callTransport = "Conexión de las llamadas",
    transportName = { if (it == CallTransport.Direct) "Conexión directa" else "Conexión por Tor" },
    transportNote = {
        when (it) {
            CallTransport.Direct -> "La más rápida. El servidor ve la dirección IP de este dispositivo; tus contactos nunca."
            CallTransport.Tor -> "El servidor no ve tu dirección IP, pero las llamadas van con retraso: por Tor la mayoría supera el retardo objetivo."
        }
    },
)

val RussianSettings = SettingsStrings(
    title = "Настройки",
    account = "Аккаунт",
    login = "Логин",
    identityKey = "Ключ идентичности твоих устройств",
    configNumber = "Номер конфигурации",
    identityNote = "Этот ключ используют только твои устройства; контакты его не видят. Чтобы проверить контакт, сравни код безопасности вашего чата с ним.",
    privacy = "Конфиденциальность",
    profile = { if (it == PrivacyProfile.Standard) "Стандартный" else "Максимум" },
    profileNote = "Выбор профиля сбрасывает переключатели ниже.",
    typing = "Показывать, что я печатаю",
    readReceipts = "Отправлять отчёты о прочтении",
    disappearing = "Исчезающие сообщения в новых чатах",
    disappearingValue = {
        when (it) {
            ExpiryTimer.Off -> "Выкл."
            ExpiryTimer.Min1 -> "1 минута"
            ExpiryTimer.Min5 -> "5 минут"
            ExpiryTimer.Hour1 -> "1 час"
            ExpiryTimer.Hour8 -> "8 часов"
            ExpiryTimer.Day1 -> "1 день"
            ExpiryTimer.Week1 -> "1 неделя"
            ExpiryTimer.Week4 -> "4 недели"
        }
    },
    mediaDownload = "Загружать медиа автоматически",
    mediaValue = {
        when (it) {
            AutoDownload.Always -> "Всегда"
            AutoDownload.WifiOnly -> "По Wi-Fi"
            AutoDownload.Never -> "Никогда"
        }
    },
    notificationsShow = "В уведомлениях",
    notificationValue = {
        when (it) {
            NotifyContent.NewMessageOnly -> "Только «Новое сообщение»"
            NotifyContent.Off -> "Ничего"
        }
    },
    voiceQuality = "Качество голоса",
    kbits = { "$it кбит/с" },
    thisDevice = "Это устройство",
    thisDeviceNote = "Эти настройки остаются на устройстве и никуда не отправляются.",
    deviceNotifications = "Уведомления на этом устройстве",
    theme = "Оформление",
    themeName = {
        when (it) {
            ThemeChoice.System -> "Системное"
            ThemeChoice.Light -> "Светлое"
            ThemeChoice.Dark -> "Тёмное"
        }
    },
    callTransport = "Соединение звонков",
    transportName = { if (it == CallTransport.Direct) "Прямое соединение" else "Соединение через Tor" },
    transportNote = {
        when (it) {
            CallTransport.Direct -> "Быстрее всего. Сервер видит IP-адрес этого устройства; контакты его не видят."
            CallTransport.Tor -> "Сервер не видит твой IP-адрес, но звонки запаздывают: через Tor большинство звонков не укладывается в целевую задержку."
        }
    },
)

val PolishSettings = SettingsStrings(
    title = "Ustawienia",
    account = "Konto",
    login = "Login",
    identityKey = "Klucz tożsamości twoich urządzeń",
    configNumber = "Numer konfiguracji",
    identityNote = "Tego klucza używają tylko twoje urządzenia; kontakty nigdy go nie widzą. Aby zweryfikować kontakt, porównaj numer bezpieczeństwa waszej rozmowy.",
    privacy = "Prywatność",
    profile = { if (it == PrivacyProfile.Standard) "Standardowy" else "Maksimum" },
    profileNote = "Wybór profilu resetuje przełączniki poniżej.",
    typing = "Pokazuj, że piszę",
    readReceipts = "Wysyłaj potwierdzenia odczytu",
    disappearing = "Znikające wiadomości w nowych rozmowach",
    disappearingValue = {
        when (it) {
            ExpiryTimer.Off -> "Wył."
            ExpiryTimer.Min1 -> "1 minuta"
            ExpiryTimer.Min5 -> "5 minut"
            ExpiryTimer.Hour1 -> "1 godzina"
            ExpiryTimer.Hour8 -> "8 godzin"
            ExpiryTimer.Day1 -> "1 dzień"
            ExpiryTimer.Week1 -> "1 tydzień"
            ExpiryTimer.Week4 -> "4 tygodnie"
        }
    },
    mediaDownload = "Pobieraj multimedia automatycznie",
    mediaValue = {
        when (it) {
            AutoDownload.Always -> "Zawsze"
            AutoDownload.WifiOnly -> "Przez Wi-Fi"
            AutoDownload.Never -> "Nigdy"
        }
    },
    notificationsShow = "Powiadomienia pokazują",
    notificationValue = {
        when (it) {
            NotifyContent.NewMessageOnly -> "Tylko „Nowa wiadomość”"
            NotifyContent.Off -> "Nic"
        }
    },
    voiceQuality = "Jakość głosu",
    kbits = { "$it kbit/s" },
    thisDevice = "To urządzenie",
    thisDeviceNote = "Te ustawienia zostają na tym urządzeniu i nigdy nie są wysyłane.",
    deviceNotifications = "Powiadomienia na tym urządzeniu",
    theme = "Wygląd",
    themeName = {
        when (it) {
            ThemeChoice.System -> "Systemowy"
            ThemeChoice.Light -> "Jasny"
            ThemeChoice.Dark -> "Ciemny"
        }
    },
    callTransport = "Połączenia przez",
    transportName = { if (it == CallTransport.Direct) "Połączenie bezpośrednie" else "Połączenie przez Tor" },
    transportNote = {
        when (it) {
            CallTransport.Direct -> "Najszybciej. Serwer widzi adres IP tego urządzenia; kontakty nigdy."
            CallTransport.Tor -> "Serwer nie widzi twojego adresu IP, ale połączenia mają opóźnienie: przez Tor większość przekracza docelowe opóźnienie."
        }
    },
)

val EnglishCalls = CallStrings(
    callTitle = { "Call $it" },
    preJoinBody = "Check your camera and microphone before the call starts.",
    dtxNotice = "With your microphone on, the relay and anyone watching the network can tell when this connection carries speech, never what you say. Without Tor, the relay also sees your IP. Your own network can see this rhythm even with Tor. A muted microphone sends no audio.",
    cancel = "Cancel",
    callNow = "Call now",
    calling = { "Calling $it…" },
    incoming = { "$it is calling" },
    kind = { if (it == CallKind.Voice) "Voice call" else "Video call" },
    accept = "Accept",
    decline = "Decline",
    inCallWith = { "In a call with $it" },
    postQuantum = "Post-quantum encrypted",
    weakConnection = "Weak connection: video quality lowered",
    serverSeesIp = "Server sees your IP",
    viaTor = "Through Tor",
    you = "You",
    shareScreen = "Share screen",
    stopSharing = "Stop sharing",
    mute = "Mute",
    unmute = "Unmute",
    cameraOff = "Turn camera off",
    cameraOn = "Turn camera on",
    chat = "Chat",
    more = "More options",
    hangUp = "Hang up",
    ended = "Call ended",
    lasted = { "Lasted $it" },
    close = "Close",
    peerMuted = "Microphone off",
    waitingRoom = "Waiting room",
    waitingForHost = "Waiting for a host",
    admit = "Admit",
    deny = "Deny",
    remove = "Remove",
    muteAll = "Mute everyone",
    waiting = "Waiting",
)

val FrenchCalls = CallStrings(
    callTitle = { "Appeler $it" },
    preJoinBody = "Vérifie ta caméra et ton micro avant l’appel.",
    dtxNotice = "Micro ouvert, le relais et ceux qui observent le réseau voient quand cette connexion transporte de la voix, jamais ce que tu dis. Sans Tor, le relais voit aussi ton IP. Ton propre réseau peut voir ce rythme même avec Tor. Micro coupé : aucun son n’est envoyé.",
    cancel = "Annuler",
    callNow = "Appeler",
    calling = { "Appel vers $it…" },
    incoming = { "$it t’appelle" },
    kind = { if (it == CallKind.Voice) "Appel vocal" else "Appel vidéo" },
    accept = "Accepter",
    decline = "Refuser",
    inCallWith = { "En appel avec $it" },
    postQuantum = "Chiffré post-quantique",
    weakConnection = "Connexion faible : qualité vidéo réduite",
    serverSeesIp = "Le serveur voit ton IP",
    viaTor = "Par Tor",
    you = "Toi",
    shareScreen = "Partager l’écran",
    stopSharing = "Arrêter le partage",
    mute = "Couper le micro",
    unmute = "Activer le micro",
    cameraOff = "Couper la caméra",
    cameraOn = "Activer la caméra",
    chat = "Discussion",
    more = "Plus d’options",
    hangUp = "Raccrocher",
    ended = "Appel terminé",
    lasted = { "Durée $it" },
    close = "Fermer",
    peerMuted = "Micro coupé",
    waitingRoom = "Salle d’attente",
    waitingForHost = "En attente d’un hôte",
    admit = "Admettre",
    deny = "Refuser",
    remove = "Retirer",
    muteAll = "Couper tous les micros",
    waiting = "En attente",
)

val SpanishCalls = CallStrings(
    callTitle = { "Llamar a $it" },
    preJoinBody = "Comprueba la cámara y el micrófono antes de la llamada.",
    dtxNotice = "Con el micrófono activado, el relé y quienes observan la red pueden saber cuándo esta conexión transporta voz, nunca qué dices. Sin Tor, el relé también ve tu IP. Tu propia red puede ver este ritmo incluso con Tor. Con el micrófono silenciado no se envía ningún audio.",
    cancel = "Cancelar",
    callNow = "Llamar",
    calling = { "Llamando a $it…" },
    incoming = { "$it te llama" },
    kind = { if (it == CallKind.Voice) "Llamada de voz" else "Videollamada" },
    accept = "Aceptar",
    decline = "Rechazar",
    inCallWith = { "En llamada con $it" },
    postQuantum = "Cifrado poscuántico",
    weakConnection = "Conexión débil: calidad de vídeo reducida",
    serverSeesIp = "El servidor ve tu IP",
    viaTor = "Por Tor",
    you = "Tú",
    shareScreen = "Compartir pantalla",
    stopSharing = "Dejar de compartir",
    mute = "Silenciar",
    unmute = "Activar micrófono",
    cameraOff = "Apagar cámara",
    cameraOn = "Encender cámara",
    chat = "Chat",
    more = "Más opciones",
    hangUp = "Colgar",
    ended = "Llamada finalizada",
    lasted = { "Duró $it" },
    close = "Cerrar",
    peerMuted = "Micrófono apagado",
    waitingRoom = "Sala de espera",
    waitingForHost = "Esperando a un anfitrión",
    admit = "Admitir",
    deny = "Rechazar",
    remove = "Quitar",
    muteAll = "Silenciar a todos",
    waiting = "Esperando",
)

val RussianCalls = CallStrings(
    callTitle = { "Позвонить: $it" },
    preJoinBody = "Проверьте камеру и микрофон перед звонком.",
    dtxNotice = "При включённом микрофоне ретранслятор и наблюдатели сети видят, когда это соединение передаёт речь, но не то, что ты говоришь. Без Tor ретранслятор также видит твой IP. Твоя собственная сеть может видеть этот ритм даже с Tor. При выключенном микрофоне звук не отправляется.",
    cancel = "Отмена",
    callNow = "Позвонить",
    calling = { "Вызов: $it…" },
    incoming = { "Входящий звонок: $it" },
    kind = { if (it == CallKind.Voice) "Голосовой звонок" else "Видеозвонок" },
    accept = "Принять",
    decline = "Отклонить",
    inCallWith = { "Звонок: $it" },
    postQuantum = "Постквантовое шифрование",
    weakConnection = "Слабое соединение: качество видео снижено",
    serverSeesIp = "Сервер видит твой IP",
    viaTor = "Через Tor",
    you = "Ты",
    shareScreen = "Показать экран",
    stopSharing = "Остановить показ",
    mute = "Выключить микрофон",
    unmute = "Включить микрофон",
    cameraOff = "Выключить камеру",
    cameraOn = "Включить камеру",
    chat = "Чат",
    more = "Ещё",
    hangUp = "Завершить",
    ended = "Звонок завершён",
    lasted = { "Длительность $it" },
    close = "Закрыть",
    peerMuted = "Микрофон выключен",
    waitingRoom = "Комната ожидания",
    waitingForHost = "Ожидание ведущего",
    admit = "Допустить",
    deny = "Отклонить",
    remove = "Убрать",
    muteAll = "Отключить всем микрофон",
    waiting = "Ожидание",
)

val PolishCalls = CallStrings(
    callTitle = { "Zadzwoń: $it" },
    preJoinBody = "Sprawdź kamerę i mikrofon przed rozmową.",
    dtxNotice = "Gdy mikrofon jest włączony, przekaźnik i obserwatorzy sieci widzą, kiedy to połączenie przenosi mowę, nigdy to, co mówisz. Bez Tora przekaźnik widzi też twój adres IP. Twoja własna sieć może widzieć ten rytm nawet przy użyciu Tora. Wyłączony mikrofon nie wysyła dźwięku.",
    cancel = "Anuluj",
    callNow = "Zadzwoń",
    calling = { "Dzwonienie: $it…" },
    incoming = { "Dzwoni $it" },
    kind = { if (it == CallKind.Voice) "Połączenie głosowe" else "Połączenie wideo" },
    accept = "Odbierz",
    decline = "Odrzuć",
    inCallWith = { "Rozmowa: $it" },
    postQuantum = "Szyfrowanie postkwantowe",
    weakConnection = "Słabe połączenie: obniżona jakość wideo",
    serverSeesIp = "Serwer widzi twój IP",
    viaTor = "Przez Tor",
    you = "Ty",
    shareScreen = "Udostępnij ekran",
    stopSharing = "Zatrzymaj udostępnianie",
    mute = "Wycisz",
    unmute = "Włącz mikrofon",
    cameraOff = "Wyłącz kamerę",
    cameraOn = "Włącz kamerę",
    chat = "Czat",
    more = "Więcej opcji",
    hangUp = "Rozłącz",
    ended = "Połączenie zakończone",
    lasted = { "Trwało $it" },
    close = "Zamknij",
    peerMuted = "Mikrofon wyłączony",
    waitingRoom = "Poczekalnia",
    waitingForHost = "Oczekiwanie na gospodarza",
    admit = "Wpuść",
    deny = "Odrzuć",
    remove = "Usuń",
    muteAll = "Wycisz wszystkich",
    waiting = "Oczekiwanie",
)
