package com.chintu.assistant.assist

import android.app.assist.AssistStructure
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.voice.VoiceInteractionService
import android.view.View
import com.chintu.assistant.core.ScreenNode

/**
 * The screen between Android handing it over and the panel taking it. Kept in memory only, never saved or logged,
 * and not looked through until you ask about it.
 */
object ScreenReading {
    private var held: AssistStructure? = null

    const val SWITCHED_OFF = "Android isn't giving me the screen's text. Turn on \"Use text from screen\" in " +
        "Settings, Apps, Default apps, Digital assistant app."
    const val NOTHING = "I can't see any text there. Some apps, pictures and private windows don't share it."
    const val OWN_SCREEN = "That's Chintu's own screen. Open the app you mean and call me up over it."

    fun hold(structure: AssistStructure?) {
        held = structure
    }

    fun take(): AssistStructure? = held.also { held = null }

    val supported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    /** Android has actually switched Chintu's assistant service on. */
    fun isOn(context: Context): Boolean = supported &&
        VoiceInteractionService.isActiveService(context, ComponentName(context, ChintuVoiceService::class.java))

    /** Why the screen can't be read from here, in words for the owner; null when it can. */
    fun whyNot(context: Context): String? = when {
        !supported -> "Reading the screen needs Android 12 or newer."
        !context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_ASSISTANT) ->
            "To read your screen I need to be your digital assistant: open Chintu, Setup, Assistant gesture."
        !isOn(context) -> "Android hasn't switched screen reading on yet. Choose another assistant app, then " +
            "Chintu again. Chintu's Setup has the button."
        !ChintuVoiceService.isReady -> "The screen reader is still starting. Ask again in a moment."
        else -> null
    }

    /** For a question asked in a panel that wasn't given the screen: call after closing the panel. */
    fun lookAgain(question: String) {
        // Time for the app underneath to come back to the front.
        Handler(Looper.getMainLooper()).postDelayed({ ChintuVoiceService.look(question) }, 600)
    }

    fun nodes(structure: AssistStructure): List<ScreenNode> =
        (0 until structure.windowNodeCount).map { node(structure.getWindowNodeAt(it).rootViewNode) }

    private fun node(view: AssistStructure.ViewNode): ScreenNode = ScreenNode(
        text = view.text?.toString(),
        description = view.contentDescription?.toString(),
        visible = view.visibility == View.VISIBLE,
        inputType = view.inputType,
        autofillHints = view.autofillHints?.toList().orEmpty(),
        htmlType = view.htmlInfo?.attributes?.firstOrNull { it.first.equals("type", ignoreCase = true) }?.second,
        label = "${view.idEntry.orEmpty()} ${view.hint.orEmpty()}",
        children = (0 until view.childCount).map { node(view.getChildAt(it)) },
    )
}
