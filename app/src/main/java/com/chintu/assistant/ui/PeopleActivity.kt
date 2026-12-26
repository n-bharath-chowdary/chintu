package com.chintu.assistant.ui

import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import com.chintu.assistant.R
import com.chintu.assistant.assist.PeopleBook
import com.chintu.assistant.data.Settings
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch

/** Everyone Chintu keeps a page on. */
class PeopleActivity : AppCompatActivity() {
    private val book by lazy { PeopleBook(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_people)
        padForSystemBars(R.id.root)
        findViewById<View>(R.id.back).setOnClickListener { finish() }
        val settings = Settings(this)
        findViewById<MaterialSwitch>(R.id.remember).apply {
            isChecked = settings.rememberPeople
            setOnCheckedChangeListener { _, on -> settings.rememberPeople = on }
        }
        findViewById<View>(R.id.export).setOnClickListener { findViewById<TextView>(R.id.note).text = book.export() }
        show()
    }

    private fun show() {
        val list = findViewById<LinearLayout>(R.id.people)
        list.removeAllViews()
        val names = book.names()
        findViewById<View>(R.id.empty).visibility = if (names.isEmpty()) View.VISIBLE else View.GONE
        for (name in names) {
            val button = layoutInflater.inflate(R.layout.item_person, list, false) as MaterialButton
            button.text = name
            button.setOnClickListener { open(name) }
            list.addView(button)
        }
    }

    private fun open(name: String) {
        MaterialAlertDialogBuilder(this)
            .setTitle(name)
            .setMessage(readable(book.page(name)))
            .setPositiveButton("Close", null)
            .setNegativeButton("Forget") { _, _ ->
                book.forget(name)
                show()
            }
            .show()
    }

    /** The page as the screen shows it: headings and lines, without the Markdown marks. */
    private fun readable(page: String): String = (
        page.lines().filter { it.startsWith("Language: ") }.distinct().joinToString("\n") + "\n\n" +
            sections(page)
        ).trim()

    private fun sections(page: String): String = page.split("\n## ").drop(1)
        .map { section -> section.lines().first() to section.lines().filter { it.startsWith("- ") } }
        .filter { it.second.isNotEmpty() }
        .joinToString("\n\n") { (title, lines) -> title + "\n" + lines.joinToString("\n") { "• " + it.drop(2) } }
        .replace("[[", "").replace("]]", "")
}
