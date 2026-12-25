package com.chintu.assistant.mail

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.chintu.assistant.R
import com.chintu.assistant.core.LlmException
import com.chintu.assistant.core.LlmProtocol
import com.chintu.assistant.core.MailText
import com.chintu.assistant.core.SensitiveFilter
import com.chintu.assistant.data.SecretStore
import com.chintu.assistant.data.Settings
import com.chintu.assistant.llm.LlmClient
import com.chintu.assistant.ui.padForSystemBars
import android.view.LayoutInflater
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.concurrent.Executors
import javax.mail.AuthenticationFailedException
import javax.mail.MessagingException

/** Unread mail, a drafted reply to edit, and a confirmation before anything is sent. */
class MailActivity : AppCompatActivity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val settings by lazy { Settings(this) }
    private val secrets by lazy { SecretStore(this) }
    private var openUid: Long? = null
    private var openMail: MailBody? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_mail)
        view<View>(R.id.back).setOnClickListener { finish() }
        view<View>(R.id.change_account).setOnClickListener {
            view<View>(R.id.account).visibility = View.VISIBLE
            view<View>(R.id.account).requestFocus()
        }
        padForSystemBars(R.id.root)
        val address = view<EditText>(R.id.address)
        address.setText(settings.gmailAddress)
        view<View>(R.id.get_password).setOnClickListener {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://myaccount.google.com/apppasswords")))
            } catch (e: ActivityNotFoundException) {
                status("No browser found. Open myaccount.google.com/apppasswords yourself.")
            }
        }
        view<View>(R.id.save_account).setOnClickListener {
            val typed = address.text.toString().trim()
            settings.gmailAddress = if (typed.isEmpty() || '@' in typed) typed else "$typed@gmail.com"
            address.setText(settings.gmailAddress)
            val password = view<EditText>(R.id.password).text.toString().filterNot(Char::isWhitespace)
            if (password.isNotEmpty() && !MailText.isAppPassword(password)) {
                view<EditText>(R.id.password).setText("")
                status(NEEDS_APP_PASSWORD)
                return@setOnClickListener
            }
            if (password.isNotEmpty()) secrets.put(PASSWORD, password)
            view<EditText>(R.id.password).setText("")
            // Keep the form on screen until there is something to sign in with.
            if (settings.gmailAddress.isEmpty() || !secrets.has(PASSWORD)) {
                status("Add your Gmail address and app password.")
                return@setOnClickListener
            }
            showAccount(false)
            load()
        }
        view<View>(R.id.refresh).setOnClickListener { load() }
        view<View>(R.id.draft).setOnClickListener { draft() }
        view<View>(R.id.send).setOnClickListener { confirmSend() }
        val connected = secrets.has(PASSWORD)
        showAccount(!connected)
        if (connected) load() else status("")
    }

    private fun showAccount(show: Boolean) {
        view<View>(R.id.account).visibility = if (show) View.VISIBLE else View.GONE
        view<View>(R.id.change_account).visibility = if (show) View.GONE else View.VISIBLE
        view<View>(R.id.refresh).visibility = if (show) View.GONE else View.VISIBLE
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }

    private fun <T : View> view(id: Int): T = findViewById(id)

    /** Beside the reply buttons while a mail is open, so it is seen without scrolling up. */
    private fun status(text: String) {
        val reading = view<View>(R.id.reader).visibility == View.VISIBLE
        view<TextView>(R.id.status).text = if (reading) "" else text
        view<TextView>(R.id.reader_status).apply {
            this.text = if (reading) text else ""
            visibility = if (this.text.isEmpty()) View.GONE else View.VISIBLE
        }
    }

    /** Runs [work] off the main thread and reports any mail or model problem in words. */
    private fun <T> background(busy: String, work: (MailClient) -> T, done: (T) -> Unit) {
        status(busy)
        worker.execute {
            val outcome: () -> Unit = try {
                val password = secrets.get(PASSWORD)
                if (password == null || settings.gmailAddress.isEmpty()) {
                    ({ status("Add your Gmail address and app password.") })
                } else {
                    val result = work(MailClient(settings.gmailAddress, password));
                    { status(""); done(result) }
                }
            } catch (e: AuthenticationFailedException) {
                // Show the way to fix it here, not behind another button.
                ({
                    settings.log("Gmail refused the login: ${e.message}")
                    showAccount(true)
                    status(NEEDS_APP_PASSWORD)
                })
            } catch (e: MessagingException) {
                ({ status("Mail problem: ${e.message}") })
            } catch (e: LlmException) {
                ({ status(e.message!!) })
            } catch (e: IllegalStateException) {
                ({ status(e.message ?: "Couldn't read the saved password.") })
            } catch (e: java.io.IOException) {
                ({ status("Couldn't read that mail: ${e.message}") })
            }
            runOnUiThread { if (!isFinishing && !isDestroyed) outcome() }
        }
    }

    private fun load() {
        background("Checking mail…", { it.unread() }) { mails ->
            val list = view<LinearLayout>(R.id.mails)
            list.removeAllViews()
            if (mails.isEmpty()) status("No unread mail.")
            for (mail in mails) {
                val card = LayoutInflater.from(this).inflate(R.layout.item_mail, list, false)
                card.findViewById<TextView>(R.id.from).text = mail.from
                card.findViewById<TextView>(R.id.subject).text = mail.subject
                card.setOnClickListener { open(mail.uid) }
                list.addView(card)
            }
        }
    }

    private fun open(uid: Long) {
        background("Opening…", { it.read(uid) }) { mail ->
            openUid = uid
            openMail = mail
            view<View>(R.id.reader).visibility = View.VISIBLE
            view<TextView>(R.id.message).text = "${mail.from}\n${mail.subject}\n\n${mail.body}"
            view<EditText>(R.id.reply).setText("")
            view<View>(R.id.reader).requestFocus()
        }
    }

    private fun draft() {
        val mail = openMail ?: return
        val uid = openUid
        if (SensitiveFilter.isSensitive(mail.subject + "\n" + mail.body)) {
            status("This mail seems to hold a code, password or account number, so it was not sent to the model. Write the reply yourself.")
            return
        }
        background(
            "Drafting…",
            {
                LlmClient(this).complete(
                    LlmProtocol.MAIL_PROMPT, MailText.forModel(mail.from, mail.subject, mail.body), LlmProtocol.MAIL_TOKENS,
                )
            },
        ) {
            // Another mail may have been opened while the model was writing.
            if (openUid == uid) view<EditText>(R.id.reply).setText(it)
        }
    }

    private fun confirmSend() {
        val uid = openUid ?: return
        val mail = openMail ?: return
        val body = view<EditText>(R.id.reply).text.toString().trim()
        if (body.isEmpty()) {
            status("Write or draft a reply first.")
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Send this reply?")
            .setMessage("To: ${mail.replyTo}\n\n$body")
            .setPositiveButton("Send") { _, _ ->
                val send = view<View>(R.id.send)
                send.isEnabled = false
                background("Sending…", { client -> runCatching { client.reply(uid, body) } }) { result ->
                    send.isEnabled = true
                    result.onSuccess {
                        view<View>(R.id.reader).visibility = View.GONE
                        openUid = null
                        view<View>(R.id.status).requestFocus()
                        settings.log("Sent an email reply.")
                        status("Sent to ${mail.replyTo}.")
                    }.onFailure { status("Not sent: ${it.message}. Check Sent in Gmail before retrying.") }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private companion object {
        const val NEEDS_APP_PASSWORD = "Gmail won't take your normal password. Tap Get an app password below, " +
            "copy the 16 letters Google shows, paste them here and save."
        const val PASSWORD = "gmail_app_password"
    }
}
