package ru.sostav.widget

import android.appwidget.AppWidgetManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.sostav.data.Graph
import ru.sostav.data.userMessage
import ru.sostav.logic.Concert
import ru.sostav.logic.ConcertStatus
import ru.sostav.logic.DayPart
import ru.sostav.ui.theme.SostavTheme
import java.time.LocalDate

class WidgetTextActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
        val field = intent.getStringExtra("field").orEmpty()
        val eventId = intent.getStringExtra("event").orEmpty()
        val dateText = intent.getStringExtra("date").orEmpty()
        val initial = intent.getStringExtra("value").orEmpty()
        if (widgetId < 0 || field.isBlank()) {
            finish()
            return
        }
        setContent {
            SostavTheme {
                var value by remember { mutableStateOf(initial) }
                var error by remember { mutableStateOf<String?>(null) }
                var saving by remember { mutableStateOf(false) }
                val scope = rememberCoroutineScope()
                Surface(shape = RoundedCornerShape(20.dp), modifier = Modifier.padding(12.dp)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(fieldLabel(field))
                        OutlinedTextField(
                            value = value,
                            onValueChange = { value = it.take(fieldLimit(field)) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = field != FIELD_NOTE,
                            minLines = if (field == FIELD_NOTE) 3 else 1,
                        )
                        if (!error.isNullOrBlank()) Text(error.orEmpty())
                        Button(
                            onClick = {
                                if (field == FIELD_TITLE && value.isBlank()) {
                                    error = "Напишите название"
                                    return@Button
                                }
                                saving = true
                                scope.launch {
                                    val saved = runCatching {
                                        saveField(field, eventId, dateText, value)
                                    }
                                    saving = false
                                    saved.onSuccess { id ->
                                        writeWidget(this@WidgetTextActivity, widgetId) {
                                            this[screenKey] = "edit"
                                            this[eventKey] = id
                                            if (dateText.isNotBlank()) this[pickedDateKey] = dateText
                                            remove(errorKey)
                                        }
                                        finish()
                                    }.onFailure {
                                        error = it.userMessage()
                                    }
                                }
                            },
                            enabled = !saving,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(if (saving) "Сохраняю…" else "Сохранить") }
                        TextButton(onClick = { finish() }, modifier = Modifier.fillMaxWidth()) {
                            Text("Отмена")
                        }
                    }
                }
            }
        }
    }
}

private suspend fun saveField(field: String, eventId: String, dateText: String, raw: String): String {
    val groupId = WidgetCache.groupId ?: error("Сначала откройте календарь в приложении")
    val uid = WidgetCache.uid ?: error("Войдите в приложение")
    val value = raw.trim()
    if (eventId.isBlank()) {
        val day = runCatching { LocalDate.parse(dateText) }.getOrNull() ?: LocalDate.now()
        if (value.isBlank()) error("Напишите название")
        return Graph.schedule.saveConcert(
            groupId,
            Concert(
                id = "",
                title = value,
                date = day,
                endDate = day,
                part = DayPart.EVENING,
                city = "",
                venue = "",
                note = "",
                status = ConcertStatus.IDEA,
                createdBy = uid,
                color = "blue",
            ),
        )
    }
    val concert = WidgetCache.concerts.find { it.id == eventId } ?: error("Событие уже удалено")
    if (!canEdit(concert)) error("Править может автор или администратор")
    val updated = when (field) {
        FIELD_CITY -> concert.copy(city = value)
        FIELD_VENUE -> concert.copy(venue = value)
        FIELD_NOTE -> concert.copy(note = value)
        else -> concert.copy(title = value)
    }
    return Graph.schedule.saveConcert(groupId, updated)
}

private fun fieldLabel(field: String) = when (field) {
    FIELD_CITY -> "Город"
    FIELD_VENUE -> "Место"
    FIELD_NOTE -> "Заметка"
    else -> "Название"
}

private fun fieldLimit(field: String) = when (field) {
    FIELD_NOTE -> 499
    FIELD_TITLE -> 119
    else -> 80
}
