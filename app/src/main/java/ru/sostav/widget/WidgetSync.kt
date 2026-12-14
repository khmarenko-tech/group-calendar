package ru.sostav.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import ru.sostav.BuildConfig
import ru.sostav.data.Graph
import ru.sostav.data.Session
import ru.sostav.logic.Concert

object WidgetCache {
    @Volatile var signedIn: Boolean = true
    @Volatile var concerts: List<Concert> = emptyList()
}

object WidgetSync {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    fun startIfPlaced(context: Context) {
        if (!BuildConfig.FIREBASE_CONFIGURED) return
        val app = context.applicationContext
        scope.launch {
            val placed = runCatching {
                GlanceAppWidgetManager(app).getGlanceIds(CalendarWidget::class.java)
            }.getOrDefault(emptyList())
            if (placed.isNotEmpty()) ensure(app)
        }
    }

    @Synchronized
    fun ensure(context: Context) {
        if (!BuildConfig.FIREBASE_CONFIGURED) return
        if (job?.isActive == true) return
        val app = context.applicationContext
        job = scope.launch { collect(app) }
    }

    @Synchronized
    fun stop() {
        job?.cancel()
        job = null
    }

    private suspend fun collect(context: Context) {
        Graph.accounts.observe().collectLatest { session ->
            when (session) {
                Session.Loading -> Unit
                Session.SignedOut -> {
                    WidgetCache.signedIn = false
                    WidgetCache.concerts = emptyList()
                    CalendarWidget().updateAll(context)
                }
                is Session.Failed -> Unit
                is Session.Ready -> {
                    WidgetCache.signedIn = true
                    val groupId = session.profile.groupId
                    if (groupId.isNullOrBlank()) {
                        WidgetCache.concerts = emptyList()
                        CalendarWidget().updateAll(context)
                    } else {
                        Graph.schedule.concerts(groupId).collect { list ->
                            WidgetCache.concerts = list
                            CalendarWidget().updateAll(context)
                        }
                    }
                }
            }
        }
    }
}
