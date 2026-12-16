package re.pinok.ui.components

// #EMOJI-STICKER-ALL-COMMENTS: извлечено из ChatDetailScreen.kt в shared-компонент.
// EmojiStickerPanel + EMOJI_LIST + EmojiStickerTabChip + StickerAnimationCache.
// internal — видны внутри модуля app (все экраны комментариев).
// AnimatedStickerView уже living в этом же package (ui/components/AnimatedStickerView.kt).

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage

/**
 * Fix #233 (sticker-enrich): Глобальный кеш animation_url по stickerId.
 *
 * VK message attachments (messages.getHistory / LongPoll) часто НЕ возвращают
 * поле animation_url для стикеров — только images / images_with_background.
 * Из-за этого стикеры в чате рендерятся как СТАТИЧНЫЕ даже если пак анимированный.
 *
 * Когда пользователь открывает стикер-панель (loadStickers → store.getStickerPacks),
 * мы заполняем этот кеш: stickerId → animationUrl. Затем в MessageBubble при
 * рендере стикера из сообщения, если у attachment нет animationUrl, смотрим в кеш.
 * Если находим — используем animatedDisplayUrl (Coil проиграет анимацию).
 */
object StickerAnimationCache {
    // Fix #234: @Volatile неприменим к val. Ссылка на карту не меняется —
    // меняется только содержимое, поэтому используем ConcurrentHashMap
    // для потокобезопасного чтения из композиции и записи из populate().
    private val cache: MutableMap<Int, String> = java.util.concurrent.ConcurrentHashMap()

    fun populate(packs: List<re.pinok.data.model.StickerPack>) {
        for (pack in packs) {
            for (sticker in pack.stickers ?: emptyList()) {
                // #ANIM-STICKER: prefer Lottie URL from animations[] (VK кладёт
                // Lottie-URL туда, animation_url при этом null/GIF/WebP). Fallback
                // на animation_url (GIF/WebP) — Coil проиграет, AnimatedStickerView
                // не нужен. Lottie (.tgs/.json) тоже кешируем — AnimatedStickerView
                // рендерит его через lottie-compose.
                val lottieUrl = sticker.lottieAnimationUrl
                val animUrl = sticker.animationUrl
                val cached = when {
                    lottieUrl != null -> lottieUrl
                    animUrl != null -> animUrl
                    else -> continue
                }
                cache[sticker.stickerId] = cached
            }
        }
    }

    fun get(stickerId: Int): String? = cache[stickerId]
}

/**
 * Fix #201: Список эмодзи — вынесен на top-level чтобы не пересоздавать
 * listOf при каждой рекомпозиции EmojiStickerPanel.
 */
internal val EMOJI_LIST: List<String> = listOf(
    "😀","😃","😄","😁","😆","😅","😂","🤣","😊","😇",
    "🙂","🙃","😉","😌","😍","🥰","😘","😗","😙","😚",
    "😋","😛","😝","😜","🤪","🤨","🧐","🤓","😎","🥸",
    "🤩","🥳","😏","😒","😞","😔","😟","😕","🙁","☹️",
    "😣","😖","😫","😩","🥺","😢","😭","😤","😠","😡",
    "🤬","🤯","😳","🥵","🥶","😱","😨","😰","😥","😓",
    "🤗","🤔","🤭","🤫","🤥","😶","😐","😑","😬","🙄",
    "😯","😦","😧","😮","😲","🥱","😴","🤤","😪","😵",
    "🤐","🥴","🤢","🤮","🤧","😷","🤒","🤕","🤑","🤠",
    "👿","👹","👺","🤡","💩","👻","💀","☠️","👽","👾",
    "🤖","🎃","😺","😸","😹","😻","😼","😽","🙀","😿",
    "😾","❤️","🧡","💛","💚","💙","💜","🤎","🖤","🤍",
    "❣️","💕","💞","💓","💗","💖","💘","💝","💟","💔",
    "👍","👎","👏","🙌","🤝","🙏","✌️","🤞","🤟","🤘",
    "👌","🤌","🤏","👈","👉","👆","👇","☝️","✋","🤚",
    "🖐️","🖖","👋","🤙","💪","🦾","🖕","✍️","👏","🤳",
    "🎉","🎊","🎈","🎂","🎁","🎀","🎄","🎃","🎆","🎇",
    "🧨","🎉","🎊","🎋","🎍","🎎","🎏","🎐","🎑","🧧",
    "🌟","⭐","✨","⚡","🔥","💥","💫","☀️","🌙","⛅",
    "☁️","🌧️","⛈️","🌨️","🌩️","🌪️","🌫️","🌈","☔","❄️",
    "☕","🍵","🍶","🍾","🍷","🍸","🍹","🍺","🍻","🥂",
)

