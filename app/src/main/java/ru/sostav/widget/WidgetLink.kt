package ru.sostav.widget

import android.content.Intent

data class WidgetLink(val open: String, val date: String) {
    companion object {
        const val OPEN = "widget_open"
        const val DATE = "widget_date"

        fun from(intent: Intent?): WidgetLink? {
            val open = intent?.getStringExtra(OPEN) ?: return null
            if (open != "day" && open != "create") return null
            return WidgetLink(open, intent.getStringExtra(DATE).orEmpty())
        }
    }
}
