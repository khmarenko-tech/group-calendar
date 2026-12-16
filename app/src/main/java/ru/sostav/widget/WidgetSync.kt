package ru.sostav.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import ru.sostav.BuildConfig
import ru.sostav.data.Graph
import ru.sostav.data.MemberRole
import ru.sostav.data.Session
import ru.sostav.logic.Concert

object WidgetCache {
    @Volatile var signedIn: Boolean = true
    @Volatile var concerts: List<Concert> = emptyList()
    @Volatile var groupId: String? = null
    @Volatile var uid: String? = null
    @Volatile var isAdmin: Boolean = false
    @Volatile var holdPreview: Boolean = false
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
        if (WidgetCache.holdPreview) return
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
            if (WidgetCache.holdPreview) return@collectLatest
            when (session) {
                Session.Loading -> Unit
                Session.SignedOut -> {
                    WidgetCache.signedIn = false
                    WidgetCache.concerts = emptyList()
                    WidgetCache.groupId = null
                    WidgetCache.uid = null
                    WidgetCache.isAdmin = false
                    refreshPlaced(context)
                }
                is Session.Failed -> Unit
                is Session.Ready -> {
                    WidgetCache.signedIn = true
                    WidgetCache.uid = session.profile.uid
                    val groupId = session.profile.groupId
                    WidgetCache.groupId = groupId
                    if (groupId.isNullOrBlank()) {
                        WidgetCache.concerts = emptyList()
                        WidgetCache.isAdmin = false
                        refreshPlaced(context)
                    } else {
                        coroutineScope {
                            launch {
                                Graph.groups.observeMembers(groupId).collect { members ->
                                    WidgetCache.isAdmin = members.any {
                                        it.uid == session.profile.uid && it.role == MemberRole.ADMIN
                                    }
                                }
                            }
                            launch {
                                Graph.schedule.concerts(groupId).collect { list ->
                                    WidgetCache.concerts = list
                                    refreshPlaced(context)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private suspend fun refreshPlaced(context: Context) {
        CalendarWidget().updateAll(context)
        AgendaWidget().updateAll(context)
    }
}
