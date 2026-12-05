package re.pinok.ui.screens.offline

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import re.pinok.media.DownloadEntry
import re.pinok.media.DownloadEntryStatus
import re.pinok.media.DownloadManagerFacade

/**
 * #DM-FACADE (2026-12-04): «Диспетчер загрузок» — единый список активных,
 * приостановленных и ошибочных загрузок всех типов медиа (аудио, видео,
 * истории, клипы) через фасад [DownloadManagerFacade].
 *
 * Без ViewModel: состояние читается напрямую коллекцией StateFlow
 * [DownloadManagerFacade.entries] (collectAsState). Каждая строка =
 * название + статус-текст + LinearProgressIndicator + действия:
 *   - Пауза / Продолжить (toggle по статусу, т.к. фасад хранит PAUSED);
 *   - Удалить (всегда);
 *   - Повторить (только для FAILED).
 *
 * Пустое состояние: «Нет активных загрузок».
 *
 * Открывается из фикс. хвоста боковой панели (рядом с «Офлайн»), свой
 * TopAppBar + back button (hasOwnTopBar в SovaNavHost).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadManagerScreen(
    onBack: () -> Unit,
) {
    // Фасад — единый источник списка загрузок. Коллекция StateFlow ловит
    // перерисовку при любом изменении прогресса/статуса (пауза/ошибка/удаление).
    val entries by DownloadManagerFacade.entries.collectAsState()

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Диспетчер загрузок") },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                }
            },
            modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars),
        )

        if (entries.isEmpty()) {
            // Пустое состояние — никаких активных загрузок.
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Outlined.Download,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Нет активных загрузок",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    vertical = 8.dp,
                    horizontal = 12.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(entries, key = { it.id }) { entry ->
                    DownloadEntryRow(entry = entry)
                }
            }
        }
    }
}

/**
 * Одна строка загрузки: название, статус-текст, прогресс-бар и кнопки действий.
 */
@Composable
private fun DownloadEntryRow(
    entry: DownloadEntry,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = entry.title.ifBlank { "Загрузка" },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = statusText(entry),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            val p = entry.progress.coerceIn(0, 100)
            when (entry.status) {
                DownloadEntryStatus.DOWNLOADING -> {
                    if (p > 0) {
                        LinearProgressIndicator(
                            progress = { p / 100f },
                            modifier = Modifier.fillMaxWidth().height(4.dp),
                        )
                    } else {
                        // Прогресс недоступен/только начался — индетерминантный бар.
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(4.dp),
                        )
                    }
                }

                DownloadEntryStatus.PAUSED,
                DownloadEntryStatus.QUEUED,
                DownloadEntryStatus.FAILED,
                DownloadEntryStatus.COMPLETED,
                DownloadEntryStatus.REMOVING,
                -> Unit
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // Пауза/Продолжить — toggle по статусу (у фасада есть PAUSED).
                when (entry.status) {
                    DownloadEntryStatus.DOWNLOADING -> {
                        ActionIcon(
                            icon = Icons.Filled.Pause,
                            label = "Пауза",
                            onClick = { DownloadManagerFacade.pause(entry) },
                        )
                    }

                    DownloadEntryStatus.PAUSED,
                    DownloadEntryStatus.QUEUED,
                    -> {
                        ActionIcon(
                            icon = Icons.Filled.PlayArrow,
                            label = "Продолжить",
                            onClick = { DownloadManagerFacade.resume(entry) },
                        )
                    }

                    DownloadEntryStatus.FAILED,
                    DownloadEntryStatus.COMPLETED,
                    DownloadEntryStatus.REMOVING,
                    -> Unit
                }
                // Повторить — только для FAILED.
                if (entry.status == DownloadEntryStatus.FAILED) {
                    ActionIcon(
                        icon = Icons.Filled.Refresh,
                        label = "Повторить",
                        onClick = { DownloadManagerFacade.retry(entry) },
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                // Удалить — всегда доступно.
                ActionIcon(
                    icon = Icons.Filled.Delete,
                    label = "Удалить",
                    onClick = { DownloadManagerFacade.remove(entry) },
                )
            }
        }
    }
}

/** Компактная иконка-действие строки. */
@Composable
private fun ActionIcon(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 8.dp),
    ) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(18.dp))
    }
}

/** Статус-текст строки: «X%», «Пауза», «Ошибка», «В очереди», «Готово». */
private fun statusText(entry: DownloadEntry): String = when (entry.status) {
    DownloadEntryStatus.DOWNLOADING ->
        if (entry.progress >= 0) "${entry.progress.coerceIn(0, 100)}%" else "…"
    DownloadEntryStatus.PAUSED -> "Пауза"
    DownloadEntryStatus.FAILED -> "Ошибка"
    DownloadEntryStatus.QUEUED -> "В очереди"
    DownloadEntryStatus.COMPLETED -> "Готово"
    DownloadEntryStatus.REMOVING -> "Удаление…"
}