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

    fun match(spoken: String, apps: List<InstalledApp>): AppMatch {
        val wanted = normal(spoken)
        if (wanted.isEmpty()) return AppMatch.None
        val tiers = listOf<(String) -> Boolean>(
            { it == wanted },
            { it.startsWith(wanted) },
            { wanted.length >= 3 && wanted in it },
        )
        for (fits in tiers) {
            val hits = apps.filter { fits(normal(it.label)) }.distinctBy { it.packageName }
            if (hits.size == 1) return AppMatch.Found(hits[0])
            if (hits.size > 1) return AppMatch.Ambiguous(hits.map { it.label }.sorted())
        }
        return AppMatch.None
    }
}
