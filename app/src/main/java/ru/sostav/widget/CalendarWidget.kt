package ru.sostav.widget

import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.color.ColorProvider
import androidx.glance.text.TextStyle
import ru.sostav.MainActivity
import ru.sostav.logic.Concert
import ru.sostav.logic.ConcertStatus
import ru.sostav.logic.OfficialKind
import ru.sostav.logic.concertsOn
import ru.sostav.logic.officialDay
import java.time.LocalDate
import java.time.YearMonth

private val monthKey = stringPreferencesKey("month")
private val deltaKey = ActionParameters.Key<Int>("delta")

private val shortMonths = arrayOf(
    "ЯНВ.", "ФЕВ.", "МАРТ", "АПР.", "МАЙ", "ИЮНЬ",
    "ИЮЛЬ", "АВГ.", "СЕНТ.", "ОКТ.", "НОЯБ.", "ДЕК.",
)
private val weekdays = arrayOf("ПН", "ВТ", "СР", "ЧТ", "ПТ", "СБ", "ВС")

class CalendarWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val prefs = currentState<Preferences>()
            val month = monthOf(prefs)
            val context = LocalContext.current
            if (!WidgetCache.signedIn) {
                SignedOut(openApp(context, "create", LocalDate.now().toString()))
            } else {
                MonthGrid(
                    month = month,
                    concerts = WidgetCache.concerts,
                    onDay = { day -> openApp(context, "day", day.toString()) },
                    onCreate = openApp(context, "create", LocalDate.now().toString()),
                )
            }
        }
    }
}

class CalendarWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = CalendarWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetSync.ensure(context)
    }

    override fun onUpdate(context: Context, appWidgetManager: android.appwidget.AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WidgetSync.ensure(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetSync.stop()
    }
}

class ShiftMonthAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val delta = parameters[deltaKey] ?: return
        updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
            val next = monthOf(prefs).plusMonths(delta.toLong())
            prefs.toMutablePreferences().apply { this[monthKey] = next.toString() }
        }
        CalendarWidget().update(context, glanceId)
    }
}

class TodayMonthAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
            prefs.toMutablePreferences().apply { this[monthKey] = YearMonth.now().toString() }
        }
        CalendarWidget().update(context, glanceId)
    }
}

private fun monthOf(prefs: Preferences): YearMonth {
    return prefs[monthKey]?.let { runCatching { YearMonth.parse(it) }.getOrNull() } ?: YearMonth.now()
}

private fun openApp(context: Context, open: String, date: String): Action {
    val intent = Intent(context, MainActivity::class.java).apply {
        putExtra(WidgetLink.OPEN, open)
        putExtra(WidgetLink.DATE, date)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    return actionStartActivity(intent)
}

private fun widgetDays(month: YearMonth): List<LocalDate> {
    val first = month.atDay(1)
    val start = first.minusDays((first.dayOfWeek.value - 1).toLong())
    return List(42) { start.plusDays(it.toLong()) }
}

private data class Line(val text: String, val day: Long, val night: Long)

private fun linesFor(day: LocalDate, concerts: List<Concert>): List<Line> {
    val events = concertsOn(concerts, day)
        .filter { it.status != ConcertStatus.CANCELLED && it.title.isNotBlank() }
        .map { Line(it.title, eventColor(it.color).first, eventColor(it.color).second) }
    val holiday = officialDay(day)?.takeIf { it.kind != OfficialKind.SHORT }?.title
    val mark = holiday?.let { Line(it, 0xFF047857, 0xFF6EE7B7) }
    return events + listOfNotNull(mark)
}

private fun eventColor(key: String): Pair<Long, Long> = when (key) {
    "green" -> 0xFF047857 to 0xFF6EE7B7
    "red" -> 0xFFB91C1C to 0xFFFCA5A5
    "orange" -> 0xFFC2410C to 0xFFFDBA74
    "purple" -> 0xFF6D28D9 to 0xFFDDD6FE
    "pink" -> 0xFFBE185D to 0xFFFBCFE8
    "teal" -> 0xFF0F766E to 0xFF99F6E4
    "slate" -> 0xFF475569 to 0xFFCBD5E1
    else -> 0xFF1D4ED8 to 0xFF93C5FD
}

private fun ink(day: Long, night: Long) = ColorProvider(Color(day), Color(night))

@androidx.compose.runtime.Composable
private fun SignedOut(open: Action) {
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ink(0xFFFFFFFF, 0xFF0F172A))
            .cornerRadius(24.dp)
            .padding(16.dp)
            .clickable(open),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "Календарь группы",
                style = TextStyle(color = ink(0xFF0F172A, 0xFFF8FAFC), fontSize = 16.sp, fontWeight = FontWeight.Medium),
            )
            Text(
                "Войдите в приложение",
                style = TextStyle(color = ink(0xFF64748B, 0xFF94A3B8), fontSize = 13.sp),
            )
        }
    }
}

