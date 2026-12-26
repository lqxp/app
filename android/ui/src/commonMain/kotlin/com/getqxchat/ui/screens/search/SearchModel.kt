package com.getqxchat.ui.screens.search

import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.SearchHit
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Hits come 30 at a time; the core allows an offset of at most 10 000. */
const val SEARCH_PAGE = 30
const val SEARCH_MAX_OFFSET = 10_000

/** Which search is open: every conversation, or just [contact]. */
data class SearchScope(val contact: ContactId?)

enum class SearchStatus { Idle, Hint, Loading, Done, Failed }

data class SearchUi(
    val query: String = "",
    /** The text the [hits] are for (the query may change while a page loads). */
    val searched: String = "",
    val hits: List<SearchHit> = emptyList(),
    val more: Boolean = false,
    val status: SearchStatus = SearchStatus.Idle,
) {
    /** The last page was full but the core's bound is reached. */
    val capped: Boolean get() = status == SearchStatus.Done && !more && hits.size >= SEARCH_MAX_OFFSET
}

/** Whether another page can exist: this one was full and the core's offset bound is not reached. */
fun hasMore(shown: Int, pageSize: Int): Boolean = pageSize >= SEARCH_PAGE && shown < SEARCH_MAX_OFFSET

/**
 * One search sheet: the typed text, debounced, then the core's local search paged by
 * [SEARCH_PAGE]. [contact] limits it to one conversation. An answer to a query that was typed
 * over meanwhile is dropped. Use it from one thread (the UI scope); [run] is the core call.
 */
class SearchModel(
    private val scope: CoroutineScope,
    private val contact: ContactId?,
    private val debounceMs: Long = 250,
    private val run: suspend (text: String, contact: ContactId?, limit: Int, offset: Int) -> List<SearchHit>,
) {
    private val _state = MutableStateFlow(SearchUi())
    val state: StateFlow<SearchUi> = _state.asStateFlow()
    private var seq = 0
    private var job: Job? = null

    fun setQuery(query: String) {
        job?.cancel()
        seq++
        val text = query.trim()
        _state.value = when {
            text.isEmpty() -> SearchUi(query = query)
            !searchable(text) -> SearchUi(query = query, status = SearchStatus.Hint)
            else -> _state.value.copy(query = query)
        }
        if (text.isNotEmpty() && searchable(text)) job = scope.launch {
            delay(debounceMs)
            load(text, reset = true)
        }
    }

    /** The next page of the text the hits are for. */
    fun more() {
        val now = _state.value
        if (!now.more || now.status == SearchStatus.Loading) return
        job = scope.launch { load(now.searched, reset = false) }
    }

    fun stop() {
        job?.cancel()
        seq++
    }

    private suspend fun load(text: String, reset: Boolean) {
        val mine = ++seq
        _state.value = _state.value.let { if (reset) it.copy(hits = emptyList(), more = false, status = SearchStatus.Loading, searched = text) else it.copy(status = SearchStatus.Loading) }
        try {
            val offset = _state.value.hits.size
            val page = run(text, contact, SEARCH_PAGE, offset)
            if (mine != seq) return
            // A message that came meanwhile moves the pages: what is already shown is not shown twice.
            val hits = (_state.value.hits + page).distinctBy { it.contact to it.message.id }
            _state.value = _state.value.copy(hits = hits, more = hits.size > offset && hasMore(offset + page.size, page.size), status = SearchStatus.Done)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (mine == seq) _state.value = _state.value.copy(status = SearchStatus.Failed)
        }
    }
}
