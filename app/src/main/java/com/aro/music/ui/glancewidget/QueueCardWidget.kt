package com.aro.music.ui.glancewidget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.color.ColorProvider
import androidx.glance.unit.ColorProvider
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import com.aro.music.MainActivity
import com.aro.music.R
import com.aro.music.data.model.PlayerInfo
import com.aro.music.data.model.QueueItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Scrollable cover-art & upcoming-queue home-screen widget:
 * - Outer bezel: 26dp radius with 6dp padding -> inner cover art: 20dp radius (golden rule)
 * - SizeMode.Exact makes the cover art fill the full height above the pinned bottom bar
 *   so "Up next" never peeks out at rest, while sliding up scrolls smoothly into the queue
 * - Pre-loads local AND remote (YouTube/Spotify) queue thumbnails via Coil cache
 * - Clean, balanced bottom bar with solid surface, hairline divider, and inset red progress bar
 * - Native Day/Night resources switch Light ↔ Dark instantaneously with 0ms lag
 */
class QueueCardWidget : GlanceAppWidget() {

    companion object {
        // Golden rule: innerRadius = outerRadius - padding
        private val FRAME_PADDING = 6.dp
        private val INNER_RADIUS = 20.dp
        private val BOTTOM_BAR_HEIGHT = 58.dp
        private const val QUEUE_THUMB_PX = 72

        @Volatile private var cachedMainArtKey: String? = null
        @Volatile private var cachedMainArtBitmap: Bitmap? = null
        private val queueThumbCache = ConcurrentHashMap<String, Bitmap>()
    }

    override val sizeMode = SizeMode.Exact
    override val stateDefinition = PlayerInfoStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val stateStore = getAppWidgetState(context, PlayerInfoStateDefinition, id)
        val initialThumbs = loadQueueThumbnails(context, stateStore.queue)

