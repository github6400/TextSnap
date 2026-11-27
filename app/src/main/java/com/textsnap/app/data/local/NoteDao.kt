package com.textsnap.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {

    @Query(
        """
        SELECT * FROM notes
        WHERE isDeleted = 0
        ORDER BY isPinned DESC, updatedAt DESC
        """
    )
    fun observeAllNotes(): Flow<List<NoteEntity>>

    @Query(
        """
        SELECT * FROM notes
        WHERE isDeleted = 0 AND folderId = :folderId
        ORDER BY isPinned DESC, updatedAt DESC
        """
    )
    fun observeNotesByFolder(folderId: Long): Flow<List<NoteEntity>>

    @Query(
        """
        SELECT * FROM notes
        WHERE isDeleted = 0 AND isPinned = 1
        ORDER BY updatedAt DESC
        """
    )
    fun observePinnedNotes(): Flow<List<NoteEntity>>

    @Query(
        """
        SELECT * FROM notes
        WHERE isDeleted = 0 AND (title LIKE '%' || :query || '%' OR content LIKE '%' || :query || '%' OR tags LIKE '%' || :query || '%')
        ORDER BY isPinned DESC, updatedAt DESC
        """
    )
    fun searchNotes(query: String): Flow<List<NoteEntity>>

    @Query(
        """
        SELECT * FROM notes
        WHERE isDeleted = 1
        ORDER BY deletedAt DESC
        """
    )
    fun observeDeletedNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE id = :noteId LIMIT 1")
    suspend fun getNoteById(noteId: Long): NoteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNote(note: NoteEntity): Long

    @Update
    suspend fun updateNote(note: NoteEntity)

    @Query("UPDATE notes SET isDeleted = 1, isPinned = 0, deletedAt = :deletedAt WHERE id = :noteId")
    suspend fun softDeleteNote(noteId: Long, deletedAt: Long = System.currentTimeMillis())

    @Query("UPDATE notes SET isDeleted = 1, isPinned = 0, deletedAt = :deletedAt WHERE id IN (:noteIds)")
    suspend fun softDeleteNotesByIds(noteIds: List<Long>, deletedAt: Long = System.currentTimeMillis())

    @Query("UPDATE notes SET isDeleted = 0, deletedAt = NULL, updatedAt = :updatedAt WHERE id = :noteId")
    suspend fun restoreNote(noteId: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM notes WHERE id = :noteId")
    suspend fun permanentlyDeleteNote(noteId: Long)

    @Query("DELETE FROM notes WHERE isDeleted = 1")
    suspend fun emptyTrash()

    @Query("DELETE FROM notes WHERE isDeleted = 1 AND deletedAt IS NOT NULL AND deletedAt < :cutoffTimestamp")
    suspend fun purgeOldDeletedNotes(cutoffTimestamp: Long): Int

    @Query("UPDATE notes SET isPinned = :isPinned, updatedAt = :updatedAt WHERE id = :noteId")
    suspend fun updatePinnedState(noteId: Long, isPinned: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE notes SET folderId = :folderId, updatedAt = :updatedAt WHERE id IN (:noteIds)")
    suspend fun moveNotesToFolder(noteIds: List<Long>, folderId: Long?, updatedAt: Long = System.currentTimeMillis())

    @Query("SELECT imagePath FROM notes WHERE imagePath IS NOT NULL")
    suspend fun getAllReferencedImagePaths(): List<String>
}
