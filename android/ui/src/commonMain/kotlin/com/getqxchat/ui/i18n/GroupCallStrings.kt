package com.getqxchat.ui.i18n

import com.getqxchat.ui.state.ScreenHint
import com.getqxchat.ui.state.ScreenPreset
import com.getqxchat.ui.state.ShareProblem

// Group calls and screen sharing in the app. Texts follow the
// web client's call.screen strings where they exist.
// Drafts for fr, es, ru and pl that need a native review.

data class GroupCallStrings(
    /** On the tile of a member whose call keys did not verify. */
    val mediaBlocked: String,
    /** Honest label while sharing: the app captures, but sends no screen yet. */
    val notSentYet: String,
    val sheetTitle: String,
    val quality: String,
    val preset: (ScreenPreset) -> String,
    val presetNote: (ScreenPreset) -> String,
    val optimiseFor: String,
    val hint: (ScreenHint) -> String,
    val hintNote: (ScreenHint) -> String,
    /** The system asks what to share (Android: the whole screen or one app). */
    val systemPicks: String,
    val start: String,
    val asking: String,
    val problem: (ShareProblem) -> String,
    val screenOf: (String) -> String,
    /** A member that gave itself no name. */
    val unnamed: String,
)

private fun presetName(p: ScreenPreset, native: String) = when (p) {
    ScreenPreset.P720 -> "720p · 30 fps"
    ScreenPreset.P1080 -> "1080p · 30 fps"
    ScreenPreset.P1080x60 -> "1080p · 60 fps"
    ScreenPreset.Native -> native
}

val EnglishGroupCall = GroupCallStrings(
    mediaBlocked = "Keys did not verify: nothing of theirs plays",
    notSentYet = "Only you see it for now: the app does not send screens yet.",
    sheetTitle = "Share your screen",
    quality = "Quality",
    preset = { presetName(it, "Native") },
    presetNote = {
        when (it) {
            ScreenPreset.P720 -> "Lightest on the connection"
            ScreenPreset.P1080 -> "Good for most screens"
            ScreenPreset.P1080x60 -> "Smoother motion"
            ScreenPreset.Native -> "The source’s own size"
        }
    },
    optimiseFor = "Optimise for",
    hint = { if (it == ScreenHint.Text) "Text" else "Motion" },
    hintNote = {
        if (it == ScreenHint.Text) "Keeps text sharp. On a slow link the frame rate drops first."
        else "Keeps movement smooth. On a slow link the picture gets softer first."
    },
    systemPicks = "Your system then asks what to share.",
    start = "Start sharing",
    asking = "Waiting for your system’s answer…",
    problem = {
        when (it) {
            ShareProblem.Refused -> "The server has no room for a shared screen right now. Try again in a moment."
            ShareProblem.Denied -> "Screen capture was not allowed. Try again and allow it."
            ShareProblem.Failed -> "Your screen could not be shared."
            ShareProblem.Lost -> "Sharing stopped from outside the app. Share again when you are ready."
        }
    },
    screenOf = { "$it’s screen" },
    unnamed = "Member",
)

val FrenchGroupCall = GroupCallStrings(
    mediaBlocked = "Clés non vérifiées : rien de cette personne n’est lu",
    notSentYet = "Personne d’autre ne le voit pour l’instant : l’application n’envoie pas encore d’écran.",
    sheetTitle = "Partager ton écran",
    quality = "Qualité",
    preset = { presetName(it, "Natif") },
    presetNote = {
        when (it) {
            ScreenPreset.P720 -> "Ménage la connexion"
            ScreenPreset.P1080 -> "Convient à la plupart des écrans"
            ScreenPreset.P1080x60 -> "Mouvement plus fluide"
            ScreenPreset.Native -> "La taille de la source"
        }
    },
    optimiseFor = "Optimiser pour",
    hint = { if (it == ScreenHint.Text) "Texte" else "Mouvement" },
    hintNote = {
        if (it == ScreenHint.Text) "Garde le texte net. Sur une connexion lente, le nombre d’images baisse d’abord."
        else "Garde le mouvement fluide. Sur une connexion lente, l’image devient d’abord moins nette."
    },
    systemPicks = "Ton système te demande ensuite quoi partager.",
    start = "Démarrer le partage",
    asking = "En attente de la réponse du système…",
    problem = {
        when (it) {
            ShareProblem.Refused -> "Le serveur n’a pas de place pour un partage d’écran pour l’instant. Réessaie dans un instant."
            ShareProblem.Denied -> "La capture d’écran n’a pas été autorisée. Réessaie et autorise-la."
            ShareProblem.Failed -> "Ton écran n’a pas pu être partagé."
            ShareProblem.Lost -> "Le partage a été arrêté hors de l’application. Partage à nouveau quand tu veux."
        }
    },
    screenOf = { "Écran de $it" },
    unnamed = "Membre",
)

