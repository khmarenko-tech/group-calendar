package ru.sostav.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import com.google.firebase.firestore.FirebaseFirestoreException
import ru.sostav.data.Graph
import ru.sostav.data.GroupInfo
import ru.sostav.data.Member
import ru.sostav.data.MemberRole
import ru.sostav.data.Notice
import ru.sostav.data.userMessage
import ru.sostav.logic.Absence
import ru.sostav.logic.Availability
import ru.sostav.logic.Concert
import ru.sostav.logic.Rsvp
import ru.sostav.logic.SeriesCut
import ru.sostav.logic.allDayParts
import ru.sostav.logic.exactDay
import java.time.LocalDate

data class NearbyCalendar(
    val id: String,
    val name: String,
    val concerts: List<Concert> = emptyList(),
    val absences: List<Absence> = emptyList(),
    val members: List<Member> = emptyList(),
)

class GroupDataViewModel : ViewModel() {
    var group by mutableStateOf<GroupInfo?>(null)
        private set
    var members by mutableStateOf<List<Member>>(emptyList())
        private set
    var absences by mutableStateOf<List<Absence>>(emptyList())
        private set
    var concerts by mutableStateOf<List<Concert>>(emptyList())
        private set
    var notices by mutableStateOf<List<Notice>>(emptyList())
        private set
    var error by mutableStateOf<String?>(null)
    var uid by mutableStateOf("")
        private set
    var myName by mutableStateOf("")
    var groupId by mutableStateOf("")
        private set
    var calendars by mutableStateOf<List<GroupInfo>>(emptyList())
        private set
    var nearby by mutableStateOf<List<NearbyCalendar>>(emptyList())
        private set

    fun otherCalendars(): List<NearbyCalendar> = nearby.filter { it.id != groupId && it.id.isNotBlank() }
    val me: Member? get() = members.find { it.uid == uid }
    val isAdmin: Boolean get() = me?.role == MemberRole.ADMIN
    val unread: Int get() = notices.count { !it.read }

    private var startedKey: String? = null
    private var job: Job? = null
    private var calendarJob: Job? = null
    private var calendarKey: String? = null

    fun start(groupId: String, userId: String, name: String) {
        this.groupId = groupId
        uid = userId
        myName = name
        val key = "$groupId:$userId"
        if (startedKey == key && job?.isActive == true) return
        stop()
        startedKey = key
        job = viewModelScope.launch {
            launch {
                Graph.groups.observeGroup(groupId).catch { noteAccess(it, userId) }.collect { group = it }
            }
            launch {
                Graph.groups.observeMembers(groupId).catch { noteAccess(it, userId) }.collect { members = it }
            }
            launch {
                Graph.schedule.absences(groupId).catch { noteAccess(it, userId) }.collect { absences = it }
            }
            launch {
                Graph.schedule.concerts(groupId).catch { noteAccess(it, userId) }.collect { concerts = it }
            }
            launch {
                Graph.schedule.notices(userId).catch { error = it.userMessage() }.collect { notices = it }
            }
        }
    }

    private fun noteAccess(error: Throwable, userId: String) {
        this.error = error.userMessage()
        val denied = error is FirebaseFirestoreException &&
            error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
        if (denied) {
            viewModelScope.launch { runCatching { Graph.groups.ensureMembership(userId) } }
        }
    }

