package com.getqxchat.ui.i18n

/** Verifying somebody, and the kept messages. */
data class VerifyStrings(
    val together: String,
    val togetherHow: (name: String) -> String,
    val togetherBoth: (name: String) -> String,
    val onThePhone: String,
    val readAloud: String,
    /** Over the two halves: each of the two reads four. */
    val readHalves: String,
    val youRead: String,
    val reads: (String) -> String,
    val eightWords: String,
    val aCode: String,
    val same: String,
    val different: String,
    val matchTitle: String,
    val matchBody: String,
    val differTitle: String,
    val differBody: String,
    val compareInPerson: String,
    /** The key changed: before sending. */
    val mayBeNew: (name: String) -> String,
    val sendAnyway: String,
    /** The kept messages. */
    val kept: String,
    val searchKept: String,
    /** Where a voice memo is, of its length. */
    val timeOf: (at: String, all: String) -> String,
)

private val EnglishVerify = VerifyStrings(
    together = "You are together", togetherHow = { "$it scans your code." }, togetherBoth = { "$it scans your code, then you scan theirs." }, onThePhone = "You are on the phone", readHalves = "Each of you reads four words aloud.", youRead = "You read", reads = { "$it reads" }, readAloud = "Read these words aloud. They must be the same on both sides.",
    eightWords = "Eight words to read", aCode = "A code to scan", same = "The same words", different = "Different words",
    matchTitle = "The words match", matchBody = "Nobody is intercepting your conversation.",
    differTitle = "The words are different", differBody = "Somebody may have slipped between you. Write nothing important here until you have compared your codes in person.",
    compareInPerson = "Compare in person", mayBeNew = { "$it may have a new phone. Somebody may also have slipped between you." }, sendAnyway = "Send anyway", kept = "Kept", searchKept = "Search the kept messages", timeOf = { at, all -> "$at of $all" },
)

private val FrenchVerify = VerifyStrings(
    together = "Côte à côte", togetherHow = { "$it scanne ton code." }, togetherBoth = { "$it scanne ton code, puis tu scannes le sien." }, onThePhone = "Au téléphone", readHalves = "Chacun lit ses quatre mots à voix haute.", youRead = "Tu lis", reads = { "$it lit" }, readAloud = "Lis ces mots à voix haute. Ils doivent être les mêmes des deux côtés.",
    eightWords = "Huit mots à lire", aCode = "Un code à scanner", same = "Les mêmes mots", different = "Des mots différents",
    matchTitle = "Les mots correspondent", matchBody = "Personne n’intercepte votre conversation.",
    differTitle = "Les mots sont différents", differBody = "Quelqu’un s’est peut-être glissé entre vous. N’écris rien d’important ici tant que les codes ne sont pas comparés en vrai.",
    compareInPerson = "Comparer en vrai", mayBeNew = { "$it a peut-être un nouveau téléphone. Quelqu’un s’est peut-être aussi glissé entre vous." }, sendAnyway = "Envoyer quand même", kept = "Gardés", searchKept = "Chercher dans les messages gardés", timeOf = { at, all -> "$at sur $all" },
)

private val SpanishVerify = VerifyStrings(
    together = "Estáis juntos", togetherHow = { "$it escanea tu código." }, togetherBoth = { "$it escanea tu código y luego tú el suyo." }, onThePhone = "Estáis al teléfono", readHalves = "Leed en voz alta cuatro palabras cada uno.", youRead = "Tú lees", reads = { "$it lee" }, readAloud = "Leed estas palabras en voz alta. Deben ser las mismas en los dos lados.",
    eightWords = "Ocho palabras para leer", aCode = "Un código para escanear", same = "Las mismas palabras", different = "Palabras distintas",
    matchTitle = "Las palabras coinciden", matchBody = "Nadie intercepta vuestra conversación.",
    differTitle = "Las palabras son distintas", differBody = "Puede que alguien se haya colado entre vosotros. No escribas nada importante aquí hasta que hayáis comparado los códigos en persona.",
    compareInPerson = "Comparar en persona", mayBeNew = { "Puede que $it tenga un teléfono nuevo. También puede que alguien se haya colado entre vosotros." }, sendAnyway = "Enviar de todos modos", kept = "Guardados", searchKept = "Buscar en los mensajes guardados", timeOf = { at, all -> "$at de $all" },
)

private val RussianVerify = VerifyStrings(
    together = "Рядом", togetherHow = { "$it сканирует твой код." }, togetherBoth = { "$it сканирует твой код, потом ты сканируешь код в ответ." }, onThePhone = "По телефону", readHalves = "Каждый читает вслух свои четыре слова.", youRead = "Ты читаешь", reads = { "$it читает" }, readAloud = "Прочитай эти слова вслух. С обеих сторон они должны совпадать.",
    eightWords = "Восемь слов вслух", aCode = "Код для сканирования", same = "Слова те же", different = "Слова разные",
    matchTitle = "Слова совпадают", matchBody = "Разговор никто не перехватывает.",
    differTitle = "Слова разные", differBody = "Возможно, кто-то встал между вами. Не пиши здесь ничего важного, пока не сравнишь коды при встрече.",
    compareInPerson = "Сравнить при встрече", mayBeNew = { "Возможно, у $it новый телефон. Возможно и то, что кто-то встал между вами." }, sendAnyway = "Всё равно отправить", kept = "Сохранённые", searchKept = "Искать в сохранённых", timeOf = { at, all -> "$at из $all" },
)

private val PolishVerify = VerifyStrings(
    together = "Jesteście razem", togetherHow = { "$it skanuje twój kod." }, togetherBoth = { "$it skanuje twój kod, potem ty skanujesz kod z drugiego telefonu." }, onThePhone = "Rozmawiacie przez telefon", readHalves = "Przeczytajcie na głos po cztery słowa.", youRead = "Ty czytasz", reads = { "$it czyta" }, readAloud = "Przeczytajcie te słowa na głos. Muszą być takie same po obu stronach.",
    eightWords = "Osiem słów do przeczytania", aCode = "Kod do zeskanowania", same = "Te same słowa", different = "Inne słowa",
    matchTitle = "Słowa się zgadzają", matchBody = "Nikt nie przechwytuje waszej rozmowy.",
    differTitle = "Słowa są inne", differBody = "Ktoś mógł wejść między was. Nie pisz tu nic ważnego, dopóki nie porównacie kodów osobiście.",
    compareInPerson = "Porównaj osobiście", mayBeNew = { "$it może mieć nowy telefon. Ktoś mógł też wejść między was." }, sendAnyway = "Wyślij mimo to", kept = "Zachowane", searchKept = "Szukaj w zachowanych", timeOf = { at, all -> "$at z $all" },
)

val Strings.verifying: VerifyStrings
    get() = when {
        this === French -> FrenchVerify
        this === Spanish -> SpanishVerify
        this === Russian -> RussianVerify
        this === Polish -> PolishVerify
        else -> EnglishVerify
    }
