package com.chintu.assistant.core

import org.json.JSONException
import org.json.JSONObject

/** Chintu's releases on GitHub. A release is tagged "build-N", and N is the app's version code. */
object Release {
    const val LATEST = "https://api.github.com/repos/n-bharath-chowdary/chintu/releases/latest"

    fun apk(build: Int) = "https://github.com/n-bharath-chowdary/chintu/releases/download/build-$build/chintu.apk"

    /** The build number in GitHub's answer, or null when it can't be read. */
    fun build(json: String): Int? = try {
        JSONObject(json).optString("tag_name").removePrefix("build-").toIntOrNull()
    } catch (e: JSONException) {
        null
    }
}
