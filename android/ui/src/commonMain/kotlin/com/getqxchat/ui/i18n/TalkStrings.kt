package com.getqxchat.ui.i18n

/** The conversation page: who can read, its states, a message's menu and the questions before what cannot be undone. */
data class TalkStrings(
    /** True of every chat. */
    val introServer: String,
    /** True only once the keys were compared: before that somebody could stand in the middle. */
    val introOnly: (String) -> String,
    val verified: String,
    val blocked: String,
    val keyChanged: String,
    val offline: String,
    val blockedNotice: (String) -> String,
    val searchHere: String,
    val delete: String,
    val deleteForAll: String,
    val deleteForGroup: String,
    /** The short button beside "for everyone". */
    val deleteHere: String,
    val deleteHereOnly: String,
    val askContact: (String) -> String,
    val askGroup: String,
    val staysWith: (String) -> String,
    val staysWithGroup: String,
    val closePollBody: String,
    val cancelEdit: String,
    val saveEdit: String,
    val actions: String,
    val moreReactions: String,
    val openPhoto: String,
    val original: String,
    val removeTitle: (String) -> String,
    val removeBody: String,
    val banTitle: (String) -> String,
    val banBody: String,
    val updateNeeded: String,
    val timerChanged: String,
    val percent: (Int) -> String,
    val verifyName: (String) -> String,
)

val EnglishTalk = TalkStrings(
    introServer = "The server cannot read these messages.",
    introOnly = { "Only you and $it can read these messages. Not even the server." },
    verified = "verified", blocked = "blocked", keyChanged = "Key changed",
    offline = "You are offline. Your messages will leave when the network is back.",
    blockedNotice = { "You blocked $it. Their messages are deleted unread." },
    searchHere = "Search this chat",
    delete = "Delete", deleteForAll = "Delete for everyone", deleteForGroup = "Delete for the group", deleteHere = "On this device", deleteHereOnly = "Delete on this device",
    askContact = { "$it’s app is asked to erase it. It may already have been read or copied." },
    askGroup = "Each member’s app is asked to erase it. Somebody may already have read or copied it. The group’s log keeps a line.",
    staysWith = { "It stays with $it and on your other devices." },
    staysWithGroup = "It stays with the members and on your other devices.",
    closePollBody = "Votes will no longer count. This is final.",
    cancelEdit = "Cancel the edit", saveEdit = "Save the edit", actions = "Message actions", moreReactions = "More reactions", openPhoto = "Open the photo", original = "Original",
    removeTitle = { "Remove $it?" }, removeBody = "This person stops receiving the group’s messages and keeps those already received.",
    banTitle = { "Ban $it?" }, banBody = "This person leaves the group, stops receiving its messages and keeps those already received. An admin has to lift the ban before they can come back.",
    updateNeeded = "This version of QxChat cannot do this. Update the app.",
    timerChanged = "The disappearing-message timer changed", percent = { "$it%" },
    verifyName = { "Verify $it" },
)

