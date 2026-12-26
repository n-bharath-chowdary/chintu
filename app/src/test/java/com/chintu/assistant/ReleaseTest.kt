package com.chintu.assistant

import com.chintu.assistant.core.Release
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReleaseTest {
    @Test fun readsTheBuildNumber() {
        assertEquals(41, Release.build("""{"tag_name":"build-41","name":"Chintu build 41"}"""))
        assertNull(Release.build("""{"tag_name":"v2"}"""))
        assertNull(Release.build("""{"message":"rate limit"}"""))
        assertNull(Release.build("<html>"))
        assertEquals("https://github.com/n-bharath-chowdary/chintu/releases/download/build-41/chintu.apk", Release.apk(41))
    }
}
