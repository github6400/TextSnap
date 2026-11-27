package com.textsnap.app.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.textsnap.app.data.repository.NoteRepository
import com.textsnap.app.ocr.ImageUtils
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

@HiltWorker
class TrashCleanupWorker @AssistedInject constructor(
    @Assisted private val appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val noteRepository: NoteRepository
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val thirtyDaysAgo = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(30)
            noteRepository.purgeOldDeletedNotes(thirtyDaysAgo)
            val referenced = noteRepository.getAllReferencedImagePaths()
            ImageUtils.cleanupOrphanedScans(appContext, referenced)
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        const val WORK_NAME = "textsnap_trash_cleanup"
    }
}
