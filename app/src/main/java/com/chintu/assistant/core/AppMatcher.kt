package com.chintu.assistant.core

data class InstalledApp(val label: String, val packageName: String)

sealed interface AppMatch {
    data class Found(val app: InstalledApp) : AppMatch
    data class Ambiguous(val labels: List<String>) : AppMatch
    data object None : AppMatch
}

/** Finds the app a spoken name refers to. Never guesses between two equally good matches. */
object AppMatcher {
    private fun normal(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    private fun distance(a: String, b: String): Int {
        var row = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val next = IntArray(b.length + 1)
            next[0] = i
            for (j in 1..b.length) {
                next[j] = minOf(row[j] + 1, next[j - 1] + 1, row[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            }
            row = next
        }
        return row[b.length]
    }

    fun match(spoken: String, apps: List<InstalledApp>): AppMatch {
        val wanted = normal(spoken)
        if (wanted.isEmpty()) return AppMatch.None
        val tiers = listOf<(String) -> Boolean>(
            { it == wanted },
            { it.startsWith(wanted) },
            { wanted.length >= 3 && wanted in it },
        )
        // Speech gets a letter or two wrong: "lama" for "Llama".
        val allowed = if (wanted.length >= 7) 2 else if (wanted.length >= 4) 1 else 0
        for (fits in tiers + { name: String -> allowed > 0 && distance(name, wanted) <= allowed }) {
            val hits = apps.filter { fits(normal(it.label)) }.distinctBy { it.packageName }
            if (hits.size == 1) return AppMatch.Found(hits[0])
            if (hits.size > 1) return AppMatch.Ambiguous(hits.map { it.label }.sorted())
        }
        return AppMatch.None
    }
}
