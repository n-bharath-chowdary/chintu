package com.chintu.assistant.mail

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.view.View
import android.widget.Button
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
import java.util.concurrent.Executors
import javax.mail.AuthenticationFailedException
import javax.mail.MessagingException

/** Unread mail, a drafted reply to edit, and a confirmation before anything is sent. */
class MailActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val settings by lazy { Settings(this) }
    private val secrets by lazy { SecretStore(this) }
    private var openUid: Long? = null
    private var openMail: MailBody? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_mail)
        padForSystemBars(R.id.root)
        val address = view<EditText>(R.id.address)
        address.setText(settings.gmailAddress)
        view<Button>(R.id.save_account).setOnClickListener {
            settings.gmailAddress = address.text.toString()
            val password = view<EditText>(R.id.password).text.toString().filterNot(Char::isWhitespace)
            if (password.isNotEmpty()) secrets.put(PASSWORD, password)
            view<EditText>(R.id.password).setText("")
            load()
        }
        view<Button>(R.id.refresh).setOnClickListener { load() }
        view<Button>(R.id.draft).setOnClickListener { draft() }
        view<Button>(R.id.send).setOnClickListener { confirmSend() }
        if (secrets.has(PASSWORD)) load() else status("Add your Gmail address and app password.")
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }

    private fun <T : View> view(id: Int): T = findViewById(id)

    private fun status(text: String) {
        view<TextView>(R.id.status).text = text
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
                ({ status("Gmail refused the login. Use an app password, not your normal password.") })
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
                list.addView(
                    Button(this).apply {
                        text = "${mail.from}\n${mail.subject}"
                        isAllCaps = false
                        setOnClickListener { open(mail.uid) }
                    },
                )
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
        AlertDialog.Builder(this)
            .setTitle("Send this reply?")
            .setMessage("To: ${mail.replyTo}\n\n$body")
            .setPositiveButton("Send") { _, _ ->
                val send = view<Button>(R.id.send)
                send.isEnabled = false
                background("Sending…", { client -> runCatching { client.reply(uid, body) } }) { result ->
                    send.isEnabled = true
                    result.onSuccess {
                        view<View>(R.id.reader).visibility = View.GONE
                        openUid = null
                        settings.log("Sent an email reply.")
                        status("Sent to ${mail.replyTo}.")
                    }.onFailure { status("Not sent: ${it.message}. Check Sent in Gmail before retrying.") }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private companion object {
        const val PASSWORD = "gmail_app_password"
    }
}
