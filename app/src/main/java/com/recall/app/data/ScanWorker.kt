package com.recall.app.data

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.recall.app.Prefs
import kotlinx.coroutines.tasks.await

/** Reads text out of screenshots (and optionally all photos) ON the phone. Nothing is uploaded here. */
class ScanWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val db = RecallDb.get(applicationContext)
        val done = db.shots().allIds().toHashSet()
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val scanAll = Prefs.scanAll(applicationContext)

        val cols = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.RELATIVE_PATH
        )
        val where = if (scanAll) null
        else "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ? OR ${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?"
        val args = if (scanAll) null else arrayOf("%Screenshot%", "%Download%")

        val todo = mutableListOf<Triple<Long, String, Long>>()
        applicationContext.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cols, where, args,
            "${MediaStore.Images.Media.DATE_ADDED} DESC"
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                if (id !in done) todo += Triple(id, c.getString(1) ?: "", c.getLong(2) * 1000)
            }
        }

        // Cap each run so the phone doesn't cook. Next run picks up the rest.
        for ((id, name, added) in todo.take(300)) {
            if (isStopped) break
            val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
            val text = try {
                recognizer.process(InputImage.fromFilePath(applicationContext, uri)).await().text
            } catch (e: Exception) { "" }
            db.shots().insert(Shot(id, uri.toString(), name, added, text.take(4000)))
        }
        recognizer.close()
        return if (todo.size > 300) Result.retry() else Result.success()
    }
}
