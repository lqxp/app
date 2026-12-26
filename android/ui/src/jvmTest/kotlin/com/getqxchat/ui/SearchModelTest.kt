package com.getqxchat.ui

import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.SearchHit
import com.getqxchat.ui.screens.search.SearchModel
import com.getqxchat.ui.screens.search.SearchStatus
import java.util.concurrent.Executors
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private fun hit(n: Int, chat: String = "a") = SearchHit(ContactId(chat), Message(MessageId("m$n"), false, "text $n", n * 1000L, Delivery.Received))

/** The search state holder: paging, the bounds, stale answers, scoping. */
class SearchModelTest {
    private val pool = Executors.newSingleThreadExecutor()
    private val scope = CoroutineScope(SupervisorJob() + pool.asCoroutineDispatcher())

    @After
    fun stop() = pool.shutdownNow().let {}

    private class Call(val text: String, val contact: ContactId?, val limit: Int, val offset: Int)

    private fun until(what: String, cond: () -> Boolean) {
        val end = System.nanoTime() + 5_000_000_000L
        while (!cond()) {
            check(System.nanoTime() < end) { "timed out: $what" }
            Thread.sleep(2)
        }
    }

    private fun model(contact: ContactId? = null, calls: MutableList<Call> = CopyOnWriteArrayList(), run: suspend (Call) -> List<SearchHit>) =
        SearchModel(scope, contact, debounceMs = 0) { t, c, l, o -> Call(t, c, l, o).also(calls::add).let { run(it) } }

    @Test
    fun aQueryWithoutAWordOfTwoLettersShowsTheHintAndAsksNothing() {
        val calls = CopyOnWriteArrayList<Call>()
        val m = model(calls = calls) { emptyList() }
        m.setQuery("a b ")
        assertEquals(SearchStatus.Hint, m.state.value.status)
        m.setQuery("   ")
        assertEquals(SearchStatus.Idle, m.state.value.status)
        Thread.sleep(50)
        assertTrue(calls.isEmpty())
    }

    @Test
    fun pagesOfThirtyAreAskedForUntilAShortOne() {
        val calls = CopyOnWriteArrayList<Call>()
        val m = model(calls = calls) { c -> (c.offset until minOf(c.offset + c.limit, 70)).map(::hit) }
        m.setQuery("  hello ")
        until("first page") { m.state.value.status == SearchStatus.Done }
        assertEquals(30, m.state.value.hits.size)
        assertTrue(m.state.value.more)
        assertEquals(listOf("hello", null, "30", "0"), calls.single().let { listOf(it.text, it.contact?.raw, it.limit.toString(), it.offset.toString()) })
        m.more()
        until("second") { m.state.value.hits.size == 60 && m.state.value.status == SearchStatus.Done }
        m.more()
        until("third") { m.state.value.hits.size == 70 && m.state.value.status == SearchStatus.Done }
        assertFalse(m.state.value.more)
        assertEquals(listOf(0, 30, 60), calls.map { it.offset })
        assertEquals((0 until 70).map { "m$it" }, m.state.value.hits.map { it.message.id.raw })
    }

    @Test
    fun noneAndFailedAreStates() {
        val m = model { emptyList() }
        m.setQuery("zzz")
        until("none") { m.state.value.status == SearchStatus.Done }
        assertTrue(m.state.value.hits.isEmpty())
        val f = model { error("boom") }
        f.setQuery("zzz")
        until("failed") { f.state.value.status == SearchStatus.Failed }
        // Typing again tries again.
        val ok = model { listOf(hit(1)) }
        ok.setQuery("zzz")
        until("ok") { ok.state.value.hits.size == 1 }
    }

    @Test
    fun theCoreBoundOfTenThousandStopsThePaging() {
        val calls = CopyOnWriteArrayList<Call>()
        val m = model(calls = calls) { c -> (c.offset until c.offset + c.limit).map(::hit) }
        m.setQuery("many")
        until("first") { m.state.value.status == SearchStatus.Done }
        while (m.state.value.more) {
            val shown = m.state.value.hits.size
            m.more()
            until("page after $shown") { m.state.value.hits.size > shown && m.state.value.status == SearchStatus.Done }
        }
        assertTrue(calls.all { it.offset <= 10_000 })
        assertTrue(m.state.value.hits.size >= 10_000)
        assertTrue(m.state.value.capped)
        assertFalse(m.state.value.more)
        val asked = calls.size
        m.more()
        Thread.sleep(30)
        assertEquals(asked, calls.size)
    }

    @Test
    fun aStaleAnswerIsIgnored() = runBlocking {
        val first = CompletableDeferred<List<SearchHit>>()
        val m = model { c -> if (c.text == "first") first.await() else listOf(hit(2)) }
        m.setQuery("first")
        until("asked") { m.state.value.status == SearchStatus.Loading }
        m.setQuery("second")
        until("second done") { m.state.value.status == SearchStatus.Done }
        first.complete(listOf(hit(1)))
        Thread.sleep(50)
        assertEquals(listOf("m2"), m.state.value.hits.map { it.message.id.raw })
        assertEquals("second", m.state.value.searched)
    }

    @Test
    fun oneConversationIsPassedToTheCore() {
        val calls = CopyOnWriteArrayList<Call>()
        val m = model(ContactId("bob"), calls) { listOf(hit(1, "bob")) }
        m.setQuery("hi there")
        until("done") { m.state.value.status == SearchStatus.Done }
        assertEquals("bob", calls.single().contact?.raw)
    }
}
