package com.getqxchat.ui.i18n

/** A photo, large. */
data class PhotoStrings(val close: String, val closer: String, val further: String, val whole: String, val save: String, val notSaved: String, val size: (bytes: Long) -> String)

/** "340 KB", "1.8 MB": one decimal under ten. */
private fun size(n: Long, comma: Char, kilo: String, mega: String): String {
    if (n < 1_000_000) return "${maxOf(1, n / 1_000)}\u00a0$kilo"
    val tenths = n / 100_000
    return (if (tenths < 100 && tenths % 10 != 0L) "${tenths / 10}$comma${tenths % 10}" else "${tenths / 10}") + "\u00a0$mega"
}

private val EnglishPhoto = PhotoStrings("Close the photo", "Zoom in", "Zoom out", "Back to 100 %", "Save the image", "The image could not be saved.") { size(it, '.', "KB", "MB") }
private val FrenchPhoto = PhotoStrings("Fermer la photo", "Zoomer", "Dézoomer", "Revenir à 100 %", "Télécharger l’image", "L’image n’a pas pu être enregistrée.") { size(it, ',', "ko", "Mo") }
private val SpanishPhoto = PhotoStrings("Cerrar la foto", "Acercar", "Alejar", "Volver al 100 %", "Descargar la imagen", "No se pudo guardar la imagen.") { size(it, ',', "kB", "MB") }
private val RussianPhoto = PhotoStrings("Закрыть фото", "Приблизить", "Отдалить", "Вернуть 100 %", "Скачать изображение", "Не удалось сохранить изображение.") { size(it, ',', "КБ", "МБ") }
private val PolishPhoto = PhotoStrings("Zamknij zdjęcie", "Powiększ", "Pomniejsz", "Wróć do 100 %", "Pobierz obraz", "Nie udało się zapisać obrazu.") { size(it, ',', "kB", "MB") }

val Strings.photo: PhotoStrings
    get() = when {
        this === French -> FrenchPhoto
        this === Spanish -> SpanishPhoto
        this === Russian -> RussianPhoto
        this === Polish -> PolishPhoto
        else -> EnglishPhoto
    }
