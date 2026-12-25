package com.chintu.assistant.calls

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * Exists only so Android lets [CallRecorder] use the microphone during a call. It asks for no events and
 * cannot read the screen.
 */
class CaptureService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
}
