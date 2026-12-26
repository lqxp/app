package com.getqxchat.ui.screens

import java.util.IllformedLocaleException
import java.util.Locale

internal actual fun countryName(code: String, language: String): String = try {
    Locale.Builder().setRegion(code).build().getDisplayCountry(Locale.forLanguageTag(language)).ifEmpty { code }
} catch (_: IllformedLocaleException) {
    code
}
