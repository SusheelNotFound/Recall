package com.recall.app

import android.app.Application
import android.content.Context
import androidx.work.*
import com.recall.app.data.ScanWorker
import java.util.concurrent.TimeUnit

class RecallApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Re-scan new screenshots every hour in the background
        val periodic = PeriodicWorkRequestBuilder<ScanWorker>(1, TimeUnit.HOURS).build()
        WorkManager.getInstance(this)
            .enqueueUniquePeriodicWork("scan", ExistingPeriodicWorkPolicy.KEEP, periodic)
    }
}

object Prefs {
    private fun p(ctx: Context) = ctx.getSharedPreferences("recall", Context.MODE_PRIVATE)
    fun apiKey(ctx: Context) = p(ctx).getString("key", "") ?: ""
    fun setApiKey(ctx: Context, v: String) = p(ctx).edit().putString("key", v.trim()).apply()
    fun model(ctx: Context) = p(ctx).getString("model", "gemini-flash-latest") ?: "gemini-flash-latest"
    fun setModel(ctx: Context, v: String) = p(ctx).edit().putString("model", v.trim()).apply()
    fun scanAll(ctx: Context) = p(ctx).getBoolean("scanAll", false)
    fun setScanAll(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("scanAll", v).apply()
}

fun scanNow(ctx: Context) {
    WorkManager.getInstance(ctx).enqueueUniqueWork(
        "scanNow", ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<ScanWorker>().build()
    )
}
