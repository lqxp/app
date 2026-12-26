package com.getqxchat.ui.i18n

// group rows: the calls switch, the invite link preview, the member
// search, answering every request at once and the badges a group sees.
// Drafts for fr, es, ru and pl that need a native review.

data class GroupRestStrings(
    val calls: String,
    val callsNote: String,
    val classic: String,
    val community: String,
    val approvalNeeded: String,
    val direct: String,
    val until: (String) -> String,
    val search: String,
    val noMatch: String,
    val acceptAll: String,
    val denyAll: String,
    val badges: String,
    val badgesNote: String,
    val callsAdminsOnly: String,
    val callsAdminsOnlyNote: String,
    val listCheck: String,
    val listCheckNote: String,
    val listCheckExplain: String,
    val listCheckEpoch: (Long) -> String,
)

private val EnglishGroupRest = GroupRestStrings(
    calls = "Group calls",
    callsNote = "Off: nobody can start a call here or join the group’s voice room.",
    classic = "Classic", community = "Community",
    approvalNeeded = "An admin accepts each request",
    direct = "You join as soon as you ask",
    until = { "Link works until $it" },
    search = "Search members", noMatch = "No member with this name.",
    acceptAll = "Accept all", denyAll = "Decline all",
    badges = "Badges this group sees",
    badgesNote = "Two at most. Only this group sees them, tied to your name here.",
    callsAdminsOnly = "Only admins start calls",
    callsAdminsOnlyNote = "On: only the owner and the admins can start a call or open the voice room. Everyone can still answer.",
    listCheck = "Check the member list", listCheckNote = "Compare 6 words with other members.",
    listCheckExplain = "Read these 6 words aloud with other members, in person or on a call. The same words mean your apps see the same people and the same devices in this group. Other words mean someone sees a member or a device you do not: tell an admin before you share anything sensitive.",
    listCheckEpoch = { "Group version $it. The words change when someone joins or leaves, so compare them at the same version." },
)

private val FrenchGroupRest = GroupRestStrings(
    calls = "Appels de groupe",
    callsNote = "Désactivés : personne ne peut lancer d’appel ici ni rejoindre le salon vocal du groupe.",
    classic = "Classique", community = "Communauté",
    approvalNeeded = "Un admin accepte chaque demande",
    direct = "Tu rejoins dès que tu le demandes",
    until = { "Lien valable jusqu’au $it" },
    search = "Chercher un membre", noMatch = "Aucun membre avec ce nom.",
    acceptAll = "Tout accepter", denyAll = "Tout refuser",
    badges = "Badges que voit ce groupe",
    badgesNote = "Deux au plus. Seul ce groupe les voit, liés à ton nom ici.",
    callsAdminsOnly = "Seuls les admins lancent les appels",
    callsAdminsOnlyNote = "Activé : seuls le propriétaire et les admins peuvent lancer un appel ou ouvrir le salon vocal. Tout le monde peut toujours répondre.",
    listCheck = "Vérifier la liste des membres", listCheckNote = "Compare 6 mots avec d’autres membres.",
    listCheckExplain = "Lis ces 6 mots à voix haute avec d’autres membres, en personne ou pendant un appel. Les mêmes mots veulent dire que vos applis voient les mêmes personnes et les mêmes appareils dans ce groupe. D’autres mots veulent dire que quelqu’un voit un membre ou un appareil que tu ne vois pas : préviens un admin avant de partager quoi que ce soit de sensible.",
    listCheckEpoch = { "Version $it du groupe. Les mots changent quand quelqu’un arrive ou part : compare-les à la même version." },
)

private val SpanishGroupRest = GroupRestStrings(
    calls = "Llamadas de grupo",
    callsNote = "Desactivadas: nadie puede iniciar una llamada aquí ni entrar en la sala de voz del grupo.",
    classic = "Clásico", community = "Comunidad",
    approvalNeeded = "Un admin acepta cada solicitud",
    direct = "Entras en cuanto lo pides",
    until = { "El enlace funciona hasta el $it" },
    search = "Buscar miembros", noMatch = "Ningún miembro con este nombre.",
    acceptAll = "Aceptar todas", denyAll = "Rechazar todas",
    badges = "Insignias que ve este grupo",
    badgesNote = "Dos como máximo. Solo este grupo las ve, ligadas a tu nombre aquí.",
    callsAdminsOnly = "Solo los admins inician llamadas",
    callsAdminsOnlyNote = "Activado: solo el propietario y los admins pueden iniciar una llamada o abrir la sala de voz. Todos pueden seguir respondiendo.",
    listCheck = "Comprobar la lista de miembros", listCheckNote = "Compara 6 palabras con otros miembros.",
    listCheckExplain = "Lee estas 6 palabras en voz alta con otros miembros, en persona o en una llamada. Las mismas palabras significan que vuestras apps ven las mismas personas y los mismos dispositivos en este grupo. Otras palabras significan que alguien ve un miembro o un dispositivo que tú no ves: avisa a un admin antes de compartir algo delicado.",
    listCheckEpoch = { "Versión $it del grupo. Las palabras cambian cuando alguien entra o sale: compáralas en la misma versión." },
)

