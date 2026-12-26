package com.getqxchat.ui.core

import com.getqxchat.core.Network
import com.getqxchat.core.QxpClient
import com.getqxchat.core.QxpException
import com.getqxchat.core.SealedChanges
import com.getqxchat.core.SealedPage
import com.getqxchat.core.VaultFault
import com.getqxchat.core.VaultKey
import java.io.File
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Wraps and unwraps a vault secret under a key that never leaves the
 * platform key store (the Android Keystore). The data key and the
 * passphrase slot pass through here once per unlock.
 */
interface KeyGuard {
    /** Under a key made now: it takes the place of one of the same name, or this throws. */
    suspend fun wrap(secret: ByteArray): ByteArray

    /** Throws [VaultFailure] (`KeyLost`, `Cancelled`, `Unreadable`). */
    suspend fun unwrap(wrapped: ByteArray): ByteArray

    /**
     * Deletes what [wrapped] names in the key store, when the vault it opens is being erased.
     * [VaultFailure] when the key store refuses.
     */
    suspend fun forget(wrapped: ByteArray) {}

    /** The same guard under a key of [vault]'s own; a guard that names a key per wrap (the keyring) needs none. */
    fun forVault(vault: String): KeyGuard = this
}

/**
 * The vault in a directory of app-private storage. Records are sealed in
 * Rust (`qxp_core::appvault`); this class only moves them to and from
 * files, and keeps the key slot.
 *
 * Layout: `slot`, `state`, `pages/<conversation>.<index>` and
 * `media/<media>.<piece>` (cache blobs the core encrypts itself). Each file
 * is replaced by an atomic rename of a synced temporary file, so a crash
 * leaves the old record or the new one, never half of one. Pages are
 * written before the state.
 *
 * Beside the directory `D`: `D.new`, a vault not in its place yet;
 * `D.aside-<ms>`, one a newer one replaced; `D.erase-<ms>`, one being
 * erased. A vault changes place whole, by one rename, never while a save
 * is being written, and one opened before its folder left writes no more.
 *
 * The key slot and its unlock methods: [KeySlots].
 */
