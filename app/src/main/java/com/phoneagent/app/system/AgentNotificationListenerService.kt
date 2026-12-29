package com.phoneagent.app.system

import android.app.Notification
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class AgentNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        NotificationStore.setConnected(true)
        runCatching {
            activeNotifications?.forEach { sbn -> ingest(sbn) }
        }
    }

    override fun onListenerDisconnected() {
        NotificationStore.setConnected(false)
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn != null) ingest(sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn != null) {
            NotificationStore.remove(sbn.key)
        }
    }

    private fun ingest(sbn: StatusBarNotification) {
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return

        val notification = sbn.notification ?: return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val plainText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val body = bigText.ifBlank { plainText }
        if (title.isBlank() && body.isBlank()) return

        val appLabel = runCatching {
            val ai = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(ai).toString()
        }.getOrDefault(pkg)

        val replyAction = findReplyAction(notification)
        val replyHandler: ((String) -> Boolean)? = replyAction?.let { (action, remoteInput) ->
            { replyText: String ->
                sendDirectReply(action, remoteInput, replyText)
            }
        }

        NotificationStore.upsert(
            key = sbn.key,
            packageName = pkg,
            appLabel = appLabel,
            title = title,
            text = body,
            timestamp = sbn.postTime,
            redactSensitive = true,
            replyHandler = replyHandler
        )
    }

    private fun findReplyAction(notification: Notification): Pair<Notification.Action, RemoteInput>? {
        val actions = notification.actions ?: return null
        for (action in actions) {
            val inputs = action.remoteInputs ?: continue
            val textInput = inputs.firstOrNull { it.allowFreeFormInput } ?: continue
            if (action.actionIntent != null) {
                return action to textInput
            }
        }
        return null
    }

    private fun sendDirectReply(
        action: Notification.Action,
        remoteInput: RemoteInput,
        replyText: String
    ): Boolean {
        return runCatching {
            val intent = Intent()
            val bundle = Bundle().apply {
                putCharSequence(remoteInput.resultKey, replyText)
            }
            RemoteInput.addResultsToIntent(arrayOf(remoteInput), intent, bundle)
            action.actionIntent.send(this, 0, intent)
            true
        }.getOrDefault(false)
    }
}
