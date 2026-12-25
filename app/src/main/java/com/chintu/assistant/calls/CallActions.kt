package com.chintu.assistant.calls

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.telecom.TelecomManager
import android.telephony.SmsManager
import com.chintu.assistant.data.Settings
import com.chintu.assistant.reply.Notifier

object CallActions {
    const val REJECT = "com.chintu.assistant.REJECT_WITH_TEXT"
    const val ANSWER = "com.chintu.assistant.ANSWER"
    const val SMS_RESULT = "com.chintu.assistant.SMS_RESULT"
    private const val NOTICE = "calls"

    fun showCall(context: Context, number: String?, title: String, ringing: Boolean = false) {
        Notifier.createChannels(context)
        val canText = number != null && number.count(Char::isDigit) >= 10
        val reject = if (!canText) null else PendingIntent.getBroadcast(
            context, 0,
            Intent(context, CallActionReceiver::class.java).setAction(REJECT).setData(Uri.fromParts("tel", number, null)),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val canAnswer = ringing && context.checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED
        val answer = if (!canAnswer) null else PendingIntent.getBroadcast(
            context, 2,
            Intent(context, CallActionReceiver::class.java).setAction(ANSWER),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        Notifier.call(context, NOTICE, title, reject, answer)
    }

    /** Picks up. You talk to the caller: Android lets no app like this speak into a call. */
    @SuppressLint("MissingPermission") // Checked just above the call.
    fun answer(context: Context) {
        RingButton.hide()
        if (context.checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) != PackageManager.PERMISSION_GRANTED) {
            Notifier.info(context, NOTICE, "Couldn't answer", "Allow phone calls on the Calls screen.")
            return
        }
        @Suppress("DEPRECATION")
        context.getSystemService(TelecomManager::class.java).acceptRingingCall()
        Notifier.cancel(context, NOTICE)
    }

    fun sendText(context: Context, number: String, text: String) {
        val settings = Settings(context)
        if (context.checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            Notifier.info(context, NOTICE, "Text not sent", "Allow Chintu to send SMS on the Calls screen.")
            return
        }
        val result = PendingIntent.getBroadcast(
            context, 1,
            Intent(context, CallActionReceiver::class.java).setAction(SMS_RESULT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        @Suppress("DEPRECATION")
        val sms = if (Build.VERSION.SDK_INT >= 31) context.getSystemService(SmsManager::class.java) else SmsManager.getDefault()
        try {
            val parts = sms.divideMessage(text)
            sms.sendMultipartTextMessage(number, null, parts, ArrayList(parts.map { result }), null)
            settings.log("Texting the caller.")
        } catch (e: IllegalArgumentException) {
            Notifier.info(context, NOTICE, "Text not sent", "Set a message on the Calls screen.")
        }
    }

    @SuppressLint("MissingPermission") // Checked just above the call.
    fun rejectAndText(context: Context, number: String) {
        if (context.checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) != PackageManager.PERMISSION_GRANTED) {
            Notifier.info(context, NOTICE, "Couldn't reject", "Allow phone calls on the Calls screen.")
            return
        }
        @Suppress("DEPRECATION")
        val ended = context.getSystemService(TelecomManager::class.java).endCall()
        if (!ended) {
            Notifier.info(context, NOTICE, "No text sent", "The call had already ended.")
            return
        }
        RingButton.hide()
        Notifier.cancel(context, NOTICE)
        sendText(context, number, Settings(context).rejectText)
    }

    fun smsResult(context: Context, resultCode: Int) {
        if (resultCode != Activity.RESULT_OK) {
            Settings(context).log("SMS failed with code $resultCode.")
            Notifier.info(context, NOTICE, "Text not sent", "The phone couldn't send the SMS. Check SIM and balance.")
        }
    }
}

class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            CallActions.ANSWER -> CallActions.answer(context)
            CallActions.REJECT -> intent.data?.schemeSpecificPart?.let { CallActions.rejectAndText(context, it) }
            CallActions.SMS_RESULT -> CallActions.smsResult(context, resultCode)
        }
    }
}