val FrenchTalk = TalkStrings(
    introServer = "Le serveur ne peut pas lire ces messages.",
    introOnly = { "Il n’y a que toi et $it pour lire ces messages. Pas même le serveur." },
    verified = "vérifié", blocked = "bloqué", keyChanged = "Clé modifiée",
    offline = "Tu es hors ligne. Tes messages partiront au retour du réseau.",
    blockedNotice = { "Tu as bloqué $it. Ses messages sont supprimés sans être lus." },
    searchHere = "Rechercher dans la discussion",
    delete = "Supprimer", deleteForAll = "Supprimer pour tous", deleteForGroup = "Supprimer pour le groupe", deleteHere = "Sur cet appareil", deleteHereOnly = "Supprimer sur cet appareil",
    askContact = { "On demande à l’app de $it de l’effacer. Il a peut-être déjà été lu ou copié." },
    askGroup = "On demande à l’app de chaque membre de l’effacer. Quelqu’un l’a peut-être déjà lu ou copié. Le journal du groupe en garde une ligne.",
    staysWith = { "Il reste chez $it et sur tes autres appareils." },
    staysWithGroup = "Il reste chez les membres et sur tes autres appareils.",
    closePollBody = "Les votes ne compteront plus. C’est définitif.",
    cancelEdit = "Annuler la modification", saveEdit = "Enregistrer la modification", actions = "Actions du message", moreReactions = "Plus de réactions", openPhoto = "Ouvrir la photo", original = "Original",
    removeTitle = { "Retirer $it ?" }, removeBody = "Cette personne ne recevra plus les messages du groupe et garde ceux déjà reçus.",
    banTitle = { "Bannir $it ?" }, banBody = "Cette personne quitte le groupe, ne recevra plus ses messages et garde ceux déjà reçus. Un admin devra lever le bannissement pour qu’elle revienne.",
    updateNeeded = "Cette version de QxChat ne sait pas faire cela. Mets l’application à jour.",
    timerChanged = "Le délai des messages éphémères a changé", percent = { "$it %" },
    verifyName = { "Vérifier $it" },
)

val SpanishTalk = TalkStrings(
    introServer = "El servidor no puede leer estos mensajes.",
    introOnly = { "Solo tú y $it podéis leer estos mensajes. Ni siquiera el servidor." },
    verified = "verificado", blocked = "bloqueado", keyChanged = "Clave cambiada",
    offline = "Estás sin conexión. Tus mensajes saldrán cuando vuelva la red.",
    blockedNotice = { "Has bloqueado a $it. Sus mensajes se borran sin leerse." },
    searchHere = "Buscar en este chat",
    delete = "Eliminar", deleteForAll = "Eliminar para todos", deleteForGroup = "Eliminar para el grupo", deleteHere = "En este dispositivo", deleteHereOnly = "Eliminar en este dispositivo",
    askContact = { "Se pide a la app de $it que lo borre. Puede que ya se haya leído o copiado." },
    askGroup = "Se pide a la app de cada miembro que lo borre. Puede que alguien ya lo haya leído o copiado. El registro del grupo guarda una línea.",
    staysWith = { "Se queda con $it y en tus otros dispositivos." },
    staysWithGroup = "Se queda con los miembros y en tus otros dispositivos.",
    closePollBody = "Los votos ya no contarán. Es definitivo.",
    cancelEdit = "Cancelar la edición", saveEdit = "Guardar la edición", actions = "Acciones del mensaje", moreReactions = "Más reacciones", openPhoto = "Abrir la foto", original = "Original",
    removeTitle = { "¿Sacar a $it?" }, removeBody = "Esta persona dejará de recibir los mensajes del grupo y conserva los ya recibidos.",
    banTitle = { "¿Expulsar a $it?" }, banBody = "Esta persona sale del grupo, deja de recibir sus mensajes y conserva los ya recibidos. Un admin tendrá que levantar la expulsión para que vuelva.",
    updateNeeded = "Esta versión de QxChat no puede hacerlo. Actualiza la aplicación.",
    timerChanged = "Cambió el tiempo de los mensajes temporales", percent = { "$it %" },
    verifyName = { "Verificar a $it" },
)

