package ru.sostav.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import ru.sostav.data.Graph
import ru.sostav.logic.Concert
import ru.sostav.logic.ConcertStatus
import java.time.YearMonth

internal val monthKey = stringPreferencesKey("month")
internal val screenKey = stringPreferencesKey("screen")
internal val pickedDateKey = stringPreferencesKey("picked")
internal val eventKey = stringPreferencesKey("event")
internal val confirmKey = stringPreferencesKey("confirm")
internal val errorKey = stringPreferencesKey("error")

internal val dateParam = ActionParameters.Key<String>("date")
internal val eventParam = ActionParameters.Key<String>("event")
internal val valueParam = ActionParameters.Key<String>("value")
internal val deltaKey = ActionParameters.Key<Int>("delta")

internal const val FIELD_TITLE = "title"
internal const val FIELD_CITY = "city"
internal const val FIELD_VENUE = "venue"
internal const val FIELD_NOTE = "note"

internal fun canEdit(concert: Concert): Boolean {
    val uid = WidgetCache.uid
    return concert.createdBy.isBlank() || concert.createdBy == uid || WidgetCache.isAdmin
}

internal suspend fun writeWidget(
    context: Context,
    glanceId: GlanceId,
    block: MutablePreferences.() -> Unit,
) {
    updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
        prefs.toMutablePreferences().apply(block)
    }
    refreshWidget(context, glanceId)
}

internal suspend fun refreshWidget(context: Context, glanceId: GlanceId) {
    val widgetId = GlanceAppWidgetManager(context).getAppWidgetId(glanceId)
    val provider = AppWidgetManager.getInstance(context).getAppWidgetInfo(widgetId)?.provider?.className.orEmpty()
    if (provider.endsWith("AgendaWidgetReceiver")) AgendaWidget().update(context, glanceId)
    else CalendarWidget().update(context, glanceId)
}

internal suspend fun writeWidget(context: Context, appWidgetId: Int, block: MutablePreferences.() -> Unit) {
    val glanceId = GlanceAppWidgetManager(context).getGlanceIdBy(appWidgetId)
    writeWidget(context, glanceId, block)
}

class ShiftMonthAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val delta = parameters[deltaKey] ?: return
        writeWidget(context, glanceId) {
            val current = this[monthKey]?.let { runCatching { YearMonth.parse(it) }.getOrNull() } ?: YearMonth.now()
            this[monthKey] = current.plusMonths(delta.toLong()).toString()
            this[screenKey] = "month"
            remove(confirmKey)
            remove(errorKey)
        }
    }
}

class TodayMonthAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        writeWidget(context, glanceId) {
            this[monthKey] = YearMonth.now().toString()
            this[screenKey] = "month"
            remove(confirmKey)
            remove(errorKey)
        }
    }
}

class OpenDayAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val date = parameters[dateParam] ?: return
        writeWidget(context, glanceId) {
            this[screenKey] = "day"
            this[pickedDateKey] = date
            remove(eventKey)
            remove(confirmKey)
            remove(errorKey)
        }
    }
}

class BackToMonthAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        writeWidget(context, glanceId) {
            this[screenKey] = "month"
            remove(eventKey)
            remove(confirmKey)
            remove(errorKey)
        }
    }
}

class OpenAgendaEventAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[eventParam] ?: return
        writeWidget(context, glanceId) {
            this[screenKey] = "event"
            this[eventKey] = id
            parameters[dateParam]?.let { this[pickedDateKey] = it }
            remove(confirmKey)
            remove(errorKey)
        }
    }
}

class BackToAgendaAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        writeWidget(context, glanceId) {
            this[screenKey] = "list"
            remove(eventKey)
            remove(confirmKey)
            remove(errorKey)
        }
    }
}

class OpenEventAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[eventParam] ?: return
        writeWidget(context, glanceId) {
            this[screenKey] = "edit"
            this[eventKey] = id
            parameters[dateParam]?.let { this[pickedDateKey] = it }
            remove(confirmKey)
            remove(errorKey)
        }
    }
}

class BackToDayAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        writeWidget(context, glanceId) {
            this[screenKey] = "day"
            remove(eventKey)
            remove(confirmKey)
            remove(errorKey)
        }
    }
}

class SetStatusAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[eventParam] ?: return
        val status = ConcertStatus.entries.find { it.name == parameters[valueParam] } ?: return
        val concert = WidgetCache.concerts.find { it.id == id } ?: return
        if (!canEdit(concert)) return
        val groupId = WidgetCache.groupId ?: return
        runCatching { Graph.schedule.saveConcert(groupId, concert.copy(status = status)) }
            .onFailure { error ->
                writeWidget(context, glanceId) { this[errorKey] = error.message ?: "Не сохранилось" }
            }
    }
}

class SetColorAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[eventParam] ?: return
        val color = parameters[valueParam] ?: return
        val concert = WidgetCache.concerts.find { it.id == id } ?: return
        if (!canEdit(concert)) return
        val groupId = WidgetCache.groupId ?: return
        runCatching { Graph.schedule.saveConcert(groupId, concert.copy(color = color)) }
            .onFailure { error ->
                writeWidget(context, glanceId) { this[errorKey] = error.message ?: "Не сохранилось" }
            }
    }
}

class DeleteEventAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[eventParam] ?: return
        val concert = WidgetCache.concerts.find { it.id == id }
        if (concert != null && !canEdit(concert)) return
        if (parameters[valueParam] != "yes") {
            writeWidget(context, glanceId) { this[confirmKey] = "yes" }
            return
        }
        val groupId = WidgetCache.groupId ?: return
        runCatching { Graph.schedule.deleteConcert(groupId, id) }
            .onSuccess {
                writeWidget(context, glanceId) {
                    this[screenKey] = "day"
                    remove(eventKey)
                    remove(confirmKey)
                    remove(errorKey)
                }
            }
            .onFailure { error ->
                writeWidget(context, glanceId) { this[errorKey] = error.message ?: "Не удалилось" }
            }
    }
}
