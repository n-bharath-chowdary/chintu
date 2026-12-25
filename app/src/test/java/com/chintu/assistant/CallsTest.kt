package com.chintu.assistant

import android.telecom.Call
import com.chintu.assistant.calls.Calls
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CallsTest {
    @Test fun aRingingCallComesBeforeTheOneYouAreOn() {
        assertEquals(1, Calls.mostUrgent(listOf(Call.STATE_ACTIVE, Call.STATE_RINGING)))
        assertEquals(0, Calls.mostUrgent(listOf(Call.STATE_ACTIVE, Call.STATE_HOLDING)))
        assertEquals(1, Calls.mostUrgent(listOf(Call.STATE_DISCONNECTED, Call.STATE_HOLDING)))
        assertNull(Calls.mostUrgent(emptyList()))
    }
}
