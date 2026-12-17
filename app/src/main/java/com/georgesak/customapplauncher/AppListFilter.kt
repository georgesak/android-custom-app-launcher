package com.georgesak.customapplauncher

/**
 * Pure filtering and sorting helpers for the installed-app list.
 */
object AppListFilter {
    fun <T> filterAndSort(
        apps: List<T>,
        selectedPackageName: String?,
        query: String,
        packageNameSelector: (T) -> String,
        labelSelector: (T) -> String
    ): List<T> {
        val trimmedQuery = query.trim()
        val filtered = if (trimmedQuery.isEmpty()) {
            apps
        } else {
            apps.filter { item ->
                labelSelector(item).contains(trimmedQuery, ignoreCase = true)
            }
        }

        return filtered.sortedWith(
            compareBy<T> { packageNameSelector(it) != selectedPackageName }
                .thenBy(String.CASE_INSENSITIVE_ORDER, labelSelector)
                .thenBy(packageNameSelector)
        )
    }
}
