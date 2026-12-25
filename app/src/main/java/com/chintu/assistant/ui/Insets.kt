package com.chintu.assistant.ui

import android.app.Activity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/** Android 15 draws apps under the status and navigation bars; keep the content clear of them. */
fun Activity.padForSystemBars(rootId: Int) {
    ViewCompat.setOnApplyWindowInsetsListener(findViewById(rootId)) { view, insets ->
        val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
        view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
        insets
    }
}