val RussianTalk = TalkStrings(
    introServer = "Сервер не может прочитать эти сообщения.",
    introOnly = { "Только ты и $it можете читать эти сообщения. Даже сервер не может." },
    verified = "проверено", blocked = "заблокировано", keyChanged = "Ключ изменён",
    offline = "Нет сети. Твои сообщения уйдут, когда она появится.",
    blockedNotice = { "Контакт $it заблокирован. Сообщения удаляются непрочитанными." },
    searchHere = "Поиск в чате",
    delete = "Удалить", deleteForAll = "Удалить у всех", deleteForGroup = "Удалить для группы", deleteHere = "На этом устройстве", deleteHereOnly = "Удалить на этом устройстве",
    askContact = { "Приложение $it получит просьбу стереть его. Возможно, его уже прочитали или скопировали." },
    askGroup = "Приложение каждого участника получит просьбу стереть его. Возможно, его уже прочитали или скопировали. В журнале группы останется строка.",
    staysWith = { "Оно останется у $it и на других твоих устройствах." },
    staysWithGroup = "Оно останется у участников и на других твоих устройствах.",
    closePollBody = "Голоса больше не будут учитываться. Это окончательно.",
    cancelEdit = "Отменить правку", saveEdit = "Сохранить правку", actions = "Действия с сообщением", moreReactions = "Другие реакции", openPhoto = "Открыть фото", original = "Исходный текст",
    removeTitle = { "Исключить $it?" }, removeBody = "Этот участник больше не будет получать сообщения группы, но сохранит уже полученные.",
    banTitle = { "Заблокировать $it в группе?" }, banBody = "Этот участник покинет группу, перестанет получать её сообщения и сохранит уже полученные. Чтобы вернуться, нужно, чтобы админ снял блокировку.",
    updateNeeded = "Эта версия QxChat так не умеет. Обнови приложение.",
    timerChanged = "Изменился срок исчезающих сообщений", percent = { "$it %" },
    verifyName = { "Проверить: $it" },
)

val PolishTalk = TalkStrings(
    introServer = "Serwer nie może odczytać tych wiadomości.",
    introOnly = { "Tylko ty i $it możecie czytać te wiadomości. Nawet serwer nie może." },
    verified = "zweryfikowano", blocked = "zablokowano", keyChanged = "Klucz zmieniony",
    offline = "Brak sieci. Twoje wiadomości wyjdą, gdy wróci.",
    blockedNotice = { "Kontakt $it jest zablokowany. Wiadomości są usuwane bez czytania." },
    searchHere = "Szukaj w czacie",
    delete = "Usuń", deleteForAll = "Usuń u wszystkich", deleteForGroup = "Usuń dla grupy", deleteHere = "Na tym urządzeniu", deleteHereOnly = "Usuń na tym urządzeniu",
    askContact = { "Aplikacja $it dostanie prośbę o jej usunięcie. Mogła już zostać przeczytana lub skopiowana." },
    askGroup = "Aplikacja każdego członka dostanie prośbę o jej usunięcie. Ktoś mógł ją już przeczytać lub skopiować. W dzienniku grupy zostanie wpis.",
    staysWith = { "Zostaje u $it i na twoich innych urządzeniach." },
    staysWithGroup = "Zostaje u członków i na twoich innych urządzeniach.",
    closePollBody = "Głosy nie będą już liczone. To ostateczne.",
    cancelEdit = "Anuluj edycję", saveEdit = "Zapisz edycję", actions = "Działania na wiadomości", moreReactions = "Więcej reakcji", openPhoto = "Otwórz zdjęcie", original = "Oryginał",
    removeTitle = { "Usunąć $it?" }, removeBody = "Ta osoba przestanie otrzymywać wiadomości grupy i zachowa już otrzymane.",
    banTitle = { "Zbanować $it?" }, banBody = "Ta osoba opuszcza grupę, przestaje otrzymywać jej wiadomości i zachowuje już otrzymane. Aby wróciła, admin musi zdjąć bana.",
    updateNeeded = "Ta wersja QxChat tego nie potrafi. Zaktualizuj aplikację.",
    timerChanged = "Zmieniono czas znikających wiadomości", percent = { "$it%" },
    verifyName = { "Zweryfikuj: $it" },
)

val Strings.talk: TalkStrings
    get() = when {
        this === French -> FrenchTalk
        this === Spanish -> SpanishTalk
        this === Russian -> RussianTalk
        this === Polish -> PolishTalk
        else -> EnglishTalk
    }
