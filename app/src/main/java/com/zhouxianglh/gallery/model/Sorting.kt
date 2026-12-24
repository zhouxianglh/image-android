package com.zhouxianglh.gallery.model

/** Sorting helpers shared by the repository and the UI. */
object MediaSorter {

    fun sort(items: List<MediaItem>, spec: SortSpec): List<MediaItem> {
        val comparator = when (spec.field) {
            SortField.DATE_CREATED -> compareBy<MediaItem> { it.dateCreated }
            SortField.DATE_MODIFIED -> compareBy { it.dateModified }
            SortField.SIZE -> compareBy { it.size }
            SortField.DURATION -> compareBy { it.durationMs }
        }
        return if (spec.order == SortOrder.DESC) {
            items.sortedWith(comparator.reversed())
        } else {
            items.sortedWith(comparator)
        }
    }

    /**
     * Builds the rows shown in the grid: plain cells, or day headers plus cells when
     * grouping by creation date is enabled.
     */
    fun buildRows(items: List<MediaItem>, groupByDay: Boolean): List<GridRow> {
        if (!groupByDay) return items.map { GridRow.Cell(it) }
        val rows = ArrayList<GridRow>(items.size + 16)
        var lastDay: String? = null
        for (item in items) {
            val day = item.dayKey()
            if (day != lastDay) {
                rows.add(GridRow.Header(day, DateUtil.formatDayHeader(item.dateCreated)))
                lastDay = day
            }
            rows.add(GridRow.Cell(item))
        }
        return rows
    }
}

sealed interface GridRow {
    data class Header(val key: String, val title: String) : GridRow
    data class Cell(val item: MediaItem) : GridRow
}
