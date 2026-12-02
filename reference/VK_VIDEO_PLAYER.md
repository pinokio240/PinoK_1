# VK Video Player — полная архитектура

> Источник: HAR-снапшот `ВИДЕО_ВК.har` (vkvideo.ru, декабрь 2026).
> Видео: `-237159961_456242866`, длительность 16547 сек (4 часа 35 минут).
> Анализ проведён по 356 HTTP-запросам в HAR.

## 1. API домены

| Домен | Назначение |
|---|---|
| `api.vkvideo.ru` | Video API (отдельный от `api.vk.ru`) |
| `api.vk.ru` | Общий VK API (video.getByIds, video.getPlayerConfig, video.getAds) |
| `api.okcdn.ru` | OK (Odnoklassniki) CDN — анонимная сессия для доступа к CDN |
| `ms.vkvideo.ru` | Mediascope — аналитика просмотров |
| `vk6-7.vkuser.net` | Primary CDN (DASH/HLS/MP4 сегменты) |
| `vkvd512.okcdn.ru` | Failover CDN |
| `iv.okcdn.ru` | Video preview thumbnails |
| `vkvideo.ru` | Web-приложение видеоплеера |

## 2. Последовательность API вызовов при воспроизведении

```
1. video.trackPlayerEvents    — трекинг предыдущего видео
2. video.getHashes             — CSRF + video hash
3. video.getExternalVideoHash  — external hash (для embed)
4. auth.anonymLogin (okcdn.ru) — анонимная OK CDN сессия
5. ms.vkvideo.ru/video_mediascope?event_name=start
6. DASH MPD fetch              — манифест (~7.8KB) с vk6-7.vkuser.net
7. video.getStatsToken         — токен для статистики
8. auth.anonymLogin (okcdn.ru) — вторая OK CDN сессия (другое качество)
9. DASH init segment           — WebM initialization (58KB, byte-range 0-471)
10. DASH index range           — segment index (173KB, byte-range 472-58059)
11. DASH video segments        — byte-range segments, ABR ramp-up (144p→1080p)
12. video.viewStarted          — quality=1080, уведомление сервера
13. video.trackPlayerEvents    — playback events (media_provider=DASH_SEP)
14. log.externalLog (okcdn.ru) — OK CDN analytics
15. video.getByIds             — полные данные (files, subtitles, timeline_thumbs)
16. video.getPlayerConfig      — конфиг плеера
17. batch.call                 — ads + metadata в одном запросе
18. users.get                  — аватар для комментариев
19. utils.getReleaseVersionsInfo — проверка обновлений
```

## 3. video.getPlayerConfig — полная конфигурация

```json
{
  "core": {
    "androidPreferredFormat": "dash",
    "iosPreferredFormat": "hls_fmp4",
    "webmCodec": "av1",
    "preferHDR": true,
    "preferMultiStream": true,
    "allowPlayerReuse": true,
    "keepVideoElement": true,
    "autoTrackSelection": {
      "bitrateFactorAtEmptyBuffer": 2.8,
      "bitrateFactorAtFullBuffer": 2.0,
      "trackCooldownDecreaseQuality": 3000,
      "trackCooldownIncreaseQuality": 15000
    }
  },
  "dash": {
    "abrVideoRules": [
      "fits_container_rule", "throughput_rule", "buffer_rule",
      "upper_limit_rule", "lower_limit_rule"
    ],
    "codecsPrioritizeEnabled": true,
    "useDynamicBirtateRule": true,
    "useNewAbr": true,
    "useNewRepresentationSwitch": true,
    "useSmartRepresentationSwitch": true,
    "qualityLimitsOnStall": {
      "stallCountBeforeQualityDecrease": 3,
      "stallDurationNoDataBeforeQualityDecrease": 500,
      "resetQualityRestrictionTimeout": 10000
    },
    "sourceOpenTimeout": 3000,
    "ignoreNetworkErrorsOnLoadInit": true,
    "rejectOnSourceOpenTimeout": true,
    "useAbortMSEFix": true
  },
  "ui": {
    "disablePiPResizeHandling": true,
    "saveRate": true,
    "features": {
      "doubleForwardAvailable": true,
      "chromecastPresentationApi": true,
      "mediaSession": false,
      "endScreen": false,
      "sentry": true,
      "showSlowVideoNotification": true,
      "maxCountShowSlowVideoNotification": 3,
      "timeoutShowSlowVideoNotification": 600000
    }
  },
  "statistics": {
    "apiEnv": "okcdn",
    "useVsid64": true,
    "watchCoverageInterval": 30000
  },
  "meta": [
    "feature.disable_pip_resize_handling",
    "feature.hdr_av1",
    "feature.hls_fmp4",
    "feature.use_smart_buffer",
    "feature.slow_video_notificiation",
    "feature.x2_forward",
    "feature.worker_timer",
    "feature.chromecast_presentation_api"
  ]
}
```

### Ключевые параметры и их влияние

