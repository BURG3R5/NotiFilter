package co.adityarajput.notifilter.data.models

import kotlinx.serialization.Serializable

@Serializable
data class App(val name: String, val packageName: String) {
    /**
     * Checks whether the app's name or package name matches a free-text [query].
     * A blank query matches every app.
     */
    fun matchesQuery(query: String): Boolean {
        val term = query.trim()
        if (term.isEmpty()) return true

        return name.contains(term, ignoreCase = true)
                || packageName.contains(term, ignoreCase = true)
    }
}

val None = App("", "")
val Any = App("Any app", ".*")
