package com.getqxchat.ui.i18n

import com.getqxchat.ui.core.CoreFailure
import com.getqxchat.ui.state.ChatFilter
import com.getqxchat.ui.state.CheckupStep
import com.getqxchat.ui.state.ReportState
import com.getqxchat.ui.state.RegistrationMode

// Chat list filters, the settings home (checkup, log out) and server admin.
// Drafts for fr, es, ru and pl that need a native review.

data class HomeStrings(
    val chatFilter: (ChatFilter) -> String,
    val draft: String,
    val searchSettings: String,
    val noSettingFound: String,
    val checkupTitle: String,
    val checkupProgress: (done: Int, total: Int) -> String,
    val checkupNext: (String) -> String,
    val checkupStep: (CheckupStep) -> String,
    val logOut: String,
    val logOutTitle: String,
    val logOutBody: String,
    val logOutConfirm: String,
    val cancel: String,
    val admin: String,
    val adminTabs: List<String>,
    val operatorKey: (String) -> String,
    val updated: (String) -> String,
    val accounts: String,
    val liveConnections: String,
    val depositsPerMinute: String,
    val refused: (Int) -> String,
    val storage: String,
    val last24h: String,
    val health: String,
    val checkpoints: String,
    val witnesses: (Int, Int) -> String,
    val authRefusals: String,
    val registration: String,
    val registrationName: (RegistrationMode) -> String,
    val createInvites: String,
    val revokeAll: String,
    val limits: String,
    val channels: String,
    val appendEntry: String,
    val retractionNote: String,
    val reports: String,
    val reportState: (ReportState) -> String,
    val assignToMe: String,
    val resolve: String,
    val reporterNote: String,
    val badgeCatalogue: String,
    val maintenance: String,
    val maintenanceNote: String,
    val adminLog: String,
    val verifyChain: String,
    val neverShown: String,
    // Badge grants, worded as the web client's.
    val adminConnectHint: String,
    val adminUrl: String,
    val adminKey: String,
    val adminKeyHint: String,
    val adminConnect: String,
    val accountBadges: String,
    val accountBadgesHint: String,
    val open: String,
    val login: String,
    val loginHint: String,
    val lookUp: String,
    val badgesOf: (String) -> String,
    val noBadge: String,
    val revoke: String,
    val grantBadge: String,
    val grant: String,
    val allHeld: String,
    val adminFailure: (CoreFailure) -> String,
)