class FileVault(
    private val dir: File,
    private val guards: KeyGuards?,
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
) : Vault<FileVault.Opened> {
    private val slotFile = File(dir, "slot")
    private val stateFile = File(dir, "state")
    private val pagesDir = File(dir, "pages")
    private val mediaDir = File(dir, "media")
    private val parent = dir.absoluteFile.parentFile
    private val fresh = File(parent, "${dir.name}.new")

    /** Held by every write into [dir] and every change of place. */
    private val files = Mutex()

    /** Which vault is in [dir]: one more each time another takes the place, or none. Under [files]. */
    private var place = 0

    /** The vaults this process began to erase: not finding one of them is no failure. Under [files]. */
    private val erased = mutableListOf<VaultId>()

    /** The slot of the vault in place. It is written like any record: never into the folder of another vault. */
    private val slots = KeySlots(dir, guards, clock, { slotsBeside(dir) }) { vault, write ->
        onFiles {
            if (!vault.isIn(dir)) throw IOException("the vault left its place")
            write()
        }
    }

    override val methods: List<UnlockMethod> get() = slots.offered

    override fun existing(): UnlockMethod? = opens().firstOrNull()

    override fun opens(): List<UnlockMethod> {
        // Cut short between the two renames of `create`: the new vault takes its place.
        if (!dir.exists() && File(fresh, slotFile.name).exists()) fresh.renameTo(dir)
        return slots.opens()
    }

    override fun elapsedMs(): Long = clock()

    override suspend fun limits(): UnlockLimits = slots.limits()

    override fun acceptable(passphrase: Secret): Boolean = passphrase.withBytes { com.getqxchat.core.passphraseAcceptable(it) }

    override fun inPlace(): VaultId = try {
        KeySlots.idOf(slotFile.readBytes())
    } catch (_: IOException) {
        throw VaultFailure.ReadFailed
    }

    override fun idOf(opened: Opened): VaultId = opened.id

    /** [IOException] when the disk does not say: then nothing is written or erased. */
    private fun VaultId.isIn(folder: File): Boolean = File(folder, slotFile.name).let { it.exists() && KeySlots.idOf(it.readBytes()).name.contentEquals(name) }

    override suspend fun create(unlock: Unlock): Opened = createWith(unlock, null)

    override suspend fun create(passphrase: Unlock.WithPassphrase, also: Unlock): Opened = createWith(passphrase, also)

    private suspend fun createWith(unlock: Unlock, also: Unlock?): Opened {
        val key = vaultCall { VaultKey.create() }
        val new = KeySlots(fresh, guards, clock)
        val slot = try {
            new.first(key, unlock, also)
        } finally {
            unlock.close()
        }
        val at = onFiles {
            try {
                // Whole before it takes its place: until then the old vault is untouched. It keeps its key and its data.
                if (!fresh.deleteRecursively() || !fresh.mkdirs()) throw IOException("vault directory")
                new.install(slot)
                replaceBy(fresh)
                place
            } catch (e: Exception) {
                if (e !is IOException && e !is VaultFailure) throw e
                new.forgetAll(slot)
                fresh.deleteRecursively()
                throw e as? VaultFailure ?: VaultFailure.WriteFailed
            }
        }
        return Opened(key, KeySlots.idOf(slot), at)
    }

    /** Puts [vault] in the place of the one there, which is set aside; both stay where they were on failure. */
    private fun replaceBy(vault: File) {
        val old = if (dir.list().isNullOrEmpty()) null.also { dir.delete() } else leave(dir, ASIDE)
        if (!vault.renameTo(dir)) {
            old?.renameTo(dir)
            throw IOException("vault in its place")
        }
        place++
        runCatching { syncDirectory(parent) }
    }

    /** Renames a vault out of its place; returns where it is now. */
    private fun leave(vault: File, mark: String): File {
        val now = System.currentTimeMillis()
        val to = generateSequence(now) { it + 1 }.map { File(parent, "${dir.name}.$mark-$it") }.first { !it.exists() }
        val id = if (mark == ERASE) runCatching { KeySlots.idOf(File(vault, slotFile.name).readBytes()) }.getOrNull() else null
        if (!vault.renameTo(to)) throw IOException(mark)
        id?.let(erased::add)
        // Done, whatever the sync says: failing here would leave the vault half moved for the caller.
        runCatching { syncDirectory(parent) }
        return to
    }

    /** The slot files of the vaults here but the one in [folder]. */
    private fun slotsBeside(folder: File): List<File> = (listOf(dir, fresh) + marked(ASIDE)).filter { it != folder }.map { File(it, slotFile.name) }.filter { it.exists() }

    private fun marked(mark: String): List<File> = parent.listFiles { f -> f.name.startsWith("${dir.name}.$mark-") }.orEmpty().toList()

    override fun setAside(): List<SetAside> = marked(ASIDE).filter { File(it, slotFile.name).exists() }
        .map { SetAside(it.name, it.name.substringAfterLast('-').toLongOrNull() ?: 0) }.sortedByDescending { it.sinceMs }

    override suspend fun bringBack(id: String) = moving { replaceBy(asideNamed(id)) }

    private fun asideNamed(id: String): File = marked(ASIDE).firstOrNull { it.name == id } ?: throw IOException("no such vault")

    private suspend fun <T> onFiles(block: suspend () -> T): T = withContext(Dispatchers.IO) { files.withLock { block() } }

    private suspend fun moving(rename: () -> Unit) = onFiles {
        try {
            rename()
        } catch (_: IOException) {
            throw VaultFailure.WriteFailed
        }
    }

    override suspend fun readable(opened: Opened): List<StoredText> = withContext(Dispatchers.IO) {
        val pages = try {
            files.withLock { opened.readPages() }
        } catch (_: IOException) {
            emptyList()
        }
        opened.key.readableMessages(pages).map { StoredText(it.conversation, it.fromMe, it.sentAtMs.toLong(), it.text) }
    }

    override suspend fun unlock(unlock: Unlock): Opened = try {
        val (slot, at) = try {
            onFiles { slotFile.readBytes() to place }
        } catch (_: IOException) {
            throw VaultFailure.ReadFailed
        }
        val id = KeySlots.idOf(slot)
        try {
            Opened(slots.open(unlock, mayErase = true, slot), id, at)
        } catch (e: VaultFailure.Erased) {
            // The erasure the person turned on, of the vault that was tried and no other.
            try {
                destroy(id)
            } catch (_: VaultFailure.WriteFailed) {
                throw VaultFailure.EraseNotEnded
            }
            throw e
        }
    } finally {
        unlock.close()
    }

    // The second key is dropped, the open core keeps its own. The try that would erase the vault under it is refused.
    override suspend fun check(unlock: Unlock) = try {
        slots.open(unlock, mayErase = false).close()
    } finally {
        unlock.close()
    }

    override suspend fun add(vault: VaultId, current: Unlock, new: Unlock) = try {
        slots.add(vault, current, new)
    } finally {
        current.close()
    }

    override suspend fun remove(vault: VaultId, method: UnlockMethod) = slots.remove(vault, method)

    override suspend fun passphraseAnswers(vault: VaultId) = slots.passphraseAnswers(vault)

    override suspend fun setEraseAfter(vault: VaultId, tries: Int?) = slots.setEraseAfter(vault, tries)

    override suspend fun destroy(vault: VaultId?) {
        try {
            moving {
                // Another may have taken its place since.
                val folder = if (vault == null) dir.takeIf { it.exists() } else (listOf(dir) + marked(ASIDE)).firstOrNull { vault.isIn(it) }
                if (folder != null) {
                    leave(folder, ERASE)
                    if (folder == dir) place++
                } else if (vault != null && erased.none { it.name.contentEquals(vault.name) }) {
                    // Its slot is gone or changed: which folder is its own is not known, and what is there stays.
                    throw IOException("no such vault")
                }
            }
        } catch (_: VaultFailure) {
            throw VaultFailure.EraseNotBegun
        }
        finishErase()
    }

    override suspend fun eraseAside(id: String) {
        moving { leave(asideNamed(id), ERASE) }
        finishErase()
    }

    override suspend fun finishErase() = withContext(Dispatchers.IO) {
        // A new vault cut short before it took its place: the one it was to replace still stands.
        moving { if (fresh.exists() && slotFile.exists()) leave(fresh, ERASE) }
        for (vault in marked(ERASE)) {
            // The key first, then what it wraps: cut short after that, nothing left can be opened.
            val slot = File(vault, slotFile.name)
            runCatching { slot.readBytes() }.getOrNull()?.let { KeySlots(vault, guards, clock, { slotsBeside(vault) }).forgetAll(it) }
            if (slot.exists() && !slot.delete() || !vault.deleteRecursively()) throw VaultFailure.WriteFailed
        }
    }

    /** An unlocked vault: the key stays in Rust, records stay sealed here. [at]: the [place] it was opened in. */
    inner class Opened internal constructor(internal val key: VaultKey, internal val id: VaultId, private val at: Int) {
        /** The folder may hold another vault by now, or none, moved here or by another process: this one has nothing to do there. */
        private fun requireInPlace() {
            if (at != place || !id.isIn(dir)) throw IOException("the vault left its place")
        }

        /**
         * Opens the core from the stored records (see `QxpClient.fromVault`).
         * [networkFor] gives the way to the server when the Tor switch changes.
         */
        suspend fun openCore(signedConfig: ByteArray, network: Network, networkFor: (tor: Boolean) -> Network = { network }): UniffiCore {
            val (state, pages) = try {
                onFiles { readRecords() }
            } catch (_: IOException) {
                throw CoreFailure.Storage
            }
            val client = mapped { QxpClient.fromVault(signedConfig, key, state, pages, network) }
            return UniffiCore(client, this, networkFor)
        }

        internal suspend fun write(changes: SealedChanges) = onFiles {
            try {
                requireInPlace()
                if (changes.pages.isNotEmpty() && !pagesDir.isDirectory && !pagesDir.mkdirs()) throw IOException("pages directory")
                for (page in changes.pages) {
                    val file = File(pagesDir, "${page.conversation}.${page.index}")
                    when (val sealed = page.sealed) {
                        null -> if (file.exists() && !file.delete()) throw IOException("delete page")
                        else -> writeAtomically(file, sealed)
                    }
                }
                if (changes.media.isNotEmpty() && !mediaDir.isDirectory && !mediaDir.mkdirs()) throw IOException("media directory")
                for (blob in changes.media) {
                    val media = blob.media.takeIf { MEDIA_ID.matches(it) } ?: throw IOException("media id")
                    when (val bytes = blob.bytes) {
                        null -> mediaDir.listFiles { f -> f.name.startsWith("$media.") }.orEmpty().forEach { if (!it.delete()) throw IOException("delete media") }
                        else -> writeAtomically(File(mediaDir, "$media.${blob.piece}"), bytes)
                    }
                }
                changes.state?.let { writeAtomically(stateFile, it) }
            } catch (_: IOException) {
                throw VaultFailure.WriteFailed
            }
        }

        /** A cache blob as the core wrote it (encrypted by the core); null when it is not on disk. */
        internal suspend fun mediaBlob(media: String, piece: UInt): ByteArray? = withContext(Dispatchers.IO) {
            if (!MEDIA_ID.matches(media)) throw CoreFailure.Invalid
            File(mediaDir, "$media.$piece").takeIf { it.isFile }?.readBytes()
        }

        private fun readRecords(): Pair<ByteArray?, List<SealedPage>> = (if (stateFile.exists()) stateFile.readBytes() else null) to readPages()

        /** Every page file; a damaged one costs itself, and a file that is not a page is left there. */
        internal fun readPages(): List<SealedPage> {
            requireInPlace()
            // A temporary file is a write cut short before its rename: the
            // record it was replacing still holds, so it is only removed.
            val (unfinished, files) = pagesDir.listFiles().orEmpty().partition { it.name.endsWith(TMP_SUFFIX) }
            unfinished.forEach { it.delete() }
            return files.mapNotNull { file ->
                val match = PAGE_NAME.matchEntire(file.name) ?: return@mapNotNull null
                val index = match.groupValues[2].toUIntOrNull() ?: return@mapNotNull null
                // A file the disk no longer gives is a page that does not open.
                val sealed = try {
                    file.readBytes()
                } catch (_: IOException) {
                    null
                }
                SealedPage(match.groupValues[1], index, sealed)
            }
        }
    }

    private companion object {
        const val ASIDE = "aside"
        const val ERASE = "erase"
        /** Base64url of a 16-byte conversation id, then the page index. */
        val PAGE_NAME = Regex("([A-Za-z0-9_-]{22})\\.([0-9]{1,10})")
        /** Base64url of a 16-byte media id: the only names written under media/. */
        val MEDIA_ID = Regex("[A-Za-z0-9_-]{22}")
    }
}

