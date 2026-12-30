package com.chintu.assistant.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import com.chintu.assistant.R
import com.chintu.assistant.assist.AssistActivity
import com.chintu.assistant.assist.ChintuVoiceService
import com.chintu.assistant.core.Ability
import com.chintu.assistant.core.Tap
import com.chintu.assistant.data.Settings
import com.google.android.material.button.MaterialButton

/** Everything Chintu can do, with things to say in your language. Tapping one puts it in the box to send. */
class AbilitiesActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_abilities)
        padForSystemBars(R.id.root)
        findViewById<View>(R.id.back).setOnClickListener { finish() }
        findViewById<TextView>(R.id.cannot).text = Ability.CANNOT
        val list = findViewById<LinearLayout>(R.id.abilities)
        val language = Settings(this).talkLanguage
        for (ability in Ability.entries) {
            val card = layoutInflater.inflate(R.layout.item_ability, list, false)
            card.findViewById<TextView>(R.id.ability_title).text = ability.title
            card.findViewById<TextView>(R.id.ability_note).text = ability.note
            card.findViewById<TextView>(R.id.ability_tap).apply {
                text = ability.tap.label
                setTextColor(getColor(if (ability.tap == Tap.NONE) R.color.neon_green else R.color.neon_orange))
            }
            val examples = card.findViewById<LinearLayout>(R.id.ability_examples)
            for (said in ability.examples(language)) {
                val button = layoutInflater.inflate(R.layout.item_example, examples, false) as MaterialButton
                button.text = said
                button.setOnClickListener { suggest(said) }
                examples.addView(button)
            }
            list.addView(card)
        }
    }

    private fun suggest(said: String) = startActivity(
        Intent(this, AssistActivity::class.java).setAction(AssistActivity.ACTION_TRY).putExtra(ChintuVoiceService.QUESTION, said),
    )
}