val EnglishHome = HomeStrings(
    searchSettings = "Search settings",
    noSettingFound = "No setting matches.",
    chatFilter = { when (it) { ChatFilter.All -> "All"; ChatFilter.Unread -> "Unread"; ChatFilter.Groups -> "Groups" } },
    draft = "Draft:",
    checkupTitle = "Security checkup",
    checkupProgress = { d, t -> "$d of $t done" },
    checkupNext = { "$it next" },
    checkupStep = {
        when (it) {
            CheckupStep.RecoveryWords -> "Write down your recovery words"
            CheckupStep.AppLock -> "Lock the app"
            CheckupStep.VerifyContact -> "Verify a contact"
            CheckupStep.Backup -> "Back up your account"
            CheckupStep.Devices -> "Review your devices"
        }
    },
    logOut = "Log out",
    logOutTitle = "Log out of this device?",
    logOutBody = "Your messages, contacts and keys are removed from this device. To sign in again you need your login and password, or your 24 recovery words. Your other devices keep working.",
    logOutConfirm = "Log out",
    cancel = "Cancel",
    admin = "Server admin",
    adminTabs = listOf("Overview", "Access", "Channels", "Reports", "Server"),
    operatorKey = { "Signed in with operator key $it" },
    updated = { "Updated $it" },
    accounts = "Accounts",
    liveConnections = "Live connections",
    depositsPerMinute = "Deposits per minute",
    refused = { "$it refused" },
    storage = "Storage",
    last24h = "Last 24 hours",
    health = "Health",
    checkpoints = "Feed checkpoints",
    witnesses = { n, total -> "Witnesses: $n of $total cosigned" },
    authRefusals = "Admin sign-in refusals",
    registration = "Registration",
    registrationName = { when (it) { RegistrationMode.Open -> "Open"; RegistrationMode.InviteOnly -> "Invite only"; RegistrationMode.Closed -> "Closed" } },
    createInvites = "Create invites",
    revokeAll = "Revoke all",
    limits = "Limits in force",
    channels = "Public channels",
    appendEntry = "Append signed entry",
    retractionNote = "A post leaves the channel only through a retraction signed with the offline root key.",
    reports = "Reports",
    reportState = { when (it) { ReportState.Open -> "Open"; ReportState.Assigned -> "Assigned"; ReportState.Resolved -> "Resolved" } },
    assignToMe = "Assign to me",
    resolve = "Resolve",
    reporterNote = "Reports hold only what a user chose to forward. Nothing says who sent them.",
    badgeCatalogue = "Badge catalogue",
    maintenance = "Maintenance mode",
    maintenanceNote = "Everyone is disconnected until it is turned off.",
    adminLog = "Admin log",
    verifyChain = "Verify chain",
    neverShown = "Never shown here: accounts, logins, IP addresses, places, labels or message content. There is no user list: an account is reached only by typing its login, to grant or revoke a badge, and none can be banned from this page.",
    adminConnectHint = "Badges are granted and revoked here only. Give the admin listener’s address (through SSH port forwarding) and the operator key; this device keeps the key in memory only.",
    adminUrl = "Admin listener",
    adminKey = "Operator key",
    adminKeyHint = "The output of base64 admin.key",
    adminConnect = "Connect",
    accountBadges = "Account badges",
    accountBadgesHint = "Grant or revoke a badge of the catalogue. Each change is signed and logged.",
    open = "Open",
    login = "Login",
    loginHint = "The account’s login. Nothing here lists accounts.",
    lookUp = "Look up",
    badgesOf = { "Badges of $it" },
    noBadge = "No badge yet.",
    revoke = "Revoke",
    grantBadge = "Grant a badge",
    grant = "Grant",
    allHeld = "This account already holds every badge of the catalogue.",
    adminFailure = {
        when (it) {
            CoreFailure.AuthFailed -> "Refused: wrong credentials or expired session."
            CoreFailure.NotFound -> "Not found (expired or already used)."
            CoreFailure.Conflict -> "This name is already taken."
            CoreFailure.Network -> "Network error; check your connection."
            else -> "The operation failed."
        }
    },
)

