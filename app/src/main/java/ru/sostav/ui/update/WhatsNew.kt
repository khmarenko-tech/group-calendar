package ru.sostav.ui.update

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ru.sostav.BuildConfig
import ru.sostav.update.isNewerVersion

private const val prefsName = "sostav-notes"
private const val seenKey = "seen_version"

private data class ReleaseNote(val version: String, val items: List<String>)

private val releaseNotes = listOf(
    ReleaseNote(
        "1.0.20",
        listOf(
            "Виджет месяца на рабочий стол: выходные красным, события и праздники в клетках.",
            "Нажатие на дату открывает события этого дня. Можно выбрать событие или добавить новое.",
            "Выбранное событие открывается в обычном окне, там его можно править.",
            "Ёлка и подарки внизу убраны. Снег и сосульки остаются.",
        ),
    ),
    ReleaseNote(
        "1.0.21",
        listOf(
            "Виджет показывает месяц целиком, сеткой по дням.",
            "День, список событий и правка открываются в самом виджете.",
            "Новая иконка: лист календаря на синем фоне.",
        ),
    ),
    ReleaseNote(
        "1.0.22",
        listOf(
            "Сетка месяца заполняет всю высоту виджета.",
            "Названия событий остаются в своей клетке и больше не обрезаются.",
        ),
    ),
    ReleaseNote(
        "1.0.23",
        listOf(
            "В виджете светлая сетка, цифры крупнее и жирные.",
            "Числа соседнего месяца серые.",
            "Стрелки месяца — круглые кнопки.",
        ),
    ),
    ReleaseNote(
        "1.0.24",
        listOf(
            "Второй виджет: список ближайших событий. Нажатие открывает событие.",
            "У события можно указать время начала и конца.",
            "В виджете месяца подписи событий крупнее и переносятся по словам.",
        ),
    ),
    ReleaseNote(
        "1.0.25",
        listOf(
            "В виджете месяц написан целиком: Декабрь, а не ДЕК.",
        ),
    ),
    ReleaseNote(
        "1.0.26",
        listOf(
            "В виджете записи других календарей серые, как в приложении.",
        ),
    ),
)

@Composable
fun WhatsNew(): Boolean {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<List<ReleaseNote>?>(null) }
    LaunchedEffect(Unit) {
        pending = pendingNotes(context)
    }
    val notes = pending ?: return true
    if (notes.isEmpty()) return false
    AlertDialog(
        onDismissRequest = {
            rememberVersion(context)
            pending = emptyList()
        },
        title = {
            Text(if (notes.size == 1) "Что нового в ${notes.first().version}" else "Что нового")
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                notes.forEach { note ->
                    if (notes.size > 1) {
                        Text(
                            "Версия ${note.version}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    note.items.forEach { item ->
                        Text("• $item", style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                rememberVersion(context)
                pending = emptyList()
            }) { Text("Понятно") }
        },
    )
    return true
}

private fun pendingNotes(context: Context): List<ReleaseNote> {
    val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    val seen = prefs.getString(seenKey, null)
    val current = BuildConfig.VERSION_NAME
    if (seen == current) return emptyList()
    if (seen == null && !wasUpdated(context)) {
        rememberVersion(context)
        return emptyList()
    }
    val notes = if (seen == null) {
        releaseNotes.filter { it.version == current }
    } else {
        releaseNotes.filter { isNewerVersion(it.version, seen) && !isNewerVersion(it.version, current) }
    }
    if (notes.isEmpty()) rememberVersion(context)
    return notes
}

private fun rememberVersion(context: Context) {
    context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        .edit()
        .putString(seenKey, BuildConfig.VERSION_NAME)
        .apply()
}

private fun wasUpdated(context: Context): Boolean {
    val info = packageInfo(context)
    return info.lastUpdateTime > info.firstInstallTime
}

private fun packageInfo(context: Context) = if (Build.VERSION.SDK_INT >= 33) {
    context.packageManager.getPackageInfo(
        context.packageName,
        PackageManager.PackageInfoFlags.of(0),
    )
} else {
    @Suppress("DEPRECATION")
    context.packageManager.getPackageInfo(context.packageName, 0)
}
