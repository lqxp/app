package com.getqxchat.ui.i18n

import com.getqxchat.ui.core.ColorRole
import com.getqxchat.ui.core.MessageLayout
import com.getqxchat.ui.core.MotionLevel
import com.getqxchat.ui.core.UiDensity
import com.getqxchat.ui.core.WallpaperPattern

// Appearance customisation. Drafts for fr, es, ru and pl that need a native review.

data class ThemeStrings(
    val preview: String,
    val previewOther: String,
    val previewOwn: String,
    val anyColour: String,
    val hue: String,
    val colourfulness: String,
    /** What the hue slider changes, and its value in degrees. */
    val hueNote: String,
    val colourfulnessNote: String,
    val sectionColour: String,
    val sectionText: String,
    val sectionChatLook: String,
    val hexCode: String,
    val amoled: String,
    val amoledNote: String,
    val messageLayout: String,
    val layoutName: (MessageLayout) -> String,
    val bubbleCorners: String,
    val ownBubble: String,
    val otherBubble: String,
    val fromTheme: String,
    val wallpaper: String,
    val wallpaperName: (WallpaperPattern?) -> String,
    val yourPicture: String,
    val choosePicture: String,
    val pictureNote: String,
    val dim: String,
    val blur: String,
    val density: String,
    val densityName: (UiDensity) -> String,
    val cornerShape: String,
    val motion: String,
    /** null: as the system says. */
    val motionName: (MotionLevel?) -> String,
    val motionNote: String,
    val roleColours: String,
    val roleColoursNote: String,
    val roleName: (ColorRole) -> String,
    val reset: String,
    val corrected: String,
    val correctedRole: (role: String, from: String, to: String) -> String,
    val themeFile: String,
    val copyTheme: String,
    val copied: String,
    val importTheme: String,
    val importHint: String,
    val apply: String,
    val applied: String,
    val invalidTheme: String,
    val shareInChat: String,
    val shareInChatNote: String,
    val chatTheme: String,
    val chatThemeNote: String,
    val useAppTheme: String,
)

val EnglishTheme = ThemeStrings(
    preview = "Preview",
    previewOther = "Are you coming tonight?",
    previewOwn = "Yes, see you at 6",
    anyColour = "Any colour",
    hue = "Hue",
    colourfulness = "Colourfulness",
    hueNote = "The colour family the whole theme is built from",
    colourfulnessNote = "How vivid that colour is, from grey to bright",
    sectionColour = "Colour",
    sectionText = "Text",
    sectionChatLook = "Chat look",
    hexCode = "Hex code",
    amoled = "Pure black",
    amoledNote = "Black backgrounds in the dark theme, for OLED screens.",
    messageLayout = "Message layout",
    layoutName = { if (it == MessageLayout.Bubbles) "Bubbles" else "Lines" },
    bubbleCorners = "Bubble corners",
    ownBubble = "Your messages",
    otherBubble = "Their messages",
    fromTheme = "From the theme",
    wallpaper = "Chat wallpaper",
    wallpaperName = {
        when (it) {
            null -> "None"
            WallpaperPattern.Dots -> "Dots"
            WallpaperPattern.Grid -> "Grid"
            WallpaperPattern.Waves -> "Waves"
        }
    },
    yourPicture = "Your picture",
    choosePicture = "Choose a picture",
    pictureNote = "The picture stays on this device. It is never sent, and a theme file does not include it.",
    dim = "Dim",
    blur = "Blur",
    density = "Density",
    densityName = {
        when (it) {
            UiDensity.Compact -> "Compact"
            UiDensity.Normal -> "Normal"
            UiDensity.Comfortable -> "Comfortable"
        }
    },
    cornerShape = "Corner shape",
    motion = "Motion",
    motionName = {
        when (it) {
            null -> "System"
            MotionLevel.Expressive -> "Expressive"
            MotionLevel.Standard -> "Calm"
            MotionLevel.Reduced -> "Reduced"
        }
    },
    motionNote = "System follows the device’s animation setting. Reduced turns animations off. Calm keeps them short and without bounce.",
    roleColours = "Colours by role",
    roleColoursNote = "Replace one colour of the generated scheme. Text stays readable: a colour that is too close to its text is adjusted.",
    roleName = {
        when (it) {
            ColorRole.Primary -> "Primary"
            ColorRole.Secondary -> "Secondary"
            ColorRole.Tertiary -> "Tertiary"
            ColorRole.Surface -> "Background"
            ColorRole.OnSurface -> "Text"
            ColorRole.Error -> "Error"
        }
    },
    reset = "Reset",
    corrected = "Adjusted to keep text readable",
    correctedRole = { role, from, to -> "$role: $from was changed to $to." },
    themeFile = "Theme file",
    copyTheme = "Copy theme",
    copied = "Theme copied. Paste it in a chat or a file to share it.",
    importTheme = "Import a theme",
    importHint = "Paste a theme file (JSON)",
    apply = "Apply",
    applied = "Theme applied.",
    invalidTheme = "This is not a valid theme.",
    shareInChat = "Share in a chat",
    shareInChatNote = "Sending a theme as a file comes with attachments. Copy it and paste it in a message meanwhile.",
    chatTheme = "Chat theme",
    chatThemeNote = "Only for this chat, and only on this device until QxChat closes.",
    useAppTheme = "Use the app theme",
)