| Параметр | Значение | Влияние |
|---|---|---|
| `androidPreferredFormat` | `"dash"` | DASH предпочтительнее HLS на Android |
| `webmCodec` | `"av1"` | AV1 кодек (лучше компрессия, 277kbps для 144p) |
| `bitrateFactorAtEmptyBuffer` | 2.8 | ABR: при пустом буфере выбирает качество в 2.8× ниже throughput |
| `bitrateFactorAtFullBuffer` | 2.0 | ABR: при полном буфере — 2.0× ниже throughput |
| `stallCountBeforeQualityDecrease` | 3 | После 3 stall → понижение качества |
| `stallDurationNoDataBeforeQualityDecrease` | 500ms | После 500ms без данных → понижение |
| `resetQualityRestrictionTimeout` | 10000ms | Сброс ограничения через 10с |
| `sourceOpenTimeout` | 3000ms | Таймаут открытия MediaSource |
| `disablePiPResizeHandling` | true | **VK НЕ управляет размером PiP** |
| `watchCoverageInterval` | 30000ms | Статистика каждые 30с |
| `preferHDR` | true | HDR предпочтительнее SDR |

## 4. video.getByIds — files структура

### Запрос
```
POST api.vk.ru/method/video.getByIds?v=5.291&client_id=52461373&vk_platform=vkvideo
video_fields=added,episodes,files,image,is_favorite,subtitles,timeline_thumbs,trailer,volume_multiplier
videos=-237159961_456242866
```

### Ответ — files объект

| Ключ | Формат | Описание |
|---|---|---|
| `dash_webm_av1` | DASH MPD | AV1 codec, WebM on-demand (предпочтительный) |
| `dash_webm` | DASH MPD | VP9 codec, WebM on-demand |
| `dash_sep` | DASH MPD | Separate audio/video tracks |
| `dash_ondemand` | DASH MPD | On-demand DASH |
| `dash` | DASH MPD | Generic DASH |
| `hls_fmp4` | HLS m3u8 | Fragmented MP4 (fMP4), iOS preferred |
| `hls` | HLS m3u8 | Classic .ts segments |
| `hls_ondemand` | HLS m3u8 | On-demand (часто raw URL, проблемный) |
| `mp4_1080` | Progressive MP4 | 1920×1080, прямой URL |
| `mp4_720` | Progressive MP4 | 1280×720 |
| `mp4_480` | Progressive MP4 | 854×480 |
| `mp4_360` | Progressive MP4 | 640×360 |
| `mp4_240` | Progressive MP4 | 426×240 |
| `mp4_144` | Progressive MP4 | 256×144 |
| `failover_host` | String | Fallback CDN hostname (напр. `vkvd512.okcdn.ru`) |

### video_fields (запрашиваемые поля)

| Поле | Описание |
|---|---|
| `added` | Дата добавления |
| `episodes` | Эпизоды (для сериалов) |
| `files` | Стриминг URLs |
| `image` | Превью изображения |
| `is_favorite` | В избранном |
| `subtitles` | Субтитры |
| `timeline_thumbs` | Превью таймлайна (для seek preview) |
| `trailer` | Трейлер (для restricted контента) |
| `volume_multiplier` | Множитель громкости |

## 5. DASH MPD структура (4.6h видео)

### MPD атрибуты

```xml
<MPD xmlns="urn:mpeg:DASH:schema:MPD:2011"
     mediaPresentationDuration="PT16547.721S"   <!-- 4 часа 35 минут -->
     minBufferTime="PT12S"                      <!-- 12 сек минимальный буфер -->
     profiles="urn:webm:dash:profile:webm-on-demand:2012"
     type="static">                              <!-- VOD, не live -->
```

### Representations (6 видео + 4 аудио)

| Quality | Resolution | Bitrate | Codec | FPS |
|---|---|---|---|---|
| mobile | 256×144 | 277 kbps | AV1 (`av01.0.00M.08`) | 25 |
| lowest | 426×240 | 491 kbps | AV1 (`av01.0.00M.08`) | 25 |
| low | 640×360 | 759 kbps | AV1 (`av01.0.01M.08`) | 25 |
| sd | 854×480 | 991 kbps | AV1 (`av01.0.04M.08`) | 25 |
| hd | 1280×720 | 1439 kbps | AV1 (`av01.0.05M.08`) | 25 |
| full | 1920×1080 | 2027 kbps | AV1 (`av01.0.08M.08`) | 25 |
| (audio) | — | 34 kbps | — | — |
| (audio) | — | 130 kbps | — | — |
| (audio) | — | 198 kbps | — | — |
| (audio) | — | 1301 kbps | — | — |

### Segment structure

- **Profile**: `webm-on-demand` — byte-range based (единый файл, не отдельные сегменты)
- **SegmentBase**: `indexRange="472-58059" indexRangeExact="true"` + `Initialization range="0-471"`
- **VK extensions**:
  - `urn:vk-video:dash:first-segment-length-bytes` — размер первого сегмента
  - `urn:vk-video:dash:size-bytes` — общий размер файла
  - `quality` attribute — VK naming (mobile/lowest/low/sd/hd/full)
- `bitstreamSwitching="true"` — переключение качества mid-stream

## 6. Segment fetch pattern (ABR ramp-up)

