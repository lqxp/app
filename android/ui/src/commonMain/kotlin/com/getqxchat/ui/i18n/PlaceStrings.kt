package com.getqxchat.ui.i18n

/** The places beside the chats: the calls, the people, the group's page, the search and the emoji panel. */
data class PlaceStrings(
    /** The calls, before there is one. */
    val noCall: String,
    val noCallHow: String,
    val startCall: String,
    val message: String,
    val today: String,
    /** The people. */
    val friends: String,
    val searchPeople: String,
    val nobodyNamed: String,
    /** The search. */
    val searchEverywhere: (chat: String) -> String,
    val found: (count: Int, more: Boolean) -> String,
    val place: (at: Int, total: String) -> String,
    val older: String,
    val newer: String,
    val again: String,
)

private val EnglishPlaces = PlaceStrings(
    noCall = "No calls yet",
    noCallHow = "Start a call from the top of a chat.",
    startCall = "Start a call",
    message = "Message",
    today = "Today",
    friends = "Friends",
    searchPeople = "Search",
    nobodyNamed = "No one with that name",
    searchEverywhere = { "Not only in $it" },
    found = { n, more -> "Results: $n${if (more) "+" else ""}" },
    place = { at, total -> "$at of $total" },
    older = "Older result",
    newer = "Newer result",
    again = "Search again",
)

private val FrenchPlaces = PlaceStrings(
    noCall = "Aucun appel pour l’instant",
    noCallHow = "Lance un appel depuis l’en-tête d’une discussion.",
    startCall = "Lancer un appel",
    message = "Message",
    today = "Aujourd’hui",
    friends = "Amis",
    searchPeople = "Rechercher",
    nobodyNamed = "Personne de ce nom",
    searchEverywhere = { "Pas seulement dans $it" },
    found = { n, more -> "Résultats : $n${if (more) "+" else ""}" },
    place = { at, total -> "$at sur $total" },
    older = "Résultat plus ancien",
    newer = "Résultat plus récent",
    again = "Relancer la recherche",
)

private val SpanishPlaces = PlaceStrings(
    noCall = "Aún no hay llamadas",
    noCallHow = "Inicia una llamada desde la parte superior de un chat.",
    startCall = "Iniciar una llamada",
    message = "Mensaje",
    today = "Hoy",
    friends = "Amigos",
    searchPeople = "Buscar",
    nobodyNamed = "Nadie con ese nombre",
    searchEverywhere = { "No solo en $it" },
    found = { n, more -> "Resultados: $n${if (more) "+" else ""}" },
    place = { at, total -> "$at de $total" },
    older = "Resultado anterior",
    newer = "Resultado siguiente",
    again = "Buscar otra vez",
)

private val RussianPlaces = PlaceStrings(
    noCall = "Звонков пока нет",
    noCallHow = "Начни звонок из верхней части чата.",
    startCall = "Начать звонок",
    message = "Сообщение",
    today = "Сегодня",
    friends = "Друзья",
    searchPeople = "Поиск",
    nobodyNamed = "Никого с таким именем",
    searchEverywhere = { "Не только в чате «$it»" },
    found = { n, more -> "Результаты: $n${if (more) "+" else ""}" },
    place = { at, total -> "$at из $total" },
    older = "Более старый результат",
    newer = "Более новый результат",
    again = "Искать снова",
)

private val PolishPlaces = PlaceStrings(
    noCall = "Brak połączeń",
    noCallHow = "Rozpocznij połączenie z góry czatu.",
    startCall = "Rozpocznij połączenie",
    message = "Wiadomość",
    today = "Dzisiaj",
    friends = "Znajomi",
    searchPeople = "Szukaj",
    nobodyNamed = "Nikogo o tym imieniu",
    searchEverywhere = { "Nie tylko w czacie $it" },
    found = { n, more -> "Wyniki: $n${if (more) "+" else ""}" },
    place = { at, total -> "$at z $total" },
    older = "Starszy wynik",
    newer = "Nowszy wynik",
    again = "Szukaj ponownie",
)

val Strings.places: PlaceStrings
    get() = when {
        this === French -> FrenchPlaces
        this === Spanish -> SpanishPlaces
        this === Russian -> RussianPlaces
        this === Polish -> PolishPlaces
        else -> EnglishPlaces
    }
