package com.textsnap.app.ui.notes

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.textsnap.app.data.local.FolderEntity
import com.textsnap.app.data.local.NoteEntity
import com.textsnap.app.data.repository.FolderRepository
import com.textsnap.app.data.repository.NoteRepository
import com.textsnap.app.data.repository.NoteSortOrder
import com.textsnap.app.ocr.ImageUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface NotesFilter {
    data object All : NotesFilter
    data object Pinned : NotesFilter
    data class Folder(val folderId: Long) : NotesFilter
}

data class NotesListUiState(
    val notes: List<NoteEntity> = emptyList(),
    val folders: List<FolderEntity> = emptyList(),
    val searchQuery: String = "",
    val activeFilter: NotesFilter = NotesFilter.All,
    val sortOrder: NoteSortOrder = NoteSortOrder.NEWEST,
    val selectedNoteIds: Set<Long> = emptySet(),
    val isImportingImage: Boolean = false
) {
    val isSelectionMode: Boolean get() = selectedNoteIds.isNotEmpty()
}

@HiltViewModel
class NotesListViewModel @Inject constructor(
    private val noteRepository: NoteRepository,
    private val folderRepository: FolderRepository
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val activeFilter = MutableStateFlow<NotesFilter>(NotesFilter.All)
    private val sortOrder = MutableStateFlow(NoteSortOrder.NEWEST)
    private val selectedNoteIds = MutableStateFlow<Set<Long>>(emptySet())
    private val isImportingImage = MutableStateFlow(false)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val filteredNotesFlow = combine(searchQuery, activeFilter) { query, filter ->
        query.trim() to filter
    }.flatMapLatest { (query, filter) ->
        if (query.isNotEmpty()) {
            noteRepository.searchNotes(query)
        } else {
            when (filter) {
                NotesFilter.All -> noteRepository.observeAllNotes()
                NotesFilter.Pinned -> noteRepository.observePinnedNotes()
                is NotesFilter.Folder -> noteRepository.observeNotesByFolder(filter.folderId)
            }
        }
    }

    val uiState: StateFlow<NotesListUiState> = combine(
        filteredNotesFlow,
        folderRepository.observeAllFolders(),
        searchQuery,
        activeFilter,
        sortOrder,
        selectedNoteIds,
        isImportingImage
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val rawNotes = values[0] as List<NoteEntity>
        val order = values[4] as NoteSortOrder
        val sortedNotes = when (order) {
            NoteSortOrder.NEWEST -> rawNotes.sortedWith(
                compareByDescending<NoteEntity> { it.isPinned }.thenByDescending { it.updatedAt }
            )
            NoteSortOrder.OLDEST -> rawNotes.sortedWith(
                compareByDescending<NoteEntity> { it.isPinned }.thenBy { it.updatedAt }
            )
            NoteSortOrder.ALPHABETICAL -> rawNotes.sortedWith(
                compareByDescending<NoteEntity> { it.isPinned }.thenBy { it.title.lowercase() }
            )
        }
        @Suppress("UNCHECKED_CAST")
        NotesListUiState(
            notes = sortedNotes,
            folders = values[1] as List<FolderEntity>,
            searchQuery = values[2] as String,
            activeFilter = values[3] as NotesFilter,
            sortOrder = order,
            selectedNoteIds = values[5] as Set<Long>,
            isImportingImage = values[6] as Boolean
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = NotesListUiState()
    )

    fun onSearchQueryChange(query: String) {
        searchQuery.value = query
    }

    fun onFilterChange(filter: NotesFilter) {
        activeFilter.value = filter
    }

    fun onSortOrderChange(order: NoteSortOrder) {
        sortOrder.value = order
    }

    fun toggleNoteSelection(noteId: Long) {
        selectedNoteIds.update { current ->
            if (noteId in current) current - noteId else current + noteId
        }
    }

    fun clearSelection() {
        selectedNoteIds.value = emptySet()
    }

    fun deleteSelectedNotes() {
        val ids = selectedNoteIds.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            noteRepository.softDeleteNotesByIds(ids)
            selectedNoteIds.value = emptySet()
        }
    }

    fun moveSelectedNotesToFolder(folderId: Long?) {
        val ids = selectedNoteIds.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            noteRepository.moveNotesToFolder(ids, folderId)
            selectedNoteIds.value = emptySet()
        }
    }

    fun softDeleteNote(note: NoteEntity) {
        viewModelScope.launch {
            noteRepository.softDeleteNote(note.id)
        }
    }

    fun restoreNote(noteId: Long) {
        viewModelScope.launch {
            noteRepository.restoreNote(noteId)
        }
    }

    fun togglePinned(note: NoteEntity) {
        viewModelScope.launch {
            noteRepository.togglePinned(note.id, !note.isPinned)
        }
    }

    fun createFolder(name: String, colorHex: Long = 0xFF3949AB) {
        if (name.isBlank()) return
        viewModelScope.launch {
            folderRepository.createFolder(name, colorHex)
        }
    }

    fun importGalleryImage(context: Context, uri: Uri, onReady: (String) -> Unit) {
        viewModelScope.launch {
            isImportingImage.value = true
            val path = ImageUtils.copyUriToInternalScanFile(context, uri)
            isImportingImage.value = false
            if (path != null) {
                onReady(path)
            }
        }
    }
}