val FrenchHome = EnglishHome.copy(
    searchSettings = "Rechercher un réglage",
    noSettingFound = "Aucun réglage ne correspond.",
    chatFilter = { when (it) { ChatFilter.All -> "Toutes"; ChatFilter.Unread -> "Non lues"; ChatFilter.Groups -> "Groupes" } },
    draft = "Brouillon :",
    checkupTitle = "Bilan de sécurité",
    checkupProgress = { d, t -> "$d sur $t faits" },
    checkupNext = { "Ensuite : $it" },
    checkupStep = {
        when (it) {
            CheckupStep.RecoveryWords -> "Noter tes mots de récupération"
            CheckupStep.AppLock -> "Verrouiller l’app"
            CheckupStep.VerifyContact -> "Vérifier un contact"
            CheckupStep.Backup -> "Sauvegarder ton compte"
            CheckupStep.Devices -> "Revoir tes appareils"
        }
    },
    logOut = "Se déconnecter",
    logOutTitle = "Se déconnecter de cet appareil ?",
    logOutBody = "Tes messages, contacts et clés sont supprimés de cet appareil. Pour revenir, il faut ton identifiant et ton mot de passe, ou tes 24 mots de récupération. Tes autres appareils continuent de fonctionner.",
    logOutConfirm = "Se déconnecter",
    cancel = "Annuler",
    admin = "Administration du serveur",
    adminTabs = listOf("Aperçu", "Accès", "Canaux", "Signalements", "Serveur"),
    operatorKey = { "Connecté avec la clé d’opérateur $it" },
    updated = { "Mis à jour à $it" },
    accounts = "Comptes",
    liveConnections = "Connexions actives",
    depositsPerMinute = "Dépôts par minute",
    refused = { "$it refusés" },
    storage = "Stockage",
    last24h = "Dernières 24 heures",
    health = "État",
    checkpoints = "Points de contrôle du flux",
    witnesses = { n, total -> "Témoins : $n sur $total ont cosigné" },
    authRefusals = "Connexions admin refusées",
    registration = "Inscriptions",
    registrationName = { when (it) { RegistrationMode.Open -> "Ouvertes"; RegistrationMode.InviteOnly -> "Sur invitation"; RegistrationMode.Closed -> "Fermées" } },
    createInvites = "Créer des invitations",
    revokeAll = "Tout révoquer",
    limits = "Limites en vigueur",
    channels = "Canaux publics",
    appendEntry = "Ajouter une entrée signée",
    retractionNote = "Une publication ne quitte le canal que par un retrait signé avec la clé racine hors ligne.",
    reports = "Signalements",
    reportState = { when (it) { ReportState.Open -> "Ouvert"; ReportState.Assigned -> "Attribué"; ReportState.Resolved -> "Résolu" } },
    assignToMe = "Me l’attribuer",
    resolve = "Résoudre",
    reporterNote = "Un signalement ne contient que ce qu’un utilisateur a choisi de transmettre. Rien n’indique qui l’a envoyé.",
    badgeCatalogue = "Catalogue des badges",
    maintenance = "Mode maintenance",
    maintenanceNote = "Tout le monde est déconnecté jusqu’à sa désactivation.",
    adminLog = "Journal d’administration",
    verifyChain = "Vérifier la chaîne",
    neverShown = "Jamais affiché ici : comptes, identifiants, adresses IP, lieux, étiquettes ou contenu des messages. Il n’y a pas de liste d’utilisateurs : on n’atteint un compte qu’en tapant son identifiant, pour donner ou retirer un badge, et aucun ne peut être banni depuis cette page.",
    adminConnectHint = "Les badges se donnent et se retirent ici seulement. Indique l’adresse de l’écoute admin (par redirection de port SSH) et la clé d’opérateur ; cet appareil ne garde la clé qu’en mémoire.",
    adminUrl = "Écoute admin",
    adminKey = "Clé d’opérateur",
    adminKeyHint = "La sortie de base64 admin.key",
    adminConnect = "Se connecter",
    accountBadges = "Badges des comptes",
    accountBadgesHint = "Donne ou retire un badge du catalogue. Chaque changement est signé et journalisé.",
    open = "Ouvrir",
    login = "Identifiant",
    loginHint = "L’identifiant du compte. Rien ici ne liste les comptes.",
    lookUp = "Chercher",
    badgesOf = { "Badges de $it" },
    noBadge = "Aucun badge pour l’instant.",
    revoke = "Retirer",
    grantBadge = "Donner un badge",
    grant = "Donner",
    allHeld = "Ce compte a déjà tous les badges du catalogue.",
    adminFailure = {
        when (it) {
            CoreFailure.AuthFailed -> "Refusé : identifiants incorrects ou session expirée."
            CoreFailure.NotFound -> "Introuvable (expiré ou déjà utilisé)."
            CoreFailure.Conflict -> "Ce nom est déjà pris."
            CoreFailure.Network -> "Erreur réseau ; vérifie ta connexion."
            else -> "L’opération a échoué."
        }
    },
)