val FrenchTheme = ThemeStrings(
    preview = "Aperçu",
    previewOther = "Tu viens ce soir ?",
    previewOwn = "Oui, à 18 h",
    anyColour = "Autre couleur",
    hue = "Teinte",
    colourfulness = "Saturation",
    hueNote = "La famille de couleur dont tout le thème découle",
    colourfulnessNote = "L’intensité de cette couleur, du gris au vif",
    sectionColour = "Couleur",
    sectionText = "Texte",
    sectionChatLook = "Aspect des discussions",
    hexCode = "Code hexadécimal",
    amoled = "Noir pur",
    amoledNote = "Fonds noirs en thème sombre, pour les écrans OLED.",
    messageLayout = "Disposition des messages",
    layoutName = { if (it == MessageLayout.Bubbles) "Bulles" else "Lignes" },
    bubbleCorners = "Coins des bulles",
    ownBubble = "Tes messages",
    otherBubble = "Leurs messages",
    fromTheme = "Selon le thème",
    wallpaper = "Fond des discussions",
    wallpaperName = {
        when (it) {
            null -> "Aucun"
            WallpaperPattern.Dots -> "Points"
            WallpaperPattern.Grid -> "Grille"
            WallpaperPattern.Waves -> "Vagues"
        }
    },
    yourPicture = "Ton image",
    choosePicture = "Choisir une image",
    pictureNote = "L’image reste sur cet appareil. Elle n’est jamais envoyée et un fichier de thème ne la contient pas.",
    dim = "Assombrir",
    blur = "Flou",
    density = "Densité",
    densityName = {
        when (it) {
            UiDensity.Compact -> "Compacte"
            UiDensity.Normal -> "Normale"
            UiDensity.Comfortable -> "Aérée"
        }
    },
    cornerShape = "Forme des coins",
    motion = "Animations",
    motionName = {
        when (it) {
            null -> "Système"
            MotionLevel.Expressive -> "Expressives"
            MotionLevel.Standard -> "Calmes"
            MotionLevel.Reduced -> "Réduites"
        }
    },
    motionNote = "Système suit le réglage d’animation de l’appareil. Réduites coupe les animations. Calmes les garde courtes et sans rebond.",
    roleColours = "Couleurs par rôle",
    roleColoursNote = "Remplace une couleur du thème généré. Le texte reste lisible : une couleur trop proche de son texte est ajustée.",
    roleName = {
        when (it) {
            ColorRole.Primary -> "Principale"
            ColorRole.Secondary -> "Secondaire"
            ColorRole.Tertiary -> "Tertiaire"
            ColorRole.Surface -> "Fond"
            ColorRole.OnSurface -> "Texte"
            ColorRole.Error -> "Erreur"
        }
    },
    reset = "Réinitialiser",
    corrected = "Ajusté pour garder le texte lisible",
    correctedRole = { role, from, to -> "$role : $from a été remplacé par $to." },
    themeFile = "Fichier de thème",
    copyTheme = "Copier le thème",
    copied = "Thème copié. Colle-le dans une discussion ou un fichier pour le partager.",
    importTheme = "Importer un thème",
    importHint = "Colle un fichier de thème (JSON)",
    apply = "Appliquer",
    applied = "Thème appliqué.",
    invalidTheme = "Ce n’est pas un thème valide.",
    shareInChat = "Partager dans une discussion",
    shareInChatNote = "L’envoi d’un thème en fichier arrive avec les pièces jointes. En attendant, copie-le et colle-le dans un message.",
    chatTheme = "Thème de la discussion",
    chatThemeNote = "Pour cette discussion seulement, sur cet appareil, jusqu’à la fermeture de QxChat.",
    useAppTheme = "Utiliser le thème de l’app",
)