    fun watchCalendars(ids: List<String>) {
        val key = ids.joinToString(",")
        if (calendarKey == key && calendarJob?.isActive == true) return
        calendarJob?.cancel()
        calendarKey = key
        if (ids.isEmpty()) {
            calendars = emptyList()
            nearby = emptyList()
            return
        }
        calendarJob = viewModelScope.launch {
            val names = ids.associateWith { id ->
                calendars.find { it.id == id }?.name?.ifBlank { null } ?: "Календарь"
            }.toMutableMap()
            val concerts = ids.associateWith { emptyList<Concert>() }.toMutableMap()
            val absences = ids.associateWith { emptyList<Absence>() }.toMutableMap()
            val people = ids.associateWith { emptyList<Member>() }.toMutableMap()
            fun publish() {
                calendars = ids.map { id -> GroupInfo(id, names[id] ?: "Календарь", "") }
                nearby = ids.map { id ->
                    NearbyCalendar(
                        id = id,
                        name = names[id] ?: "Календарь",
                        concerts = concerts[id].orEmpty(),
                        absences = absences[id].orEmpty(),
                        members = people[id].orEmpty(),
                    )
                }
            }
            publish()
            ids.forEach { id ->
                launch {
                    Graph.groups.observeGroup(id).catch { }.collect { info ->
                        names[id] = info?.name?.ifBlank { null } ?: "Календарь"
                        publish()
                    }
                }
                launch {
                    Graph.schedule.concerts(id).catch { }.collect { concerts[id] = it; publish() }
                }
                launch {
                    Graph.schedule.absences(id).catch { }.collect { absences[id] = it; publish() }
                }
                launch {
                    Graph.groups.observeMembers(id).catch { }.collect { people[id] = it; publish() }
                }
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        startedKey = null
    }

    fun saveQuick(date: LocalDate, status: Availability, note: String = "") {
        viewModelScope.launch {
            runCatching {
                val existing = exactDay(absences, uid, date)
                val draft = Absence(
                    id = existing?.id.orEmpty(),
                    uid = uid,
                    start = date,
                    end = date,
                    parts = allDayParts(),
                    status = status,
                    note = note.ifBlank { existing?.note.orEmpty() },
                )
                val id = Graph.schedule.saveAbsence(groupId, draft)
                val saved = draft.copy(id = id)
                val next = absences.filterNot { it.id == existing?.id } + saved
                Graph.schedule.notifyMark(
                    groupId, uid, myName, members.map { it.uid }, saved, "mark_$id",
                )
                Graph.schedule.syncConflicts(
                    groupId, uid, myName, members.map { it.uid }, concerts, next, date, date,
                )
            }.onFailure { error = it.userMessage() }
        }
    }

    fun saveAbsence(previous: Absence?, draft: Absence) {
        if (draft.uid != uid) return
        viewModelScope.launch {
            runCatching {
                val id = Graph.schedule.saveAbsence(groupId, draft)
                val saved = draft.copy(id = id)
                val next = absences.filterNot { it.id == draft.id || it.id == previous?.id } + saved
                if (previous != null && previous.id != id) {
                    Graph.schedule.notifyMark(
                        groupId, uid, myName, members.map { it.uid }, null, "mark_${previous.id}",
                    )
                }
                Graph.schedule.notifyMark(
                    groupId, uid, myName, members.map { it.uid }, saved, "mark_$id",
                )
                val start = kotlin.comparisons.minOf(draft.start, previous?.start ?: draft.start)
                val end = kotlin.comparisons.maxOf(draft.end, previous?.end ?: draft.end)
                Graph.schedule.syncConflicts(
                    groupId, uid, myName, members.map { it.uid }, concerts, next, start, end,
                )
            }.onFailure { error = it.userMessage() }
        }
    }

    fun deleteAbsence(absence: Absence) {
        viewModelScope.launch {
            runCatching {
                Graph.schedule.deleteAbsence(groupId, absence.id)
                val next = absences.filterNot { it.id == absence.id }
                Graph.schedule.notifyMark(
                    groupId, uid, myName, members.map { it.uid }, null, "mark_${absence.id}",
                )
                Graph.schedule.syncConflicts(
                    groupId, uid, myName, members.map { it.uid }, concerts, next, absence.start, absence.end,
                )
            }.onFailure { error = it.userMessage() }
        }
    }

    suspend fun saveConcert(draft: Concert): String {
        val id = Graph.schedule.saveConcert(groupId, draft)
        Graph.schedule.notifyNewConcert(
            groupId,
            draft.copy(id = id),
            uid,
            myName,
            members.map { it.uid },
        )
        return id
    }

    suspend fun importConcerts(drafts: List<Concert>): Int {
        var added = 0
        drafts.forEach { draft ->
            Graph.schedule.saveConcert(groupId, draft)
            added += 1
        }
        Graph.schedule.notifyImportedConcerts(groupId, uid, myName, members.map { it.uid }, added)
        return added
    }

    fun deleteConcert(concertId: String) {
        viewModelScope.launch {
            runCatching { Graph.schedule.deleteConcert(groupId, concertId) }
                .onFailure { error = it.userMessage() }
        }
    }

    fun deleteConcertPart(concert: Concert, day: LocalDate, cut: SeriesCut) {
        viewModelScope.launch {
            runCatching {
                val next = concert.afterCut(day, cut)
                if (next == null) Graph.schedule.deleteConcert(groupId, concert.id)
                else Graph.schedule.saveConcert(groupId, next)
            }.onFailure { error = it.userMessage() }
        }
    }

    fun setRsvp(concertId: String, status: Rsvp) {
        viewModelScope.launch {
            runCatching { Graph.schedule.setRsvp(groupId, concertId, uid, status) }
                .onFailure { error = it.userMessage() }
        }
    }

    fun markRead(noticeId: String) {
        viewModelScope.launch {
            runCatching { Graph.schedule.markRead(uid, noticeId) }
        }
    }

    fun markAllRead() {
        viewModelScope.launch {
            runCatching { Graph.schedule.markAllRead(uid, notices) }
                .onFailure { error = it.userMessage() }
        }
    }
}
