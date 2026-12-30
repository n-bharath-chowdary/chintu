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
import com.chintu.assistant.assist.PeopleBook
import com.chintu.assistant.data.Settings
import com.chintu.assistant.llm.LlmClient
import com.chintu.assistant.ui.MainActivity
import java.util.concurrent.ConcurrentHashMap

object Notifier {
    const val CHANNEL_RUNNING = "running"
    const val CHANNEL_MESSAGES = "messages"
    private const val CHANNEL_SENT = "sent"
    const val CHANNEL_REMINDERS = "reminders"
    const val EDIT_KEY = "edited_reply"

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL_RUNNING, "Chintu is running", NotificationManager.IMPORTANCE_LOW))
        // No sound of its own: the messaging app has already rung.
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_MESSAGES, "Messages", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null) },
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDERS, "Reminders", NotificationManager.IMPORTANCE_HIGH).apply { enableVibration(true) },
        )
        manager.deleteNotificationChannel("drafts")
        manager.createNotificationChannel(NotificationChannel(CHANNEL_SENT, "Notices", NotificationManager.IMPORTANCE_DEFAULT))
    }

    /** Alerts posted without their words because the phone was locked. */
    private val hidden = ConcurrentHashMap.newKeySet<String>()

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

    /**
     * What someone sent, on screen, with the suggested reply once it is written. [quiet] changes an alert in
     * place; otherwise it drops down over other apps, which a reply that is ready does too: in the closed-up alert
     * the first line is all you see.
     */
    fun message(
        context: Context, conversation: String, pending: Pending, quiet: Boolean = false,
        // Arriving on a locked phone, it carries no words at all, whatever the phone's own privacy setting.
        locked: Boolean = context.getSystemService(KeyguardManager::class.java).isKeyguardLocked,
    ) {
        if (locked) hidden.add(conversation) else hidden.remove(conversation)
        val contact = pending.contact
        val texts = pending.lines.map { it.text }
        val idea = pending.draft
        val settings = Settings(context)
        // Only you can decide that messages go to a hosted model, so the alert asks.
        val offer = idea == null && settings.hostedReplyUndecided
        val count = if (texts.size > 1) ", ${texts.size} messages" else ""
        val ready = if (idea != null) ", reply ready" else ""
        val first = when {
            locked -> if (idea != null) "Unlock to see it and the reply" else "Tap Read it"
            idea != null -> idea
            else -> texts.last()
        }
        val every = if (locked) first else listOfNotNull(
            texts.joinToString("\n"),
            PeopleBook(context).brief(contact.name)?.let { "You noted: $it" },
            idea?.let { "\nReply: $it" },
            pending.note?.let { "\n$it" },
            if (offer) "\nWant a reply written here? The button sends the messages you haven't answered and the last " +
                "few of the chat to ${LlmClient(context).hostedNames()}, now and for new messages." else null,
        ).joinToString("\n")
        val builder = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_chintu)
            // Short, so the reply still fits beside it on one line.
            .setContentTitle(if (idea != null) "Reply to ${contact.name}" else "${contact.name} (${contact.channel.label})$count")
            // Its own group, or Android folds several people's alerts into one and cuts the replies off.
            .setGroup(conversation)
            .setContentText(first)
            // Stays in view while the phone groups or closes up the alert.
            .setSubText(pending.note?.substringBefore(':').takeUnless { locked })
            .setStyle(NotificationCompat.BigTextStyle().bigText(every))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(false)
            .setContentIntent(talk(context, conversation, AssistActivity.ACTION_READ))
            // On a locked screen only the name shows; the words wait until you unlock and allow it.
            .setPublicVersion(
                NotificationCompat.Builder(context, CHANNEL_MESSAGES)
                    .setSmallIcon(R.drawable.ic_chintu)
                    .setContentTitle("Message from ${contact.name}$ready")
                    .setContentText("Unlock and tap Read it")
                    .build(),
            )
            .setOnlyAlertOnce(quiet)
        if (idea != null && !locked) {
            builder.addAction(0, "Send suggestion", action(context, conversation, ReplyActionReceiver.SEND, false))
        }
        builder.addAction(0, "Read it", talk(context, conversation, AssistActivity.ACTION_READ))
            .addAction(0, "Reply", talk(context, conversation, AssistActivity.ACTION_REPLY))
        if (offer && !locked) {
            builder.addAction(0, "Write with ${settings.provider.label}", action(context, conversation, ReplyActionReceiver.ALLOW, false))
        } else if (idea == null || locked) {
            builder.addAction(
                NotificationCompat.Action.Builder(0, "Type", action(context, conversation, ReplyActionReceiver.EDIT, true))
                    .addRemoteInput(RemoteInput.Builder(EDIT_KEY).setLabel("Your reply").build())
                    .setAllowGeneratedReplies(false)
                    .build(),
            )
        }
        post(context, id(conversation), builder.build())
    }

    /** The phone was unlocked: alerts that came while it was locked now show their words and the reply. */
    fun reveal(context: Context) {
        val showing = context.getSystemService(NotificationManager::class.java).activeNotifications.map { it.id }.toSet()
        val waiting = hidden.toList().mapNotNull { key -> PendingReplies.get(key)?.let { key to it } }
            .filter { id(it.first) in showing }.sortedBy { it.second.at }
        hidden.clear()
        waiting.forEachIndexed { index, (conversation, pending) ->
            // Only the newest one drops down.
            message(context, conversation, pending, quiet = index < waiting.lastIndex || pending.draft == null, locked = false)
        }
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

    fun cancel(context: Context, conversation: String) =
        context.getSystemService(NotificationManager::class.java).cancel(id(conversation))

    private fun post(context: Context, id: Int, notification: android.app.Notification) {
        val manager = context.getSystemService(NotificationManager::class.java)
        // Without the permission Android drops the post silently, so record why nothing appeared.
        if (!manager.areNotificationsEnabled()) {
            Settings(context).log("Allow Chintu notifications: a draft or notice could not be shown.")
            return
        }
        manager.notify(id, notification)
    }
}
