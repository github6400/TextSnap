package com.textsnap.app.ui.editor

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.textsnap.app.data.local.FolderEntity
import com.textsnap.app.data.local.UserPreferencesRepository
import com.textsnap.app.data.repository.FolderRepository
import com.textsnap.app.data.repository.NoteRepository
import com.textsnap.app.ocr.ImageUtils
import com.textsnap.app.ocr.TextRecognitionEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class SaveStatus {
    IDLE,
    SAVING,
    SAVED
}

data class NoteEditorUiState(
    val noteId: Long = 0L,
    val title: String = "",
    val content: String = "",
    val rawOcrText: String? = null,
    val folderId: Long? = null,
    val tags: String = "",
    val imagePath: String? = null,
    val isPinned: Boolean = false,
    val colorTag: Int = 0,
    val wordCount: Int = 0,
    val charCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val folders: List<FolderEntity> = emptyList(),
    val saveStatus: SaveStatus = SaveStatus.IDLE,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isReRunningOcr: Boolean = false
)

@OptIn(FlowPreview::class)
@HiltViewModel
class NoteEditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val noteRepository: NoteRepository,
    private val folderRepository: FolderRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val textRecognitionEngine: TextRecognitionEngine
) : ViewModel() {

    private val initialNoteId: Long = savedStateHandle["noteId"] ?: 0L

    private val _uiState = MutableStateFlow(NoteEditorUiState(noteId = initialNoteId))
    val uiState: StateFlow<NoteEditorUiState> = _uiState.asStateFlow()

    private val undoStack = ArrayDeque<String>()
    private val redoStack = ArrayDeque<String>()
    private var isLoaded = false

    private val editableSnapshotFlow = MutableStateFlow(EditorSnapshot())

    private data class EditorSnapshot(
        val title: String = "",
        val content: String = "",
        val folderId: Long? = null,
        val tags: String = "",
        val isPinned: Boolean = false,
        val colorTag: Int = 0
    )

    init {
        viewModelScope.launch {
            if (initialNoteId > 0L) {
                val note = noteRepository.getNoteById(initialNoteId)
                if (note != null) {
                    _uiState.update {
                        it.copy(
                            noteId = note.id,
                            title = note.title,
                            content = note.content,
                            rawOcrText = note.rawOcrText,
                            folderId = note.folderId,
                            tags = note.tags,
                            imagePath = note.imagePath,
                            isPinned = note.isPinned,
                            colorTag = note.colorTag,
                            wordCount = note.wordCount,
                            charCount = note.content.length,
                            createdAt = note.createdAt,
                            updatedAt = note.updatedAt,
                            saveStatus = SaveStatus.SAVED
                        )
                    }
                    editableSnapshotFlow.value = EditorSnapshot(
                        title = note.title,
                        content = note.content,
                        folderId = note.folderId,
                        tags = note.tags,
                        isPinned = note.isPinned,
                        colorTag = note.colorTag
                    )
                }
            }
            isLoaded = true
        }

        viewModelScope.launch {
            folderRepository.observeAllFolders().collectLatest { folders ->
                _uiState.update { it.copy(folders = folders) }
            }
        }

        viewModelScope.launch {
            editableSnapshotFlow
                .debounce(350L)
                .distinctUntilChanged()
                .collectLatest { snapshot ->
                    if (!isLoaded) return@collectLatest
                    if (snapshot.title.isBlank() && snapshot.content.isBlank() && _uiState.value.noteId == 0L) {
                        return@collectLatest
                    }
                    persistNote(snapshot)
                }
        }
    }

    fun onTitleChange(newTitle: String) {
        _uiState.update { it.copy(title = newTitle, saveStatus = SaveStatus.SAVING) }
        emitSnapshot()
    }

    fun onContentChange(newContent: String) {
        val current = _uiState.value.content
        if (current != newContent) {
            undoStack.addLast(current)
            if (undoStack.size > 40) undoStack.removeFirst()
            redoStack.clear()
        }
        _uiState.update {
            it.copy(
                content = newContent,
                wordCount = NoteRepository.countWords(newContent),
                charCount = newContent.length,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                saveStatus = SaveStatus.SAVING
            )
        }
        emitSnapshot()
    }

    fun onTagsChange(newTags: String) {
        _uiState.update { it.copy(tags = newTags, saveStatus = SaveStatus.SAVING) }
        emitSnapshot()
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        val previous = undoStack.removeLast()
        redoStack.addLast(_uiState.value.content)
        _uiState.update {
            it.copy(
                content = previous,
                wordCount = NoteRepository.countWords(previous),
                charCount = previous.length,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                saveStatus = SaveStatus.SAVING
            )
        }
        emitSnapshot()
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        val next = redoStack.removeLast()
        undoStack.addLast(_uiState.value.content)
        _uiState.update {
            it.copy(
                content = next,
                wordCount = NoteRepository.countWords(next),
                charCount = next.length,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                saveStatus = SaveStatus.SAVING
            )
        }
        emitSnapshot()
    }

    fun onFolderSelected(folderId: Long?) {
        _uiState.update { it.copy(folderId = folderId, saveStatus = SaveStatus.SAVING) }
        emitSnapshot()
    }

    fun onTogglePinned() {
        _uiState.update { it.copy(isPinned = !it.isPinned, saveStatus = SaveStatus.SAVING) }
        emitSnapshot()
    }

    fun onColorTagSelected(tag: Int) {
        _uiState.update { it.copy(colorTag = tag, saveStatus = SaveStatus.SAVING) }
        emitSnapshot()
    }

    fun reRunOcrOnAttachedImage() {
        val path = _uiState.value.imagePath ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isReRunningOcr = true) }
            val prefs = preferencesRepository.preferencesFlow.first()
            val bitmap = ImageUtils.loadCorrectedBitmapFromFile(path)
            if (bitmap != null) {
                textRecognitionEngine.recognizeFromBitmap(bitmap, prefs.defaultOcrLanguage)
                    .onSuccess { result ->
                        if (result.fullText.isNotBlank()) {
                            onContentChange(result.fullText)
                        }
                    }
            }
            _uiState.update { it.copy(isReRunningOcr = false) }
        }
    }

    fun deleteCurrentNote(onDeleted: () -> Unit) {
        val id = _uiState.value.noteId
        if (id == 0L) {
            onDeleted()
            return
        }
        viewModelScope.launch {
            noteRepository.softDeleteNote(id)
            onDeleted()
        }
    }

    private fun emitSnapshot() {
        val s = _uiState.value
        editableSnapshotFlow.value = EditorSnapshot(
            title = s.title,
            content = s.content,
            folderId = s.folderId,
            tags = s.tags,
            isPinned = s.isPinned,
            colorTag = s.colorTag
        )
    }

    private suspend fun persistNote(snapshot: EditorSnapshot) {
        val state = _uiState.value
        val savedId = noteRepository.saveNote(
            id = state.noteId,
            title = snapshot.title,
            content = snapshot.content,
            rawOcrText = state.rawOcrText,
            folderId = snapshot.folderId,
            tags = snapshot.tags,
            imagePath = state.imagePath,
            isPinned = snapshot.isPinned,
            colorTag = snapshot.colorTag
        )
        _uiState.update {
            it.copy(
                noteId = savedId,
                updatedAt = System.currentTimeMillis(),
                saveStatus = SaveStatus.SAVED
            )
        }
    }
}
