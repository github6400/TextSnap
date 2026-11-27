package com.textsnap.app.data.repository

import com.textsnap.app.data.local.NoteDao
import com.textsnap.app.data.local.NoteEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

enum class NoteSortOrder(val label: String) {
    NEWEST("Newest First"),
    OLDEST("Oldest First"),
    ALPHABETICAL("A to Z")
}

@Singleton
class NoteRepository @Inject constructor(
    private val noteDao: NoteDao
) {
    fun observeAllNotes(): Flow<List<NoteEntity>> = noteDao.observeAllNotes()

    fun observeNotesByFolder(folderId: Long): Flow<List<NoteEntity>> =
        noteDao.observeNotesByFolder(folderId)

    fun observePinnedNotes(): Flow<List<NoteEntity>> = noteDao.observePinnedNotes()

    fun searchNotes(query: String): Flow<List<NoteEntity>> = noteDao.searchNotes(query)

    fun observeDeletedNotes(): Flow<List<NoteEntity>> = noteDao.observeDeletedNotes()

    suspend fun getNoteById(noteId: Long): NoteEntity? = noteDao.getNoteById(noteId)

    suspend fun saveNote(
        id: Long = 0L,
        title: String,
        content: String,
        rawOcrText: String? = null,
        folderId: Long? = null,
        tags: String = "",
        imagePath: String? = null,
        ocrLanguage: String? = null,
        isPinned: Boolean = false,
        colorTag: Int = 0
    ): Long {
        val now = System.currentTimeMillis()
        val resolvedTitle = title.trim().ifBlank { deriveTitleFromContent(content) }
        val wordCount = countWords(content)

        return if (id == 0L) {
            noteDao.insertNote(
                NoteEntity(
                    title = resolvedTitle,
                    content = content,
                    rawOcrText = rawOcrText,
                    folderId = folderId,
                    tags = tags,
                    imagePath = imagePath,
                    ocrLanguage = ocrLanguage,
                    isPinned = isPinned,
                    isDeleted = false,
                    deletedAt = null,
                    colorTag = colorTag,
                    wordCount = wordCount,
                    createdAt = now,
                    updatedAt = now
                )
            )
        } else {
            val existing = noteDao.getNoteById(id)
            val entity = NoteEntity(
                id = id,
                title = resolvedTitle,
                content = content,
                rawOcrText = rawOcrText ?: existing?.rawOcrText,
                folderId = folderId,
                tags = tags,
                imagePath = imagePath ?: existing?.imagePath,
                ocrLanguage = ocrLanguage ?: existing?.ocrLanguage,
                isPinned = isPinned,
                isDeleted = existing?.isDeleted ?: false,
                deletedAt = existing?.deletedAt,
                colorTag = colorTag,
                wordCount = wordCount,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )
            noteDao.updateNote(entity)
            id
        }
    }

    suspend fun softDeleteNote(noteId: Long) = noteDao.softDeleteNote(noteId)

    suspend fun softDeleteNotesByIds(noteIds: List<Long>) = noteDao.softDeleteNotesByIds(noteIds)

    suspend fun restoreNote(noteId: Long) = noteDao.restoreNote(noteId)

    suspend fun permanentlyDeleteNote(noteId: Long) = noteDao.permanentlyDeleteNote(noteId)

    suspend fun emptyTrash() = noteDao.emptyTrash()

    suspend fun purgeOldDeletedNotes(cutoffTimestamp: Long): Int =
        noteDao.purgeOldDeletedNotes(cutoffTimestamp)

    suspend fun togglePinned(noteId: Long, isPinned: Boolean) =
        noteDao.updatePinnedState(noteId, isPinned)

    suspend fun moveNotesToFolder(noteIds: List<Long>, folderId: Long?) =
        noteDao.moveNotesToFolder(noteIds, folderId)

    suspend fun getAllReferencedImagePaths(): Set<String> =
        noteDao.getAllReferencedImagePaths().toSet()

    companion object {
        fun deriveTitleFromContent(content: String): String {
            val firstLine = content.lineSequence()
                .map { it.trim() }
                .firstOrNull { it.isNotEmpty() }
                ?: return "Untitled Note"
            return if (firstLine.length > 48) {
                firstLine.take(45).trimEnd() + "..."
            } else {
                firstLine
            }
        }

        fun countWords(text: String): Int {
            val trimmed = text.trim()
            if (trimmed.isEmpty()) return 0
            return trimmed.split(Regex("\\s+")).count { it.isNotBlank() }
        }
    }
}
