package com.getqxchat.ui.i18n

// The self view of a call: shown again after hiding, and moved to a
// corner. Texts follow the web client's call.selfView strings.
// Drafts for fr, es, ru and pl that need a native review.

data class CallViewStrings(
    val show: String,
    /** The tile's description: what it is and how to move it. */
    val tile: String,
    /** Accessibility action that moves the self view to a corner, as seen on screen. */
    val moveTo: (top: Boolean, left: Boolean) -> String,
)

val EnglishCallView = CallViewStrings(
    show = "Show your view",
    tile = "Your view. Drag it to another corner.",
    moveTo = { top, left -> "Move to the ${if (top) "top" else "bottom"} ${if (left) "left" else "right"} corner" },
)

val FrenchCallView = CallViewStrings(
    show = "Afficher ta vue",
    tile = "Ta vue. Fais-la glisser vers un autre coin.",
    moveTo = { top, left -> "Déplacer dans le coin ${if (top) "en haut" else "en bas"} ${if (left) "à gauche" else "à droite"}" },
)

val SpanishCallView = CallViewStrings(
    show = "Mostrar tu vista",
    tile = "Tu vista. Arrástrala a otra esquina.",
    moveTo = { top, left -> "Mover a la esquina ${if (top) "superior" else "inferior"} ${if (left) "izquierda" else "derecha"}" },
)

val RussianCallView = CallViewStrings(
    show = "Показать своё изображение",
    tile = "Твоё изображение. Перетащи его в другой угол.",
    moveTo = { top, left -> "Переместить в ${if (top) "верхний" else "нижний"} ${if (left) "левый" else "правый"} угол" },
)

val PolishCallView = CallViewStrings(
    show = "Pokaż swój podgląd",
    tile = "Twój widok. Przeciągnij go do innego rogu.",
    moveTo = { top, left -> "Przenieś do ${if (top) "górnego" else "dolnego"} ${if (left) "lewego" else "prawego"} rogu" },
)