```
Запрос #1-6:   MPD manifest (~7.8KB × 6 = redundancy/failover)
Запрос #7:     Init segment (58KB) — WebM initialization, byte-range 0-471
Запрос #8:     Index range (173KB) — segment index, byte-range 472-58059
Запрос #9-12:  Video segments — ABR ramp-up:
               1.1MB → 1.9MB → 1.1MB → 1.3MB (144p → 240p → 360p → 1080p)
Запрос #13+:   Steady-state segments (~1MB each at 1080p)
```

Всего: 66 запросов, 31.3 MB за ~2 минуты просмотра.

## 7. OK CDN интеграция

VK video platform объединён с OK (Odnoklassniki) CDN:

```
POST api.okcdn.ru/fb.do
  method=auth.anonymLogin
  application_key=CIOPGQJGDIHBABABA
  session_data={"version":3,"device_id":"...","clientType":13}

→ {"uid":"584520805550","session_key":"-a-0fZm7q0L7SHM..."}
```

- `auth.anonymLogin` вызывается ДЛЯ КАЖДОГО качества отдельно
- `session_key` используется для CDN segment запросов
- `log.externalLog` — аналитика OK CDN (collector: `ok.mobile.apps.video`)

## 8. Аналитика воспроизведения

### video.trackPlayerEvents

```json
{
  "ts": 1796238200,
  "video_id": "-237159961_456242866",
  "ov_id": "9875284174938",
  "position": 2.171708,
  "player_type": "inline",
  "media_provider": "DASH_SEP",
  "bandwidth": 37401000,
  "bitrate": 454524,
  "volume": 0,
  "autoplay": false,
  "app_version": "@vkontakte/videoplayer-core@2.1.0"
}
```

### ms.vkvideo.ru/video_mediascope

```
GET ms.vkvideo.ru/video_mediascope
  ?event_name=start|stop
  &video_owner_id=-237159961
  &video_id=456242866
  &user_id=171093180
```

### video.viewStarted

```
POST video.viewStarted
  owner_id=-237159961
  video_id=456242866
  hash=1d70d9f82e785bf55a846f2bfbb0d5be
  quality=1080
```

## 9. PinoK vs VK — сравнение

| Паттерн | VK | PinoK | Статус |
|---|---|---|---|
| Preferred format | DASH | DASH (после #VK-DASH-PREFERRED) | ✅ Fixed |
| AV1 priority | dash_webm_av1 first | dash_webm_av1 first | ✅ Fixed |
| Chunkless preparation | sourceOpenTimeout=3000 | ExoPlayer default | ✅ OK |
| minBufferTime | 12s (из MPD) | 8-40s (LoadControl) | PinoK больше |
| Long content buffer | 12s MPD minBuffer | 90s Wi-Fi / 120s mobile (>30min) | PinoK лучше |
| ABR | 5 rules + dynamic + smart | ExoPlayer AdaptiveTrackSelection | ✅ OK |
| Stall handling | 3 stalls → downgrade | ExoPlayer default | ✅ OK |
| PiP size | Disabled (`disablePiPResizeHandling`) | Slider 40-160% + dropdown | PinoK лучше |
| Retry on IO error | (не видно в HAR) | #PIP-RETRY: 2 retries, 1.5s delay | PinoK лучше |
| Position restore | (не видно в HAR) | PlaybackPositionStore | PinoK лучше |
| AudioAttributes | USAGE_MEDIA + CONTENT_TYPE_MOVIE | То же | ✅ OK |
| HDR | preferHDR=true | Не реализовано | Open |
| Chromecast | chromecastPresentationApi=true | Не реализовано | Open |
| Subtitles | video_fields=subtitles | Не запрашивается | Open |
| Timeline thumbs | video_fields=timeline_thumbs | Не запрашивается | Open |
| OK CDN auth | auth.anonymLogin | Не используется | Open |
| trackPlayerEvents | Отправляется | Не отправляется | Open |
| viewStarted | quality=1080 | Не отправляется | Open |

## 10. Ссылки на код PinoK

| Файл | Назначение |
|---|---|
| `VideoPlayerScreen.kt` | Полноэкранный плеер, ExoPlayer setup, retry logic |
| `VideoPipActivity.kt` | PiP activity, applyPipSize, #PIP-RETRY |
| `VideoPlayerConfig.kt` | LoadControl (Wi-Fi/mobile/long-content) |
| `VideoPlaybackBus.kt` | Фоновое воспроизведение, MediaSession |
| `VideoPlaybackService.kt` | Foreground service для media notification |
| `HlsDownloadSupport.kt` | HLS parser (fMP4 + byte-range + AES-128) |
| `SettingsScreen.kt` | PiP size dropdown + slider |
| `VKApiClient.kt` | video.getByIds, video.get, shortVideoGet |

---

*Документ создан 2026-12-02 на основе HAR-снапшота `ВИДЕО_ВК.har`.
HAR содержит 356 HTTP-запросов, анализ проведён полный (все API вызовы, params, responses,
DASH MPD, segment pattern, OK CDN интеграция, аналитика).*
