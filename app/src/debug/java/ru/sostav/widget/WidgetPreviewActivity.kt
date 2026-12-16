package ru.sostav.widget

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.graphics.Color
import android.os.Bundle
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import ru.sostav.logic.Absence
import ru.sostav.logic.Availability
import ru.sostav.logic.Concert
import ru.sostav.logic.ConcertStatus
import ru.sostav.logic.DayPart
import java.time.YearMonth

class WidgetPreviewActivity : ComponentActivity() {
    private lateinit var host: AppWidgetHost

    override fun onCreate(savedInstanceState: Bundle?) {
        WidgetCache.holdPreview = true
        WidgetCache.signedIn = true
        WidgetCache.concerts = sampleConcerts()
        WidgetCache.others = sampleOthers()
        super.onCreate(savedInstanceState)
        host = AppWidgetHost(this, 2048)
        host.startListening()
        val manager = AppWidgetManager.getInstance(this)
        val widgetId = host.allocateAppWidgetId()
        val agenda = intent.getStringExtra("mode") == "agenda"
        val provider = ComponentName(
            this,
            if (agenda) AgendaWidgetReceiver::class.java else CalendarWidgetReceiver::class.java,
        )
        val options = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 360)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 640)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 360)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 640)
        }
        val bound = manager.bindAppWidgetIdIfAllowed(widgetId, provider, options)
        if (!bound) {
            setContentView(TextView(this).apply { text = "bind failed $widgetId" })
            return
        }
        manager.updateAppWidgetOptions(widgetId, options)
        val info = manager.getAppWidgetInfo(widgetId)
        val hostView: AppWidgetHostView = host.createView(this, widgetId, info)
        hostView.setAppWidget(widgetId, info)
        hostView.setPadding(0, 0, 0, 0)
        val density = resources.displayMetrics.density
        val width = (360 * density).toInt()
        val height = (640 * density).toInt()
        val frame = FrameLayout(this)
        frame.setBackgroundColor(Color.parseColor("#D9E2EC"))
        frame.addView(hostView, FrameLayout.LayoutParams(width, height))
        setContentView(frame)
        lifecycleScope.launch {
            val glanceId = GlanceAppWidgetManager(this@WidgetPreviewActivity).getGlanceIdBy(widgetId)
            WidgetCache.holdPreview = true
            WidgetCache.signedIn = true
            WidgetCache.concerts = sampleConcerts()
            WidgetCache.others = sampleOthers()
            if (intent.getStringExtra("mode") == "agenda") {
                AgendaWidget().update(this@WidgetPreviewActivity, glanceId)
            } else {
                CalendarWidget().update(this@WidgetPreviewActivity, glanceId)
            }
        }
    }

    override fun onDestroy() {
        host.stopListening()
        super.onDestroy()
    }
}

private fun sampleOthers(): List<OtherCalendar> {
    val month = YearMonth.now()
    fun day(number: Int) = month.atDay(number.coerceAtMost(month.lengthOfMonth()))
    fun event(number: Int, title: String) = Concert(
        id = "other-$number",
        title = title,
        date = day(number),
        endDate = day(number),
        part = DayPart.EVENING,
        city = "",
        venue = "",
        note = "",
        status = ConcertStatus.CONFIRMED,
        createdBy = "other",
    )
    return listOf(
        OtherCalendar(
            name = "Соседи",
            concerts = listOf(event(2, "Запись"), event(9, "Студия")),
            absences = listOf(
                Absence(
                    id = "other-absence",
                    uid = "sasha",
                    start = day(11),
                    end = day(11),
                    parts = emptySet(),
                    status = Availability.CANNOT,
                    note = "",
                ),
            ),
            names = mapOf("sasha" to "Саша"),
        ),
    )
}

private fun sampleConcerts(): List<Concert> {
    val month = YearMonth.now()
    fun on(day: Int, title: String, color: String, start: String = "19:30", end: String = "22:00") = Concert(
        id = "preview-$day-$title",
        title = title,
        date = month.atDay(day.coerceAtMost(month.lengthOfMonth())),
        endDate = month.atDay(day.coerceAtMost(month.lengthOfMonth())),
        part = DayPart.EVENING,
        city = "Москва",
        venue = "Клуб",
        note = "Прогон",
        status = ConcertStatus.CONFIRMED,
        createdBy = "",
        color = color,
        startTime = start,
        endTime = end,
    )
    return listOf(
        on(2, "Репетиция", "blue"),
        on(5, "Репетиция", "blue"),
        on(8, "Оплата Даня", "purple"),
        on(12, "Репетиция", "blue"),
        on(14, "Оплата Даня", "purple"),
        on(14, "Репетиция", "blue"),
        on(16, "Репетиция", "blue"),
        on(19, "Фестиваль", "red"),
        on(20, "Рок-н-ролл", "orange"),
        on(23, "Репетиция", "blue"),
        on(26, "Аренда", "teal"),
        on(27, "Радио", "green"),
        on(30, "Репетиция", "blue"),
    )
}
