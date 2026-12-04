package com.recall.app

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.recall.app.data.Notif
import com.recall.app.data.RecallDb
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Quietly saves every notification to the local database so the bot can answer "what did I miss?". */
class NotifListener : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification ?: return
        if ((n.flags and Notification.FLAG_ONGOING_EVENT) != 0) return          // music players, downloads
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return          // "5 new messages" summaries

        val ex = n.extras
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        val app = try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
        } catch (e: Exception) { sbn.packageName }

        val row = Notif(
            app = app, title = title, text = text.take(2000), time = sbn.postTime,
            dedupe = "${sbn.packageName}|$title|$text".hashCode().toString() + "|" + (sbn.postTime / 60000)
        )
        scope.launch { RecallDb.get(applicationContext).notifs().insert(row) }
    }
}