private const val TMP_SUFFIX = ".tmp"

internal fun writeAtomically(file: File, bytes: ByteArray) {
    val tmp = File(file.parentFile, file.name + TMP_SUFFIX)
    try {
        tmp.outputStream().use { out ->
            out.write(bytes)
            out.fd.sync()
        }
    } catch (e: IOException) {
        // A full disk: the old record holds, and the half of a new one gives its room back.
        tmp.delete()
        throw e
    }
    try {
        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    } catch (_: AtomicMoveNotSupportedException) {
        // App-private storage is one file system; this would be a bug.
        tmp.delete()
        throw IOException("no atomic rename")
    }
    syncDirectory(file.parentFile)
}

/** A rename survives a power cut only once its directory is synced. */
private fun syncDirectory(dir: File) = FileChannel.open(dir.toPath(), StandardOpenOption.READ).use { it.force(true) }

/**
 * Calls the vault bindings. A secret passed as a byte array is copied into
 * Rust memory, which Rust zeroes after use; the Kotlin array stays the
 * caller's to zero.
 */
internal inline fun <T> vaultCall(call: () -> T): T = try {
    call()
} catch (e: QxpException.Vault) {
    throw when (e.fault) {
        VaultFault.WRONG_PASSPHRASE -> VaultFailure.WrongPassphrase
        VaultFault.WEAK_PASSPHRASE -> VaultFailure.WeakPassphrase
        VaultFault.NEWER_FORMAT -> VaultFailure.Newer
        VaultFault.UNKNOWN_FORMAT, VaultFault.TRUNCATED, VaultFault.ENVELOPE, VaultFault.TAMPERED,
        VaultFault.PARAMETERS, VaultFault.RANDOM -> VaultFailure.Unreadable
    }
} catch (e: QxpException.Invalid) {
    throw VaultFailure.Unreadable
}
