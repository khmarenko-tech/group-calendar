package ru.sostav.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import ru.sostav.MainActivity
import ru.sostav.R
import ru.sostav.logic.Availability
import ru.sostav.logic.Concert
import ru.sostav.logic.ConcertStatus
import ru.sostav.logic.OfficialKind
import ru.sostav.logic.concertsOn
import ru.sostav.logic.officialDay
import ru.sostav.ui.dayMonth
import ru.sostav.ui.whenLabel
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val monthHeading = DateTimeFormatter.ofPattern("LLLL", Locale.forLanguageTag("ru"))

private fun monthLabel(month: YearMonth): String {
    val name = month.atDay(1).format(monthHeading)
    return name.replaceFirstChar { it.titlecase(Locale.forLanguageTag("ru")) }
}
private val weekdays = arrayOf("ПН", "ВТ", "СР", "ЧТ", "ПТ", "СБ", "ВС")
private val palette = listOf("blue", "green", "red", "orange", "purple", "pink", "teal", "slate")

class CalendarWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val widgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        provideContent {
            val prefs = currentState<Preferences>()
            if (!WidgetCache.signedIn) {
                SignedOut(openApp())
            } else {
                when (prefs[screenKey]) {
                    "day" -> DayPage(prefs, widgetId)
                    "edit" -> EditPage(prefs, widgetId)
                    else -> MonthPage(prefs)
                }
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

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WidgetSync.ensure(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetSync.stop()
    }
}

@Composable
private fun MonthPage(prefs: Preferences) {
    val month = prefs[monthKey]?.let { runCatching { YearMonth.parse(it) }.getOrNull() } ?: YearMonth.now()
    val weeks = widgetDays(month).chunked(7)
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(paper)
            .cornerRadius(20.dp)
            .padding(8.dp),
    ) {
        MonthHeader(month)
        Row(modifier = GlanceModifier.fillMaxWidth().padding(bottom = 4.dp, top = 2.dp)) {
            weekdays.forEachIndexed { index, label ->
                Text(
                    label,
                    modifier = GlanceModifier.defaultWeight(),
                    style = TextStyle(
                        color = if (index >= 5) weekend else muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    ),
                )
            }
        }
        Column(
            modifier = GlanceModifier
                .fillMaxWidth()
                .defaultWeight()
                .background(gridLine)
                .padding(start = 1.dp, top = 1.dp),
        ) {
            weeks.forEach { week ->
                Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                    week.forEach { day ->
                        DayCell(
                            day = day,
                            inMonth = day.month == month.month,
                            today = day == LocalDate.now(),
                            lines = linesFor(day),
                            modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthHeader(month: YearMonth) {
    Row(
        modifier = GlanceModifier.fillMaxWidth().padding(bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MonthArrow(previous = true, actionRunCallback<ShiftMonthAction>(actionParametersOf(deltaKey to -1)))
        Text(
            monthLabel(month),
            modifier = GlanceModifier.padding(horizontal = 8.dp),
            style = TextStyle(color = ink, fontSize = 18.sp, fontWeight = FontWeight.Bold),
        )
        MonthArrow(previous = false, actionRunCallback<ShiftMonthAction>(actionParametersOf(deltaKey to 1)))
        Box(modifier = GlanceModifier.defaultWeight()) { }
        Mark(
            "+",
            actionRunCallback<OpenDayAction>(actionParametersOf(dateParam to LocalDate.now().toString())),
        )
        Box(
            modifier = GlanceModifier
                .padding(start = 4.dp)
                .background(todayWash)
                .cornerRadius(8.dp)
                .padding(horizontal = 8.dp, vertical = 2.dp)
                .clickable(actionRunCallback<TodayMonthAction>()),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                LocalDate.now().dayOfMonth.toString(),
                style = TextStyle(color = accent, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
            )
        }
    }
}

@Composable
private fun DayCell(
    day: LocalDate,
    inMonth: Boolean,
    today: Boolean,
    lines: List<Line>,
    modifier: GlanceModifier,
) {
    val weekendDay = day.dayOfWeek.value >= 6
    val number = when {
        !inMonth -> outside
        weekendDay -> weekend
        else -> ink
    }
    Box(modifier = modifier.padding(end = 1.dp, bottom = 1.dp)) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(paper)
                .padding(horizontal = 1.dp, vertical = 1.dp)
                .clickable(actionRunCallback<OpenDayAction>(actionParametersOf(dateParam to day.toString()))),
        ) {
            Box(modifier = GlanceModifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    day.dayOfMonth.toString(),
                    modifier = if (today) {
                        GlanceModifier.background(todayWash).cornerRadius(8.dp).padding(horizontal = 5.dp, vertical = 1.dp)
                    } else {
                        GlanceModifier
                    },
                    style = TextStyle(
                        color = number,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    ),
                )
            }
            val shown = lines.take(2)
            shown.forEachIndexed { index, line ->
                val twoLines = shown.size == 1 && index == 0
                Text(
                    if (twoLines) breakOnSpace(line.text) else line.text,
                    modifier = if (line.behind) {
                        GlanceModifier.fillMaxWidth().background(chip).cornerRadius(3.dp)
                    } else {
                        GlanceModifier
                    },
                    maxLines = if (twoLines) 2 else 1,
                    style = TextStyle(
                        color = line.color,
                        fontSize = 9.sp,
                        fontWeight = if (line.behind) FontWeight.Medium else FontWeight.Bold,
                        fontFamily = FontFamily("sans-serif-condensed"),
                    ),
                )
            }
        }
    }
}

@Composable
private fun MonthArrow(previous: Boolean, action: Action) {
    Box(
        modifier = GlanceModifier
            .size(28.dp)
            .background(arrowWash)
            .cornerRadius(14.dp)
            .clickable(action),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            provider = ImageProvider(if (previous) R.drawable.ic_widget_prev else R.drawable.ic_widget_next),
            contentDescription = if (previous) "Предыдущий месяц" else "Следующий месяц",
            modifier = GlanceModifier.size(16.dp),
        )
    }
}

@Composable
private fun DayPage(prefs: Preferences, widgetId: Int) {
    val context = LocalContext.current
    val dateText = prefs[pickedDateKey].orEmpty()
    val day = runCatching { LocalDate.parse(dateText) }.getOrNull()
    val events = if (day == null) emptyList() else {
        concertsOn(WidgetCache.concerts, day).sortedWith(
            compareBy<Concert> { it.status == ConcertStatus.CANCELLED }.thenBy { it.title },
        )
    }
    val behind = if (day == null) emptyList() else behindRows(day)
    val holiday = day?.let { officialDay(it)?.takeIf { mark -> mark.kind != OfficialKind.SHORT }?.title }
    val listHeight = (LocalSize.current.height - 52.dp).coerceAtLeast(80.dp)
    Column(
        modifier = GlanceModifier.fillMaxSize().background(paper).cornerRadius(24.dp).padding(8.dp),
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Mark("‹", actionRunCallback<BackToMonthAction>())
            Text(
                day?.format(dayMonth) ?: "День",
                modifier = GlanceModifier.defaultWeight(),
                style = TextStyle(color = ink, fontSize = 16.sp, fontWeight = FontWeight.Bold),
            )
            if (day != null) {
                Mark("+", textAction(context, widgetId, FIELD_TITLE, "", day.toString(), ""))
            }
        }
        LazyColumn(modifier = GlanceModifier.fillMaxWidth().height(listHeight)) {
            if (!holiday.isNullOrBlank()) {
                item(itemId = 1L) {
                    Text(holiday, style = TextStyle(color = holidayInk, fontSize = 13.sp, fontWeight = FontWeight.Medium))
                }
            }
            if (events.isEmpty() && behind.isEmpty()) {
                item(itemId = 2L) {
                    Text(
                        "В этот день событий нет",
                        modifier = GlanceModifier.padding(top = 8.dp),
                        style = TextStyle(color = muted, fontSize = 14.sp),
                    )
                }
            }
            items(events, itemId = { it.id.hashCode().toLong() }) { concert ->
                Column(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                        .clickable(
                            actionRunCallback<OpenEventAction>(
                                actionParametersOf(eventParam to concert.id, dateParam to dateText),
                            ),
                        ),
                ) {
                    Text(
                        concert.title.ifBlank { "Событие" },
                        style = TextStyle(
                            color = eventColor(concert.color),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                    val subtitle = listOf(concert.whenLabel(), concert.city, concert.venue)
                        .filter { it.isNotBlank() }
                        .joinToString(" · ")
                    if (subtitle.isNotBlank()) {
                        Text(subtitle, maxLines = 2, style = TextStyle(color = muted, fontSize = 12.sp))
                    }
                }
            }
            items(behind, itemId = { it.title.hashCode().toLong() + it.calendar.hashCode() }) { row ->
                Column(modifier = GlanceModifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Text(
                        row.title,
                        style = TextStyle(color = muted, fontSize = 15.sp, fontWeight = FontWeight.Medium),
                    )
                    Text(row.calendar, maxLines = 1, style = TextStyle(color = muted, fontSize = 12.sp))
                }
            }
        }
    }
}

@Composable
private fun EditPage(prefs: Preferences, widgetId: Int) {
    val context = LocalContext.current
    val id = prefs[eventKey].orEmpty()
    val concert = WidgetCache.concerts.find { it.id == id }
    val dateText = prefs[pickedDateKey].orEmpty()
    val listHeight = (LocalSize.current.height - 48.dp).coerceAtLeast(80.dp)
    Column(
        modifier = GlanceModifier.fillMaxSize().background(paper).cornerRadius(24.dp).padding(8.dp),
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Mark("‹", actionRunCallback<BackToDayAction>())
            Text(
                concert?.title ?: "Событие",
                modifier = GlanceModifier.defaultWeight(),
                maxLines = 1,
                style = TextStyle(color = ink, fontSize = 16.sp, fontWeight = FontWeight.Bold),
            )
        }
        if (concert == null) {
            Text("Событие уже удалено", style = TextStyle(color = muted, fontSize = 14.sp))
        } else {
        val editable = canEdit(concert)
        LazyColumn(modifier = GlanceModifier.fillMaxWidth().height(listHeight)) {
            item(itemId = 10L) {
                Column {
                    Text(concert.whenLabel(), style = TextStyle(color = ink, fontSize = 13.sp))
                    val place = listOf(concert.city, concert.venue).filter { it.isNotBlank() }.joinToString(", ")
                    if (place.isNotBlank()) Text(place, style = TextStyle(color = muted, fontSize = 13.sp))
                    if (concert.note.isNotBlank()) Text(concert.note, maxLines = 3, style = TextStyle(color = ink, fontSize = 13.sp))
                    val error = prefs[errorKey]
                    if (!error.isNullOrBlank()) Text(error, style = TextStyle(color = weekend, fontSize = 12.sp))
                }
            }
            if (editable) {
                item(itemId = 11L) {
                    Row(modifier = GlanceModifier.fillMaxWidth().padding(top = 8.dp)) {
                        StatusChip("Идея", concert.status == ConcertStatus.IDEA, concert.id, ConcertStatus.IDEA.name)
                        StatusChip("Будет", concert.status == ConcertStatus.CONFIRMED, concert.id, ConcertStatus.CONFIRMED.name)
                        StatusChip("Нет", concert.status == ConcertStatus.CANCELLED, concert.id, ConcertStatus.CANCELLED.name)
                    }
                }
                item(itemId = 12L) {
                    Column(modifier = GlanceModifier.padding(top = 8.dp)) {
                        Text("Цвет", style = TextStyle(color = muted, fontSize = 12.sp))
                        Row(modifier = GlanceModifier.fillMaxWidth().padding(top = 4.dp)) {
                            palette.take(4).forEach { key ->
                                ColorDot(key, concert.color.ifBlank { "blue" } == key, concert.id)
                            }
                        }
                        Row(modifier = GlanceModifier.fillMaxWidth().padding(top = 4.dp)) {
                            palette.drop(4).forEach { key ->
                                ColorDot(key, concert.color.ifBlank { "blue" } == key, concert.id)
                            }
                        }
                    }
                }
                item(itemId = 13L) {
                    Column(modifier = GlanceModifier.padding(top = 8.dp)) {
                        FieldLink("Название", textAction(context, widgetId, FIELD_TITLE, concert.id, dateText, concert.title))
                        FieldLink("Город", textAction(context, widgetId, FIELD_CITY, concert.id, dateText, concert.city))
                        FieldLink("Место", textAction(context, widgetId, FIELD_VENUE, concert.id, dateText, concert.venue))
                        FieldLink("Заметка", textAction(context, widgetId, FIELD_NOTE, concert.id, dateText, concert.note))
                    }
                }
                item(itemId = 14L) {
                    val confirm = prefs[confirmKey] == "yes"
                    Text(
                        if (confirm) "Удалить совсем" else "Удалить",
                        modifier = GlanceModifier.padding(top = 10.dp, bottom = 8.dp).clickable(
                            actionRunCallback<DeleteEventAction>(
                                actionParametersOf(eventParam to concert.id, valueParam to if (confirm) "yes" else "no"),
                            ),
                        ),
                        style = TextStyle(color = weekend, fontSize = 15.sp, fontWeight = FontWeight.Medium),
                    )
                }
            } else {
                item(itemId = 15L) {
                    Text(
                        "Править может автор или администратор",
                        modifier = GlanceModifier.padding(top = 8.dp),
                        style = TextStyle(color = muted, fontSize = 13.sp),
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun StatusChip(label: String, selected: Boolean, eventId: String, status: String) {
    Text(
        label,
        modifier = GlanceModifier
            .padding(end = 6.dp)
            .background(if (selected) todayWash else chip)
            .cornerRadius(8.dp)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .clickable(
                actionRunCallback<SetStatusAction>(
                    actionParametersOf(eventParam to eventId, valueParam to status),
                ),
            ),
        style = TextStyle(
            color = if (selected) accent else ink,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        ),
    )
}

@Composable
private fun ColorDot(key: String, selected: Boolean, eventId: String) {
    Box(
        modifier = GlanceModifier
            .padding(end = 6.dp)
            .size(if (selected) 28.dp else 22.dp)
            .background(eventColor(key))
            .cornerRadius(8.dp)
            .clickable(
                actionRunCallback<SetColorAction>(
                    actionParametersOf(eventParam to eventId, valueParam to key),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Text("✓", style = TextStyle(color = paper, fontSize = 12.sp, fontWeight = FontWeight.Bold))
        }
    }
}

@Composable
private fun FieldLink(label: String, action: Action) {
    Text(
        label,
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable(action),
        style = TextStyle(color = accent, fontSize = 14.sp),
    )
}

@Composable
private fun Mark(label: String, action: Action) {
    Text(
        label,
        modifier = GlanceModifier.padding(horizontal = 6.dp, vertical = 2.dp).clickable(action),
        style = TextStyle(color = ink, fontSize = 20.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
    )
}

@Composable
internal fun SignedOut(open: Action) {
    Box(
        modifier = GlanceModifier.fillMaxSize().background(paper).cornerRadius(24.dp).padding(16.dp).clickable(open),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Календарь группы", style = TextStyle(color = ink, fontSize = 16.sp, fontWeight = FontWeight.Medium))
            Text("Войдите в приложение", style = TextStyle(color = muted, fontSize = 13.sp))
        }
    }
}

@Composable
internal fun openApp(): Action {
    val context = LocalContext.current
    return actionStartActivity(
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        },
    )
}

private fun textAction(
    context: Context,
    widgetId: Int,
    field: String,
    eventId: String,
    date: String,
    value: String,
): Action {
    val intent = Intent(context, WidgetTextActivity::class.java).apply {
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        putExtra("field", field)
        putExtra("event", eventId)
        putExtra("date", date)
        putExtra("value", value)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }
    return actionStartActivity(intent)
}

private fun widgetDays(month: YearMonth): List<LocalDate> {
    val first = month.atDay(1)
    val start = first.minusDays((first.dayOfWeek.value - 1).toLong())
    val end = month.atEndOfMonth()
    val tail = (7 - end.dayOfWeek.value) % 7
    val last = end.plusDays(tail.toLong())
    val count = ChronoUnit.DAYS.between(start, last).toInt() + 1
    return List(count) { start.plusDays(it.toLong()) }
}

private fun breakOnSpace(text: String): String {
    val space = text.indexOf(' ')
    if (space <= 0 || space >= text.length - 1) return text
    return text.substring(0, space) + "\n" + text.substring(space + 1)
}

private data class Line(
    val text: String,
    val color: androidx.glance.unit.ColorProvider,
    val behind: Boolean = false,
)

private data class BehindRow(val title: String, val calendar: String)

private fun linesFor(day: LocalDate): List<Line> {
    val events = concertsOn(WidgetCache.concerts, day)
        .filter { it.status != ConcertStatus.CANCELLED && it.title.isNotBlank() }
        .map { Line(it.title, eventColor(it.color)) }
    val holiday = officialDay(day)?.takeIf { it.kind != OfficialKind.SHORT }?.title
        ?.let { Line(it, holidayInk) }
    val behind = behindRows(day).map { Line(it.title, muted, behind = true) }
    return events + behind + listOfNotNull(holiday)
}

private fun behindRows(day: LocalDate): List<BehindRow> {
    return WidgetCache.others.flatMap { calendar ->
        val events = concertsOn(calendar.concerts, day)
            .filter { it.status != ConcertStatus.CANCELLED && it.title.isNotBlank() }
            .map { BehindRow(it.title, calendar.name) }
        val marks = calendar.absences.filter { it.covers(day) }.map { absence ->
            val name = calendar.names[absence.uid]?.substringBefore(" ")?.ifBlank { null } ?: "Кто-то"
            val word = when (absence.status) {
                Availability.CANNOT -> "не может"
                Availability.MAYBE -> "может быть"
                Availability.CAN -> "может"
            }
            BehindRow("$name $word", calendar.name)
        }.distinctBy { it.title.lowercase() }
        events + marks
    }
}

internal fun eventColor(key: String): androidx.glance.unit.ColorProvider = solid(
    when (key) {
        "green" -> 0xFF047857
        "red" -> 0xFFB91C1C
        "orange" -> 0xFFC2410C
        "purple" -> 0xFF6D28D9
        "pink" -> 0xFFBE185D
        "teal" -> 0xFF0F766E
        "slate" -> 0xFF475569
        else -> 0xFF1D4ED8
    },
)

internal fun solid(color: Long) = androidx.glance.color.ColorProvider(Color(color), Color(color))

internal val paper = solid(0xFFFFFFFF)
internal val ink = solid(0xFF0F172A)
internal val muted = solid(0xFF64748B)
private val outside = solid(0xFFA3ACB8)
private val gridLine = solid(0xFFE6EBF1)
private val arrowWash = solid(0xFFEFF6FF)
private val weekend = solid(0xFFDC2626)
private val accent = solid(0xFF1D4ED8)
private val todayWash = solid(0xFFDBEAFE)
private val holidayInk = solid(0xFF047857)
private val chip = solid(0xFFF1F5F9)

private fun GlanceModifier.size(side: Dp) = this.width(side).height(side)