val SpanishHome = EnglishHome.copy(
    searchSettings = "Buscar ajustes",
    noSettingFound = "Ningún ajuste coincide.",
    chatFilter = { when (it) { ChatFilter.All -> "Todos"; ChatFilter.Unread -> "No leídos"; ChatFilter.Groups -> "Grupos" } },
    draft = "Borrador:",
    checkupTitle = "Revisión de seguridad",
    checkupProgress = { d, t -> "$d de $t hechos" },
    checkupNext = { "Después: $it" },
    checkupStep = {
        when (it) {
            CheckupStep.RecoveryWords -> "Anota tus palabras de recuperación"
            CheckupStep.AppLock -> "Bloquea la app"
            CheckupStep.VerifyContact -> "Verifica un contacto"
            CheckupStep.Backup -> "Haz una copia de tu cuenta"
            CheckupStep.Devices -> "Revisa tus dispositivos"
        }
    },
    logOut = "Cerrar sesión",
    logOutTitle = "¿Cerrar sesión en este dispositivo?",
    logOutBody = "Tus mensajes, contactos y claves se borran de este dispositivo. Para volver necesitas tu usuario y contraseña, o tus 24 palabras de recuperación. Tus otros dispositivos siguen funcionando.",
    logOutConfirm = "Cerrar sesión",
    cancel = "Cancelar",
    admin = "Administración del servidor",
    adminTabs = listOf("Resumen", "Acceso", "Canales", "Denuncias", "Servidor"),
    operatorKey = { "Sesión con la clave de operador $it" },
    updated = { "Actualizado a las $it" },
    accounts = "Cuentas",
    liveConnections = "Conexiones activas",
    depositsPerMinute = "Depósitos por minuto",
    refused = { "$it rechazados" },
    storage = "Almacenamiento",
    last24h = "Últimas 24 horas",
    health = "Estado",
    checkpoints = "Puntos de control del flujo",
    witnesses = { n, total -> "Testigos: $n de $total han cofirmado" },
    authRefusals = "Accesos de admin rechazados",
    registration = "Registro",
    registrationName = { when (it) { RegistrationMode.Open -> "Abierto"; RegistrationMode.InviteOnly -> "Solo invitación"; RegistrationMode.Closed -> "Cerrado" } },
    createInvites = "Crear invitaciones",
    revokeAll = "Revocar todas",
    limits = "Límites vigentes",
    channels = "Canales públicos",
    appendEntry = "Añadir entrada firmada",
    retractionNote = "Una publicación solo sale del canal con una retirada firmada con la clave raíz sin conexión.",
    reports = "Denuncias",
    reportState = { when (it) { ReportState.Open -> "Abierta"; ReportState.Assigned -> "Asignada"; ReportState.Resolved -> "Resuelta" } },
    assignToMe = "Asignármela",
    resolve = "Resolver",
    reporterNote = "Una denuncia solo contiene lo que un usuario decidió reenviar. Nada indica quién la envió.",
    badgeCatalogue = "Catálogo de insignias",
    maintenance = "Modo mantenimiento",
    maintenanceNote = "Todos quedan desconectados hasta que se desactive.",
    adminLog = "Registro de administración",
    verifyChain = "Verificar la cadena",
    neverShown = "Nunca se muestra aquí: cuentas, usuarios, direcciones IP, lugares, etiquetas ni contenido de mensajes. No hay lista de usuarios: solo se llega a una cuenta escribiendo su usuario, para otorgar o retirar una insignia, y ninguna puede ser bloqueada desde esta página.",
    adminConnectHint = "Las insignias se otorgan y retiran solo aquí. Indica la dirección de la escucha de administración (por reenvío de puertos SSH) y la clave de operador; este dispositivo guarda la clave solo en memoria.",
    adminUrl = "Escucha de administración",
    adminKey = "Clave de operador",
    adminKeyHint = "La salida de base64 admin.key",
    adminConnect = "Conectar",
    accountBadges = "Insignias de cuentas",
    accountBadgesHint = "Otorga o retira una insignia del catálogo. Cada cambio se firma y se registra.",
    open = "Abrir",
    login = "Usuario",
    loginHint = "El usuario de la cuenta. Aquí no se lista ninguna cuenta.",
    lookUp = "Buscar",
    badgesOf = { "Insignias de $it" },
    noBadge = "Aún sin insignias.",
    revoke = "Retirar",
    grantBadge = "Otorgar una insignia",
    grant = "Otorgar",
    allHeld = "Esta cuenta ya tiene todas las insignias del catálogo.",
    adminFailure = {
        when (it) {
            CoreFailure.AuthFailed -> "Rechazado: credenciales incorrectas o sesión caducada."
            CoreFailure.NotFound -> "No encontrado (caducado o ya usado)."
            CoreFailure.Conflict -> "Este nombre ya está en uso."
            CoreFailure.Network -> "Error de red; compruebe su conexión."
            else -> "La operación falló."
        }
    },
)

