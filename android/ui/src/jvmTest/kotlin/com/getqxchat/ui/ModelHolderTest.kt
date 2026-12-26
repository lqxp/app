package com.getqxchat.ui

import com.getqxchat.core.Network
import com.getqxchat.ui.core.FileVault
import com.getqxchat.ui.core.Secret
import com.getqxchat.ui.state.ModelHolder
import com.getqxchat.ui.state.Phase
import java.io.File
import java.nio.file.Files
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The state holder outlives the screen that shows it: an activity's view
 * models going (the task swiped away) leaves the model, its scope and its
 * core running; only the holder's close stops them.
 */
class ModelHolderTest {
    private val config = File(requireNotNull(System.getProperty("qxp.testConfig")) { "run through Gradle" }).readBytes()

    @Test
    fun theModelOutlivesTheActivityAndStopsWithTheHolder() = runBlocking<Unit> {
        val dir = Files.createTempDirectory("qxp-holder").toFile()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
        val holder = ModelHolder(scope) { s -> com.getqxchat.ui.state.AppModel(FileVault(dir, null), { it.openCore(config, Network.Offline) }, s) }
        val model = holder.model
        withTimeout(60.seconds) { model.state.first { it is Phase.CreateVault } }
        // A new screen (an activity made again after the task was swiped away) gets the same model.
        assertSame(model, holder.model)
        assertTrue(scope.isActive)
        model.createVault(Secret.of("a passphrase of 2026 for tests"), Secret.of("a passphrase of 2026 for tests"))
        withTimeout(60.seconds) { model.state.first { it is Phase.Onboarding } }
        holder.close()
        assertFalse(scope.isActive)
        dir.deleteRecursively()
    }
}
