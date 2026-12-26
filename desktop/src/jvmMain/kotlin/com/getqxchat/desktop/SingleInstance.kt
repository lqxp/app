package com.getqxchat.desktop

import java.io.IOException
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.channels.ServerSocketChannel
import java.nio.channels.SocketChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.PosixFilePermissions

/**
 * One app per user. The first instance holds a lock on a file and listens on a Unix socket next
 * to it; a second one finds the lock taken, asks the first to show its window and exits.
 * The kernel drops the lock when the process dies, so a crash never leaves a stale lock.
 */
class SingleInstance private constructor(private val lock: FileLock, private val server: ServerSocketChannel) {
    /** Calls [onShow] (on a background thread) each time another launch asks for the window. */
    fun listen(onShow: () -> Unit) {
        Thread({
            while (server.isOpen) {
                val peer = try {
                    server.accept()
                } catch (_: IOException) {
                    break
                }
                peer.use {
                    if (readShow(it)) onShow()
                }
            }
        }, "single-instance").apply { isDaemon = true }.start()
    }

    /** Non-blocking with a deadline: a peer that connects and stays silent cannot hold the loop. */
    private fun readShow(peer: SocketChannel): Boolean {
        peer.configureBlocking(false)
        val buf = ByteBuffer.allocate(SHOW.size)
        val deadline = System.nanoTime() + 1_000_000_000L
        while (buf.hasRemaining() && System.nanoTime() < deadline) {
            if (peer.read(buf) < 0) break
            if (buf.hasRemaining()) Thread.sleep(10)
        }
        return !buf.hasRemaining() && buf.array().contentEquals(SHOW)
    }

    fun release() {
        server.close()
        lock.release()
    }

    companion object {
        private val SHOW = "show\n".toByteArray()

        /** The instance lock, or null after waking the instance that already runs. */
        fun acquire(dir: Path = defaultDir()): SingleInstance? {
            Files.createDirectories(dir, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")))
            val channel = FileChannel.open(dir.resolve("instance.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE)
            val lock = channel.tryLock()
            val socket = dir.resolve("instance.sock")
            if (lock == null) {
                channel.close()
                wake(socket)
                return null
            }
            // The previous holder is dead (we have its lock), so its socket file is stale.
            Files.deleteIfExists(socket)
            val server = ServerSocketChannel.open(StandardProtocolFamily.UNIX).bind(UnixDomainSocketAddress.of(socket))
            return SingleInstance(lock, server)
        }

        private fun wake(socket: Path) {
            try {
                SocketChannel.open(UnixDomainSocketAddress.of(socket)).use { it.write(ByteBuffer.wrap(SHOW)) }
            } catch (e: IOException) {
                System.err.println("another instance holds the lock but did not answer: $e")
            }
        }

        /** `$XDG_RUNTIME_DIR` is per user, mode 0700 and cleared at logout. */
        private fun defaultDir(): Path {
            val runtime = System.getenv("XDG_RUNTIME_DIR")?.takeIf { it.isNotEmpty() }
                ?: return Path.of(System.getProperty("user.home"), ".cache", "qxchat")
            return Path.of(runtime, "qxchat")
        }
    }
}
