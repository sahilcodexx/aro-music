package com.aro.music.ui.glancewidget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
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
import androidx.glance.text.TextStyle
import androidx.glance.color.ColorProvider
import androidx.glance.unit.ColorProvider
import com.aro.music.MainActivity
import com.aro.music.R
import com.aro.music.data.model.PlayerInfo
import java.util.Locale
import kotlin.math.min

/**
 * Instant, resizable, Day/Night framed artwork widget:
 * - Outer bezel (`widget_artwork_card_frame`: 26dp radius, 6dp pad) swaps Light/Dark natively in 0ms
 * - Inner artwork & dual gradient mask (`20dp` radius = 26dp − 6dp) clip natively on the GPU during resize
 * - SizeMode.Responsive pre-builds crisp layouts for every grid breakpoint for lag-free resizing
 * - Share launches [WidgetShareActivity] so Android's share sheet opens reliably on all API levels
 */
class ArtworkCardWidget : GlanceAppWidget() {

    companion object {
        // Golden rule: innerRadius = outerRadius - padding
        private val FRAME_PADDING = 6.dp
        private val INNER_RADIUS = 20.dp

        private const val THUMB_BITMAP_PX = 84
        private val SHARE_TITLE_KEY = ActionParameters.Key<String>(WidgetShareActivity.EXTRA_TITLE)
        private val SHARE_ARTIST_KEY = ActionParameters.Key<String>(WidgetShareActivity.EXTRA_ARTIST)

        // Responsive size buckets for instant launcher resizing without re-running provideGlance.
        private val SIZE_SMALL = DpSize(110.dp, 110.dp)
        private val SIZE_COMPACT_WIDE = DpSize(190.dp, 140.dp)
        private val SIZE_MEDIUM = DpSize(240.dp, 200.dp)
        private val SIZE_LARGE = DpSize(300.dp, 220.dp)

        // Tiny single-entry cache so resizing/updating position never re-decodes artwork bytes.
        @Volatile private var cachedArtKey: String? = null
        @Volatile private var cachedArtBitmap: Bitmap? = null
        @Volatile private var cachedThumbBitmap: Bitmap? = null
    }