        provideContent {
            val playerInfo = currentState<PlayerInfo>()
            val queueThumbs = if (playerInfo.queue === stateStore.queue) {
                initialThumbs
            } else {
                buildMap {
                    playerInfo.queue.forEach { item ->
                        val uri = item.albumArtUri ?: return@forEach
                        queueThumbCache[uri]?.takeIf { !it.isRecycled }?.let { put(uri, it) }
                    }
                }
            }
            GlanceTheme {
                QueueCardWidgetContent(
                    playerInfo = playerInfo,
                    context = context,
                    queueThumbs = queueThumbs,
                )
            }
        }
    }

    @Composable
    private fun QueueCardWidgetContent(
        playerInfo: PlayerInfo,
        context: Context,
        queueThumbs: Map<String, Bitmap>,
    ) {
        val size = LocalSize.current
        val isCompact = size.width < 200.dp
        // Fill the exact visible viewport above the pinned bottom bar so queue rows stay cleanly tucked below.
        val coverHeight = (size.height - BOTTOM_BAR_HEIGHT - FRAME_PADDING).coerceAtLeast(130.dp)

        val title = playerInfo.songTitle.ifBlank { context.getString(R.string.app_name) }
        val artist = playerInfo.artistName.ifBlank {
            if (playerInfo.songTitle.isBlank()) context.getString(R.string.widget_tap_to_play) else ""
        }
        val isPlaying = playerInfo.isPlaying

        val mainArtBitmap = resolveMainArtwork(context, playerInfo)

        val surfaceProvider = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFF1C1C1E))
        val titleProvider = ColorProvider(day = Color(0xFF18181B), night = Color(0xFFFFFFFF))
        val subtitleProvider = ColorProvider(day = Color(0xFF71717A), night = Color(0xFFA1A1AA))
        val iconProvider = ColorProvider(day = Color(0xFF18181B), night = Color(0xFFFFFFFF))
        val dividerProvider = ColorProvider(day = Color(0x14000000), night = Color(0x1AFFFFFF))
        val artFallbackProvider = ColorProvider(day = Color(0xFFE4E4E8), night = Color(0xFF27272A))
        val whiteProvider = ColorProvider(Color.White)

        // Concentric matte outer card (26dp outer radius, 6dp bezel inset -> 20dp inner art)
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(ImageProvider(R.drawable.widget_queue_card_bg))
                .cornerRadius(26.dp)
                .padding(start = FRAME_PADDING, end = FRAME_PADDING, top = FRAME_PADDING, bottom = 4.dp),
        ) {
            // Clipped rounded scroll viewport (overflow hidden via cornerRadius)
            // with only a subtle bottom fade into the control bar — no top dark band.
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .defaultWeight()
                    .cornerRadius(INNER_RADIUS),
            ) {
                LazyColumn(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .cornerRadius(INNER_RADIUS),
                ) {
                    // Item 0: clean full-height rounded cover art (tap to Play/Pause)
                    item {
                        Box(
                            modifier = GlanceModifier
                                .fillMaxWidth()
                                .height(coverHeight)
                                .cornerRadius(INNER_RADIUS)
                                .background(artFallbackProvider)
                                .clickable(
                                    actionRunCallback<PlayerControlActionCallback>(
                                        actionParametersOf(PlayerActions.key to PlayerActions.PLAY_PAUSE)
                                    )
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (mainArtBitmap != null) {
                                Image(
                                    provider = ImageProvider(mainArtBitmap),
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    contentScale = ContentScale.Crop,
                                    modifier = GlanceModifier
                                        .fillMaxSize()
                                        .cornerRadius(INNER_RADIUS),
                                )
                            } else {
                                Image(
                                    provider = ImageProvider(R.drawable.ic_music_note_widget_preview),
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(subtitleProvider),
                                    modifier = GlanceModifier.size(44.dp),
                                )
                            }

                            // Centered Play triangle overlay when paused (matches reference card 4)
                            if (!isPlaying) {
                                Box(
                                    modifier = GlanceModifier
                                        .fillMaxSize()
                                        .background(Color(0x40000000))
                                        .cornerRadius(INNER_RADIUS),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Image(
                                        provider = ImageProvider(R.drawable.rounded_play_arrow_filled_24),
                                        contentDescription = "Play",
                                        colorFilter = ColorFilter.tint(whiteProvider),
                                        modifier = GlanceModifier.size(56.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Item 1: subtle header separating cover art from upcoming queue rows
                    item {
                        Column(
                            modifier = GlanceModifier
                                .fillMaxWidth()
                                .padding(start = 8.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
                        ) {
                            Text(
                                text = if (playerInfo.queue.isNotEmpty()) "Up next" else "Queue is empty",
                                maxLines = 1,
                                style = TextStyle(
                                    color = subtitleProvider,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        }
                    }

                    // Items 2..N: upcoming queue rows with real local & remote artwork thumbnails
                    items(playerInfo.queue) { item ->
                        QueueRow(
                            item = item,
                            thumb = item.albumArtUri?.let { queueThumbs[it] },
                            titleProvider = titleProvider,
                            subtitleProvider = subtitleProvider,
                            dividerProvider = dividerProvider,
                            artFallbackProvider = artFallbackProvider,
                        )
                    }
                }

                // Bottom edge fade only so scrolled rows melt cleanly into the bottom bar
                Column(modifier = GlanceModifier.fillMaxSize()) {
                    Spacer(GlanceModifier.defaultWeight())
                    Image(
                        provider = ImageProvider(R.drawable.widget_queue_fade_bottom),
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .height(18.dp),
                    )
                }
            }

            // Compact pinned bottom control bar (progress line removed for extra cover space)
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .height(BOTTOM_BAR_HEIGHT)
                    .background(surfaceProvider)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.Vertical.CenterVertically,
            ) {
                Box(
                    modifier = GlanceModifier
                        .size(36.dp)
                        .background(ImageProvider(R.drawable.widget_queue_ripple))
                        .clickable(
                            actionRunCallback<PlayerControlActionCallback>(
                                actionParametersOf(PlayerActions.key to PlayerActions.PREVIOUS)
                            )
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.rounded_skip_previous_filled_24),
                        contentDescription = context.getString(R.string.previous_track),
                        colorFilter = ColorFilter.tint(iconProvider),
                        modifier = GlanceModifier.size(22.dp),
                    )
                }

                // Tap song title / artist to open Aro
                Column(
                    modifier = GlanceModifier
                        .defaultWeight()
                        .background(ImageProvider(R.drawable.widget_queue_ripple))
                        .clickable(actionStartActivity<MainActivity>())
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
                ) {
                    Text(
                        text = title,
                        maxLines = 1,
                        style = TextStyle(
                            color = titleProvider,
                            fontSize = if (isCompact) 12.sp else 14.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        ),
                    )
                    if (artist.isNotBlank()) {
                        Text(
                            text = artist,
                            maxLines = 1,
                            style = TextStyle(
                                color = subtitleProvider,
                                fontSize = if (isCompact) 10.sp else 11.sp,
                                fontWeight = FontWeight.Normal,
                                textAlign = TextAlign.Center,
                            ),
                        )
                    }
                }

                Box(
                    modifier = GlanceModifier
                        .size(36.dp)
                        .background(ImageProvider(R.drawable.widget_queue_ripple))
                        .clickable(
                            actionRunCallback<PlayerControlActionCallback>(
                                actionParametersOf(PlayerActions.key to PlayerActions.NEXT)
                            )
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.rounded_skip_next_filled_24),
                        contentDescription = context.getString(R.string.next_track),
                        colorFilter = ColorFilter.tint(iconProvider),
                        modifier = GlanceModifier.size(22.dp),
                    )
                }
            }
        }
    }

    @Composable
    private fun QueueRow(
        item: QueueItem,
        thumb: Bitmap?,
        titleProvider: ColorProvider,
        subtitleProvider: ColorProvider,
        dividerProvider: ColorProvider,
        artFallbackProvider: ColorProvider,
    ) {
        val params = actionParametersOf(
            PlayerActions.key to PlayerActions.PLAY_FROM_QUEUE,
            PlayerActions.songIdKey to item.id,
            PlayerActions.mediaIdKey to item.mediaId,
            PlayerActions.queueIndexKey to item.windowIndex,
        )
        Column(
            modifier = GlanceModifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
        ) {
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(ImageProvider(R.drawable.widget_queue_ripple))
                    .clickable(actionRunCallback<PlayerControlActionCallback>(params))
                    .padding(vertical = 6.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.Vertical.CenterVertically,
            ) {
                Box(
                    modifier = GlanceModifier
                        .size(36.dp)
                        .cornerRadius(8.dp)
                        .background(artFallbackProvider),
                    contentAlignment = Alignment.Center,
                ) {
                    if (thumb != null) {
                        Image(
                            provider = ImageProvider(thumb),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = GlanceModifier
                                .fillMaxSize()
                                .cornerRadius(8.dp),
                        )
                    } else {
                        Image(
                            provider = ImageProvider(R.drawable.ic_music_note_widget_preview),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(subtitleProvider),
                            modifier = GlanceModifier.size(16.dp),
                        )
                    }
                }

                Spacer(GlanceModifier.width(10.dp))

                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        text = item.title.ifBlank { "Track" },
                        maxLines = 1,
                        style = TextStyle(
                            color = titleProvider,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    if (item.artist.isNotBlank()) {
                        Text(
                            text = item.artist,
                            maxLines = 1,
                            style = TextStyle(
                                color = subtitleProvider,
                                fontSize = 10.sp,
                            ),
                        )
                    }
                }

                if (item.durationMs > 0L) {
                    Spacer(GlanceModifier.width(6.dp))
                    Text(
                        text = formatDuration(item.durationMs),
                        maxLines = 1,
                        style = TextStyle(
                            color = subtitleProvider,
                            fontSize = 10.sp,
                        ),
                    )
                }
            }

            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .height(0.75.dp)
                    .background(dividerProvider),
            ) {}
        }
    }

    private suspend fun loadQueueThumbnails(
        context: Context,
        queue: List<QueueItem>,
    ): Map<String, Bitmap> = withContext(Dispatchers.IO) {
        val result = ConcurrentHashMap<String, Bitmap>()
        val missing = mutableListOf<String>()
        for (item in queue) {
            val uri = item.albumArtUri?.takeIf { it.isNotBlank() } ?: continue
            val cached = queueThumbCache[uri]?.takeIf { !it.isRecycled }
            if (cached != null) {
                result[uri] = cached
            } else {
                missing += uri
            }
        }
        if (missing.isEmpty()) return@withContext result

        withTimeoutOrNull(3_500L) {
            coroutineScope {
                missing.distinct().map { rawUri ->
                    async {
                        val bitmap = decodeWidgetAlbumArtBitmap(context, rawUri, QUEUE_THUMB_PX, QUEUE_THUMB_PX)
                            ?: loadRemoteThumbViaCoil(context, rawUri)
                        if (bitmap != null) {
                            if (queueThumbCache.size > 20) queueThumbCache.clear()
                            queueThumbCache[rawUri] = bitmap
                            result[rawUri] = bitmap
                        }
                    }
                }.awaitAll()
            }
        }
        result
    }

    private suspend fun loadRemoteThumbViaCoil(context: Context, rawUri: String): Bitmap? {
        if (!rawUri.startsWith("http://", ignoreCase = true) &&
            !rawUri.startsWith("https://", ignoreCase = true)
        ) {
            return null
        }
        return runCatching {
            val request = ImageRequest.Builder(context.applicationContext)
                .data(rawUri)
                .size(QUEUE_THUMB_PX, QUEUE_THUMB_PX)
                .precision(Precision.INEXACT)
                .allowHardware(false)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .build()
            context.applicationContext.imageLoader.execute(request).drawable
                ?.toBitmap(QUEUE_THUMB_PX, QUEUE_THUMB_PX, Bitmap.Config.RGB_565)
        }.getOrNull()
    }

    private fun resolveMainArtwork(context: Context, playerInfo: PlayerInfo): Bitmap? {
        val key = when {
            playerInfo.albumArtBitmapData != null ->
                "bytes:${playerInfo.songTitle}:${playerInfo.albumArtBitmapData.size}:${playerInfo.albumArtUri.orEmpty()}"
            !playerInfo.albumArtUri.isNullOrBlank() ->
                "uri:${playerInfo.albumArtUri}"
            playerInfo.songTitle.isBlank() ->
                "preview_default"
            else -> return null
        }

        val cached = cachedMainArtBitmap
        if (key == cachedMainArtKey && cached != null && !cached.isRecycled) return cached

        val decoded = playerInfo.albumArtBitmapData?.let { bytes ->
            runCatching {
                val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            }.getOrNull()
        } ?: playerInfo.albumArtUri?.let { uri ->
            decodeWidgetAlbumArtBitmap(context, uri, 360, 360)
        } ?: if (playerInfo.songTitle.isBlank()) {
            runCatching {
                BitmapFactory.decodeResource(context.resources, R.drawable.widget_artwork_card_preview_bg)
            }.getOrNull()
        } else {
            null
        }

        if (decoded != null) {
            cachedMainArtKey = key
            cachedMainArtBitmap = decoded
        }
        return decoded
    }

    private fun formatDuration(ms: Long): String {
        val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
        return String.format(Locale.US, "%d:%02d", totalSeconds / 60L, totalSeconds % 60L)
    }
}
