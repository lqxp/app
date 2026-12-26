package com.getqxchat.ui.i18n

/** The call screen and the layer that stays while something else is open. */
data class CallPageStrings(
    val rings: String,
    val calls: (name: String) -> String,
    val callsVideo: (name: String) -> String,
    val answer: String,
    val answerVideo: String,
    val withoutVideo: String,
    val you: String,
    val nobodyElse: String,
    val micBlocked: String,
    val youShare: String,
    val ended: String,
    val security: String,
    /** The page before the first call: one line a route, and the microphone's switch. */
    val directLine: (name: String) -> String,
    val directLineGroup: String,
    val torLine: String,
    val microphone: String,
    /** Under the waiting room's switch in a running call. */
    val fromNextCall: String,
)

private val EnglishCallPage = CallPageStrings(
    rings = "It’s ringing…", calls = { "$it is calling you" }, callsVideo = { "$it is calling you on video" }, answer = "Answer", answerVideo = "Answer with video", withoutVideo = "Without video", you = "You", nobodyElse = "Nobody else",
    micBlocked = "The microphone is blocked", youShare = "You are sharing your screen", ended = "Call ended.", security = "Security of this call",
    directLine = { "Fastest. The server sees your IP address, $it does not." }, directLineGroup = "Fastest. The server sees your IP address, the members do not.", torLine = "Slower. The server does not see your IP address.", microphone = "Microphone", fromNextCall = "From your next call.",
)

private val FrenchCallPage = CallPageStrings(
    rings = "Ça sonne…", calls = { "$it t’appelle" }, callsVideo = { "$it t’appelle en vidéo" }, answer = "Répondre", answerVideo = "Répondre en vidéo", withoutVideo = "Sans vidéo", you = "Toi", nobodyElse = "Personne d’autre",
    micBlocked = "Le micro est bloqué", youShare = "Tu partages ton écran", ended = "Appel terminé.", security = "Sécurité de cet appel",
    directLine = { "La plus rapide. Le serveur voit ton adresse IP, pas $it." }, directLineGroup = "La plus rapide. Le serveur voit ton adresse IP, pas les membres.", torLine = "Plus lent. Le serveur ne voit pas ton adresse IP.", microphone = "Micro", fromNextCall = "À partir de ton prochain appel.",
)

private val SpanishCallPage = CallPageStrings(
    rings = "Está sonando…", calls = { "$it te llama" }, callsVideo = { "$it te llama por vídeo" }, answer = "Responder", answerVideo = "Responder con vídeo", withoutVideo = "Sin vídeo", you = "Tú", nobodyElse = "Nadie más",
    micBlocked = "El micrófono está bloqueado", youShare = "Estás compartiendo tu pantalla", ended = "Llamada terminada.", security = "Seguridad de esta llamada",
    directLine = { "La más rápida. El servidor ve tu dirección IP, $it no." }, directLineGroup = "La más rápida. El servidor ve tu dirección IP, los miembros no.", torLine = "Más lenta. El servidor no ve tu dirección IP.", microphone = "Micrófono", fromNextCall = "Desde tu próxima llamada.",
)

private val RussianCallPage = CallPageStrings(
    rings = "Идут гудки…", calls = { "$it звонит тебе" }, callsVideo = { "$it звонит тебе по видео" }, answer = "Ответить", answerVideo = "Ответить с видео", withoutVideo = "Без видео", you = "Ты", nobodyElse = "Больше никого",
    micBlocked = "Микрофон заблокирован", youShare = "Ты показываешь свой экран", ended = "Звонок завершён.", security = "Безопасность звонка",
    directLine = { "Самый быстрый путь. Сервер видит твой IP-адрес, а $it нет." }, directLineGroup = "Самый быстрый путь. Сервер видит твой IP-адрес, а участники нет.", torLine = "Медленнее. Сервер не видит твой IP-адрес.", microphone = "Микрофон", fromNextCall = "Со следующего звонка.",
)

private val PolishCallPage = CallPageStrings(
    rings = "Dzwoni…", calls = { "$it dzwoni do ciebie" }, callsVideo = { "$it dzwoni do ciebie z wideo" }, answer = "Odbierz", answerVideo = "Odbierz z wideo", withoutVideo = "Bez wideo", you = "Ty", nobodyElse = "Nikogo więcej",
    micBlocked = "Mikrofon jest zablokowany", youShare = "Udostępniasz swój ekran", ended = "Rozmowa zakończona.", security = "Bezpieczeństwo tej rozmowy",
    directLine = { "Najszybsza. Serwer widzi twój adres IP, $it nie." }, directLineGroup = "Najszybsza. Serwer widzi twój adres IP, członkowie nie.", torLine = "Wolniejsza. Serwer nie widzi twojego adresu IP.", microphone = "Mikrofon", fromNextCall = "Od następnej rozmowy.",
)

val Strings.callPage: CallPageStrings
    get() = when {
        this === French -> FrenchCallPage
        this === Spanish -> SpanishCallPage
        this === Russian -> RussianCallPage
        this === Polish -> PolishCallPage
        else -> EnglishCallPage
    }