/**
 * Fix #201: Единая панель эмодзи + стикеров с двумя вкладками (чипами).
 * Заменяет отдельные EmojiPickerPanel и StickerPickerPanel.
 *
 * Структура:
 * - Шапка: 2 чипа-таба (😀 Смайлы / 😐 Стикеры) слева + «Закрыть» справа
 * - Тело:
 *   - tab=0 → сетка эмодзи (8 колонок)
 *   - tab=1 → pack-tabs (горизонтальный скролл) + сетка стикеров (5 колонок)
 *
 * Высота фиксированная 280dp + navigationBarsPadding (вместо клавиатуры).
 * Чипы — кастомные (не TabRow), компактнее, как просил пользователь.
 *
 * #EMOJI-STICKER-ALL-COMMENTS: теперь internal — используется всеми экранами
 * комментариев (PostDetail, VideoPlayer, Clips, Feed, BoardTopic, AdminComments),
 * не только ChatDetailScreen.
 */
@Composable
internal fun EmojiStickerPanel(
    tab: Int,
    onTabChange: (Int) -> Unit,
    emojis: List<String>,
    emojiOnClick: (String) -> Unit,
    stickerPacks: List<re.pinok.data.model.StickerPack>,
    stickerLoading: Boolean,
    selectedStickerPack: Int,
    onSelectStickerPack: (Int) -> Unit,
    onStickerClick: (Int) -> Unit,
    onDismiss: () -> Unit,
    onStickerDisplayed: (Int, String?) -> Unit = { _, _ -> },
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(280.dp),
        tonalElevation = 3.dp,
    ) {
        Column {
            // Шапка: чипы-табы слева + «Закрыть» справа.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EmojiStickerTabChip(
                    label = "Смайлы",
                    emoji = "😀",
                    selected = tab == 0,
                    onClick = { onTabChange(0) },
                )
                Spacer(Modifier.width(6.dp))
                EmojiStickerTabChip(
                    label = "Стикеры",
                    emoji = "😐",
                    selected = tab == 1,
                    onClick = { onTabChange(1) },
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text("Закрыть") }
            }

            when (tab) {
                0 -> {
                    // Сетка эмодзи (8 колонок).
                    LazyVerticalGrid(
                        columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(8),
                        modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
                    ) {
                        gridItems(emojis) { emoji ->
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .clickable { emojiOnClick(emoji) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(emoji, fontSize = 20.sp)
                            }
                        }
                    }
                }
                1 -> {
                    // Стикеры: pack-tabs (горизонтальный скролл) + сетка.
                    val currentStickers = stickerPacks.getOrNull(selectedStickerPack)?.stickers ?: emptyList()
                    if (stickerPacks.size > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            stickerPacks.forEachIndexed { idx, pack ->
                                val iconUrl = pack.icon?.url
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            if (idx == selectedStickerPack)
                                                MaterialTheme.colorScheme.primaryContainer
                                            else Color.Transparent
                                        )
                                        .clickable { onSelectStickerPack(idx) }
                                        .padding(4.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (iconUrl != null) {
                                        AsyncImage(model = iconUrl, contentDescription = pack.title,
                                            modifier = Modifier.size(24.dp))
                                    } else {
                                        Text(text = pack.title.take(1),
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    if (stickerLoading) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                        }
                    } else if (currentStickers.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("Нет стикеров",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                            columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(5),
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            gridItems(currentStickers, key = { it.stickerId }) { sticker ->
                                val url = sticker.displayUrl
                                // #STICKER-LOTTIE: animatedDisplayUrl теперь НЕ skip'ит
                                // Lottie → renderUrl может быть .tgs/.json. Для Lottie
                                // Coil не годится (не декодирует) → ниже ветка на
                                // AnimatedStickerView (lottie-compose). Для GIF/WebP —
                                // Coil с GifDecoder/AnimatedWebPDecoder (как раньше).
                                // Fix #221/#225: предзагрузка стикера в офлайн-кеш при отображении.
                                // Кешируем sendImageUrl (прозрачный PNG, без фона) — именно он
                                // используется при отправке как картинка. displayUrl (с фоном)
                                // используется только для отображения в пикере через AsyncImage.
                                // Срабатывает один раз на каждый стикер (LaunchedEffect keyed by stickerId).
                                val preloadUrl = sticker.sendImageUrl ?: url
                                LaunchedEffect(sticker.stickerId, preloadUrl) {
                                    onStickerDisplayed(sticker.stickerId, preloadUrl)
                                }
                                val renderUrl = sticker.animatedDisplayUrl ?: url
                                if (renderUrl != null) {
                                    // Fix #221: визуальная индикация состояния стикера.
                                    //   active=true, purchased=true → обычный стикер
                                    //   active=false (деактивирован VK) → alpha 0.55 + badge 📷
                                    //     (будет отправлен как картинка)
                                    //   purchased=false (не куплен) → alpha 0.4 + badge 🔒
                                    //     (нельзя отправить, только посмотреть)
                                    val currentPack = stickerPacks.getOrNull(selectedStickerPack)
                                    val isActive = currentPack?.active != false
                                    val isPurchased = currentPack?.purchased != false
                                    val dimAlpha = when {
                                        !isPurchased -> 0.4f
                                        !isActive -> 0.55f
                                        else -> 1f
                                    }
                                    Box(
                                        modifier = Modifier
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { onStickerClick(sticker.stickerId) }
                                            .padding(4.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        // #STICKER-LOTTIE: TGS/.json — AnimatedStickerView
                                        // (lottie-compose). Размер 56 — совпадает с AsyncImage
                                        // (PNG/GIF/WebP) → визуальная консистентность в пикере.
                                        // dimAlpha применяется к AnimatedStickerView через
                                        // graphicsLayer — как и к AsyncImage (для !isActive /
                                        // !isPurchased затемнения).
                                        // Smart-cast fix: sticker.animationUrl — public property из
                                        // :core/data, захватываем в локальный val (иначе компилятор
                                        // не смарт-кастит к non-null для url = sticker.animationUrl).
                                        // #ANIM-STICKER: prefer lottieAnimationUrl (из animations[])
                                        // — VK кладёт Lottie-URL туда, animation_url при этом null.
                                        val sLottieUrl = sticker.lottieAnimationUrl ?: sticker.animationUrl
                                        if (sticker.isLottie && sLottieUrl != null) {
                                            re.pinok.ui.components.AnimatedStickerView(
                                                url = sLottieUrl,
                                                sizeDp = 56,
                                                modifier = Modifier.graphicsLayer(alpha = dimAlpha),
                                            )
                                        } else {
                                            AsyncImage(
                                                model = renderUrl,
                                                contentDescription = null,
                                                modifier = Modifier
                                                    .size(56.dp)
                                                    .graphicsLayer(alpha = dimAlpha),
                                            )
                                        }
                                        // Fix #229: бейдж ▶ для анимированных стикеров
                                        // (видно, что стикер заиграет при отправке/в чате).
                                        // Fix #233 (sticker-badge): ранее Text("▶", fontSize=8.sp) —
                                        // 8.sp ≈ 17px на телефоне, почти невидно. Теперь Icon(PlayArrow)
                                        // 14.dp в цветном круге — чётко виден.
                                        // #STICKER-LOTTIE: isAnimated теперь включает Lottie
                                        // (animatedDisplayUrl не skip'ит .tgs/.json) → ▶ виден
                                        // и для TGS-стикеров, не только для GIF/WebP.
                                        if (sticker.isAnimated && isActive && isPurchased) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .background(
                                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                                                        shape = RoundedCornerShape(50),
                                                    )
                                                    .padding(2.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.PlayArrow,
                                                    contentDescription = "Анимированный стикер",
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(12.dp),
                                                )
                                            }
                                        }
                                        // Badge: 📷 (отправится как картинка) или 🔒 (платный).
                                        if (!isActive || !isPurchased) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .background(
                                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                                        shape = RoundedCornerShape(4.dp),
                                                    )
                                                    .padding(horizontal = 3.dp, vertical = 1.dp),
                                            ) {
                                                Text(
                                                    text = if (!isPurchased) "🔒" else "📷",
                                                    fontSize = 9.sp,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Fix #201: кастомный чип-таб для переключения между Смайлами и Стикерами.
 * Не TabRow — компактнее (одна строка, маленькая высота), как просил юзер.
 * Selected → primaryContainer/onPrimaryContainer, иначе surfaceVariant.
 */
@Composable
internal fun EmojiStickerTabChip(
    label: String,
    emoji: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(emoji, fontSize = 16.sp)
            Spacer(Modifier.width(4.dp))
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}
