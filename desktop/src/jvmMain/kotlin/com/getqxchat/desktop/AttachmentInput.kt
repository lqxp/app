package com.getqxchat.desktop

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import com.getqxchat.ui.screens.PickedFile
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTarget
import java.awt.dnd.DropTargetAdapter
import java.awt.dnd.DropTargetDropEvent
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

/** Whether a paste or a drop holds a picture or files (cheap: nothing is read). */
fun carriesAttachments(t: Transferable): Boolean =
    t.isDataFlavorSupported(DataFlavor.javaFileListFlavor) || t.isDataFlavorSupported(DataFlavor.imageFlavor)

/** The files or the picture [t] holds, read whole (blocking: call off the UI thread); text and unreadable things give none. */
fun attachmentsOf(t: Transferable): List<PickedFile> = try {
    when {
        t.isDataFlavorSupported(DataFlavor.javaFileListFlavor) ->
            (t.getTransferData(DataFlavor.javaFileListFlavor) as? List<*>).orEmpty().filterIsInstance<java.io.File>()
                .filter { it.isFile && it.length() <= PickedFile.MAX_BYTES }
                .mapNotNull { file ->
                    try {
                        PickedFile(file.name, java.nio.file.Files.probeContentType(file.toPath()) ?: "application/octet-stream", file.readBytes())
                    } catch (_: java.io.IOException) {
                        null
                    }
                }
        t.isDataFlavorSupported(DataFlavor.imageFlavor) -> {
            val image = t.getTransferData(DataFlavor.imageFlavor) as? java.awt.Image
            val width = image?.getWidth(null) ?: -1
            val height = image?.getHeight(null) ?: -1
            if (image == null || width <= 0 || height <= 0) {
                emptyList()
            } else {
                val canvas = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB).apply { createGraphics().apply { drawImage(image, 0, 0, null); dispose() } }
                val png = ByteArrayOutputStream().also { ImageIO.write(canvas, "png", it) }.toByteArray()
                listOf(PickedFile("image.png", "image/png", png))
            }
        }
        else -> emptyList()
    }
} catch (_: java.io.IOException) {
    emptyList()
} catch (_: java.awt.datatransfer.UnsupportedFlavorException) {
    emptyList()
}

/** What [t] holds, copied out now: a drop's data is gone once the drop completes. */
fun held(t: Transferable): Transferable {
    val flavor = listOf(DataFlavor.javaFileListFlavor, DataFlavor.imageFlavor).firstOrNull { t.isDataFlavorSupported(it) } ?: return t
    val data = try { t.getTransferData(flavor) } catch (_: java.io.IOException) { return t }
    return object : Transferable {
        override fun getTransferDataFlavors() = arrayOf(flavor)
        override fun isDataFlavorSupported(f: DataFlavor) = f == flavor
        override fun getTransferData(f: DataFlavor) = data
    }
}

/** Ctrl or Cmd+V with a picture or files on the clipboard: they go to [send] and the key is consumed; text pastes as usual. */
fun pasteAttachments(e: KeyEvent, send: (Transferable) -> Unit): Boolean {
    if (e.type != KeyEventType.KeyDown || e.key != Key.V || !(e.isCtrlPressed || e.isMetaPressed)) return false
    val onClipboard = try {
        Toolkit.getDefaultToolkit().systemClipboard.getContents(null)
    } catch (_: IllegalStateException) {
        null
    } ?: return false
    if (!carriesAttachments(onClipboard)) return false
    send(held(onClipboard))
    return true
}

/** Files dropped on [window] go to [send]. */
fun acceptDrops(window: java.awt.Window, send: (Transferable) -> Unit) {
    window.dropTarget = DropTarget(
        window, DnDConstants.ACTION_COPY,
        object : DropTargetAdapter() {
            override fun drop(event: DropTargetDropEvent) {
                if (!carriesAttachments(event.transferable)) return event.rejectDrop()
                event.acceptDrop(DnDConstants.ACTION_COPY)
                send(held(event.transferable))
                event.dropComplete(true)
            }
        },
    )
}
