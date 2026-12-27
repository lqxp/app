package com.getqxchat.ui.i18n

/** The page of a group and the page that makes one. */
data class GroupPageStrings(
    val group: String,
    val members: String,
    val requests: String,
    val invite: String,
    val rights: String,
    val messages: String,
    val media: String,
    val leave: String,
    val waiting: (Int) -> String,
    val wantsToJoin: String,
    val role: String,
    val member: String,
    val inviteLink: String,
    val newLink: String,
    val slowMode: String,
    val invitePeople: String,
    /** On the row of a friend invited who has not joined yet. */
    val invited: String,
    /** Said once an invitation has gone, with the names. */
    val sentTo: (String) -> String,
    /** Making one. */
    val create: String,
    val creating: String,
    val giveName: String,
    val nameTooLong: String,
    val nameTooLongHow: String,
    val join: String,
    /** A poll being written, and keeping what one has. */
    val addAnswer: String,
    /** Where the owner looks for "Leave": the core lets no owner go. */
    val ownerStays: String,
    val removeAnswer: String,
    val oneAnswer: String,
    val severalAnswers: String,
    /** The core takes 300 bytes for the question, 100 for an answer, 1331 for the whole. */
    val tooLong: String,
    val keepAccount: String,
    val nicknameFor: (String) -> String,
    val keepNickname: String,
)

private val EnglishGroupPage = GroupPageStrings(
    group = "Group", members = "Members", requests = "Requests", invite = "Invite", rights = "Permissions", messages = "Messages", media = "Media", leave = "Leave",
    waiting = { "$it waiting" }, wantsToJoin = "Wants to join", role = "Role", member = "Member", inviteLink = "Invite link", newLink = "New link", slowMode = "Slow mode", invitePeople = "Invite people", invited = "Invitation sent", sentTo = { "Invitation sent to $it" },
    create = "Create the group", creating = "Creating the group…", giveName = "Give the group a name.", nameTooLong = "This name is too long.", nameTooLongHow = "64 bytes at most: accents and emoji count for more than one.", join = "Join a group",
    addAnswer = "Add an answer", ownerStays = "You own this group, so you cannot leave it.", removeAnswer = "Remove this answer", oneAnswer = "One answer", severalAnswers = "Several answers", tooLong = "Too long. Make it shorter.", keepAccount = "Keep my account", nicknameFor = { "Nickname for $it" }, keepNickname = "Keep this nickname",
)

private val FrenchGroupPage = GroupPageStrings(
    group = "Groupe", members = "Membres", requests = "Demandes", invite = "Inviter", rights = "Droits", messages = "Messages", media = "Médias", leave = "Quitter",
    waiting = { "$it en attente" }, wantsToJoin = "Veut rejoindre", role = "Rôle", member = "Membre", inviteLink = "Lien d’invitation", newLink = "Nouveau lien", slowMode = "Mode lent", invitePeople = "Inviter des personnes", invited = "Invitation envoyée", sentTo = { "Invitation envoyée à $it" },
    create = "Créer le groupe", creating = "Création du groupe…", giveName = "Donne un nom au groupe.", nameTooLong = "Ce nom est trop long.", nameTooLongHow = "64 octets au plus : un accent ou un emoji compte pour plus d’un.", join = "Rejoindre un groupe",
    addAnswer = "Ajouter une réponse", ownerStays = "Ce groupe est à toi : tu ne peux pas le quitter.", removeAnswer = "Retirer cette réponse", oneAnswer = "Une réponse", severalAnswers = "Plusieurs réponses", tooLong = "Trop long. Raccourcis un peu.", keepAccount = "Garder mon compte", nicknameFor = { "Surnom pour $it" }, keepNickname = "Garder ce surnom",
)