val SpanishTheme = ThemeStrings(
    preview = "Vista previa",
    previewOther = "¿Vienes esta noche?",
    previewOwn = "Sí, nos vemos a las 6",
    anyColour = "Otro color",
    hue = "Tono",
    colourfulness = "Saturación",
    hueNote = "La familia de color de la que sale todo el tema",
    colourfulnessNote = "Lo intenso que es ese color, del gris al vivo",
    sectionColour = "Color",
    sectionText = "Texto",
    sectionChatLook = "Aspecto de los chats",
    hexCode = "Código hexadecimal",
    amoled = "Negro puro",
    amoledNote = "Fondos negros en el tema oscuro, para pantallas OLED.",
    messageLayout = "Diseño de los mensajes",
    layoutName = { if (it == MessageLayout.Bubbles) "Burbujas" else "Líneas" },
    bubbleCorners = "Esquinas de las burbujas",
    ownBubble = "Tus mensajes",
    otherBubble = "Sus mensajes",
    fromTheme = "Según el tema",
    wallpaper = "Fondo de los chats",
    wallpaperName = {
        when (it) {
            null -> "Ninguno"
            WallpaperPattern.Dots -> "Puntos"
            WallpaperPattern.Grid -> "Cuadrícula"
            WallpaperPattern.Waves -> "Ondas"
        }
    },
    yourPicture = "Tu imagen",
    choosePicture = "Elegir una imagen",
    pictureNote = "La imagen se queda en este dispositivo. Nunca se envía y un archivo de tema no la incluye.",
    dim = "Oscurecer",
    blur = "Desenfoque",
    density = "Densidad",
    densityName = {
        when (it) {
            UiDensity.Compact -> "Compacta"
            UiDensity.Normal -> "Normal"
            UiDensity.Comfortable -> "Amplia"
        }
    },
    cornerShape = "Forma de las esquinas",
    motion = "Animaciones",
    motionName = {
        when (it) {
            null -> "Del sistema"
            MotionLevel.Expressive -> "Expresivas"
            MotionLevel.Standard -> "Tranquilas"
            MotionLevel.Reduced -> "Reducidas"
        }
    },
    motionNote = "Del sistema sigue el ajuste de animaciones del dispositivo. Reducidas desactiva las animaciones. Tranquilas las mantiene cortas y sin rebote.",
    roleColours = "Colores por función",
    roleColoursNote = "Sustituye un color del esquema generado. El texto sigue legible: un color demasiado cercano a su texto se ajusta.",
    roleName = {
        when (it) {
            ColorRole.Primary -> "Principal"
            ColorRole.Secondary -> "Secundario"
            ColorRole.Tertiary -> "Terciario"
            ColorRole.Surface -> "Fondo"
            ColorRole.OnSurface -> "Texto"
            ColorRole.Error -> "Error"
        }
    },
    reset = "Restablecer",
    corrected = "Ajustado para que el texto se lea",
    correctedRole = { role, from, to -> "$role: $from se cambió por $to." },
    themeFile = "Archivo de tema",
    copyTheme = "Copiar el tema",
    copied = "Tema copiado. Pégalo en un chat o un archivo para compartirlo.",
    importTheme = "Importar un tema",
    importHint = "Pega un archivo de tema (JSON)",
    apply = "Aplicar",
    applied = "Tema aplicado.",
    invalidTheme = "No es un tema válido.",
    shareInChat = "Compartir en un chat",
    shareInChatNote = "Enviar un tema como archivo llegará con los adjuntos. Mientras tanto, cópialo y pégalo en un mensaje.",
    chatTheme = "Tema del chat",
    chatThemeNote = "Solo para este chat, en este dispositivo, hasta que QxChat se cierre.",
    useAppTheme = "Usar el tema de la app",
)

