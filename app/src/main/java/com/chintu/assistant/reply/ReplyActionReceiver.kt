package com.chintu.assistant.reply

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.chintu.assistant.assist.PeopleBook
import com.chintu.assistant.data.Settings

class ReplyActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val conversation = intent.data?.schemeSpecificPart ?: return
        if (intent.action == DISMISS) {
            PendingReplies.remove(conversation)
            Notifier.cancel(context, conversation)
            return
        }
        if (intent.action == ALLOW) {
            // The button names the company the messages go to.
            Settings(context).suggestReplies = true
            ReplyListenerService.write(conversation)
            return
        }
        val pending = PendingReplies.get(conversation)
        val text = if (intent.action == EDIT) {
            RemoteInput.getResultsFromIntent(intent)?.getCharSequence(Notifier.EDIT_KEY)?.toString()?.trim()
        } else {
            pending?.draft
        }
        if (pending == null || text.isNullOrEmpty()) {
            Notifier.info(context, conversation, "Not sent", "This draft expired. Reply in the messaging app.")
            return
        }
        PendingReplies.remove(conversation)
        try {
            pending.handle.send(context, text)
            PendingReplies.rememberSent(conversation, text)
            PeopleBook(context).said(pending.contact.name, "me", text)
            Notifier.cancel(context, conversation)
            Settings(context).log("Sent your reply to ${pending.contact.name} (${pending.contact.channel.label}).")
        } catch (e: PendingIntent.CanceledException) {
            Settings(context).log("Send failed: ${pending.contact.channel.label} withdrew the reply button.")
            Notifier.info(context, conversation, "Not sent", "Open ${pending.contact.channel.label} and reply there.")
        }
    }

    companion object {
        const val SEND = "com.chintu.assistant.SEND"
        const val EDIT = "com.chintu.assistant.EDIT"
        const val ALLOW = "com.chintu.assistant.ALLOW_HOSTED_REPLIES"
        const val DISMISS = "com.chintu.assistant.DISMISS"
    }
}