@androidx.compose.runtime.Composable
private fun MonthGrid(
    month: YearMonth,
    concerts: List<Concert>,
    onDay: (LocalDate) -> Action,
    onCreate: Action,
) {
    val today = LocalDate.now()
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ink(0xFFFFFFFF, 0xFF0F172A))
            .cornerRadius(24.dp)
            .padding(8.dp),
    ) {
        Header(month, onCreate)
        Row(modifier = GlanceModifier.fillMaxWidth().padding(bottom = 2.dp)) {
            weekdays.forEachIndexed { index, label ->
                Text(
                    label,
                    modifier = GlanceModifier.defaultWeight(),
                    style = TextStyle(
                        color = if (index >= 5) ink(0xFFDC2626, 0xFFFCA5A5) else ink(0xFF64748B, 0xFF94A3B8),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                    ),
                )
            }
        }
        widgetDays(month).chunked(7).forEach { week ->
            Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                week.forEach { day ->
                    DayCell(
                        day = day,
                        inMonth = day.month == month.month,
                        today = day == today,
                        lines = linesFor(day, concerts),
                        open = onDay(day),
                        modifier = GlanceModifier.defaultWeight(),
                    )
                }
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun Header(month: YearMonth, onCreate: Action) {
    Row(
        modifier = GlanceModifier.fillMaxWidth().padding(bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NavMark("‹", actionRunCallback<ShiftMonthAction>(androidx.glance.action.actionParametersOf(deltaKey to -1)))
        Text(
            shortMonths[month.monthValue - 1],
            style = TextStyle(
                color = ink(0xFF0F172A, 0xFFF8FAFC),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            ),
        )
        NavMark("›", actionRunCallback<ShiftMonthAction>(androidx.glance.action.actionParametersOf(deltaKey to 1)))
        Box(modifier = GlanceModifier.defaultWeight()) { }
        NavMark("+", onCreate)
        Box(
            modifier = GlanceModifier
                .padding(start = 4.dp)
                .background(ink(0xFFEFF6FF, 0xFF1E3A8A))
                .cornerRadius(8.dp)
                .padding(horizontal = 8.dp, vertical = 2.dp)
                .clickable(actionRunCallback<TodayMonthAction>()),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                LocalDate.now().dayOfMonth.toString(),
                style = TextStyle(
                    color = ink(0xFF1D4ED8, 0xFFBFDBFE),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                ),
            )
        }
    }
}

@androidx.compose.runtime.Composable
private fun NavMark(label: String, action: Action) {
    Text(
        label,
        modifier = GlanceModifier.padding(horizontal = 6.dp, vertical = 2.dp).clickable(action),
        style = TextStyle(
            color = ink(0xFF0F172A, 0xFFF8FAFC),
            fontSize = 20.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        ),
    )
}

@androidx.compose.runtime.Composable
private fun DayCell(
    day: LocalDate,
    inMonth: Boolean,
    today: Boolean,
    lines: List<Line>,
    open: Action,
    modifier: GlanceModifier,
) {
    val weekend = day.dayOfWeek.value >= 6
    val number = when {
        !inMonth -> ink(0xFF94A3B8, 0xFF64748B)
        weekend -> ink(0xFFDC2626, 0xFFFCA5A5)
        else -> ink(0xFF0F172A, 0xFFF8FAFC)
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(1.dp)
            .clickable(open),
    ) {
        val numberModifier = if (today) {
            GlanceModifier
                .background(ink(0xFFDBEAFE, 0xFF1E3A8A))
                .cornerRadius(6.dp)
                .padding(horizontal = 4.dp)
        } else {
            GlanceModifier
        }
        Box(modifier = GlanceModifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                day.dayOfMonth.toString(),
                modifier = numberModifier,
                style = TextStyle(
                    color = number,
                    fontSize = 12.sp,
                    fontWeight = if (today) FontWeight.Bold else FontWeight.Medium,
                    textAlign = TextAlign.Center,
                ),
            )
        }
        val shown = lines.take(2)
        shown.forEachIndexed { index, line ->
            val wrap = shown.size == 1 && index == 0
            Text(
                line.text,
                maxLines = if (wrap) 2 else 1,
                style = TextStyle(
                    color = ink(line.day, line.night),
                    fontSize = 9.sp,
                ),
            )
        }
    }
}

private val Int.dp get() = androidx.compose.ui.unit.Dp(this.toFloat())