val SpanishGroupCall = GroupCallStrings(
    mediaBlocked = "Claves sin verificar: no se reproduce nada suyo",
    notSentYet = "Por ahora solo lo ves tú: la aplicación aún no envía pantallas.",
    sheetTitle = "Compartir tu pantalla",
    quality = "Calidad",
    preset = { presetName(it, "Nativa") },
    presetNote = {
        when (it) {
            ScreenPreset.P720 -> "Ligera para la conexión"
            ScreenPreset.P1080 -> "Buena para la mayoría de pantallas"
            ScreenPreset.P1080x60 -> "Movimiento más fluido"
            ScreenPreset.Native -> "El tamaño propio de la fuente"
        }
    },
    optimiseFor = "Optimizar para",
    hint = { if (it == ScreenHint.Text) "Texto" else "Movimiento" },
    hintNote = {
        if (it == ScreenHint.Text) "Mantiene el texto nítido. Con una conexión lenta, primero baja la tasa de fotogramas."
        else "Mantiene el movimiento fluido. Con una conexión lenta, primero se suaviza la imagen."
    },
    systemPicks = "Después tu sistema pregunta qué compartir.",
    start = "Empezar a compartir",
    asking = "Esperando la respuesta del sistema…",
    problem = {
        when (it) {
            ShareProblem.Refused -> "El servidor no tiene sitio para una pantalla compartida ahora. Inténtalo de nuevo en un momento."
            ShareProblem.Denied -> "No se permitió la captura de pantalla. Vuelve a intentarlo y permítela."
            ShareProblem.Failed -> "No se pudo compartir tu pantalla."
            ShareProblem.Lost -> "Se dejó de compartir desde fuera de la aplicación. Comparte de nuevo cuando quieras."
        }
    },
    screenOf = { "Pantalla de $it" },
    unnamed = "Miembro",
)

val RussianGroupCall = GroupCallStrings(
    mediaBlocked = "Ключи не прошли проверку: ничего от участника не воспроизводится",
    notSentYet = "Пока это видишь только ты: приложение ещё не отправляет экран.",
    sheetTitle = "Показать экран",
    quality = "Качество",
    preset = { presetName(it, "Исходное") },
    presetNote = {
        when (it) {
            ScreenPreset.P720 -> "Меньше нагружает связь"
            ScreenPreset.P1080 -> "Подходит для большинства экранов"
            ScreenPreset.P1080x60 -> "Плавнее движение"
            ScreenPreset.Native -> "Размер самого источника"
        }
    },
    optimiseFor = "Оптимизировать для",
    hint = { if (it == ScreenHint.Text) "Текст" else "Движение" },
    hintNote = {
        if (it == ScreenHint.Text) "Текст остаётся чётким. При медленной связи сначала падает частота кадров."
        else "Движение остаётся плавным. При медленной связи сначала теряется чёткость."
    },
    systemPicks = "Затем система спросит, что показать.",
    start = "Начать показ",
    asking = "Ждём ответа системы…",
    problem = {
        when (it) {
            ShareProblem.Refused -> "Сейчас на сервере нет места для показа экрана. Попробуй ещё раз чуть позже."
            ShareProblem.Denied -> "Захват экрана не разрешён. Попробуй снова и разреши его."
            ShareProblem.Failed -> "Не удалось показать твой экран."
            ShareProblem.Lost -> "Показ остановлен вне приложения. Начни снова, когда захочешь."
        }
    },
    screenOf = { "Экран: $it" },
    unnamed = "Участник",
)

val PolishGroupCall = GroupCallStrings(
    mediaBlocked = "Klucze niezweryfikowane: nic od tej osoby nie jest odtwarzane",
    notSentYet = "Na razie widzisz to tylko Ty: aplikacja jeszcze nie wysyła ekranu.",
    sheetTitle = "Udostępnij ekran",
    quality = "Jakość",
    preset = { presetName(it, "Natywna") },
    presetNote = {
        when (it) {
            ScreenPreset.P720 -> "Oszczędza łącze"
            ScreenPreset.P1080 -> "Dobra dla większości ekranów"
            ScreenPreset.P1080x60 -> "Płynniejszy ruch"
            ScreenPreset.Native -> "Rozmiar samego źródła"
        }
    },
    optimiseFor = "Optymalizuj pod",
    hint = { if (it == ScreenHint.Text) "Tekst" else "Ruch" },
    hintNote = {
        if (it == ScreenHint.Text) "Tekst pozostaje ostry. Przy wolnym łączu najpierw spada liczba klatek."
        else "Ruch pozostaje płynny. Przy wolnym łączu najpierw traci ostrość obraz."
    },
    systemPicks = "Potem system zapyta, co udostępnić.",
    start = "Zacznij udostępniać",
    asking = "Czekamy na odpowiedź systemu…",
    problem = {
        when (it) {
            ShareProblem.Refused -> "Serwer nie ma teraz miejsca na udostępniony ekran. Spróbuj za chwilę."
            ShareProblem.Denied -> "Nie zezwolono na przechwytywanie ekranu. Spróbuj ponownie i zezwól."
            ShareProblem.Failed -> "Nie udało się udostępnić ekranu."
            ShareProblem.Lost -> "Udostępnianie zatrzymano poza aplikacją. Udostępnij ponownie, gdy chcesz."
        }
    },
    screenOf = { "Ekran: $it" },
    unnamed = "Uczestnik",
)
