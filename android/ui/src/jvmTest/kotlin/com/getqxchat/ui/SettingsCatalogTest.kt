package com.getqxchat.ui

import com.getqxchat.ui.state.V1Scope
import com.getqxchat.ui.i18n.EnglishTree
import com.getqxchat.ui.i18n.FrenchTree
import com.getqxchat.ui.i18n.PolishTree
import com.getqxchat.ui.i18n.RussianTree
import com.getqxchat.ui.i18n.SpanishTree
import com.getqxchat.ui.screens.searchSettings
import com.getqxchat.ui.state.settingDefault
import com.getqxchat.ui.state.validSettingRows
import com.getqxchat.ui.state.SettingKind
import com.getqxchat.ui.state.SettingsCatalog
import com.getqxchat.ui.state.TreeSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsCatalogTest {
    private val trees = listOf(EnglishTree, FrenchTree, SpanishTree, RussianTree, PolishTree)

    private fun ids(query: String) = searchSettings(query, trees, V1Scope.Full).map { it.id }

    @Test
    fun idsAreUniqueAndLabelledInEnglish() {
        val ids = SettingsCatalog.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        for (id in ids) assertNotEquals(id, EnglishTree.label(id))
    }

    @Test
    fun everySectionHasRows() {
        for (section in TreeSection.entries) {
            assertTrue(section.name, SettingsCatalog.any { it.section == section })
        }
    }

    @Test
    fun groupsAndOptionsMatchTheCatalogue() {
        for (tree in trees) for (def in SettingsCatalog) {
            val groups = tree.groups(def.section)
            assertTrue(def.id, if (groups.isEmpty()) def.group == 0 else def.group in groups.indices)
            if (def.kind == SettingKind.Choice || def.kind == SettingKind.Slider) {
                assertEquals(def.id, def.options, tree.options(def.id).size)
                assertTrue(def.id, def.default in 0 until def.options)
            }
        }
    }

    @Test
    fun defaultsAreHeld() {
        assertEquals(1, settingDefault("NO01"))
        assertEquals(1, settingDefault("NW02"))
        assertEquals(null, settingDefault("PR11"))
        val kept = mapOf("AP06" to 1, "AP03" to 5, "AP03X" to 1, "PR11" to 0, "AP06b" to 0, "AP05" to 3, "AP04" to 2)
        assertEquals(mapOf("AP06" to 1, "AP03" to 5), validSettingRows(kept))
    }

    @Test
    fun searchWorksInEveryLanguageAndIgnoresAccents() {
        assertEquals("AP06", ids("AMOLED").first())
        assertTrue("AP06" in ids("noir pur"))
        assertTrue("AP06" in ids("чёрный"))
        assertTrue("AP06" in ids("черный"))
        assertTrue("AP06" in ids("czysta czern"))
        assertEquals("AP05", ids("contraste").first())
        assertTrue("CM40" in ids("exif"))
        assertTrue("SE34" in ids("BIOMETRIA"))
        assertTrue("GR07" in ids("mode lent"))
        assertTrue("CV11" in ids("имя для контакта"))
        assertTrue("DE09" in ids("diagnostyki"))
        assertTrue(ids("").isEmpty())
        assertTrue(ids("e").size <= 50)
    }
}