val RussianTheme = ThemeStrings(
    preview = "Предпросмотр",
    previewOther = "Придёшь сегодня?",
    previewOwn = "Да, в 6",
    anyColour = "Любой цвет",
    hue = "Оттенок",
    colourfulness = "Насыщенность",
    hueNote = "Цвет, из которого строится вся тема",
    colourfulnessNote = "Насколько ярок этот цвет, от серого до насыщенного",
    sectionColour = "Цвет",
    sectionText = "Текст",
    sectionChatLook = "Вид чатов",
    hexCode = "Шестнадцатеричный код",
    amoled = "Чистый чёрный",
    amoledNote = "Чёрный фон в тёмной теме, для экранов OLED.",
    messageLayout = "Вид сообщений",
    layoutName = { if (it == MessageLayout.Bubbles) "Пузыри" else "Строки" },
    bubbleCorners = "Углы пузырей",
    ownBubble = "Твои сообщения",
    otherBubble = "Сообщения собеседника",
    fromTheme = "По теме",
    wallpaper = "Фон чата",
    wallpaperName = {
        when (it) {
            null -> "Нет"
            WallpaperPattern.Dots -> "Точки"
            WallpaperPattern.Grid -> "Сетка"
            WallpaperPattern.Waves -> "Волны"
        }
    },
    yourPicture = "Своё изображение",
    choosePicture = "Выбрать изображение",
    pictureNote = "Изображение остаётся на этом устройстве. Оно никогда не отправляется и не входит в файл темы.",
    dim = "Затемнение",
    blur = "Размытие",
    density = "Плотность",
    densityName = {
        when (it) {
            UiDensity.Compact -> "Компактная"
            UiDensity.Normal -> "Обычная"
            UiDensity.Comfortable -> "Свободная"
        }
    },
    cornerShape = "Форма углов",
    motion = "Анимации",
    motionName = {
        when (it) {
            null -> "Как в системе"
            MotionLevel.Expressive -> "Выразительные"
            MotionLevel.Standard -> "Спокойные"
            MotionLevel.Reduced -> "Минимальные"
        }
    },
    motionNote = "Как в системе — по настройке анимации устройства. Минимальные отключают анимации. Спокойные делают их короткими и без отскока.",
    roleColours = "Цвета по ролям",
    roleColoursNote = "Замени один цвет созданной схемы. Текст останется читаемым: слишком близкий к тексту цвет будет подправлен.",
    roleName = {
        when (it) {
            ColorRole.Primary -> "Основной"
            ColorRole.Secondary -> "Вторичный"
            ColorRole.Tertiary -> "Третичный"
            ColorRole.Surface -> "Фон"
            ColorRole.OnSurface -> "Текст"
            ColorRole.Error -> "Ошибка"
        }
    },
    reset = "Сбросить",
    corrected = "Подправлено, чтобы текст читался",
    correctedRole = { role, from, to -> "$role: $from заменён на $to." },
    themeFile = "Файл темы",
    copyTheme = "Копировать тему",
    copied = "Тема скопирована. Вставьте её в чат или файл, чтобы поделиться.",
    importTheme = "Импортировать тему",
    importHint = "Вставьте файл темы (JSON)",
    apply = "Применить",
    applied = "Тема применена.",
    invalidTheme = "Это не файл темы QxChat.",
    shareInChat = "Поделиться в чате",
    shareInChatNote = "Отправка темы файлом появится вместе с вложениями. Пока скопируй её и вставь в сообщение.",
    chatTheme = "Тема чата",
    chatThemeNote = "Только для этого чата, на этом устройстве, пока QxChat открыт.",
    useAppTheme = "Тема приложения",
)

