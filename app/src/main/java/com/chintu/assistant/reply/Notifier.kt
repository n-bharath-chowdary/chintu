package com.chintu.assistant.reply

import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import com.chintu.assistant.R
import com.chintu.assistant.assist.AssistActivity
import com.chintu.assistant.core.Contact
import com.chintu.assistant.ui.MainActivity

object Notifier {
    const val CHANNEL_RUNNING = "running"
    const val CHANNEL_MESSAGES = "messages"
    private const val CHANNEL_SENT = "sent"
    const val EDIT_KEY = "edited_reply"

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL_RUNNING, "Chintu is running", NotificationManager.IMPORTANCE_LOW))
        // No sound of its own: the messaging app has already rung.
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_MESSAGES, "Messages", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null) },
        )
        manager.deleteNotificationChannel("drafts")
        manager.createNotificationChannel(NotificationChannel(CHANNEL_SENT, "Calls and recordings", NotificationManager.IMPORTANCE_DEFAULT))
    }

    private fun id(conversation: String) = conversation.hashCode()

    private fun action(context: Context, conversation: String, verb: String, mutable: Boolean): PendingIntent {
        val intent = Intent(context, ReplyActionReceiver::class.java)
            .setAction(verb)
            // A distinct data URI keeps each conversation's PendingIntent separate.
            .setData(Uri.fromParts("chintu", conversation, null))
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (mutable) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context, id(conversation), intent, flags)
    }

    /** A new chat message, on screen. [suggestion] is a reply you may send with a tap. */
    fun message(
        context: Context, conversation: String, contact: Contact, incoming: String,
        suggestion: String? = null, noted: String? = null,
    ) {
        // Arriving on a locked phone, it carries no words at all, whatever the phone's own privacy setting.
        val locked = context.getSystemService(KeyguardManager::class.java).isKeyguardLocked
        val words = if (locked) "Tap Read it" else incoming
        val idea = suggestion.takeUnless { locked }
        val shown = words + noted?.takeUnless { locked }?.let { "\nYou noted: $it" }.orEmpty()
        val builder = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_chintu)
            .setContentTitle("${contact.name} (${contact.channel.label})")
            .setContentText(words)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(false)
            .setContentIntent(talk(context, conversation, AssistActivity.ACTION_READ))
            // On a locked screen only the name shows; the words wait until you unlock and allow it.
            .setPublicVersion(
                NotificationCompat.Builder(context, CHANNEL_MESSAGES)
                    .setSmallIcon(R.drawable.ic_chintu)
                    .setContentTitle("Message from ${contact.name}")
                    .setContentText("Unlock and tap Read it")
                    .build(),
            )
            .setOnlyAlertOnce(suggestion != null)
        if (idea != null) {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText("$shown\n\nSuggested: $idea"))
                .addAction(0, "Send suggestion", action(context, conversation, ReplyActionReceiver.SEND, false))
        } else {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(shown))
        }
        builder.addAction(0, "Read it", talk(context, conversation, AssistActivity.ACTION_READ))
            .addAction(0, "Reply", talk(context, conversation, AssistActivity.ACTION_REPLY))
        if (idea == null) {
            builder.addAction(
                NotificationCompat.Action.Builder(0, "Type", action(context, conversation, ReplyActionReceiver.EDIT, true))
                    .addRemoteInput(RemoteInput.Builder(EDIT_KEY).setLabel("Your reply").build())
                    .setAllowGeneratedReplies(false)
                    .build(),
            )
        }
        post(context, id(conversation), builder.build())
    }

    private fun talk(context: Context, conversation: String, verb: String): PendingIntent {
        val intent = Intent(context, AssistActivity::class.java).setAction(verb)
            .setData(Uri.fromParts("chintu", conversation, null))
        return PendingIntent.getActivity(
            context, id(conversation), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    /** Heard "Hey Chintu" but may not open over other apps: one tap starts listening. */
    fun wake(context: Context, listen: PendingIntent) {
        val notification = NotificationCompat.Builder(context, CHANNEL_SENT)
            .setSmallIcon(R.drawable.ic_chintu)
            .setContentTitle("Yes?")
            .setContentText("Tap to speak")
            .setContentIntent(listen)
            .setTimeoutAfter(10_000)
            .setAutoCancel(true)
            .build()
        post(context, id("wake"), notification)
    }

    fun info(context: Context, conversation: String, title: String, text: String) {
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL_SENT)
            .setSmallIcon(R.drawable.ic_chintu)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        post(context, id(conversation), notification)
    }

    /** A written-down call, with a button to put it in the phone's notes app. */
    fun transcript(context: Context, name: String, words: String) {
        val share = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, "Call $name").putExtra(Intent.EXTRA_TEXT, words.take(100_000))
        val chooser = PendingIntent.getActivity(
            context, id(name), Intent.createChooser(share, "Save the call in"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_SENT)
            .setSmallIcon(R.drawable.ic_chintu)
            .setContentTitle("Call written down")
            .setContentText(name)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(chooser)
            .addAction(0, "Save in notes app", chooser)
            .setAutoCancel(true)
            .build()
        post(context, id("call $name"), notification)
    }

    /** An incoming call. [answer] and [reject] add their buttons. */
    fun call(context: Context, conversation: String, title: String, reject: PendingIntent?, answer: PendingIntent?) {
        val builder = NotificationCompat.Builder(context, CHANNEL_SENT)
            .setSmallIcon(R.drawable.ic_chintu)
            .setContentTitle(title)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setTimeoutAfter(60_000)
            .setSilent(true)
        if (answer != null) builder.addAction(0, "Answer with Chintu", answer)
        if (reject != null) builder.addAction(0, "Reject + text", reject)
        post(context, id(conversation), builder.build())
    }

    fun cancel(context: Context, conversation: String) =
        context.getSystemService(NotificationManager::class.java).cancel(id(conversation))

    private fun post(context: Context, id: Int, notification: android.app.Notification) {
        val manager = context.getSystemService(NotificationManager::class.java)
        // Without the permission Android drops the post silently, so record why nothing appeared.
        if (!manager.areNotificationsEnabled()) {
            com.chintu.assistant.data.Settings(context).log("Allow Chintu notifications: a draft or notice could not be shown.")
            return
        }
        manager.notify(id, notification)
    }
}
