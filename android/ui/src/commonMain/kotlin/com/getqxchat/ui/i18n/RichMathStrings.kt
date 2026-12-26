package com.getqxchat.ui.i18n

import com.getqxchat.ui.screens.richmath.RichRefusal

/** Math formulas and diagrams in messages: the source toggle and why a source is shown. */
data class RichMathStrings(
    val showSource: String,
    val showDrawing: String,
    val formula: String,
    val diagram: String,
    val refused: (RichRefusal) -> String,
)

val EnglishRichMath = RichMathStrings(
    showSource = "Source",
    showDrawing = "Drawing",
    formula = "Formula",
    diagram = "Diagram",
    refused = {
        when (it) {
            RichRefusal.TooLong -> "Too long to draw: source shown"
            RichRefusal.TooComplex -> "Too complex to draw: source shown"
            RichRefusal.Unsupported -> "Not supported here: source shown"
            RichRefusal.TooBig -> "Too big to draw: source shown"
            RichRefusal.Empty -> "Nothing to draw"
            RichRefusal.TooMany -> "Too many in one message: source shown"
        }
    },
)

val FrenchRichMath = RichMathStrings(
    showSource = "Source",
    showDrawing = "Rendu",
    formula = "Formule",
    diagram = "Diagramme",
    refused = {
        when (it) {
            RichRefusal.TooLong -> "Trop long à dessiner : source affichée"
            RichRefusal.TooComplex -> "Trop complexe à dessiner : source affichée"
            RichRefusal.Unsupported -> "Non pris en charge ici : source affichée"
            RichRefusal.TooBig -> "Trop grand à dessiner : source affichée"
            RichRefusal.Empty -> "Rien à dessiner"
            RichRefusal.TooMany -> "Trop nombreux dans un message : source affichée"
        }
    },
)

val SpanishRichMath = RichMathStrings(
    showSource = "Código",
    showDrawing = "Dibujo",
    formula = "Fórmula",
    diagram = "Diagrama",
    refused = {
        when (it) {
            RichRefusal.TooLong -> "Demasiado largo para dibujar: se muestra el código"
            RichRefusal.TooComplex -> "Demasiado complejo para dibujar: se muestra el código"
            RichRefusal.Unsupported -> "No compatible aquí: se muestra el código"
            RichRefusal.TooBig -> "Demasiado grande para dibujar: se muestra el código"
            RichRefusal.Empty -> "Nada que dibujar"
            RichRefusal.TooMany -> "Demasiados en un mensaje: se muestra el código"
        }
    },
)

val RussianRichMath = RichMathStrings(
    showSource = "Исходник",
    showDrawing = "Рисунок",
    formula = "Формула",
    diagram = "Диаграмма",
    refused = {
        when (it) {
            RichRefusal.TooLong -> "Слишком длинно для отрисовки: показан исходник"
            RichRefusal.TooComplex -> "Слишком сложно для отрисовки: показан исходник"
            RichRefusal.Unsupported -> "Здесь не поддерживается: показан исходник"
            RichRefusal.TooBig -> "Слишком большое для отрисовки: показан исходник"
            RichRefusal.Empty -> "Нечего рисовать"
            RichRefusal.TooMany -> "Слишком много в одном сообщении: показан исходник"
        }
    },
)

val PolishRichMath = RichMathStrings(
    showSource = "Źródło",
    showDrawing = "Rysunek",
    formula = "Wzór",
    diagram = "Diagram",
    refused = {
        when (it) {
            RichRefusal.TooLong -> "Za długie do narysowania: pokazano źródło"
            RichRefusal.TooComplex -> "Zbyt złożone do narysowania: pokazano źródło"
            RichRefusal.Unsupported -> "Nieobsługiwane tutaj: pokazano źródło"
            RichRefusal.TooBig -> "Za duże do narysowania: pokazano źródło"
            RichRefusal.Empty -> "Nic do narysowania"
            RichRefusal.TooMany -> "Za dużo w jednej wiadomości: pokazano źródło"
        }
    },
)
