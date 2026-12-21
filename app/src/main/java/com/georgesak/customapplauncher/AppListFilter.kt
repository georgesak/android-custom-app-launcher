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
        labelSelector: (T) -> String,
        isSelectedPredicate: ((T) -> Boolean)? = null
    ): List<T> {
        val trimmedQuery = query.trim()
        val filtered = if (trimmedQuery.isEmpty()) {
            apps
        } else {
            apps.filter { item ->
                labelSelector(item).contains(trimmedQuery, ignoreCase = true)
            }
        }

        if (filtered.size <= 1) {
            return filtered
        }

        val effectiveIsSelected: ((T) -> Boolean)? = isSelectedPredicate
            ?: selectedPackageName?.takeIf { it.isNotBlank() }?.let { selectedPkg ->
                { item -> packageNameSelector(item) == selectedPkg }
            }

        return filtered.sortedWith { a, b ->
            if (effectiveIsSelected != null) {
                val aSelected = effectiveIsSelected(a)
                val bSelected = effectiveIsSelected(b)
                if (aSelected != bSelected) {
                    return@sortedWith if (aSelected) -1 else 1
                }
            }
            val labelCmp = String.CASE_INSENSITIVE_ORDER.compare(labelSelector(a), labelSelector(b))
            if (labelCmp != 0) labelCmp else packageNameSelector(a).compareTo(packageNameSelector(b))
        }
    }
}
