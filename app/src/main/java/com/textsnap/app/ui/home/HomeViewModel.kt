package com.textsnap.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.textsnap.app.data.local.NoteEntity
import com.textsnap.app.data.repository.NoteRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class HomeUiState(
    val searchQuery: String = "",
    val pinnedNotes: List<NoteEntity> = emptyList(),
    val recentNotes: List<NoteEntity> = emptyList(),
    val totalNoteCount: Int = 0
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    noteRepository: NoteRepository
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")

    val uiState: StateFlow<HomeUiState> = combine(
        noteRepository.observeAllNotes(),
        searchQuery
    ) { allNotes, query ->
        val trimmed = query.trim()
        val filtered = if (trimmed.isEmpty()) {
            allNotes
        } else {
            allNotes.filter {
                it.title.contains(trimmed, ignoreCase = true) ||
                    it.content.contains(trimmed, ignoreCase = true) ||
                    it.tags.contains(trimmed, ignoreCase = true)
            }
        }
        HomeUiState(
            searchQuery = query,
            pinnedNotes = filtered.filter { it.isPinned }.take(6),
            recentNotes = filtered.filter { !it.isPinned }.take(8),
            totalNoteCount = allNotes.size
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState()
    )

    fun onSearchQueryChange(query: String) {
        searchQuery.value = query
    }
}
