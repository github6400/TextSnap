package com.textsnap.app.data.repository

import com.textsnap.app.data.local.FolderDao
import com.textsnap.app.data.local.FolderEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FolderRepository @Inject constructor(
    private val folderDao: FolderDao
) {
    fun observeAllFolders(): Flow<List<FolderEntity>> = folderDao.observeAllFolders()

    suspend fun getAllFoldersOnce(): List<FolderEntity> = folderDao.getAllFoldersOnce()

    suspend fun createFolder(name: String, colorHex: Long = 0xFF0F766E): Long {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "Folder name cannot be empty" }
        return folderDao.insertFolder(
            FolderEntity(
                name = cleanName,
                colorHex = colorHex
            )
        )
    }

    suspend fun updateFolder(folder: FolderEntity) = folderDao.updateFolder(folder)

    suspend fun deleteFolder(folder: FolderEntity) = folderDao.deleteFolder(folder)
}