private val SpanishGroupPage = GroupPageStrings(
    group = "Grupo", members = "Miembros", requests = "Solicitudes", invite = "Invitar", rights = "Permisos", messages = "Mensajes", media = "Multimedia", leave = "Salir",
    waiting = { "$it en espera" }, wantsToJoin = "Quiere unirse", role = "Rol", member = "Miembro", inviteLink = "Enlace de invitación", newLink = "Nuevo enlace", slowMode = "Modo lento", invitePeople = "Invitar a personas", invited = "Invitación enviada", sentTo = { "Invitación enviada a $it" },
    create = "Crear el grupo", creating = "Creando el grupo…", giveName = "Ponle un nombre al grupo.", nameTooLong = "Este nombre es demasiado largo.", nameTooLongHow = "64 bytes como máximo: los acentos y los emojis cuentan por más de uno.", join = "Unirse a un grupo",
    addAnswer = "Añadir una respuesta", ownerStays = "Este grupo es tuyo: no puedes salir de él.", removeAnswer = "Quitar esta respuesta", oneAnswer = "Una respuesta", severalAnswers = "Varias respuestas", tooLong = "Demasiado largo. Acórtalo un poco.", keepAccount = "Conservar mi cuenta", nicknameFor = { "Apodo para $it" }, keepNickname = "Guardar este apodo",
)

private val RussianGroupPage = GroupPageStrings(
    group = "Группа", members = "Участники", requests = "Заявки", invite = "Пригласить", rights = "Права", messages = "Сообщения", media = "Медиа", leave = "Выйти",
    waiting = { "Ждут: $it" }, wantsToJoin = "Хочет вступить", role = "Роль", member = "Участник", inviteLink = "Ссылка-приглашение", newLink = "Новая ссылка", slowMode = "Медленный режим", invitePeople = "Пригласить людей", invited = "Приглашение отправлено", sentTo = { "Приглашение отправлено: $it" },
    create = "Создать группу", creating = "Создание группы…", giveName = "Дай группе название.", nameTooLong = "Это название слишком длинное.", nameTooLongHow = "Не больше 64 байт: русская буква занимает два, эмодзи ещё больше.", join = "Вступить в группу",
    addAnswer = "Добавить ответ", ownerStays = "Это твоя группа: выйти из неё нельзя.", removeAnswer = "Убрать этот ответ", oneAnswer = "Один ответ", severalAnswers = "Несколько ответов", tooLong = "Слишком длинно. Сократи немного.", keepAccount = "Оставить аккаунт", nicknameFor = { "Имя для контакта $it" }, keepNickname = "Сохранить имя",
)

private val PolishGroupPage = GroupPageStrings(
    group = "Grupa", members = "Członkowie", requests = "Prośby", invite = "Zaproś", rights = "Uprawnienia", messages = "Wiadomości", media = "Multimedia", leave = "Opuść",
    waiting = { "Czeka: $it" }, wantsToJoin = "Chce dołączyć", role = "Rola", member = "Członek", inviteLink = "Link z zaproszeniem", newLink = "Nowy link", slowMode = "Tryb powolny", invitePeople = "Zaproś osoby", invited = "Zaproszenie wysłane", sentTo = { "Zaproszenie wysłane: $it" },
    create = "Utwórz grupę", creating = "Tworzenie grupy…", giveName = "Nadaj grupie nazwę.", nameTooLong = "Ta nazwa jest za długa.", nameTooLongHow = "Najwyżej 64 bajty: polskie znaki i emoji liczą się za więcej niż jeden.", join = "Dołącz do grupy",
    addAnswer = "Dodaj odpowiedź", ownerStays = "To twoja grupa: nie możesz jej opuścić.", removeAnswer = "Usuń tę odpowiedź", oneAnswer = "Jedna odpowiedź", severalAnswers = "Kilka odpowiedzi", tooLong = "Za długie. Skróć trochę.", keepAccount = "Zachowaj konto", nicknameFor = { "Pseudonim dla: $it" }, keepNickname = "Zachowaj pseudonim",
)

val Strings.groupPage: GroupPageStrings
    get() = when {
        this === French -> FrenchGroupPage
        this === Spanish -> SpanishGroupPage
        this === Russian -> RussianGroupPage
        this === Polish -> PolishGroupPage
        else -> EnglishGroupPage
    }
