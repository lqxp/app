package com.getqxchat.desktop

import java.awt.Color
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What a paste or a drop carries: pictures and files are read, text and unreadable things are not. */
class AttachmentInputTest {
    private fun carrying(flavor: DataFlavor, data: Any) = object : Transferable {
        override fun getTransferDataFlavors() = arrayOf(flavor)
        override fun isDataFlavorSupported(f: DataFlavor) = f == flavor
        override fun getTransferData(f: DataFlavor) = data
    }

    @Test
    fun aPastedPictureIsAPng() {
        val image = BufferedImage(8, 6, BufferedImage.TYPE_INT_ARGB).apply { createGraphics().apply { color = Color.RED; fillRect(0, 0, 8, 6) } }
        val t = carrying(DataFlavor.imageFlavor, image)
        assertTrue(carriesAttachments(t))
        val files = attachmentsOf(t)
        assertEquals(1, files.size)
        assertEquals("image/png", files[0].mime)
        val back = ImageIO.read(ByteArrayInputStream(files[0].bytes))
        assertEquals(8, back.width)
        assertEquals(6, back.height)
    }

    @Test
    fun droppedFilesAreReadWholeAndOnlyFiles() {
        val dir = kotlin.io.path.createTempDirectory().toFile()
        val doc = File(dir, "plan.pdf").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val folder = File(dir, "folder").apply { mkdir() }
        val files = attachmentsOf(carrying(DataFlavor.javaFileListFlavor, listOf(doc, folder, File(dir, "gone.bin"))))
        assertEquals(listOf("plan.pdf"), files.map { it.name })
        assertEquals(listOf<Byte>(1, 2, 3), files[0].bytes.toList())
    }

    @Test
    fun textCarriesNothing() {
        val t = StringSelection("hello")
        assertTrue(!carriesAttachments(t))
        assertTrue(attachmentsOf(t).isEmpty())
    }
}