val RussianHome = EnglishHome.copy(
    searchSettings = "Поиск настроек",
    noSettingFound = "Подходящих настроек нет.",
    chatFilter = { when (it) { ChatFilter.All -> "Все"; ChatFilter.Unread -> "Непрочитанные"; ChatFilter.Groups -> "Группы" } },
    draft = "Черновик:",
    checkupTitle = "Проверка безопасности",
    checkupProgress = { d, t -> "Сделано $d из $t" },
    checkupNext = { "Далее: $it" },
    checkupStep = {
        when (it) {
            CheckupStep.RecoveryWords -> "Запиши слова восстановления"
            CheckupStep.AppLock -> "Заблокируй приложение"
            CheckupStep.VerifyContact -> "Проверьте контакт"
            CheckupStep.Backup -> "Сделай резервную копию"
            CheckupStep.Devices -> "Проверьте свои устройства"
        }
    },
    logOut = "Выйти",
    logOutTitle = "Выйти на этом устройстве?",
    logOutBody = "Сообщения, контакты и ключи будут удалены с этого устройства. Чтобы войти снова, нужны логин и пароль или 24 слова восстановления. Другие устройства продолжат работать.",
    logOutConfirm = "Выйти",
    cancel = "Отмена",
    admin = "Администрирование сервера",
    adminTabs = listOf("Обзор", "Доступ", "Каналы", "Жалобы", "Сервер"),
    operatorKey = { "Вход по ключу оператора $it" },
    updated = { "Обновлено в $it" },
    accounts = "Аккаунты",
    liveConnections = "Активные подключения",
    depositsPerMinute = "Отправок в минуту",
    refused = { "отклонено: $it" },
    storage = "Хранилище",
    last24h = "Последние 24 часа",
    health = "Состояние",
    checkpoints = "Контрольные точки ленты",
    witnesses = { n, total -> "Свидетели: подписали $n из $total" },
    authRefusals = "Отказы во входе администратора",
    registration = "Регистрация",
    registrationName = { when (it) { RegistrationMode.Open -> "Открыта"; RegistrationMode.InviteOnly -> "По приглашениям"; RegistrationMode.Closed -> "Закрыта" } },
    createInvites = "Создать приглашения",
    revokeAll = "Отозвать все",
    limits = "Действующие ограничения",
    channels = "Публичные каналы",
    appendEntry = "Добавить подписанную запись",
    retractionNote = "Публикация уходит из канала только по отзыву, подписанному офлайн-корневым ключом.",
    reports = "Жалобы",
    reportState = { when (it) { ReportState.Open -> "Открыта"; ReportState.Assigned -> "Назначена"; ReportState.Resolved -> "Решена" } },
    assignToMe = "Взять себе",
    resolve = "Закрыть",
    reporterNote = "Жалоба содержит только то, что пользователь решил переслать. Ничто не указывает, кто её отправил.",
    badgeCatalogue = "Каталог значков",
    maintenance = "Режим обслуживания",
    maintenanceNote = "Все отключены, пока режим не выключен.",
    adminLog = "Журнал администратора",
    verifyChain = "Проверить цепочку",
    neverShown = "Здесь никогда не показываются аккаунты, логины, IP-адреса, места, метки и содержимое сообщений. Списка пользователей нет: к аккаунту можно обратиться, только введя его логин, чтобы выдать или отозвать значок, и заблокировать аккаунт здесь нельзя.",
    adminConnectHint = "Значки выдаются и отзываются только здесь. Укажи адрес админ-порта (через проброс порта SSH) и ключ оператора; это устройство хранит ключ только в памяти.",
    adminUrl = "Админ-порт",
    adminKey = "Ключ оператора",
    adminKeyHint = "Вывод base64 admin.key",
    adminConnect = "Подключиться",
    accountBadges = "Значки аккаунтов",
    accountBadgesHint = "Выдай или отзови значок из каталога. Каждое изменение подписывается и записывается в журнал.",
    open = "Открыть",
    login = "Логин",
    loginHint = "Логин аккаунта. Здесь нет списка аккаунтов.",
    lookUp = "Найти",
    badgesOf = { "Значки $it" },
    noBadge = "Значков пока нет.",
    revoke = "Отозвать",
    grantBadge = "Выдать значок",
    grant = "Выдать",
    allHeld = "У этого аккаунта уже есть все значки каталога.",
    adminFailure = {
        when (it) {
            CoreFailure.AuthFailed -> "Отказано: неверные данные или истёкший сеанс."
            CoreFailure.NotFound -> "Не найдено (истекло или уже использовано)."
            CoreFailure.Conflict -> "Это имя уже занято."
            CoreFailure.Network -> "Ошибка сети; проверьте подключение."
            else -> "Операция не удалась."
        }
    },
)