private val RussianGroupRest = GroupRestStrings(
    calls = "Групповые звонки",
    callsNote = "Выключены: здесь никто не может начать звонок или войти в голосовую комнату группы.",
    classic = "Обычная", community = "Сообщество",
    approvalNeeded = "Админ принимает каждую заявку",
    direct = "Ты войдёшь сразу после запроса",
    until = { "Ссылка действует до $it" },
    search = "Поиск участников", noMatch = "Нет участника с таким именем.",
    acceptAll = "Принять всех", denyAll = "Отклонить всех",
    badges = "Значки, которые видит группа",
    badgesNote = "Не больше двух. Их видит только эта группа, рядом с твоим именем здесь.",
    callsAdminsOnly = "Звонки начинают только админы",
    callsAdminsOnlyNote = "Включено: начать звонок или открыть голосовую комнату могут только владелец и админы. Ответить по-прежнему может каждый.",
    listCheck = "Проверить список участников", listCheckNote = "Сравни 6 слов с другими участниками.",
    listCheckExplain = "Прочитай эти 6 слов вслух с другими участниками, лично или во время звонка. Одинаковые слова значат, что твои приложения видят в этой группе одних и тех же людей и одни и те же устройства. Другие слова значат, что кто-то видит участника или устройство, которых не видишь ты: сообщи админу, прежде чем делиться чем-то важным.",
    listCheckEpoch = { "Версия группы $it. Слова меняются, когда кто-то входит или выходит, поэтому сравнивай их на одной версии." },
)

private val PolishGroupRest = GroupRestStrings(
    calls = "Połączenia grupowe",
    callsNote = "Wyłączone: nikt nie może tu zacząć połączenia ani wejść do pokoju głosowego grupy.",
    classic = "Klasyczna", community = "Społeczność",
    approvalNeeded = "Admin akceptuje każdą prośbę",
    direct = "Dołączasz od razu po prośbie",
    until = { "Link działa do $it" },
    search = "Szukaj członków", noMatch = "Brak członka o tej nazwie.",
    acceptAll = "Akceptuj wszystkich", denyAll = "Odrzuć wszystkich",
    badges = "Odznaki widoczne dla grupy",
    badgesNote = "Najwyżej dwie. Widzi je tylko ta grupa, przy twojej nazwie tutaj.",
    callsAdminsOnly = "Połączenia zaczynają tylko admini",
    callsAdminsOnlyNote = "Włączone: tylko właściciel i admini mogą zacząć połączenie lub otworzyć pokój głosowy. Odebrać nadal może każdy.",
    listCheck = "Sprawdź listę członków", listCheckNote = "Porównaj 6 słów z innymi członkami.",
    listCheckExplain = "Przeczytajcie na głos te 6 słów z innymi członkami, osobiście lub podczas połączenia. Te same słowa znaczą, że wasze aplikacje widzą w tej grupie tych samych ludzi i te same urządzenia. Inne słowa znaczą, że ktoś widzi członka lub urządzenie, których ty nie widzisz: powiedz adminowi, zanim udostępnisz coś poufnego.",
    listCheckEpoch = { "Wersja grupy $it. Słowa zmieniają się, gdy ktoś dołącza lub odchodzi, więc porównujcie je przy tej samej wersji." },
)

/** The group strings of a language, beside [Strings] so no language object gains a field. */
val Strings.groupRest: GroupRestStrings
    get() = when {
        this === French -> FrenchGroupRest
        this === Spanish -> SpanishGroupRest
        this === Russian -> RussianGroupRest
        this === Polish -> PolishGroupRest
        else -> EnglishGroupRest
    }
