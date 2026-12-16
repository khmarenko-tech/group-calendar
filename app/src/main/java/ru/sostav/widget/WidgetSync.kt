package ru.sostav.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import ru.sostav.BuildConfig
import ru.sostav.data.Graph
import ru.sostav.data.MemberRole
import ru.sostav.data.Session
import ru.sostav.logic.Absence
import ru.sostav.logic.Concert

data class OtherCalendar(
    val name: String,
    val concerts: List<Concert> = emptyList(),
    val absences: List<Absence> = emptyList(),
    val names: Map<String, String> = emptyMap(),
)

object WidgetCache {
    @Volatile var signedIn: Boolean = true
    @Volatile var concerts: List<Concert> = emptyList()
    @Volatile var others: List<OtherCalendar> = emptyList()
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
                    WidgetCache.others = emptyList()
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
                        WidgetCache.others = emptyList()
                        WidgetCache.isAdmin = false
                        refreshPlaced(context)
                    } else {
                        val otherIds = session.profile.calendarIds().filter { it != groupId }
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
                            launch { watchOthers(context, otherIds) }
                        }
                    }
                }
            }
        }
    }

    private suspend fun watchOthers(context: Context, ids: List<String>) {
        if (ids.isEmpty()) {
            WidgetCache.others = emptyList()
            refreshPlaced(context)
            return
        }
        coroutineScope {
            val concerts = ids.associateWith { emptyList<Concert>() }.toMutableMap()
            val absences = ids.associateWith { emptyList<Absence>() }.toMutableMap()
            val names = ids.associateWith { emptyMap<String, String>() }.toMutableMap()
            val titles = ids.associateWith { "Календарь" }.toMutableMap()
            fun snapshot() = ids.map { id ->
                OtherCalendar(
                    name = titles[id] ?: "Календарь",
                    concerts = concerts[id].orEmpty(),
                    absences = absences[id].orEmpty(),
                    names = names[id].orEmpty(),
                )
            }
            ids.forEach { id ->
                launch {
                    Graph.groups.observeGroup(id).catch { }.collect { info ->
                        titles[id] = info?.name?.ifBlank { null } ?: "Календарь"
                        WidgetCache.others = snapshot()
                        refreshPlaced(context)
                    }
                }
                launch {
                    Graph.schedule.concerts(id).catch { }.collect { list ->
                        concerts[id] = list
                        WidgetCache.others = snapshot()
                        refreshPlaced(context)
                    }
                }
                launch {
                    Graph.schedule.absences(id).catch { }.collect { list ->
                        absences[id] = list
                        WidgetCache.others = snapshot()
                        refreshPlaced(context)
                    }
                }
                launch {
                    Graph.groups.observeMembers(id).catch { }.collect { members ->
                        names[id] = members.associate { it.uid to it.displayName }
                        WidgetCache.others = snapshot()
                        refreshPlaced(context)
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
