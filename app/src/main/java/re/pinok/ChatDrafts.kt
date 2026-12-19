package re.pinok

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.first
import re.pinok.util.AppLog

/**
 * #DRAFTS (2026-12-19): модель черновика диалога — то, что пользователь набрал,
 * но ещё не отправил (текст + фото с устройства + файлы + готовые VK-вложения).
 *
 * Хранение: DataStore (файл «chat_drafts»), карта peerId → [ChatDraft] в виде
 * JSON (Gson). Запись живёт до отправки сообщения или ручного уничтожения;
 * протухшие записи подчищаются при каждом сохранении (см. [ChatDrafts.saveDraft]).
 *
 * По мотивам исследования паттернов: draftMessage у Telegram (черновик
 * восстанавливается при возврате в диалог), DataStore updateData (атомарный
 * read-modify-write), URI-гранты ACTION_OPEN_DOCUMENT/WIA — переживают смерть
 * процесса, но НЕ перезагрузку устройства → при восстановлении URI
 * перепроверяются через checkUriPermission (фильтр на стороне ChatDetailScreen).
 */
data class ChatDraft(
    val text: String = "",
    /** Uri строками — PendingPhoto.uri. */
    val photos: List<String> = emptyList(),
    /** Файлы с устройства (PendingFileAttachment, без id/progress — они сессионные). */
    val files: List<DraftFile> = emptyList(),
    /** Готовые attachment-строки VK (VkAttachPreview.att). */
    val vkAttachments: List<String> = emptyList(),
    val updatedAt: Long = 0L,
)

/**
 * #DRAFTS (2026-12-19): файл, ожидающий отправки — сериализуемая копия полей
 * [re.pinok.ui.screens.im.PendingFileAttachment] без сессионных (id, thumbPath,
 * progress, durationSec — при восстановлении пересоздаются заново).
 */
data class DraftFile(
    val uri: String,
    val displayName: String,
    val sizeBytes: Long,
    /** MIME или "" если не определён (PendingFileAttachment.mime допускает null). */
    val mime: String,
    val isVideo: Boolean,
)

/**
 * #DRAFTS (2026-12-19): хранилище черновиков диалогов. Все записи атомарные
 * через DataStore updateData/edit (read-modify-write карты peerId → draft).
 */
object ChatDrafts {
    private const val TAG = "ChatDrafts"
    private val KEY = stringPreferencesKey("json")
    /** #DRAFTS: максимум черновиков — самые свежие (защита от разрастания). */
    private const val MAX_DRAFTS = 50
    /** #DRAFTS: TTL записи — 30 дней, старше — удаляется при ближайшем сохранении. */
    private const val TTL_MS = 30L * 24 * 60 * 60 * 1000

    /** #DRAFTS: singleton DataStore на весь процесс (delegate обязан быть object/top-level). */
    private val Context.draftsDataStore by preferencesDataStore(name = "chat_drafts")

    private val gson = Gson()
    private val mapType = object : TypeToken<Map<String, ChatDraft>>() {}.type

    private fun contextOrNull(): Context? = SovaApp.getOrNull()?.applicationContext

    private fun parseMap(raw: String?): MutableMap<String, ChatDraft> {
        if (raw.isNullOrBlank()) return mutableMapOf<String, ChatDraft>()
        val parsed: MutableMap<String, ChatDraft>? = runCatching {
            gson.fromJson<MutableMap<String, ChatDraft>>(raw, mapType)
        }.getOrNull()
        return parsed ?: mutableMapOf<String, ChatDraft>().also {
            AppLog.w(TAG, "#DRAFTS: коррупт-JSON черновиков — начинаем с пустой карты")
        }
    }

    /**
     * #DRAFTS (2026-12-19): сохранить черновик пира (атомарно, с PRUNE:
     * удаление записей старше 30 дней, затем оставляем не более [MAX_DRAFTS]
     * самых свежих — включая только что записанную).
     */
    suspend fun saveDraft(peerId: Long, draft: ChatDraft) {
        val ctx = contextOrNull() ?: return
        val stored = draft.copy(updatedAt = System.currentTimeMillis())
        ctx.draftsDataStore.edit { prefs ->
            val map = parseMap(prefs[KEY])
            map[peerId.toString()] = stored
            val cutoff = System.currentTimeMillis() - TTL_MS
            var pruned = map.filterValues { it.updatedAt >= cutoff }
            val dropped = map.size - pruned.size
            if (pruned.size > MAX_DRAFTS) {
                val keep = pruned.entries.sortedByDescending { it.value.updatedAt }
                    .take(MAX_DRAFTS).associate { it.key to it.value }
                pruned = keep
            }
            prefs[KEY] = gson.toJson(pruned)
            if (dropped > 0 || pruned.size >= MAX_DRAFTS) {
                AppLog.d(TAG, "#DRAFTS: prune peer=$peerId total=${pruned.size} droppedTtl=$dropped")
            }
        }
    }

    /** #DRAFTS (2026-12-19): загрузить черновик пира (null — нет записи или битый JSON). */
    suspend fun loadDraft(peerId: Long): ChatDraft? {
        val ctx = contextOrNull() ?: return null
        val raw = ctx.draftsDataStore.data.first()[KEY] ?: return null
        val map = parseMap(raw)
        return map[peerId.toString()]
    }

    /** #DRAFTS (2026-12-19): уничтожить черновик пира (отправка / ручное удаление). */
    suspend fun removeDraft(peerId: Long) {
        val ctx = contextOrNull() ?: return
        ctx.draftsDataStore.edit { prefs ->
            val map = parseMap(prefs[KEY])
            if (map.remove(peerId.toString()) != null) {
                prefs[KEY] = gson.toJson(map)
                AppLog.d(TAG, "#DRAFTS: удалён черновик peer=$peerId")
            }
        }
    }
}
