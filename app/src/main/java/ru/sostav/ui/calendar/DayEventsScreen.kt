package ru.sostav.ui.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ru.sostav.logic.ConcertStatus
import ru.sostav.logic.OfficialKind
import ru.sostav.logic.concertsOn
import ru.sostav.logic.officialDay
import ru.sostav.ui.GroupDataViewModel
import ru.sostav.ui.components.ConcertChip
import ru.sostav.ui.components.StripeRow
import ru.sostav.ui.components.eventFill
import ru.sostav.ui.whenLabel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayEventsScreen(
    data: GroupDataViewModel,
    date: String,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onCreate: () -> Unit,
) {
    val day = remember(date) { runCatching { LocalDate.parse(date) }.getOrNull() }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(day?.let { dayTitle(it) } ?: "День")
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "Назад")
                }
            },
        )
        if (day == null) {
            Text(
                "Не получилось открыть эту дату",
                modifier = Modifier.padding(16.dp),
                style = MaterialTheme.typography.bodyLarge,
            )
            return
        }
        val events = concertsOn(data.concerts, day).sortedWith(
            compareBy<ru.sostav.logic.Concert> { it.status == ConcertStatus.CANCELLED }.thenBy { it.title },
        )
        val holiday = officialDay(day)?.takeIf { it.kind != OfficialKind.SHORT }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (holiday != null) {
                Text(
                    holiday.title,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            if (events.isEmpty()) {
                Text(
                    "В этот день событий нет",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            events.forEach { concert ->
                StripeRow(
                    title = concert.title.ifBlank { "Событие" },
                    subtitle = listOf(concert.whenLabel(), concert.city, concert.venue)
                        .filter { it.isNotBlank() }
                        .joinToString(" · "),
                    stripe = eventFill(concert.color, concert.status),
                    onClick = { onOpen(concert.id) },
                    trailing = { ConcertChip(concert.status) },
                )
            }
        }
        Button(
            onClick = onCreate,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .heightIn(min = 48.dp),
        ) {
            Text("Добавить событие")
        }
    }
}

private fun dayTitle(day: LocalDate): String {
    val text = day.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.forLanguageTag("ru")))
    return text.replaceFirstChar { it.titlecase(Locale.forLanguageTag("ru")) }
}