val PolishHome = EnglishHome.copy(
    searchSettings = "Szukaj ustawień",
    noSettingFound = "Brak pasujących ustawień.",
    chatFilter = { when (it) { ChatFilter.All -> "Wszystkie"; ChatFilter.Unread -> "Nieprzeczytane"; ChatFilter.Groups -> "Grupy" } },
    draft = "Szkic:",
    checkupTitle = "Kontrola bezpieczeństwa",
    checkupProgress = { d, t -> "$d z $t gotowe" },
    checkupNext = { "Dalej: $it" },
    checkupStep = {
        when (it) {
            CheckupStep.RecoveryWords -> "Zapisz słowa odzyskiwania"
            CheckupStep.AppLock -> "Zablokuj aplikację"
            CheckupStep.VerifyContact -> "Zweryfikuj kontakt"
            CheckupStep.Backup -> "Utwórz kopię konta"
            CheckupStep.Devices -> "Przejrzyj swoje urządzenia"
        }
    },
    logOut = "Wyloguj",
    logOutTitle = "Wylogować z tego urządzenia?",
    logOutBody = "Wiadomości, kontakty i klucze zostaną usunięte z tego urządzenia. Aby wrócić, potrzebujesz loginu i hasła albo 24 słów odzyskiwania. Pozostałe urządzenia działają dalej.",
    logOutConfirm = "Wyloguj",
    cancel = "Anuluj",
    admin = "Administracja serwera",
    adminTabs = listOf("Przegląd", "Dostęp", "Kanały", "Zgłoszenia", "Serwer"),
    operatorKey = { "Zalogowano kluczem operatora $it" },
    updated = { "Zaktualizowano o $it" },
    accounts = "Konta",
    liveConnections = "Aktywne połączenia",
    depositsPerMinute = "Wysyłki na minutę",
    refused = { "odrzucone: $it" },
    storage = "Pamięć",
    last24h = "Ostatnie 24 godziny",
    health = "Stan",
    checkpoints = "Punkty kontrolne kanału",
    witnesses = { n, total -> "Świadkowie: podpisało $n z $total" },
    authRefusals = "Odrzucone logowania administratora",
    registration = "Rejestracja",
    registrationName = { when (it) { RegistrationMode.Open -> "Otwarta"; RegistrationMode.InviteOnly -> "Na zaproszenie"; RegistrationMode.Closed -> "Zamknięta" } },
    createInvites = "Utwórz zaproszenia",
    revokeAll = "Unieważnij wszystkie",
    limits = "Obowiązujące limity",
    channels = "Kanały publiczne",
    appendEntry = "Dodaj podpisany wpis",
    retractionNote = "Wpis znika z kanału tylko po wycofaniu podpisanym kluczem głównym offline.",
    reports = "Zgłoszenia",
    reportState = { when (it) { ReportState.Open -> "Otwarte"; ReportState.Assigned -> "Przypisane"; ReportState.Resolved -> "Rozwiązane" } },
    assignToMe = "Przypisz do mnie",
    resolve = "Rozwiąż",
    reporterNote = "Zgłoszenie zawiera tylko to, co użytkownik zdecydował się przekazać. Nic nie wskazuje, kto je wysłał.",
    badgeCatalogue = "Katalog odznak",
    maintenance = "Tryb konserwacji",
    maintenanceNote = "Wszyscy są rozłączeni, dopóki tryb jest włączony.",
    adminLog = "Dziennik administratora",
    verifyChain = "Sprawdź łańcuch",
    neverShown = "Nigdy tu nie widać: kont, loginów, adresów IP, miejsc, etykiet ani treści wiadomości. Nie ma listy użytkowników: do konta dociera się tylko wpisując jego login, by przyznać lub odebrać odznakę, i żadnego konta nie można stąd zablokować.",
    adminConnectHint = "Odznaki przyznaje się i odbiera tylko tutaj. Podaj adres nasłuchu administracyjnego (przez przekierowanie portu SSH) i klucz operatora; to urządzenie trzyma klucz tylko w pamięci.",
    adminUrl = "Nasłuch administracyjny",
    adminKey = "Klucz operatora",
    adminKeyHint = "Wynik base64 admin.key",
    adminConnect = "Połącz",
    accountBadges = "Odznaki kont",
    accountBadgesHint = "Przyznaj lub odbierz odznakę z katalogu. Każda zmiana jest podpisana i zapisana w dzienniku.",
    open = "Otwórz",
    login = "Login",
    loginHint = "Login konta. Nic tutaj nie wyświetla listy kont.",
    lookUp = "Wyszukaj",
    badgesOf = { "Odznaki $it" },
    noBadge = "Brak odznak.",
    revoke = "Odbierz",
    grantBadge = "Przyznaj odznakę",
    grant = "Przyznaj",
    allHeld = "To konto ma już wszystkie odznaki z katalogu.",
    adminFailure = {
        when (it) {
            CoreFailure.AuthFailed -> "Odmowa: błędne dane logowania lub wygasła sesja."
            CoreFailure.NotFound -> "Nie znaleziono (wygasło lub zostało już użyte)."
            CoreFailure.Conflict -> "Ta nazwa jest już zajęta."
            CoreFailure.Network -> "Błąd sieci; sprawdź połączenie."
            else -> "Operacja się nie powiodła."
        }
    },
)