    override val sizeMode = SizeMode.Responsive(
        setOf(SIZE_SMALL, SIZE_COMPACT_WIDE, SIZE_MEDIUM, SIZE_LARGE)
    )
    override val stateDefinition = PlayerInfoStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val playerInfo = currentState<PlayerInfo>()
            GlanceTheme {
                ArtworkCardWidgetContent(playerInfo = playerInfo, context = context)
            }
        }
    }

    @Composable
    private fun ArtworkCardWidgetContent(
        playerInfo: PlayerInfo,
        context: Context,
    ) {
        val size = LocalSize.current
        val widthDp = size.width.value
        val heightDp = size.height.value

        val title = playerInfo.songTitle.ifBlank { context.getString(R.string.app_name) }
        val artist = playerInfo.artistName.ifBlank {
            if (playerInfo.songTitle.isBlank()) context.getString(R.string.widget_tap_to_play) else ""
        }
        val isPlaying = playerInfo.isPlaying
        val isFavorite = playerInfo.isFavorite

        val totalMs = playerInfo.totalDurationMs.coerceAtLeast(0L)
        val positionMs = playerInfo.currentPositionMs.coerceIn(0L, totalMs.coerceAtLeast(playerInfo.currentPositionMs))
        val remainingMs = (totalMs - positionMs).coerceAtLeast(0L)
        val progress = if (totalMs > 0L) (positionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f) else 0f

        val (artBitmap, thumbBitmap) = resolveCachedBitmaps(context, playerInfo)

        val shareAction = if (playerInfo.songTitle.isNotBlank()) {
            actionStartActivity<WidgetShareActivity>(
                actionParametersOf(
                    SHARE_TITLE_KEY to title,
                    SHARE_ARTIST_KEY to artist,
                )
            )
        } else {
            actionStartActivity<MainActivity>()
        }

        // Public Day/Night ColorProviders swap Light ↔ Dark natively in the launcher with 0ms lag.
        val pillTitleProvider = ColorProvider(day = Color(0xFF18181B), night = Color(0xFFFFFFFF))
        val pillArtistProvider = ColorProvider(day = Color(0xFF52525B), night = Color(0xD6FFFFFF))
        val pillIconProvider = ColorProvider(day = Color(0xFF18181B), night = Color(0xFFFFFFFF))
        val fallbackBgProvider = ColorProvider(day = Color(0xFFE4E4E8), night = Color(0xFF18181B))
        val whiteProvider = ColorProvider(Color.White)
        val trackBgProvider = ColorProvider(Color.White.copy(alpha = 0.34f))

        val isCompactW = widthDp < 200f
        val isCompactH = heightDp < 165f
        val showTimestamps = heightDp >= 145f
        val showShare = widthDp >= 185f

        val contentPad = if (isCompactW || isCompactH) 8.dp else 10.dp
        val pillHeight = if (isCompactW || isCompactH) 32.dp else 36.dp
        val thumbPad = 4.dp
        val thumbSize = pillHeight - (thumbPad * 2) // Concentric: 24dp or 28dp inside 32dp or 36dp pill
        val circleBtnSize = pillHeight
        val circleIconSize = if (isCompactW || isCompactH) 14.dp else 16.dp

        val prevNextSize = if (isCompactW || isCompactH) 21.dp else 25.dp
        val playSize = if (isCompactW || isCompactH) 25.dp else 29.dp
        val transportGap = if (isCompactW) 10.dp else 22.dp
        val transportTouch = if (isCompactH) 34.dp else 40.dp

        // Outer matte bezel frame: native XML rounded rect (26dp radius), 0ms theme switch & 0ms resize
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(ImageProvider(R.drawable.widget_artwork_card_frame))
                .padding(FRAME_PADDING)
                .clickable(actionStartActivity<MainActivity>()),
        ) {
            // Inner artwork container: native concentric cornerRadius (20dp = 26dp − 6dp)
            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .cornerRadius(INNER_RADIUS)
                    .background(fallbackBgProvider),
            ) {
                if (artBitmap != null) {
                    Image(
                        provider = ImageProvider(artBitmap),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = GlanceModifier
                            .fillMaxSize()
                            .cornerRadius(INNER_RADIUS),
                    )
                }

                // Dual top & bottom smooth dark gradient mask (175-byte GPU-scaled PNG, 0ms resize)
                Image(
                    provider = ImageProvider(R.drawable.widget_artwork_card_mask),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .cornerRadius(INNER_RADIUS),
                )

                // Foreground controls inset cleanly inside the artwork
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .padding(contentPad),
                ) {
                    // Top bar: frosted pill + circular Share + circular Favorite (all native day/night + ripples)
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Vertical.CenterVertically,
                    ) {
                        Row(
                            modifier = GlanceModifier
                                .defaultWeight()
                                .height(pillHeight)
                                .background(ImageProvider(R.drawable.widget_glass_pill_bg))
                                .clickable(actionStartActivity<MainActivity>())
                                .padding(start = thumbPad, end = 10.dp),
                            verticalAlignment = Alignment.Vertical.CenterVertically,
                        ) {
                            if (thumbBitmap != null) {
                                Image(
                                    provider = ImageProvider(thumbBitmap),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = GlanceModifier.size(thumbSize),
                                )
                            } else {
                                Box(
                                    modifier = GlanceModifier
                                        .size(thumbSize)
                                        .cornerRadius(thumbSize / 2)
                                        .background(fallbackBgProvider),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Image(
                                        provider = ImageProvider(R.drawable.ic_music_note_widget_preview),
                                        contentDescription = null,
                                        colorFilter = ColorFilter.tint(pillIconProvider),
                                        modifier = GlanceModifier.size(14.dp),
                                    )
                                }
                            }

                            Spacer(GlanceModifier.width(7.dp))

                            Column(
                                modifier = GlanceModifier.defaultWeight(),
                                verticalAlignment = Alignment.Vertical.CenterVertically,
                            ) {
                                Text(
                                    text = title,
                                    maxLines = 1,
                                    style = TextStyle(
                                        color = pillTitleProvider,
                                        fontSize = if (isCompactW) 10.sp else 12.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                                if (artist.isNotBlank() && !isCompactH) {
                                    Text(
                                        text = artist,
                                        maxLines = 1,
                                        style = TextStyle(
                                            color = pillArtistProvider,
                                            fontSize = if (isCompactW) 9.sp else 10.sp,
                                            fontWeight = FontWeight.Normal,
                                        ),
                                    )
                                }
                            }
                        }

                        if (showShare) {
                            Spacer(GlanceModifier.width(6.dp))
                            Box(
                                modifier = GlanceModifier
                                    .size(circleBtnSize)
                                    .background(ImageProvider(R.drawable.widget_glass_circle_bg))
                                    .clickable(shareAction),
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(
                                    provider = ImageProvider(R.drawable.ic_widget_share),
                                    contentDescription = "Share",
                                    colorFilter = ColorFilter.tint(pillIconProvider),
                                    modifier = GlanceModifier.size(circleIconSize),
                                )
                            }
                        }

                        Spacer(GlanceModifier.width(6.dp))

                        Box(
                            modifier = GlanceModifier
                                .size(circleBtnSize)
                                .background(ImageProvider(R.drawable.widget_glass_circle_bg))
                                .clickable(
                                    actionRunCallback<PlayerControlActionCallback>(
                                        actionParametersOf(PlayerActions.key to PlayerActions.FAVORITE)
                                    )
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                provider = ImageProvider(
                                    if (isFavorite) R.drawable.round_favorite_24
                                    else R.drawable.round_favorite_border_24
                                ),
                                contentDescription = "Favorite",
                                colorFilter = ColorFilter.tint(pillIconProvider),
                                modifier = GlanceModifier.size(circleIconSize),
                            )
                        }
                    }

                    Spacer(GlanceModifier.defaultWeight())

                    // Bottom timestamps, thin white progress bar & centered transport controls
                    Column(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                    ) {
                        if (showTimestamps) {
                            Row(
                                modifier = GlanceModifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Vertical.CenterVertically,
                            ) {
                                Text(
                                    text = formatWidgetTime(positionMs),
                                    maxLines = 1,
                                    style = TextStyle(
                                        color = whiteProvider,
                                        fontSize = if (isCompactW) 10.sp else 11.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                )
                                Spacer(GlanceModifier.defaultWeight())
                                Text(
                                    text = if (totalMs > 0L) "-${formatWidgetTime(remainingMs)}" else "-0:00",
                                    maxLines = 1,
                                    style = TextStyle(
                                        color = whiteProvider,
                                        fontSize = if (isCompactW) 10.sp else 11.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                )
                            }
                            Spacer(GlanceModifier.height(5.dp))
                        }

                        LinearProgressIndicator(
                            progress = progress,
                            color = whiteProvider,
                            backgroundColor = trackBgProvider,
                            modifier = GlanceModifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .cornerRadius(2.dp),
                        )

                        Spacer(GlanceModifier.height(if (isCompactH) 4.dp else 8.dp))

                        Row(
                            modifier = GlanceModifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
                            verticalAlignment = Alignment.Vertical.CenterVertically,
                        ) {
                            Box(
                                modifier = GlanceModifier
                                    .size(transportTouch)
                                    .background(ImageProvider(R.drawable.widget_transport_ripple))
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
                                    colorFilter = ColorFilter.tint(whiteProvider),
                                    modifier = GlanceModifier.size(prevNextSize),
                                )
                            }

                            Spacer(GlanceModifier.width(transportGap))

                            Box(
                                modifier = GlanceModifier
                                    .size(transportTouch)
                                    .background(ImageProvider(R.drawable.widget_transport_ripple))
                                    .clickable(
                                        actionRunCallback<PlayerControlActionCallback>(
                                            actionParametersOf(PlayerActions.key to PlayerActions.PLAY_PAUSE)
                                        )
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(
                                    provider = ImageProvider(
                                        if (isPlaying) R.drawable.rounded_pause_filled_24
                                        else R.drawable.rounded_play_arrow_filled_24
                                    ),
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    colorFilter = ColorFilter.tint(whiteProvider),
                                    modifier = GlanceModifier.size(playSize),
                                )
                            }

                            Spacer(GlanceModifier.width(transportGap))

                            Box(
                                modifier = GlanceModifier
                                    .size(transportTouch)
                                    .background(ImageProvider(R.drawable.widget_transport_ripple))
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
                                    colorFilter = ColorFilter.tint(whiteProvider),
                                    modifier = GlanceModifier.size(prevNextSize),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun resolveCachedBitmaps(context: Context, playerInfo: PlayerInfo): Pair<Bitmap?, Bitmap?> {
        val key = when {
            playerInfo.albumArtBitmapData != null ->
                "bytes:${playerInfo.songTitle}:${playerInfo.albumArtBitmapData.size}:${playerInfo.albumArtUri.orEmpty()}"
            !playerInfo.albumArtUri.isNullOrBlank() ->
                "uri:${playerInfo.albumArtUri}"
            playerInfo.songTitle.isBlank() ->
                "preview_default"
            else -> return null to null
        }

        val art = cachedArtBitmap
        val thumb = cachedThumbBitmap
        if (key == cachedArtKey && art != null && !art.isRecycled && thumb != null && !thumb.isRecycled) {
            return art to thumb
        }

        val decoded: Bitmap? = playerInfo.albumArtBitmapData?.let { bytes ->
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
        } ?: playerInfo.albumArtUri?.let { uri ->
            decodeWidgetAlbumArtBitmap(
                context = context,
                rawUri = uri,
                targetWidthPx = 420,
                targetHeightPx = 420,
            )
        } ?: if (playerInfo.songTitle.isBlank()) {
            runCatching {
                BitmapFactory.decodeResource(context.resources, R.drawable.widget_artwork_card_preview_bg)
            }.getOrNull()
        } else {
            null
        }

        if (decoded == null) return null to null
        val circularThumb = renderCircularBitmap(decoded, THUMB_BITMAP_PX)
        cachedArtKey = key
        cachedArtBitmap = decoded
        cachedThumbBitmap = circularThumb
        return decoded to circularThumb
    }

    private fun renderCircularBitmap(src: Bitmap, sizePx: Int): Bitmap {
        val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val half = sizePx / 2f
        canvas.drawCircle(half, half, half, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        val side = min(src.width, src.height)
        val left = (src.width - side) / 2
        val top = (src.height - side) / 2
        canvas.drawBitmap(
            src,
            Rect(left, top, left + side, top + side),
            Rect(0, 0, sizePx, sizePx),
            paint,
        )
        return output
    }

    private fun formatWidgetTime(ms: Long): String {
        val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}
