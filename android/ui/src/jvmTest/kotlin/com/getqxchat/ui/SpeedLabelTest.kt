package com.getqxchat.ui

import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.i18n.Polish
import com.getqxchat.ui.i18n.Russian
import com.getqxchat.ui.i18n.Spanish
import com.getqxchat.ui.screens.speedLabel
import org.junit.Assert.assertEquals
import org.junit.Test

class SpeedLabelTest {
    @Test
    fun theSpeedTakesTheDecimalMarkOfTheLanguage() {
        for (s in listOf(French, Spanish, Russian, Polish)) assertEquals("1,5x", speedLabel(1.5f, s))
        assertEquals("1.5x", speedLabel(1.5f, English))
        assertEquals("2x", speedLabel(2f, French))
    }
}
