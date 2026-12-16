package ru.sostav.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.itemsIndexed
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import ru.sostav.logic.Concert
import ru.sostav.logic.upcomingConcerts
import ru.sostav.ui.clockLabel
import ru.sostav.ui.dayMonth
import ru.sostav.ui.whenLabel
import java.time.LocalDate

class AgendaWidget : GlanceAppWidget() {
    override val stateDefinition = androidx.glance.state.PreferencesGlanceStateDefinition
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val prefs = currentState<Preferences>()
            if (!WidgetCache.signedIn) {
                SignedOut(openApp())
            } else if (prefs[screenKey] == "event") {
                AgendaEvent(prefs)
            } else {
                AgendaList()
            }
        }
    }
}

class AgendaWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = AgendaWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetSync.ensure(context)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WidgetSync.ensure(context)
    }
}

@Composable
private fun AgendaList() {
    val rows = upcomingConcerts(WidgetCache.concerts)
    val listHeight = (LocalSize.current.height - 48.dp).coerceAtLeast(80.dp)
    Column(
        modifier = GlanceModifier.fillMaxSize().background(paper).cornerRadius(24.dp).padding(10.dp),
    ) {
        Text(
            "Ближайшие",
            modifier = GlanceModifier.padding(bottom = 6.dp),
            style = TextStyle(color = ink, fontSize = 18.sp, fontWeight = FontWeight.Bold),
        )
        if (rows.isEmpty()) {
            Text("Ближайших событий нет", style = TextStyle(color = muted, fontSize = 14.sp))
        } else {
            LazyColumn(modifier = GlanceModifier.fillMaxWidth().height(listHeight)) {
                itemsIndexed(rows, itemId = { index, _ -> index.toLong() + 1 }) { _, row ->
                    val (day, concert) = row
                    AgendaRow(day, concert)
                }
            }
        }
    }
}

@Composable
private fun AgendaRow(day: LocalDate, concert: Concert) {
    val clock = concert.clockLabel()
    val place = listOf(concert.city, concert.venue).filter { it.isNotBlank() }.joinToString(", ")
    val whenText = listOf(day.format(dayMonth), clock).filter { it.isNotBlank() }.joinToString(", ")
    Column(
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable(
                actionRunCallback<OpenAgendaEventAction>(
                    actionParametersOf(eventParam to concert.id, dateParam to day.toString()),
                ),
            ),
    ) {
        Text(whenText, style = TextStyle(color = muted, fontSize = 12.sp, fontWeight = FontWeight.Medium))
        Text(
            concert.title,
            maxLines = 2,
            style = TextStyle(color = eventColor(concert.color), fontSize = 16.sp, fontWeight = FontWeight.Bold),
        )
        if (place.isNotBlank()) {
            Text(place, maxLines = 1, style = TextStyle(color = muted, fontSize = 13.sp))
        }
    }
}

@Composable
private fun AgendaEvent(prefs: Preferences) {
    val concert = WidgetCache.concerts.find { it.id == prefs[eventKey] }
    Column(
        modifier = GlanceModifier.fillMaxSize().background(paper).cornerRadius(24.dp).padding(10.dp),
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "‹",
                modifier = GlanceModifier.padding(end = 8.dp).clickable(actionRunCallback<BackToAgendaAction>()),
                style = TextStyle(color = ink, fontSize = 22.sp, fontWeight = FontWeight.Bold),
            )
            Text(
                concert?.title ?: "Событие",
                modifier = GlanceModifier.defaultWeight(),
                maxLines = 2,
                style = TextStyle(color = ink, fontSize = 18.sp, fontWeight = FontWeight.Bold),
            )
        }
        if (concert == null) {
            Text("Событие уже удалено", style = TextStyle(color = muted, fontSize = 14.sp))
        } else {
            val place = listOf(concert.city, concert.venue).filter { it.isNotBlank() }.joinToString(", ")
            Text(concert.whenLabel(), modifier = GlanceModifier.padding(top = 8.dp), style = TextStyle(color = ink, fontSize = 15.sp))
            if (place.isNotBlank()) {
                Text(place, modifier = GlanceModifier.padding(top = 4.dp), style = TextStyle(color = muted, fontSize = 14.sp))
            }
            if (concert.note.isNotBlank()) {
                Text(concert.note, modifier = GlanceModifier.padding(top = 8.dp), maxLines = 6, style = TextStyle(color = ink, fontSize = 14.sp))
            }
        }
    }
}
