package com.klaver.notes.data.model

import android.content.ContextWrapper
import com.klaver.notes.data.dao.BaseNoteDao
import com.klaver.notes.utils.log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn

class SearchResult(
    context: ContextWrapper,
    scope: CoroutineScope,
    var baseNoteDao: BaseNoteDao,
    private val transform: (List<BaseNote>) -> List<Item>,
) {

    private data class SearchParams(
        val keyword: String,
        val folder: Folder,
        val label: String?,
        val hidden: Boolean,
    )

    private val searchParams = MutableStateFlow<SearchParams?>(null)

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _keyword = MutableStateFlow("")

    /**
     * The keyword of the results last given. Another keyword may give the same list, which
     * [results] does not give again: the cards that show where the keyword is (the text of the
     * pages of a document) follow this one (21b, A12).
     */
    val keyword: StateFlow<String> = _keyword.asStateFlow()

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    private val resultFlow: Flow<List<Item>> =
        searchParams
            .debounce(100)
            .distinctUntilChanged()
            .flatMapLatest { params ->
                if (params == null) {
                    _isLoading.value = false
                    flowOf(emptyList())
                } else {
                    _isLoading.value = true
                    baseNoteDao
                        .getByKeyword(params.keyword, params.folder, params.label, params.hidden)
                        .map { transform(it) }
                        .onEach {
                            _keyword.value = params.keyword
                            _isLoading.value = false
                        }
                        .catch {
                            _isLoading.value = false
                            context.log(TAG, throwable = it)
                            emit(emptyList())
                        }
                        .onCompletion { _isLoading.value = false }
                }
            }
            .flowOn(Dispatchers.IO)

    val results: StateFlow<List<Item>> =
        resultFlow.stateIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList(),
        )

    /** Searches [keyword] in the notes of [folder], among the hidden notes if [hidden]. */
    fun fetch(keyword: String, folder: Folder, label: String?, hidden: Boolean = false) {
        searchParams.value = SearchParams(keyword, folder, label, hidden)
    }

    val value: List<Item>
        get() = results.value

    companion object {
        private const val TAG = "SearchResult"
    }
}

val SearchResult?.isEmpty: Boolean
    get() = this?.value?.isEmpty() == true
