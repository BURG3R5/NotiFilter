package co.adityarajput.notifilter.data.models

enum class AppSort {
    NAME_ASC,
    NAME_DESC,
    PACKAGE,
}

fun List<App>.applySort(sort: AppSort): List<App> = when (sort) {
    AppSort.NAME_ASC -> sortedWith(compareBy<App> { it.name.lowercase() })

    AppSort.NAME_DESC -> sortedWith(compareByDescending<App> { it.name.lowercase() })

    AppSort.PACKAGE -> sortedWith(
        compareBy<App> { it.packageName.lowercase() }.thenBy { it.name.lowercase() },
    )
}