val PolishTheme = ThemeStrings(
    preview = "Podgląd",
    previewOther = "Przyjdziesz dziś wieczorem?",
    previewOwn = "Tak, do zobaczenia o 18",
    anyColour = "Dowolny kolor",
    hue = "Odcień",
    colourfulness = "Nasycenie",
    hueNote = "Rodzina kolorów, z której powstaje cały motyw",
    colourfulnessNote = "Jak żywy jest ten kolor, od szarego do jaskrawego",
    sectionColour = "Kolor",
    sectionText = "Tekst",
    sectionChatLook = "Wygląd czatów",
    hexCode = "Kod szesnastkowy",
    amoled = "Czysta czerń",
    amoledNote = "Czarne tła w ciemnym motywie, dla ekranów OLED.",
    messageLayout = "Układ wiadomości",
    layoutName = { if (it == MessageLayout.Bubbles) "Dymki" else "Linie" },
    bubbleCorners = "Rogi dymków",
    ownBubble = "Twoje wiadomości",
    otherBubble = "Wiadomości rozmówcy",
    fromTheme = "Z motywu",
    wallpaper = "Tło czatu",
    wallpaperName = {
        when (it) {
            null -> "Brak"
            WallpaperPattern.Dots -> "Kropki"
            WallpaperPattern.Grid -> "Siatka"
            WallpaperPattern.Waves -> "Fale"
        }
    },
    yourPicture = "Twój obraz",
    choosePicture = "Wybierz obraz",
    pictureNote = "Obraz zostaje na tym urządzeniu. Nigdy nie jest wysyłany, a plik motywu go nie zawiera.",
    dim = "Przyciemnienie",
    blur = "Rozmycie",
    density = "Gęstość",
    densityName = {
        when (it) {
            UiDensity.Compact -> "Zwarta"
            UiDensity.Normal -> "Normalna"
            UiDensity.Comfortable -> "Luźna"
        }
    },
    cornerShape = "Kształt rogów",
    motion = "Animacje",
    motionName = {
        when (it) {
            null -> "Jak w systemie"
            MotionLevel.Expressive -> "Ekspresyjne"
            MotionLevel.Standard -> "Spokojne"
            MotionLevel.Reduced -> "Ograniczone"
        }
    },
    motionNote = "Jak w systemie — według ustawienia animacji urządzenia. Ograniczone wyłączają animacje. Spokojne są krótkie i bez odbicia.",
    roleColours = "Kolory według roli",
    roleColoursNote = "Zastąp jeden kolor wygenerowanego schematu. Tekst pozostaje czytelny: kolor zbyt bliski tekstowi zostanie poprawiony.",
    roleName = {
        when (it) {
            ColorRole.Primary -> "Główny"
            ColorRole.Secondary -> "Drugorzędny"
            ColorRole.Tertiary -> "Trzeciorzędny"
            ColorRole.Surface -> "Tło"
            ColorRole.OnSurface -> "Tekst"
            ColorRole.Error -> "Błąd"
        }
    },
    reset = "Resetuj",
    corrected = "Poprawione, aby tekst był czytelny",
    correctedRole = { role, from, to -> "$role: $from zmieniono na $to." },
    themeFile = "Plik motywu",
    copyTheme = "Kopiuj motyw",
    copied = "Motyw skopiowany. Wklej go w czacie lub pliku, aby się nim podzielić.",
    importTheme = "Importuj motyw",
    importHint = "Wklej plik motywu (JSON)",
    apply = "Zastosuj",
    applied = "Motyw zastosowany.",
    invalidTheme = "To nie jest poprawny motyw.",
    shareInChat = "Udostępnij w czacie",
    shareInChatNote = "Wysyłanie motywu jako pliku pojawi się razem z załącznikami. Do tego czasu skopiuj go i wklej w wiadomości.",
    chatTheme = "Motyw czatu",
    chatThemeNote = "Tylko dla tego czatu, na tym urządzeniu, do zamknięcia QxChat.",
    useAppTheme = "Użyj motywu aplikacji",
)
