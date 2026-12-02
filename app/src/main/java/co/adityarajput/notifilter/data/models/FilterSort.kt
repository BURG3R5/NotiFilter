package co.adityarajput.notifilter.data.models

enum class FilterSort {
    PRIORITY,
    APP,
    NEWEST,
    OLDEST,
    ACTION,
}

/**
 * Applies a display-only ordering to [this] list. The execution order of filters
 * is still governed by their priorities, which is why [FilterSort.PRIORITY] is
 * the default.
 */
fun List<Filter>.applySort(sort: FilterSort): List<Filter> = when (sort) {
    FilterSort.PRIORITY -> sortedBy { it.priority }

    FilterSort.APP -> sortedWith(
        compareBy<Filter> { it.app.name.lowercase() }.thenBy { it.priority },
    )

    FilterSort.NEWEST -> sortedByDescending { it.id }

    FilterSort.OLDEST -> sortedBy { it.id }

    FilterSort.ACTION -> sortedWith(
        compareBy<Filter> { it.action::class.simpleName.orEmpty() }.thenBy { it.priority },
    )
}

data class AppFilterGroup(val app: App, val filters: List<Filter>)

fun List<Filter>.groupByApp(): List<AppFilterGroup> =
    groupBy { it.app }.map { (app, filters) -> AppFilterGroup(app, filters) }
