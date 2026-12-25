package com.music.muses.desktop

import androidx.compose.foundation.lazy.LazyListState
import com.music.muses.ui.components.LocalShelfRowChrome
import com.music.muses.ui.components.ShelfRowChrome
import com.music.muses.ui.components.ShelfRow
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.pointer.isBackPressed
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.mutableStateListOf
import com.music.muses.ui.components.PAGE_GUTTER
import com.music.muses.ui.components.LiquidRowSelection
import com.music.muses.ui.components.liquidRowSelection
import com.music.muses.ui.components.trackColumnWidth
import com.music.muses.ui.replay.ReplayCreditCard
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import com.music.muses.data.YtMusicRepository
import com.music.muses.data.model.EntityType
import com.music.muses.data.model.SearchHistoryEntity
import com.music.muses.ui.LocalPullToRefreshEnabled
import com.music.muses.ui.screens.ExploreScreen
import com.music.muses.ui.screens.HomeScreen
import com.music.muses.ui.screens.CompactTrackRow
import com.music.muses.ui.screens.LibraryGridPage
import com.music.muses.ui.screens.LibraryLink
import com.music.muses.ui.screens.LibraryScreen
import com.music.muses.ui.screens.MoodGenrePlaylistsScreen
import com.music.muses.ui.screens.SearchScreen
import com.music.muses.data.NerdStats
import com.music.muses.playback.PlaybackPosition
import com.music.muses.playback.QueueSource
import com.music.muses.playback.QueueTimeline
import com.music.muses.playback.QueueTimeline.asQueueEntry
import com.music.muses.data.listentogether.partyQueueIndexOf
import com.music.muses.data.listentogether.partyUpcomingAfter
import com.music.muses.ui.LyricsProviderState
import com.music.muses.ui.player.LocalPlayerBackdropOverride
import com.music.muses.ui.player.LyricsSidePanel
import com.music.muses.ui.player.NowPlayingScreen
import com.music.muses.ui.player.QueueSidePanel
import com.music.muses.ui.player.PlayerBack
import com.music.muses.ui.player.RepeatModes
import com.music.muses.ui.player.rememberMixPulse
import androidx.compose.runtime.SideEffect
import com.music.muses.data.model.QueueTier
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Menu // COMPACT P11 hook
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.key
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import muses.desktopapp.generated.resources.Res
import muses.desktopapp.generated.resources.logo
import muses.desktopapp.generated.resources.logo_mark
import muses.desktopapp.generated.resources.sf_pro_display_bold
import muses.desktopapp.generated.resources.sf_pro_display_heavy
import muses.desktopapp.generated.resources.sf_pro_display_medium
import muses.desktopapp.generated.resources.sf_pro_display_regular
import muses.desktopapp.generated.resources.sf_pro_display_semibold
import com.music.muses.data.model.ArtistPage
import com.music.muses.data.model.BrowseItem
import com.music.muses.data.model.BrowseType
import com.music.muses.data.model.CARD_ART_PX
import com.music.muses.data.model.HEADER_ART_PX
import com.music.muses.data.model.HomeShelf
import com.music.muses.data.model.LibraryPage
import com.music.muses.data.model.LikeStatus
import com.music.muses.data.model.MoodGenre
import com.music.muses.data.model.MoodGenreSection
import com.music.muses.data.model.PLAYER_ART_PX
import com.music.muses.data.model.PlaylistPrivacy
import com.music.muses.data.model.ROW_ART_PX
import com.music.muses.data.model.SearchFilter
import com.music.muses.data.model.SearchResult
import com.music.muses.data.model.ShelfItem
import com.music.muses.data.model.PlaybackSourceType
import com.music.muses.data.model.Song
import com.music.muses.data.model.SubscriptionState
import com.music.muses.data.model.UiState
import com.music.muses.data.model.UserPlaylist
import com.music.muses.data.model.artworkAt
import com.music.muses.data.model.durationMillis
import com.music.muses.data.model.isSameTrackAs
import com.music.muses.data.model.withoutRepeatsOf
import com.music.muses.data.settings.AutomixPerformanceMode
import com.music.muses.playback.automix.AUTOMIX_BARS // BC3 hook
import com.music.muses.data.settings.LastPlayerScreen
import com.music.muses.data.settings.SmartAnalysis
import com.music.muses.data.settings.TrackAnalysisState
import com.music.muses.data.settings.TransitionWindow
import com.music.muses.ui.icons.MusesIcons
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.materials.HazeMaterials
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.system.exitProcess
import kotlinx.coroutines.CancellationException
import com.music.muses.data.TopPicks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import org.jetbrains.compose.resources.Font as composeFont
import org.jetbrains.compose.resources.painterResource

/**
 * The margin every page keeps from the window's edge.
 *
 * Desktop-only pages share Library's edge inset so switching destinations does not move the page
 * content sideways.
 */
internal val DesktopPageGutter = PAGE_GUTTER

private val DesktopBaseBackground = Color(0xFF202020)
internal val DesktopBackground: Color
    get() = if (DesktopAdvancedAppearance.config.value.amoledDark) Color.Black else DesktopBaseBackground
internal val DesktopSurface = Color(0xFF0D0D0F)
private val DesktopSurfaceRaised = Color(0xFF1C1C1E)
internal val DesktopGlass = Color(0x661C1C1E)
internal val DesktopGlassStrong = Color(0xCC0D0D0F)

/** The floating bars in the narrow layout. */
private val DesktopBarGlass = Color(0xB324242A)

/** The backdrop the floating bars blur. */
internal val LocalDesktopHaze = staticCompositionLocalOf<HazeState?> { null }

/** How much a page's scrollable should keep clear of the floating bars. */
private val LocalDesktopBottomInset = staticCompositionLocalOf { 0.dp }

/** Android's own edge on these bars: `Color.White.copy(alpha = 0.10f)`. */
private val DesktopBarEdge = Color(0x1AFFFFFF)
internal val DesktopAccent: Color
    get() = DesktopAdvancedAppearance.config.value.fixedAccentArgb?.let { Color(it.toULong()) } ?: Color.White

/** Deleting, signing out, and anything that failed — the one place a colour survives, as on Android. */
internal val DesktopDestructive = Color(0xFFFF453A)

/** A chip the way Android draws a chosen segment: solid white with black on it, or nothing at all. */
@Composable
internal fun desktopChipColors() = FilterChipDefaults.filterChipColors(
    containerColor = Color.Transparent,
    labelColor = DesktopSecondary,
    selectedContainerColor = Color.White,
    selectedLabelColor = Color.Black,
)

/** Android's switch: a white track with a black knob on, a faint wash off. */
@Composable
internal fun desktopSwitchColors() = SwitchDefaults.colors(
    checkedTrackColor = Color.White,
    checkedThumbColor = Color.Black,
    checkedBorderColor = Color.Transparent,
    uncheckedTrackColor = Color.White.copy(alpha = 0.10f),
    uncheckedThumbColor = Color.White.copy(alpha = 0.35f),
    uncheckedBorderColor = Color.Transparent,
)
internal val DesktopSecondary = Color(0xFF8E8E93)
internal val DesktopDivider = Color(0xFF2C2C2E)
private const val STATS_SAMPLE_MS = 5_000L

/** How often the playhead is offered to the history tracker. */
private const val HISTORY_SAMPLE_MS = 5_000L

/** How long the search field is left alone before its typeahead is asked for. */
private const val SUGGESTION_DEBOUNCE_MS = 220L

/** How many tracks a station is built with when one is started explicitly. */
/** A search costs more than a completion, so the live rows wait for a longer pause. */
private const val TYPEAHEAD_MEDIA_DEBOUNCE_MS = 400L

/** How many playable rows the dropdown shows, matching Android's own limit. */
private const val TYPEAHEAD_MEDIA_LIMIT = 8

private const val INITIAL_RADIO_TRACKS = 24

/** An artist's top songs, capped so the release shelves are not buried. */
private const val MAX_ARTIST_SONGS = 20
private const val ARTIST_SONGS_PER_COLUMN = 4

/** The artist photograph's height. */
private val ARTIST_BANNER_HEIGHT = 340.dp

/** The library shelf the account's own playlists arrive on, and the one edits are spliced into. */
private const val PLAYLISTS_SHELF = "Playlists"
private const val STATS_MAX_DELTA_MS = 15_000L
private const val SCROBBLE_THRESHOLD_MS = 180_000L

/** Used for tracking restart of the current song when previous button is pressed. */
private const val BACK_RESTARTS_AFTER_MS = 10_000L

/** How long the supplier waits for the server to echo an AutoPlay queue addition. */
private const val PARTY_AUTOPLAY_ECHO_TIMEOUT_MS = 5_000L

/** The phone gives one empty station response a delayed second chance. */
private const val AUTOPLAY_EMPTY_REFRESH_DELAY_MS = 2_000L

/** The phone's dark scheme, which the shared pages are drawn against. */
internal fun desktopColorScheme() = darkColorScheme(
    primary = DesktopAccent,
    // Black on the accent, now that the accent is white.
    onPrimary = Color.Black,
    primaryContainer = Color.White.copy(alpha = 0.16f),
    onPrimaryContainer = Color.White,
    background = DesktopBackground,
    onBackground = Color.White,
    surface = DesktopSurface,
    onSurface = Color.White,
    surfaceVariant = DesktopSurfaceRaised,
    onSurfaceVariant = DesktopSecondary,
    outline = Color(0xFF2C2C2E),
    outlineVariant = DesktopDivider,
    surfaceTint = DesktopAccent,
)

@Composable
internal fun desktopTypography(): Typography {
    val appearance by DesktopAdvancedAppearance.config.collectAsState()
    val sfProDisplay = FontFamily(
        composeFont(Res.font.sf_pro_display_regular, FontWeight.W400),
        composeFont(Res.font.sf_pro_display_medium, FontWeight.W500),
        composeFont(Res.font.sf_pro_display_semibold, FontWeight.W600),
        composeFont(Res.font.sf_pro_display_bold, FontWeight.W700),
        composeFont(Res.font.sf_pro_display_heavy, FontWeight.W800),
    )
    val defaults = Typography()
    val family = when (appearance.fontFamily) {
        DesktopFontFamily.MUSES -> sfProDisplay
        DesktopFontFamily.SYSTEM -> FontFamily.SansSerif
        DesktopFontFamily.SERIF -> FontFamily.Serif
        DesktopFontFamily.MONOSPACE -> FontFamily.Monospace
    }
    val base = defaults.copy(
        displayLarge = defaults.displayLarge.copy(fontFamily = family, fontWeight = FontWeight.W800, fontSize = 34.sp, letterSpacing = (-0.8).sp),
        displayMedium = defaults.displayMedium.copy(fontFamily = family),
        displaySmall = defaults.displaySmall.copy(fontFamily = family),
        headlineLarge = defaults.headlineLarge.copy(fontFamily = family, fontWeight = FontWeight.W800, fontSize = 30.sp, letterSpacing = (-0.7).sp),
        headlineMedium = defaults.headlineMedium.copy(fontFamily = family, fontWeight = FontWeight.W700, fontSize = 22.sp, letterSpacing = (-0.4).sp),
        headlineSmall = defaults.headlineSmall.copy(fontFamily = family),
        titleLarge = defaults.titleLarge.copy(fontFamily = family, fontWeight = FontWeight.W700, fontSize = 20.sp, letterSpacing = (-0.3).sp),
        titleMedium = defaults.titleMedium.copy(fontFamily = family, fontWeight = FontWeight.W600, fontSize = 16.sp, letterSpacing = (-0.2).sp),
        titleSmall = defaults.titleSmall.copy(fontFamily = family),
        bodyLarge = defaults.bodyLarge.copy(fontFamily = family, fontWeight = FontWeight.W400, fontSize = 16.sp),
        bodyMedium = defaults.bodyMedium.copy(fontFamily = family, fontWeight = FontWeight.W400, fontSize = 14.sp),
        bodySmall = defaults.bodySmall.copy(fontFamily = family),
        labelLarge = defaults.labelLarge.copy(fontFamily = family),
        labelMedium = defaults.labelMedium.copy(fontFamily = family, fontWeight = FontWeight.W600, fontSize = 12.sp),
        labelSmall = defaults.labelSmall.copy(fontFamily = family, fontWeight = FontWeight.W600, fontSize = 11.sp),
    )
    fun TextStyle.scaled(minimum: androidx.compose.ui.unit.TextUnit = 11.sp): TextStyle = copy(
        fontSize = (fontSize.value * appearance.textScale).coerceAtLeast(minimum.value).sp,
        lineHeight = lineHeight * appearance.textScale,
    )
    return base.copy(
        displayLarge = base.displayLarge.scaled(), displayMedium = base.displayMedium.scaled(), displaySmall = base.displaySmall.scaled(),
        headlineLarge = base.headlineLarge.scaled(), headlineMedium = base.headlineMedium.scaled(), headlineSmall = base.headlineSmall.scaled(),
        titleLarge = base.titleLarge.scaled(), titleMedium = base.titleMedium.scaled(), titleSmall = base.titleSmall.scaled(),
        bodyLarge = base.bodyLarge.scaled(12.sp), bodyMedium = base.bodyMedium.scaled(12.sp), bodySmall = base.bodySmall.scaled(12.sp),
        labelLarge = base.labelLarge.scaled(), labelMedium = base.labelMedium.scaled(), labelSmall = base.labelSmall.scaled(),
    )
}

private enum class DesktopDestination(val id: String, val label: String) {
    LISTEN_NOW("listen-now", "Home"),
    EXPLORE("explore", "Explore"),
    LIBRARY("library", "Library"),
    SEARCH("search", "Search"),
    HISTORY("history", "History"),
    DOWNLOADS("downloads", "Downloads"),
    LOCAL_MUSIC("local-music", "Local Music"),
    SETTINGS("settings", "Settings"),
}

internal enum class DesktopRepeatMode {
    OFF,
    ALL,
    ONE,
    ;

    fun next(): DesktopRepeatMode = when (this) {
        OFF -> ALL
        ALL -> ONE
        ONE -> OFF
    }

    fun label(): String = when (this) {
        OFF -> "Off"
        ALL -> "All"
        ONE -> "One"
    }
}

@Composable
fun MusesDesktopApp() {
    val scope = rememberCoroutineScope()
    // Filled once the audio engine exists. Local playback helpers use this single hook so every
    // transport and queue gesture reaches Listen Together without duplicating protocol logic.
    val partySyncHolder = remember { arrayOfNulls<DesktopPartySync>(1) }
    val partyState by DesktopListenTogether.state.collectAsState()
    var personalQueueStash by remember { mutableStateOf<DesktopQueue?>(null) }
    var personalPositionStash by remember { mutableStateOf(0L) }
    var personalPlayingStash by remember { mutableStateOf(false) }
    val persistence = remember { DesktopPersistence() }
    var destination by remember { mutableStateOf(DesktopDestination.LISTEN_NOW) }
    var query by remember { mutableStateOf("") }
    var searchFilter by remember { mutableStateOf(SearchFilter.ALL) }
    var searchRows by remember { mutableStateOf<List<SearchResult>>(emptyList()) }
    // What has been searched before, and what YouTube thinks is being typed.
    val searchHistory by DesktopSearchHistory.recent.collectAsState()
    // Whether anything has been searched for since the field was last emptied: until then the
    // page shows recent searches rather than a result set.
    var searchCommitted by remember { mutableStateOf(false) }
    var searchScrollReset by remember { mutableStateOf(0) }
    var searchFocusRequested by remember { mutableStateOf(false) }
    var searchSuggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    // Playable rows for the half-typed query, shown under the text completions.
    var searchTypeahead by remember { mutableStateOf<List<SearchResult>>(emptyList()) }
    // False while the query is being set *by* the app.
    var searchTyping by remember { mutableStateOf(false) }
    var searchLoading by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var homeState by remember { mutableStateOf<UiState<List<HomeShelf>>>(UiState.Loading) }
    // The home feed is paged: `FEmusic_home` answers with a couple of shelves and a token, and
    // everything else arrives by following it.
    var homeContinuation by remember { mutableStateOf<String?>(null) }
    var homeLoadingMore by remember { mutableStateOf(false) }
    // Recently Played has its own request and its own skeleton at the head of the page, as on the
    // phone; it is only asked for with an account to have played on.
    var homeRecentsLoading by remember { mutableStateOf(false) }
    // Held out here so a page keeps its place when another is visited and it is come back to.
    val homeListState = rememberLazyListState()
    val exploreListState = rememberLazyListState()
    val moodGenreListState = rememberLazyListState()
    val searchListState = rememberLazyListState()
    val libraryListState = rememberLazyListState()
    val libraryGridState = rememberLazyGridState()
    /** A Library shelf's "Show all", open as a grid in place of the page. */
    var libraryShowAll by remember { mutableStateOf<HomeShelf?>(null) }
    var spotifyOpen by remember { mutableStateOf(false) } // SPOTIFY P24 hook: the Spotify library page
    LaunchedEffect(destination) { if (destination != DesktopDestination.LIBRARY) spotifyOpen = false }
    // UI U2 hook: pinned playlists, the playlist menu's target, and an action waiting for its page.
    var pinnedPlaylistIds by remember { mutableStateOf(DesktopPlaylistPins.decode(persistence.string(DesktopPlaylistPins.KEY))) }
    var playlistMenuItem by remember { mutableStateOf<ShelfItem?>(null) }
    var pendingPlaylistAction by remember { mutableStateOf<Pair<String, DesktopPlaylistAction>?>(null) }
    /** Where the one back button in the top bar goes: every place visited, oldest first. */
    val navHistory = remember { mutableStateListOf<DesktopNavEntry>() }
    /** Places moved forward through the same visit stack, newest first. */
    val navForward = remember { mutableStateListOf<DesktopNavEntry>() }
    /** Set while [goBack] puts a place back, so that move is not itself recorded as a visit. */
    val navRestoring = remember { booleanArrayOf(false) }
    /** Opens a song's menu at the pointer; set by the pages' menu host once it is in place. */
    var pageMenu by remember { mutableStateOf<(Song) -> Unit>({}) }
    val homeSeenTitles = remember { HashSet<String>() }
    var homeGeneration by remember { mutableStateOf(0) }
    var homeIdentity by remember { mutableStateOf<String?>(null) }
    var exploreState by remember { mutableStateOf<UiState<List<MoodGenreSection>>>(UiState.Loading) }
    var selectedMoodGenre by remember { mutableStateOf<MoodGenre?>(null) }
    // Bumped by a retry so the loaders below re-run without the state they are keyed on having to
    // change to something and back again.
    var exploreReloads by remember { mutableStateOf(0) }
    var moodGenreReloads by remember { mutableStateOf(0) }
    var moodGenreShelves by remember { mutableStateOf<UiState<List<HomeShelf>>>(UiState.Loading) }
    var selectedSong by remember { mutableStateOf<Song?>(null) }
    // The live queue: what is playing, what played before it, what is next.
    var liveQueue by remember {
        mutableStateOf(
            DesktopQueue.restored(
                persistence.queue(),
                persistence.string("queue_index", "0").toIntOrNull() ?: 0,
            ),
        )
    }
    // The order the queue was in before shuffle rearranged it, so the toggle can be undone.
    var preShuffleOrder by remember { mutableStateOf<List<String>>(emptyList()) }
    // One party AutoPlay top-up at a time; see topUpPartyAutoplay.
    val partyAutoplayLock = remember { Mutex() }
    val queue = liveQueue.songs
    // What was played on this computer. The account's own history replaces it
    // while signed in — see [remoteHistory] — because that is what Android's
    // History screen is and what makes a phone and a desktop agree.
    var history by remember { mutableStateOf(persistence.history()) }
    var remoteHistory by remember { mutableStateOf<List<Song>>(emptyList()) }
    var likedIds by remember { mutableStateOf(persistence.likedIds()) }
    // In-flight tail of the Liked Music chain; replaced whenever the library is fetched again.
    var likedSyncJob by remember { mutableStateOf<Job?>(null) }
    var dislikedIds by remember { mutableStateOf(persistence.dislikedIds()) }
    val overlays = remember { DesktopOverlays() }
    // EDGE 2 hook: the side panel does not slide away under an open dialog.
    LaunchedEffect(Unit) { snapshotFlow { overlays.anyDialogOpen }.collect { DesktopEdgePanel.setDialogOpen(it) } }
    // EDGE 3 hook: publishes the saved side panel settings, syncs the tray and honours "start in side panel mode".
    LaunchedEffect(Unit) { DesktopEdgeSettings.start() }
    var downloads by remember { mutableStateOf(DesktopDownloadLibrary.shared.load(persistence)) } // BC1 hook
    var localSongs by remember { mutableStateOf<List<Song>>(emptyList()) }
    val downloadQueue by DesktopDownloadQueue.active.collectAsState()
    val downloadInProgress = downloadQueue.keys
    var playlists by remember { mutableStateOf(persistence.playlists()) }
    var statsRevision by remember { mutableStateOf(0L) }
    var replayPeriod by remember { mutableStateOf(DesktopReplayPeriod.ALL_TIME) }
    val replayHolder = remember { DesktopAccounts.active()?.name.orEmpty() }
    var replaySummary by remember { mutableStateOf(DesktopListeningStats.summary()) }
    var statsCountedSongs by remember { mutableStateOf<Set<String>>(emptySet()) }
    var playlistTarget by remember { mutableStateOf<Song?>(null) }
    // One busy flag and one message for every playlist edit: only one of them can be in flight,
    // because each is driven by a dialog that is modal.
    var playlistBusy by remember { mutableStateOf(false) }
    var playlistError by remember { mutableStateOf<String?>(null) }
    // The album and artist pages the playing track belongs to, looked up while
    // the player is open. Whatever started a track knew its title and artwork
    // but rarely its ids — a home-feed tile carries neither — so without this
    // the credit under the title is not a link at all. Android does the same
    // thing, and for the same reason; see its `links` in MainActivity.
    var trackLinks by remember { mutableStateOf<Song?>(null) }
    // Settings is a modal over whatever page is open, the way Music puts its own preferences in a
    // sheet rather than a navigation destination.
    var autoplay by remember { mutableStateOf(persistence.boolean("autoplay", true)) }
    var dontRepeatSuggestions by remember {
        mutableStateOf(persistence.boolean(KEY_DONT_REPEAT_SUGGESTIONS, false))
    }
    /** Everything AutoPlay has played or offered this run — see [KEY_DONT_REPEAT_SUGGESTIONS]. */
    val sessionSongHistory = remember { mutableListOf<Song>() }
    var filterNonMusicAudio by remember {
        mutableStateOf(persistence.boolean(DesktopLocalMusic.KEY_FILTER_NON_MUSIC_AUDIO, false))
    }
    var localMusicRevision by remember { mutableStateOf(0) }
    // The track the queued station was built around, so a top-up is asked for once per song rather
    // than once per recomposition.
    var autoplaySeed by remember { mutableStateOf<String?>(null) }
    var autoplayJob by remember { mutableStateOf<Job?>(null) }
    var automix by remember { mutableStateOf(persistence.boolean("automix", false)) }
    var automixPerformance by remember {
        mutableStateOf(
            runCatching { AutomixPerformanceMode.valueOf(persistence.string("automix_performance", "BALANCED")) }
                .getOrDefault(AutomixPerformanceMode.BALANCED),
        )
    }
    var automixBars by remember { // BC3 hook
        mutableStateOf(persistence.string("automix_bars", "16").toIntOrNull()?.takeIf { it in AUTOMIX_BARS } ?: 16)
    }
    var mixAlbumTracks by remember { mutableStateOf(persistence.boolean("automix_mix_album", false)) } // BC3 hook
    var shuffle by remember { mutableStateOf(persistence.boolean("shuffle", false)) }
    var repeatMode by remember {
        mutableStateOf(
            runCatching { DesktopRepeatMode.valueOf(persistence.string("repeat_mode", "OFF")) }
                .getOrDefault(DesktopRepeatMode.OFF),
        )
    }
    var playbackSpeed by remember { mutableStateOf(persistence.string("playback_speed", "1.0").toFloatOrNull() ?: 1.0f) }
    var volume by remember { mutableStateOf(persistence.string("volume", "1.0").toFloatOrNull()?.coerceIn(0.0f, 1.0f) ?: 1.0f) }
    // Voice-only ducking is transient and never changes the saved/user-facing volume setting.
    var voiceDucked by remember { mutableStateOf(false) }
    var crossfadeSeconds by remember { mutableStateOf(persistence.string("crossfade_seconds", "0").toIntOrNull()?.coerceIn(0, 12) ?: 0) }
    var downloadQuality by remember { mutableStateOf(persistence.string("download_quality", "LOSSLESS")) }
    var trayIconEnabled by remember { mutableStateOf(persistence.boolean("tray_icon", true)) }
    var closeToTray by remember { mutableStateOf(persistence.boolean("close_to_tray", true)) }
    // The three the FFmpeg engine unlocked: none of them could exist while JavaFX owned the decode,
    // because none of them can be done without the samples themselves.
    var spatialAudio by remember { mutableStateOf(persistence.boolean("spatial_audio", false)) }
    var dolbyAtmos by remember { mutableStateOf(persistence.boolean("dolby_atmos", true)) }
    var skipSilence by remember { mutableStateOf(persistence.boolean("skip_silence", false)) }
    var outputPrecision by remember { mutableStateOf(persistence.string("output_precision", "PCM_16")) }
    // The blob backdrop the mesh replaced, kept as an opt-out.
    var legacyMeshGradient by remember { mutableStateOf(persistence.boolean("legacy_mesh_gradient", false)) }
    var animatedCanvas by remember { mutableStateOf(persistence.boolean("animated_canvas", true)) }
    var spotifyCanvasCookie by remember { mutableStateOf(DesktopSpotifyToken.cookie()) }
    var showNerdStats by remember { mutableStateOf(persistence.boolean("show_nerd_stats", false)) }
    var syncedLyrics by remember {
        mutableStateOf(persistence.boolean(DesktopLyricsClient.KEY_SYNCED_LYRICS, true))
    }
    var lyricsBlur by remember {
        mutableStateOf(persistence.boolean(DesktopLyricsClient.KEY_LYRICS_BLUR, true))
    }
    var prioritizeSyllables by remember {
        mutableStateOf(persistence.boolean(DesktopLyricsClient.KEY_PRIORITIZE_SYLLABLES, false))
    }
    var lyricsOrder by remember { mutableStateOf(persistence.lyricsSourceOrder()) }
    var lyricsOn by remember { mutableStateOf(persistence.lyricsEnabledSources()) }
    var fullBleedArtwork by remember { mutableStateOf(persistence.boolean("full_bleed_artwork", false)) }
    var accounts by remember { mutableStateOf(DesktopAccounts.accounts()) }
    var activeAccountId by remember { mutableStateOf(DesktopAccounts.activeAccountId()) }
    var activeProfileId by remember { mutableStateOf(DesktopAccounts.activeProfileId()) }
    var signInBusy by remember { mutableStateOf<String?>(null) }
    var signInError by remember { mutableStateOf<String?>(null) }
    var browserSignInJob by remember { mutableStateOf<Job?>(null) }
    val interactiveSignInBrowser = remember { DesktopBrowserSignIn.preferred() }
    val activeAccount = accounts.firstOrNull { it.accountId == activeAccountId } ?: accounts.firstOrNull()
    // The account's own library, fetched once a session is in force.
    var libraryState by remember { mutableStateOf<UiState<LibraryPage>>(UiState.Loading) }
    // Whether YouTube is actually accepting the session, which is not the same as having an account
    // saved.
    var youtubeSignedIn by remember { mutableStateOf(false) }
    // Set by an edit that the library feed has not caught up with yet.
    var libraryStale by remember { mutableStateOf(false) }
    // Bumped when the session changes underneath, so the loader below re-runs without anything it
    // is keyed on having to change to something and back.
    var sessionRevision by remember { mutableStateOf(0) }
    // Read off the library rather than fetched again: the Playlists shelf is the same feed the
    // picker wants, minus the entries no edit can be aimed at.
    val accountPlaylists = remember(libraryState) {
        (libraryState as? UiState.Success)?.data?.shelves
            ?.firstOrNull { it.title == PLAYLISTS_SHELF }
            ?.items
            ?.let(DesktopSearchClient::userPlaylists)
            .orEmpty()
    }
    // UI U2 hook: the Library with pinned playlists first.
    val pinnedLibraryState = remember(libraryState, pinnedPlaylistIds) {
        val success = libraryState as? UiState.Success
        if (success == null || pinnedPlaylistIds.isEmpty()) libraryState
        else UiState.Success(
            success.data.copy(
                shelves = success.data.shelves.map { shelf ->
                    if (shelf.title != PLAYLISTS_SHELF) shelf
                    else shelf.copy(items = DesktopPlaylistPins.order(shelf.items, pinnedPlaylistIds) { it.browseId.orEmpty() })
                },
            ),
        )
    }
    // The add-to-playlist dialog intentionally keeps only playlists owned by the account. The
    // sidebar is a library browser instead, so it shows the complete paged shelf: owned, saved,
    // and YouTube's built-in playlists such as Liked Music.
    val sidebarAccountPlaylists = remember(libraryState) {
        (libraryState as? UiState.Success)?.data?.shelves
            ?.firstOrNull { it.title == PLAYLISTS_SHELF }
            ?.items
            ?.filter { it.browseId != null }
            .orEmpty()
    }

    // VOICE V5 hook: resolve library entities from live state, not the controller's first composition.
    // Read through libraryState when a voice action runs. The controller is remembered for the
    // window's lifetime, so capturing the derived accountPlaylists vals would freeze the first
    // (often still-loading) library snapshot.
    fun currentVoicePlaylistShelf() = (libraryState as? UiState.Success)?.data?.shelves
        ?.firstOrNull { it.title == PLAYLISTS_SHELF }
        ?.items
        .orEmpty()

    fun currentVoiceUserPlaylists() = currentVoicePlaylistShelf().let(DesktopSearchClient::userPlaylists)

    // The controller is remembered across recompositions. Read local playlists at action time too;
    // capturing `playlists` directly would freeze the initial (often empty) snapshot.
    fun currentVoiceLocalPlaylists() = playlists

    fun reloadLibrary() {
        libraryState = UiState.Loading
        sessionRevision++
    }

    /** Edits the Playlists shelf in place, without re-fetching it. */
    fun editPlaylistShelf(edit: (List<ShelfItem>) -> List<ShelfItem>) {
        val page = (libraryState as? UiState.Success)?.data ?: return
        val index = page.shelves.indexOfFirst { it.title == PLAYLISTS_SHELF }
        val shelves = if (index >= 0) {
            page.shelves.toMutableList().apply {
                this[index] = this[index].copy(items = edit(this[index].items))
            }
        } else {
            // A fresh account has no Playlists shelf at all, and it is exactly the account most
            // likely to be making its first one.
            val items = edit(emptyList())
            if (items.isEmpty()) return
            listOf(HomeShelf(PLAYLISTS_SHELF, items)) + page.shelves
        }
        libraryState = UiState.Success(page.copy(shelves = shelves.toList()))
    }

    // Whoever was signed in last is signed in again, before anything asks YouTube for something
    // that depends on it.
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { DesktopAccounts.activate() }
        sessionRevision++
    }
    var audioQuality by remember { mutableStateOf(persistence.audioQuality()) }
    var sourceConfigs by remember { mutableStateOf(persistence.sourceConfigs()) }
    var sourceStatus by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    val youtubeSourceEnabled = sourceConfigs.any {
        it.kind == DesktopSourceKind.YOUTUBE && it.enabled
    }
    val sleepTimerMinutes by DesktopSleepTimer.minutes.collectAsState()
    val sleepAfterTrack by DesktopSleepTimer.afterTrack.collectAsState()
    var sleepTimerTick by remember { mutableStateOf(0L) }
    LaunchedEffect(sleepTimerMinutes) {
        while (sleepTimerMinutes != null && currentCoroutineContext().isActive) {
            delay(1_000L)
            sleepTimerTick++
        }
    }
    val sleepRemainingMs = remember(sleepTimerMinutes, sleepTimerTick) {
        DesktopSleepTimer.remainingMs()
    }
    var openedCollection by remember { mutableStateOf<DesktopCollection?>(null) }
    var collectionLoadingMore by remember { mutableStateOf(false) }
    var collectionError by remember { mutableStateOf<String?>(null) }
    var collectionReloads by remember { mutableStateOf(0) }
    // The artist page is its own destination rather than a collection with a different header.
    var openedArtist by remember { mutableStateOf<DesktopArtistTarget?>(null) }
    var artistState by remember { mutableStateOf<UiState<ArtistPage>>(UiState.Loading) }
    var artistReloads by remember { mutableStateOf(0) }

    fun canonicalSong(song: Song): Song {
        val homeSong = (homeState as? UiState.Success)?.data.orEmpty()
            .asSequence()
            .flatMap { it.items.asSequence() }
            .filter { it.videoId == song.videoId }
            .map(ShelfItem::toSong)
            .firstOrNull()
        return if (homeSong != null && song.artist.isUnknownArtist()) {
            song.copy(
                artist = homeSong.artist,
                durationText = song.durationText ?: homeSong.durationText,
                thumbnailUrl = song.thumbnailUrl ?: homeSong.thumbnailUrl,
            )
        } else {
            song
        }
    }

    lateinit var startSong: (Song, Boolean) -> Unit
    lateinit var playbackEngine: DesktopPlaybackEngine

    fun saveQueue() {
        // A party queue is temporary. The phone keeps the listener's own queue aside and so does
        // desktop; never let a shared running order overwrite the queue restored after leaving or
        // after a process restart.
        if (DesktopListenTogether.state.value.inParty) return
        persistence.saveQueue(liveQueue.songs)
        persistence.saveString("queue_index", liveQueue.index.toString())
    }

    /** Opens whatever the queue is currently pointing at. */
    fun playCurrent(startPlaying: Boolean = true, startAtMs: Long = 0L) { // HANDOFF H5: startAtMs
        val song = liveQueue.current ?: return
        val artPreviousId = selectedSong?.videoId
        selectedSong = song
        history = (listOf(song) + history.filterNot { it.videoId == song.videoId }).take(50)
        saveQueue()
        persistence.saveHistory(history)
        // Artwork transition: a click only (fresh press), never auto-advance. Playback never waits on it.
        maybeStartArtTransition(song.videoId, song.thumbnailUrl, artPreviousId, DesktopAdvancedAppearance.config.value.artTransitionMode)
        playbackEngine.load(song, startPlaying, startAtMs)
        partySyncHolder[0]?.onLocalIntent(song.videoId)
        scope.launch { DesktopScrobbling.updateNowPlaying(song) }
    }

    fun partyTrackChangeBlocked(): Boolean {
        if (!DesktopListenTogether.state.value.controlsLocked) return false
        DesktopPlayerHost.showMessage("Only the party host can change playback")
        return true
    }

    /**
     * The phone's party queue for a track picked here: that track, then what the party's members
     * queued by hand. Never the album around it, and never the last track's AutoPlay — the party
     * shares one running order, and the phone builds it exactly this way.
     */
    fun partyPlaybackQueue(tapped: Song): List<Song> {
        val party = DesktopListenTogether.state.value
        val upcoming = partyUpcomingAfter(party.queue, party.playback, party.playback.track?.videoId)
        return QueueTimeline.buildPartyPlaybackQueue(
            tapped,
            tapped.queueSource(),
            DesktopQueue.adopt(liveQueue.upcoming, upcoming.map { it.toDesktopSong() }),
        )
    }

    /** A song played on its own — from a search row, a shelf card, history. */
    fun playSong(song: Song, startPlaying: Boolean = true, source: DesktopQueueSource? = null, startAtMs: Long = 0L) {
        if (partyTrackChangeBlocked()) return
        val tapped = canonicalSong(song).withSource(source)
        val songs = if (DesktopListenTogether.state.value.inParty) {
            partyPlaybackQueue(tapped)
        } else {
            // The phone's one-off queue: the song, then whatever the listener had queued by hand.
            QueueTimeline.buildOneOffQueue(liveQueue.songs, liveQueue.index, tapped, tapped.queueSource())
        }
        liveQueue = DesktopQueue(songs, index = 0)
        preShuffleOrder = emptyList()
        playCurrent(startPlaying, startAtMs)
    }

    /** Takes a captured cookie all the way to a saved account. */
    suspend fun signIn(cookie: String, label: String, sourceProfile: String? = null) {
        signInError = null
        signInBusy = label
        try {
            val scope = withContext(Dispatchers.IO) { DesktopYouTubeSession.adoptSessionScope(cookie) }
            if (scope == null) {
                signInError = "$label is not signed in to YouTube Music."
                return
            }
            DesktopYouTubeAuth.adopt(scope)
            // Asked with the session in force, so they describe the account that was just captured
            // rather than nobody in particular.
            val details = DesktopSearchClient.accountMenu().getOrNull()?.let(DesktopAccountParser::account)
            val channels = DesktopSearchClient.accountsList().getOrNull()
                ?.let(DesktopAccountParser::channels)
                .orEmpty()
            // Off the UI thread: saving reaches the platform keyring over D-Bus, and a blocking
            // call to another process is not something to do on the thread that is drawing.
            withContext(Dispatchers.IO) { DesktopAccounts.save(cookie, scope, details, channels, sourceProfile) }
            accounts = withContext(Dispatchers.IO) { DesktopAccounts.accounts() }
            activeAccountId = DesktopAccounts.activeAccountId()
            activeProfileId = DesktopAccounts.activeProfileId()
            overlays.signIn = false
            overlays.accounts = false
        } finally {
            signInBusy = null
        }
    }

    fun playSongs(songs: List<Song>, startIndex: Int = 0, source: DesktopQueueSource? = null) {
        if (songs.isEmpty()) return
        if (partyTrackChangeBlocked()) return
        val playable = songs.map(::canonicalSong).map { it.withSource(source) }
        val at = startIndex.coerceIn(playable.indices)
        if (DesktopListenTogether.state.value.inParty) {
            liveQueue = DesktopQueue(partyPlaybackQueue(playable[at]), index = 0)
            preShuffleOrder = emptyList()
            playCurrent()
            return
        }
        // The phone's context queue: the album up to the pick, the pick, what the listener had
        // queued by hand, then the rest of the album.
        val built = QueueTimeline.buildContextQueue(
            currentTimeline = liveQueue.songs,
            currentIndex = liveQueue.index,
            newContextSongs = playable,
            selectedIndex = at,
            contextSource = playable[at].queueSource(),
        )
        liveQueue = if (shuffle) {
            DesktopQueue.shuffledStartingAt(built.timeline, built.startIndex)
        } else {
            // Keep the complete queue so Previous can navigate to the tracks before the selected one.
            DesktopQueue.startingAt(built.timeline, built.startIndex)
        }
        preShuffleOrder = if (shuffle) built.timeline.map(DesktopQueue::orderKey) else emptyList()
        playCurrent()
    }

    /** Moves within the queue, dropping whatever a forward jump passed over. */
    fun playQueueIndex(target: Int) {
        if (target !in liveQueue.songs.indices) return
        if (partyTrackChangeBlocked()) return
        liveQueue = liveQueue.jumpTo(target)
        playCurrent()
    }

    fun cycleSleepTimer() {
        when {
            sleepAfterTrack -> DesktopSleepTimer.cancel()
            sleepTimerMinutes == null -> DesktopSleepTimer.start(DesktopSleepTimer.presets.first())
            sleepTimerMinutes == DesktopSleepTimer.presets.last() -> DesktopSleepTimer.startAfterTrack()
            else -> {
                val current = DesktopSleepTimer.presets.indexOf(sleepTimerMinutes)
                DesktopSleepTimer.start(DesktopSleepTimer.presets.getOrElse(current + 1) { DesktopSleepTimer.presets.last() })
            }
        }
    }
    startSong = ::playSong

    /** Applies a rating locally and carries it to the account. */
    fun rate(song: Song, status: LikeStatus) {
        likedIds = if (status == LikeStatus.LIKE) likedIds + song.videoId else likedIds - song.videoId
        dislikedIds = if (status == LikeStatus.DISLIKE) {
            dislikedIds + song.videoId
        } else {
            dislikedIds - song.videoId
        }
        persistence.saveLikedIds(likedIds)
        persistence.saveDislikedIds(dislikedIds)
        scope.launch {
            DesktopSearchClient.rate(song.videoId, status)
                .onFailure { DesktopTrackLog.log("youtube: rating ${song.videoId} failed: ${it.message}") }
        }
    }

    fun toggleLike(song: Song) =
        rate(song, if (song.videoId in likedIds) LikeStatus.INDIFFERENT else LikeStatus.LIKE)

    fun toggleDislike(song: Song) =
        rate(song, if (song.videoId in dislikedIds) LikeStatus.INDIFFERENT else LikeStatus.DISLIKE)

    /** The origin the live queue is carrying, for anything appended to it. */
    fun currentQueueSource(): DesktopQueueSource? = liveQueue.current?.playbackSource?.let {
        DesktopQueueSource(
            it,
            liveQueue.current?.playbackSourceType ?: PlaybackSourceType.QUEUE,
            liveQueue.current?.playbackSourceId,
        )
    }

    /**
     * Queues a track by hand, into the listener's own section — "Play next" at its head, "Add to
     * queue" at its end, above the album and AutoPlay either way. In a party, held to the same
     * twenty-five upcoming songs the phone and the server allow.
     */
    fun enqueue(song: Song, next: Boolean) {
        val party = DesktopListenTogether.state.value
        if (party.controlsLocked) return
        if (party.inParty && liveQueue.upcoming.size >= DesktopPartySync.MAX_PARTY_UPCOMING_QUEUE) {
            DesktopPlayerHost.showMessage(
                "Queue is full (maximum ${DesktopPartySync.MAX_PARTY_UPCOMING_QUEUE} songs in party)",
            )
            return
        }
        val queued = canonicalSong(song).copy(radioName = liveQueue.current?.radioName)
            .withSource(currentQueueSource())
        liveQueue = liveQueue.enqueue(queued, playNext = next)
        saveQueue()
        partySyncHolder[0]?.onLocalIntent()
    }

    /** Slots a track in right after the one playing. */
    fun playNext(song: Song) = enqueue(song, next = true)

    /** Puts a track at the end of what the listener queued — not the end of the queue. */
    fun addToQueue(song: Song) = enqueue(song, next = false)

    /** Starts the station YouTube Music builds around one track. */
    fun startRadio(song: Song) {
        if (partyTrackChangeBlocked()) return
        val seed = canonicalSong(song).copy(radioName = song.title)
        scope.launch {
            // AutoPlay's section behind the seed, as the phone queues a station — which is also
            // what lets a party share it: a context tail is never published.
            val related = DesktopAutoplay.tracksFor(listOf(seed), seed, INITIAL_RADIO_TRACKS)
                .getOrNull()
                .orEmpty()
            if (related.isEmpty()) {
                DesktopTrackLog.log("radio: nothing to build a station on for '${song.title}'")
                return@launch
            }
            if (partyTrackChangeBlocked()) return@launch
            if (liveQueue.current?.videoId == seed.videoId) {
                liveQueue = DesktopQueue(listOf(liveQueue.current!!) + related, index = 0)
                saveQueue()
                partySyncHolder[0]?.onLocalIntent()
            } else {
                val station = listOf(seed.asQueueEntry(QueueTier.CONTEXT)) + related
                liveQueue = if (shuffle) DesktopQueue.shuffledStartingAt(station, 0) else DesktopQueue(station, 0)
                preShuffleOrder = if (shuffle) station.map(DesktopQueue::orderKey) else emptyList()
                playCurrent()
            }
            DesktopTrackLog.log("radio: started a station on '${song.title}' with ${related.size} tracks")
        }
    }

    /**
     * Opens an album or playlist in place of whatever page was open. The page it replaces is kept
     * in the history, not underneath: an artist page left standing under an album would be drawn
     * over it, which is how an album opened from an artist once went nowhere.
     */
    fun showCollection(collection: DesktopCollection) {
        openedArtist = null
        overlays.replay = false
        overlays.settingsPage = null
        collectionError = null
        openedCollection = collection
    }

    /**
     * Opens an album or playlist by id straight away, with a loader where the tracks go, the way an
     * artist's page opens — rather than leaving the click with nothing to show until YouTube answers.
     * [fallback] is what the card that was clicked already knew.
     */
    fun openCollection(browseId: String, fallback: BrowseItem? = null) {
        val current = openedCollection
        if (current?.browseId == browseId && !current.loading) {
            showCollection(current)
            return
        }
        showCollection(
            DesktopCollection(
                browseId = browseId,
                title = fallback?.title.orEmpty(),
                subtitle = fallback?.subtitle.orEmpty(),
                thumbnailUrl = fallback?.thumbnailUrl,
                type = fallback?.type?.takeIf { it != BrowseType.OTHER } ?: browseTypeOf(browseId),
                songs = emptyList(),
                loading = true,
            ),
        )
        collectionReloads++
    }

    // Keyed on the id, so a second page opened before the first answered cancels the first rather
    // than racing it; and a loading page restored by Back fetches again.
    LaunchedEffect(openedCollection?.browseId, openedCollection?.loading, collectionReloads) {
        val pending = openedCollection?.takeIf { it.loading } ?: return@LaunchedEffect
        collectionError = null
        DesktopSearchClient.browse(
            browseId = pending.browseId,
            fallback = BrowseItem(
                browseId = pending.browseId,
                title = pending.title,
                subtitle = pending.subtitle,
                thumbnailUrl = pending.thumbnailUrl,
                type = pending.type,
            ),
        ).fold(
            onSuccess = { loaded ->
                if (openedCollection?.browseId == pending.browseId) openedCollection = loaded
            },
            onFailure = { collectionError = it.message ?: "Could not open ${pending.title.ifBlank { "this page" }}" },
        )
    }

    fun openAlbum(browseId: String) = openCollection(browseId)

    /** Copies the track's YouTube Music link. */
    fun shareSong(song: Song) {
        DesktopExternalLinks.copy("https://music.youtube.com/watch?v=${song.videoId}")
        DesktopTrackLog.log("copied a link to '${song.title}'")
    }

    /**
     * The link YouTube Music's own overflow shares for a release, built from the browse id rather
     * than fetched — nothing about it depends on the tracks or the account. Albums and playlists
     * only: an artist's is a channel link, not a release.
     */
    fun shareCollection(collection: DesktopCollection) {
        val id = collection.browseId
        val url = when (collection.type) {
            BrowseType.PLAYLIST -> "https://music.youtube.com/playlist?list=${id.removePrefix("VL")}"
            BrowseType.ALBUM -> "https://music.youtube.com/browse/$id"
            else -> return
        }
        DesktopExternalLinks.copy(url)
        DesktopTrackLog.log("copied a link to '${collection.title}'")
    }

    fun downloadSong(song: Song) {
        // A second tap on something already queued or running calls it off.
        if (song.videoId in downloadInProgress) {
            DesktopDownloadQueue.cancel(song.videoId)
            return
        }
        if (song.videoId in downloads.map(Song::videoId) || song.localPath != null) return
        DesktopDownloadQueue.enqueue(song)
    }

    /** Deletes the file a download saved and forgets the record. */
    fun removeDownload(song: Song) {
        scope.launch {
            withContext(Dispatchers.IO) { DesktopDownloadManager.delete(song) }
            downloads = downloads.filterNot { it.videoId == song.videoId } // BC1 hook
        }
    }

    /** Everything on a page, in the order it is listed. */
    fun downloadAll(songs: List<Song>) {
        val have = downloads.map(Song::videoId).toSet()
        DesktopDownloadQueue.enqueueAll(
            songs.filterNot { it.videoId in have || it.localPath != null },
        )
    }

    /** Keeps a station queued ahead of whatever is playing. */

    /**
     * How many AutoPlay tracks the party already has waiting after [videoId], or null outside a
     * party or while its queue does not hold that track yet.
     */
    fun partyAutoplayWaiting(party: DesktopListenTogether.State, videoId: String): Int? {
        if (!party.inParty) return null
        if (partyQueueIndexOf(party.queue, party.playback, videoId) < 0) return null
        return partyUpcomingAfter(party.queue, party.playback, videoId).count { it.fromAutoplay }
    }

    /**
     * Sends [suggestions] to the party and waits for them to come back; the phone's
     * `topUpPartyAutoplay`.
     *
     * Serialised, and the send-and-wait not cancellable, because a track change cancels the load in
     * flight and starts another: the second used to read the party before the first batch had
     * echoed, find nothing waiting, and send the same station again — every suggestion twice, on
     * every device. Holding the lock until the echo means the next top-up reads a queue that
     * already has these in it, and filters against it.
     */
    suspend fun topUpPartyAutoplay(currentId: String, suggestions: List<Song>): Boolean =
        partyAutoplayLock.withLock {
            withContext(NonCancellable) {
                val party = DesktopListenTogether.state.value
                val waiting = partyUpcomingAfter(party.queue, party.playback, currentId)
                val waitingIds = waiting.mapTo(HashSet()) { it.videoId }
                val room = MAX_QUEUED_AUTOPLAY - waiting.count { it.fromAutoplay }
                val fresh = suggestions.filterNot { it.videoId in waitingIds }.take(room.coerceAtLeast(0))
                if (fresh.isEmpty()) return@withContext true
                DesktopListenTogether.queueAdd(fresh.map { it.toPartyTrack(0L) })
                val added = fresh.first().videoId
                withTimeoutOrNull(PARTY_AUTOPLAY_ECHO_TIMEOUT_MS) {
                    DesktopListenTogether.state.first { state -> state.queue.items.any { it.videoId == added } }
                } != null
            }
        }

    fun loadAutoplaySongs(playFirst: Boolean = false) {
        val current = selectedSong ?: return
        val party = DesktopListenTogether.state.value
        if (!DesktopAutoplay.enabled(party, autoplay) ||
            repeatMode == DesktopRepeatMode.ALL ||
            (party.inParty && DesktopAutoplay.supplierId(party) != party.you?.memberId)
        ) return

        if (dontRepeatSuggestions) sessionSongHistory += current

        // In a party the server's queue is the one being topped up, and this computer's copy of it
        // lags by however long reconcile is held off. Counted from the copy, a batch that had
        // already landed read as missing and the same station went out again.
        val queued = partyAutoplayWaiting(party, current.videoId)
            ?: liveQueue.songs.drop(liveQueue.index + 1).count { it.fromAutoplay }
        val needed = MAX_QUEUED_AUTOPLAY - queued
        if (needed <= 0 && !playFirst) return
        // One request per seed.
        if (!playFirst && autoplaySeed == current.videoId) return
        autoplaySeed = current.videoId

        autoplayJob?.cancel()
        autoplayJob = scope.launch {
            var remaining = needed.coerceAtLeast(1)
            var emptyRefreshesRemaining = 1
            while (isActive) {
                DesktopTrackLog.log("autoplay: building a station from '${current.title}'")
                val at = liveQueue.songs.size
                // What the queue holds — the party's too — plus everything this session has
                // already offered.
                val partyQueue = DesktopListenTogether.state.value
                    .takeIf { it.inParty }?.queue?.items.orEmpty().map { it.toDesktopSong() }
                val suggestions = DesktopAutoplay.tracksFor(
                    existing = if (dontRepeatSuggestions) {
                        liveQueue.songs + partyQueue + sessionSongHistory
                    } else {
                        liveQueue.songs + partyQueue
                    },
                    seedSong = current,
                    limit = remaining,
                ).getOrElse { failure ->
                    DesktopTrackLog.log("autoplay: could not build a station: ${failure.message}")
                    emptyList()
                }
                // The listener may have moved on while the station was being fetched; appending
                // then would attach it to the wrong seed.
                val latestParty = DesktopListenTogether.state.value
                if (selectedSong?.videoId != current.videoId ||
                    !DesktopAutoplay.enabled(latestParty, autoplay) ||
                    (latestParty.inParty && DesktopAutoplay.supplierId(latestParty) != latestParty.you?.memberId)
                ) return@launch
                if (suggestions.isEmpty()) {
                    DesktopTrackLog.log("autoplay: no station came back for '${current.title}'")
                    // Match the phone's bounded recovery: retry once after a short delay, but only
                    // while the current track genuinely has no tail to play next.
                    if (liveQueue.index < 0 || liveQueue.index != liveQueue.songs.lastIndex) return@launch
                    if (emptyRefreshesRemaining-- <= 0) return@launch
                    delay(AUTOPLAY_EMPTY_REFRESH_DELAY_MS)
                    remaining = MAX_QUEUED_AUTOPLAY
                    continue
                }
                // The station carries on from what was playing, so it keeps that queue's origin —
                // Android holds the source on every queue item, not just the ones picked by hand.
                val inherited = current.playbackSource?.let {
                    DesktopQueueSource(it, current.playbackSourceType ?: PlaybackSourceType.QUEUE, current.playbackSourceId)
                }
                val queuedSuggestions = suggestions.map { it.withSource(inherited) }
                if (latestParty.inParty) {
                    // Match the phone: the server owns the party queue. Do not mutate this one
                    // device first; queueAdd is echoed back and all members apply it atomically.
                    val landed = topUpPartyAutoplay(current.videoId, queuedSuggestions)
                    if (!landed) {
                        autoplaySeed = null
                        DesktopTrackLog.log("autoplay: party refused the queue top-up; retry is armed")
                        return@launch
                    }
                    if (playFirst) DesktopListenTogether.next()
                } else {
                    liveQueue = liveQueue.append(queuedSuggestions)
                    saveQueue()
                    // The mix continues from where it was added rather than starting a queue of
                    // its own.
                    if (playFirst) playQueueIndex(at)
                }
                if (dontRepeatSuggestions) sessionSongHistory += suggestions
                DesktopTrackLog.log(
                    "autoplay: queued ${suggestions.size} after '${current.title}'",
                )
                return@launch
            }
        }
    }

    /**
     * Turning AutoPlay on or off, and what that does to the queue.
     *
     * Android runs one path for this — `toggleAutoplayFromNotification` — whether the switch was
     * thrown in the player or anywhere else, and it does more than set a flag. Off drops the
     * suggestions it had already queued, because switching it off is the listener saying they do
     * not want them. On clears the seed first, so the station is fetched again for the track
     * already playing rather than being refused as one this seed has been loaded for.
     */
    fun setAutoplay(enabled: Boolean) {
        if (DesktopListenTogether.state.value.controlsLocked) return
        autoplay = enabled
        persistence.saveBoolean("autoplay", enabled)
        autoplayJob?.cancel()
        autoplayJob = null
        autoplaySeed = null
        if (DesktopListenTogether.state.value.inParty) {
            // As on the phone, the server owns the effective setting and queue while connected.
            // Keep the personal preference for after leaving, but do not trim or top up this one
            // device ahead of the server's state broadcast.
            DesktopListenTogether.setAutoplay(enabled)
            return
        }
        if (enabled) {
            loadAutoplaySongs()
        } else {
            val trimmed = liveQueue.withoutAutoplay()
            if (trimmed !== liveQueue) {
                liveQueue = trimmed
                saveQueue()
            }
        }
    }

    fun playNext() {
        if (DesktopListenTogether.state.value.controlsLocked) return
        when {
            liveQueue.hasNext -> {
                liveQueue = liveQueue.next()
                playCurrent()
            }
            repeatMode == DesktopRepeatMode.ALL && liveQueue.songs.isNotEmpty() -> {
                liveQueue = liveQueue.copy(index = 0)
                playCurrent()
            }
            DesktopAutoplay.enabled(DesktopListenTogether.state.value, autoplay) ->
                loadAutoplaySongs(playFirst = true)
        }
    }

    fun playPrevious() {
        if (DesktopListenTogether.state.value.controlsLocked) return
        val positionMs = playbackEngine.state.value.positionMs

        // After 10 seconds, Previous restarts the current song.
        if (positionMs > BACK_RESTARTS_AFTER_MS) {
            playbackEngine.seekTo(0L)
            partySyncHolder[0]?.onLocalIntent()
            return
        }

        // Within 10 seconds, Previous goes to the previous song in queue.
        if (!liveQueue.hasPrevious) return
        liveQueue = liveQueue.previous()
        playCurrent()
    }

    /**
     * Shuffle rearranges the queue rather than switching playback to a hidden random order, so what
     * the queue shows stays what plays.
     */
    fun setShuffle(enabled: Boolean) {
        if (DesktopListenTogether.state.value.controlsLocked) return
        shuffle = enabled
        persistence.saveBoolean("shuffle", enabled)
        liveQueue = if (enabled) {
            preShuffleOrder = liveQueue.orderKeys()
            liveQueue.shuffledAhead()
        } else {
            liveQueue.inOrderOf(preShuffleOrder).also { preShuffleOrder = emptyList() }
        }
        saveQueue()
        partySyncHolder[0]?.onLocalIntent()
    }

    fun closePlaylistDialogs() {
        overlays.playlistDialog = false
        playlistTarget = null
        overlays.rename = false
        overlays.delete = false
        playlistError = null
        playlistBusy = false
    }

    /** Creates a playlist — on the account when there is one, otherwise here. */
    fun createPlaylist(title: String, privacy: PlaylistPrivacy) {
        val name = title.trim()
        if (name.isBlank()) return
        val seed = playlistTarget
        // A track from another source cannot go in an account playlist, so the playlist made to
        // hold it is one kept here.
        if (!DesktopYouTubeAuth.isSignedIn || (seed != null && !DesktopSearchClient.isVideoId(seed.videoId))) {
            playlists = playlists + DesktopPlaylist(title = name, songs = listOfNotNull(seed))
            persistence.savePlaylists(playlists)
            closePlaylistDialogs()
            return
        }
        playlistBusy = true
        playlistError = null
        scope.launch {
            DesktopSearchClient.createPlaylist(name, privacy, listOfNotNull(seed?.videoId))
                .onSuccess { playlistId ->
                    closePlaylistDialogs()
                    editPlaylistShelf { items ->
                        val card = ShelfItem(
                            title = name,
                            // Only what this request itself establishes: an unseeded playlist gets
                            // a card of just its name rather than a guess at what the feed will
                            // call it.
                            subtitle = if (seed != null) "1 song" else "",
                            thumbnailUrl = seed?.thumbnailUrl,
                            videoId = null,
                            browseId = "VL$playlistId",
                        )
                        // Leads the shelf because it is the newest, which is the order the feed
                        // itself comes in.
                        listOf(card) + items.filterNot { it.browseId == card.browseId }
                    }
                    libraryStale = true
                }
                .onFailure {
                    playlistBusy = false
                    playlistError = it.message ?: "Could not create the playlist"
                }
        }
    }

    fun openPlaylist(playlist: DesktopPlaylist) {
        showCollection(
            DesktopCollection(
                browseId = playlist.id,
                title = playlist.title,
                subtitle = "Playlist • ${playlist.songs.size} songs",
                thumbnailUrl = playlist.songs.firstOrNull()?.thumbnailUrl,
                type = BrowseType.PLAYLIST,
                songs = playlist.songs,
            ),
        )
    }

    fun addToPlaylist(playlist: DesktopPlaylist) {
        val song = playlistTarget ?: return
        playlists = playlists.map { current ->
            if (current.id == playlist.id) current.copy(songs = (current.songs + song).distinctBy(Song::videoId)) else current
        }
        persistence.savePlaylists(playlists)
        playlistTarget = null
    }

    fun addToAccountPlaylist(playlist: UserPlaylist) {
        val song = playlistTarget ?: return
        playlistBusy = true
        playlistError = null
        scope.launch {
            DesktopSearchClient.addToPlaylist(playlist.playlistId, listOf(song.videoId))
                .onSuccess { closePlaylistDialogs() }
                .onFailure {
                    DesktopTrackLog.log("playlist: could not add ${song.videoId}: ${it.message}")
                    playlistBusy = false
                    playlistError = it.message ?: "Could not add to ${playlist.title}"
                }
        }
    }

    playbackEngine = remember {
        DesktopPlaybackEngine(
            onEnded = {
                selectedSong?.let(DesktopScrobbling::onPlaybackEnded)
                if (DesktopSleepTimer.afterTrack.value) {
                    DesktopSleepTimer.cancel()
                } else if (repeatMode == DesktopRepeatMode.ONE) {
                    // Replayed in place. [startSong] makes the track a queue of one, which threw
                    // the rest of the queue away the first time it repeated.
                    val song = selectedSong
                    if (song != null && liveQueue.current?.videoId == song.videoId) {
                        playCurrent()
                    } else {
                        song?.let { startSong(it, true) }
                    }
                } else {
                    playNext()
                }
            },
            onCrossfaded = { song ->
                scope.launch {
                    // The queue moves with the audio. Only the selection used to, which left the
                    // queue on the track that had just finished — so Next "advanced" onto the song
                    // already playing, and every later skip landed one behind.
                    liveQueue = liveQueue.afterHandoffTo(song.videoId)
                    saveQueue()
                    selectedSong = song
                    history = (listOf(song) + history.filterNot { it.videoId == song.videoId }).take(50)
                    persistence.saveHistory(history)
                    DesktopScrobbling.updateNowPlaying(song)
                    partySyncHolder[0]?.onLocalIntent()
                }
            },
        )
    }
    remember(playbackEngine) { com.music.muses.desktop.cast.DesktopCastHub.bind(playbackEngine) } // CAST P21 hook
    val partySync = remember(playbackEngine) {
        DesktopPartySync(
            scope = scope,
            engine = playbackEngine,
            playTrack = { shared, at ->
                // The phone's PartySync.load: the party's running order, standing on its track —
                // so the queue on screen moves with the song rather than keeping the old one as
                // "now playing" and the new one as the first thing still to come.
                val songs = DesktopQueue.adopt(liveQueue.songs, shared.map { it.toDesktopSong() })
                liveQueue = DesktopQueue(songs, at.coerceIn(songs.indices)).trimmed()
                liveQueue.current?.let { song ->
                    selectedSong = song
                    playbackEngine.load(song, playWhenReady = false)
                }
            },
            localQueue = { liveQueue.songs to liveQueue.index },
            applyPartyUpcoming = { upcoming ->
                val aligned = liveQueue.withPartyUpcoming(upcoming.map { it.toDesktopSong() })
                if (aligned !== liveQueue) liveQueue = aligned
            },
            applyPartyAutoplay = { _ ->
                // The party setting overrides the personal preference only while connected. The
                // phone deliberately does not persist it or delete queue rows on this device.
                autoplayJob?.cancel()
                autoplayJob = null
                autoplaySeed = null
            },
            onEnteredParty = {
                if (personalQueueStash == null) {
                    personalQueueStash = liveQueue
                    personalPositionStash = playbackEngine.state.value.positionMs
                    personalPlayingStash = playbackEngine.state.value.isPlaying
                }
            },
            onLeftParty = {
                personalQueueStash?.let { stashed ->
                    liveQueue = stashed
                    selectedSong = stashed.current
                    stashed.current?.let {
                        playbackEngine.load(it, personalPlayingStash, personalPositionStash)
                    }
                    saveQueue()
                }
                personalQueueStash = null
            },
        )
    }
    DisposableEffect(partySync) {
        partySyncHolder[0] = partySync
        partySync.start()
        onDispose {
            partySync.stop()
            if (partySyncHolder[0] === partySync) partySyncHolder[0] = null
        }
    }
    fun togglePlayPauseFromUser() {
        if (partySync.handleLockedPlayPause()) return
        playbackEngine.togglePlayPause()
        partySync.onLocalIntent()
    }
    fun playFromUser() {
        if (DesktopListenTogether.state.value.controlsLocked) {
            if (!playbackEngine.state.value.isPlaying) partySync.handleLockedPlayPause()
            return
        }
        playbackEngine.play()
        partySync.onLocalIntent()
    }
    fun pauseFromUser() {
        if (DesktopListenTogether.state.value.controlsLocked) {
            if (playbackEngine.state.value.isPlaying) partySync.handleLockedPlayPause()
            return
        }
        playbackEngine.pause()
        partySync.onLocalIntent()
    }
    val mprisController = remember(playbackEngine) {
        DesktopMprisController(
            onPlay = ::playFromUser,
            onPause = ::pauseFromUser,
            onPlayPause = ::togglePlayPauseFromUser,
            onNext = ::playNext,
            onPrevious = ::playPrevious,
            onShuffleChanged = { enabled ->
                shuffle = enabled
                persistence.saveBoolean("shuffle", enabled)
            },
            onLoopStatusChanged = { status ->
                repeatMode = when (status) {
                    "Track" -> DesktopRepeatMode.ONE
                    "Playlist" -> DesktopRepeatMode.ALL
                    else -> DesktopRepeatMode.OFF
                }
                persistence.saveString("repeat_mode", repeatMode.name)
            },
            onRateChanged = { value ->
                playbackSpeed = value.toFloat().coerceIn(0.25f, 3.0f)
                persistence.saveString("playback_speed", playbackSpeed.toString())
            },
            onVolumeChanged = { value ->
                volume = value.toFloat().coerceIn(0.0f, 1.0f)
                persistence.saveString("volume", volume.toString())
            },
            onSeek = { positionMs ->
                if (!DesktopListenTogether.state.value.controlsLocked) {
                    playbackEngine.seekTo(positionMs)
                    partySync.onLocalIntent()
                }
            },
        )
    }
    DisposableEffect(mprisController) {
        mprisController.start()
        onDispose { mprisController.stop() }
    }
    // The Windows half of the same idea. Linux has MPRIS above; on Windows this
    // is what the media keys and the volume flyout's card talk to.
    DisposableEffect(playbackEngine) {
        DesktopWindowsMedia.start(
            DesktopWindowsMedia.Controller(
                onPlay = ::playFromUser,
                onPause = ::pauseFromUser,
                onNext = ::playNext,
                onPrevious = ::playPrevious,
                onStop = ::pauseFromUser,
                // The same path as the in-app scrubber and MPRIS's SetPosition: the engine that is
                // playing, the Listen Together lock, and a clamp to the track so a slider dragged
                // to its end cannot ask for a position past it.
                onSeek = { positionMs ->
                    if (!DesktopListenTogether.state.value.controlsLocked) {
                        val duration = playbackEngine.state.value.durationMs
                        playbackEngine.seekTo(
                            if (duration > 0) positionMs.coerceIn(0L, duration) else positionMs.coerceAtLeast(0L),
                        )
                        partySync.onLocalIntent()
                    }
                },
            ),
        )
        onDispose { DesktopWindowsMedia.stop() }
    }

    LaunchedEffect(playbackSpeed) { playbackEngine.setPlaybackSpeed(playbackSpeed) }
    LaunchedEffect(volume, voiceDucked) {
        playbackEngine.setVolume(volume * if (voiceDucked) 0.22f else 1f)
    }
    LaunchedEffect(audioQuality) { playbackEngine.setAudioQuality(audioQuality.name) }
    LaunchedEffect(automixPerformance) {
        playbackEngine.setAutomixPerformance(automixPerformance)
    }
    LaunchedEffect(automixBars, mixAlbumTracks) { // BC3 hook
        playbackEngine.setAutoMixBars(automixBars)
        playbackEngine.setMixAlbumTracks(mixAlbumTracks)
    }
    // Every one of the seven settings renders the same curve, so they are collected together
    // rather than destructured — seven sources of one tuning is seven chances to read them in the
    // wrong order.
    val eqEnabled by DesktopEqualizerSettings.enabled.collectAsState()
    val eqMode by DesktopEqualizerSettings.mode.collectAsState()
    val eqToneX by DesktopEqualizerSettings.toneX.collectAsState()
    val eqToneY by DesktopEqualizerSettings.toneY.collectAsState()
    val eqFocused by DesktopEqualizerSettings.focused.collectAsState()
    val eqBalance by DesktopEqualizerSettings.balance.collectAsState()
    val eqBands by DesktopEqualizerSettings.bands.collectAsState()
    LaunchedEffect(eqEnabled, eqMode, eqToneX, eqToneY, eqFocused, eqBalance, eqBands) {
        playbackEngine.setEqualizer(eqEnabled, DesktopEqualizerSettings.curve(), eqBalance)
    }
    LaunchedEffect(spatialAudio, skipSilence, outputPrecision) {
        playbackEngine.setSpatialAudio(spatialAudio)
        playbackEngine.setSkipSilence(skipSilence)
        playbackEngine.setOutputPrecision(outputPrecision)
    }
    // Not while listening together, exactly as on the phone: a blend starts the next track early,
    // by a length this computer decides from its own copy of the audio, so every member would begin
    // the next song at a different moment and be dragged back by a correcting seek. The transition a
    // party shares is the plain one. The settings themselves are left alone and come back after.
    val inParty = partyState.inParty
    val karaokeOn by DesktopKaraokeSettings.enabled.collectAsState() // BC4 hook: AutoMix and crossfade pause under Karaoke.
    LaunchedEffect(karaokeOn) {
        com.music.muses.ui.player.PlayerExtras.karaokeOn = karaokeOn
        com.music.muses.ui.player.PlayerExtras.onToggleKaraoke = { DesktopKaraokeSettings.setEnabled(!DesktopKaraokeSettings.enabled.value) }
    }
    LaunchedEffect(automix, crossfadeSeconds, inParty, karaokeOn, audioQuality, selectedSong?.videoId, queue, liveQueue.index, shuffle, repeatMode) {
        playbackEngine.setAutomixEnabled(automix && !inParty && !karaokeOn)
        playbackEngine.setCrossfadeSeconds(if (inParty || karaokeOn) 0 else crossfadeSeconds)
        // Exactly what Next would play, so a crossfade can never blend into anything else. Shuffle
        // is already the queue's order; picking "the first track that is not this one" under it
        // blended into a song from history whenever the current one was not at the top.
        // Repeat-one prepares nothing: the track ends and [onEnded] starts it again, rather than
        // blending into the next one.
        val next = selectedSong
            ?.takeIf { repeatMode != DesktopRepeatMode.ONE }
            ?.let { liveQueue.followingFor(it.videoId, repeatAll = repeatMode == DesktopRepeatMode.ALL) }
        playbackEngine.prepareNext(next)
    }
    // Topped up on every track change, the way Android does it, rather than only once the queue has
    // run dry.
    LaunchedEffect(selectedSong?.videoId, autoplay, repeatMode) {
        loadAutoplaySongs()
    }
    val partyAutoplaySupplier = DesktopAutoplay.supplierId(partyState)
    LaunchedEffect(
        partyState.code,
        partyState.playback.autoplayEnabled,
        partyAutoplaySupplier,
    ) {
        if (partyState.inParty &&
            partyState.playback.autoplayEnabled &&
            partyAutoplaySupplier == partyState.you?.memberId
        ) {
            autoplayJob?.cancel()
            autoplayJob = null
            autoplaySeed = null
            loadAutoplaySongs()
        }
    }
    LaunchedEffect(liveQueue.songs.size, liveQueue.index, partyState.queue.seq) {
        val currentId = selectedSong?.videoId
        val shouldRefresh = DesktopAutoplay.queueNeedsRefresh(
            enabled = DesktopAutoplay.enabled(partyState, autoplay),
            repeatAll = repeatMode == DesktopRepeatMode.ALL,
            currentIndex = liveQueue.index,
            itemCount = liveQueue.songs.size,
            loadInProgress = autoplayJob?.isActive == true,
        )
        // Only re-arm a seed that has already been attempted. The track-change effect above owns
        // the initial load; this effect owns later local or server queue edits that expose a tail.
        if (shouldRefresh && currentId != null && autoplaySeed == currentId) {
            autoplayJob = null
            autoplaySeed = null
            loadAutoplaySongs()
        }
    }
    // SLEEP FADE P23 hook: fades the last 30 s of a timed sleep timer, pauses, restores the volume.
    DesktopSleepFadeEffect(
        engine = playbackEngine,
        trackKey = selectedSong?.videoId,
        userVolume = { volume * if (voiceDucked) 0.22f else 1f },
    )
    val playback by remember(playbackEngine) { playbackEngine.state.atUiRate() }
        .collectAsState(playbackEngine.state.value)
    SideEffect { DesktopArtTransition.playerOpenFlag.value = overlays.nowPlaying }
    // Artwork transition: audio finished loading (isLoading true -> false). Never gates playback.
    var artWasLoading by remember { mutableStateOf(false) }
    LaunchedEffect(playback.isLoading, playback.song?.videoId) {
        val id = playback.song?.videoId
        if (artWasLoading && !playback.isLoading && id != null) DesktopArtTransition.audioReady(id)
        artWasLoading = playback.isLoading
    }

    // The shared player reads the playhead off this one object, and only where it
    // draws it — see PlaybackPosition — so a tick never recomposes the player.
    val playerPosition = remember { PlaybackPosition() }
    LaunchedEffect(playbackEngine) {
        playbackEngine.state.collect {
            // The audio thread's own timestamp, not this collector's: it runs on the UI thread and
            // gets to a reading as late as the UI is busy.
            playerPosition.report(it.positionMs, it.positionSampledAtNanos)
            playerPosition.seeks = it.seeks
            playerPosition.advancing = !it.awaitingAudio
        }
    }

    // Lyrics and motion artwork follow whatever is *playing*, not whatever page happens to be open.
    // This is where Android keeps it — `MainActivity`, keyed on the player's own track — so the
    // lookup starts the moment a track does and the panel is already populated by the time anyone
    // opens the player. Run from the player page instead, nothing was fetched until it was opened,
    // and a track half a minute in then showed a skeleton and arrived mid-song.
    var lyrics by remember { mutableStateOf<DesktopLyrics?>(null) }
    // The provider picked for this track in the player's lyrics drawer, if any.
    var lyricsOnly by remember(selectedSong?.videoId) { mutableStateOf<String?>(null) }
    var lyricsLoading by remember { mutableStateOf(false) }
    DesktopPreloadNext(
        next = liveQueue.upcoming.take(2),
        ready = playback.isPlaying && !playback.isLoading && !playback.awaitingAudio && !lyricsLoading,
        quality = audioQuality.name,
    )
    var lyricsError by remember { mutableStateOf<String?>(null) }
    var canvas by remember { mutableStateOf<DesktopCanvasArtwork?>(null) }

    // The length the lyrics are matched on, taken once per track. A better rendition swapped in
    // mid-song reports its own, slightly different length — or none, for a manifest — and keyed
    // on the live duration, every such upgrade threw away the lyrics on screen and fetched them
    // all over again. Only the playing track's own report counts: right after a skip, [playback]
    // still describes the track before.
    var lyricsLengthMs by remember(selectedSong?.videoId) { mutableStateOf(0L) }
    val playingLengthMs = playback.durationMs.takeIf { playback.song?.videoId == selectedSong?.videoId } ?: 0L
    LaunchedEffect(selectedSong?.videoId, playingLengthMs > 0L) {
        if (lyricsLengthMs <= 0L && playingLengthMs > 0L) lyricsLengthMs = playingLengthMs
    }

    // Keyed on the duration too: it lands a beat after the track, and a database match needs it,
    // so looking up against a length of zero would settle on the wrong recording.
    LaunchedEffect(
        selectedSong?.videoId,
        lyricsLengthMs,
        syncedLyrics,
        prioritizeSyllables,
        lyricsOn,
        lyricsOrder,
        lyricsOnly,
    ) {
        val current = selectedSong
        lyrics = null
        lyricsError = null
        if (current == null) {
            lyricsLoading = false
            return@LaunchedEffect
        }
        if (!syncedLyrics) {
            lyricsError = "Synced lyrics are switched off"
            lyricsLoading = false
            return@LaunchedEffect
        }
        // A length is what a database match is made on, and it lands a beat after the track. Looking
        // up without one would settle on whichever recording shares the name — so this waits, the
        // same way Android's `loadLyrics` turns the call away until a duration exists.
        val length = lyricsLengthMs.takeIf { it > 0L } ?: current.durationMillis()
        if (length <= 0L) {
            lyricsLoading = true
            return@LaunchedEffect
        }
        lyricsLoading = true
        DesktopLyricsClient.lookup(current, length, only = lyricsOnly).fold(
            onSuccess = {
                lyrics = it
                DesktopDeskLyrics.share(current.videoId, it) // DESKLYRICS DL1 hook
            },
            onFailure = { lyricsError = it.message ?: "Lyrics unavailable" },
        )
        lyricsLoading = false
    }

    LaunchedEffect(selectedSong?.videoId, animatedCanvas) {
        val current = selectedSong
        if (current == null || !animatedCanvas) {
            canvas = null
            return@LaunchedEffect
        }
        // Paint what is already known before waiting on anything: re-opening the player on a track
        // resolved a minute ago should not go dark on its way back to the same clip.
        canvas = DesktopCanvasClient.cached(current)
        canvas = withContext(Dispatchers.IO) { DesktopCanvasClient.lookup(current) }
    }

    // TRAY FIX: MPRIS, Last.fm, Windows media controls, Discord and the tray now report from one
    // frame-independent collector further down (see "reportPlayback"); effects keyed on
    // `playback` here only re-ran on recomposition, which stops while the window is hidden.
    // Refetched on opening the page rather than cached for the session: the
    // point of it is that something played elsewhere shows up here.
    LaunchedEffect(destination, youtubeSignedIn, sessionRevision) {
        if (destination != DesktopDestination.HISTORY || !youtubeSignedIn) return@LaunchedEffect
        DesktopSearchClient.history().onSuccess { remoteHistory = it }
    }
    LaunchedEffect(selectedSong?.videoId, overlays.nowPlaying) {
        trackLinks = null
        val current = selectedSong ?: return@LaunchedEffect
        // Only while the player is up, so playing from the mini player costs
        // nothing, and only when something is actually missing.
        if (!overlays.nowPlaying) return@LaunchedEffect
        if (current.artistId != null && current.albumId != null) return@LaunchedEffect
        trackLinks = DesktopSearchClient.trackLinks(current.videoId).getOrNull()
    }
    // Keyed on the same things, plus the rate: Discord counts the bar down on
    // its own clock, so only a change to what it was told is worth another push.
    // The account's own history on YouTube Music, which is what the home feed is built out of.
    DisposableEffect(playback.song?.videoId) {
        val previous = playbackEngine.state.value.positionMs / 1_000
        onDispose { DesktopPlaybackTracker.onTrackChanged(previous) }
    }
    LaunchedEffect(playback.song?.videoId, playback.isPlaying) {
        val songId = playback.song?.videoId ?: return@LaunchedEffect
        if (!playback.isPlaying) return@LaunchedEffect
        DesktopPlaybackTracker.onPlaying(songId)
        while (currentCoroutineContext().isActive) {
            delay(HISTORY_SAMPLE_MS)
            val snapshot = playbackEngine.state.value
            if (snapshot.song?.videoId != songId) break
            DesktopPlaybackTracker.onProgress(songId, snapshot.positionMs / 1_000)
        }
    }
    LaunchedEffect(playback.song?.videoId, playback.isPlaying) {
        val songId = playback.song?.videoId ?: return@LaunchedEffect
        if (!playback.isPlaying) return@LaunchedEffect
        var previousPosition = playback.positionMs
        var countedAsPlay = songId in statsCountedSongs
        while (currentCoroutineContext().isActive) {
            delay(STATS_SAMPLE_MS)
            val snapshot = playbackEngine.state.value
            if (!snapshot.isPlaying || snapshot.song?.videoId != songId) break
            val position = snapshot.positionMs
            val delta = (position - previousPosition).takeIf { it in 1L..STATS_MAX_DELTA_MS } ?: 0L
            if (delta > 0L) {
                val threshold = snapshot.durationMs.takeIf { it > 0L }?.let { minOf(it / 2L, SCROBBLE_THRESHOLD_MS) }
                    ?: SCROBBLE_THRESHOLD_MS
                val reachedThreshold = !countedAsPlay && position >= threshold
                DesktopListeningStats.record(snapshot.song, delta, reachedThreshold)
                if (reachedThreshold) {
                    countedAsPlay = true
                    statsCountedSongs = statsCountedSongs + songId
                }
                statsRevision++
            }
            previousPosition = position
        }
    }
    LaunchedEffect(statsRevision) {
        replaySummary = withContext(Dispatchers.IO) { DesktopListeningStats.summary(replayPeriod) }
    }
    DisposableEffect(playbackEngine) {
        onDispose { playbackEngine.release() }
    }

    /** Opens an artist's page, from a card, a search row or the player's credit. */
    fun openArtist(browseId: String, name: String) {
        val target = DesktopArtistTarget(browseId, name)
        if (openedArtist == target && artistState is UiState.Success) return
        openedCollection = null
        overlays.replay = false
        overlays.settingsPage = null
        openedArtist = target
        artistState = UiState.Loading
        artistReloads++
    }

    /**
     * The "…" menu for one row, wherever it is drawn.
     *
     * Built once so a row on Downloads or Local Music offers what the player's own "…" offers —
     * Android opens the same `SongActionsSheet` from every one of them.
     */
    fun songActionsFor(song: Song) = DesktopSongActions(
        signedIn = youtubeSignedIn,
        disliked = song.videoId in dislikedIds,
        downloaded = downloads.any { it.videoId == song.videoId },
        downloadInProgress = song.videoId in downloadInProgress,
        sleepTimerMinutes = sleepTimerMinutes,
        sleepAfterTrack = sleepAfterTrack,
        onToggleDislike = ::toggleDislike,
        onAddToPlaylist = { playlistTarget = it },
        onDownload = ::downloadSong,
        onRemoveDownload = ::removeDownload,
        onStartRadio = ::startRadio,
        onPlayNext = ::playNext,
        onAddToQueue = ::addToQueue,
        onOpenAlbum = ::openAlbum,
        onOpenArtist = { id -> openArtist(id, song.artist) },
        onSleepTimer = { minutes ->
            if (minutes == null) DesktopSleepTimer.cancel() else DesktopSleepTimer.start(minutes)
        },
        onSleepAfterTrack = { DesktopSleepTimer.startAfterTrack() },
        onShare = ::shareSong,
    )

    /** The "…" a song row hangs off, built the same way on every page that offers one. */
    @Composable
    fun songMenu(song: Song) = DesktopSongMenuAnchor(
        song = song,
        liked = song.videoId in likedIds,
        actions = songActionsFor(song),
        onToggleLike = { toggleLike(song) },
        onRevertToOriginal = null,
        onUpgradeQuality = null,
    )

    /** UI U1 hook: the same menu as [songMenu], opened by a right-click instead of the "…" button. */
    @Composable
    fun songContextMenu(song: Song, open: Boolean, onDismiss: () -> Unit) {
        if (open) DesktopSongMenuFor(
            song = song,
            liked = song.videoId in likedIds,
            actions = songActionsFor(song),
            onToggleLike = { toggleLike(song) },
            onRevertToOriginal = null,
            onUpgradeQuality = null,
            onDismiss = onDismiss,
        )
    }

    /** Replay counts artists by name, so the page has to be found from the name alone. */
    fun openArtistByName(name: String) {
        scope.launch {
            val match = DesktopSearchClient.search(name, SearchFilter.ARTISTS)
                .getOrDefault(emptyList())
                .filterIsInstance<SearchResult.Browse>()
                .map { it.item }
                .firstOrNull { it.browseId.isNotBlank() }
                ?: return@launch
            openArtist(match.browseId, match.title)
        }
    }

    LaunchedEffect(openedArtist, artistReloads) {
        val target = openedArtist ?: return@LaunchedEffect
        if (artistState !is UiState.Loading) return@LaunchedEffect
        DesktopSearchClient.artistPage(target.browseId).fold(
            onSuccess = { artistState = UiState.Success(it) },
            onFailure = { artistState = UiState.Error(it.message ?: "Could not open ${target.name}") },
        )
    }

    fun toggleSubscription(subscription: SubscriptionState) {
        val target = openedArtist ?: return
        val next = !subscription.subscribed
        // Painted before the network answers and put back if it refuses.
        artistState = (artistState as? UiState.Success)?.let { current ->
            UiState.Success(current.data.copy(subscription = subscription.copy(subscribed = next)))
        } ?: artistState
        scope.launch {
            DesktopSearchClient.setSubscribed(subscription.channelId, next).onFailure { failure ->
                DesktopTrackLog.log("subscription: ${target.name} failed: ${failure.message}")
                artistState = (artistState as? UiState.Success)?.let { current ->
                    UiState.Success(current.data.copy(subscription = subscription))
                } ?: artistState
            }
        }
    }

    /** A search hit or a recent search that is a page: an artist's own, or a collection's. */
    fun openBrowseItem(item: BrowseItem) {
        if (item.type == BrowseType.ARTIST) {
            openArtist(item.browseId, item.title)
        } else {
            openCollection(item.browseId, item)
        }
    }

    fun openShelfItem(item: ShelfItem, shelfTitle: String? = null) {
        val videoId = item.videoId
        val browseId = item.browseId
        when {
            videoId != null -> {
                val source = shelfTitle?.let { DesktopQueueSource(it, PlaybackSourceType.HOME) }
                playSong(item.toSong(), source = source)
            }
            // An artist is a page of its own, not a list of tracks with a photograph on top.
            browseTypeOf(browseId.orEmpty()) == BrowseType.ARTIST ->
                openArtist(browseId!!, item.title)
            browseId != null -> openCollection(
                browseId = browseId,
                fallback = BrowseItem(
                    browseId = browseId,
                    title = item.title,
                    subtitle = item.subtitle,
                    thumbnailUrl = item.thumbnailUrl,
                    type = BrowseType.OTHER,
                ),
            )
        }
    }

    fun openMenu(song: Song) = pageMenu(song)

    /** What the phone records for a search hit: the thing picked, not the words typed to find it. */
    fun recordSongSearch(song: Song) = DesktopSearchHistory.record(
        SearchHistoryEntity(
            id = song.videoId,
            title = song.title,
            subtitle = song.artist,
            artworkUrl = song.thumbnailUrl,
            entityType = EntityType.TRACK,
        ),
    )

    fun recordBrowseSearch(item: BrowseItem) = DesktopSearchHistory.record(
        SearchHistoryEntity(
            id = item.browseId,
            title = item.title,
            subtitle = item.subtitle,
            artworkUrl = item.thumbnailUrl,
            entityType = when (item.type) {
                BrowseType.ALBUM -> EntityType.ALBUM
                BrowseType.ARTIST -> EntityType.ARTIST
                BrowseType.PLAYLIST -> EntityType.PLAYLIST
                else -> EntityType.TRACK
            },
        ),
    )

    /** Typing, from the page's field or the sidebar's: the typeahead follows, and an empty field goes back to recents. */
    fun editQuery(text: String) {
        query = text
        searchTyping = true
        if (text.isBlank()) {
            searchCommitted = false
            searchRows = emptyList()
            searchError = null
        }
    }

    fun search() {
        if (query.isBlank() || searchLoading) return
        overlays.settingsPage = null
        destination = DesktopDestination.SEARCH
        searchTyping = false
        searchSuggestions = emptyList()
        // Submitting is picking the first track the typeahead offered, as on the phone — or, with
        // none, the first the results bring back.
        val typedHit = searchTypeahead.firstNotNullOfOrNull { row ->
            when (row) {
                is SearchResult.TopTrack -> row.song
                is SearchResult.Track -> row.song
                else -> null
            }
        }
        typedHit?.let(::recordSongSearch)
        searchCommitted = true
        searchScrollReset++
        searchLoading = true
        searchError = null
        scope.launch {
            try {
                DesktopMusicSources.search(query, searchFilter, anonymous = false).fold( // SEARCH ANON P24: explicit submit is recorded
                    onSuccess = { rows ->
                        searchRows = rows
                        if (typedHit == null) {
                            rows.firstNotNullOfOrNull { row ->
                                when (row) {
                                    is SearchResult.TopTrack -> row.song
                                    is SearchResult.Track -> row.song
                                    else -> null
                                }
                            }?.let(::recordSongSearch)
                        }
                    },
                    onFailure = { searchError = it.message ?: "Search failed" },
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Throwable) {
                searchError = failure.message ?: "Search failed"
            } finally {
                // OBS and other desktop capture tools can briefly interrupt focus/coroutines.
                searchLoading = false
            }
        }
    }

    /** The typeahead, one request behind the keystrokes rather than one per. */
    LaunchedEffect(query, searchTyping) {
        if (!searchTyping || query.isBlank()) {
            searchSuggestions = emptyList()
            return@LaunchedEffect
        }
        delay(SUGGESTION_DEBOUNCE_MS)
        DesktopSearchClient.searchSuggestions(query)
            .onSuccess { if (searchTyping) searchSuggestions = it }
            .onFailure { searchSuggestions = emptyList() }
    }

    // Its own pass, on its own delay: a search costs far more than a completion, so it waits for a
    // longer pause in the typing rather than riding the same one.
    LaunchedEffect(query, searchTyping) {
        if (!searchTyping || query.isBlank()) {
            searchTypeahead = emptyList()
            return@LaunchedEffect
        }
        delay(TYPEAHEAD_MEDIA_DEBOUNCE_MS)
        DesktopSearchClient.searchTypeahead(query)
            .onSuccess { if (searchTyping) searchTypeahead = it.take(TYPEAHEAD_MEDIA_LIMIT) }
            .onFailure { searchTypeahead = emptyList() }
    }

    fun runSearch(term: String) {
        query = term
        searchTyping = false
        searchSuggestions = emptyList()
        searchTypeahead = emptyList()
        search()
    }

    fun selectDestination(next: DesktopDestination) {
        if (next == DesktopDestination.LIBRARY && libraryStale) {
            libraryStale = false
            reloadLibrary()
        }
        openedArtist = null
        openedCollection = null
        overlays.replay = false
        overlays.settingsPage = null
        selectedMoodGenre = null
        libraryShowAll = null
        if (next == DesktopDestination.SEARCH) searchFocusRequested = true
        destination = next
    }

    // Settings' search and scroll outlive a visit to one of its pages, and start over each time
    // Settings itself is opened.
    var settingsSession by remember { mutableStateOf(0) }
    var settingsQuery by remember(settingsSession) { mutableStateOf("") }
    val settingsListState = remember(settingsSession) { LazyListState() }

    /** Settings in place of the page — from the sidebar, the account switcher or the tray. */
    fun openSettings() {
        overlays.nowPlaying = false
        if (overlays.settingsPage == null) settingsSession++
        overlays.settingsPage = DesktopSettingsPage.MAIN
    }

    /** The Library's folder rows: the two folders this computer has. */
    val libraryLinks = remember {
        listOf(
            LibraryLink(
                item = ShelfItem(
                    title = DesktopStrings["downloads", "Downloads"],
                    subtitle = DesktopStrings["downloaded_songs", "Downloaded songs"],
                    thumbnailUrl = null,
                    videoId = null,
                    browseId = LOCAL_DOWNLOADS_ID,
                ),
                icon = Icons.Rounded.Download,
            ),
            LibraryLink(
                item = ShelfItem(
                    title = DesktopStrings["local_music", "Local Music"],
                    subtitle = DesktopStrings["d_audio_files_on_this_computer", "Audio files on this computer"],
                    thumbnailUrl = null,
                    videoId = null,
                    browseId = LOCAL_MUSIC_ID,
                ),
                icon = Icons.Rounded.Folder,
            ),
        )
    }

    /**
     * The Library's "On device" shelf: the playlists kept on this computer rather than on the
     * account — the desktop's counterpart of the phone's downloaded releases, and like them
     * reachable from nowhere else.
     */
    val libraryDeviceItems = remember(playlists) {
        playlists.map { playlist ->
            ShelfItem(
                title = playlist.title,
                subtitle = "Playlist • ${playlist.songs.size} songs",
                thumbnailUrl = playlist.songs.firstOrNull()?.thumbnailUrl,
                videoId = null,
                browseId = LOCAL_PLAYLIST_PREFIX + playlist.id,
            )
        }
    }

    /** A Library card: a folder is a page of this app's, a local playlist is opened from here. */
    /** UI U2 hook: pin or unpin a playlist card, keeping the choice across restarts. */
    fun togglePlaylistPin(item: ShelfItem) {
        val id = item.browseId ?: return
        pinnedPlaylistIds = DesktopPlaylistPins.toggle(pinnedPlaylistIds, id)
        persistence.saveString(DesktopPlaylistPins.KEY, DesktopPlaylistPins.encode(pinnedPlaylistIds))
    }

    /** UI U2 hook: whether a Library card is a playlist the menu applies to. */
    fun isPlaylistCard(item: ShelfItem): Boolean {
        val id = item.browseId ?: return false
        return item.videoId == null && (id.startsWith(LOCAL_PLAYLIST_PREFIX) || browseTypeOf(id) == BrowseType.PLAYLIST)
    }

    fun openLibraryItem(item: ShelfItem) {
        val browseId = item.browseId.orEmpty()
        when {
            browseId == LOCAL_DOWNLOADS_ID -> selectDestination(DesktopDestination.DOWNLOADS)
            browseId == LOCAL_MUSIC_ID -> selectDestination(DesktopDestination.LOCAL_MUSIC)
            browseId.startsWith(LOCAL_PLAYLIST_PREFIX) ->
                playlists.firstOrNull { it.id == browseId.removePrefix(LOCAL_PLAYLIST_PREFIX) }?.let(::openPlaylist)
            else -> openShelfItem(item)
        }
    }

    /** UI U2 hook: opens the playlist and runs [action] on it once its songs have arrived. */
    fun runPlaylistAction(item: ShelfItem, action: DesktopPlaylistAction) {
        val id = item.browseId ?: return
        pendingPlaylistAction = id to action
        openLibraryItem(item)
    }

    // UI U2 hook: runs the playlist menu's action when the opened page is the one it was asked on.
    LaunchedEffect(openedCollection, pendingPlaylistAction) {
        val (wanted, action) = pendingPlaylistAction ?: return@LaunchedEffect
        val page = openedCollection?.takeIf { !it.loading } ?: return@LaunchedEffect
        fun norm(id: String) = id.removePrefix(LOCAL_PLAYLIST_PREFIX).removePrefix("VL")
        if (norm(page.browseId) != norm(wanted)) return@LaunchedEffect
        pendingPlaylistAction = null
        when (action) {
            DesktopPlaylistAction.PLAY -> playSongs(page.songs, 0, collectionSource(page))
            DesktopPlaylistAction.SHUFFLE -> playSongs(page.songs.shuffled(), 0, collectionSource(page))
            DesktopPlaylistAction.PLAY_NEXT -> page.songs.asReversed().forEach { enqueue(it, next = true) }
            DesktopPlaylistAction.ADD_TO_QUEUE -> page.songs.forEach { enqueue(it, next = false) }
            DesktopPlaylistAction.RENAME -> overlays.rename = true
            DesktopPlaylistAction.DELETE -> overlays.delete = true
        }
    }

    /**
     * Adds shelves to the page as they arrive, skipping any heading already on it and any shelf
     * that repeats one's releases — the phone's `publishHomeShelves`. Recently Played is
     * [prepend]ed and replaces any stale copy the core feed carried.
     */
    fun publishHomeShelves(shelves: List<HomeShelf>, prepend: Boolean = false) {
        val existing = (homeState as? UiState.Success)?.data.orEmpty()
        if (prepend) {
            val replacing = shelves.map { it.title.lowercase() }.toSet()
            homeSeenTitles.addAll(replacing)
            homeState = UiState.Success(shelves + existing.filterNot { it.title.lowercase() in replacing })
            return
        }
        val added = shelves.withoutRepeatsOf(existing)
            .filter { it.items.isNotEmpty() && homeSeenTitles.add(it.title.lowercase()) }
        if (added.isNotEmpty()) homeState = UiState.Success(existing + added)
    }

    // Plays from other devices: re-read the account's history while the app is open, and at
    // once when the window regains focus. A failed read keeps what is already on screen.
    val historyWindowFocused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(youtubeSignedIn, sessionRevision, historyWindowFocused, destination == DesktopDestination.HISTORY) {
        while (youtubeSignedIn && youtubeSourceEnabled) {
            if (destination == DesktopDestination.HISTORY) {
                DesktopSearchClient.history().onSuccess { remoteHistory = it }
            }
            val generation = homeGeneration
            YtMusicRepository.homeRecentlyPlayed().onSuccess { shelf ->
                if (shelf != null && generation == homeGeneration && homeState is UiState.Success) {
                    publishHomeShelves(listOf(shelf), prepend = true)
                }
            }
            delay(if (historyWindowFocused) 30_000L else 90_000L)
        }
    }

    /**
     * The phone's Home: the core feed, the account's own Recently Played at its head, and the
     * supplementary browse feeds, all asked for at once and laid down as each lands. Signed out
     * there is no Recently Played to ask for, which is also how the phone has it.
     */
    fun loadHome() {
        if (!youtubeSourceEnabled) {
            homeState = UiState.Error("YouTube Music is disabled")
            return
        }
        val generation = ++homeGeneration
        val signedIn = DesktopYouTubeAuth.isSignedIn
        homeIdentity = "$signedIn/${DesktopAccounts.activeAccountId()}"
        homeState = UiState.Loading
        homeContinuation = null
        homeSeenTitles.clear()
        homeLoadingMore = false
        homeRecentsLoading = signedIn
        scope.launch {
            launch {
                DesktopSearchClient.home().fold(
                    onSuccess = { feed ->
                        if (generation != homeGeneration) return@fold
                        homeContinuation = feed.continuation
                        publishHomeShelves(feed.shelves)
                    },
                    onFailure = {
                        if (generation == homeGeneration && homeState !is UiState.Success) {
                            homeState = UiState.Error(it.message ?: "Could not load Home")
                        }
                    },
                )
            }
            if (signedIn) {
                launch {
                    YtMusicRepository.homeRecentlyPlayed()
                        .onSuccess { shelf ->
                            if (generation != homeGeneration) return@onSuccess
                            homeRecentsLoading = false
                            shelf?.let { publishHomeShelves(listOf(it), prepend = true) }
                        }
                        .onFailure { if (generation == homeGeneration) homeRecentsLoading = false }
                }
            }
            DesktopSearchClient.HOME_SUPPLEMENT_BROWSE_IDS.forEach { browseId ->
                launch {
                    DesktopSearchClient.homeSupplement(browseId).onSuccess { shelves ->
                        if (generation == homeGeneration) publishHomeShelves(shelves)
                    }
                }
            }
        }
    }

    /** The next page of the core feed, as the list nears its end; a no-op once it has run dry. */
    fun loadMoreHome() {
        val token = homeContinuation ?: return
        if (homeLoadingMore || homeState !is UiState.Success) return
        val generation = homeGeneration
        homeLoadingMore = true
        scope.launch {
            DesktopSearchClient.moreHome(token).fold(
                onSuccess = { feed ->
                    if (generation != homeGeneration) return@fold
                    val before = homeSeenTitles.size
                    publishHomeShelves(feed.shelves)
                    // A page with nothing new is the feed looping back on itself, not running dry.
                    homeContinuation = feed.continuation.takeIf { homeSeenTitles.size > before }
                },
                onFailure = { homeContinuation = null },
            )
            homeLoadingMore = false
        }
    }

    // The tray icon speaks StatusNotifierItem rather than going through AWT, which only implements
    // the XEmbed tray a Wayland session does not have.
    val tray = remember {
        DesktopStatusNotifierController(
            // Clicking the icon is how the window comes back once it has been closed to the tray,
            // so it has to raise the window before it does anything inside it.
            onActivate = {
                DesktopWindowVisibility.show()
                overlays.nowPlaying = true
            },
            onPlayPause = { if (selectedSong != null) togglePlayPauseFromUser() },
        )
    }
    DisposableEffect(tray, trayIconEnabled) {
        if (trayIconEnabled) tray.start()
        onDispose { tray.stop() }
    }
    // Deliberately not a key on the effect above.
    DisposableEffect(trayIconEnabled, closeToTray) {
        // The listener's choice, with the tray as its precondition: hiding with no tray to come
        // back from leaves an audible process and no window.
        DesktopWindowVisibility.keepRunningWhenClosed = trayIconEnabled && closeToTray
        onDispose { DesktopWindowVisibility.keepRunningWhenClosed = false }
    }
    LaunchedEffect(tray, trayIconEnabled) {
        if (!trayIconEnabled) return@LaunchedEffect
        // The logo travels to the tray as pixels: a themed icon name would be whatever the user's
        // theme draws for a generic music player.
        runCatching { Res.readBytes("drawable/logo.png") }.onSuccess(tray::setIcon)
    }
    LaunchedEffect(tray) {
        DesktopTrayMenu.bind(
            onPlayPause = { if (selectedSong != null) togglePlayPauseFromUser() },
            onNext = ::playNext,
            onPrevious = ::playPrevious,
            onOpenPlayer = {
                DesktopWindowVisibility.show()
                overlays.nowPlaying = true
            },
            onOpenSettings = {
                DesktopWindowVisibility.show()
                openSettings()
            },
            onQuit = {
                // Native work first: the audio thread and the media controls are inside FFmpeg,
                // WASAPI and WinRT, and exitProcess would unload those libraries under them.
                playbackEngine.shutdown()
                DesktopWindowsMedia.stop()
                exitProcess(0)
            },
        )
    }
    // TRAY FIX (reportPlayback): everything that tells the outside world what is playing. A
    // compose-keyed LaunchedEffect only re-runs when the composition recomposes, and a window that
    // is hidden (closed to the tray, or the side panel slid away) draws no frames, so it never
    // does: Windows' media card, MPRIS, Discord, Last.fm and the tray went stale until the window
    // came back. This collects the engine's own state flow and the three settings instead, which
    // needs no frame clock, and pushes only what changed.
    LaunchedEffect(playbackEngine, mprisController, tray) {
        var lastMpris: List<Any?>? = null
        var lastScrobble: List<Any?>? = null
        var lastSmtc: List<Any?>? = null
        var lastDiscord: List<Any?>? = null
        var lastTray: List<Any?>? = null
        combine(
            playbackEngine.state,
            snapshotFlow { Triple(shuffle, repeatMode, playbackSpeed) },
            snapshotFlow { selectedSong },
        ) { engine, options, picked -> Triple(engine, options, picked) }
            .collect { (engine, options, picked) ->
                val (shuffleNow, repeatNow, speedNow) = options
                val videoId = engine.song?.videoId
                val mprisKey = listOf(
                    videoId, engine.isPlaying, engine.durationMs, engine.volume, engine.error,
                    shuffleNow, repeatNow, speedNow,
                )
                if (mprisKey != lastMpris) {
                    lastMpris = mprisKey
                    mprisController.update(
                        playback = engine,
                        shuffle = shuffleNow,
                        loopStatus = when (repeatNow) {
                            DesktopRepeatMode.OFF -> "None"
                            DesktopRepeatMode.ALL -> "Playlist"
                            DesktopRepeatMode.ONE -> "Track"
                        },
                        rate = speedNow.toDouble(),
                    )
                }
                val scrobbleKey = listOf(videoId, engine.isPlaying, engine.durationMs)
                if (scrobbleKey != lastScrobble) {
                    lastScrobble = scrobbleKey
                    DesktopScrobbling.onPlaybackStateChanged(engine)
                }
                // Keyed on [seeks] as well: Windows extrapolates the position from the last
                // timeline it was given while the track plays, so a seek that is not republished
                // leaves the shell counting on from where the playhead used to be.
                val smtcKey = listOf(videoId, engine.isPlaying, engine.durationMs, engine.seeks)
                if (smtcKey != lastSmtc) {
                    lastSmtc = smtcKey
                    DesktopWindowsMedia.publish(engine)
                }
                val discordKey = listOf(videoId, engine.isPlaying, engine.durationMs, speedNow)
                if (discordKey != lastDiscord) {
                    lastDiscord = discordKey
                    DesktopDiscordRpc.onPlaybackStateChanged(engine, speedNow)
                }
                val trayKey = listOf(picked, engine.isPlaying)
                if (trayKey != lastTray) {
                    lastTray = trayKey
                    val title = picked?.let { "${it.title} — ${it.artist}" }
                    tray.update(title = title, isPlaying = engine.isPlaying)
                    DesktopTrayPopup.artUrl = picked?.thumbnailUrl
                    DesktopTrayMenu.publish(title = title, playing = engine.isPlaying)
                }
            }
    }

    LaunchedEffect(Unit) {
        // Unpacks the analyser and its models on first run.
        DesktopAnalysisRuntime.ensureStarted()
        DesktopHorizontalScroll.install()
        localSongs = withContext(Dispatchers.IO) { DesktopLocalMusic.scan() }
        // A record can outlive its file, so deleted ones are forgotten here. An unreachable folder is kept.
        downloads = withContext(Dispatchers.IO) { // BC1 hook
            DesktopDownloadLibrary.shared.prune()
            DesktopDownloadLibrary.shared.load(persistence)
        }
        DesktopDownloadLibrary.shared.startBackfill() // BC1 hook
        loadHome()
    }

    // The feed is the account's: signing in, out or across to another channel is a different Home,
    // and Recently Played only exists with an account behind it.
    LaunchedEffect(youtubeSignedIn, activeAccountId) {
        val identity = "${DesktopYouTubeAuth.isSignedIn}/${DesktopAccounts.activeAccountId()}"
        if (homeIdentity != null && identity != homeIdentity) loadHome()
    }

    // The mark on a downloaded row, for the shared pages.
    LaunchedEffect(downloads) {
        DesktopAppUiHost.downloaded.value = downloads.mapTo(HashSet(), Song::videoId)
    }

    // What reached disk goes into the library's own record, which is what the Downloads page and
    // every row's tick read from.
    LaunchedEffect(Unit) {
        DesktopDownloadQueue.finished.collect { saved ->
            downloads = listOf(saved) + downloads.filterNot { it.videoId == saved.videoId } // BC1 hook
        }
    }

    // The charts are period-filtered at read time, so a different period is a different read.
    LaunchedEffect(replayPeriod) {
        replaySummary = withContext(Dispatchers.IO) { DesktopListeningStats.summary(replayPeriod) }
    }

    // Re-scanned when the filter or the folder changes, never on first composition.
    LaunchedEffect(localMusicRevision) {
        if (localMusicRevision == 0) return@LaunchedEffect
        localSongs = withContext(Dispatchers.IO) { DesktopLocalMusic.scan() }
        DesktopLocalMusicWatcher.restart()
    }

    // A track dropped into the folder appears without a relaunch.
    LaunchedEffect(Unit) {
        DesktopLocalMusicWatcher.restart()
        DesktopLocalMusicWatcher.changes.collect {
            localSongs = withContext(Dispatchers.IO) { DesktopLocalMusic.scan() }
        }
    }

    suspend fun loadExplore() {
        if (!youtubeSourceEnabled) {
            exploreState = UiState.Error("YouTube Music is disabled")
            return
        }
        exploreState = UiState.Loading
        DesktopSearchClient.moodAndGenres().fold(
            onSuccess = { sections ->
                exploreState = if (sections.isEmpty()) {
                    UiState.Error("Nothing to explore right now")
                } else {
                    UiState.Success(sections)
                }
            },
            onFailure = { exploreState = UiState.Error(it.message ?: "Could not load Explore") },
        )
    }

    LaunchedEffect(destination, exploreReloads) {
        if (destination == DesktopDestination.EXPLORE &&
            (exploreState is UiState.Loading || exploreReloads > 0)
        ) {
            loadExplore()
        }
    }

    // Category buttons carry no artwork of their own, so a few are resolved at a time from the
    // shelves they open.
    LaunchedEffect(exploreState) {
        val sections = (exploreState as? UiState.Success)?.data ?: return@LaunchedEffect
        if (sections.all { section -> section.items.all { it.thumbnailUrl != null } }) return@LaunchedEffect
        val limiter = Semaphore(4)
        coroutineScope {
            sections.flatMap(MoodGenreSection::items)
                .filter { it.thumbnailUrl == null }
                .forEach { item ->
                    launch {
                        val artwork = limiter.withPermit {
                            DesktopSearchClient.moodGenreArtwork(item.browseId, item.params).getOrNull()
                        } ?: return@launch
                        val current = (exploreState as? UiState.Success)?.data ?: return@launch
                        exploreState = UiState.Success(
                            current.map { section ->
                                section.copy(
                                    items = section.items.map { entry ->
                                        if (entry.browseId == item.browseId && entry.params == item.params) {
                                            entry.copy(thumbnailUrl = artwork)
                                        } else {
                                            entry
                                        }
                                    },
                                )
                            },
                        )
                    }
                }
        }
    }

    /** The next page of the open collection, appended in place. */
    fun loadMoreCollectionSongs() {
        val collection = openedCollection ?: return
        val token = collection.continuation ?: return
        if (collectionLoadingMore) return
        collectionLoadingMore = true
        scope.launch {
            DesktopSearchClient.moreCollectionSongs(token, collection.songs.firstOrNull()?.artist)
                .onSuccess { (songs, next) ->
                    val current = openedCollection
                    if (current != null && current.browseId == collection.browseId) {
                        openedCollection = current.copy(
                            songs = (current.songs + songs).distinctBy(Song::videoId),
                            continuation = next,
                        )
                    }
                }
                .onFailure {
                    DesktopTrackLog.log("collection: no more rows for ${collection.browseId}: ${it.message}")
                    val current = openedCollection
                    if (current != null && current.browseId == collection.browseId) {
                        // Dropped rather than retried on scroll for ever: the trailing row is what
                        // asks, and leaving the token in place would have it ask again on every
                        // frame.
                        openedCollection = current.copy(continuation = null)
                    }
                }
            collectionLoadingMore = false
        }
    }

    fun renameOpenPlaylist(title: String) {
        val collection = openedCollection ?: return
        playlistBusy = true
        playlistError = null
        scope.launch {
            DesktopSearchClient.renamePlaylist(collection.playlistId, title)
                .onSuccess {
                    // Renamed in place as well as re-fetched: the page that ordered it is still on
                    // screen showing the old name, and the library reload behind it takes a moment.
                    openedCollection = openedCollection
                        ?.takeIf { it.browseId == collection.browseId }
                        ?.copy(title = title)
                        ?: openedCollection
                    editPlaylistShelf { items ->
                        items.map { if (it.browseId == collection.browseId) it.copy(title = title) else it }
                    }
                    closePlaylistDialogs()
                    libraryStale = true
                }
                .onFailure {
                    playlistBusy = false
                    playlistError = it.message ?: "Could not rename the playlist"
                }
        }
    }

    fun deleteOpenPlaylist() {
        val collection = openedCollection ?: return
        playlistBusy = true
        playlistError = null
        scope.launch {
            DesktopSearchClient.deletePlaylist(collection.playlistId)
                .onSuccess {
                    closePlaylistDialogs()
                    // Its page is the one open, and a deleted playlist has nothing left to show.
                    if (openedCollection?.browseId == collection.browseId) openedCollection = null
                    editPlaylistShelf { items -> items.filterNot { it.browseId == collection.browseId } }
                    libraryStale = true
                }
                .onFailure {
                    playlistBusy = false
                    playlistError = it.message ?: "Could not delete the playlist"
                }
        }
    }

    /** Takes one row back out of the playlist it is being read in. */
    fun removeFromOpenPlaylist(song: Song) {
        val collection = openedCollection ?: return
        val setVideoId = song.setVideoId ?: return
        scope.launch {
            DesktopSearchClient.removeFromPlaylist(
                collection.playlistId,
                listOf(setVideoId to song.videoId),
            ).onSuccess {
                val current = openedCollection
                if (current != null && current.browseId == collection.browseId) {
                    openedCollection = current.copy(
                        songs = current.songs.filterNot { it.setVideoId == setVideoId },
                    )
                }
            }.onFailure {
                DesktopTrackLog.log("playlist: could not remove ${song.videoId}: ${it.message}")
            }
        }
    }

    /**
     * The account's library, re-read whenever the session behind it changes — signing in, switching
     * channel, signing out.
     */
    LaunchedEffect(activeAccountId, activeProfileId, sessionRevision) {
        youtubeSignedIn = DesktopYouTubeAuth.isSignedIn
        if (!DesktopYouTubeAuth.isSignedIn) {
            libraryState = UiState.Success(LibraryPage(emptyList(), emptyList(), emptyList()))
            return@LaunchedEffect
        }
        libraryState = UiState.Loading
        DesktopSearchClient.library().fold(
            onSuccess = { page ->
                // The continuation is a job to run, not page state — it is consumed below.
                libraryState = UiState.Success(page.copy(likedContinuation = null))
                DesktopTrackLog.log(
                    "library: ${page.likedSongs.size} liked, ${page.librarySongs.size} added, " +
                        "shelves ${page.shelves.joinToString { "${it.title}=${it.items.size}" }}",
                )
                val fromAccount = page.likedSongs.mapTo(HashSet(), Song::videoId)
                if (!likedIds.containsAll(fromAccount)) {
                    likedIds = likedIds + fromAccount
                    // Off the drawing thread: an account with a long Liked Music writes a few tens
                    // of kilobytes through the preference store, and that is a disk flush.
                    withContext(Dispatchers.IO) { persistence.saveLikedIds(likedIds) }
                }
                // Liked Music is published to the tab a page budget deep; the rest is followed here
                // for its ids alone, so a liked track past the budget still reads as liked.
                // Tied to the account it was fetched for: the liked set is one shared map, and a
                // sync still running after a switch would seed it with a stranger's likes.
                val syncingFor = activeAccountId
                page.likedContinuation?.let { token ->
                    likedSyncJob?.cancel()
                    likedSyncJob = scope.launch {
                        val extra = HashSet<String>()
                        DesktopSearchClient.syncLikedIds(token, onIds = { ids -> extra += ids })
                        if (syncingFor != DesktopAccounts.activeAccountId()) return@launch
                        if (!likedIds.containsAll(extra)) {
                            likedIds = likedIds + extra
                            withContext(Dispatchers.IO) { persistence.saveLikedIds(likedIds) }
                            DesktopTrackLog.log("library: liked sync added ${extra.size} ids past the first pages")
                        }
                    }
                }
            },
            onFailure = { libraryState = UiState.Error(it.message ?: "Could not load your library") },
        )
        // A session refused mid-flight is dropped by the request itself, so the answer to "are we
        // signed in" is only settled once the call is over.
        youtubeSignedIn = DesktopYouTubeAuth.isSignedIn
    }

    fun here() = DesktopNavEntry(
        destination = destination,
        artist = openedArtist,
        collection = openedCollection,
        mood = selectedMoodGenre,
        showAll = libraryShowAll,
        replay = overlays.replay,
        settings = overlays.settingsPage,
    )

    // Every move between places is a visit, however it was made — the sidebar, a card, a search
    // hit, the player's credits. The place left is what back returns to.
    LaunchedEffect(Unit) {
        var last: DesktopNavEntry? = null
        snapshotFlow { here() }.collect { now ->
            val before = last
            if (before != null && before.key != now.key) {
                if (navRestoring[0]) {
                    navRestoring[0] = false
                } else {
                    navHistory.add(before)
                    navForward.clear()
                    if (navHistory.size > NAV_HISTORY_LIMIT) navHistory.removeAt(0)
                }
            }
            // The newest copy of the same place, so an album that has paged in more tracks comes
            // back with them.
            last = now
        }
    }

    fun restoreNavigationEntry(entry: DesktopNavEntry) {
        navRestoring[0] = true
        destination = entry.destination
        overlays.replay = entry.replay
        overlays.settingsPage = entry.settings
        collectionError = null
        openedCollection = entry.collection
        libraryShowAll = entry.showAll
        if (entry.mood != selectedMoodGenre) {
            selectedMoodGenre = entry.mood
            moodGenreShelves = UiState.Loading
        }
        if (entry.artist != openedArtist) {
            openedArtist = entry.artist
            if (entry.artist != null) {
                artistState = UiState.Loading
                artistReloads++
            }
        }
    }


    /** Back to the place before this one — the top bar's arrow, the mouse's back button, Alt+Left. */
    fun goBack() {
        val entry = navHistory.removeLastOrNull() ?: return
        if (entry.key == here().key) return
        navForward.add(here())
        restoreNavigationEntry(entry)
    }

    fun goForward() {
        val entry = navForward.removeLastOrNull() ?: return
        navHistory.add(here())
        restoreNavigationEntry(entry)
    }


    fun openMoodGenre(item: MoodGenre) {
        selectedMoodGenre = item
        moodGenreShelves = UiState.Loading
    }

    LaunchedEffect(selectedMoodGenre, moodGenreReloads) {
        val item = selectedMoodGenre ?: return@LaunchedEffect
        if (moodGenreShelves !is UiState.Loading) return@LaunchedEffect
        DesktopSearchClient.moodGenreShelves(item.browseId, item.params).fold(
            onSuccess = { shelves ->
                moodGenreShelves = if (shelves.isEmpty()) {
                    UiState.Error("Nothing to explore here yet")
                } else {
                    UiState.Success(shelves)
                }
            },
            onFailure = { moodGenreShelves = UiState.Error(it.message ?: "Could not load this category") },
        )
    }

    // The menu the shared player's "…" opens.
    var playerMenuOpen by remember(selectedSong?.videoId) { mutableStateOf(false) }

    /** The song menu's verbs for [song], as the player sheet offers them. */
    fun playerSongActions(song: Song) = DesktopSongActions(
        signedIn = youtubeSignedIn,
        disliked = song.videoId in dislikedIds,
        downloaded = downloads.any { it.videoId == song.videoId },
        downloadInProgress = song.videoId in downloadInProgress,
        sleepTimerMinutes = sleepTimerMinutes,
        sleepAfterTrack = sleepAfterTrack,
        onToggleDislike = ::toggleDislike,
        onAddToPlaylist = { playlistTarget = it },
        onDownload = ::downloadSong,
        onRemoveDownload = ::removeDownload,
        onStartRadio = ::startRadio,
        onPlayNext = ::playNext,
        onAddToQueue = ::addToQueue,
        // Both leave the player, the way opening a page from Android's sheet collapses it.
        onOpenAlbum = { id ->
            overlays.nowPlaying = false
            openAlbum(id)
        },
        onOpenArtist = { id ->
            overlays.nowPlaying = false
            openArtist(id, song.artist)
        },
        onSleepTimer = { minutes ->
            if (minutes == null) DesktopSleepTimer.cancel() else DesktopSleepTimer.start(minutes)
        },
        onSleepAfterTrack = { DesktopSleepTimer.startAfterTrack() },
        onShare = ::shareSong,
    )

    LaunchedEffect(Unit) { DesktopEdgePanel.mode.collect { com.music.muses.ui.player.sidePanelPlayer = it } }
    // What the shared player reads as settings, kept in step with the window's own.
    SideEffect {
        DesktopPlayerSettings.animatedCanvas.value = animatedCanvas
        DesktopPlayerSettings.fullBleedArtwork.value = fullBleedArtwork
        DesktopPlayerSettings.legacyMeshGradient.value = legacyMeshGradient
        DesktopPlayerSettings.lyricsBlur.value = lyricsBlur
        DesktopPlayerSettings.syncedLyrics.value = syncedLyrics
        DesktopPlayerSettings.showNerdStats.value = showNerdStats
        DesktopPlayerSettings.smartFadeEnabled.value = automix
        DesktopPlayerSettings.smartAnalysis.value = playback.smartAnalysis
        DesktopPlayerSettings.smartMixInProgress.value = playback.mixing
        DesktopPlayerSettings.smartTransitionWindow.value = playback.transitionWindow
        DesktopPlayerSettings.lyricsSourceOrder.value =
            DesktopLyricsClient.enabledSources(lyricsOrder, lyricsOn).mapNotNull(::lyricsSourceNamed)
        DesktopPlayerHost.volumeLevel.value = volume
        DesktopPlayerHost.onVolumeChange = {
            volume = it
            persistence.saveString("volume", it.toString())
        }
    }

    // VOICE FIX X1 hook: library actions by voice. One candidate set for BOTH "play playlist" and
    // "add to playlist" (local lists, the account's own lists, every other shelf list with a browse
    // id), tagged with whether an edit can be aimed at it. The decisions (match, margin, editable or
    // not, messages) live in DesktopVoiceLibraryOps.kt and are unit-tested; this block only gathers
    // live state and performs the existing edit. Nothing here logs a name: only result kinds and
    // source codes (local, user, shelf).
    fun voiceListCandidates(): List<VoiceListCandidate> {
        val ownedIds = currentVoiceUserPlaylists().mapTo(HashSet()) { it.playlistId }
        val local = currentVoiceLocalPlaylists().map {
            VoiceListCandidate(it.title, VoiceListSource.LOCAL, editable = true, id = it.id)
        }
        val shelf = currentVoicePlaylistShelf().mapNotNull { item ->
            val browseId = item.browseId ?: return@mapNotNull null
            val owned = browseId.removePrefix("VL") in ownedIds
            VoiceListCandidate(
                item.title,
                if (owned) VoiceListSource.USER else VoiceListSource.SHELF,
                editable = owned,
                id = browseId,
            )
        }
        return local + shelf
    }

    // VOICE FIX X2 hook: build the memory-only library index when playlists/library state changes.
    val voiceIndexHolder = remember { VoiceIndexHolder() }
    val voiceEnabled by DesktopVoiceSettings.enabled.collectAsState()
    LaunchedEffect(libraryState, playlists, voiceEnabled) {
        if (!voiceEnabled) {
            voiceIndexHolder.clear()
            return@LaunchedEffect
        }
        val inputs = voiceListCandidates().map { candidate ->
            VoiceIndexInput(
                kind = VoiceEntityKind.PLAYLIST,
                title = candidate.title,
                id = candidate.id,
                source = candidate.source,
                editable = candidate.editable,
            )
        }.toMutableList()
        // VOICE FIX X2 hook: liked/library tracks and their credited artists are already in LibraryPage.
        val page = (libraryState as? UiState.Success)?.data
        val librarySongs = (page?.likedSongs.orEmpty() + page?.librarySongs.orEmpty()).distinctBy { it.videoId }
        inputs += librarySongs.map { song ->
            VoiceIndexInput(VoiceEntityKind.SONG, song.title, song.videoId, artist = song.artist)
        }
        val libraryArtists = librarySongs.flatMap { song ->
            if (song.artists.isEmpty()) listOf(song.artist to (song.artistId ?: ""))
            else song.artists.map { artist -> artist.name to (artist.browseId ?: "") }
        }.distinctBy { (name, id) -> id.ifBlank { name } }
        inputs += libraryArtists.map { (name, id) ->
            VoiceIndexInput(VoiceEntityKind.ARTIST, name, id)
        }
        withContext(Dispatchers.Default) { voiceIndexHolder.getFor(inputs) }
    }
    LaunchedEffect(voiceEnabled) {
        if (!voiceEnabled) voiceIndexHolder.clear()
    }

    fun voiceLibraryReady() = libraryState is UiState.Success && !libraryStale

    // The app's own reload (the same one the Library tab uses after an edit). A load already under
    // way is left alone.
    fun voiceRefreshLibrary() {
        if (libraryState is UiState.Loading) return
        libraryStale = false
        reloadLibrary()
    }

    /** Null means the library did not arrive in time (-> LibraryNotLoaded). */
    suspend fun resolveVoiceList(name: String, forEdit: Boolean): VoiceListPick? {
        val first = VoiceListResolver.resolve(name, voiceListCandidates(), forEdit)
        if (first !is VoiceListPick.None) return first
        // Not found. If the library is missing, stale, or suspiciously empty for a signed-in
        // account, refresh it and look once more before saying so.
        val maybeOutOfDate = !voiceLibraryReady() ||
            (youtubeSignedIn && currentVoicePlaylistShelf().isEmpty())
        if (!maybeOutOfDate) return first
        voiceRefreshLibrary()
        val arrived = VoiceLibraryWait.await(isReady = ::voiceLibraryReady, refresh = ::voiceRefreshLibrary)
        if (!arrived) return null
        return VoiceListResolver.resolve(name, voiceListCandidates(), forEdit)
    }

    suspend fun voiceAddCurrent(name: String): VoicePlaylistResult {
        // The same song the player's own "add to playlist" button uses: the selected song.
        val current = selectedSong
        var source: VoiceListSource? = null
        val result: VoicePlaylistResult = if (current == null) {
            VoicePlaylistResult.NothingPlaying
        } else {
            when (val pick = resolveVoiceList(name, forEdit = true)) {
                null -> VoicePlaylistResult.LibraryNotLoaded
                is VoiceListPick.Match -> {
                    val target = pick.candidate
                    source = target.source
                    when (target.source) {
                        VoiceListSource.LOCAL -> {
                            val local = currentVoiceLocalPlaylists().firstOrNull { it.id == target.id }
                            when {
                                local == null -> VoicePlaylistResult.NotFound
                                local.songs.any { it.videoId == current.videoId } ->
                                    VoicePlaylistResult.Done(local.title, target.source, current.title, alreadyThere = true)
                                else -> {
                                    playlistTarget = current
                                    addToPlaylist(local)
                                    // No existing removal for a local playlist, so no Undo here.
                                    VoicePlaylistResult.Done(local.title, target.source, current.title)
                                }
                            }
                        }
                        VoiceListSource.USER -> {
                            if (!DesktopSearchClient.isVideoId(current.videoId)) {
                                VoicePlaylistResult.ApiFailed(VoicePlaylistMessages.CODE_TRACK)
                            } else {
                                val playlistId = target.id.removePrefix("VL")
                                val added = withContext(Dispatchers.IO) {
                                    DesktopSearchClient.addToPlaylist(playlistId, listOf(current.videoId))
                                }
                                if (added.isFailure) {
                                    VoicePlaylistResult.ApiFailed(VoicePlaylistMessages.CODE_API)
                                } else {
                                    libraryStale = true
                                    // The entry id YouTube minted is what its own "remove" needs; when it
                                    // did not come back there is no safe Undo.
                                    val setVideoId = added.getOrNull()?.get(current.videoId)
                                    val undo: (() -> Unit)? = if (setVideoId == null) {
                                        null
                                    } else {
                                        ({
                                            scope.launch {
                                                DesktopSearchClient.removeFromPlaylist(
                                                    playlistId,
                                                    listOf(setVideoId to current.videoId),
                                                ).onSuccess { libraryStale = true }
                                            }
                                            Unit
                                        })
                                    }
                                    VoicePlaylistResult.Done(target.title, target.source, current.title, undo = undo)
                                }
                            }
                        }
                        VoiceListSource.SHELF -> VoicePlaylistResult.NotEditable(target.title)
                    }
                }
                is VoiceListPick.NotEditable -> {
                    source = pick.candidate.source
                    VoicePlaylistResult.NotEditable(pick.candidate.title)
                }
                else -> VoiceListResolver.toResult(pick) ?: VoicePlaylistResult.NotFound
            }
        }
        DesktopTrackLog.log(VoiceListLog.line(VoiceListAction.ADD, result, source))
        return result
    }

    suspend fun voicePlayPlaylist(name: String): VoicePlaylistResult {
        var source: VoiceListSource? = null
        val result: VoicePlaylistResult = when (val pick = resolveVoiceList(name, forEdit = false)) {
            null -> VoicePlaylistResult.LibraryNotLoaded
            is VoiceListPick.Match -> {
                val target = pick.candidate
                source = target.source
                if (target.source == VoiceListSource.LOCAL) {
                    val local = currentVoiceLocalPlaylists().firstOrNull { it.id == target.id }
                    when {
                        local == null -> VoicePlaylistResult.NotFound
                        local.songs.isEmpty() -> VoicePlaylistResult.ApiFailed(VoicePlaylistMessages.CODE_EMPTY)
                        else -> {
                            playSongs(local.songs)
                            VoicePlaylistResult.Done(local.title, target.source)
                        }
                    }
                } else {
                    // Account playlists play through the existing browse and continuation calls.
                    val firstPage = withContext(Dispatchers.IO) { DesktopSearchClient.browse(target.id) }.getOrNull()
                    if (firstPage == null) {
                        VoicePlaylistResult.ApiFailed(VoicePlaylistMessages.CODE_BROWSE)
                    } else {
                        val songs = firstPage.songs.toMutableList()
                        var continuation = firstPage.continuation
                        var pageCount = 0
                        val seenContinuations = HashSet<String>()
                        while (continuation != null && pageCount < 30 && seenContinuations.add(continuation)) {
                            val nextPage = withContext(Dispatchers.IO) {
                                DesktopSearchClient.moreCollectionSongs(continuation)
                            }.getOrNull() ?: break
                            songs.addAll(nextPage.first)
                            continuation = nextPage.second
                            pageCount++
                        }
                        if (songs.isEmpty()) {
                            VoicePlaylistResult.ApiFailed(VoicePlaylistMessages.CODE_EMPTY)
                        } else {
                            playSongs(songs.distinctBy(Song::videoId))
                            VoicePlaylistResult.Done(target.title, target.source)
                        }
                    }
                }
            }
            is VoiceListPick.NotEditable -> VoicePlaylistResult.NotFound // never produced for playback
            else -> VoiceListResolver.toResult(pick) ?: VoicePlaylistResult.NotFound
        }
        DesktopTrackLog.log(VoiceListLog.line(VoiceListAction.PLAY, result, source))
        return result
    }

    // VOICE V3 hook: hands-free voice commands (experimental, off by default; nothing runs or is
    // registered until the feature is switched on). One small adapter from the controller's action
    // lambdas to the functions above. The controller runs on this composition's scope (the UI
    // thread), so every action below runs where a click would.
    val voiceController = remember {
        DesktopVoiceController(
            scope = scope,
            actions = VoiceActions(
                search = { query ->
                    withContext(Dispatchers.IO) {
                        DesktopMusicSources.search(query, SearchFilter.SONGS).getOrNull().orEmpty()
                    }.mapNotNull { row ->
                        when (row) {
                            is SearchResult.TopTrack -> row.song
                            is SearchResult.Track -> row.song
                            else -> null
                        }
                    }.map { found -> VoiceSong(found.videoId, found.title, found.artist, payload = found) }
                },
                playSong = { picked -> (picked.payload as? Song)?.let { playSong(it) } },
                pause = { pauseFromUser() },
                resume = { playFromUser() },
                next = { playNext() },
                previous = { playPrevious() },
                volumeStep = { delta ->
                    DesktopPlayerHost.onVolumeChange((DesktopPlayerHost.volumeLevel.value + delta).coerceIn(0f, 1f))
                },
                // VOICE FIX X2 hook: set absolute volume through the same player state as volumeStep.
                setVolume = { value -> DesktopPlayerHost.onVolumeChange(value.coerceIn(0f, 1f)) },
                setShuffle = { on -> setShuffle(on) },
                likeCurrent = {
                    val current = selectedSong
                    if (current == null) {
                        false
                    } else {
                        if (current.videoId !in likedIds) rate(current, LikeStatus.LIKE)
                        true
                    }
                },
                // VOICE FIX X1 hook: both actions answer with a VoicePlaylistResult (see the helpers above).
                addCurrentToPlaylist = { name -> voiceAddCurrent(name) },
                playPlaylist = { name -> voicePlayPlaylist(name) },
                nowPlayingText = { selectedSong?.let { it.title + " - " + it.artist } },
                // VOICE V5 hook: the parser sees a live combined catalogue, not a stale remembered snapshot.
                playlistNames = {
                    (currentVoiceLocalPlaylists().map { it.title } + currentVoicePlaylistShelf().filter { it.browseId != null }.map { it.title })
                        .distinctBy { it.trim().lowercase() }
                },
                duckPlayback = { enabled -> voiceDucked = enabled },
                // VOICE FIX X2 hook: command-time matching reads only the already-built memory index.
                libraryIndex = { voiceIndexHolder.current() },
            ),
        )
    }
    DisposableEffect(voiceController) {
        DesktopVoiceRuntime.controller.value = voiceController
        DesktopWakeRuntime.isPlaying = { playbackEngine.state.value.isPlaying } // WAKE W5 hook: W4 deferred this
        DesktopWakePickSources.accountPlaylists = { currentVoiceUserPlaylists() } // WAKE X1 hook: playlists for the song picker
        voiceController.start()
        onDispose {
            voiceController.stop()
            // VOICE FIX X2 hook: drop the in-memory library index on window/app exit.
            voiceIndexHolder.clear()
            if (DesktopVoiceRuntime.controller.value === voiceController) DesktopVoiceRuntime.controller.value = null
        }
    }
    // DESKLYRICS DL1 hook: lyrics on the wallpaper (experimental, off by default).
    DisposableEffect(Unit) {
        DesktopDeskLyrics.attach { playbackEngine.state.value }
        onDispose { DesktopDeskLyrics.detach() }
    }
    // BUDS B3 hook: start the earbuds controller only when the saved switch is on; release the socket on exit.
    DisposableEffect(Unit) {
        DesktopBudsRuntime.refresh()
        onDispose { DesktopBudsRuntime.shutdown() }
    }
    // HANDOFF H5 hook: listen for the Muses Handler app only while the saved switch is on.
    DisposableEffect(Unit) {
        DesktopHandoffRuntime.refresh()
        onDispose { DesktopHandoffRuntime.shutdown() }
    }

    // The engine's measured stream, as the player's quality badge and stats line read it.
    LaunchedEffect(playback.streamFormat, playback.streamSourceId) {
        NerdStats.current.value = playback.streamFormat?.let { format ->
            val codec = format.codec?.substringAfterLast('/')?.substringBefore(';')?.trim()?.lowercase()
            NerdStats.Snapshot(
                mimeType = codec?.let { "audio/$it" },
                bitrateKbps = format.kbps,
                sampleRateHz = format.sampleRateHz,
                channels = format.channels,
                bitDepth = format.bitDepth,
                sourceName = playback.streamSourceId,
            )
        }
    }
    LaunchedEffect(playback.searchingBetter, selectedSong?.videoId) {
        NerdStats.racingLossless.value = selectedSong?.videoId
            ?.takeIf { playback.searchingBetter }
            ?.let(::setOf)
            .orEmpty()
    }
    LaunchedEffect(playback.streamFormat, playback.isPlaying) {
        DesktopPlayerHost.pipeline.value = playbackEngine.pipeline()
    }
    DesktopPlayerHost.pipelineDialog = { onDismiss ->
        DesktopAudioPipelineDialog(
            format = playback.streamFormat,
            sourceName = playback.streamSourceId?.let { id ->
                sourceConfigs.firstOrNull { it.id == id }?.displayName
            },
            pipeline = playbackEngine.pipeline(),
            onDismiss = onDismiss,
        )
    }

    // What the player and the lyrics column beside the page both read, worked out once for the two.
    val sharedLyrics = lyrics?.lines
    val sharedLyricsSource = remember(lyrics) { lyrics?.source?.let(::lyricsSourceNamed) }
    val sharedLyricsUnavailable = !lyricsLoading && sharedLyrics.isNullOrEmpty()
    val providerStates = remember(lyricsOrder, lyricsOn, sharedLyricsSource, lyricsLoading) {
        DesktopLyricsClient.enabledSources(lyricsOrder, lyricsOn)
            .mapNotNull(::lyricsSourceNamed)
            .associateWith { source ->
                when {
                    source == sharedLyricsSource -> LyricsProviderState.FOUND
                    lyricsLoading -> LyricsProviderState.FETCHING
                    else -> LyricsProviderState.NOT_FETCHED
                }
            }
    }

    // The queue's edits, for the player's queue and the queue column alike.
    fun removeFromQueue(at: Int) {
        if (DesktopListenTogether.state.value.controlsLocked) return
        val edited = liveQueue.removeAt(at)
        if (edited !== liveQueue) {
            liveQueue = edited
            saveQueue()
            partySyncHolder[0]?.onLocalIntent()
        }
    }

    fun moveInQueue(from: Int, to: Int) {
        if (DesktopListenTogether.state.value.controlsLocked) return
        val edited = liveQueue.move(from, to)
        if (edited !== liveQueue) {
            liveQueue = edited
            saveQueue()
            partySyncHolder[0]?.onLocalIntent()
        }
    }

    // Clears what the listener queued by hand, as the phone's Clear does; the album and AutoPlay
    // stay where they are.
    fun clearQueue() {
        if (DesktopListenTogether.state.value.controlsLocked) return
        val edited = liveQueue.withoutUserQueue()
        if (edited === liveQueue) return
        liveQueue = edited
        saveQueue()
        partySyncHolder[0]?.onLocalIntent()
    }

    // HANDOFF H5 hook: "continue from phone". The phone's track is looked up, started near where the
    // phone is (aimed ahead by how long loads usually take), then checked against the phone's clock
    // and nudged once or twice if it landed off. Nothing here runs unless a request arrives.
    LaunchedEffect(Unit) {
        DesktopHandoffRuntime.continueRequests.collect { snapshot ->
            runCatching {
                val startedAt = System.currentTimeMillis()
                val songs = withContext(Dispatchers.IO) {
                    HandoffLogic.queries(snapshot).firstNotNullOfOrNull { query ->
                        DesktopMusicSources.search(query, SearchFilter.SONGS).getOrNull()
                            ?.mapNotNull { row ->
                                when (row) {
                                    is SearchResult.TopTrack -> row.song
                                    is SearchResult.Track -> row.song
                                    else -> null
                                }
                            }
                            ?.takeIf { found -> HandoffLogic.pick(found, snapshot) != null }
                    }.orEmpty()
                }
                val song = HandoffLogic.pick(songs, snapshot)
                if (song == null) {
                    DesktopPlayerHost.showMessage("Could not find \"${snapshot.title}\" to continue")
                    return@collect
                }
                val loadEstimate = DesktopHandoffSettings.loadEstimateMs()
                playSong(song, startAtMs = HandoffLogic.startPositionMs(snapshot, System.currentTimeMillis(), loadEstimate))
                // Wait for audio to really be coming out, then compare with the phone's clock.
                var playingAt = 0L
                var waited = 0
                while (waited < 200) { // up to 20 s
                    delay(100)
                    waited++
                    val state = playbackEngine.state.value
                    if (state.song?.videoId == song.videoId && state.isPlaying && !state.isLoading && !state.awaitingAudio && state.positionSampledAtNanos > 0L) {
                        playingAt = System.currentTimeMillis()
                        break
                    }
                }
                if (playingAt == 0L) return@collect
                DesktopHandoffSettings.saveLoadEstimateMs(
                    HandoffLogic.nextLoadEstimateMs(loadEstimate, playingAt - startedAt),
                )
                repeat(2) {
                    val state = playbackEngine.state.value
                    val actual = state.positionMs + (System.nanoTime() - state.positionSampledAtNanos) / 1_000_000L
                    val fix = HandoffLogic.correctionMs(snapshot, actual, System.currentTimeMillis())
                    if (fix != null) {
                        playbackEngine.seekTo(fix)
                        delay(1_500)
                    }
                }
                if (DesktopHandoffSettings.pausePhone.value) DesktopHandoffRuntime.sendToPhones("pause")
            }.onFailure { failure ->
                if (failure is CancellationException) throw failure
                DesktopTrackLog.log("handoff: could not continue (${failure::class.java.simpleName})")
            }
        }
    }

    fun seekPlayer(target: Long) {
        if (DesktopListenTogether.state.value.controlsLocked) return
        val duration = playback.durationMs
        playbackEngine.seekTo(
            if (duration > 0) target.coerceIn(0L, duration) else target.coerceAtLeast(0L),
        )
        partySyncHolder[0]?.onLocalIntent()
    }

    val fluidity by DesktopFluiditySettings.enabled.collectAsState()
    val interfaceMode by DesktopInterfaceSettings.mode.collectAsState()
    val reduceAnimation by DesktopAppearanceSettings.reduceAnimation.collectAsState()
    val modernInterface = interfaceMode == DesktopInterfaceMode.MODERN
    // The full-screen player's own backdrop: Album reactive always provides one; Acrylic glass
    // provides today's fluid one in Fluidity mode and null (the shared player's mesh) otherwise.
    val playerBackgroundMode by DesktopPlayerBackgroundSettings.mode.collectAsState()
    val fluidPlayerBackdrop = desktopPlayerBackdropOverride(playerBackgroundMode, fluidity)

    MaterialTheme(
        colorScheme = desktopColorScheme(),
        typography = desktopTypography(),
    ) {
        CompositionLocalProvider(
            LocalContentColor provides Color.White,
            LocalNowPlaying provides selectedSong,
            LocalPlayerBackdropOverride provides fluidPlayerBackdrop,
        ) {
            DesktopFrame(
                modernMode = modernInterface,
                pageTransitionKey = here().key,
                // The phone's page is black, not the near-black of its cards.
                containerColor = DesktopBackground,
                // Only Replay dresses itself; everywhere else the chrome sits on the plain surface.
                backdrop = { transparentBase ->
                    if (fluidity) {
                        // Fluidity mode: the playing song's artwork colours the whole window.
                        DesktopFluidBackdrop(artworkUrl = selectedSong?.thumbnailUrl)
                    } else {
                        DesktopPageBackdrop(
                            artworkUrl = replaySummary.songs.firstOrNull()?.song?.thumbnailUrl
                                .takeIf { overlays.replay },
                            transparentBase = transparentBase,
                        )
                    }
                },
                modifier = Modifier.onPreviewKeyEvent { event ->
                    if (DesktopVoiceKeyTrigger.onKey(event)) return@onPreviewKeyEvent true
                    if (DesktopEdgeShortcut.onKey(event)) return@onPreviewKeyEvent true // EDGE 3 hook: Ctrl+Shift+P
                    if (event.type != KeyEventType.KeyUp) return@onPreviewKeyEvent false
                    if (event.key == Key.MediaNext || event.key == Key.MediaPrevious) DesktopArtPress.noteKey()
                    when (event.key) {
                        Key.MediaPlayPause -> {
                            if (selectedSong != null) togglePlayPauseFromUser()
                            true
                        }
                        Key.MediaNext -> {
                            playNext()
                            true
                        }
                        Key.MediaPrevious -> {
                            playPrevious()
                            true
                        }
                        Key.DirectionLeft -> if (event.isAltPressed && !overlays.nowPlaying) {
                            goBack()
                            true
                        } else {
                            false
                        }
                        // One layer at a time, innermost first: the player's own side panel, then
                        // the player.
                        Key.Escape -> when {
                            // The player's own layers first — the lyrics, the queue, a
                            // drawer — in the order Android's back reaches them.
                            overlays.nowPlaying && PlayerBack.dispatch() -> true
                            overlays.nowPlaying -> {
                                overlays.nowPlaying = false
                                true
                            }
                            overlays.sidePanel != null -> {
                                overlays.sidePanel = null
                                true
                            }
                            // A page of Settings steps back the way the back button does, unless
                            // one of its prompts is up over it.
                            overlays.settingsPage != null &&
                                !overlays.lastfmLogin && !overlays.listenBrainzToken && !overlays.discordToken -> {
                                goBack()
                                true
                            }
                            else -> false
                        }
                        else -> false
                    }
                },
                topBar = { compact ->
                    val common = DesktopShellCallbacks(
                        song = selectedSong,
                        isPlaying = playback.isPlaying,
                        isLoading = playback.isLoading,
                        previousEnabled = liveQueue.hasPrevious || playback.positionMs > BACK_RESTARTS_AFTER_MS,
                        progress = if (playback.durationMs > 0L) playback.positionMs.toFloat() / playback.durationMs.toFloat() else 0f,
                        volume = playback.volume,
                        shuffle = shuffle,
                        repeatMode = repeatMode,
                        onPlayPause = { if (selectedSong != null) togglePlayPauseFromUser() },
                        onPrevious = ::playPrevious,
                        onNext = ::playNext,
                        onShuffleChange = ::setShuffle,
                        onRepeatModeChange = { repeatMode = it; persistence.saveString("repeat_mode", it.name) },
                        onOpenNowPlaying = { overlays.nowPlaying = true },
                        onVolumeChange = { volume = it; persistence.saveString("volume", it.toString()) },
                        onOpenAudioOutput = { overlays.audioOutput = true },
                        onOpenLyrics = { overlays.toggleSidePanel(DesktopSidePanel.LYRICS) },
                        onOpenQueue = { overlays.toggleSidePanel(DesktopSidePanel.QUEUE) },
                        sidePanel = overlays.sidePanel,
                        accountAvatar = activeAccount?.avatar ?: activeAccount?.profiles?.firstOrNull()?.avatar,
                        onOpenAccounts = { DesktopTrackLog.log("accounts: opening the switcher"); overlays.accounts = true },
                        canGoBack = navHistory.isNotEmpty(),
                        onBack = ::goBack,
                        canGoForward = navForward.isNotEmpty(),
                        onForward = ::goForward,
                    )
                    if (modernInterface) {
                        DesktopTopBar(
                            common = common,
                            destination = destination,
                            query = query,
                            onQueryChange = { text ->
                                editQuery(text)
                                if (destination != DesktopDestination.SEARCH || overlays.settingsPage != null) selectDestination(DesktopDestination.SEARCH)
                            },
                            onSearch = ::search,
                            onDestinationSelected = ::selectDestination,
                            onOpenSettings = ::openSettings,
                            onOpenHistory = { selectDestination(DesktopDestination.HISTORY) },
                            onOpenHomeSections = { overlays.settingsPage = DesktopSettingsPage.HOME_SECTIONS },
                            compact = compact,
                        )
                    } else {
                        DesktopLegacyTopBar(common, compact)
                    }
                },
                sidebar = {
                    if (!modernInterface) DesktopSidebar(
                        destination = destination,
                        settingsOpen = overlays.settingsPage != null,
                        accountPlaylists = DesktopPlaylistPins.order(sidebarAccountPlaylists, pinnedPlaylistIds) { it.browseId.orEmpty() }, // UI U2 hook
                        localPlaylists = DesktopPlaylistPins.order(playlists, pinnedPlaylistIds) { LOCAL_PLAYLIST_PREFIX + it.id }, // UI U2 hook
                        openedCollectionId = openedCollection?.browseId,
                        query = query,
                        onQueryChange = { text ->
                            editQuery(text)
                            if (destination != DesktopDestination.SEARCH || overlays.settingsPage != null) selectDestination(DesktopDestination.SEARCH)
                        },
                        onSearch = ::search,
                        onDestinationSelected = ::selectDestination,
                        onOpenAccountPlaylist = { openShelfItem(it, PLAYLISTS_SHELF) },
                        onOpenLocalPlaylist = ::openPlaylist,
                        onOpenSettings = ::openSettings,
                        focusSearch = searchFocusRequested,
                        onSearchFocused = { searchFocusRequested = false },
                    )
                },
                bottomBar = { compact ->
                    if (modernInterface) {
                        if (selectedSong != null) DesktopPillHost( // STUDIO G3 hook: Liquid or Classic
                            song = selectedSong!!,
                            isPlaying = playback.isPlaying,
                            previousEnabled = liveQueue.hasPrevious || playback.positionMs > BACK_RESTARTS_AFTER_MS,
                            progress = if (playback.durationMs > 0L) playback.positionMs.toFloat() / playback.durationMs.toFloat() else 0f,
                            positionMs = playback.positionMs,
                            durationMs = playback.durationMs,
                            shuffle = shuffle,
                            repeatMode = repeatMode,
                            onShuffleChange = ::setShuffle,
                            onRepeatModeChange = { repeatMode = it; persistence.saveString("repeat_mode", it.name) },
                            onExpandPlayer = { overlays.nowPlaying = true },
                            onOpenPillStudio = { overlays.settingsPage = DesktopSettingsPage.PILL_STUDIO },
                            onPlayPause = { togglePlayPauseFromUser() },
                            onPrevious = ::playPrevious,
                            onNext = ::playNext,
                            onMoreLyrics = { overlays.toggleSidePanel(DesktopSidePanel.LYRICS) },
                            onMoreQueue = { overlays.toggleSidePanel(DesktopSidePanel.QUEUE) },
                            onMoreOutput = { overlays.audioOutput = true },
                            onSeek = ::seekPlayer, // ODEON-FIX: clickable progress bar
                        )
                    } else DesktopLegacyBottomChrome(
                        compact = compact,
                        destination = destination,
                        song = selectedSong,
                        isPlaying = playback.isPlaying,
                        onDestinationSelected = ::selectDestination,
                        onExpand = { overlays.nowPlaying = true },
                        onPlayPause = { if (selectedSong != null) togglePlayPauseFromUser() },
                        onNext = ::playNext,
                    )
                },
                trailing = {
                    val current = selectedSong
                    DesktopSidePanelColumn(
                        panel = overlays.sidePanel.takeIf { current != null },
                        onClose = { overlays.sidePanel = null },
                    ) { which ->
                        if (current == null) return@DesktopSidePanelColumn
                        when (which) {
                            DesktopSidePanel.LYRICS -> LyricsSidePanel(
                                song = current,
                                isPlaying = playback.isPlaying,
                                position = playerPosition,
                                lyrics = sharedLyrics,
                                lyricsSource = sharedLyricsSource,
                                lyricsProviderStates = providerStates,
                                onSelectLyricsProvider = { source -> lyricsOnly = source.label },
                                lyricsUnavailable = sharedLyricsUnavailable,
                                onSeek = ::seekPlayer,
                                modifier = Modifier.fillMaxSize(),
                            )
                            DesktopSidePanel.QUEUE -> QueueSidePanel(
                                queue = liveQueue.songs,
                                queueIndex = liveQueue.index,
                                autoplayEnabled = DesktopAutoplay.enabled(partyState, autoplay),
                                onJumpTo = ::playQueueIndex,
                                onRemove = ::removeFromQueue,
                                onMove = ::moveInQueue,
                                onClear = ::clearQueue,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                },
                overlay = {
                    DesktopMiniModeAutoOpen(selectedSong != null, overlays.nowPlaying) { overlays.nowPlaying = true } // P12 hook: under 500 dp the window is the player
                    DesktopPlayerSheet(
                        visible = overlays.nowPlaying && selectedSong != null,
                        onDismiss = {
                            DesktopWindowMode.exit()
                            overlays.nowPlaying = false
                        },
                    ) { windowWidth, windowHeight ->
                        val current = selectedSong ?: return@DesktopPlayerSheet
                        val playerSong = trackLinks?.takeIf { it.videoId == current.videoId }
                            ?.let { extra ->
                                current.copy(
                                    artistId = current.artistId ?: extra.artistId,
                                    // Same as on the phone: the watch-queue lookup
                                    // is what carries a channel per credited
                                    // artist, so it is what makes every name in
                                    // the credit line openable.
                                    artists = current.artists.ifEmpty { extra.artists },
                                    albumId = current.albumId ?: extra.albumId,
                                    albumName = current.albumName ?: extra.albumName,
                                )
                            }
                            ?: current
                        NowPlayingScreen(
                            song = playerSong,
                            isPlaying = playback.isPlaying,
                            isLoading = playback.isLoading,
                            position = playerPosition,
                            durationMs = playback.durationMs,
                            audioVersionSwitching = false,
                            qualityUpgraded = false,
                            queue = liveQueue.songs,
                            queueIndex = liveQueue.index,
                            hasPrevious = liveQueue.hasPrevious,
                            hasNext = liveQueue.hasNext,
                            repeatMode = when (repeatMode) {
                                DesktopRepeatMode.OFF -> RepeatModes.OFF
                                DesktopRepeatMode.ONE -> RepeatModes.ONE
                                DesktopRepeatMode.ALL -> RepeatModes.ALL
                            },
                            shuffleEnabled = shuffle,
                            autoplayEnabled = DesktopAutoplay.enabled(partyState, autoplay),
                            signedIn = youtubeSignedIn,
                            accountName = activeAccount?.name?.takeIf(String::isNotBlank),
                            likeStatus = when (current.videoId) {
                                in likedIds -> LikeStatus.LIKE
                                in dislikedIds -> LikeStatus.DISLIKE
                                else -> LikeStatus.INDIFFERENT
                            },
                            onToggleLike = { toggleLike(current) },
                            onPlayPause = ::togglePlayPauseFromUser,
                            onNext = ::playNext,
                            onPrevious = ::playPrevious,
                            onBlockedControl = {
                                DesktopPlayerHost.showMessage("Only the party host can change playback")
                            },
                            onSeek = ::seekPlayer,
                            onSeekFraction = { fraction ->
                                val duration = playbackEngine.state.value.durationMs
                                if (duration > 0) seekPlayer((fraction * duration).toLong())
                            },
                            onToggleShuffle = { setShuffle(!shuffle) },
                            // The phone's order: off, all, one.
                            onCycleRepeat = {
                                repeatMode = when (repeatMode) {
                                    DesktopRepeatMode.OFF -> DesktopRepeatMode.ALL
                                    DesktopRepeatMode.ALL -> DesktopRepeatMode.ONE
                                    DesktopRepeatMode.ONE -> DesktopRepeatMode.OFF
                                }
                                persistence.saveString("repeat_mode", repeatMode.name)
                            },
                            onToggleAutoplay = {
                                setAutoplay(!DesktopAutoplay.enabled(DesktopListenTogether.state.value, autoplay))
                            },
                            onJumpTo = ::playQueueIndex,
                            onRemoveFromQueue = ::removeFromQueue,
                            onMoveInQueue = ::moveInQueue,
                            onClearQueue = ::clearQueue,
                            onOpenMenu = { playerMenuOpen = true },
                            onOpenAlbum = { id ->
                                overlays.nowPlaying = false
                                openAlbum(id)
                            },
                            // The lead credit carries the track's own channel
                            // id and opens straight away; anyone else on the
                            // line has no id, so the page is found from the
                            // name — and only when the answer is that name
                            // exactly, so a fragment like "2115" opens nothing
                            // rather than White 2115.
                            onOpenArtist = { id, name ->
                                overlays.nowPlaying = false
                                if (id != null) {
                                    openArtist(id, name)
                                } else {
                                    scope.launch {
                                        YtMusicRepository.findArtistPageId(name).getOrNull()
                                            ?.let { found -> openArtist(found, name) }
                                    }
                                }
                            },
                            onOpenPlaybackSource = {
                                val id = playerSong.playbackSourceId
                                overlays.nowPlaying = false
                                if (playerSong.playbackSourceType == PlaybackSourceType.BROWSE && id != null) {
                                    openAlbum(id)
                                }
                            },
                            onListenTogether = {
                                overlays.nowPlaying = false
                                overlays.listenTogether = true
                            },
                            lyrics = sharedLyrics,
                            lyricsSource = sharedLyricsSource,
                            lyricsProviderStates = providerStates,
                            onSelectLyricsProvider = { source -> lyricsOnly = source.label },
                            lyricsUnavailable = sharedLyricsUnavailable,
                            lyricsOffsetOpen = false,
                            onDismissLyricsOffset = {},
                            windowWidth = windowWidth,
                            windowHeight = windowHeight,
                        )
                        if (DesktopCompactMath.isMiniMode(windowWidth.value)) DesktopMiniBackButton { DesktopWindowMode.exit(); overlays.nowPlaying = false } // P12 hook
                        if (playerMenuOpen) {
                            // Where the player's "…" sits: the right column's credits row, at
                            // the right edge of the centred two-column layout.
                            val columnEdge = minOf(windowWidth, 1100.dp) / 2 - 47.dp
                            Box(
                                Modifier
                                    .align(Alignment.Center)
                                    .offset(x = columnEdge)
                                    .size(34.dp),
                            ) {
                                DesktopSongMenuFor(
                                    song = playerSong,
                                    liked = current.videoId in likedIds,
                                    actions = playerSongActions(current),
                                    onToggleLike = { toggleLike(current) },
                                    onRevertToOriginal = {
                                        DesktopOriginalVersion.pin(current.videoId)
                                        playbackEngine.reloadCurrent()
                                    }.takeIf {
                                        playback.streamSourceId != null &&
                                            playback.streamSourceId != "youtube" &&
                                            DesktopMusicSources.hasYouTubeOriginal(current) &&
                                            !DesktopOriginalVersion.isPinned(current.videoId)
                                    },
                                    onUpgradeQuality = {
                                        DesktopOriginalVersion.clear(current.videoId)
                                        playbackEngine.reloadCurrent(forceSourceRefresh = true)
                                    }.takeIf { DesktopOriginalVersion.isPinned(current.videoId) },
                                    onDismiss = { playerMenuOpen = false },
                                )
                            }
                        }
                        val message by DesktopPlayerHost.messages.collectAsState()
                        LaunchedEffect(message) {
                            if (message != null) {
                                delay(2_500)
                                DesktopPlayerHost.messages.value = null
                            }
                        }
                        message?.let { text ->
                            Text(
                                text = text,
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 36.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.Black.copy(alpha = 0.72f))
                                    .padding(horizontal = 18.dp, vertical = 10.dp),
                            )
                        }
                    }
                    if (overlays.accounts) {
                        DesktopAccountSelector(
                            accounts = accounts,
                            activeAccountId = activeAccountId,
                            activeProfileId = activeProfileId,
                            busy = signInBusy != null,
                            onSelect = { account, profile ->
                                DesktopAccounts.select(account.accountId, profile.profileId)
                                activeAccountId = account.accountId
                                activeProfileId = profile.profileId
                            },
                            onAddAccount = { overlays.accounts = false; overlays.signIn = true },
                            onRemoveAccount = { account ->
                                scope.launch {
                                    accounts = withContext(Dispatchers.IO) {
                                        DesktopAccounts.remove(account.accountId)
                                        DesktopAccounts.accounts()
                                    }
                                    activeAccountId = DesktopAccounts.activeAccountId()
                                    activeProfileId = DesktopAccounts.activeProfileId()
                                    // SIGN-OUT P24 hook: signed out of Google altogether, so Discord is
                                    // disconnected and the Spotify cookie forgotten with it.
                                    if (accounts.isEmpty()) {
                                        DesktopDiscordRpc.signOut()
                                        DesktopSpotifyAuth.clear()
                                        DesktopSpotifyMatchCache.clear()
                                        spotifyCanvasCookie = ""
                                        spotifyOpen = false
                                    }
                                }
                            },
                            onOpenSettings = { overlays.accounts = false; openSettings() },
                            onDismiss = { overlays.accounts = false },
                        )
                    }

                    if (overlays.signIn) {
                        DesktopSignInDialog(
                            busy = signInBusy,
                            error = signInError,
                            interactiveBrowser = interactiveSignInBrowser,
                            onBrowserSignIn = { browser ->
                                browserSignInJob?.cancel()
                                browserSignInJob = scope.launch {
                                    signInError = null
                                    signInBusy = browser.label
                                    try {
                                        val cookie = DesktopBrowserSignIn.capture(browser)
                                        signIn(cookie, browser.label)
                                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                        throw cancelled
                                    } catch (failure: Exception) {
                                        signInError = failure.message ?: "Could not complete browser sign-in."
                                    } finally {
                                        signInBusy = null
                                        browserSignInJob = null
                                    }
                                }
                            },
                            onImport = { profile ->
                                scope.launch {
                                    when (val found = withContext(Dispatchers.IO) { DesktopBrowserCookies.read(profile) }) {
                                        is DesktopBrowserCookies.Result.Session ->
                            signIn(found.cookie, profile.label, profile.database.toString())
                                        DesktopBrowserCookies.Result.SignedOut ->
                                            signInError = "${profile.label} is not signed in."
                                        is DesktopBrowserCookies.Result.Unavailable ->
                                            signInError = "${profile.label}: ${found.reason}."
                                    }
                                }
                            },
                            onPaste = { pasted ->
                                scope.launch {
                                    if (!DesktopBrowserCookies.hasSigningSecret(pasted)) {
                                        signInError = "That cookie has no signing secret in it — copy the whole header."
                                    } else {
                                        signIn(pasted, "the cookie you pasted")
                                    }
                                }
                            },
                            onDismiss = {
                                browserSignInJob?.cancel()
                                overlays.signIn = false
                                signInError = null
                            },
                        )
                    }
                    if (overlays.playlistDialog || playlistTarget != null) {
                        DesktopPlaylistDialog(
                            song = playlistTarget,
                            accountPlaylists = accountPlaylists,
                            localPlaylists = playlists,
                            signedIn = youtubeSignedIn,
                            canUseAccount = playlistTarget
                                ?.let { DesktopSearchClient.isVideoId(it.videoId) } ?: true,
                            busy = playlistBusy,
                            error = playlistError,
                            onPickAccount = ::addToAccountPlaylist,
                            onPickLocal = ::addToPlaylist,
                            onCreate = ::createPlaylist,
                            onDismiss = ::closePlaylistDialogs,
                        )
                    }
                    playlistMenuItem?.let { target -> // UI U2 hook
                        DesktopPlaylistMenu(
                            title = target.title,
                            browseId = target.browseId,
                            pinned = target.browseId in pinnedPlaylistIds,
                            canEdit = accountPlaylists.any { it.browseId.removePrefix("VL") == target.browseId?.removePrefix("VL") },
                            onAction = { action -> runPlaylistAction(target, action) },
                            onTogglePin = { togglePlaylistPin(target) },
                            onDismiss = { playlistMenuItem = null },
                        )
                    }
                    if (overlays.rename) {
                        DesktopRenamePlaylistDialog(
                            current = openedCollection?.title.orEmpty(),
                            busy = playlistBusy,
                            error = playlistError,
                            onRename = ::renameOpenPlaylist,
                            onDismiss = ::closePlaylistDialogs,
                        )
                    }
                    if (overlays.delete) {
                        DesktopDeletePlaylistDialog(
                            title = openedCollection?.title.orEmpty(),
                            busy = playlistBusy,
                            error = playlistError,
                            onDelete = ::deleteOpenPlaylist,
                            onDismiss = ::closePlaylistDialogs,
                        )
                    }
                    if (overlays.downloadManager) {
                        DesktopDownloadManagerDialog(onDismiss = { overlays.downloadManager = false })
                    }
                    if (overlays.lastfmLogin) {
                        DesktopLastfmLoginDialog(onDismiss = { overlays.lastfmLogin = false })
                    }
                    if (overlays.listenBrainzToken) {
                        DesktopListenBrainzTokenDialog(onDismiss = { overlays.listenBrainzToken = false })
                    }
                    if (overlays.discordToken) {
                        DesktopDiscordTokenDialog(onDismiss = { overlays.discordToken = false })
                    }
                    if (overlays.listenTogether) {
                        DesktopListenTogetherDialog(
                            autoplayEnabled = autoplay,
                            onDismiss = { overlays.listenTogether = false },
                        )
                    }
                    if (overlays.audioOutput) {
                        DesktopAudioOutputDialog(onDismiss = { overlays.audioOutput = false })
                    }
                    if (overlays.pipeline) {
                        DesktopAudioPipelineDialog(
                            format = playback.streamFormat,
                            sourceName = playback.streamSourceId?.let { id ->
                                sourceConfigs.firstOrNull { it.id == id }?.displayName
                            },
                            pipeline = playbackEngine.pipeline(),
                            onDismiss = { overlays.pipeline = false },
                        )
                    }
                },
            ) { contentPadding ->
                // Desktop pages start at the same top edge as Library. Only preserve space for the
                // floating player/navigation bar at the bottom in compact windows.
                val sharedPagePadding = PaddingValues(bottom = contentPadding.calculateBottomPadding())
                CompositionLocalProvider(
                    LocalPullToRefreshEnabled provides false,
                    LocalShelfRowChrome provides DesktopShelfRowChrome,
                    com.music.muses.ui.components.LocalArtSourceModifier provides DesktopArtSourceProvider, // UI U6 hook
                ) {
                DesktopPointerMenuHost<Song>(
                    menu = { song, onDismiss ->
                        DesktopSongMenuFor(
                            song = song,
                            liked = song.videoId in likedIds,
                            actions = songActionsFor(song),
                            onToggleLike = { toggleLike(song) },
                            onRevertToOriginal = null,
                            onUpgradeQuality = null,
                            onDismiss = onDismiss,
                        )
                    },
                ) { openMenu ->
                pageMenu = openMenu
                Box(
                    Modifier
                        .fillMaxSize()
                        .fluidPageLift(destination to overlays.settingsPage)
                        .artSourceArea() // UI U6 hook: shared cards cannot register themselves
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    if (event.type == PointerEventType.Press && event.buttons.isBackPressed) goBack()
                                }
                            }
                        },
                ) {
                    when {
                        // Settings and its pages stand in for the page, held to the width the
                        // Settings card had. Its prompts are still cards, over the page.
                        overlays.settingsPage != null -> Box(
                            Modifier.fillMaxSize().padding(bottom = contentPadding.calculateBottomPadding()),
                        ) {
                            CompositionLocalProvider(LocalDesktopPanelIsPage provides true) {
                            when (overlays.settingsPage!!) {
                                DesktopSettingsPage.MAIN -> DesktopSettingsScreen(
                                    query = settingsQuery,
                                    onQueryChange = { settingsQuery = it },
                                    listState = settingsListState,
                                    autoplay = autoplay,
                                    onAutoplayChange = ::setAutoplay,
                                    automix = automix,
                                    onAutomixChange = {
                                        automix = it
                                        persistence.saveBoolean("automix", it)
                                    },
                                    automixPerformance = automixPerformance,
                                    onAutomixPerformanceChange = {
                                        automixPerformance = it
                                        persistence.saveString("automix_performance", it.name)
                                    },
                                    automixBars = automixBars, // BC3 hook
                                    onAutomixBarsChange = {
                                        automixBars = it
                                        persistence.saveString("automix_bars", it.toString())
                                    },
                                    mixAlbumTracks = mixAlbumTracks,
                                    onMixAlbumTracksChange = {
                                        mixAlbumTracks = it
                                        persistence.saveBoolean("automix_mix_album", it)
                                    },
                                    shuffle = shuffle,
                                    onShuffleChange = ::setShuffle,
                                    repeatMode = repeatMode,
                                    onRepeatModeChange = {
                                        repeatMode = it
                                        persistence.saveString("repeat_mode", it.name)
                                    },
                                    playbackSpeed = playbackSpeed,
                                    onPlaybackSpeedChange = {
                                        playbackSpeed = it
                                        persistence.saveString("playback_speed", it.toString())
                                    },
                                    crossfadeSeconds = crossfadeSeconds,
                                    onCrossfadeSecondsChange = {
                                        crossfadeSeconds = it
                                        persistence.saveString("crossfade_seconds", it.toString())
                                    },
                                    animatedCanvas = animatedCanvas,
                                    showNerdStats = showNerdStats,
                                    fullBleedArtwork = fullBleedArtwork,
                                    onAnimatedCanvasChange = {
                                        animatedCanvas = it
                                        persistence.saveBoolean("animated_canvas", it)
                                    },
                                    spotifyCanvasReady = spotifyCanvasCookie.isNotBlank(),
                                    onOpenSpotifyCanvasSetup = { overlays.settingsPage = DesktopSettingsPage.SPOTIFY_CANVAS },
                                    dontRepeatSuggestions = dontRepeatSuggestions,
                                    onDontRepeatSuggestionsChange = {
                                        dontRepeatSuggestions = it
                                        persistence.saveBoolean(KEY_DONT_REPEAT_SUGGESTIONS, it)
                                    },
                                    onChooseLocalMusicFolder = { onChosen ->
                                        DesktopLocalMusic.chooseFolder()?.let { chosen ->
                                            DesktopLocalMusic.setFolder(chosen)
                                            onChosen()
                                            localMusicRevision++
                                        }
                                    },
                                    onLocalMusicFolderChanged = { localMusicRevision++ },
                                    filterNonMusicAudio = filterNonMusicAudio,
                                    onFilterNonMusicAudioChange = {
                                        filterNonMusicAudio = it
                                        persistence.saveBoolean(DesktopLocalMusic.KEY_FILTER_NON_MUSIC_AUDIO, it)
                                        // The scan's result changes with it, so it has to be taken again.
                                        localMusicRevision++
                                    },
                                    syncedLyrics = syncedLyrics,
                                    onSyncedLyricsChange = {
                                        syncedLyrics = it
                                        persistence.saveBoolean(DesktopLyricsClient.KEY_SYNCED_LYRICS, it)
                                    },
                                    lyricsBlur = lyricsBlur,
                                    onLyricsBlurChange = {
                                        lyricsBlur = it
                                        persistence.saveBoolean(DesktopLyricsClient.KEY_LYRICS_BLUR, it)
                                    },
                                    enabledLyricsSources = DesktopLyricsClient.enabledSources(lyricsOrder, lyricsOn),
                                    onOpenLyricsSources = { overlays.settingsPage = DesktopSettingsPage.LYRICS_SOURCES },
                                    onOpenTranslationLanguage = { overlays.settingsPage = DesktopSettingsPage.TRANSLATION_LANGUAGE },
                                    onOpenEqualizer = { overlays.settingsPage = DesktopSettingsPage.EQUALIZER },
                                    onOpenAudioOutput = { overlays.settingsPage = DesktopSettingsPage.AUDIO_OUTPUT },
                                    onOpenListenTogether = { overlays.settingsPage = DesktopSettingsPage.LISTEN_TOGETHER },
                                    onShowNerdStatsChange = {
                                        showNerdStats = it
                                        persistence.saveBoolean("show_nerd_stats", it)
                                    },
                                    onFullBleedArtworkChange = {
                                        fullBleedArtwork = it
                                        persistence.saveBoolean("full_bleed_artwork", it)
                                    },
                                    legacyMeshGradient = legacyMeshGradient,
                                    onLegacyMeshGradientChange = {
                                        legacyMeshGradient = it
                                        persistence.saveBoolean("legacy_mesh_gradient", it)
                                    },
                                    spatialAudio = spatialAudio,
                                    onSpatialAudioChange = {
                                        spatialAudio = it
                                        persistence.saveBoolean("spatial_audio", it)
                                    },
                                    dolbyAtmos = dolbyAtmos,
                                    onDolbyAtmosChange = {
                                        dolbyAtmos = it
                                        DesktopAddonSettings.dolbyAtmosEnabled = it
                                        persistence.saveBoolean("dolby_atmos", it)
                                        DesktopAddonSource.clearCompletedTrackCalls()
                                    },
                                    skipSilence = skipSilence,
                                    onSkipSilenceChange = {
                                        skipSilence = it
                                        persistence.saveBoolean("skip_silence", it)
                                    },
                                    outputPrecision = outputPrecision,
                                    onOutputPrecisionChange = {
                                        outputPrecision = it
                                        persistence.saveString("output_precision", it)
                                    },
                                    outputSummary = playbackEngine.outputSummary(),
                                    trayIconEnabled = trayIconEnabled,
                                    closeToTray = closeToTray,
                                    onCloseToTrayChange = {
                                        closeToTray = it
                                        persistence.saveBoolean("close_to_tray", it)
                                    },
                                    onTrayIconChange = {
                                        trayIconEnabled = it
                                        persistence.saveBoolean("tray_icon", it)
                                    },
                                    downloadQuality = downloadQuality,
                                    onDownloadQualityChange = {
                                        downloadQuality = it
                                        persistence.saveString("download_quality", it)
                                    },
                                    audioQuality = audioQuality,
                                    onAudioQualityChange = {
                                        audioQuality = it
                                        persistence.saveAudioQuality(it)
                                    },
                                    sleepTimerMinutes = sleepTimerMinutes,
                                    sleepAfterTrack = sleepAfterTrack,
                                    sleepRemainingMs = sleepRemainingMs,
                                    onSleepTimerCycle = ::cycleSleepTimer,
                                    sourceConfigs = sourceConfigs,
                                    sourceStatus = sourceStatus,
                                    onSourceEnabledChange = { config, enabled ->
                                        val next = sourceConfigs.map {
                                            if (it.id == config.id && it.kind != DesktopSourceKind.YOUTUBE) {
                                                it.copy(enabled = enabled)
                                            } else {
                                                it
                                            }
                                        }
                                        persistence.saveSourceConfigs(next)
                                        sourceConfigs = persistence.sourceConfigs()
                                        DesktopModuleSource.reload()
                                    },
                                    onSaveSource = { saved ->
                                        // Replaced by id, so any number of addons can be configured.
                                        val without = sourceConfigs.filterNot {
                                            it.id == saved.id ||
                                                (saved.kind == DesktopSourceKind.CUSTOM_MODULE &&
                                                    it.kind == DesktopSourceKind.CUSTOM_MODULE)
                                        }
                                        persistence.saveSourceConfigs((without + saved).inSourceOrder())
                                        sourceConfigs = persistence.sourceConfigs()
                                        // Whatever was held for this entry describes a server that may no
                                        // longer be the one selected.
                                        DesktopAddonSource.forget(saved.id)
                                        DesktopModuleSource.reload()
                                    },
                                    onRemoveSource = { config ->
                                        if (config.isUserAdded) {
                                            persistence.saveSourceConfigs(sourceConfigs.filterNot { it.id == config.id })
                                            sourceConfigs = persistence.sourceConfigs()
                                            DesktopAddonSource.forget(config.id)
                                            DesktopModuleSource.reload()
                                        }
                                    },
                                    onMoveSource = { config, delta ->
                                        val next = moveUserSource(sourceConfigs, config.id, delta)
                                        persistence.saveSourceConfigs(next)
                                        sourceConfigs = persistence.sourceConfigs()
                                    },
                                    onTestSource = { candidate ->
                                        sourceStatus = sourceStatus + (candidate.id to "Checking source…")
                                        scope.launch {
                                            val health = if (candidate.kind == DesktopSourceKind.ADDON) {
                                                DesktopAddonSource.health(candidate)
                                            } else {
                                                DesktopModuleSource.health(candidate)
                                            }
                                            health.fold(
                                                onSuccess = { sourceStatus = sourceStatus + (candidate.id to it) },
                                                onFailure = {
                                                    sourceStatus = sourceStatus +
                                                        (candidate.id to (it.message ?: "Source unavailable"))
                                                },
                                            )
                                        }
                                    },
                                    onOpenIntegrations = { overlays.settingsPage = DesktopSettingsPage.INTEGRATIONS },
                                    onOpenLicenses = { overlays.settingsPage = DesktopSettingsPage.LICENSES },
                                    onOpenHomeSections = { overlays.settingsPage = DesktopSettingsPage.HOME_SECTIONS },
                                    onOpenCustomiseHub = { overlays.settingsPage = DesktopSettingsPage.CUSTOMISE_HUB },
                                    onOpenPillStudio = { overlays.settingsPage = DesktopSettingsPage.PILL_STUDIO },
                                )
                                DesktopSettingsPage.HOME_SECTIONS -> DesktopHomeSectionManagerPage(onDismiss = ::goBack)
                                // STUDIO S2 hook: the Customise hub is now the Studio landing page (old DesktopCustomiseHubPage is kept, unused).
                                DesktopSettingsPage.CUSTOMISE_HUB -> DesktopStudioHubPage(
                                    onPillStudio = { overlays.settingsPage = DesktopSettingsPage.PILL_STUDIO },
                                    onHomeLayout = { overlays.settingsPage = DesktopSettingsPage.HOME_SECTIONS },
                                    onColours = { overlays.settingsPage = DesktopSettingsPage.STUDIO_COLOURS },
                                    onPresets = { overlays.settingsPage = DesktopSettingsPage.STUDIO_PRESETS },
                                    onDone = ::goBack,
                                )
                                DesktopSettingsPage.STUDIO_COLOURS -> DesktopStudioColoursPage(
                                    onOpenHomeSections = { overlays.settingsPage = DesktopSettingsPage.HOME_SECTIONS },
                                    onDone = ::goBack,
                                )
                                DesktopSettingsPage.STUDIO_PRESETS -> DesktopStudioPresetsPage(
                                    onPillStudio = { overlays.settingsPage = DesktopSettingsPage.PILL_STUDIO },
                                    onDone = ::goBack,
                                )
                                DesktopSettingsPage.PILL_STUDIO -> DesktopPillStudioPage(
                                    songTitle = selectedSong?.title,
                                    artist = selectedSong?.artist,
                                    artworkUrl = selectedSong?.thumbnailUrl,
                                    isPlaying = playback.isPlaying,
                                    onDismiss = ::goBack,
                                    onApply = { pill ->
                                        DesktopMiniPlayerAppearance.setPosition(DesktopMiniPlayerPosition.fromStored(pill.dockPosition))
                                        DesktopMiniPlayerAppearance.setWidth(pill.maxWidth)
                                        DesktopMiniPlayerAppearance.setBottomInset(pill.bottomInset)
                                        DesktopMiniPlayerAppearance.setCornerRadius(pill.cornerRadius)
                                        DesktopMiniPlayerAppearance.setContrast(pill.contrast)
                                        DesktopMiniPlayerAppearance.setRim(pill.rim)
                                        DesktopAdvancedAppearance.update { old ->
                                            old.copy(
                                                pillConfig = pill,
                                                miniPlayerHeight = pill.height,
                                                miniPlayerMaterial = pill.material,
                                                miniPlayerArtwork = "artwork" in pill.zones.values.flatten() && "artwork" !in pill.hiddenElements && pill.artPlacement != DesktopPillArtPlacement.HIDDEN,
                                                miniPlayerMetadata = "metadata" in pill.zones.values.flatten() && "metadata" !in pill.hiddenElements,
                                                miniPlayerArtShape = pill.artShape,
                                                miniPlayerShowShuffle = "shuffle" in pill.zones.values.flatten() && "shuffle" !in pill.hiddenElements,
                                                miniPlayerShowRepeat = "repeat" in pill.zones.values.flatten() && "repeat" !in pill.hiddenElements,
                                                miniPlayerTapExpands = pill.clickAction == DesktopPillClickAction.OPEN_PLAYER,
                                            )
                                        }
                                        goBack()
                                    },
                                )
                                DesktopSettingsPage.EQUALIZER -> DesktopEqualizerDialog(onDismiss = ::goBack)
                                DesktopSettingsPage.AUDIO_OUTPUT -> DesktopAudioOutputDialog(onDismiss = ::goBack)
                                DesktopSettingsPage.LISTEN_TOGETHER -> DesktopListenTogetherDialog(
                                    autoplayEnabled = autoplay,
                                    onDismiss = ::goBack,
                                )
                                DesktopSettingsPage.LYRICS_SOURCES -> DesktopLyricsSourcesDialog(
                                    order = lyricsOrder,
                                    enabled = lyricsOn,
                                    prioritizeSyllables = prioritizeSyllables,
                                    onReorder = {
                                        lyricsOrder = it
                                        persistence.saveLyricsSourceOrder(it)
                                    },
                                    onToggle = { name ->
                                        lyricsOn = if (name in lyricsOn) lyricsOn - name else lyricsOn + name
                                        persistence.saveLyricsEnabledSources(lyricsOn)
                                    },
                                    onPrioritizeSyllables = {
                                        prioritizeSyllables = it
                                        persistence.saveBoolean(DesktopLyricsClient.KEY_PRIORITIZE_SYLLABLES, it)
                                    },
                                    onReset = {
                                        lyricsOrder = DesktopLyricsClient.sources.map { it.name }
                                        lyricsOn = lyricsOrder.toSet()
                                        prioritizeSyllables = false
                                        persistence.saveLyricsSourceOrder(lyricsOrder)
                                        persistence.saveLyricsEnabledSources(lyricsOn)
                                        persistence.saveBoolean(DesktopLyricsClient.KEY_PRIORITIZE_SYLLABLES, false)
                                    },
                                    onDismiss = ::goBack,
                                )
                                DesktopSettingsPage.TRANSLATION_LANGUAGE -> DesktopTranslationLanguageDialog(onDismiss = ::goBack)
                                DesktopSettingsPage.SPOTIFY_CANVAS -> DesktopSpotifyCanvasDialog(
                                    onDismiss = ::goBack,
                                    onSaved = { spotifyCanvasCookie = it },
                                )
                                DesktopSettingsPage.INTEGRATIONS -> DesktopIntegrationsDialog(
                                    song = playback.song,
                                    onOpenLastfm = { overlays.lastfmLogin = true },
                                    onOpenListenBrainz = { overlays.listenBrainzToken = true },
                                    onOpenDiscordToken = { overlays.discordToken = true },
                                    onDismiss = ::goBack,
                                )
                                DesktopSettingsPage.LICENSES -> DesktopLicensesPage(onDismiss = ::goBack)
                            }
                            }
                        }
                        overlays.replay -> DesktopReplayPage(
                            summary = replaySummary,
                            period = replayPeriod,
                            holder = replayHolder,
                            onPeriodChange = { replayPeriod = it },
                            onPlaySong = { playSong(it) },
                            onOpenArtist = ::openArtistByName,
                            contentPadding = contentPadding,
                        )
                        openedArtist != null -> DesktopArtistPage(
                            state = artistState,
                            fallbackName = openedArtist!!.name,
                            onRetry = {
                                artistState = UiState.Loading
                                artistReloads++
                            },
                            onPlaySongs = { songs, index ->
                                playSongs(songs, index, openedArtist?.let { artistSource(it) })
                            },
                            onShuffle = { songs ->
                                playSongs(songs, 0, openedArtist?.let { artistSource(it) })
                            },
                            onOpenMenu = { song -> openMenu(song) },
                            onShelfItemClick = ::openShelfItem,
                            // A channel subscription is the account's, so a guest is never shown
                            // the button.
                            onToggleSubscription = if (youtubeSignedIn) ::toggleSubscription else null,
                            contentPadding = contentPadding,
                        )
                        openedCollection?.loading == true -> DesktopPageScaffold(contentPadding) {
                            Box(Modifier.fillMaxSize()) {
                                val error = collectionError
                                if (error != null) {
                                    DesktopErrorPage(error) { collectionReloads++ }
                                } else {
                                    val title = openedCollection?.title.orEmpty()
                                    DesktopLoadingPage(if (title.isBlank()) "Loading…" else "Loading $title…")
                                }
                            }
                        }
                        openedCollection != null -> DesktopCollectionPage(
                            collection = openedCollection!!,
                            loadingMore = collectionLoadingMore,
                            onLoadMore = ::loadMoreCollectionSongs,
                            onRename = { overlays.rename = true }.takeIf { openedCollection?.owned == true },
                            onShare = openedCollection
                                ?.takeIf { it.type == BrowseType.ALBUM || it.type == BrowseType.PLAYLIST }
                                ?.let { collection -> { shareCollection(collection) } },
                            onDelete = { overlays.delete = true }.takeIf { openedCollection?.owned == true },
                            onRemoveFromPlaylist = ::removeFromOpenPlaylist
                                .takeIf { openedCollection?.owned == true },
                            likedIds = likedIds,
                            onPlaySongs = { songs, index ->
                                playSongs(songs, index, openedCollection?.let { collectionSource(it) })
                            },
                            onShuffle = { songs ->
                                playSongs(songs.shuffled(), 0, openedCollection?.let { collectionSource(it) })
                            },
                            onDownloadAll = ::downloadAll,
                            animatedCanvas = animatedCanvas,
                            onToggleLike = { song ->
                                toggleLike(song)
                            },
                            onAddToPlaylist = { playlistTarget = it },
                            onDownload = ::downloadSong,
                            downloadedIds = downloads.map(Song::videoId).toSet(),
                            downloadInProgress = downloadInProgress,
                            contentPadding = contentPadding,
                            menu = { song -> songMenu(song) }, // UI U1 hook
                            contextMenu = { song, open, dismiss -> songContextMenu(song, open, dismiss) }, // UI U1 hook
                        )
                        destination == DesktopDestination.LISTEN_NOW -> {
                            // TOP PICKS P23 hook: the app's own Top Picks and Radio shelves, on top of Home.
                            val topPicks = rememberDesktopTopPicks(homeState, youtubeSignedIn)
                            val homeWithPicks = remember(homeState, topPicks) {
                                DesktopTopPicks.withShelvesAtTop(homeState, topPicks.shelves)
                            }
                            val managedHomeState = rememberDesktopManagedHomeState(homeWithPicks)
                            val visibleHomeShelves = (managedHomeState as? UiState.Success<List<HomeShelf>>)?.data
                            if (visibleHomeShelves != null && visibleHomeShelves.isEmpty()) {
                                DesktopEmptyPage(
                                    MusesIcons.Library,
                                    "Your Home is clear",
                                    "All Home shelves are hidden, or nothing has loaded yet. Choose what to show.",
                                    onAction = { overlays.settingsPage = DesktopSettingsPage.HOME_SECTIONS },
                                    actionLabel = "Customise Home",
                                )
                            } else HomeScreen(
                            state = managedHomeState,
                            listState = homeListState,
                            onItemClick = { item, shelfTitle ->
                                val pick = topPicks.pickFor(item.browseId) // TOP PICKS P23 hook
                                if (pick == null) openShelfItem(item, shelfTitle)
                                else scope.launch {
                                    TopPicks.queue(pick).onSuccess { songs ->
                                        playSongs(songs, 0, DesktopQueueSource(shelfTitle ?: DesktopTopPicks.TOP_PICKS_TITLE, PlaybackSourceType.HOME))
                                    }
                                }
                            },
                            onRetry = ::loadHome,
                            refreshing = false,
                            onRefresh = ::loadHome,
                            pullState = rememberPullToRefreshState(),
                            contentPadding = sharedPagePadding,
                            title = null,
                            signedIn = youtubeSignedIn,
                            onSignIn = { overlays.accounts = true },
                            onItemLongPress = { item -> if (item.videoId != null) openMenu(item.toSong()) },
                            onLoadMore = ::loadMoreHome,
                            loadingMore = homeLoadingMore,
                            recentlyPlayedLoading = homeRecentsLoading,
                            leadHero = modernInterface && DesktopAdvancedAppearance.config.value.homeLeadArtwork,
                            desktopCardHoverSpec = if (modernInterface) MusesMotion.press(reduceAnimation) else null,
                            desktopGutter = if (modernInterface) 24.dp else null,
                            desktopSectionSpacing = if (modernInterface) DesktopAdvancedAppearance.config.value.shelfSpacing.dp else null,
                            compactQuickPicks = modernInterface,
                            onShowAll = if (modernInterface) {
                                { shelf ->
                                    libraryShowAll = shelf
                                    selectDestination(DesktopDestination.LIBRARY)
                                }
                            } else null,
                        )
                        }
                        destination == DesktopDestination.EXPLORE && selectedMoodGenre != null -> Column(Modifier.fillMaxSize()) {
                            MoodGenrePlaylistsScreen(
                                title = selectedMoodGenre!!.title,
                                state = moodGenreShelves,
                                listState = moodGenreListState,
                                onItemClick = { item -> openShelfItem(item, selectedMoodGenre?.title) },
                                onRetry = {
                                    moodGenreShelves = UiState.Loading
                                    moodGenreReloads++
                                },
                                contentPadding = PaddingValues(bottom = sharedPagePadding.calculateBottomPadding()),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        destination == DesktopDestination.EXPLORE -> ExploreScreen(
                            state = exploreState,
                            listState = exploreListState,
                            onCategoryClick = ::openMoodGenre,
                            onRetry = { exploreReloads++ },
                            refreshing = false,
                            onRefresh = { exploreReloads++ },
                            pullState = rememberPullToRefreshState(),
                            contentPadding = sharedPagePadding,
                            showTitle = false,
                        )
                        destination == DesktopDestination.SEARCH -> SearchScreen(
                            query = query,
                            onQueryChange = ::editQuery,
                            filter = searchFilter,
                            // The playing row's indicator, as the phone passes it: the engine's
                            // live state, not the selection a track change publishes behind it.
                            currentSong = playback.song,
                            isPlaying = playback.isPlaying,
                            onFilterChange = {
                                searchFilter = it
                                if (query.isNotBlank()) search()
                            },
                            results = when {
                                searchLoading -> UiState.Loading
                                searchError != null -> UiState.Error(searchError!!)
                                searchCommitted -> UiState.Success(searchRows)
                                else -> null
                            },
                            loadingMore = false,
                            onLoadMore = {},
                            listState = searchListState,
                            scrollResetTrigger = searchScrollReset,
                            focusRequested = searchFocusRequested,
                            onFocusHandled = { searchFocusRequested = false },
                            onSongClick = { songs, index ->
                                songs.getOrNull(index)?.let { song ->
                                    recordSongSearch(song)
                                    playSong(song, source = DesktopQueueSource(DesktopStrings["search", "Search"], PlaybackSourceType.SEARCH))
                                }
                            },
                            onSongLongPress = ::openMenu,
                            onSongSwipe = { song ->
                                if (DesktopAppUiHost.swipeToPlayNext.value) playNext(song) else addToQueue(song)
                            },
                            onTopResultPlay = { song ->
                                recordSongSearch(song)
                                playSong(song, source = DesktopQueueSource(DesktopStrings["search", "Search"], PlaybackSourceType.SEARCH))
                            },
                            onTopResultPlaylist = { song ->
                                recordSongSearch(song)
                                playlistTarget = song
                            },
                            onBrowseClick = { item ->
                                recordBrowseSearch(item)
                                openBrowseItem(item)
                            },
                            history = searchHistory,
                            // The typed text leads the list, put there by the keystroke rather than
                            // taken from the response — the page drops it, as the phone's does.
                            suggestions = if (searchTyping && query.isNotBlank()) {
                                listOf(query) +
                                    searchSuggestions.filterNot { it.equals(query, ignoreCase = true) }
                            } else {
                                emptyList()
                            },
                            typeaheadResults = if (searchTyping && query.isNotBlank()) searchTypeahead else emptyList(),
                            onSubmit = ::search,
                            onSuggestionClick = ::runSearch,
                            onHistoryClick = { entity ->
                                // Going back to a recent does not record it again, as on the phone.
                                when (entity.entityType) {
                                    EntityType.TRACK -> playSong(
                                        Song(
                                            videoId = entity.id,
                                            title = entity.title,
                                            artist = entity.subtitle,
                                            thumbnailUrl = entity.artworkUrl,
                                        ),
                                        source = DesktopQueueSource(entity.title, PlaybackSourceType.SEARCH),
                                    )
                                    EntityType.ARTIST -> openArtist(entity.id, entity.title)
                                    EntityType.ALBUM, EntityType.PLAYLIST -> openBrowseItem(
                                        BrowseItem(
                                            browseId = entity.id,
                                            title = entity.title,
                                            subtitle = entity.subtitle,
                                            thumbnailUrl = entity.artworkUrl,
                                            type = if (entity.entityType == EntityType.ALBUM) BrowseType.ALBUM else BrowseType.PLAYLIST,
                                        ),
                                    )
                                }
                            },
                            onHistoryRemove = DesktopSearchHistory::remove,
                            onHistoryClear = DesktopSearchHistory::clear,
                            onTypeaheadLongPress = ::openMenu,
                            contentPadding = sharedPagePadding,
                            topPadding = 0.dp,
                            showField = false,
                        )
                        destination == DesktopDestination.LIBRARY && libraryShowAll != null -> Column(Modifier.fillMaxSize()) {
                            // The phone keeps the grid's sort beside it, in the bar above; here it sits
                            // at the end of the row the way back is on.
                            Row(
                                Modifier.fillMaxWidth().padding(top = 8.dp, end = 12.dp),
                                horizontalArrangement = Arrangement.End,
                            ) { DesktopLibrarySortMenu() }
                            LibraryGridPage(
                                shelf = libraryShowAll!!.let { all ->
                                    if (all.title == PLAYLISTS_SHELF) all.copy(items = DesktopPlaylistPins.order(all.items, pinnedPlaylistIds) { it.browseId.orEmpty() }) else all
                                }, // UI U2 hook
                                gridState = libraryGridState,
                                onItemClick = ::openLibraryItem,
                                onItemLongPress = { item -> if (item.videoId != null) openMenu(item.toSong()) else if (isPlaylistCard(item)) playlistMenuItem = item }, // UI U2 hook
                                contentPadding = PaddingValues(bottom = sharedPagePadding.calculateBottomPadding()),
                                modifier = Modifier.weight(1f),
                                onNewPlaylist = { overlays.playlistDialog = true }
                                    .takeIf { libraryShowAll?.title == PLAYLISTS_SHELF },
                            )
                        }
                        destination == DesktopDestination.LIBRARY && spotifyOpen -> DesktopSpotifyLibraryUi( // SPOTIFY P24 hook
                            cookieKey = spotifyCanvasCookie,
                            onBack = { spotifyOpen = false },
                            onSignIn = { overlays.settingsPage = DesktopSettingsPage.SPOTIFY_CANVAS },
                            onPlay = { songs, index, title -> playSongs(songs, index, DesktopQueueSource(title, PlaybackSourceType.BROWSE)) },
                            contentPadding = sharedPagePadding,
                        )
                        destination == DesktopDestination.LIBRARY -> LibraryScreen(
                            onImportSpotifyPlaylist = { spotifyOpen = true }, // SPOTIFY P24 hook
                            signedIn = youtubeSignedIn,
                            state = pinnedLibraryState, // UI U2 hook
                            listState = libraryListState,
                            onShelfItemClick = ::openLibraryItem,
                            onShelfItemLongPress = { item -> if (item.videoId != null) openMenu(item.toSong()) else if (isPlaylistCard(item)) playlistMenuItem = item }, // UI U2 hook
                            onNewPlaylist = { overlays.playlistDialog = true },
                            onShowAll = { shelf -> libraryShowAll = shelf },
                            replay = {
                                // The phone's wallet of Replay cards, or nothing until there is
                                // listening to deal them from.
                                val cards = remember(replaySummary) { replaySummary.heroCards() }
                                if (!replaySummary.isEmpty && cards.isNotEmpty()) {
                                    ShelfRow(
                                        modifier = Modifier.padding(vertical = 6.dp),
                                        contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        items(cards, key = { it.label }) { card ->
                                            ReplayCreditCard(
                                                label = card.label,
                                                value = card.value,
                                                detail = card.detail,
                                                artworkUrl = card.artworkUrl,
                                                holder = replayHolder,
                                                memberSince = replaySummary.memberSince(),
                                                onClick = { overlays.replay = true },
                                                modifier = Modifier.width(300.dp.fitWindow()), // 360 T2 hook
                                            )
                                        }
                                    }
                                }
                            },
                            onSignIn = { overlays.accounts = true },
                            onRetry = ::reloadLibrary,
                            refreshing = false,
                            onRefresh = ::reloadLibrary,
                            pullState = rememberPullToRefreshState(),
                            contentPadding = sharedPagePadding,
                            links = libraryLinks,
                            deviceItems = libraryDeviceItems,
                            showTitle = false,
                        )
                        destination == DesktopDestination.HISTORY -> DesktopHistoryPage(
                            // The account's history when there is one, and what
                            // this computer played when there is not.
                            history = remoteHistory.ifEmpty { history },
                            onSongClick = { playSong(it, source = DesktopQueueSource(DesktopStrings["history", "History"], PlaybackSourceType.HISTORY)) },
                            onDownload = ::downloadSong,
                            onAddToPlaylist = { playlistTarget = it },
                            downloadedIds = downloads.map(Song::videoId).toSet(),
                            downloadInProgress = downloadInProgress,
                            contentPadding = contentPadding,
                            menu = { song -> songMenu(song) },
                        )
                        destination == DesktopDestination.DOWNLOADS -> Box(Modifier.fillMaxSize()) {
                            DesktopDownloadsPage(
                                downloads = downloads,
                                onSongClick = { playSong(it, source = DesktopQueueSource(DesktopStrings["downloads", "Downloads"], PlaybackSourceType.BROWSE)) },
                                contentPadding = contentPadding,
                                menu = { song -> songMenu(song) },
                            )
                            // Only while there is a queue to look at.
                            if (downloadInProgress.isNotEmpty()) {
                                DesktopActionButton(
                                    "Queue · ${downloadInProgress.size}",
                                    MusesIcons.Download,
                                    onClick = { overlays.downloadManager = true },
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(end = 28.dp, bottom = 28.dp + contentPadding.calculateBottomPadding()),
                                )
                            }
                        }
                        destination == DesktopDestination.LOCAL_MUSIC -> DesktopLocalMusicPage(
                            songs = localSongs,
                            onSongClick = { playSong(it, source = DesktopQueueSource(DesktopStrings["local_music", "Local Music"], PlaybackSourceType.BROWSE)) },
                            contentPadding = contentPadding,
                            menu = { song -> songMenu(song) },
                        )
                    }
                }
                }

            }
        }
        }
    }

}

private data class DesktopShellCallbacks(
    val song: Song?,
    val isPlaying: Boolean,
    val isLoading: Boolean,
    val previousEnabled: Boolean,
    val progress: Float,
    val volume: Float,
    val shuffle: Boolean,
    val repeatMode: DesktopRepeatMode,
    val onPlayPause: () -> Unit,
    val onPrevious: () -> Unit,
    val onNext: () -> Unit,
    val onShuffleChange: (Boolean) -> Unit,
    val onRepeatModeChange: (DesktopRepeatMode) -> Unit,
    val onOpenNowPlaying: () -> Unit,
    val onVolumeChange: (Float) -> Unit,
    val onOpenAudioOutput: () -> Unit,
    val onOpenLyrics: () -> Unit,
    val onOpenQueue: () -> Unit,
    val sidePanel: DesktopSidePanel?,
    val accountAvatar: String?,
    val onOpenAccounts: () -> Unit,
    val canGoBack: Boolean,
    val onBack: () -> Unit,
    val canGoForward: Boolean,
    val onForward: () -> Unit,
)

@Composable
private fun DesktopTopBar(
    common: DesktopShellCallbacks,
    destination: DesktopDestination,
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onDestinationSelected: (DesktopDestination) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenHomeSections: () -> Unit,
    compact: Boolean,
) {
    val titleBarEnabled by DesktopTitleBarSetting.enabled.collectAsState()
    val inlineCaption = DesktopCaptionPlacement.place( // UI U3 hook: one set of window buttons, see DesktopCaptionPlacement
        drawsOwnWindowFrame = DesktopPlatform.drawsOwnWindowFrame,
        titleBarEnabled = titleBarEnabled,
        panelMode = DesktopEdgePanel.mode.collectAsState().value,
        modernInterface = true,
        compact = compact,
    ) == DesktopCaptionPlace.TOP_BAR
    val reduceMotion by DesktopAppearanceSettings.reduceAnimation.collectAsState()
    var searchOpen by remember { mutableStateOf(false) }
    var accountMenuOpen by remember { mutableStateOf(false) }
    // EDGE 3 hook: an open menu keeps the side panel from sliding away.
    DisposableEffect(accountMenuOpen) {
        DesktopEdgePanel.setPopupOpen(accountMenuOpen)
        onDispose { if (accountMenuOpen) DesktopEdgePanel.setPopupOpen(false) }
    }
    val edgeEnabled by DesktopEdgeSettings.values.collectAsState()
    val searchFocusRequester = remember { FocusRequester() }
    // A phone-sized window or a portrait screen: Back, Forward and Customise move into the account
    // menu, and the search field takes the strip while it is open.
    val windowWidth = rememberWindowWidthDp()
    // COMPACT P11 hook: below Medium the tabs are icons and Back / Forward / Customise fold into the profile menu.
    val iconTabs = DesktopSizeClassMath.tabsIconOnly(LocalDesktopSizeClass.current)
    val narrow = iconTabs || DesktopDisplayGeometry.isNarrow(windowWidth.value)
    val buttonSize = DesktopAdaptiveMath.topBarTarget(LocalDesktopWindowClass.current, 34f).dp.forTouch() // 360 T2 hook
    val captionReserve = if (inlineCaption) 76.dp else 0.dp
    val searchWidth by animateDpAsState(
        targetValue = if (searchOpen) {
            if (narrow) {
                (windowWidth - captionReserve - 16.dp - (buttonSize * 2 + 12.dp)).coerceAtLeast(96.dp)
            } else if (compact) 132.dp else 340.dp
        } else {
            0.dp
        },
        animationSpec = MusesMotion.expand(reduceMotion),
        label = "modernSearchWidth",
    )
    LaunchedEffect(searchOpen) {
        if (searchOpen) runCatching { searchFocusRequester.requestFocus() }
    }
    val tabs = listOf(
        DesktopDestination.LISTEN_NOW to "Home",
        DesktopDestination.EXPLORE to "Explore",
        DesktopDestination.LIBRARY to "Library",
    )
    val tabIcons = listOf(MusesIcons.Home, MusesIcons.Explore, MusesIcons.Library) // COMPACT P11 hook
    val tabWidth = if (narrow) 52.dp else if (compact) 64.dp else 82.dp
    val activeIndex = tabs.indexOfFirst { it.first == destination }.coerceAtLeast(0)
    val slide by animateFloatAsState(activeIndex.toFloat(), MusesMotion.settle(reduceMotion), label = "navigationPill")

    DesktopTitleBarDragArea(Modifier.fillMaxWidth().height(64.dp)) {
        Box(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxSize().desktopWindowGlass(DesktopChromeEdge.BOTTOM).padding(horizontal = if (narrow) 8.dp else 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (narrow) 4.dp else 8.dp),
            ) {
                if (inlineCaption) DesktopWindowButtons()
                if (!narrow && destination == DesktopDestination.LISTEN_NOW) DesktopSpringButton(onClick = onOpenHomeSections, size = buttonSize) {
                    Icon(Icons.Rounded.Tune, "Customise Home", tint = DesktopSecondary, modifier = Modifier.size(19.dp))
                }
                val liquidChrome = rememberDesktopLiquidChromeActive() // LIQUID L4 hook
                // Song rows and menus take the liquid-glass hover / selection look while liquid glass is the material.
                SideEffect { LiquidRowSelection.enabled = liquidChrome }
                DisposableEffect(Unit) { onDispose { LiquidRowSelection.enabled = false } }
                val tabPress = remember { List(tabs.size) { MutableInteractionSource() } } // LIQUID L4 hook
                val tabPressStates = tabPress.map { it.collectIsPressedAsState().value } // LIQUID L4 hook
                val navPressed = tabPressStates.any { it } // LIQUID L4 hook
                // A narrow bar has no room for both: the open search field replaces the tabs.
                if (!(narrow && searchOpen)) Box(
                    Modifier.height(40.dp.forTouch())
                        .then( // LIQUID L4 hook: the tab group is one liquid piece; the selector is a second piece that fuses with it
                            if (liquidChrome) Modifier.liquidSurface(DesktopLiquidChrome.NAV_ID, DesktopLiquidChrome.CAPSULE_DP.dp, DesktopLiquidChrome.MERGE_DP.dp)
                            else Modifier,
                        ),
                ) {
                    if (liquidChrome) {
                        // LIQUID L4 hook: the layout box sits on the active tab and the glass chases it with the follow
                        // spring; the accent tint is shifted back by (slide - index) so it moves once, not twice.
                        Box(
                            Modifier.align(Alignment.CenterStart).width(tabWidth).fillMaxHeight()
                                .offset { IntOffset(DesktopLiquidChrome.selectorOffsetPx(activeIndex, tabWidth.toPx()), 0) }
                                .liquidSurface(
                                    DesktopLiquidChrome.NAV_SELECTION_ID,
                                    DesktopLiquidChrome.CAPSULE_DP.dp,
                                    DesktopLiquidChrome.MERGE_DP.dp,
                                    follow = true,
                                    pressed = navPressed,
                                ),
                        ) {
                            Box(
                                Modifier.fillMaxSize()
                                    .graphicsLayer { translationX = DesktopLiquidChrome.tintTranslationPx(slide, activeIndex, tabWidth.toPx()) }
                                    .clip(RoundedCornerShape(percent = 50))
                                    .background(DesktopAccent.copy(alpha = 0.20f)),
                            )
                        }
                    } else {
                        Box(
                            Modifier.align(Alignment.CenterStart).width(tabWidth).fillMaxHeight()
                                .graphicsLayer { translationX = slide * tabWidth.toPx() }
                                .clip(RoundedCornerShape(percent = 50))
                                .background(DesktopAccent.copy(alpha = 0.20f))
                                .glassOverlay(RoundedCornerShape(percent = 50)), // UI U9 hook: liquid glass on the top-nav selector
                        )
                    }
                    Row {
                        tabs.forEachIndexed { index, (tab, label) ->
                            val active = destination == tab
                            Box(
                                Modifier.width(tabWidth).fillMaxHeight().clip(RoundedCornerShape(percent = 50))
                                    .clickable(interactionSource = tabPress[index], indication = LocalIndication.current, onClick = { onDestinationSelected(tab) }) // LIQUID L4 hook
                                    .padding(horizontal = 9.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (iconTabs) {
                                    Icon(tabIcons[index], label, tint = if (active) Color.White else DesktopSecondary, modifier = Modifier.size(20.dp)) // COMPACT P11 hook
                                } else {
                                    Text(label, color = if (active) Color.White else DesktopSecondary, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                if (!narrow) DesktopSpringButton(onClick = common.onBack, enabled = common.canGoBack, size = buttonSize) {
                    Icon(Icons.Rounded.ArrowBack, "Back", tint = if (common.canGoBack) Color.White else DesktopSecondary.copy(alpha = 0.4f))
                }
                DesktopSpringButton(
                    onClick = { searchOpen = !searchOpen; if (searchOpen) onDestinationSelected(DesktopDestination.SEARCH) },
                    size = buttonSize,
                ) {
                    Icon(if (searchOpen) Icons.Rounded.Close else MusesIcons.Search, if (searchOpen) "Close search" else "Search", tint = if (searchOpen) Color.White else DesktopSecondary, modifier = Modifier.size(19.dp))
                }
                if (!narrow) DesktopSpringButton(onClick = common.onForward, enabled = common.canGoForward, size = buttonSize) {
                    Icon(Icons.Rounded.ArrowForward, "Forward", tint = if (common.canGoForward) Color.White else DesktopSecondary.copy(alpha = 0.4f))
                }
                Box {
                    DesktopAccountButton(avatar = common.accountAvatar) { accountMenuOpen = true }
                    if (accountMenuOpen) DismissOnDisplayChange { accountMenuOpen = false }
                    DropdownMenu(expanded = accountMenuOpen, onDismissRequest = { accountMenuOpen = false }) {
                        if (narrow) {
                            if (common.canGoBack) DropdownMenuItem(text = { Text("Back") }, onClick = { accountMenuOpen = false; common.onBack() })
                            if (common.canGoForward) DropdownMenuItem(text = { Text("Forward") }, onClick = { accountMenuOpen = false; common.onForward() })
                            if (destination == DesktopDestination.LISTEN_NOW) DropdownMenuItem(text = { Text("Customise Home") }, onClick = { accountMenuOpen = false; onOpenHomeSections() })
                        }
                        DropdownMenuItem(text = { Text("Switch account") }, onClick = { accountMenuOpen = false; common.onOpenAccounts() })
                        DropdownMenuItem(text = { Text("History") }, onClick = { accountMenuOpen = false; onOpenHistory() })
                        DropdownMenuItem(text = { Text("Settings") }, onClick = { accountMenuOpen = false; onOpenSettings() })
                        // EDGE 3 hook: the "Side panel" entry (only while the feature is on in Settings).
                        if (edgeEnabled.enabled) DropdownMenuItem(text = { Text("Side panel") }, onClick = { accountMenuOpen = false; DesktopEdgeSettings.togglePanelIfEnabled() })
                    }
                }
            }
            Box(
                Modifier.align(Alignment.CenterEnd).padding(end = if (narrow) (buttonSize * 2 + 12.dp) else (134.dp + buttonSize + 8.dp))
                    .width(searchWidth).height(38.dp.forTouch())
                    .graphicsLayer { alpha = if (searchOpen) 1f else 0f },
            ) {
                DesktopSearchField(
                    query = query,
                    onQueryChange = onQueryChange,
                    onSearch = onSearch,
                    focusRequester = searchFocusRequester,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            HorizontalDivider(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), thickness = 1.dp, color = desktopChromeDivider())
        }
    }
}

@Composable
private fun DesktopLegacyTopBar(common: DesktopShellCallbacks, compact: Boolean) {
    val titleBarEnabled by DesktopTitleBarSetting.enabled.collectAsState()
    // COMPACT P11 hook: the window buttons stay in the sidebar head only while the full sidebar is shown (Wide).
    val sidebarPlacement = DesktopSizeClassMath.sidebarPlacement(LocalDesktopSizeClass.current, false)
    val sidebarDrawer = LocalDesktopSidebarDrawer.current
    val inlineCaption = DesktopCaptionPlacement.place( // UI U3 hook: one set of window buttons, see DesktopCaptionPlacement
        drawsOwnWindowFrame = DesktopPlatform.drawsOwnWindowFrame,
        titleBarEnabled = titleBarEnabled,
        panelMode = DesktopEdgePanel.mode.collectAsState().value,
        modernInterface = false,
        compact = compact || sidebarPlacement != DesktopSidebarPlacement.FULL,
    ) == DesktopCaptionPlace.TOP_BAR
    DesktopTitleBarDragArea(Modifier.fillMaxWidth().height(64.dp)) {
        Box(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxSize().desktopWindowGlass(DesktopChromeEdge.BOTTOM).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (inlineCaption) DesktopWindowButtons()
                if (sidebarPlacement == DesktopSidebarPlacement.DRAWER && sidebarDrawer != null) { // COMPACT P11 hook: menu button opens the sidebar drawer
                    DesktopToolbarButton(onClick = { sidebarDrawer.open = !sidebarDrawer.open }, size = 32.dp) {
                        Icon(Icons.Rounded.Menu, "Menu", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
                Image(
                    painter = painterResource(Res.drawable.logo_mark),
                    contentDescription = "Muses",
                    modifier = Modifier.size(width = 28.dp, height = 18.dp),
                )
                Spacer(Modifier.width(12.dp))
                DesktopToolbarButton(onClick = common.onBack, enabled = common.canGoBack, size = 32.dp) {
                    Icon(Icons.Rounded.ArrowBack, DesktopStrings["back", "Back"], tint = if (common.canGoBack) Color.White else DesktopSecondary.copy(alpha = 0.4f), modifier = Modifier.size(20.dp))
                }
                if (!compact) {
                    DesktopToolbarButton(onClick = { common.onShuffleChange(!common.shuffle) }, size = 32.dp) {
                        Icon(MusesIcons.Shuffle, DesktopStrings["shuffle", "Shuffle"], tint = if (common.shuffle) Color.White else Color.White.copy(alpha = 0.45f), modifier = Modifier.size(18.dp))
                    }
                    DesktopToolbarButton(onClick = common.onPrevious, enabled = common.previousEnabled, size = 32.dp) {
                        Icon(Icons.Rounded.FastRewind, "Previous", tint = if (common.previousEnabled) Color.White else DesktopSecondary.copy(alpha = 0.4f), modifier = Modifier.size(20.dp))
                    }
                    DesktopToolbarButton(onClick = common.onPlayPause, size = 32.dp) {
                        // Artwork transition: the particles fill the wait, so no spinner while it is active.
                        val artActive by DesktopArtTransition.active.collectAsState()
                        if (common.isLoading && !artActive) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                        else Icon(if (common.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (common.isPlaying) "Pause" else "Play", tint = Color.White, modifier = Modifier.size(23.dp))
                    }
                    DesktopToolbarButton(onClick = common.onNext, size = 32.dp) {
                        Icon(Icons.Rounded.FastForward, DesktopStrings["widget_next", "Next"], tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    DesktopToolbarButton(onClick = { common.onRepeatModeChange(common.repeatMode.next()) }, size = 32.dp) {
                        Icon(MusesIcons.Repeat, "Repeat ${common.repeatMode.label()}", tint = if (common.repeatMode == DesktopRepeatMode.OFF) DesktopSecondary else DesktopAccent, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.weight(1f))
                    Box(
                        Modifier.widthIn(min = 96.dp, max = 420.dp).weight(1f).height(46.dp) // 360 T2 hook: min was 220 dp
                            .clip(RoundedCornerShape(6.dp)).desktopBarGlass(RoundedCornerShape(6.dp), liquid = false)
                            .clickable(onClick = common.onOpenNowPlaying),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (common.song == null) Text("Now playing", color = DesktopSecondary)
                        else Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                            DesktopArtwork(common.song.thumbnailUrl, Modifier.size(44.dp).clip(RoundedCornerShape(5.dp)), px = ROW_ART_PX)
                            Column(Modifier.weight(1f).padding(horizontal = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(common.song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                                Text(common.song.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, color = DesktopSecondary, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.Rounded.VolumeUp, "Volume", tint = DesktopSecondary, modifier = Modifier.size(17.dp))
                    DesktopThinSlider(value = common.volume, onValueChange = common.onVolumeChange, idleHeight = 4.dp, activeHeight = 8.dp, modifier = Modifier.width(78.dp))
                    DesktopToolbarButton(onClick = common.onOpenAudioOutput, size = 32.dp) { Icon(Icons.Rounded.Headphones, "Audio output", tint = DesktopSecondary, modifier = Modifier.size(19.dp)) }
                    DesktopToolbarButton(onClick = common.onOpenLyrics, size = 32.dp) { Icon(MusesIcons.LyricsQuote, "Lyrics", tint = if (common.sidePanel == DesktopSidePanel.LYRICS) Color.White else DesktopSecondary, modifier = Modifier.size(19.dp)) }
                    DesktopToolbarButton(onClick = common.onOpenQueue, size = 32.dp) { Icon(MusesIcons.Queue, "Queue", tint = if (common.sidePanel == DesktopSidePanel.QUEUE) Color.White else DesktopSecondary, modifier = Modifier.size(19.dp)) }
                } else {
                    Spacer(Modifier.weight(1f))
                }
                DesktopAccountButton(avatar = common.accountAvatar, onClick = common.onOpenAccounts)
            }
            HorizontalDivider(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), thickness = 1.dp, color = desktopChromeDivider())
        }
    }
}

@Composable
internal fun DesktopToolbarButton(
    onClick: () -> Unit,
    enabled: Boolean = true,
    size: Dp = 36.dp,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .desktopHoverWash()
            .clickable(
                enabled = enabled,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

// STUDIO G3 hook: visibility only (was private)
@Composable
internal fun DesktopSpringButton(
    onClick: () -> Unit,
    enabled: Boolean = true,
    size: Dp = 36.dp,
    content: @Composable () -> Unit,
) {
    val reduceMotion by DesktopAppearanceSettings.reduceAnimation.collectAsState()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> 0.92f
            hovered -> 1.12f
            else -> 1f
        },
        animationSpec = MusesMotion.press(reduceMotion),
        label = "modernButtonPress",
    )
    Box(
        Modifier.size(size.forTouch()).graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(if (hovered) Color.White.copy(alpha = 0.08f) else Color.Transparent)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun DesktopSidebar(
    destination: DesktopDestination,
    settingsOpen: Boolean,
    accountPlaylists: List<ShelfItem>,
    localPlaylists: List<DesktopPlaylist>,
    openedCollectionId: String?,
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onDestinationSelected: (DesktopDestination) -> Unit,
    onOpenAccountPlaylist: (ShelfItem) -> Unit,
    onOpenLocalPlaylist: (DesktopPlaylist) -> Unit,
    onOpenSettings: () -> Unit,
    /** Search was picked: the sidebar's box is the page's field, so it takes the focus. */
    focusSearch: Boolean,
    onSearchFocused: () -> Unit,
) {
    val sidebarMode = LocalDesktopSidebarMode.current // COMPACT P11 hook
    if (sidebarMode == DesktopSidebarMode.RAIL) { // COMPACT P11 hook: Medium shows icons only, no labels
        val railQueued by DesktopDownloadQueue.active.collectAsState()
        DesktopSidebarRail(
            items = listOf(
                DesktopRailItem(MusesIcons.Search, "Search", destination == DesktopDestination.SEARCH) { onDestinationSelected(DesktopDestination.SEARCH) },
                DesktopRailItem(MusesIcons.Home, "Home", destination == DesktopDestination.LISTEN_NOW) { onDestinationSelected(DesktopDestination.LISTEN_NOW) },
                DesktopRailItem(MusesIcons.Explore, "Explore", destination == DesktopDestination.EXPLORE) { onDestinationSelected(DesktopDestination.EXPLORE) },
                DesktopRailItem(MusesIcons.Library, "Library", destination == DesktopDestination.LIBRARY) { onDestinationSelected(DesktopDestination.LIBRARY) },
                DesktopRailItem(MusesIcons.Clock, "History", destination == DesktopDestination.HISTORY, dividerBefore = true) { onDestinationSelected(DesktopDestination.HISTORY) },
                DesktopRailItem(
                    MusesIcons.Download,
                    if (railQueued.isEmpty()) "Downloads" else "Downloads · ${railQueued.size}",
                    destination == DesktopDestination.DOWNLOADS,
                ) { onDestinationSelected(DesktopDestination.DOWNLOADS) },
                DesktopRailItem(MusesIcons.Library, "Local Music", destination == DesktopDestination.LOCAL_MUSIC) { onDestinationSelected(DesktopDestination.LOCAL_MUSIC) },
            ),
            footer = DesktopRailItem(Icons.Rounded.Settings, "Settings", settingsOpen) { onOpenSettings() },
        )
        return
    }
    val searchFocusRequester = remember { FocusRequester() }
    LaunchedEffect(focusSearch) {
        if (focusSearch) {
            runCatching { searchFocusRequester.requestFocus() }
            onSearchFocused()
        }
    }
    val windowInfo = LocalWindowInfo.current
    var searchFocused by remember { mutableStateOf(false) }
    var restoreSearchFocus by remember { mutableStateOf(false) }

    LaunchedEffect(windowInfo.isWindowFocused) {
        if (!windowInfo.isWindowFocused) {
            restoreSearchFocus = searchFocused
        } else if (restoreSearchFocus) {
            // Let the desktop window finish its activation before asking Compose to put the native
            // text input target back in focus.
            yield()
            searchFocusRequester.requestFocus()
            restoreSearchFocus = false
        }
    }

    val titleBarEnabled by DesktopTitleBarSetting.enabled.collectAsState()
    val inlineCaption = DesktopCaptionPlacement.place( // UI U3 hook: one set of window buttons, see DesktopCaptionPlacement
        drawsOwnWindowFrame = DesktopPlatform.drawsOwnWindowFrame,
        titleBarEnabled = titleBarEnabled,
        panelMode = DesktopEdgePanel.mode.collectAsState().value,
        modernInterface = false,
        compact = sidebarMode != DesktopSidebarMode.FULL, // COMPACT P11 hook: the drawer has no window buttons (the top bar has them)
    ) == DesktopCaptionPlace.SIDEBAR
    Box(
        Modifier
            .width(220.dp)
            .fillMaxHeight()
            .desktopWindowGlass(DesktopChromeEdge.END, fade = 0.07f),
    ) {
        Column(Modifier.fillMaxSize()) {
            // The sidebar runs to the top of the window, so its head is the window's caption: the
            // three buttons, and room to take hold of the window by.
            if (inlineCaption) {
                DesktopTitleBarDragArea(Modifier.fillMaxWidth().height(SIDEBAR_CAPTION_HEIGHT)) {
                    Box(Modifier.fillMaxSize().padding(start = 10.dp), contentAlignment = Alignment.CenterStart) {
                        DesktopWindowButtons()
                    }
                }
            }
        Column(
            Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = if (inlineCaption) 4.dp else 16.dp, bottom = 16.dp),
        ) {
            DesktopSearchField(
                query = query,
                onQueryChange = onQueryChange,
                onSearch = onSearch,
                focusRequester = searchFocusRequester,
                onFocusChanged = { searchFocused = it },
            )
            Spacer(Modifier.height(20.dp))
            DesktopSidebarItem(MusesIcons.Home, DesktopStrings["home", "Home"], destination == DesktopDestination.LISTEN_NOW) {
                onDestinationSelected(DesktopDestination.LISTEN_NOW)
            }
            DesktopSidebarItem(MusesIcons.Explore, "Explore", destination == DesktopDestination.EXPLORE) {
                onDestinationSelected(DesktopDestination.EXPLORE)
            }
            DesktopSidebarItem(MusesIcons.Library, "Library", destination == DesktopDestination.LIBRARY) {
                onDestinationSelected(DesktopDestination.LIBRARY)
            }
            DesktopSidebarItem(MusesIcons.Search, "Search", destination == DesktopDestination.SEARCH) {
                onDestinationSelected(DesktopDestination.SEARCH)
            }
            Spacer(Modifier.height(6.dp))
            HorizontalDivider(color = desktopChromeDivider())
            Spacer(Modifier.height(12.dp))
            DesktopSidebarItem(MusesIcons.Clock, "History", destination == DesktopDestination.HISTORY) {
                onDestinationSelected(DesktopDestination.HISTORY)
            }
            val queued by DesktopDownloadQueue.active.collectAsState()
            DesktopSidebarItem(
                MusesIcons.Download,
                if (queued.isEmpty()) "Downloads" else "Downloads · ${queued.size}",
                destination == DesktopDestination.DOWNLOADS,
            ) {
                onDestinationSelected(DesktopDestination.DOWNLOADS)
            }
            DesktopSidebarItem(MusesIcons.Library, "Local Music", destination == DesktopDestination.LOCAL_MUSIC) {
                onDestinationSelected(DesktopDestination.LOCAL_MUSIC)
            }
            Spacer(Modifier.height(6.dp))
            HorizontalDivider(color = desktopChromeDivider())
            Spacer(Modifier.height(12.dp))
            val touchScroll4470 = rememberLazyListState() // 360 T3 hook
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f).desktopTouchScroll(touchScroll4470), // 360 T3 hook
                state = touchScroll4470,
                contentPadding = PaddingValues(bottom = 8.dp),
            ) {
                items(accountPlaylists, key = { "account:${it.browseId}" }) { playlist ->
                    DesktopSidebarItem(
                        Icons.AutoMirrored.Rounded.PlaylistPlay,
                        playlist.title,
                        openedCollectionId == playlist.browseId,
                    ) { onOpenAccountPlaylist(playlist) }
                }
                items(localPlaylists, key = { "local:${it.id}" }) { playlist ->
                    DesktopSidebarItem(
                        Icons.AutoMirrored.Rounded.PlaylistPlay,
                        playlist.title,
                        openedCollectionId == playlist.id,
                    ) { onOpenLocalPlaylist(playlist) }
                }
                if (accountPlaylists.isEmpty() && localPlaylists.isEmpty()) {
                    item {
                        Text(
                            "Your playlists will appear here",
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp),
                            color = DesktopSecondary.copy(alpha = 0.68f),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            HorizontalDivider(color = desktopChromeDivider())
            Spacer(Modifier.height(8.dp))
            DesktopSidebarItem(Icons.Rounded.Settings, "Settings", settingsOpen) {
                onOpenSettings()
            }
        }
        }
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .width(1.dp)
                .fillMaxHeight()
                .background(desktopChromeDivider()),
        )
    }
}

@Composable
private fun DesktopSidebarItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val fluid by DesktopFluiditySettings.enabled.collectAsState()
    val highlight by animateColorAsState(
        targetValue = if (selected) Color.White.copy(alpha = if (fluid) 0.16f else 0.12f) else Color.Transparent,
        animationSpec = if (fluid) tween(280) else tween(0),
        label = "sidebarHighlight",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(7.dp))
            .background(highlight)
            .fluidClickable(onClick)
            .padding(horizontal = 9.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, label, tint = if (selected) DesktopAccent else DesktopSecondary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            label,
            color = if (selected) Color.White else DesktopSecondary,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun DesktopFloatingMiniPlayer(
    song: Song,
    isPlaying: Boolean,
    previousEnabled: Boolean,
    progress: Float,
    positionMs: Long,
    durationMs: Long,
    shuffle: Boolean,
    repeatMode: DesktopRepeatMode,
    onShuffleChange: (Boolean) -> Unit,
    onRepeatModeChange: (DesktopRepeatMode) -> Unit,
    onExpandPlayer: () -> Unit,
    onOpenPillStudio: () -> Unit,
    artworkModifier: Modifier = Modifier,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onMoreLyrics: () -> Unit,
    onMoreQueue: () -> Unit,
    onMoreOutput: () -> Unit,
) {
    var moreOpen by remember { mutableStateOf(false) }
    var castPickerOpen by remember { mutableStateOf(false) } // CAST P21 hook
    val dockInteraction = remember { MutableInteractionSource() }
    val dockHovered by dockInteraction.collectIsHoveredAsState()
    val reduceMotion by DesktopAppearanceSettings.reduceAnimation.collectAsState()
    val maxWidth by DesktopMiniPlayerAppearance.width.collectAsState()
    val cornerRadius by DesktopMiniPlayerAppearance.cornerRadius.collectAsState()
    val surfaceContrast by DesktopMiniPlayerAppearance.contrast.collectAsState()
    val rimStrength by DesktopMiniPlayerAppearance.rim.collectAsState()
    val custom by DesktopAdvancedAppearance.config.collectAsState()
    val pill = custom.pillConfig
    // On a phone-sized window the pill keeps artwork, title, previous/play/next and More; shuffle and
    // repeat move into More (they already do whenever they are hidden), and with fingers' worth of
    // buttons previous goes too.
    val pillNarrow = DesktopDisplayGeometry.isNarrow(rememberWindowWidthDp().value)
    val pillTouch = LocalDesktopTouchMode.current
    val entrance = remember { Animatable(0f) }
    LaunchedEffect(song.videoId, reduceMotion) {
        entrance.snapTo(0f)
        entrance.animateTo(1f, MusesMotion.settle(reduceMotion))
    }
    val shape: Shape = when (pill.shape) {
        DesktopPillShape.PILL -> RoundedCornerShape(percent = 50)
        DesktopPillShape.ROUNDED_RECTANGLE -> RoundedCornerShape(cornerRadius.coerceIn(0, 48).dp)
        DesktopPillShape.SQUIRCLE -> RoundedCornerShape(percent = 36)
        DesktopPillShape.CUSTOM_RADIUS -> RoundedCornerShape(pill.cornerRadius.coerceIn(0, 48).dp)
    }
    val adaptive = LocalDesktopAdaptive.current // 360 T2 hook
    val sizeClassNow = LocalDesktopSizeClass.current // P12 hook (P11 size class)
    val dockHeightWanted = when (custom.miniPlayerHeight) {
        DesktopMiniPlayerHeight.COMPACT -> 60.dp
        DesktopMiniPlayerHeight.DEFAULT -> 72.dp
        DesktopMiniPlayerHeight.LARGE -> 84.dp
    }
    val dockHeight = DesktopAdaptiveMath.pillHeight(dockHeightWanted.value, adaptive.windowClass).dp // 360 T2 hook
    val pillTrim = pillNarrow || DesktopCompactMath.hideSecondary(sizeClassNow) // P12 hook: shuffle/repeat live in More
    val pillProgress = custom.miniPlayerProgress != DesktopMiniProgress.HIDDEN && DesktopCompactMath.pillShowsProgress(sizeClassNow) // P12 hook
    val artShape = when (custom.miniPlayerArtShape) {
        DesktopArtworkShape.SQUARE -> RoundedCornerShape(0.dp)
        DesktopArtworkShape.ROUNDED -> RoundedCornerShape(10.dp)
        DesktopArtworkShape.CIRCLE -> CircleShape
    }
    val artSizeRaw = when (pill.artSize) {
        DesktopPillArtSize.SMALL -> 36.dp
        DesktopPillArtSize.MEDIUM -> (dockHeight - 24.dp).coerceIn(40.dp, 52.dp)
        DesktopPillArtSize.LARGE -> (dockHeight - 12.dp).coerceIn(48.dp, 64.dp)
    }
    // ODEON-FIX: the artwork must fit inside the pill, with room from the rounded ends.
    val artSize = minOf(artSizeRaw, dockHeight - 14.dp)
    val showArt = custom.miniPlayerArtwork && "artwork" in pill.zones.values.flatten() && "artwork" !in pill.hiddenElements && pill.artPlacement != DesktopPillArtPlacement.HIDDEN
    val showMetadata = custom.miniPlayerMetadata && "metadata" in pill.zones.values.flatten() && "metadata" !in pill.hiddenElements
    val spinAnim = remember { Animatable(0f) }
    LaunchedEffect(isPlaying, reduceMotion, pill.spinWhilePlaying, pill.spinRpm, pill.spinClockwise, pill.spinPause) {
        if (reduceMotion || !pill.spinWhilePlaying || !isPlaying) {
            when {
                reduceMotion -> spinAnim.snapTo(0f)
                pill.spinPause == DesktopPillSpinPause.RETURN_TO_ZERO -> spinAnim.animateTo(0f, spring(stiffness = 420f))
                pill.spinPause == DesktopPillSpinPause.EASE_TO_STOP -> {
                    val stopAt = (spinAnim.value / 360f).roundToInt() * 360f
                    spinAnim.animateTo(stopAt, spring(stiffness = 320f))
                }
                else -> spinAnim.stop()
            }
            return@LaunchedEffect
        }
        val direction = if (pill.spinClockwise) 360f else -360f
        while (true) {
            spinAnim.animateTo(
                targetValue = spinAnim.value + direction,
                animationSpec = tween(durationMillis = (60_000 / pill.spinRpm.coerceIn(5, 60)).coerceAtLeast(250), easing = LinearEasing),
            )
        }
    }
    Box(
        Modifier
            .widthIn(max = maxWidth.dp)
            .fillMaxWidth()
            .height(dockHeight)
            .clip(shape)
            .then(
                when (custom.miniPlayerMaterial) {
                    DesktopMiniPlayerMaterial.GLASS -> Modifier.desktopBarGlass(shape, rimStrength)
                    DesktopMiniPlayerMaterial.SOLID -> Modifier.background(Color(0xFF17171B), shape).border(1.dp, Color.White.copy(alpha = rimStrength), shape)
                    DesktopMiniPlayerMaterial.ACCENT -> Modifier.background(DesktopAccent.copy(alpha = 0.36f), shape).border(1.dp, Color.White.copy(alpha = rimStrength), shape)
                },
            )
            .hoverable(dockInteraction)
            .artNoFire() // UI U6 hook
            .fluidClickable { if (pill.clickAction == DesktopPillClickAction.OPEN_PLAYER && custom.miniPlayerTapExpands) onExpandPlayer() }
            .graphicsLayer {
                alpha = entrance.value
                translationY = (1f - entrance.value) * 14.dp.toPx()
            }
            .padding(horizontal = if (pillNarrow) 10.dp else 16.dp, vertical = 6.dp),
    ) {
        // Keep a controlled dark veil over the moving album palette so the title, time and
        // transport icons remain legible over bright artwork. The underlying glass still shows.
        val veilBase = if (custom.miniPlayerMaterial == DesktopMiniPlayerMaterial.GLASS) surfaceContrast else surfaceContrast * 0.45f
        val veil = DesktopAdaptiveMath.pillVeil(veilBase, adaptive.windowClass, adaptive.isPortrait) // 360 T2 hook: page text never shows through
        Box(Modifier.fillMaxSize().background(Color(0xFF080A12).copy(alpha = veil), shape))
        val drawPillElementRaw: @Composable (String) -> Unit = { id ->
            if (id !in pill.hiddenElements && DesktopCompactMath.pillShows(id, sizeClassNow)) when (id) { // P12 hook
                "artwork" -> if (showArt) DesktopPillArtwork(song, artworkModifier, artSize, artShape, spinAnim.value, reduceMotion || pill.trackAnimation == DesktopPillAnimation.NONE, pill.trackAnimationMs)
                "metadata" -> if (showMetadata || pillProgress) Column(Modifier.fillMaxWidth()) {
                    if (showMetadata) {
                        Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
                        Text(song.artist, color = DesktopSecondary, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (pillProgress) { // P12 hook
                        Spacer(Modifier.height(3.dp))
                        val progressHeight = if (custom.miniPlayerProgress == DesktopMiniProgress.FULL) 4.dp else 2.dp
                        Box(Modifier.fillMaxWidth().height(progressHeight).background(Color.White.copy(alpha = 0.20f))) {
                            Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxSize().background(DesktopAccent))
                        }
                        Text("${formatTime(positionMs)} / ${formatTime(durationMs)}", color = DesktopSecondary, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
                "previous" -> if (!(pillNarrow && pillTouch)) PillSkipButton(previous = true, onClick = onPrevious, tint = if (previousEnabled) Color.White else DesktopSecondary.copy(alpha = 0.4f), enabled = previousEnabled)
                "play" -> DesktopSpringButton(onClick = onPlayPause, size = 38.dp) {
                    PillPlayPauseIcon(isPlaying, 24.dp)
                }
                "next" -> PillSkipButton(previous = false, onClick = onNext, tint = Color.White)
                "shuffle" -> if (custom.miniPlayerShowShuffle && !pillNarrow) DesktopSpringButton(onClick = { onShuffleChange(!shuffle) }, size = 34.dp) {
                    Icon(MusesIcons.Shuffle, "Shuffle", tint = if (shuffle) Color.White else Color.White.copy(alpha = 0.45f), modifier = Modifier.size(17.dp))
                }
                "repeat" -> if (custom.miniPlayerShowRepeat && !pillNarrow) DesktopSpringButton(onClick = { onRepeatModeChange(repeatMode.next()) }, size = 34.dp) {
                    if (repeatMode == DesktopRepeatMode.ONE) Text("1", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                    else Icon(MusesIcons.Repeat, "Repeat ${repeatMode.label()}", tint = if (repeatMode == DesktopRepeatMode.OFF) Color.White.copy(alpha = 0.45f) else Color.White, modifier = Modifier.size(17.dp))
                }
                "buds" -> DesktopBudsPillSlot(preview = false) // BUDS B4 hook
                "more" -> Box {
                    DesktopSpringButton(onClick = { moreOpen = true }, size = 34.dp) { Icon(Icons.Rounded.MoreHoriz, "More playback options", tint = DesktopSecondary) }
                    if (moreOpen) DismissOnDisplayChange { moreOpen = false }
                    DropdownMenu(expanded = moreOpen, onDismissRequest = { moreOpen = false }) {
                        if (pillNarrow && pillTouch) DropdownMenuItem(text = { Text("Previous") }, onClick = { moreOpen = false; onPrevious() })
                        if (!custom.miniPlayerShowShuffle || pillTrim || "shuffle" in pill.hiddenElements) DropdownMenuItem(text = { Text(if (shuffle) "Turn shuffle off" else "Turn shuffle on") }, onClick = { moreOpen = false; onShuffleChange(!shuffle) })
                        if (!custom.miniPlayerShowRepeat || pillTrim || "repeat" in pill.hiddenElements) DropdownMenuItem(text = { Text("Repeat: ${repeatMode.label()}") }, onClick = { moreOpen = false; onRepeatModeChange(repeatMode.next()) })
                        DropdownMenuItem(text = { Text("Lyrics") }, onClick = { moreOpen = false; onMoreLyrics() })
                        DropdownMenuItem(text = { Text("Queue") }, onClick = { moreOpen = false; onMoreQueue() })
                        DropdownMenuItem(text = { Text("Audio output") }, onClick = { moreOpen = false; onMoreOutput() })
                        com.music.muses.desktop.cast.DesktopCastMenuItem(onOpen = { moreOpen = false; castPickerOpen = true }) // CAST P21 hook
                        DropdownMenuItem(text = { Text("Customise pill…") }, onClick = { moreOpen = false; onOpenPillStudio() })
                    }
                    if (castPickerOpen) com.music.muses.desktop.cast.CastPickerDialog(onDismiss = { castPickerOpen = false }) // CAST P21 hook
                }
            }
        }
        // Artwork transition: title/artist/progress and the controls fade in with the reveal; the artwork has its own.
        val drawPillElement: @Composable (String) -> Unit = { id ->
            if (id == "artwork" || id == "previous" || id == "play" || id == "next") drawPillElementRaw(id) else PillRevealFade { drawPillElementRaw(id) }
        }
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (id in pill.zones["left"].orEmpty()) drawPillElement(id)
            }
            Row(Modifier.weight(1f).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (id in pill.zones["center"].orEmpty()) drawPillElement(id)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (id in pill.zones["right"].orEmpty()) drawPillElement(id)
            }
        }
        // UI U1 hook: the hover pencil was removed; "Customise pill…" (menu) and the Settings tile still open Pill Studio.
        // desktopBarGlass/fluidGlass already paints the glass edge. A second inset outline here
        // made the dock read like a box nested inside another box, especially over bright art.
    }
}

@Composable
private fun DesktopPillArtwork(
    song: Song,
    artworkModifier: Modifier,
    size: Dp,
    shape: Shape,
    rotationDegrees: Float,
    instantTrackChange: Boolean,
    durationMs: Int,
) {
    // Artwork transition: while revealing, take the instant (non-Crossfade) path; otherwise unchanged.
    val artRevealing = rememberArtRevealing()
    Box(
        artworkModifier.size(size).artTransitionTarget().clip(shape).graphicsLayer { rotationZ = rotationDegrees },
    ) {
        val art = song.videoId to song.thumbnailUrl
        Crossfade(
            targetState = art,
            animationSpec = tween(durationMillis = if (instantTrackChange || artRevealing) 0 else durationMs.coerceIn(100, 800)),
                label = "pillArtworkTrackChange",
            ) { (_, thumbnail) -> DesktopArtwork(thumbnail, Modifier.fillMaxSize(), px = ROW_ART_PX) }
    }
}

@Composable
private fun DesktopLegacyBottomChrome(
    compact: Boolean,
    destination: DesktopDestination,
    song: Song?,
    isPlaying: Boolean,
    onDestinationSelected: (DesktopDestination) -> Unit,
    onExpand: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (compact && song != null) DesktopLegacyMiniPlayer(song, isPlaying, onExpand, onPlayPause, onNext)
        DesktopLegacyFloatingNavigation(destination, onDestinationSelected)
    }
}

@Composable
private fun DesktopLegacyFloatingNavigation(
    destination: DesktopDestination,
    onDestinationSelected: (DesktopDestination) -> Unit,
) {
    val tabs = listOf(
        DesktopDestination.LISTEN_NOW to (MusesIcons.Play to "Play"),
        DesktopDestination.EXPLORE to (MusesIcons.Explore to "Explore"),
        DesktopDestination.LIBRARY to (MusesIcons.Library to "Library"),
        DesktopDestination.SEARCH to (MusesIcons.Search to "Search"),
    )
    val selected = tabs.firstOrNull { it.first == destination }?.first ?: DesktopDestination.LIBRARY
    val shape = RoundedCornerShape(percent = 50)
    Surface(
        modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth().clip(shape).desktopBarGlass(shape, liquidId = DesktopLiquidChrome.BAR_BOTTOM_NAV_ID), // LIQUID L4 hook
        shape = shape,
        color = Color.Transparent,
        tonalElevation = 0.dp,
    ) {
        Row(Modifier.fillMaxWidth().padding(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            tabs.forEach { (item, iconLabel) ->
                val active = item == selected
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(percent = 50))
                        .background(if (active) DesktopAccent.copy(alpha = 0.18f) else Color.Transparent)
                        .fluidClickable { onDestinationSelected(item) }.padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(iconLabel.first, iconLabel.second, tint = if (active) DesktopAccent else DesktopSecondary, modifier = Modifier.size(20.dp))
                    Text(iconLabel.second, color = if (active) Color.White else DesktopSecondary, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun DesktopLegacyMiniPlayer(
    song: Song,
    isPlaying: Boolean,
    onExpand: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
) {
    val shape = RoundedCornerShape(percent = 50)
    Row(
        Modifier.widthIn(max = 440.dp).fillMaxWidth().clip(shape).desktopBarGlass(shape, liquidId = DesktopLiquidChrome.BAR_MINI_ID) // LIQUID L4 hook
            .fluidClickable(onExpand).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DesktopArtwork(song.thumbnailUrl, Modifier.size(40.dp).artTransitionTarget().clip(RoundedCornerShape(8.dp)), px = ROW_ART_PX)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            Text(song.artist, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = onPlayPause) { Icon(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (isPlaying) "Pause" else "Play", tint = Color.White) }
        IconButton(onClick = onNext) { Icon(Icons.Rounded.FastForward, DesktopStrings["widget_next", "Next"], tint = Color.White) }
    }
}

@Composable
internal fun DesktopSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester = remember { FocusRequester() },
    onFocusChanged: (Boolean) -> Unit = {},
    placeholder: String = "Search",
) {
    val searchShape = RoundedCornerShape(7.dp)
    Box(
        modifier
            .fillMaxWidth()
            .height(36.dp)
            .clip(searchShape)
            .background(Color.White.copy(alpha = 0.07f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), searchShape)
            .clickable { focusRequester.requestFocus() }
            .padding(horizontal = 9.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        val touchActive = LocalDesktopTouchMode.current // 360 T3 hook
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.trackTextFocus()
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .onFocusChanged { onFocusChanged(it.isFocused); if (it.isFocused) DesktopTouchKeyboard.show(touchActive) } // 360 T3 hook
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.Enter) {
                        onSearch()
                        true
                    } else {
                        false
                    }
                },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
            cursorBrush = SolidColor(DesktopAccent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            decorationBox = { innerTextField ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        MusesIcons.Search,
                        contentDescription = null,
                        tint = DesktopSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isBlank()) {
                            Text(placeholder, color = DesktopSecondary, maxLines = 1)
                        }
                        innerTextField()
                    }
                }
            },
        )
    }
}

@Composable
private fun DesktopFrame(
    containerColor: Color,
    modernMode: Boolean,
    pageTransitionKey: Any,
    modifier: Modifier = Modifier,
    /**
     * The open page's own colours, painted across the whole window rather than only the content
     * area, so the title bar, top bar and sidebar take their tint from the page they are framing
     * instead of staying a flat slab beside it.
     */
    /** Receives true when its solid base should be left clear for the system material. */
    backdrop: @Composable (transparentBase: Boolean) -> Unit,
    topBar: @Composable (Boolean) -> Unit,
    sidebar: @Composable () -> Unit,
    bottomBar: @Composable (Boolean) -> Unit,
    /** The column on the far side of the page — the lyrics or the queue, when one is open. */
    trailing: @Composable () -> Unit = {},
    overlay: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val reduceMotion by DesktopAppearanceSettings.reduceAnimation.collectAsState()
    val pageEntrance = remember { Animatable(1f) }
    LaunchedEffect(pageTransitionKey, modernMode, reduceMotion) {
        if (!modernMode || reduceMotion) {
            pageEntrance.snapTo(1f)
        } else {
            pageEntrance.snapTo(0f)
            pageEntrance.animateTo(1f, MusesMotion.expand(reduceMotion))
        }
    }
    // Held out here rather than inside the constraints box.
    val haze = remember { HazeState() }
    // STUDIO G2 hook: what the liquid glass refracts; records nothing until a glass surface exists.
    val glassState = rememberDesktopGlassState()
    val liquidRegistry = rememberDesktopLiquidRegistry() // LIQUID L2 hook
    // With a system material active, the window stays clear under its chrome. The app-background
    // preference decides whether the page and side column also stay clear or retain their solid
    // gray ground.
    val material by DesktopWindowBackdrop.active.collectAsState()
    val appBackground by DesktopWindowBackdrop.appBackground.collectAsState()
    val fluid by DesktopFluiditySettings.enabled.collectAsState()
    val dockPosition by DesktopMiniPlayerAppearance.position.collectAsState()
    val dockBottomInset by DesktopMiniPlayerAppearance.bottomInset.collectAsState()
    val glass = material != DesktopBackdrop.OFF
    // Fluidity always lets the material through the page too: the glow is the page's background.
    val materialBehindApp = glass && (appBackground || fluid)
    CompositionLocalProvider(LocalDesktopHaze provides haze, LocalDesktopGlass provides glassState, LocalDesktopLiquid provides liquidRegistry) { // STUDIO G2 hook, LIQUID L2 hook
        Box(modifier.fillMaxSize().artPressTracker().then(if (glass) Modifier else Modifier.background(containerColor))) {
            // Fluidity: one glow across the whole window, title bar and sidebar included. It is
            // deliberately not a haze source, so the panes above it never re-blur as it moves.
            if (fluid) {
                Box(Modifier.fillMaxSize().glassSource(glassState, GlassSlot.BACKDROP)) { backdrop(glass) } // STUDIO G2 hook
            } else if (!glass) {
                // Both sources of the same state: the chrome blurs the backdrop behind it, and the
                // floating bottom bar blurs the page scrolling under it.
                Box(Modifier.fillMaxSize().hazeSource(haze).glassSource(glassState, GlassSlot.BACKDROP)) { backdrop(false) } // STUDIO G2 hook
            }
            Column(Modifier.fillMaxSize()) {
                // Above everything, and outside the box the rest of the window is drawn in, because
                // that is what a title bar is.
                DesktopEdgeTitleSlot() // EDGE 3 hook: the panel header replaces the title bar in side panel mode
                BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) { // 360 T2 hook: window class for the whole shell and its overlays
                    val adaptive = remember(maxWidth, maxHeight) { DesktopAdaptiveMath.adaptiveFor(maxWidth.value, maxHeight.value) }
                    val windowClass = adaptive.windowClass
                    val sizeClass = remember(maxWidth) { sizeClassFor(maxWidth.value) } // COMPACT P11 hook: Wide / Medium / Compact / Mini
                    val sidebarDrawer = remember { DesktopSidebarDrawer() } // COMPACT P11 hook
                    val sidebarPlacement = DesktopSizeClassMath.sidebarPlacement(sizeClass, modernMode) // COMPACT P11 hook
                    LaunchedEffect(pageTransitionKey, sidebarPlacement) { sidebarDrawer.open = false } // COMPACT P11 hook: drawer closes on navigation
                    CompositionLocalProvider(
                        LocalDesktopAdaptive provides adaptive,
                        LocalDesktopWindowClass provides windowClass,
                        LocalDesktopSizeClass provides sizeClass, // COMPACT P11 hook
                        LocalDesktopSidebarDrawer provides sidebarDrawer, // COMPACT P11 hook
                    ) {
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        val compact = adaptive.isBelowExpanded // 360 T2 hook (was maxWidth < 980.dp)
                        val panelOverlay = DesktopAdaptiveMath.sidePanelAsOverlay(adaptive.widthDp) // 360 T2 hook
                        val pillBottomInset = DesktopAdaptiveMath.pillBottomInset(dockBottomInset.toFloat(), windowClass) // 360 T2 hook
                        val pillSideInset = DesktopAdaptiveMath.pillSideInset(windowClass) // 360 T2 hook
                        // Legacy keeps its full-height sidebar; Modern moves primary navigation
                        // to the top strip and floats its player over the page.
                        Row(Modifier.fillMaxSize()) {
                            DesktopSidebarSlot(sidebarPlacement, sidebar) // COMPACT P11 hook (was: if (!compact && !modernMode) sidebar())
                            Column(Modifier.weight(1f).fillMaxHeight()) {
                            topBar(compact)
                            Row(Modifier.fillMaxWidth().weight(1f)) {
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .then(
                                            if (glass && !materialBehindApp) {
                                                Modifier.background(containerColor)
                                            } else {
                                                Modifier
                                            },
                                        ),
                                ) {
                                    Box(Modifier.fillMaxSize().hazeSource(haze).glassSource(glassState, GlassSlot.PAGE)) { // STUDIO G2 hook
                                        if (glass && !fluid) backdrop(materialBehindApp)
                                        Box(
                                            Modifier.fillMaxSize().graphicsLayer {
                                                alpha = pageEntrance.value
                                                translationY = (1f - pageEntrance.value) * 10.dp.toPx()
                                            },
                                        ) {
                                            content(
                                                PaddingValues(
                                                    start = 0.dp,
                                                    end = 0.dp,
                                                    // 360 T2 hook: the last row always clears the pill (72 dp cap in COMPACT).
                                                    bottom = if (modernMode) {
                                                        DesktopAdaptiveMath.pageBottomPadding(
                                                            if (windowClass == DesktopWindowClass.COMPACT) 72f else 84f,
                                                            pillBottomInset,
                                                            4f,
                                                        ).dp
                                                    } else if (compact) 128.dp else 16.dp,
                                                ),
                                            )
                                        }
                                    }
                                    if (modernMode || compact) {
                                        val dockAlignment = if (!modernMode) {
                                            Alignment.BottomCenter
                                        } else {
                                            when (dockPosition) {
                                                DesktopMiniPlayerPosition.LEFT -> Alignment.BottomStart
                                                DesktopMiniPlayerPosition.CENTER -> Alignment.BottomCenter
                                                DesktopMiniPlayerPosition.RIGHT -> Alignment.BottomEnd
                                            }
                                        }
                                        Box(
                                            Modifier.align(dockAlignment)
                                                .padding(horizontal = if (modernMode) pillSideInset.dp else 0.dp, vertical = 0.dp) // 360 T2 hook
                                                .padding(bottom = if (modernMode) pillBottomInset.dp else 16.dp) // 360 T2 hook
                                                .zIndex(1f),
                                        ) { bottomBar(compact) }
                                    }
                                    // 360 T2 hook: in narrow windows the queue / lyrics panel covers the page instead of squeezing it.
                                    if (panelOverlay) Box(Modifier.fillMaxSize().zIndex(2f)) { trailing() }
                                }
                                Box(
                                    Modifier
                                        .fillMaxHeight()
                                        .then(
                                            if (glass && !materialBehindApp) {
                                                Modifier.background(containerColor)
                                            } else {
                                                Modifier
                                            },
                                        ),
                                ) { if (!panelOverlay) trailing() } // 360 T2 hook
                            }
                            }
                        }
                        DesktopSidebarDrawerHost(sidebarPlacement, sidebarDrawer, sidebar) // COMPACT P11 hook
                    }
                    overlay()
                    } // 360 T2 hook: end of CompositionLocalProvider
                }
            }
            // Artwork transition: last child of the root Box, no padding/offset, so canvas px = window px.
            ArtTransitionHostEffects()
            DesktopArtTransitionOverlay()
        }
    }
}

/**
 * What [DesktopFrame] paints behind the window.
 *
 * [artworkUrl] is the page's lead artwork when it has one, and the mesh built from it is laid under
 * ink so a page of text stays readable over it.
 */
@Composable
private fun DesktopPageBackdrop(artworkUrl: String?, transparentBase: Boolean) {
    val appearance by DesktopAdvancedAppearance.config.collectAsState()
    Box(
        Modifier
            .fillMaxSize()
            .then(if (transparentBase) Modifier else Modifier.background(if (appearance.amoledDark) Color.Black else DesktopBaseBackground)),
    ) {
        if (artworkUrl == null) return@Box
        DesktopMesh(artworkUrl)
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(
                        Color.Black.copy(alpha = 0.30f),
                        Color.Black.copy(alpha = 0.72f),
                        Color.Black.copy(alpha = 0.88f),
                    ),
                ),
            ),
        )
    }
}

/** What the mesh is averaged from — coarse by design. */
/** Whether AutoPlay may offer a song this session has already played or suggested. */
internal const val KEY_DONT_REPEAT_SUGGESTIONS = "dont_repeat_suggestions"

internal const val KEY_LIBRARY_SORT = "library_sort"

private const val MESH_SOURCE_PX = 120



/** Enough to scroll through, short of turning the shelf into the history page. */
/** The Library's "On device" cards — the phone's ids for the two folders, so their cards draw alike. */
private const val LOCAL_DOWNLOADS_ID = "local:downloads"
private const val LOCAL_MUSIC_ID = "local:all"
private const val LOCAL_PLAYLIST_PREFIX = "desktop-playlist:"



/**
 * An artist: their picture, the numbers under it, their top songs, and the carousels of what they
 * have released.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopArtistPage(
    state: UiState<ArtistPage>,
    fallbackName: String,
    onRetry: () -> Unit,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onShuffle: (List<Song>) -> Unit,
    /** The ⋮ on a top song, or a right-click on it. */
    onOpenMenu: (Song) -> Unit,
    onShelfItemClick: (ShelfItem, String?) -> Unit,
    /** Null for a guest: a channel subscription is the account's. */
    onToggleSubscription: ((SubscriptionState) -> Unit)?,
    contentPadding: PaddingValues,
) {
    DesktopPageScaffold(contentPadding) {
        when (state) {
            UiState.Loading -> Box(Modifier.fillMaxSize()) {
                DesktopLoadingPage("Loading $fallbackName…")
            }
            is UiState.Error -> Box(Modifier.fillMaxSize()) {
                DesktopErrorPage(state.message, onRetry)
            }
            is UiState.Success -> {
                val artist = state.data
                val name = artist.name?.takeIf(String::isNotBlank) ?: fallbackName
                val palette = rememberDesktopArtworkPalette(artist.thumbnailUrl)
                // Android caps the top-songs block and pages it sideways so the release shelves are
                // not buried under a hundred rows.
                val top = artist.songs.take(MAX_ARTIST_SONGS)
                Box(Modifier.fillMaxSize()) {
                    val touchScroll5144 = rememberLazyListState() // 360 T3 hook
                    LazyColumn(
                        modifier = Modifier.desktopTouchScroll(touchScroll5144), // 360 T3 hook
                        state = touchScroll5144,
                        contentPadding = pagePadding(bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        item(key = "artist-header") {
                            DesktopArtistBanner(artist.thumbnailUrl, name, palette)
                        }
                        if (artist.subscriberCountText != null || artist.monthlyListenerCount != null) {
                            item(key = "artist-stats") {
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = DesktopPageGutter, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    // YouTube's own text already reads "1.2M subscribers" in full,
                                    // so only the number is kept and the label re-said in the app's
                                    // words.
                                    artist.subscriberCountText?.let {
                                        DesktopStatChip(Icons.Rounded.Person, "${it.substringBefore(' ')} subscribers")
                                    }
                                    artist.monthlyListenerCount?.let {
                                        DesktopStatChip(Icons.Rounded.GraphicEq, "${it.substringBefore(' ')} monthly listeners")
                                    }
                                }
                            }
                        }
                        item(key = "artist-actions") {
                            // The phone's artist controls: subscribing first, where saving sits on a
                            // release, then the labelled Play pill and Shuffle.
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = DesktopPageGutter, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val subscription = artist.subscription
                                if (subscription != null && onToggleSubscription != null) {
                                    DesktopCircleButton(
                                        if (subscription.subscribed) MusesIcons.Check else MusesIcons.Plus,
                                        if (subscription.subscribed) {
                                            DesktopStrings["unsubscribe", "Unsubscribe"]
                                        } else {
                                            DesktopStrings["subscribe", "Subscribe"]
                                        },
                                        onClick = { onToggleSubscription(subscription) },
                                    )
                                }
                                DesktopPlayPill(
                                    label = DesktopStrings["play", "Play"],
                                    onClick = { if (top.isNotEmpty()) onPlaySongs(top, 0) },
                                )
                                DesktopCircleButton(MusesIcons.Shuffle, DesktopStrings["shuffle", "Shuffle"], onClick = { onShuffle(top) })
                            }
                        }
                        artist.description?.takeIf(String::isNotBlank)?.let { blurb ->
                            item(key = "artist-about") {
                                Column(Modifier.padding(top = 16.dp)) {
                                    SectionTitle(DesktopStrings["d_about_artist", "About artist"])
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        blurb,
                                        color = DesktopSecondary,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(horizontal = DesktopPageGutter),
                                    )
                                }
                            }
                        }
                        if (top.isNotEmpty()) {
                            // Paged sideways four to a column, the way Home lists Recents.
                            item(key = "artist-top-songs") {
                                Column(Modifier.padding(top = 20.dp, bottom = 6.dp)) {
                                    SectionTitle(DesktopStrings["top_songs", "Top songs"])
                                    Spacer(Modifier.height(8.dp))
                                    BoxWithConstraints {
                                        val columnWidth = trackColumnWidth(maxWidth)
                                        ShelfRow(
                                            contentPadding = PaddingValues(horizontal = DesktopPageGutter),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            items(top.withIndex().chunked(ARTIST_SONGS_PER_COLUMN)) { column ->
                                                Column(Modifier.width(columnWidth)) {
                                                    column.forEach { (index, song) ->
                                                        CompactTrackRow(
                                                            title = song.title,
                                                            subtitle = song.artist,
                                                            thumbnailUrl = song.thumbnailUrl,
                                                            onClick = { onPlaySongs(top, index) },
                                                            onLongPress = { onOpenMenu(song) },
                                                            videoId = song.videoId, // UI U6 hook
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        artist.sections.forEach { shelf ->
                            item(key = "artist-shelf-${shelf.title}") {
                                Box(Modifier.padding(top = 18.dp)) {
                                    DesktopShelf(shelf, onItemClick = onShelfItemClick)
                                }
                            }
                        }
                        if (top.isEmpty() && artist.sections.isEmpty()) {
                            item {
                                DesktopEmptyPage(
                                    Icons.Rounded.Person,
                                    "Nothing to show for $name",
                                    "YouTube Music has no songs or releases on this page.",
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The photograph, and the name across the foot of it. */
@Composable
private fun DesktopArtistBanner(url: String?, name: String, palette: DesktopArtworkPalette) {
    Box(Modifier.fillMaxWidth().height(ARTIST_BANNER_HEIGHT)) {
        DesktopArtwork(url, Modifier.matchParentSize(), px = HEADER_ART_PX)
        // Two washes rather than one.
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.55f to palette.primary.copy(alpha = 0.18f),
                    1f to DesktopSurface,
                ),
            ),
        )
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.35f),
                    0.4f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.45f),
                ),
            ),
        )
        Text(
            name,
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = DesktopPageGutter, end = DesktopPageGutter, bottom = 18.dp),
        )
    }
}

@Composable
private fun DesktopStatChip(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(DesktopGlass.copy(alpha = 0.55f))
            .border(0.5.dp, Color.White.copy(alpha = 0.10f), CircleShape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = DesktopSecondary, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(7.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = Color.White)
    }
}

/** The artist page that is open, and the name to bill it under until it loads. */
/** The page an artist's tracks were started from. */
private fun artistSource(target: DesktopArtistTarget) =
    DesktopQueueSource(target.name, PlaybackSourceType.BROWSE, target.browseId)

/** The album or playlist a queue was started from. */
private fun collectionSource(collection: DesktopCollection) =
    DesktopQueueSource(collection.title, PlaybackSourceType.BROWSE, collection.browseId)

/** Where a queue was started from, for the player's "Playing from" caption. */
internal data class DesktopQueueSource(
    val title: String,
    val type: PlaybackSourceType,
    val id: String? = null,
)

/**
 * Where this row says it was played from, as the shared queue rules take it — the phone's
 * `play()` makes the same one from the first row of what it was handed.
 */
private fun Song.queueSource(): QueueSource = QueueSource(
    title = playbackSource ?: albumName ?: "Queue",
    type = playbackSourceType ?: PlaybackSourceType.QUEUE,
    id = playbackSourceId,
)

/** Stamps [source] onto a row, leaving one that already names its origin alone. */
private fun Song.withSource(source: DesktopQueueSource?): Song = when {
    source == null || playbackSource != null -> this
    else -> copy(
        playbackSource = source.title,
        playbackSourceType = source.type,
        playbackSourceId = source.id,
    )
}

private data class DesktopArtistTarget(val browseId: String, val name: String)

/** One place the window has been: which page, and whatever was open on it. */
private data class DesktopNavEntry(
    val destination: DesktopDestination,
    val artist: DesktopArtistTarget?,
    val collection: DesktopCollection?,
    val mood: MoodGenre?,
    val showAll: HomeShelf?,
    val replay: Boolean,
    val settings: DesktopSettingsPage?,
) {
    /** What makes two entries the same place: an album that paged in more tracks has not moved. */
    val key: List<Any?>
        get() = listOf(destination, artist?.browseId, collection?.browseId, mood?.browseId, mood?.params, showAll?.title, replay, settings)
}

/** Deep enough for any way back anyone takes; the oldest fall off. */
private const val NAV_HISTORY_LIMIT = 50

/** The strip at the head of the sidebar that holds the window's buttons and can be dragged by. */
private val SIDEBAR_CAPTION_HEIGHT = 34.dp


@Composable
private fun DesktopHistoryPage(
    history: List<Song>,
    onSongClick: (Song) -> Unit,
    onDownload: (Song) -> Unit,
    onAddToPlaylist: (Song) -> Unit,
    downloadedIds: Set<String>,
    downloadInProgress: Set<String>,
    contentPadding: PaddingValues,
    menu: (@Composable (Song) -> Unit)? = null,
) {
    DesktopPageScaffold(contentPadding) {
        val touchScroll5389 = rememberLazyListState() // 360 T3 hook
        LazyColumn(
            modifier = Modifier.desktopTouchScroll(touchScroll5389), // 360 T3 hook
            state = touchScroll5389,
            contentPadding = pagePadding(start = DesktopPageGutter, end = DesktopPageGutter, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (history.isEmpty()) item { DesktopEmptyPage(MusesIcons.Clock, "Nothing played yet", "Songs you play will show up here.") }
            else items(history, key = Song::videoId) {
                DesktopSongRow(
                    song = it,
                    liked = false,
                    onClick = onSongClick,
                    onToggleLike = null,
                    onDownload = onDownload,
                    onAddToPlaylist = onAddToPlaylist,
                    downloaded = it.videoId in downloadedIds,
                    downloadInProgress = it.videoId in downloadInProgress,
                    menu = menu,
                )
            }
        }
    }
}

@Composable
private fun DesktopDownloadsPage(
    downloads: List<Song>,
    onSongClick: (Song) -> Unit,
    contentPadding: PaddingValues,
    menu: (@Composable (Song) -> Unit)? = null,
) {
    DesktopLocalMusicPage(
        songs = downloads,
        onSongClick = onSongClick,
        contentPadding = contentPadding,
        menu = menu,
        title = DesktopStrings["downloads", "Downloads"],
        subtitle = DesktopStrings["d_available_offline", "Available offline"],
        emptyIcon = MusesIcons.Download,
        emptyTitle = DesktopStrings["d_no_downloads", "No downloads"],
        emptyDescription = DesktopStrings["d_downloaded_songs_will_appear_here", "Downloaded songs will appear here."],
        persistenceKey = "downloaded",
    )
}

@Composable
private fun DesktopLocalMusicPage(
    songs: List<Song>,
    onSongClick: (Song) -> Unit,
    contentPadding: PaddingValues,
    title: String = "Local Music",
    subtitle: String = "Audio files found in Music and Downloads",
    emptyIcon: androidx.compose.ui.graphics.vector.ImageVector = MusesIcons.MusicNote,
    emptyTitle: String = "No local music",
    emptyDescription: String = "Put audio files in your Music folder and reopen this page.",
    persistenceKey: String = "local",
    menu: (@Composable (Song) -> Unit)? = null,
) {
    val persistence = remember { DesktopPersistence() }
    var selectedTab by remember(persistenceKey) { mutableStateOf(0) }
    var searchQuery by remember(persistenceKey) { mutableStateOf("") }
    var view by remember(persistenceKey) {
        mutableStateOf(
            if (persistence.string("${persistenceKey}_view", "LIST") == "GRID") {
                DesktopLibraryView.GRID
            } else {
                DesktopLibraryView.LIST
            },
        )
    }
    var sort by remember(persistenceKey) {
        mutableStateOf(
            runCatching {
                DesktopLibrarySort.valueOf(persistence.string("${persistenceKey}_sort", "TITLE_ASC"))
            }.getOrDefault(DesktopLibrarySort.TITLE_ASC),
        )
    }
    var drillDown by remember(persistenceKey) { mutableStateOf<Pair<String, List<Song>>?>(null) }
    val filteredSongs = remember(songs, sort, searchQuery) {
        songs.sortedForDesktopLibrary(sort).filter { song ->
            searchQuery.isBlank() || song.title.contains(searchQuery, true) || song.artist.contains(searchQuery, true) ||
                song.albumName.orEmpty().contains(searchQuery, true)
        }
    }
    val artists = remember(filteredSongs) {
        filteredSongs.groupBy { it.artist.ifBlank { "On This Computer" } }
            .entries.sortedBy { it.key.lowercase() }
    }
    val albums = remember(filteredSongs) {
        filteredSongs.groupBy { it.albumName?.takeIf(String::isNotBlank) ?: "Unknown Album" }
            .entries.sortedBy { it.key.lowercase() }
    }
    DesktopPageScaffold(contentPadding) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = DesktopPageGutter),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DesktopSearchField(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    onSearch = {},
                    modifier = Modifier.weight(1f),
                    placeholder = DesktopStrings["d_search_your_music", "Search your music"],
                )
                Spacer(Modifier.width(10.dp))
                TextButton(onClick = {
                    sort = when (sort) {
                        DesktopLibrarySort.TITLE_ASC -> DesktopLibrarySort.TITLE_DESC
                        DesktopLibrarySort.TITLE_DESC -> DesktopLibrarySort.DATE_ADDED
                        DesktopLibrarySort.DATE_ADDED -> DesktopLibrarySort.DATE_MODIFIED
                        DesktopLibrarySort.DATE_MODIFIED -> DesktopLibrarySort.TITLE_ASC
                    }
                    persistence.saveString("${persistenceKey}_sort", sort.name)
                }) {
                    Text(sort.label())
                }
                IconButton(onClick = {
                    view = if (view == DesktopLibraryView.LIST) DesktopLibraryView.GRID else DesktopLibraryView.LIST
                    persistence.saveString("${persistenceKey}_view", view.name)
                }) {
                    Icon(if (view == DesktopLibraryView.LIST) MusesIcons.GridView else MusesIcons.ListView, "Change view")
                }
            }
            Spacer(Modifier.height(10.dp))
            TabRow(selectedTabIndex = selectedTab, containerColor = Color.Transparent) {
                listOf("Songs", "Artists", "Albums").forEachIndexed { index, label ->
                    Tab(selected = selectedTab == index, onClick = { selectedTab = index }, text = { Text(label) })
                }
            }
            Spacer(Modifier.height(8.dp))
            if (songs.isEmpty()) {
                DesktopEmptyPage(emptyIcon, emptyTitle, emptyDescription)
            } else if (drillDown != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { drillDown = null }) { Icon(Icons.Rounded.ArrowBack, DesktopStrings["back", "Back"]) }
                    Text(drillDown!!.first, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(6.dp))
                DesktopLibrarySongContent(drillDown!!.second, view, onSongClick, menu)
            } else when (selectedTab) {
                0 -> DesktopLibrarySongContent(filteredSongs, view, onSongClick, menu)
                1 -> DesktopLibraryGroupingContent(artists, view, onGroupClick = { drillDown = it })
                else -> DesktopLibraryGroupingContent(albums, view, onGroupClick = { drillDown = it })
            }
        }
    }
}

private fun DesktopLibrarySort.label(): String = when (this) {
    DesktopLibrarySort.TITLE_ASC -> "A–Z"
    DesktopLibrarySort.TITLE_DESC -> "Z–A"
    DesktopLibrarySort.DATE_ADDED -> "Added"
    DesktopLibrarySort.DATE_MODIFIED -> "Modified"
}

@Composable
private fun DesktopLibrarySongContent(
    songs: List<Song>,
    view: DesktopLibraryView,
    onSongClick: (Song) -> Unit,
    menu: (@Composable (Song) -> Unit)? = null,
) {
    if (songs.isEmpty()) {
        DesktopEmptyPage(MusesIcons.Search, "No matching music", "Try a different search.")
    } else if (view == DesktopLibraryView.GRID) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 150.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = pagePadding(bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            gridItems(songs, key = Song::videoId) { song ->
                Column(Modifier.fillMaxWidth().clickable { onSongClick(song) }) {
                    DesktopArtwork(song.thumbnailUrl, Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(12.dp)))
                    Spacer(Modifier.height(7.dp))
                    Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                    Text(song.artist, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    } else {
        val touchScroll5569 = rememberLazyListState() // 360 T3 hook
        LazyColumn(
            modifier = Modifier.fillMaxSize().desktopTouchScroll(touchScroll5569), // 360 T3 hook
            state = touchScroll5569,
            contentPadding = pagePadding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(songs, key = Song::videoId) { song ->
                DesktopSongRow(
                    song,
                    liked = false,
                    onClick = onSongClick,
                    onToggleLike = null,
                    downloaded = song.localPath != null,
                    menu = menu,
                )
            }
        }
    }
}

@Composable
private fun DesktopLibraryGroupingContent(
    groups: List<Map.Entry<String, List<Song>>>,
    view: DesktopLibraryView,
    onGroupClick: (Pair<String, List<Song>>) -> Unit,
) {
    if (groups.isEmpty()) {
        DesktopEmptyPage(MusesIcons.Search, "Nothing here yet", "Music will be grouped as it is added.")
    } else if (view == DesktopLibraryView.GRID) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 150.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = pagePadding(bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            gridItems(groups, key = { it.key }) { group ->
                Column(Modifier.fillMaxWidth().clickable { onGroupClick(group.key to group.value) }) {
                    DesktopArtwork(group.value.firstOrNull()?.thumbnailUrl, Modifier.fillMaxWidth().height(150.dp).clip(CircleShape))
                    Spacer(Modifier.height(7.dp))
                    Text(group.key, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                    Text("${group.value.size} songs", color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    } else {
        val touchScroll5614 = rememberLazyListState() // 360 T3 hook
        LazyColumn(
            modifier = Modifier.fillMaxSize().desktopTouchScroll(touchScroll5614), // 360 T3 hook
            state = touchScroll5614,
            contentPadding = pagePadding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(groups, key = { it.key }) { group ->
                Row(
                    Modifier.fillMaxWidth().clickable { onGroupClick(group.key to group.value) }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DesktopArtwork(group.value.firstOrNull()?.thumbnailUrl, Modifier.size(54.dp).clip(CircleShape))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(group.key, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                        Text("${group.value.size} songs", color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(MusesIcons.Play, DesktopStrings["open", "Open"], tint = DesktopSecondary)
                }
            }
        }
    }
}

/** Mobile's section order, with desktop-only groups placed beside their closest mobile counterpart. */
// STUDIO S1 hook: internal (was private) so DesktopSettingsCategories.kt and its test can map it.
internal enum class DesktopSettingsSection {
    ACCOUNT,
    LISTEN_TOGETHER,
    SOURCES,
    AUDIO_QUALITY,
    DOWNLOADS,
    OUTPUT_PRECISION,
    AUDIO_OUTPUT,
    PLAYBACK,
    DESKTOP_PLAYBACK,
    APPEARANCE,
    LYRICS,
    LOCAL_MUSIC,
    STORAGE,
    MISCELLANEOUS,
    LANGUAGE,
    ADVANCED,
    /** STUDIO S1: the spatial-audio / Atmos / equaliser rows, moved out of PLAYBACK. */
    SOUND_EFFECTS,
    /** STUDIO S1: the memory-report rows, moved out of APPEARANCE. */
    DIAGNOSTICS,
    /** ABOUT P03: the version row and the Credits and licences row (category About). */
    CREDITS,
    /** VOICE P04: the voice command rows (category Voice commands), moved out of Experimental. */
    VOICE,
    /** EXPERIMENTAL P05: artwork transition, earbuds, Muses Web and the side panel (category Experimental). */
    EXPERIMENTAL,
}

/**
 * Settings as a page of inset groups, the way Android presents it, held to the width the old card
 * had so the rows do not stretch across a wide window. Its query and scroll belong to the caller,
 * so they are where they were when back returns from one of the pages it opens.
 */
@Composable
private fun DesktopSettingsScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    listState: LazyListState,
    autoplay: Boolean,
    onAutoplayChange: (Boolean) -> Unit,
    automix: Boolean,
    onAutomixChange: (Boolean) -> Unit,
    automixPerformance: AutomixPerformanceMode,
    onAutomixPerformanceChange: (AutomixPerformanceMode) -> Unit,
    automixBars: Int, // BC3 hook
    onAutomixBarsChange: (Int) -> Unit,
    mixAlbumTracks: Boolean,
    onMixAlbumTracksChange: (Boolean) -> Unit,
    shuffle: Boolean,
    onShuffleChange: (Boolean) -> Unit,
    repeatMode: DesktopRepeatMode,
    onRepeatModeChange: (DesktopRepeatMode) -> Unit,
    playbackSpeed: Float,
    onPlaybackSpeedChange: (Float) -> Unit,
    crossfadeSeconds: Int,
    onCrossfadeSecondsChange: (Int) -> Unit,
    animatedCanvas: Boolean,
    onAnimatedCanvasChange: (Boolean) -> Unit,
    spotifyCanvasReady: Boolean,
    onOpenSpotifyCanvasSetup: () -> Unit,
    dontRepeatSuggestions: Boolean,
    onDontRepeatSuggestionsChange: (Boolean) -> Unit,
    filterNonMusicAudio: Boolean,
    onFilterNonMusicAudioChange: (Boolean) -> Unit,
    onChooseLocalMusicFolder: (onChosen: () -> Unit) -> Unit,
    onLocalMusicFolderChanged: () -> Unit,
    syncedLyrics: Boolean,
    onSyncedLyricsChange: (Boolean) -> Unit,
    lyricsBlur: Boolean,
    onLyricsBlurChange: (Boolean) -> Unit,
    /** The sources that will actually be asked, in the order they are asked. */
    enabledLyricsSources: List<String>,
    onOpenLyricsSources: () -> Unit,
    onOpenTranslationLanguage: () -> Unit,
    onOpenEqualizer: () -> Unit,
    /** Opens the output-device picker. */
    onOpenAudioOutput: () -> Unit,
    /** Opens the listening-together party. */
    onOpenListenTogether: () -> Unit,
    showNerdStats: Boolean,
    onShowNerdStatsChange: (Boolean) -> Unit,
    fullBleedArtwork: Boolean,
    onFullBleedArtworkChange: (Boolean) -> Unit,
    legacyMeshGradient: Boolean,
    onLegacyMeshGradientChange: (Boolean) -> Unit,
    trayIconEnabled: Boolean,
    closeToTray: Boolean,
    onCloseToTrayChange: (Boolean) -> Unit,
    onTrayIconChange: (Boolean) -> Unit,
    spatialAudio: Boolean,
    onSpatialAudioChange: (Boolean) -> Unit,
    dolbyAtmos: Boolean,
    onDolbyAtmosChange: (Boolean) -> Unit,
    skipSilence: Boolean,
    onSkipSilenceChange: (Boolean) -> Unit,
    outputPrecision: String,
    onOutputPrecisionChange: (String) -> Unit,
    outputSummary: String,
    downloadQuality: String,
    onDownloadQualityChange: (String) -> Unit,
    audioQuality: DesktopAudioQuality,
    onAudioQualityChange: (DesktopAudioQuality) -> Unit,
    sleepTimerMinutes: Int?,
    sleepAfterTrack: Boolean,
    sleepRemainingMs: Long?,
    onSleepTimerCycle: () -> Unit,
    sourceConfigs: List<DesktopSourceConfig>,
    sourceStatus: Map<String, String>,
    onSourceEnabledChange: (DesktopSourceConfig, Boolean) -> Unit,
    onSaveSource: (DesktopSourceConfig) -> Unit,
    onRemoveSource: (DesktopSourceConfig) -> Unit,
    onMoveSource: (DesktopSourceConfig, Int) -> Unit,
    onTestSource: (DesktopSourceConfig) -> Unit,
    onOpenIntegrations: () -> Unit,
    onOpenLicenses: () -> Unit,
    onOpenHomeSections: () -> Unit,
    onOpenCustomiseHub: () -> Unit,
    onOpenPillStudio: () -> Unit,
) {
    var editingSource by remember { mutableStateOf<DesktopSourceConfig?>(null) }
    val sourceProbeKey = sourceConfigs
        .filter { it.kind.needsServer && it.isComplete }
        .joinToString { "${it.id}@${it.baseUrl}" }
    LaunchedEffect(sourceProbeKey) {
        sourceConfigs
            .filter { it.kind.needsServer && it.isComplete }
            .forEach(onTestSource)
    }
    // STUDIO S1 hook: the frame is 216 dp wider so the groups keep their old width beside the rail.
    DesktopSettingsPageFrame(maxWidth = DesktopSettingsPageWidth + 216.dp) {
            Column(Modifier.fillMaxSize()) {
                val settingsQuery = query
                Row(
                    Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        DesktopStrings["settings", "Settings"],
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    DesktopSearchField(
                        query = settingsQuery,
                        onQueryChange = onQueryChange,
                        onSearch = {},
                        placeholder = DesktopStrings["settings_search_hint", "Search settings"],
                        modifier = Modifier.padding(start = 12.dp).widthIn(min = 120.dp, max = 280.dp).weight(1f, fill = false),
                    )
                }
                // STUDIO S1 hook: category rail (wide) or chips (narrow); only the chosen category's groups show
                // unless a search is running, when every category's groups are searched.
                val searching = settingsQuery.isNotBlank()
                val selectedCategory = DesktopSettingsNav.selected
                val categoryMatches = remember {
                    DesktopSettingsCategory.entries.associateWith { androidx.compose.runtime.mutableStateListOf<String>() }
                }
                val settingsScope = rememberCoroutineScope()
                val selectCategory: (DesktopSettingsCategory) -> Unit = { category ->
                    DesktopSettingsNav.selected = category
                    if (searching) onQueryChange("")
                    settingsScope.launch { listState.scrollToItem(0) }
                }
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val wideSettings = maxWidth >= 760.dp
                Row(Modifier.fillMaxSize()) {
                if (wideSettings) {
                    DesktopSettingsCategoryRail(
                        selected = selectedCategory,
                        dimmed = searching,
                        onSelect = selectCategory,
                        modifier = Modifier.width(200.dp).fillMaxHeight(),
                    )
                    Spacer(Modifier.width(16.dp))
                }
                Column(Modifier.weight(1f).fillMaxHeight()) {
                if (!wideSettings) {
                    DesktopSettingsCategoryChips(
                        selected = selectedCategory,
                        dimmed = searching,
                        onSelect = selectCategory,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                CompositionLocalProvider(LocalSettingsQuery provides settingsQuery.trim()) {
                LazyColumn(
                    modifier = Modifier.weight(1f).desktopTouchScroll(listState), // 360 T3 hook
                    state = listState,
                    contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
                ) {
            settingsSectionsToShow(selectedCategory, searching).forEach { section ->
            // STUDIO S1 hook: the section's category, its match list, and the name over a run of search results.
            val sectionCategory = categoryOf(section)
            val sectionMatches = categoryMatches[sectionCategory]
            if (searching && section == sectionCategory.sections.first()) {
                settingsCategoryHeaderItem(sectionCategory, categoryMatches.getValue(sectionCategory))
            }
            if (section == DesktopSettingsSection.PLAYBACK) settingsSectionItem(section, sectionMatches) {
                    SettingsGroup(DesktopStrings["playback", "Playback"]) {
                    if (!automix) {
                        if (settingsRowVisible(DesktopStrings["crossfade", "Crossfade"])) {
                        Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                            Text(DesktopStrings["crossfade", "Crossfade"], style = MaterialTheme.typography.bodyLarge)
                            Text(
                                if (crossfadeSeconds == 0) "Off" else "${crossfadeSeconds}s",
                                color = DesktopSecondary,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            DesktopBareSlider(
                                value = crossfadeSeconds.toFloat(),
                                onValueChange = { onCrossfadeSecondsChange(it.toInt()) },
                                valueRange = 0f..12f,
                                steps = 11,
                            )
                        }
                        }
                    }
                    SettingsToggle(
                        DesktopStrings["automix", "Automix [BETA]"],
                        if (automix) {
                            "Calculates timing and blends transitions from the tracks"
                        } else {
                            "Automatically calculates transition timing without a slider"
                        },
                        automix,
                        onAutomixChange,
                    )
                    if (automix) { // BC3 hook
                        val blendTitle = DesktopStrings["automix_blend_length", "Blend length"]
                        val blendSubtitle = DesktopStrings["automix_blend_length_subtitle", "The longest a mix may run"]
                        if (settingsRowVisible(blendTitle, blendSubtitle)) {
                            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                                Text(blendTitle, fontWeight = FontWeight.Medium)
                                Text(blendSubtitle, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AUTOMIX_BARS.forEach { bars ->
                                        FilterChip(
                                            colors = desktopChipColors(),
                                            selected = automixBars == bars,
                                            onClick = { onAutomixBarsChange(bars) },
                                            label = { Text("$bars bars") },
                                        )
                                    }
                                }
                            }
                        }
                        SettingsToggle(
                            DesktopStrings["automix_mix_album", "Mix album tracks"],
                            DesktopStrings["automix_mix_album_subtitle", "Mix songs from one album instead of playing them gapless"],
                            mixAlbumTracks,
                            onMixAlbumTracksChange,
                        )
                    }
                    if (settingsRowVisible(DesktopStrings["automix_performance", "Automix performance"], DesktopStrings["automix_performance_subtitle", "Sets how much CPU background analysis may use"])) {
                        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                            Text(DesktopStrings["automix_performance", "Automix performance"], fontWeight = FontWeight.Medium)
                            Text(
                                DesktopStrings["automix_performance_subtitle", "Sets how much CPU background analysis may use"],
                                color = DesktopSecondary,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AutomixPerformanceMode.entries.forEach { mode ->
                                    FilterChip(
                                        colors = desktopChipColors(),
                                        selected = automixPerformance == mode,
                                        onClick = { onAutomixPerformanceChange(mode) },
                                        label = { Text(mode.label()) },
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                automixPerformance.detail(),
                                color = DesktopSecondary,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    SettingsToggle(
                        DesktopStrings["skip_silence", "Skip silence"],
                        DesktopStrings["d_shorten_long_gaps_rather_than_playing_them_out", "Shorten long gaps rather than playing them out"],
                        skipSilence,
                        onSkipSilenceChange,
                    )
                }
            }
            // STUDIO S1 hook: these rows were the end of the Playback group.
            if (section == DesktopSettingsSection.SOUND_EFFECTS) settingsSectionItem(section, sectionMatches) {
                SettingsGroup(DesktopStrings["settings_sound_effects", "Sound effects"]) {
                    val eqOn by DesktopEqualizerSettings.enabled.collectAsState()
                    SettingsToggle(
                        DesktopStrings["spatial_audio", "Spatial audio"],
                        DesktopStrings["spatial_audio_subtitle", "Widens stereo tracks for a more immersive feel"],
                        spatialAudio,
                        onSpatialAudioChange,
                    )
                    SettingsToggle(
                        DesktopStrings["dolby_atmos", "Dolby Atmos"],
                        if (DesktopCodecs.supportsDolbyAtmos) {
                            "Prefer an add-on's immersive mix and decode E-AC-3 with FFmpeg"
                        } else {
                            DesktopStrings["dolby_atmos_unavailable", "This device can't play Atmos, so these songs play in their usual version"]
                        },
                        dolbyAtmos && DesktopCodecs.supportsDolbyAtmos,
                        { if (DesktopCodecs.supportsDolbyAtmos) onDolbyAtmosChange(it) },
                    )
                    SettingsNavigationRow(
                        title = DesktopStrings["equalizer", "Equalizer"],
                        subtitle = if (eqOn) {
                            DesktopStrings["equalizer_subtitle", "Tone, seven bands and balance"]
                        } else {
                            DesktopStrings["d_off", "Off"]
                        },
                        onClick = onOpenEqualizer,
                    )
                }
            }
            if (section == DesktopSettingsSection.DESKTOP_PLAYBACK) settingsSectionItem(section, sectionMatches) {
                SettingsGroup(DesktopStrings["d_desktop_playback", "Desktop playback"]) {
                    SettingsToggle(
                        DesktopStrings["autoplay", "Autoplay"],
                        DesktopStrings["d_keep_the_music_going_with_similar_songs", "Keep the music going with similar songs"],
                        autoplay,
                        onAutoplayChange,
                    )
                    SettingsToggle(
                        DesktopStrings["shuffle", "Shuffle"],
                        DesktopStrings["d_mix_the_order_of_the_current_queue", "Mix the order of the current queue"],
                        shuffle,
                        onShuffleChange,
                    )
                    SettingsRow(
                        MusesIcons.Repeat,
                        DesktopStrings["d_repeat", "Repeat"],
                        "${repeatMode.label()} · Tap to change",
                    ) { onRepeatModeChange(repeatMode.next()) }
                    SettingsRow(
                        Icons.Rounded.Tune,
                        DesktopStrings["d_playback_speed", "Playback speed"],
                        "${"%.2f".format(playbackSpeed)}×",
                    ) {
                        val next = when {
                            playbackSpeed < 0.76f -> 1.0f
                            playbackSpeed < 1.01f -> 1.25f
                            playbackSpeed < 1.26f -> 1.5f
                            playbackSpeed < 1.51f -> 2.0f
                            else -> 0.5f
                        }
                        onPlaybackSpeedChange(next)
                    }
                    SettingsRow(
                        Icons.Rounded.Bedtime,
                        "Sleep timer",
                        when {
                            sleepRemainingMs != null -> "${formatSleepTimer(sleepRemainingMs)} until playback pauses"
                            sleepAfterTrack -> "Pausing when this song ends"
                            else -> "Pause playback after a while"
                        },
                    ) { onSleepTimerCycle() }
                }
            }
            if (section == DesktopSettingsSection.LYRICS) settingsSectionItem(section, sectionMatches) {
                SettingsGroup(DesktopStrings["open_lyrics", "Lyrics"]) {
                    SettingsToggle(
                        DesktopStrings["synced_lyrics", "Synced lyrics"],
                        DesktopStrings["synced_lyrics_subtitle", "Lights up the words on the player as they're sung"],
                        syncedLyrics,
                        onSyncedLyricsChange,
                    )
                    // Nothing to choose between while the feature is off, and the sources are
                    // third-party services reached on the listener's connection.
                    if (syncedLyrics) {
                        SettingsToggle(
                            DesktopStrings["d_blur_unfocused_lyrics", "Blur unfocused lyrics"],
                            DesktopStrings["d_keeps_the_spotlight_on_the_current_line", "Keeps the spotlight on the current line"],
                            lyricsBlur,
                            onLyricsBlurChange,
                        )
                        // LYRICS ANCHOR P23 hook: where the current line sits (Top / Center).
                        if (settingsRowVisible("Current line", "Top or center of the lyrics panel")) DesktopLyricsAnchorRow()
                        SettingsNavigationRow(
                            title = DesktopStrings["lyrics_sources", "Lyrics sources"],
                            subtitle = enabledLyricsSources
                                .joinToString(", ")
                                .ifEmpty { "None. Lyrics will not be fetched." },
                            onClick = onOpenLyricsSources,
                        )
                        val translationLanguage by DesktopTranslationSetting.language.collectAsState()
                        SettingsNavigationRow(
                            title = DesktopStrings["translation_language", "Translation language"],
                            subtitle = DesktopTranslationSetting.describe(translationLanguage),
                            onClick = onOpenTranslationLanguage,
                        )
                    }
                }
            }
            if (section == DesktopSettingsSection.LANGUAGE) settingsSectionItem(section, sectionMatches) {
                SettingsGroup(DesktopStrings["language", "Language"]) {
                    var languageMenuOpen by remember { mutableStateOf(false) }
                    val chosen by DesktopStrings.language.collectAsState()
                    Box {
                        SettingsRow(
                            Icons.Rounded.Language,
                            DesktopStrings["app_language", "App language"],
                            DesktopStrings.languageLabel(),
                        ) { languageMenuOpen = true }
                        if (languageMenuOpen) DismissOnDisplayChange { languageMenuOpen = false }
                        DropdownMenu(languageMenuOpen, onDismissRequest = { languageMenuOpen = false }) {
                            DesktopStrings.available.forEach { language ->
                                DropdownMenuItem(
                                    text = { Text(language.label) },
                                    trailingIcon = if (language.tag == chosen) {
                                        { Icon(MusesIcons.Check, contentDescription = null) }
                                    } else {
                                        null
                                    },
                                    onClick = {
                                        DesktopStrings.setLanguage(language.tag)
                                        languageMenuOpen = false
                                    },
                                )
                            }
                        }
                    }
                }
            }
            if (section == DesktopSettingsSection.STORAGE) settingsSectionItem(section, sectionMatches) {
                SettingsGroup(DesktopStrings["storage", "Storage"]) {
                    var limitMb by remember { mutableStateOf(DesktopMediaCache.limitMb()) }
                    var cleared by remember { mutableStateOf<String?>(null) }
                    // P07 hook: the warning keeps a one-line subtitle; the longer explanation sits behind the info button.
                    var cacheDetailOpen: Boolean by remember { mutableStateOf(false) }
                    val cacheLimitHigh: Boolean = limitMb > DesktopMediaCache.WARNING_MB
                    val cacheDetail: String? = if (cacheLimitHigh) {
                        "Downloaded audio stays on disk for instant seeking and replays. A large limit can take a noticeable share of your free space."
                    } else {
                        null
                    }
                    if (settingsRowVisible(DesktopStrings["song_cache_limit", "Song cache limit"], cacheDetail ?: "")) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                DesktopStrings["song_cache_limit", "Song cache limit"],
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                            )
                            if (cacheDetail != null) {
                                SettingsDetailButton(cacheDetailOpen) { cacheDetailOpen = !cacheDetailOpen }
                            }
                        }
                        Text(
                            if (cacheLimitHigh) {
                                "Keeps up to ${formatCacheSize(limitMb)} of audio on disk. May use a lot of free space"
                            } else {
                                "Keeps downloaded audio on disk for instant seeking and replays"
                            },
                            color = DesktopSecondary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        if (cacheDetail != null && settingsDetailShown(cacheDetailOpen, LocalSettingsQuery.current, cacheDetail)) {
                            Spacer(Modifier.height(6.dp))
                            SettingsDetailText(cacheDetail)
                        }
                        DesktopBareSlider(
                            value = limitMb.toFloat(),
                            onValueChange = { limitMb = it.roundToInt() },
                            onValueChangeFinished = { DesktopMediaCache.setLimitMb(limitMb) },
                            valueRange = DesktopMediaCache.MIN_LIMIT_MB.toFloat()..
                                DesktopMediaCache.MAX_LIMIT_MB.toFloat(),
                            steps = 18,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(formatCacheSize(limitMb), color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    }
                    SettingsRow(
                        Icons.Rounded.DeleteSweep,
                        "Clear song cache",
                        cleared ?: "Frees space used by downloaded audio",
                    ) {
                        DesktopMediaCache.clear()
                        cleared = "Song cache cleared"
                    }
                    var imagesCleared by remember { mutableStateOf(false) }
                    SettingsRow(
                        Icons.Rounded.DeleteSweep,
                        "Clear image cache",
                        if (imagesCleared) "Image cache cleared" else "Frees space used by album artwork",
                    ) {
                        DesktopArtworkCache.clear()
                        imagesCleared = true
                    }
                }
            }
            if (section == DesktopSettingsSection.LOCAL_MUSIC) settingsSectionItem(section, sectionMatches) {
                SettingsGroup(DesktopStrings["local_music", "Local Music"]) {
                    var folderLabel by remember { mutableStateOf(DesktopLocalMusic.folderLabel()) }
                    SettingsRow(
                        Icons.Rounded.Folder,
                        "Local music folder",
                        folderLabel,
                    ) {
                        onChooseLocalMusicFolder { folderLabel = DesktopLocalMusic.folderLabel() }
                    }
                    if (DesktopLocalMusic.folder() != null) {
                        SettingsRow(
                            MusesIcons.Library,
                            DesktopStrings["use_all_audio_folders", "Use all audio folders"],
                            DesktopStrings["use_all_audio_folders_subtitle", "Remove the folder limit and scan music across the device"],
                        ) {
                            DesktopLocalMusic.setFolder(null)
                            folderLabel = DesktopLocalMusic.folderLabel()
                            onLocalMusicFolderChanged()
                        }
                    }
                    SettingsToggle(
                        DesktopStrings["filter_non_music_audio", "Filter non-music audio"],
                        DesktopStrings[
                            "filter_non_music_audio_subtitle",
                            "Hides clips under 30 seconds, WAV files, voice notes, recordings and system sounds",
                        ],
                        filterNonMusicAudio,
                        onFilterNonMusicAudioChange,
                    )
                }
            }
            if (section == DesktopSettingsSection.APPEARANCE) settingsSectionItem(section, sectionMatches) {
                var advancedAppearanceOpen by remember { mutableStateOf(false) } // UI U8 hook
                // STUDIO S2 hook: the old single Appearance group, split into labelled sub-groups (rows unchanged).
                CollapsibleSettingsGroup(DesktopStrings["settings_appearance_interface", "Interface"], startOpen = true) {
                    val interfaceMode by DesktopInterfaceSettings.mode.collectAsState()
                    val interfaceTitle = DesktopStrings["desktop_interface_mode", "Desktop interface"]
                    val interfaceSubtitle = DesktopStrings[
                        "desktop_interface_mode_subtitle",
                        "Modern uses compact glass navigation and a floating player. Legacy keeps the classic sidebar.",
                    ] + " Now: ${if (interfaceMode == DesktopInterfaceMode.MODERN) "Modern" else "Legacy"}." // UI U3 hook: the switch is enabled; an off switch only looks grey
                    SettingsToggle(
                        interfaceTitle,
                        interfaceSubtitle,
                        interfaceMode == DesktopInterfaceMode.MODERN,
                    ) { modern ->
                        DesktopInterfaceSettings.setMode(
                            if (modern) DesktopInterfaceMode.MODERN else DesktopInterfaceMode.LEGACY,
                        )
                    }
                    val touchTitle = DesktopStrings["convertible_touch_mode", "Convertible / touch mode"]
                    val touchSubtitle = DesktopStrings[
                        "convertible_touch_mode_subtitle",
                        "Larger touch targets for tablet, tent and stand postures. Auto follows the posture Windows reports.",
                    ]
                    if (settingsRowVisible(touchTitle, touchSubtitle)) {
                        val touchMode by DesktopTouchSettings.mode.collectAsState()
                        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                            Text(touchTitle, fontWeight = FontWeight.Medium)
                            Text(touchSubtitle, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                DesktopTouchMode.entries.forEach { option ->
                                    FilterChip(
                                        colors = desktopChipColors(),
                                        selected = touchMode == option,
                                        onClick = { DesktopTouchSettings.setMode(option) },
                                        label = {
                                            Text(
                                                when (option) {
                                                    DesktopTouchMode.AUTO -> DesktopStrings["touch_mode_auto", "Auto"]
                                                    DesktopTouchMode.ALWAYS_ON -> DesktopStrings["touch_mode_on", "Always on"]
                                                    DesktopTouchMode.ALWAYS_OFF -> DesktopStrings["touch_mode_off", "Always off"]
                                                },
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
                CollapsibleSettingsGroup(DesktopStrings["settings_appearance_background", "Background"]) {
                    val fluidity by DesktopFluiditySettings.enabled.collectAsState()
                    SettingsToggle(
                        DesktopStrings["fluidity_mode", "Fluidity mode"],
                        DesktopStrings[
                            "fluidity_mode_subtitle",
                            "Translucent glass over a glow in the colours of the playing album art. " +
                                "Shows your window material behind the whole app and needs no blur",
                        ],
                        fluidity,
                        DesktopFluiditySettings::setEnabled,
                    )
                    if (fluidity) {
                        val fluiditySubtle by DesktopFluiditySettings.subtle.collectAsState()
                        SettingsToggle(
                            DesktopStrings["fluidity_subtle", "Subtle effects"],
                            DesktopStrings[
                                "fluidity_subtle_subtitle",
                                "Fewer, calmer blobs and no orbs. Lighter on the GPU",
                            ],
                            fluiditySubtle,
                            DesktopFluiditySettings::setSubtle,
                        )
                    }
                    // BACKDROP-STYLE hook: what kind of background the owner wants behind the app and the player.
                    val lookTitle = DesktopStrings["backdrop_look", "Background colours"]
                    val lookSubtitle = DesktopStrings[
                        "backdrop_look_subtitle",
                        "How bright and colourful the glow behind the app is, taken from the album art",
                    ]
                    if (settingsRowVisible(lookTitle, lookSubtitle)) {
                        val look by DesktopBackdropSettings.look.collectAsState()
                        val lookBrightness by DesktopBackdropSettings.brightness.collectAsState()
                        val lookVibrance by DesktopBackdropSettings.vibrance.collectAsState()
                        val lookGrain by DesktopBackdropSettings.grain.collectAsState()
                        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                            Text(lookTitle, fontWeight = FontWeight.Medium)
                            Text(lookSubtitle, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                DesktopBackdropLook.entries.forEach { option ->
                                    FilterChip(
                                        colors = desktopChipColors(),
                                        selected = look == option,
                                        onClick = { DesktopBackdropSettings.setLook(option) },
                                        label = {
                                            Text(
                                                when (option) {
                                                    DesktopBackdropLook.VIVID -> "Vivid"
                                                    DesktopBackdropLook.NATURAL -> "Natural"
                                                    DesktopBackdropLook.DEEP -> "Deep"
                                                },
                                            )
                                        },
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                when (look) {
                                    DesktopBackdropLook.VIVID -> "Bright, saturated colours and a strong glow."
                                    DesktopBackdropLook.NATURAL -> "The colours of the cover as they are."
                                    DesktopBackdropLook.DEEP -> "Calm, darker and more muted."
                                },
                                color = DesktopSecondary,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            MiniPlayerAppearanceSlider(
                                "Brightness",
                                "${(lookBrightness * 100).roundToInt()}%",
                                lookBrightness,
                                0f..1f,
                                19,
                            ) { value -> DesktopBackdropSettings.setBrightness(value) }
                            MiniPlayerAppearanceSlider(
                                "Colour intensity",
                                "${(lookVibrance * 100).roundToInt()}%",
                                lookVibrance,
                                0f..1f,
                                19,
                            ) { value -> DesktopBackdropSettings.setVibrance(value) }
                            SettingsToggle(
                                "Grain texture",
                                "A faint film grain over the background. Off keeps it perfectly smooth",
                                lookGrain,
                                DesktopBackdropSettings::setGrain,
                            )
                            TextButton(onClick = DesktopBackdropSettings::reset) { Text("Reset background colours") }
                        }
                    }
                }
                CollapsibleSettingsGroup(DesktopStrings["settings_appearance_player", "Player"]) {
                    SettingsToggle(
                        DesktopStrings["full_screen_cover_art", "Full-screen cover art"],
                        DesktopStrings["full_screen_cover_art_subtitle", "Runs the cover to the edges of the player instead of a square sleeve"],
                        fullBleedArtwork,
                        onFullBleedArtworkChange,
                    )
                    SettingsToggle(
                        DesktopStrings["d_animated_canvas", "Animated canvas"],
                        DesktopStrings["d_show_motion_artwork_when_it_is_available", "Show motion artwork when it is available"],
                        animatedCanvas,
                        onAnimatedCanvasChange,
                    )
                    if (animatedCanvas) {
                        SettingsNavigationRow(
                            title = DesktopStrings["spotify_canvas_setup", "Spotify Canvas setup"],
                            subtitle = if (spotifyCanvasReady) {
                                "Connected"
                            } else {
                                "To use Spotify Canvas, provide your Spotify sp_dc cookie."
                            },
                            onClick = onOpenSpotifyCanvasSetup,
                        )
                    }
                }
                CollapsibleSettingsGroup(DesktopStrings["settings_appearance_pill", "Floating pill"]) { // UI U8 hook
                    SettingsNavigationRow(
                        title = "Floating pill",
                        subtitle = "Arrange, preview, and tune the floating player",
                        onClick = onOpenPillStudio,
                    )
                }
                CollapsibleSettingsGroup(DesktopStrings["settings_appearance_advanced", "Advanced appearance"]) { // UI U8 hook
                    SettingsNavigationRow(
                        title = "Advanced appearance",
                        subtitle = if (advancedAppearanceOpen) "Tap to hide the rest of the appearance settings" else "Player background, Home, Studio, window and performance",
                        onClick = { advancedAppearanceOpen = !advancedAppearanceOpen },
                    )
                }
                // UI U8 hook: everything else stays here, shown when expanded or while searching.
                if (advancedAppearanceOpen || LocalSettingsQuery.current.isNotBlank()) {
                CollapsibleSettingsGroup("Player background") {
                    val playerBackgroundTitle = DesktopStrings["player_background", "Player background"]
                    val playerBackgroundSubtitle = DesktopStrings[
                        "player_background_subtitle",
                        "What is painted behind the full-screen player",
                    ]
                    if (settingsRowVisible(playerBackgroundTitle, playerBackgroundSubtitle)) {
                        val playerBackground by DesktopPlayerBackgroundSettings.mode.collectAsState()
                        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                            Text(playerBackgroundTitle, fontWeight = FontWeight.Medium)
                            Text(playerBackgroundSubtitle, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PlayerBackgroundMode.entries.forEach { option ->
                                    FilterChip(
                                        colors = desktopChipColors(),
                                        selected = playerBackground == option,
                                        onClick = { DesktopPlayerBackgroundSettings.set(option) },
                                        label = {
                                            Text(
                                                when (option) {
                                                    PlayerBackgroundMode.ALBUM_REACTIVE ->
                                                        DesktopStrings["player_background_album", "Album reactive"]
                                                    PlayerBackgroundMode.ACRYLIC_GLASS ->
                                                        DesktopStrings["player_background_acrylic", "Acrylic glass"]
                                                },
                                            )
                                        },
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                when (playerBackground) {
                                    PlayerBackgroundMode.ALBUM_REACTIVE ->
                                        DesktopStrings[
                                            "player_background_album_subtitle",
                                            "A slow glow in the colours of the playing cover, over your window material",
                                        ]
                                    PlayerBackgroundMode.ACRYLIC_GLASS ->
                                        DesktopStrings[
                                            "player_background_acrylic_subtitle",
                                            "The player as it has been: frosted artwork, or the Fluidity glow when that is on",
                                        ]
                                },
                                color = DesktopSecondary,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    SettingsToggle(
                        DesktopStrings["legacy_mesh_gradient", "Legacy mesh gradient"],
                        DesktopStrings["d_use_the_older_blob_backdrop_behind_the_player", "Use the older blob backdrop behind the player"],
                        legacyMeshGradient,
                        onLegacyMeshGradientChange,
                    )
                }
                CollapsibleSettingsGroup("Home") {
                    SettingsNavigationRow(
                        title = "Home sections",
                        subtitle = "Choose which shelves appear on Home and set their order",
                        onClick = onOpenHomeSections,
                    )
                }
                CollapsibleSettingsGroup("Studio and customisation") {
                    if (settingsRowVisible("Advanced customisation", "Theme colour typography density glass blur motion navigation mini-player player background home library presets import export")) {
                        CompositionLocalProvider(LocalSettingsQuery provides "") {
                            DesktopAdvancedCustomizationSettings(onOpenHomeSections)
                            SettingsNavigationRow(
                                title = "Studio",
                                subtitle = "Pill, Home layout, colours and typography, presets and import/export",
                                onClick = onOpenCustomiseHub,
                            )
                            SettingsNavigationRow(
                                title = "Pill Studio",
                                subtitle = "Arrange, preview, and tune the floating player",
                                onClick = onOpenPillStudio,
                            )
                        }
                    }
                }
                CollapsibleSettingsGroup(DesktopStrings["settings_appearance_window", "Window and performance"]) {
                    val reduceDynamicBlur by DesktopAppearanceSettings.reduceDynamicBlur.collectAsState()
                    SettingsToggle(
                        DesktopStrings["reduce_dynamic_blur", "Reduce dynamic blur"],
                        DesktopStrings["reduce_dynamic_blur_subtitle", "Swaps frosted glass for solid fills across the app"],
                        reduceDynamicBlur,
                        DesktopAppearanceSettings::setReduceDynamicBlur,
                    )
                    // Window furniture belongs beside the visual settings it changes, rather than
                    // interrupting playback controls. These rows remain Windows-only.
                    if (DesktopPlatform.drawsOwnWindowFrame) {
                        val titleBar by DesktopTitleBarSetting.enabled.collectAsState()
                        SettingsToggle(
                            DesktopStrings["d_title_bar", "Title bar"],
                            DesktopStrings[
                                "d_a_slim_bar_above_the_toolbar",
                                "A slim bar above the toolbar with the window's own buttons. " +
                                    "Off, the window has no title bar at all.",
                            ],
                            titleBar,
                            DesktopTitleBarSetting::set,
                        )
                    }
                    if (DesktopWindowBackdrop.available) {
                        val backdropChoice by DesktopWindowBackdrop.selected.collectAsState()
                        val backdropActive by DesktopWindowBackdrop.active.collectAsState()
                        val materialTitle = DesktopStrings["d_window_material", "Window material"]
                        val materialSubtitle = DesktopStrings[
                            "d_window_material_subtitle",
                            "Sets the material for the sidebar and top bar",
                        ]
                        if (settingsRowVisible(materialTitle, materialSubtitle)) {
                            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                                Text(materialTitle, fontWeight = FontWeight.Medium)
                                Text(materialSubtitle, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    DesktopBackdrop.entries.forEach { option ->
                                        FilterChip(
                                            colors = desktopChipColors(),
                                            selected = backdropChoice == option,
                                            onClick = { DesktopWindowBackdrop.set(option) },
                                            label = { Text(option.label) },
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    when {
                                        backdropChoice != DesktopBackdrop.OFF && backdropActive == DesktopBackdrop.OFF ->
                                            "Needs Windows 11 version 22H2 or later"
                                        backdropChoice == DesktopBackdrop.MICA ->
                                            "A soft tint taken from your wallpaper"
                                        backdropChoice == DesktopBackdrop.ACRYLIC ->
                                            "A frosted blur of whatever is behind the window"
                                        else -> "Solid, as the rest of the app"
                                    },
                                    color = DesktopSecondary,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                        val appBackground by DesktopWindowBackdrop.appBackground.collectAsState()
                        SettingsToggle(
                            DesktopStrings["d_app_background", "App background"],
                            DesktopStrings[
                                "d_app_background_subtitle",
                                "Use the window material instead of a solid gray background",
                            ],
                            appBackground,
                            DesktopWindowBackdrop::setAppBackground,
                        )
                    }
                }
                }
            }
            if (section == DesktopSettingsSection.MISCELLANEOUS) settingsSectionItem(section, sectionMatches) {
                SettingsGroup(DesktopStrings["miscellaneous", "Miscellaneous"]) {
                    SettingsToggle(
                        DesktopStrings["d_dont_repeat_songs_in_current_session", "Don\u2019t repeat songs in current session"],
                        DesktopStrings["d_autoplay_wont_suggest_a_song_already_played_or_suggested", "AutoPlay won\u2019t suggest a song already played or suggested this session"],
                        dontRepeatSuggestions,
                        onDontRepeatSuggestionsChange,
                    )
                    SettingsToggle(
                        DesktopStrings["d_tray_icon", "Tray icon"],
                        DesktopStrings[
                            "d_show_muses_in_the_system_tray_with_playback_controls",
                            "Show Muses in the system tray, with playback controls",
                        ],
                        trayIconEnabled,
                        onTrayIconChange,
                    )
                    if (trayIconEnabled) {
                        SettingsToggle(
                            DesktopStrings["d_keep_playing_when_closed", "Keep playing when closed"],
                            DesktopStrings[
                                "d_closing_the_window_leaves_muses_in_the_tray_instead_o",
                                "Closing the window leaves Muses in the tray instead of quitting",
                            ],
                            closeToTray,
                            onCloseToTrayChange,
                        )
                    }
                    val hideVolumeBar by DesktopAppearanceSettings.hideVolumeBar.collectAsState()
                    SettingsToggle(
                        DesktopStrings["hide_volume_bar", "Hide volume bar"],
                        DesktopStrings["hide_volume_bar_subtitle", "Removes the volume slider from the main player"],
                        hideVolumeBar,
                        DesktopAppearanceSettings::setHideVolumeBar,
                    )
                }
            }
            if (section == DesktopSettingsSection.AUDIO_QUALITY) settingsSectionItem(section, sectionMatches) {
                SettingsGroup(DesktopStrings["audio_quality", "Audio quality"]) {
                    if (settingsRowVisible(DesktopStrings["audio_quality", "Audio quality"])) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DesktopAudioQuality.entries.forEach { rung ->
                                FilterChip(
                                    colors = desktopChipColors(),
                                    selected = audioQuality == rung,
                                    onClick = { onAudioQualityChange(rung) },
                                    label = { Text(rung.label) },
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        // A rung is not a bitrate: it decides which kinds of source are allowed to
                        // answer, so say which.
                        Text(
                            audioQuality.detail,
                            color = DesktopSecondary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    }
                }
            }
            if (section == DesktopSettingsSection.LISTEN_TOGETHER) settingsSectionItem(section, sectionMatches) {
                SettingsGroup(DesktopStrings["listen_together", "Listen together"]) {
                    SettingsNavigationRow(
                        DesktopStrings["listen_together", "Listen together"],
                        DesktopStrings["listen_together_create_subtitle", "Start a party and share the code."],
                    ) { onOpenListenTogether() }
                }
            }
            if (section == DesktopSettingsSection.AUDIO_OUTPUT) settingsSectionItem(section, sectionMatches) {
                SettingsGroup(DesktopStrings["audio_output", "Audio output"]) {
                    SettingsNavigationRow(
                        DesktopStrings["pipeline_output_device", "Output device"],
                        DesktopAudioDevices.label(),
                    ) { onOpenAudioOutput() }
                }
            }
            if (section == DesktopSettingsSection.OUTPUT_PRECISION) settingsSectionItem(section, sectionMatches) {
                SettingsGroup(DesktopStrings["d_output_precision", "Output precision"]) {
                    if (settingsRowVisible(DesktopStrings["d_output_precision", "Output precision"])) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("PCM_16" to "16-bit PCM", "FLOAT_32" to "32-bit float").forEach { (value, label) ->
                                FilterChip(
                                    colors = desktopChipColors(),
                                    selected = outputPrecision == value,
                                    onClick = { onOutputPrecisionChange(value) },
                                    label = { Text(label) },
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        // What was asked for and what the device agreed to are not the same
                        // question, and a setting that silently did not take is worse than one that
                        // says so.
                        Text(
                            "Playing at $outputSummary",
                            color = DesktopSecondary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    }
                }
            }
            if (section == DesktopSettingsSection.DOWNLOADS) settingsSectionItem(section, sectionMatches) {
                SettingsGroup(DesktopStrings["download_channel_name", "Downloads"]) {
                    if (settingsRowVisible(DesktopStrings["download_channel_name", "Downloads"])) {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf("STANDARD" to "Standard", "HIGH" to "High", "LOSSLESS" to "Lossless").forEach { (value, label) ->
                            FilterChip(
                                colors = desktopChipColors(),
                                selected = downloadQuality == value,
                                onClick = { onDownloadQualityChange(value) },
                                label = { Text(label) },
                            )
                        }
                    }
                    }
                }
            }
            if (section == DesktopSettingsSection.SOURCES) settingsSectionItem(section, sectionMatches) {
                SettingsGroup(DesktopStrings["sources_order_header", "Sources · tried in this order"]) {
                    val sourcesHeading = DesktopStrings["sources_order_header", "Sources · tried in this order"]
                    val userAddedIds = sourceConfigs.inSourceOrder()
                        .filter(DesktopSourceConfig::isUserAdded)
                        .map(DesktopSourceConfig::id)
                    sourceConfigs.inSourceOrder().forEachIndexed { index, config ->
                        if (!settingsRowVisible(sourcesHeading, config.displayName)) return@forEachIndexed
                        DesktopSourceSettingsRow(
                            position = index + 1,
                            config = config,
                            status = sourceStatus[config.id],
                            skippedByQuality = config.enabled && !audioQuality.permits(config.kind),
                            onEdit = if (config.kind.needsServer) {
                                { editingSource = config }
                            } else {
                                null
                            },
                            onToggle = if (config.kind == DesktopSourceKind.YOUTUBE) {
                                null
                            } else {
                                { onSourceEnabledChange(config, it) }
                            },
                            onMoveUp = if (userAddedIds.indexOf(config.id) > 0) {
                                { onMoveSource(config, -1) }
                            } else null,
                            onMoveDown = if (userAddedIds.indexOf(config.id) in 0 until userAddedIds.lastIndex) {
                                { onMoveSource(config, 1) }
                            } else null,
                        )
                    }
                    // One entry point, and it creates an addon.
                    SettingsRow(
                        MusesIcons.Plus,
                        "Add a source",
                        DesktopSourceKind.ADDON.detail,
                    ) {
                        editingSource = DesktopSourceConfig(
                            id = UUID.randomUUID().toString(),
                            kind = DesktopSourceKind.ADDON,
                        )
                    }
                }
            }
            if (section == DesktopSettingsSection.ACCOUNT) settingsSectionItem(section, sectionMatches) {
                // One row rather than the four groups this used to be. Every
                // integration option Android has lives behind it; inline, the
                // list was longer than the rest of Settings put together.
                SettingsGroup(DesktopStrings["d_account", "Account"]) {
                    SettingsRow(
                        Icons.Rounded.Share,
                        DesktopStrings["account_integrations", "Account & integrations"],
                        DesktopStrings["d_discord_rich_presence_last_fm_and_listenbrainz", "Discord rich presence, Last.fm and ListenBrainz"],
                        onClick = onOpenIntegrations,
                    )
                }
                DesktopDataTransferGroup() // DATA P15 hook
            }
            // EXPERIMENTAL P05 hook: four features, each its own group; their extra rows show only while the feature is on.
            if (section == DesktopSettingsSection.EXPERIMENTAL) settingsSectionItem(section, sectionMatches) {
                if (LocalSettingsQuery.current.isBlank()) {
                    Text(
                        DesktopStrings["settings_experimental_intro", "Features that work but are still being tuned."],
                        color = DesktopSecondary,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
                    )
                }
                // SETTINGS FOLD hook: each feature is a drop-down with an Enabled / Disabled tag (closed by default).
                val artExperimentCfg by DesktopAdvancedAppearance.config.collectAsState()
                val budsOn by DesktopBudsSettings.enabled.collectAsState()
                val webOn by DesktopWebSettings.enabled.collectAsState()
                val edgeOn = DesktopEdgeSettings.values.collectAsState().value.enabled
                val bootOn = DesktopBootSettings.mode.collectAsState().value != BootPlayMode.NEVER
                val castOn by com.music.muses.desktop.cast.DesktopCastSettings.enabled.collectAsState()
                val wakeOn by DesktopWakeSettings.enabled.collectAsState() // WAKE W5 hook
                val handoffOn by DesktopHandoffSettings.enabled.collectAsState() // HANDOFF H5 hook
                val devOn by DesktopDevMode.enabled.collectAsState() // DEV D5 hook
                val deskLyricsOn = DesktopDeskLyrics.config.collectAsState().value.enabled // DESKLYRICS DL1 hook
                val karaokeFold by DesktopKaraokeSettings.enabled.collectAsState() // BC4 hook
                SettingsGroup("Karaoke (experimental)", foldEnabled = karaokeFold) { // BC4 hook
                    DesktopKaraokeSettingsRows(
                        rowVisible = { title, subtitle -> settingsRowVisible(title, subtitle) },
                        toggle = { title, subtitle, checked, onChange -> SettingsToggle(title, subtitle, checked, onChange) },
                    )
                }
                if (DesktopPlatform.isWindows) SettingsGroup(DesktopStrings["desk_lyrics_group", "Desktop lyrics (experimental)"], foldEnabled = deskLyricsOn) { // DESKLYRICS DL1 hook
                    DesktopDeskLyricsSettingsRows(
                        rowVisible = { title, subtitle -> settingsRowVisible(title, subtitle) },
                        toggle = { title, subtitle, checked, onChange -> SettingsToggle(title, subtitle, checked, onChange) },
                    )
                }
                SettingsGroup(
                    DesktopStrings["settings_experimental_art", "Artwork transition"],
                    foldEnabled = artExperimentCfg.artTransitionMode != DesktopArtTransitionMode.OFF,
                ) {
                    SettingsToggle(
                        "Artwork snap transition (experimental)",
                        "Artwork turns to particles and flies into the player pill when you start a song. Off stops it completely; the mode (every click or only on change) is in the player pill settings.",
                        artExperimentCfg.artTransitionMode != DesktopArtTransitionMode.OFF,
                    ) { on ->
                        DesktopAdvancedAppearance.update {
                            it.copy(artTransitionMode = if (on) DesktopArtTransitionMode.EVERY_CLICK else DesktopArtTransitionMode.OFF)
                        }
                    }
                }
                SettingsGroup(DesktopStrings["settings_experimental_earbuds", "Earbuds"], foldEnabled = budsOn) {
                    // BUDS B3 hook: earbuds (experimental) rows.
                    DesktopBudsSettingsRows(
                        rowVisible = { title, subtitle -> settingsRowVisible(title, subtitle) },
                        toggle = { title, subtitle, checked, onChange -> SettingsToggle(title, subtitle, checked, onChange) },
                    )
                }
                SettingsGroup(DesktopStrings["settings_experimental_web", "Muses Web"], foldEnabled = webOn) {
                    // WEB 1 hook: Muses Web (experimental) rows.
                    DesktopWebSettingsRows(
                        rowVisible = { title, subtitle -> settingsRowVisible(title, subtitle) },
                        toggle = { title, subtitle, checked, onChange -> SettingsToggle(title, subtitle, checked, onChange) },
                        navigation = { title, subtitle, onClick -> SettingsNavigationRow(title, subtitle, onClick) },
                        searching = LocalSettingsQuery.current.isNotBlank(),
                    )
                }
                SettingsGroup(DesktopStrings["settings_experimental_edge", "Side panel"], foldEnabled = edgeOn) {
                    // EDGE 3 hook: Side panel (experimental) rows.
                    DesktopEdgeSettingsRows(
                        rowVisible = { title, subtitle -> settingsRowVisible(title, subtitle) },
                        toggle = { title, subtitle, checked, onChange -> SettingsToggle(title, subtitle, checked, onChange) },
                    )
                }
                SettingsGroup(DesktopStrings["settings_experimental_boot", "Startup animation"], foldEnabled = bootOn) { // BOOT B4 hook
                    DesktopBootSettingsRows(
                        rowVisible = { title, subtitle -> settingsRowVisible(title, subtitle) },
                        toggle = { title, subtitle, checked, onChange -> SettingsToggle(title, subtitle, checked, onChange) }, // BOOT IMG hook
                    )
                }
                SettingsGroup(DesktopStrings["settings_experimental_cast", "Cast (experimental)"], foldEnabled = castOn) { // CAST P21 hook
                    com.music.muses.desktop.cast.DesktopCastSettingsRows(
                        toggle = { title, subtitle, checked, onChange -> SettingsToggle(title, subtitle, checked, onChange) },
                    )
                }
                SettingsGroup(DesktopStrings["settings_experimental_wake", "Wake word (experimental)"], foldEnabled = wakeOn) { // WAKE W5 hook
                    DesktopWakeSettingsRows(
                        rowVisible = { title, subtitle -> settingsRowVisible(title, subtitle) },
                        toggle = { title, subtitle, checked, onChange -> SettingsToggle(title, subtitle, checked, onChange) },
                    )
                }
                SettingsGroup(DesktopStrings["settings_experimental_handoff", "Cross-device sync (experimental)"], foldEnabled = handoffOn) { // HANDOFF H5 hook
                    DesktopHandoffSettingsRows(
                        rowVisible = { title, subtitle -> settingsRowVisible(title, subtitle) },
                        toggle = { title, subtitle, checked, onChange -> SettingsToggle(title, subtitle, checked, onChange) },
                    )
                }
                SettingsGroup(DesktopStrings["settings_experimental_dev", "Developer mode"], foldEnabled = devOn) { // DEV D5 hook
                    DesktopDevModeSettingsRows(
                        rowVisible = { title, subtitle -> settingsRowVisible(title, subtitle) },
                        toggle = { title, subtitle, checked, onChange -> SettingsToggle(title, subtitle, checked, onChange) },
                    )
                }
            }
            // VOICE V4 hook: voice commands, their own category (P04).
            if (section == DesktopSettingsSection.VOICE) settingsSectionItem(section, sectionMatches) {
                SettingsGroup(DesktopStrings["settings_voice", "Voice commands"]) {
                    DesktopVoiceSettingsRows(
                        rowVisible = { title, subtitle -> settingsRowVisible(title, subtitle) },
                        toggle = { title, subtitle, checked, onChange -> SettingsToggle(title, subtitle, checked, onChange) },
                        navigation = { title, subtitle, onClick -> SettingsNavigationRow(title, subtitle, onClick) },
                        searching = LocalSettingsQuery.current.isNotBlank(),
                    )
                }
            }
            // ABOUT P03 hook: version and Credits and licences (DesktopCredits.kt); Memory report follows.
            if (section == DesktopSettingsSection.CREDITS) settingsSectionItem(section, sectionMatches) {
                SettingsGroup(DesktopStrings["settings_credits", "Credits"]) {
                    val aboutVersion: String = remember { System.getProperty("muses.version") ?: "1.0.0" }
                    val versionTitle: String = DesktopStrings["settings_version", "Version"]
                    if (settingsRowVisible(versionTitle, aboutVersion)) {
                        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                            Text(versionTitle, style = MaterialTheme.typography.bodyLarge)
                            Text("Muses $aboutVersion", style = MaterialTheme.typography.bodySmall, color = DesktopSecondary)
                        }
                    }
                    SettingsNavigationRow(
                        title = DesktopStrings["settings_credits_licences", "Credits and licences"],
                        subtitle = DesktopStrings["settings_credits_licences_subtitle", "What Muses is built on, and the terms of each part"],
                        onClick = onOpenLicenses,
                    )
                }
            }
            // STUDIO S1 hook: moved here from the Appearance group.
            if (section == DesktopSettingsSection.DIAGNOSTICS) settingsSectionItem(section, sectionMatches) {
                SettingsGroup(DesktopStrings["settings_diagnostics", "Diagnostics"]) {
                    // UI U8 hook: collapsible, starts collapsed; searching shows the rows.
                    var diagnosticsOpen by remember { mutableStateOf(false) }
                    SettingsNavigationRow(
                        title = "Memory report",
                        subtitle = if (diagnosticsOpen) "Tap to collapse" else "Tap to expand",
                        onClick = { diagnosticsOpen = !diagnosticsOpen },
                    )
                    if (diagnosticsOpen || LocalSettingsQuery.current.isNotBlank()) {
                        // UPGRADE M3: diagnostic memory report switch and button (DesktopMemoryReport.kt).
                        DesktopMemoryReportSettingsRows { title, subtitle, checked, onChange ->
                            SettingsToggle(title, subtitle, checked, onChange)
                        }
                    }
                }
            }
            if (section == DesktopSettingsSection.ADVANCED) settingsSectionItem(section, sectionMatches) {
                SettingsGroup(DesktopStrings["advanced_interface_customization", "Advanced interface customization"]) {
                    DesktopMiniPlayerCustomizationSettings()
                }
                SettingsGroup(DesktopStrings["advanced_options", "Advanced options"]) {
                    SettingsToggle(
                        DesktopStrings["show_nerd_stats", "Show stats for nerds"],
                        DesktopStrings["show_nerd_stats_subtitle", "Codec, bitrate and sample rate on the player"],
                        showNerdStats,
                        onShowNerdStatsChange,
                    )
                }
                // VOICE V4 hook: the Experimental group moved to its own category (EXPERIMENTAL P05 hook, block below).
            }
            }
            // STUDIO S1 hook: licences moved to About (see the ABOUT P03 hook above); DesktopSettingsFooter is now unused.
        }
        }
                }
                }
                }
            }
    }

    editingSource?.let { config ->
        DesktopSourceEditorDialog(
            config = config,
            configuredSources = sourceConfigs,
            isNew = sourceConfigs.none { it.id == config.id },
            status = sourceStatus[config.id],
            onDismiss = { editingSource = null },
            onSave = {
                onSaveSource(it)
                editingSource = null
            },
            onRemove = {
                onRemoveSource(config)
                editingSource = null
            },
            onTest = onTestSource,
        )
    }
}

// STUDIO S2 hook: internal (was private) and [presetsOnly] so the Studio pages can show the editors, or just the presets and import/export part.
@Composable
internal fun DesktopAdvancedCustomizationSettings(onOpenHomeSections: () -> Unit, presetsOnly: Boolean = false) {
    val config by DesktopAdvancedAppearance.config.collectAsState()
    val interfaceMode by DesktopInterfaceSettings.mode.collectAsState()
    val fluidity by DesktopFluiditySettings.enabled.collectAsState()
    val reduceBlur by DesktopAppearanceSettings.reduceDynamicBlur.collectAsState()
    val reduceMotion by DesktopAppearanceSettings.reduceAnimation.collectAsState()
    val playerBackground by DesktopPlayerBackgroundSettings.mode.collectAsState()
    val isPreviewing by DesktopAdvancedAppearance.previewing.collectAsState()
    val dockPosition by DesktopMiniPlayerAppearance.position.collectAsState()
    val dockWidth by DesktopMiniPlayerAppearance.width.collectAsState()
    val dockBottom by DesktopMiniPlayerAppearance.bottomInset.collectAsState()
    val dockCorner by DesktopMiniPlayerAppearance.cornerRadius.collectAsState()
    val dockContrast by DesktopMiniPlayerAppearance.contrast.collectAsState()
    val dockRim by DesktopMiniPlayerAppearance.rim.collectAsState()
    val windowMaterial by DesktopWindowBackdrop.selected.collectAsState()
    val titleBarEnabled by DesktopTitleBarSetting.enabled.collectAsState()
    var search by remember { mutableStateOf("") }
    var onlyModified by remember { mutableStateOf(false) }
    var accentInput by remember(config.fixedAccentArgb) {
        mutableStateOf(config.fixedAccentArgb?.toString(16)?.uppercase()?.takeLast(6) ?: "FFFFFF")
    }
    var status by remember { mutableStateOf<String?>(null) }
    var imported by remember { mutableStateOf<DesktopAppearanceImport?>(null) }
    var presetRevision by remember { mutableStateOf(0) }
    var presetName by remember { mutableStateOf("") }
    var renameFrom by remember { mutableStateOf<String?>(null) }
    val userPresets = remember(presetRevision) { DesktopAdvancedAppearance.savedPresets() }

    fun modified(id: String): Boolean = when (id) {
        "desktop.interface" -> interfaceMode != DesktopInterfaceMode.DEFAULT
        "desktop.text_scale" -> config.textScale != 1f
        "desktop.font_family" -> config.fontFamily != DesktopFontFamily.MUSES
        "desktop.density" -> config.density != DesktopUiDensity.COMFORTABLE
        "desktop.shelf_spacing" -> config.shelfSpacing != 30
        "desktop.home_lead_artwork" -> config.homeLeadArtwork
        "desktop.home_sections" -> config.homeSections.hiddenIds.isNotEmpty() || config.homeSections.orderIds.isNotEmpty() || config.homeSections.pinnedIds.isNotEmpty()
        "desktop.palette_strength" -> config.paletteStrength != 1f
        "desktop.fixed_accent" -> config.fixedAccentArgb != null
        "desktop.amoled" -> config.amoledDark
        "desktop.player_background" -> playerBackground != PlayerBackgroundMode.ACRYLIC_GLASS
        "desktop.fluidity" -> fluidity
        "desktop.reduce_blur" -> reduceBlur
        "desktop.reduce_motion" -> reduceMotion
        "desktop.dock" -> dockPosition != DesktopMiniPlayerPosition.CENTER || dockWidth != 720 || dockBottom != 16 ||
            dockCorner != 20 || dockContrast != 0.72f || dockRim != 0.32f
        "desktop.dock_contents" -> config.miniPlayerHeight != DesktopMiniPlayerHeight.DEFAULT || !config.miniPlayerArtwork ||
            !config.miniPlayerMetadata || config.miniPlayerProgress != DesktopMiniProgress.THIN ||
            config.miniPlayerArtShape != DesktopArtworkShape.ROUNDED || !config.miniPlayerShowShuffle ||
            !config.miniPlayerShowRepeat || !config.miniPlayerTapExpands
        "desktop.dock_material" -> config.miniPlayerMaterial != DesktopMiniPlayerMaterial.GLASS
        "desktop.art_transition" -> config.artTransitionMode != DesktopArtTransitionMode.EVERY_CLICK
        "desktop.window_material" -> windowMaterial != DesktopBackdrop.MICA
        else -> false
    }

    fun matches(id: String): Boolean {
        val setting = DesktopAppearanceRegistry.settings.firstOrNull { it.id == id } ?: return true
        val query = search.trim()
        val matchesSearch = query.isBlank() || listOf(setting.label, setting.description, setting.category)
            .plus(setting.keywords).any { it.contains(query, ignoreCase = true) }
        return matchesSearch && (!onlyModified || modified(id))
    }

    fun applyPreset(name: String) {
        when (name) {
            "Default" -> {
                DesktopAdvancedAppearance.resetAllNewValues()
                DesktopInterfaceSettings.setMode(DesktopInterfaceMode.MODERN)
                DesktopFluiditySettings.setEnabled(false)
                DesktopFluiditySettings.setSubtle(false)
                DesktopAppearanceSettings.setReduceDynamicBlur(false)
                DesktopAppearanceSettings.setReduceAnimation(false)
                DesktopPlayerBackgroundSettings.set(PlayerBackgroundMode.ACRYLIC_GLASS)
                DesktopMiniPlayerAppearance.setPosition(DesktopMiniPlayerPosition.CENTER)
                DesktopMiniPlayerAppearance.setWidth(720)
                DesktopMiniPlayerAppearance.setBottomInset(16)
                DesktopMiniPlayerAppearance.setCornerRadius(20)
                DesktopMiniPlayerAppearance.setContrast(0.72f)
                DesktopMiniPlayerAppearance.setRim(0.32f)
                DesktopTitleBarSetting.set(false)
                if (DesktopWindowBackdrop.available) DesktopWindowBackdrop.set(DesktopBackdrop.MICA)
            }
            "Minimal" -> {
                DesktopAdvancedAppearance.update { it.copy(density = DesktopUiDensity.COMPACT, shelfSpacing = 24, textScale = 1f, paletteStrength = 0.55f) }
                DesktopFluiditySettings.setEnabled(false)
                DesktopAppearanceSettings.setReduceDynamicBlur(true)
                DesktopMiniPlayerAppearance.setWidth(640)
                DesktopMiniPlayerAppearance.setContrast(0.82f)
                DesktopMiniPlayerAppearance.setRim(0.12f)
            }
            "High contrast" -> {
                DesktopAdvancedAppearance.update { it.copy(amoledDark = true, fixedAccentArgb = null, paletteStrength = 0f) }
                DesktopFluiditySettings.setEnabled(false)
                DesktopAppearanceSettings.setReduceDynamicBlur(true)
                DesktopMiniPlayerAppearance.setContrast(0.9f)
                DesktopMiniPlayerAppearance.setRim(0.45f)
            }
            "Glass" -> {
                DesktopAdvancedAppearance.update { it.copy(amoledDark = false, fixedAccentArgb = null, paletteStrength = 1f) }
                DesktopFluiditySettings.setEnabled(true)
                DesktopAppearanceSettings.setReduceDynamicBlur(false)
                DesktopMiniPlayerAppearance.setContrast(0.66f)
                DesktopMiniPlayerAppearance.setRim(0.5f)
            }
            "AMOLED dark" -> {
                DesktopAdvancedAppearance.update { it.copy(amoledDark = true, paletteStrength = 0.75f) }
                DesktopAppearanceSettings.setReduceDynamicBlur(true)
            }
            "Compact" -> {
                DesktopAdvancedAppearance.update { it.copy(density = DesktopUiDensity.COMPACT, shelfSpacing = 22) }
                DesktopMiniPlayerAppearance.setWidth(620)
                DesktopMiniPlayerAppearance.setBottomInset(12)
            }
        }
        DesktopAdvancedAppearance.update { it.copy(activePresetId = name.lowercase().replace(' ', '-')) }
        status = "$name preset applied. Changes are live; use Reset to restore defaults."
    }

    fun applyUserPreset(preset: DesktopSavedAppearancePreset) {
        DesktopAdvancedAppearance.update { preset.appearance.copy(activePresetId = "user:${preset.name}") }
        DesktopInterfaceSettings.setMode(runCatching { DesktopInterfaceMode.valueOf(preset.interfaceMode) }.getOrDefault(DesktopInterfaceMode.DEFAULT))
        DesktopFluiditySettings.setEnabled(preset.fluidity)
        DesktopAppearanceSettings.setReduceDynamicBlur(preset.reduceBlur)
        DesktopAppearanceSettings.setReduceAnimation(preset.reduceMotion)
        DesktopPlayerBackgroundSettings.set(PlayerBackgroundMode.fromStored(preset.playerBackground))
        DesktopMiniPlayerAppearance.setPosition(DesktopMiniPlayerPosition.fromStored(preset.dockPosition))
        DesktopMiniPlayerAppearance.setWidth(preset.dockWidth)
        DesktopMiniPlayerAppearance.setBottomInset(preset.dockBottomInset)
        DesktopMiniPlayerAppearance.setCornerRadius(preset.dockCornerRadius)
        DesktopMiniPlayerAppearance.setContrast(preset.dockContrast)
        DesktopMiniPlayerAppearance.setRim(preset.dockRim)
        DesktopTitleBarSetting.set(preset.titleBar)
        if (DesktopWindowBackdrop.available) {
            DesktopWindowBackdrop.set(runCatching { DesktopBackdrop.valueOf(preset.windowMaterial) }.getOrDefault(DesktopBackdrop.MICA))
        }
        status = "${preset.name} applied."
    }

    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!presetsOnly) {
        Text(
            "Changes preview as you adjust them and save automatically. Existing desktop settings are reused; Android settings are not shown here.",
            color = DesktopSecondary,
            style = MaterialTheme.typography.bodySmall,
        )
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            modifier = Modifier.trackTextFocus().fillMaxWidth(),
            singleLine = true,
            label = { Text("Search appearance settings") },
            placeholder = { Text("Try glass, spacing, dock, or font") },
        )
        SettingsToggle("Show only modified", "Filter the editor to values away from their defaults", onlyModified) { onlyModified = it }
        }
        if (isPreviewing) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Previewing changes", color = DesktopSecondary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f).padding(top = 10.dp))
                TextButton(onClick = DesktopAdvancedAppearance::cancelPreview) { Text("Cancel") }
                TextButton(onClick = DesktopAdvancedAppearance::commitPreview) { Text("Keep") }
            }
        }
        Text("Presets", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth().desktopHorizontalScroll(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Default", "Minimal", "High contrast", "Glass", "AMOLED dark", "Compact").forEach { name ->
                FilterChip(
                    colors = desktopChipColors(), selected = config.activePresetId == name.lowercase().replace(' ', '-'), onClick = { applyPreset(name) },
                    label = { Text(name) },
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = presetName,
                onValueChange = { presetName = it.take(32) },
                modifier = Modifier.trackTextFocus().weight(1f), singleLine = true,
                label = { Text(if (renameFrom == null) "Save current preset" else "Rename preset") },
            )
            Button(onClick = {
                val old = renameFrom
                val ok = if (old != null) DesktopAdvancedAppearance.renamePreset(old, presetName) else {
                    DesktopAdvancedAppearance.savePreset(
                        DesktopSavedAppearancePreset(
                            name = presetName,
                            appearance = config,
                            interfaceMode = interfaceMode.name,
                            fluidity = fluidity,
                            reduceBlur = reduceBlur,
                            reduceMotion = reduceMotion,
                            playerBackground = playerBackground.name,
                            dockPosition = dockPosition.name,
                            dockWidth = dockWidth,
                            dockBottomInset = dockBottom,
                            dockCornerRadius = dockCorner,
                            dockContrast = dockContrast,
                            dockRim = dockRim,
                            titleBar = titleBarEnabled,
                            windowMaterial = windowMaterial.name,
                        ),
                    )
                }
                status = if (ok) "Preset saved." else "Choose a unique preset name."
                if (ok) { presetRevision++; renameFrom = null }
            }) { Text(if (renameFrom == null) "Save" else "Rename") }
            if (renameFrom != null) TextButton(onClick = { renameFrom = null; presetName = "" }) { Text("Cancel") }
        }
        userPresets.forEach { preset ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = { applyUserPreset(preset) }) { Text(preset.name) }
                TextButton(onClick = {
                    val ok = DesktopAdvancedAppearance.savePreset(preset.copy(name = "${preset.name} copy"))
                    status = if (ok) "Preset duplicated." else "Choose a unique preset name."
                    if (ok) presetRevision++
                }) { Text("Duplicate") }
                TextButton(onClick = { presetName = preset.name; renameFrom = preset.name }) { Text("Rename") }
                TextButton(onClick = { DesktopAdvancedAppearance.deletePreset(preset.name); presetRevision++ }) { Text("Delete") }
            }
        }
        if (!presetsOnly) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = if (config.amoledDark) Color.Black else DesktopSurfaceRaised,
            border = BorderStroke(1.dp, DesktopDivider),
        ) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(DesktopAccent))
                Column(Modifier.weight(1f)) {
                    Text("Live preview", style = MaterialTheme.typography.titleMedium)
                    Text("Muses · Home · Album shelf · Floating player", color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                }
                Text("Aa", color = DesktopAccent, style = MaterialTheme.typography.headlineMedium)
            }
        }

        if (matches("desktop.text_scale") || matches("desktop.font_family")) SettingsGroup("Typography") {
            if (matches("desktop.text_scale")) {
                MiniPlayerAppearanceSlider(
                    "Text scale${if (modified("desktop.text_scale")) " · modified" else ""}",
                    "${(config.textScale * 100).roundToInt()}%", config.textScale, 0.85f..1.30f, 8,
                ) { value -> DesktopAdvancedAppearance.preview { it.copy(textScale = value) } }
            }
            if (matches("desktop.font_family")) {
                Text("Font family${if (modified("desktop.font_family")) " · modified" else ""}", color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                    DesktopFontFamily.entries.forEach { option ->
                        FilterChip(colors = desktopChipColors(), selected = config.fontFamily == option,
                            onClick = { DesktopAdvancedAppearance.update { it.copy(fontFamily = option) } },
                            label = { Text(option.name.lowercase().replaceFirstChar(Char::uppercase)) })
                    }
                }
            }
            TextButton(onClick = DesktopAdvancedAppearance::resetTypography) { Text("Reset typography") }
        }

        if (matches("desktop.density") || matches("desktop.shelf_spacing") || matches("desktop.home_lead_artwork") || matches("desktop.home_sections")) SettingsGroup("Density and home layout") {
            if (matches("desktop.density")) {
                Text("Home feed density${if (modified("desktop.density")) " · modified" else ""}", color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                    DesktopUiDensity.entries.forEach { option ->
                        FilterChip(colors = desktopChipColors(), selected = config.density == option,
                            onClick = {
                                val spacing = when (option) { DesktopUiDensity.COMPACT -> 24; DesktopUiDensity.COMFORTABLE -> 30; DesktopUiDensity.SPACIOUS -> 38 }
                                DesktopAdvancedAppearance.update { it.copy(density = option, shelfSpacing = spacing) }
                            }, label = { Text(option.name.lowercase().replaceFirstChar(Char::uppercase)) })
                    }
                }
            }
            if (matches("desktop.shelf_spacing")) {
                MiniPlayerAppearanceSlider(
                    "Home shelf spacing${if (modified("desktop.shelf_spacing")) " · modified" else ""}",
                    "${config.shelfSpacing} dp", config.shelfSpacing.toFloat(), 20f..44f, 11,
                ) { value -> DesktopAdvancedAppearance.preview { it.copy(shelfSpacing = value.roundToInt()) } }
            }
            if (matches("desktop.home_lead_artwork")) {
                SettingsToggle("Lead artwork${if (modified("desktop.home_lead_artwork")) " · modified" else ""}", "Use a larger lead card on the Modern Home feed", config.homeLeadArtwork) {
                    DesktopAdvancedAppearance.update { it.copy(homeLeadArtwork = !it.homeLeadArtwork) }
                }
            }
            if (matches("desktop.home_sections")) {
                SettingsNavigationRow(
                    title = "Home section manager${if (modified("desktop.home_sections")) " · modified" else ""}",
                    subtitle = "Show, hide, pin, and order Home shelves",
                    onClick = onOpenHomeSections,
                )
            }
            TextButton(onClick = DesktopAdvancedAppearance::resetHome) { Text("Reset density and layout") }
        }

        if (matches("desktop.palette_strength") || matches("desktop.fixed_accent") || matches("desktop.amoled")) SettingsGroup("Theme and colour") {
            if (matches("desktop.amoled")) SettingsToggle("AMOLED dark${if (modified("desktop.amoled")) " · modified" else ""}", "Use true black for the desktop background", config.amoledDark) {
                DesktopAdvancedAppearance.update { it.copy(amoledDark = !it.amoledDark) }
            }
            if (matches("desktop.fixed_accent")) {
                Text("Fixed accent${if (modified("desktop.fixed_accent")) " · modified" else ""}", style = MaterialTheme.typography.bodyMedium)
                Text("Enter a six-digit hex colour. Colours below the 4.5:1 contrast floor are rejected.", color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(accentInput, { accentInput = it.filter(Char::isLetterOrDigit).take(8) }, modifier = Modifier.trackTextFocus().weight(1f), singleLine = true, label = { Text("Hex accent") })
                    Button(onClick = {
                        val hex = accentInput.removePrefix("#")
                        val parsed = runCatching { (if (hex.length == 6) "FF$hex" else hex).toLong(16) }.getOrNull()
                        status = if (parsed != null && DesktopAdvancedAppearance.setFixedAccent(parsed)) "Accent applied." else "That accent does not meet the contrast floor."
                    }) { Text("Apply") }
                    TextButton(onClick = { DesktopAdvancedAppearance.setFixedAccent(null); accentInput = "FFFFFF" }) { Text("Reset") }
                }
            }
            if (matches("desktop.palette_strength")) MiniPlayerAppearanceSlider(
                "Artwork palette strength${if (modified("desktop.palette_strength")) " · modified" else ""}",
                "${(config.paletteStrength * 100).roundToInt()}%", config.paletteStrength, 0f..1f, 19,
            ) { value -> DesktopAdvancedAppearance.preview { it.copy(paletteStrength = value) } }
            TextButton(onClick = DesktopAdvancedAppearance::resetColors) { Text("Reset colours") }
        }

        if (matches("desktop.interface")) SettingsGroup("Navigation shell") {
            SettingsToggle("Modern interface${if (modified("desktop.interface")) " · modified" else ""}", "Turn off to restore the classic Legacy sidebar", interfaceMode == DesktopInterfaceMode.MODERN) {
                DesktopInterfaceSettings.setMode(if (it) DesktopInterfaceMode.MODERN else DesktopInterfaceMode.LEGACY)
            }
            TextButton(onClick = { DesktopInterfaceSettings.setMode(DesktopInterfaceMode.DEFAULT) }) { Text("Reset navigation") }
        }
        if (matches("desktop.fluidity") || matches("desktop.reduce_blur") || matches("desktop.reduce_motion")) SettingsGroup("Glass and motion") {
            if (matches("desktop.fluidity")) SettingsToggle("Fluidity${if (modified("desktop.fluidity")) " · modified" else ""}", "Artwork-coloured glass and motion across the desktop shell", fluidity, DesktopFluiditySettings::setEnabled)
            if (matches("desktop.reduce_blur")) SettingsToggle("Reduce dynamic blur${if (modified("desktop.reduce_blur")) " · modified" else ""}", "Accessibility/performance override; solid fallbacks win over glass choices", reduceBlur, DesktopAppearanceSettings::setReduceDynamicBlur)
            if (matches("desktop.reduce_motion")) SettingsToggle("Reduce animations${if (modified("desktop.reduce_motion")) " · modified" else ""}", "Accessibility override; disables motion-heavy transitions", reduceMotion, DesktopAppearanceSettings::setReduceAnimation)
            TextButton(onClick = {
                DesktopFluiditySettings.setEnabled(false)
                DesktopFluiditySettings.setSubtle(false)
                DesktopAppearanceSettings.setReduceDynamicBlur(false)
                DesktopAppearanceSettings.setReduceAnimation(false)
            }) { Text("Reset glass and motion") }
        }
        if (matches("desktop.player_background")) SettingsGroup("Full-screen player") {
            Text("Player background${if (modified("desktop.player_background")) " · modified" else ""}", color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                PlayerBackgroundMode.entries.forEach { option ->
                    FilterChip(colors = desktopChipColors(), selected = playerBackground == option,
                        onClick = { DesktopPlayerBackgroundSettings.set(option) }, label = {
                            Text(if (option == PlayerBackgroundMode.ALBUM_REACTIVE) "Album reactive" else "Acrylic glass")
                        })
                }
            }
            TextButton(onClick = { DesktopPlayerBackgroundSettings.set(PlayerBackgroundMode.DEFAULT) }) { Text("Reset player background") }
        }
        if (matches("desktop.dock") || matches("desktop.dock_contents") || matches("desktop.dock_material")) SettingsGroup("Floating mini-player") {
            if (matches("desktop.dock")) DesktopMiniPlayerCustomizationSettings()
            if (matches("desktop.dock_contents")) {
                Text("Contents", color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                    DesktopMiniPlayerHeight.entries.forEach { option ->
                        FilterChip(colors = desktopChipColors(), selected = config.miniPlayerHeight == option,
                            onClick = { DesktopAdvancedAppearance.update { it.copy(miniPlayerHeight = option) } },
                            label = { Text(option.name.lowercase().replaceFirstChar(Char::uppercase)) })
                    }
                }
                SettingsToggle("Show artwork", "Display the track cover in the floating player", config.miniPlayerArtwork) { value ->
                    DesktopAdvancedAppearance.update { it.copy(miniPlayerArtwork = value) }
                }
                SettingsToggle("Show title and artist", "Keep track information in the floating player", config.miniPlayerMetadata) { value ->
                    DesktopAdvancedAppearance.update { it.copy(miniPlayerMetadata = value) }
                }
                Text("Progress style", color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                    DesktopMiniProgress.entries.forEach { option ->
                        FilterChip(colors = desktopChipColors(), selected = config.miniPlayerProgress == option,
                            onClick = { DesktopAdvancedAppearance.update { it.copy(miniPlayerProgress = option) } },
                            label = { Text(option.name.lowercase().replaceFirstChar(Char::uppercase)) })
                    }
                }
                Text("Artwork shape", color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                    DesktopArtworkShape.entries.forEach { option ->
                        FilterChip(colors = desktopChipColors(), selected = config.miniPlayerArtShape == option,
                            onClick = { DesktopAdvancedAppearance.update { it.copy(miniPlayerArtShape = option) } },
                            label = { Text(option.name.lowercase().replaceFirstChar(Char::uppercase)) })
                    }
                }
                SettingsToggle("Shuffle shortcut", "When hidden, shuffle stays available in the More menu", config.miniPlayerShowShuffle) { value ->
                    DesktopAdvancedAppearance.update { it.copy(miniPlayerShowShuffle = value) }
                }
                SettingsToggle("Repeat shortcut", "When hidden, repeat stays available in the More menu", config.miniPlayerShowRepeat) { value ->
                    DesktopAdvancedAppearance.update { it.copy(miniPlayerShowRepeat = value) }
                }
                SettingsToggle("Tap player to expand", "Open the full-screen player when its body is clicked", config.miniPlayerTapExpands) { value ->
                    DesktopAdvancedAppearance.update { it.copy(miniPlayerTapExpands = value) }
                }
                Text(DesktopStrings["artwork_transition", "Artwork transition"], color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                    DesktopArtTransitionMode.entries.forEach { option ->
                        val label = when (option) {
                            DesktopArtTransitionMode.OFF -> DesktopStrings["artwork_transition_off", "Off"]
                            DesktopArtTransitionMode.EVERY_CLICK -> DesktopStrings["artwork_transition_every_click", "Every song click"]
                            DesktopArtTransitionMode.ON_CHANGE -> DesktopStrings["artwork_transition_on_change", "Only when the song changes"]
                        }
                        FilterChip(colors = desktopChipColors(), selected = config.artTransitionMode == option,
                            onClick = { DesktopAdvancedAppearance.update { it.copy(artTransitionMode = option) } },
                            label = { Text(label) })
                    }
                }
                TextButton(onClick = {
                    DesktopAdvancedAppearance.update {
                        it.copy(
                            miniPlayerHeight = DesktopMiniPlayerHeight.DEFAULT,
                            miniPlayerArtwork = true,
                            miniPlayerMetadata = true,
                            miniPlayerProgress = DesktopMiniProgress.THIN,
                            miniPlayerArtShape = DesktopArtworkShape.ROUNDED,
                            miniPlayerShowShuffle = true,
                            miniPlayerShowRepeat = true,
                            miniPlayerTapExpands = true,
                            miniPlayerMaterial = DesktopMiniPlayerMaterial.GLASS,
                        )
                    }
                }) { Text("Reset mini-player contents") }
            }
            if (matches("desktop.dock_material")) {
                Text("Mini-player surface", color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                    DesktopMiniPlayerMaterial.entries.forEach { option ->
                        FilterChip(colors = desktopChipColors(), selected = config.miniPlayerMaterial == option,
                            onClick = { DesktopAdvancedAppearance.update { it.copy(miniPlayerMaterial = option) } },
                            label = { Text(option.name.lowercase().replaceFirstChar(Char::uppercase)) })
                    }
                }
            }
        }
        if (matches("desktop.window_material") && DesktopWindowBackdrop.available) SettingsGroup("Window material") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.desktopHorizontalScroll()) {
                DesktopBackdrop.entries.forEach { option ->
                    FilterChip(colors = desktopChipColors(), selected = windowMaterial == option,
                        onClick = { DesktopWindowBackdrop.set(option) }, label = { Text(option.label) })
                }
            }
            Text("Mica/Acrylic require Windows 11 version 22H2 or later.", color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { DesktopWindowBackdrop.set(DesktopBackdrop.MICA) }) { Text("Reset window material") }
        }

        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                val chooser = javax.swing.JFileChooser().apply { dialogTitle = "Export Muses appearance"; selectedFile = java.io.File("muses-appearance.json") }
                if (chooser.showSaveDialog(null) == javax.swing.JFileChooser.APPROVE_OPTION) {
                    runCatching { chooser.selectedFile.writeText(DesktopAdvancedAppearance.export(System.getProperty("muses.version") ?: "unknown")) }
                        .onSuccess { status = "Appearance exported." }.onFailure { status = "Export failed: ${it.message}" }
                }
            }) { Text("Export JSON") }
            OutlinedButton(onClick = {
                val chooser = javax.swing.JFileChooser().apply { dialogTitle = "Import Muses appearance" }
                if (chooser.showOpenDialog(null) == javax.swing.JFileChooser.APPROVE_OPTION) {
                    runCatching {
                        require(chooser.selectedFile.length() <= 65_536L) { "Appearance file is larger than 64 KB" }
                        DesktopAdvancedAppearance.decode(chooser.selectedFile.readText())
                    }
                        .onSuccess { imported = it }.onFailure { status = "Import rejected: ${it.message}" }
                }
            }) { Text("Import JSON") }
            TextButton(onClick = { applyPreset("Default") }) { Text("Reset all") }
        }
        status?.let { Text(it, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall) }
    }

    imported?.let { candidate ->
        AlertDialog(
            onDismissRequest = { imported = null },
            title = { Text("Import appearance settings?") },
            text = {
                val differences = buildList {
                    if (config.textScale != candidate.appearance.textScale) add("Text scale ${config.textScale} → ${candidate.appearance.textScale}")
                    if (config.fontFamily != candidate.appearance.fontFamily) add("Font ${config.fontFamily} → ${candidate.appearance.fontFamily}")
                    if (config.density != candidate.appearance.density) add("Density ${config.density} → ${candidate.appearance.density}")
                    if (config.shelfSpacing != candidate.appearance.shelfSpacing) add("Home spacing ${config.shelfSpacing} → ${candidate.appearance.shelfSpacing} dp")
                    if (config.amoledDark != candidate.appearance.amoledDark) add("AMOLED background ${config.amoledDark} → ${candidate.appearance.amoledDark}")
                    if (config.fixedAccentArgb != candidate.appearance.fixedAccentArgb) add("Fixed accent changes")
                    if (config.paletteStrength != candidate.appearance.paletteStrength) add("Artwork palette strength changes")
                    if (candidate.desktopSettings != null) add("Existing interface, glass, player background, dock, and window settings are included")
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (differences.isEmpty()) "No settings differ from the current appearance." else differences.joinToString("\n"))
                    Text("Values are validated and clamped before applying. Unknown fields are ignored.", color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    DesktopAdvancedAppearance.update { candidate.appearance }
                    candidate.desktopSettings?.let(::applyUserPreset)
                    imported = null
                    status = "Appearance imported."
                }) { Text("Import") }
            },
            dismissButton = { TextButton(onClick = { imported = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun DesktopMiniPlayerCustomizationSettings() {
    var expanded by remember { mutableStateOf(false) }
    val title = DesktopStrings["floating_player_appearance", "Floating player appearance"]
    val subtitle = DesktopStrings[
        "floating_player_appearance_subtitle",
        "Adjust its position, size, glass contrast, rim and corner curve",
    ]
    if (settingsRowVisible(title, subtitle)) {
        Row(
            Modifier.fillMaxWidth().desktopRowClickable { expanded = !expanded }.padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(subtitle, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
            }
            Icon(
                if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                if (expanded) "Collapse customization" else "Expand customization",
                tint = DesktopSecondary,
            )
        }
    }
    if (!expanded) return

    val position by DesktopMiniPlayerAppearance.position.collectAsState()
    val width by DesktopMiniPlayerAppearance.width.collectAsState()
    val bottomInset by DesktopMiniPlayerAppearance.bottomInset.collectAsState()
    val cornerRadius by DesktopMiniPlayerAppearance.cornerRadius.collectAsState()
    val contrast by DesktopMiniPlayerAppearance.contrast.collectAsState()
    val rim by DesktopMiniPlayerAppearance.rim.collectAsState()
    Column(Modifier.fillMaxWidth().padding(start = 14.dp, bottom = 10.dp)) {
        Text("Dock position", color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
            DesktopMiniPlayerPosition.entries.forEach { option ->
                FilterChip(
                    colors = desktopChipColors(),
                    selected = position == option,
                    onClick = { DesktopMiniPlayerAppearance.setPosition(option) },
                    label = { Text(option.name.lowercase().replaceFirstChar(Char::uppercase)) },
                )
            }
        }
        MiniPlayerAppearanceSlider("Maximum width", "$width dp", width.toFloat(), 560f..920f, 17) {
            DesktopMiniPlayerAppearance.setWidth(it.roundToInt())
        }
        MiniPlayerAppearanceSlider("Bottom spacing", "$bottomInset dp", bottomInset.toFloat(), 0f..120f, 23) {
            DesktopMiniPlayerAppearance.setBottomInset(it.roundToInt())
        }
        MiniPlayerAppearanceSlider("Corner curve", "$cornerRadius dp", cornerRadius.toFloat(), 0f..48f, 23) {
            DesktopMiniPlayerAppearance.setCornerRadius(it.roundToInt())
        }
        MiniPlayerAppearanceSlider("Glass contrast", "${(contrast * 100).roundToInt()}%", contrast, 0.48f..0.9f, 20) {
            DesktopMiniPlayerAppearance.setContrast(it)
        }
        MiniPlayerAppearanceSlider("Rim highlight", "${(rim * 100).roundToInt()}%", rim, 0f..0.7f, 13) {
            DesktopMiniPlayerAppearance.setRim(it)
        }
        Text(
            "Rim highlight adjusts the glass edge. Optical refraction is not provided by the current renderer.",
            color = DesktopSecondary,
            style = MaterialTheme.typography.bodySmall,
        )
        TextButton(onClick = {
            DesktopMiniPlayerAppearance.setPosition(DesktopMiniPlayerPosition.CENTER)
            DesktopMiniPlayerAppearance.setWidth(720)
            DesktopMiniPlayerAppearance.setBottomInset(16)
            DesktopMiniPlayerAppearance.setCornerRadius(20)
            DesktopMiniPlayerAppearance.setContrast(0.72f)
            DesktopMiniPlayerAppearance.setRim(0.32f)
        }) { Text("Reset dock appearance") }
    }
}

@Composable
private fun MiniPlayerAppearanceSlider(
    title: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChangeFinished: () -> Unit = {},
    onValueChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(valueLabel, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
        }
        DesktopBareSlider(value, onValueChange, valueRange = valueRange, steps = steps, onValueChangeFinished = onValueChangeFinished)
    }
}

/** The line at the foot of the settings sheet, as Android has it. */
@Composable
private fun DesktopSettingsFooter(onLicenses: () -> Unit) {
    val version = remember { System.getProperty("muses.version") ?: "1.0.0" }
    val linkStyles = TextLinkStyles(
        style = SpanStyle(color = DesktopAccent, textDecoration = TextDecoration.Underline),
    )
    Text(
        text = buildAnnotatedString {
            append("Muses $version  ")
            withLink(LinkAnnotation.Clickable("licenses", linkStyles) { onLicenses() }) {
                append("Licenses")
            }
            append("\n~YouTube Music Backend")
        },
        style = MaterialTheme.typography.labelSmall,
        color = DesktopSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 8.dp),
    )
}

/** Everything this build is assembled from, and the terms each part came under. A page of Settings. */
@Composable
private fun DesktopLicensesPage(onDismiss: () -> Unit) {
    DesktopSettingsPageFrame {
        Text(
            DesktopStrings["d_third_party_licenses", "Third-party licenses"],
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 20.dp, bottom = 4.dp),
        )
        Text(
            DesktopStrings["d_muses_is_free_software_and_so_is_everything_it_is_bui", "Muses is free software, and so is everything it is built on."],
            color = DesktopSecondary,
            style = MaterialTheme.typography.bodySmall,
        )
        val touchScroll7218 = rememberLazyListState() // 360 T3 hook
        LazyColumn(
            modifier = Modifier.weight(1f).desktopTouchScroll(touchScroll7218), // 360 T3 hook
            state = touchScroll7218,
            contentPadding = PaddingValues(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            desktopCreditsItems() // ABOUT P03 hook: the credits list comes first, then the licence text below.
            DesktopLicenses.groups.forEach { group ->
                item(key = group.title) {
                    SettingsGroup(group.title) {
                        group.entries.forEach { entry ->
                            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(entry.name, fontWeight = FontWeight.Medium)
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        entry.license,
                                        color = DesktopAccent,
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                                if (entry.note.isNotBlank()) {
                                    Text(
                                        entry.note,
                                        color = DesktopSecondary,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                                Text(
                                    entry.url,
                                    color = DesktopSecondary.copy(alpha = 0.7f),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 18.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = DesktopAccent, contentColor = Color.Black),
            ) { Text(DesktopStrings["done", "Done"]) }
        }
    }
}

@Composable
private fun DesktopSourceSettingsRow(
    position: Int,
    config: DesktopSourceConfig,
    status: String?,
    skippedByQuality: Boolean = false,
    onEdit: (() -> Unit)?,
    onToggle: ((Boolean) -> Unit)?,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
) {
    val enabledAlpha = if (config.enabled) 1f else 0.45f
    Row(
        Modifier
            .fillMaxWidth()
            .desktopRowClickable(enabled = onEdit != null) { onEdit?.invoke() }
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "$position",
            color = DesktopSecondary,
            modifier = Modifier.width(20.dp).alpha(enabledAlpha),
        )
        Icon(
            when (config.kind) {
                DesktopSourceKind.ADDON -> Icons.Rounded.Extension
                DesktopSourceKind.CUSTOM_MODULE, DesktopSourceKind.MODULE -> Icons.Rounded.Extension
                DesktopSourceKind.JIOSAAVN -> Icons.Rounded.GraphicEq
                DesktopSourceKind.YOUTUBE -> Icons.Rounded.PlayCircle
            },
            contentDescription = null,
            tint = DesktopAccent,
            modifier = Modifier.size(21.dp).alpha(enabledAlpha),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).alpha(enabledAlpha)) {
            Text(config.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                when {
                    // The ceiling in force, not the switch, is why this one is being passed over —
                    // worth saying, or the row reads as enabled and silently unused.
                    skippedByQuality -> "Skipped at this audio quality"
                    status != null -> status
                    !config.isComplete -> "Setup required"
                    config.kind.needsServer -> "Checking…"
                    else -> config.kind.detail
                } + if (!config.allowDownloads) {
                    " · " + DesktopStrings["source_downloads_off", "Streaming only"]
                } else {
                    ""
                },
                color = if (skippedByQuality) DesktopAccent else DesktopSecondary,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        if (onMoveUp != null) {
            IconButton(onClick = onMoveUp, modifier = Modifier.size(32.dp.forTouch())) {
                Icon(Icons.Rounded.KeyboardArrowUp, "Move source earlier")
            }
        }
        if (onMoveDown != null) {
            IconButton(onClick = onMoveDown, modifier = Modifier.size(32.dp.forTouch())) {
                Icon(Icons.Rounded.KeyboardArrowDown, "Move source later")
            }
        }
        if (onToggle == null) {
            Text(DesktopStrings["always_on", "Always on"], color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
        } else {
            Switch(checked = config.enabled, onCheckedChange = onToggle, colors = desktopSwitchColors())
        }
    }
}

@Composable
private fun DesktopSourceEditorDialog(
    config: DesktopSourceConfig,
    configuredSources: List<DesktopSourceConfig>,
    isNew: Boolean,
    status: String?,
    onDismiss: () -> Unit,
    onSave: (DesktopSourceConfig) -> Unit,
    onRemove: () -> Unit,
    onTest: (DesktopSourceConfig) -> Unit,
) {
    var label by remember(config.id) { mutableStateOf(config.label) }
    var baseUrl by remember(config.id) { mutableStateOf(config.baseUrl) }
    var checking by remember(config.id) { mutableStateOf(false) }
    var message by remember(config.id) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val candidate = config.copy(label = label.trim(), baseUrl = baseUrl.trim())

    /** Works out what is actually on the end of the URL before storing it. */
    fun identify(thenSave: Boolean) {
        if (candidate.baseUrl.isBlank() || checking) return
        checking = true
        message = null
        scope.launch {
            val outcome = DesktopSourceFormats.identify(candidate.baseUrl)
            checking = false
            outcome.fold(
                onSuccess = { detected ->
                    when (detected) {
                        is DesktopDetectedFormat.Addon -> {
                            val named = candidate.copy(
                                kind = DesktopSourceKind.ADDON,
                                baseUrl = detected.baseUrl,
                                label = candidate.label.ifBlank { detected.manifest.displayName },
                                allowDownloads = detected.manifest.downloadsAllowed,
                            )
                            val duplicate = configuredSources.duplicateOf(named.baseUrl, exceptId = named.id)
                            if (duplicate != null) {
                                message = "Already added as ${duplicate.displayName}"
                            } else {
                                message = "Addon · ${detected.manifest.displayName}"
                                if (thenSave) onSave(named)
                            }
                        }
                        is DesktopDetectedFormat.ModuleIndex -> {
                            val asIndex = candidate.copy(
                                kind = DesktopSourceKind.CUSTOM_MODULE,
                                baseUrl = detected.url.ifBlank { candidate.baseUrl },
                            )
                            message = "Module index · ${detected.moduleCount} modules"
                            if (thenSave) onSave(asIndex)
                        }
                        is DesktopDetectedFormat.Unsupported -> message = detected.reason
                    }
                },
                onFailure = { message = it.message ?: "Nothing answered at that address" },
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Add a source" else config.displayName) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = {
                        baseUrl = it
                        message = null
                    },
                    modifier = Modifier.trackTextFocus().fillMaxWidth(),
                    label = { Text(DesktopStrings["d_addon_url", "Addon URL"]) },
                    placeholder = { Text("https://example.com/addon") },
                    singleLine = true,
                )
                Text(
                    DesktopStrings[
                        "d_an_addon_server",
                        "An addon server — Muses asks it over plain HTTP and runs no code from it. " +
                            "A compatible module index also works and is stored as one.",
                    ],
                    color = DesktopSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    modifier = Modifier.trackTextFocus().fillMaxWidth(),
                    label = { Text(DesktopStrings["d_name_optional", "Name (optional)"]) },
                    placeholder = { Text(DesktopStrings["d_my_music_source", "My music source"]) },
                    singleLine = true,
                )
                (message ?: status)?.let {
                    Text(it, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        dismissButton = {
            Row {
                if (!isNew) TextButton(onClick = onRemove) { Text(DesktopStrings["remove", "Remove"]) }
                TextButton(onClick = onDismiss) { Text(DesktopStrings["cancel", "Cancel"]) }
            }
        },
        confirmButton = {
            Row {
                TextButton(
                    onClick = {
                        onTest(candidate)
                        identify(thenSave = false)
                    },
                    enabled = candidate.baseUrl.isNotBlank() && !checking,
                ) {
                    Text(if (checking) "Checking…" else "Test")
                }
                TextButton(
                    onClick = { identify(thenSave = true) },
                    enabled = candidate.baseUrl.isNotBlank() && !checking,
                ) {
                    Text(DesktopStrings["save", "Save"])
                }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopCollectionPage(
    collection: DesktopCollection,
    loadingMore: Boolean,
    onLoadMore: () -> Unit,
    /** The three edits only a playlist's owner is offered. */
    onRename: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    /** Copies the release's own YouTube Music link; null for anything with no link to share. */
    onShare: (() -> Unit)?,
    onRemoveFromPlaylist: ((Song) -> Unit)?,
    likedIds: Set<String>,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onShuffle: (List<Song>) -> Unit,
    onDownloadAll: (List<Song>) -> Unit,
    animatedCanvas: Boolean,
    onToggleLike: (Song) -> Unit,
    onDownload: (Song) -> Unit,
    onAddToPlaylist: (Song) -> Unit,
    downloadedIds: Set<String>,
    downloadInProgress: Set<String>,
    contentPadding: PaddingValues,
    /** UI U1: the "…" button of a row, and the right-click menu of a row. */
    menu: @Composable (Song) -> Unit,
    contextMenu: @Composable (Song, Boolean, () -> Unit) -> Unit,
) {
    val songs = collection.songs
    // The phone's "search this list": a filter over the rows already loaded.
    var searching by remember(collection.browseId) { mutableStateOf(false) }
    var listQuery by remember(collection.browseId) { mutableStateOf("") }
    val shownSongs = remember(songs, listQuery) {
        val needle = listQuery.trim()
        songs.withIndex().filter { (_, song) ->
            needle.isBlank() || song.title.contains(needle, ignoreCase = true) ||
                song.artist.contains(needle, ignoreCase = true) ||
                song.albumName.orEmpty().contains(needle, ignoreCase = true)
        }
    }
    var moreOpen by remember(collection.browseId) { mutableStateOf(false) }
    val subtitleParts = collection.subtitle
        .split(" • ", " · ", " | ")
        .map(String::trim)
        .filter(String::isNotBlank)
    val credit = subtitleParts.firstOrNull {
        it.lowercase() !in setOf("album", "single", "ep", "playlist", "artist") &&
            !it.matches(Regex("\\d{4}")) &&
            !it.matches(Regex("\\d{1,2}:\\d{2}(?::\\d{2})?")) &&
            !it.matches(Regex("[0-9,.]+\\s*(?:songs?|tracks?)", RegexOption.IGNORE_CASE))
    }.orEmpty()
    val typeLabel = when (collection.type) {
        BrowseType.ALBUM -> "Album"
        BrowseType.PLAYLIST -> "Playlist"
        BrowseType.ARTIST -> "Artist"
        BrowseType.OTHER -> "Collection"
    }
    val metadata = buildList {
        add(typeLabel.uppercase())
        subtitleParts.firstOrNull { it.matches(Regex("\\d{4}")) }?.let(::add)
        if (songs.isNotEmpty()) add("${songs.size} songs")
        val seconds = songs.sumOf { it.durationText.durationMillis() / 1_000L }
        if (seconds > 0) add(formatCollectionDuration(seconds))
    }.joinToString(" • ").uppercase()
    DesktopPageScaffold(contentPadding) {
        val touchScroll7532 = rememberLazyListState() // 360 T3 hook
        LazyColumn(
            modifier = Modifier.desktopTouchScroll(touchScroll7532), // 360 T3 hook
            state = touchScroll7532,
            contentPadding = pagePadding(
                start = DesktopPageGutter,
                top = DesktopPageGutter,
                end = DesktopPageGutter,
                bottom = 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 36.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // The services hang motion artwork off the release, so a page for one asks for
                    // it directly rather than picking a track and hoping it sits on the right
                    // edition.
                    val albumCanvas by produceState<DesktopCanvasArtwork?>(null, collection.title, animatedCanvas) {
                        value = if (!animatedCanvas) {
                            null
                        } else {
                            withContext(Dispatchers.IO) {
                                DesktopCanvasClient.lookupAlbum(
                                    collection.title,
                                    songs.firstOrNull()?.artist.orEmpty(),
                                )
                            }
                        }
                    }
                    Box(Modifier.size(286.dp.fitWindow(24.dp)).clip(RoundedCornerShape(8.dp))) { // 360 T2 hook
                        DesktopArtwork(
                            DesktopCoverOverrides.resolve(collection.browseId)
                                ?: collection.thumbnailUrl ?: songs.firstOrNull()?.thumbnailUrl,
                            Modifier.fillMaxSize(),
                        )
                        albumCanvas?.let {
                            DesktopCanvasView(it.url, Modifier.fillMaxSize(), fallbackUrl = it.fallbackUrl)
                        }
                    }
                    Spacer(Modifier.width(30.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            typeLabel.uppercase(),
                            color = DesktopSecondary,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.2.sp,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            collection.title,
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (credit.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                credit,
                                color = DesktopAccent,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (metadata.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(metadata, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(Modifier.height(24.dp))
                        // The phone's release controls, in its order: Shuffle, Play, search this
                        // list, and everything else behind the overflow — downloading a release is
                        // done once, finding a track on it is done while reading the page.
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            DesktopCircleButton(MusesIcons.Shuffle, DesktopStrings["shuffle", "Shuffle"], onClick = { onShuffle(songs) })
                            DesktopPlayPill(
                                label = DesktopStrings["play", "Play"],
                                onClick = { if (songs.isNotEmpty()) onPlaySongs(songs, 0) },
                                iconOnly = true,
                            )
                            DesktopCircleButton(
                                if (searching) Icons.Rounded.Close else MusesIcons.Search,
                                if (searching) DesktopStrings["close_search", "Close search"] else DesktopStrings["search_this_list", "Search this list"],
                                onClick = {
                                    searching = !searching
                                    if (!searching) listQuery = ""
                                },
                            )
                            Box {
                                DesktopCircleButton(Icons.Rounded.MoreHoriz, DesktopStrings["more", "More"], onClick = { moreOpen = true })
                                if (moreOpen) DismissOnDisplayChange { moreOpen = false }
                                DropdownMenu(expanded = moreOpen, onDismissRequest = { moreOpen = false }) {
                                    DropdownMenuItem(
                                        text = { Text(DesktopStrings["download_all", "Download all"]) },
                                        leadingIcon = { Icon(MusesIcons.Download, null) },
                                        onClick = {
                                            moreOpen = false
                                            onDownloadAll(songs)
                                        },
                                    )
                                    onShare?.let { share ->
                                        DropdownMenuItem(
                                            text = { Text(DesktopStrings["share", "Share"]) },
                                            leadingIcon = { Icon(Icons.Rounded.Share, null) },
                                            onClick = {
                                                moreOpen = false
                                                share()
                                            },
                                        )
                                    }
                                    onRename?.let { rename ->
                                        DropdownMenuItem(
                                            text = { Text(DesktopStrings["rename", "Rename"]) },
                                            leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                                            onClick = {
                                                moreOpen = false
                                                rename()
                                            },
                                        )
                                    }
                                    onDelete?.let { delete ->
                                        DropdownMenuItem(
                                            text = { Text(DesktopStrings["delete", "Delete"]) },
                                            leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                                            onClick = {
                                                moreOpen = false
                                                delete()
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (searching) {
                item(key = "collection-search") {
                    DesktopSearchField(
                        query = listQuery,
                        onQueryChange = { listQuery = it },
                        onSearch = {},
                        modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                        placeholder = DesktopStrings["search_this_list", "Search this list"],
                    )
                }
            }
            itemsIndexed(shownSongs, key = { _, (index, song) -> "${song.videoId}-$index" }) { position, (index, song) ->
                DesktopCollectionSongRow(
                    // Striped by place on screen, not track number, so a filtered list still
                    // alternates.
                    striped = position % 2 == 1,
                    song = song,
                    collectionType = collection.type,
                    liked = song.videoId in likedIds,
                    onClick = { _ -> onPlaySongs(songs, index) },
                    onToggleLike = onToggleLike,
                    onDownload = onDownload,
                    onAddToPlaylist = onAddToPlaylist,
                    downloaded = song.videoId in downloadedIds,
                    downloadInProgress = song.videoId in downloadInProgress,
                    number = index + 1,
                    onRemove = onRemoveFromPlaylist?.takeIf { song.setVideoId != null },
                    menu = menu,
                    contextMenu = contextMenu,
                )
            }
            if (collection.continuation != null) {
                // Reaching this row is what asks for the next page, the way the home feed pages.
                item(key = "collection-more") {
                    LaunchedEffect(songs.size) { onLoadMore() }
                    Box(
                        Modifier.fillMaxWidth().height(72.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (loadingMore) {
                            CircularProgressIndicator(
                                color = DesktopAccent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * The width of a collection row's action cluster, fixed so the duration column lines up down the
 * table whichever rows can be removed.
 */
private fun collectionActionsWidth(hasRemove: Boolean): Dp =
    if (hasRemove) 170.dp else 136.dp // UI U1: +34 dp for the "…" button

@Composable
private fun DesktopCollectionSongRow(
    song: Song,
    collectionType: BrowseType,
    liked: Boolean,
    onClick: (Song) -> Unit,
    onToggleLike: ((Song) -> Unit)?,
    onDownload: ((Song) -> Unit)?,
    onAddToPlaylist: ((Song) -> Unit)?,
    downloaded: Boolean,
    downloadInProgress: Boolean,
    number: Int,
    /** Every other row is shaded, so a wide row can be followed across to its buttons. */
    striped: Boolean,
    /** Takes this row out of the playlist being read. */
    onRemove: ((Song) -> Unit)? = null,
    /** UI U1: the "…" button and the right-click menu. */
    menu: @Composable (Song) -> Unit,
    contextMenu: @Composable (Song, Boolean, () -> Unit) -> Unit,
) {
    var contextOpen by remember(song.videoId) { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(if (striped) Color.White.copy(alpha = 0.04f) else Color.Transparent)
            .liquidRowSelection(song.videoId, RoundedCornerShape(10.dp))
            .artSource(song.videoId) // UI U6 hook: the row is this song's click source
            .onSecondaryPress { LiquidRowSelection.select(song.videoId); contextOpen = true } // UI U1 hook (before clickable)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = if (LiquidRowSelection.enabled) null else LocalIndication.current,
            ) { onClick(song) }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val nowPlaying = song.isNowPlaying()
        Text(
            number.toString(),
            Modifier.width(28.dp),
            color = DesktopSecondary,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelSmall,
        )
        Spacer(Modifier.width(12.dp))
        // No sleeve on an album's rows.
        if (collectionType != BrowseType.ALBUM) {
            DesktopArtwork(song.thumbnailUrl, Modifier.size(44.dp).clip(RoundedCornerShape(6.dp)), px = ROW_ART_PX)
            Spacer(Modifier.width(12.dp))
        }
        Text(
            song.title,
            Modifier.weight(0.42f),
            color = if (nowPlaying) Color.White else Color.White.copy(alpha = 0.75f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontWeight = FontWeight.Medium,
        )
        Text(
            song.artist,
            Modifier.weight(0.20f).padding(horizontal = 8.dp),
            color = DesktopSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        // Every row of an album is on that album; the column would only repeat the page's title.
        if (collectionType != BrowseType.ALBUM && DesktopCompactMath.showAlbumColumn(LocalDesktopSizeClass.current)) { // P12 hook
            Text(
                song.albumName ?: "—",
                Modifier.weight(0.25f).padding(horizontal = 8.dp),
                color = DesktopSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (DesktopCompactMath.showDuration(LocalDesktopSizeClass.current)) Text( // P12 hook
            song.durationText ?: "—",
            Modifier.width(58.dp),
            color = DesktopSecondary,
            textAlign = TextAlign.End,
            style = MaterialTheme.typography.bodySmall,
        )
        Row(
            Modifier.desktopCompactActions(LocalDesktopSizeClass.current, collectionActionsWidth(onRemove != null)), // P12 hook
            horizontalArrangement = Arrangement.End,
        ) {
            onRemove?.let { remove ->
                IconButton(onClick = { remove(song) }, modifier = Modifier.size(34.dp.forTouch())) {
                    Icon(
                        Icons.Rounded.RemoveCircleOutline,
                        DesktopStrings["d_remove_from_playlist", "Remove from playlist"],
                        tint = DesktopSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            onToggleLike?.let { onLike ->
                IconButton(onClick = { onLike(song) }, modifier = Modifier.size(34.dp.forTouch())) {
                    Icon(
                        if (liked) MusesIcons.HeartFilled else MusesIcons.Heart,
                        "Favorite",
                        tint = if (liked) DesktopAccent else DesktopSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            onDownload?.let { onSave ->
                IconButton(onClick = { if (!downloaded) onSave(song) }, modifier = Modifier.size(34.dp.forTouch())) {
                    if (downloadInProgress) {
                        CircularProgressIndicator(Modifier.size(16.dp), color = DesktopAccent, strokeWidth = 2.dp)
                    } else {
                        Icon(
                            if (downloaded) MusesIcons.Download else MusesIcons.Download,
                            if (downloaded) "Downloaded" else "Download",
                            tint = if (downloaded) DesktopAccent else DesktopSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            onAddToPlaylist?.let { onAdd ->
                IconButton(onClick = { onAdd(song) }, modifier = Modifier.size(34.dp.forTouch())) {
                    Icon(MusesIcons.Plus, DesktopStrings["add_to_playlist", "Add to playlist"], tint = DesktopSecondary, modifier = Modifier.size(18.dp))
                }
            }
            menu(song) // UI U1 hook
        }
        contextMenu(song, contextOpen) { contextOpen = false } // UI U1 hook
    }
}


/** The track playing, for rows that want to say so. */
private val LocalNowPlaying = compositionLocalOf<Song?> { null }

/** Whether this row is the track being played, for the now-playing highlight. */
@Composable
private fun Song.isNowPlaying(): Boolean = isSameTrackAs(LocalNowPlaying.current)

/** The frosted pane the floating bars are made of. */
@Composable
internal fun Modifier.desktopBarGlass(shape: Shape, customRim: Float? = null, liquid: Boolean = true, liquidId: String? = null): Modifier {
    val fluid by DesktopFluiditySettings.enabled.collectAsState()
    val liquidChrome = rememberDesktopLiquidChromeActive() // LIQUID L4 hook
    val barBase = if (fluid) {
        if (customRim == null) fluidGlass(shape, tint = 0.58f)
        else fluidGlass(shape, tint = 0.58f, rimWidth = 0.dp)
            .border(1.dp, Color.White.copy(alpha = customRim.coerceIn(0f, 0.7f)), shape)
    } else {
        val surface = desktopFrosted(DesktopBarGlass, tintAlpha = 0.55f)
        if (customRim == null) surface.border(0.5.dp, DesktopBarEdge, shape)
        else surface.border(1.dp, Color.White.copy(alpha = customRim.coerceIn(0f, 0.7f)), shape)
    }
    // LIQUID L4 hook: a floating capsule bar (it passes liquidId) uses the liquid engine in Liquid mode; everything
    // else (full-width chrome, Glass, Classic) keeps the overlay exactly as before.
    return when {
        !liquid -> barBase
        liquidId != null && liquidChrome -> barBase.liquidSurface(liquidId, DesktopLiquidChrome.CAPSULE_DP.dp, DesktopLiquidChrome.MERGE_DP.dp)
        else -> barBase.glassOverlay(shape) // UI U9 hook
    }
}

/** The edge of a chrome pane that meets the page, and so has to dissolve into it. */
internal enum class DesktopChromeEdge { NONE, BOTTOM, END }

/**
 * The same pane for the window's own chrome — square-edged, and a shade denser, because the sidebar
 * and top bar carry far more text than a floating bar does.
 *
 * [edge] names the side the page is on. The pane's tint is dissolved across the last [fade] of it so
 * the two meet in a gradient rather than on a line.
 */
@Composable
internal fun Modifier.desktopChromeGlass(
    edge: DesktopChromeEdge = DesktopChromeEdge.NONE,
    fade: Float = 0.2f,
): Modifier {
    val fluid by DesktopFluiditySettings.enabled.collectAsState()
    // Fluidity: a light smoke over the glow. No blur, so nothing re-blurs while the glow moves.
    if (fluid) return fluidChrome()
    return desktopFrosted(
        opaque = DesktopSurface.copy(alpha = 0.88f),
        tintAlpha = 0.46f,
        edge = edge,
        fade = fade,
    )
}

/**
 * The window's own chrome — title bar, top bar, sidebar. Over Windows 11's Mica or Acrylic
 * ([DesktopWindowBackdrop]) it is a light dark tint and nothing else, so DWM's material shows
 * through; the in-app blur would paint the page's backdrop over it. Otherwise the in-app glass.
 *
 * No dissolve over the material: it would fade the tint out into bare material right where the
 * opaque page begins, a lighter stripe along the seam rather than a softer one.
 */
@Composable
internal fun Modifier.desktopWindowGlass(
    edge: DesktopChromeEdge = DesktopChromeEdge.NONE,
    fade: Float = 0.2f,
): Modifier {
    val backdrop by DesktopWindowBackdrop.active.collectAsState()
    val fluid by DesktopFluiditySettings.enabled.collectAsState()
    return if (fluid) {
        fluidChrome()
    } else if (backdrop == DesktopBackdrop.OFF) {
        desktopChromeGlass(edge, fade)
    } else {
        background(Color.Black.copy(alpha = WINDOW_GLASS_TINT))
    }
}

/** Enough to keep white text readable over a bright wallpaper, little enough to let it through. */
private const val WINDOW_GLASS_TINT = 0.28f

/**
 * The separators in the window's chrome. Acrylic lets the wallpaper through bright, and the solid
 * dark divider cut across it as a black line; a faint white one reads as an edge in the glass
 * instead. Mica is dark enough for the usual one.
 */
@Composable
internal fun desktopChromeDivider(): Color {
    val backdrop by DesktopWindowBackdrop.active.collectAsState()
    return if (backdrop == DesktopBackdrop.ACRYLIC) Color.White.copy(alpha = 0.14f) else DesktopDivider
}

@Composable
private fun Modifier.desktopFrosted(
    opaque: Color,
    tintAlpha: Float,
    edge: DesktopChromeEdge = DesktopChromeEdge.NONE,
    fade: Float = 0f,
): Modifier {
    val haze = LocalDesktopHaze.current
    val reduceDynamicBlur by DesktopAppearanceSettings.reduceDynamicBlur.collectAsState()
    if (haze == null || reduceDynamicBlur) {
        return this.background(edge.dissolve(opaque, fade) ?: SolidColor(opaque))
    }
    val dissolve = edge.dissolve(Color.Black, fade)
    return this.hazeEffect(state = haze) {
        // Spelled out rather than taken from a preset.
        blurEnabled = true
        backgroundColor = DesktopSurface
        blurRadius = 30.dp
        // Dark enough that white text on the pane always wins, translucent enough that the
        // colour of what is behind it still comes through.
        tints = listOf(HazeTint(DesktopSurface.copy(alpha = tintAlpha)))
        noiseFactor = 0.04f
        // Assigned either way: the scope belongs to the node and outlives the draw, so a pane that
        // stops dissolving — the leading stretch of the top bar, when the window grows back out of
        // compact — would otherwise keep the mask it was given in the other layout.
        mask = dissolve
    }
}

/** The gradient that takes [colour] to nothing across the pane's last [fade]. */
private fun DesktopChromeEdge.dissolve(colour: Color, fade: Float): Brush? {
    if (this == DesktopChromeEdge.NONE || fade <= 0f) return null
    val stops = arrayOf(
        0f to colour,
        (1f - fade).coerceIn(0f, 1f) to colour,
        1f to Color.Transparent,
    )
    return if (this == DesktopChromeEdge.BOTTOM) {
        Brush.verticalGradient(*stops)
    } else {
        Brush.horizontalGradient(*stops)
    }
}

private fun AutomixPerformanceMode.label(): String = when (this) {
    AutomixPerformanceMode.EFFICIENT -> "Efficient"
    AutomixPerformanceMode.BALANCED -> "Balanced"
    AutomixPerformanceMode.PERFORMANCE -> "Performance"
}

/** Android's description of each rung. */
private fun AutomixPerformanceMode.detail(): String = when (this) {
    AutomixPerformanceMode.EFFICIENT ->
        "1 thread · lowest heat and battery use · analysis may take longer"
    AutomixPerformanceMode.BALANCED ->
        "2 threads · recommended balance of speed, heat and battery"
    AutomixPerformanceMode.PERFORMANCE ->
        "4 threads · fastest analysis · higher heat and battery use"
}

/** Android's wording for the Automix line, so both players read alike. */
private fun TrackAnalysisState.label(): String = when (this) {
    TrackAnalysisState.ANALYSED -> "analysed"
    TrackAnalysisState.REFINING -> "analysed, refining…"
    TrackAnalysisState.ANALYSING -> "analysing…"
    TrackAnalysisState.WAITING -> "waiting"
    TrackAnalysisState.FAILED -> "failed"
}

@Composable
private fun DesktopShelf(
    shelf: HomeShelf,
    onItemClick: (ShelfItem, String?) -> Unit,
    gutter: Dp = DesktopPageGutter,
) {
    Column {
        SectionTitle(shelf.title, shelf.subtitle, gutter)
        DesktopScrollableRow(gutter = gutter) {
            items(shelf.items, key = { it.videoId ?: it.browseId ?: it.title }) { item ->
                DesktopShelfCard(item) { onItemClick(it, shelf.title) }
            }
        }
    }
}

/**
 * A sideways row with the affordances a desktop needs to move it.
 *
 * A carousel longer than the window has no way to be scrolled with a mouse — the wheel belongs to
 * the page underneath — so this adds the three that work: dragging it, the pointer's horizontal
 * ticks while it is hovered, and a paging arrow at whichever end still has more.
 *
 * Shared rather than repeated: every shelf-shaped row in the app wants the same three.
 */
@Composable
internal fun DesktopScrollableRow(
    gutter: Dp = DesktopPageGutter,
    spacing: Dp = 14.dp,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    val rowState = rememberLazyListState()
    DesktopShelfRowChrome.Wrap(rowState) {
        LazyRow(
            state = rowState,
            contentPadding = PaddingValues(horizontal = gutter),
            horizontalArrangement = Arrangement.spacedBy(spacing),
            content = content,
        )
    }
}

/**
 * What every sideways shelf is wrapped in on the desktop — the shared pages' rows too, through
 * [LocalShelfRowChrome]. A mouse cannot swipe a row, so it gets the arrows it pages with, a drag
 * to pull it by, and the horizontal wheel while the pointer is over it.
 */
internal object DesktopShelfRowChrome : ShelfRowChrome {
    @Composable
    override fun Wrap(state: LazyListState, row: @Composable () -> Unit) {
        val scope = rememberCoroutineScope()
        val interaction = remember { MutableInteractionSource() }
        val hovered by interaction.collectIsHoveredAsState()

        /** One screenful, less a sliver so the card at the edge stays in view. */
        fun page(forward: Boolean) {
            val viewport = state.layoutInfo.let { it.viewportEndOffset - it.viewportStartOffset }
            val distance = (viewport - SHELF_PAGE_OVERLAP_PX).coerceAtLeast(SHELF_PAGE_OVERLAP_PX)
            scope.launch { state.animateScrollBy(if (forward) distance.toFloat() else -distance.toFloat()) }
        }

        // Whichever row the pointer is in takes the horizontal ticks; the page underneath keeps the
        // wheel, as it does everywhere else.
        LaunchedEffect(hovered) {
            if (!hovered) return@LaunchedEffect
            DesktopHorizontalScroll.ticks.collect { tick -> state.scrollBy(tick * SHELF_WHEEL_STEP) }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .hoverable(interaction)
                // A row can be taken hold of and pulled, which is the first thing anyone tries.
                .draggable(
                    state = rememberDraggableState { delta -> scope.launch { state.scrollBy(-delta) } },
                    orientation = Orientation.Horizontal,
                ),
        ) {
            row()
            DesktopShelfArrow(
                alignment = Alignment.CenterStart,
                icon = Icons.Rounded.ChevronLeft,
                description = DesktopStrings["d_scroll_left", "Scroll left"],
                visible = hovered && state.canScrollBackward,
                onClick = { page(forward = false) },
            )
            DesktopShelfArrow(
                alignment = Alignment.CenterEnd,
                icon = MusesIcons.ChevronRight,
                description = DesktopStrings["d_scroll_right", "Scroll right"],
                visible = hovered && state.canScrollForward,
                onClick = { page(forward = true) },
            )
        }
    }
}

/** How much of the outgoing card stays visible after a paged scroll. */
internal const val SHELF_PAGE_OVERLAP_PX = 120

/** How far one notch of a horizontal scroll moves a shelf. */
internal const val SHELF_WHEEL_STEP = 90f

@Composable
internal fun BoxScope.DesktopShelfArrow(
    alignment: Alignment,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    visible: Boolean,
    onClick: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.align(alignment).padding(horizontal = 6.dp),
    ) {
        Box(
            Modifier
                .size(34.dp.forTouch())
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, description, tint = Color.White, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun DesktopShelfCard(item: ShelfItem, onClick: (ShelfItem) -> Unit) {
    val width = DesktopCompactMath.shelfCardWidth(158f, LocalDesktopSizeClass.current).dp // P12 hook
    val shape = RoundedCornerShape(10.dp)
    Column(
        Modifier
            .width(width)
            // The whole card answers the pointer, artwork and captions together, so the two do not
            // move independently of each other.
            .desktopHoverLift(shape)
            .clickable { onClick(item) },
    ) {
        Box(
            Modifier
                .size(width)
                .clip(shape)
                .background(DesktopGlass)
                .border(1.dp, Color.White.copy(alpha = 0.12f), shape),
        ) {
            DesktopArtwork(item.thumbnailUrl, Modifier.fillMaxSize())
        }
        Spacer(Modifier.height(8.dp))
        Text(item.title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(item.subtitle, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DesktopSongRow(
    song: Song,
    liked: Boolean,
    onClick: (Song) -> Unit,
    onToggleLike: ((Song) -> Unit)?,
    onDownload: ((Song) -> Unit)? = null,
    onAddToPlaylist: ((Song) -> Unit)? = null,
    downloaded: Boolean = false,
    downloadInProgress: Boolean = false,
    number: Int? = null,
    /** The row's own "…", when the page has a menu to give it. */
    menu: (@Composable (Song) -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(DesktopGlass.copy(alpha = 0.38f))
            .clickable { onClick(song) }
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (number != null) {
            Text(
                "$number",
                Modifier.width(28.dp),
                color = DesktopSecondary,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelSmall,
            )
            Spacer(Modifier.width(12.dp))
        }
        DesktopArtwork(
            song.thumbnailUrl,
            Modifier.size(52.dp).clip(RoundedCornerShape(8.dp)),
            px = ROW_ART_PX,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                song.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.Medium,
                color = if (song.isNowPlaying()) Color.White else Color.White.copy(alpha = 0.75f),
            )
            Text(listOfNotNull(song.artist.takeIf(String::isNotBlank), song.durationText).joinToString(" · "), color = DesktopSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        song.sourceQuality?.let { quality ->
            val badge = quality.uppercase().takeIf { value ->
                value in setOf("LOSSLESS", "FLAC", "HI-RES", "HIRES", "HIGH", "320")
            }
            if (badge != null) {
                Text(
                    badge,
                    color = DesktopAccent,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
        if (onToggleLike != null) {
            IconButton(onClick = { onToggleLike(song) }) { Icon(if (liked) MusesIcons.HeartFilled else MusesIcons.Heart, "Favorite", tint = if (liked) DesktopAccent else DesktopSecondary) }
        }
        if (onDownload != null) {
            if (downloadInProgress) {
                IconButton(onClick = { onDownload(song) }) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = DesktopAccent,
                        strokeWidth = 2.dp,
                    )
                }
            } else {
                IconButton(onClick = { if (!downloaded) onDownload(song) }) {
                    Icon(
                        imageVector = if (downloaded) MusesIcons.Download else MusesIcons.Download,
                        contentDescription = if (downloaded) "Downloaded" else "Download",
                        tint = if (downloaded) DesktopAccent else DesktopSecondary,
                    )
                }
            }
        }
        if (onAddToPlaylist != null) {
            IconButton(onClick = { onAddToPlaylist(song) }) {
                Icon(MusesIcons.Plus, DesktopStrings["add_to_playlist", "Add to playlist"], tint = DesktopSecondary)
            }
        }
        // The same menu every other surface opens, so a row on a list page offers what a row on
        // the player does; the row itself plays.
        menu?.invoke(song)
    }
}

/** A page's box, inset from the shell's chrome. */
@Composable
private fun DesktopPageScaffold(contentPadding: PaddingValues, content: @Composable () -> Unit) {
    val direction = LocalLayoutDirection.current
    Box(
        Modifier.fillMaxSize().padding(
            start = contentPadding.calculateStartPadding(direction),
            end = contentPadding.calculateEndPadding(direction),
            top = contentPadding.calculateTopPadding(),
        ),
    ) {
        CompositionLocalProvider(
            LocalDesktopBottomInset provides contentPadding.calculateBottomPadding(),
        ) {
            content()
        }
    }
}

/** A scrollable's own padding, plus room to clear whatever floats over the page. */
@Composable
private fun pagePadding(
    start: Dp = 0.dp,
    top: Dp = 0.dp,
    end: Dp = 0.dp,
    bottom: Dp = 0.dp,
): PaddingValues {
    // COMPACT P11 hook: smaller horizontal padding in Medium and Compact; the factor is exactly 1 at Wide.
    val factor = DesktopSizeClassMath.pageHorizontalFactor(LocalDesktopSizeClass.current)
    return PaddingValues(
        start = start * factor,
        top = top,
        end = end * factor,
        bottom = bottom + LocalDesktopBottomInset.current,
    )
}

@Composable
private fun SectionTitle(
    title: String,
    subtitle: String = "",
    gutter: Dp = DesktopPageGutter,
    /** An action belonging to this heading, drawn at the far end of it. */
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = gutter), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            if (subtitle.isNotBlank()) Text(subtitle, color = DesktopSecondary, style = MaterialTheme.typography.bodyMedium)
        }
        trailing?.invoke()
    }
}

@Composable
private fun DesktopLoadingPage(label: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = DesktopAccent)
            Spacer(Modifier.height(14.dp))
            Text(label, color = DesktopSecondary)
        }
    }
}

@Composable
private fun DesktopErrorPage(message: String, onRetry: () -> Unit) {
    DesktopEmptyPage(Icons.Rounded.Tune, "Something went wrong", message, onRetry, "Try again")
}

@Composable
private fun DesktopEmptyPage(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, message: String, onAction: (() -> Unit)? = null, actionLabel: String? = null) {
    Column(Modifier.fillMaxWidth().padding(56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = DesktopAccent, modifier = Modifier.size(42.dp))
        Spacer(Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(message, color = DesktopSecondary, textAlign = TextAlign.Center)
        if (onAction != null && actionLabel != null) TextButton(onClick = onAction) { Text(actionLabel) }
    }
}

/**
 * A titled block of settings rows. With [foldEnabled] set (Experimental features) the title becomes a drop-down header:
 * an Enabled / Disabled tag and a chevron; the rows show only while it is open (searching always shows them).
 */
@Composable
private fun SettingsGroup(title: String, foldEnabled: Boolean? = null, content: @Composable () -> Unit) {
    val query = LocalSettingsQuery.current
    // A group whose own name matches shows whole; otherwise only its matching rows do, and the
    // heading goes with them when none are left.
    val wholeGroup = query.isBlank() || title.contains(query, ignoreCase = true)
    val matched = remember(query) { androidx.compose.runtime.mutableStateListOf<String>() }
    val visible = wholeGroup || matched.isNotEmpty()
    // STUDIO S1 hook: tell the category (when searching) that this group has something to show.
    val categoryMatches = LocalSettingsCategoryMatches.current
    DisposableEffect(visible, title, categoryMatches) {
        if (visible) categoryMatches?.add(title)
        onDispose { if (visible) categoryMatches?.remove(title) }
    }
    // The gap belongs to the group, not to the list: as list spacing, every filtered-out group
    // still left its 18dp behind and the surviving ones sat under a band of empty space.
    // SETTINGS FOLD hook: drop-down groups start closed; a search opens them so matches are seen.
    var foldOpen: Boolean by remember { mutableStateOf(false) }
    val showRows: Boolean = foldEnabled == null || foldOpen || query.isNotBlank()
    Column(if (visible) Modifier.padding(bottom = if (foldEnabled == null) 20.dp else 10.dp) else Modifier) {
        if (visible && foldEnabled == null) {
            Text(
                title.uppercase(),
                color = DesktopSecondary,
                style = MaterialTheme.typography.labelSmall,
                // In line with the rows' own text, now that no card sets them in.
                modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
            )
        }
        if (visible && foldEnabled != null) {
            SettingsFoldHeader(title, foldEnabled, showRows) { foldOpen = !foldOpen }
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = showRows,
            enter = androidx.compose.animation.expandVertically() + fadeIn(),
            exit = androidx.compose.animation.shrinkVertically() + fadeOut(),
        ) {
            Column {
                CompositionLocalProvider(
                    LocalSettingsQuery provides if (wholeGroup) "" else query,
                    LocalSettingsMatches provides matched,
                ) {
                    content()
                }
            }
        }
    }
}

/** The header of a drop-down settings group: title, an Enabled / Disabled tag, and a chevron. */
@Composable
private fun SettingsFoldHeader(title: String, enabled: Boolean, open: Boolean, onToggle: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White.copy(alpha = 0.06f), shape)
            .desktopRowClickable(onClick = onToggle)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        val tagShape = RoundedCornerShape(50)
        Text(
            if (enabled) DesktopStrings["settings_tag_enabled", "Enabled"] else DesktopStrings["settings_tag_disabled", "Disabled"],
            style = MaterialTheme.typography.labelMedium,
            color = if (enabled) DesktopAccent else DesktopSecondary,
            modifier = Modifier
                .background(
                    if (enabled) DesktopAccent.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.08f),
                    tagShape,
                )
                .padding(horizontal = 10.dp, vertical = 3.dp),
        )
        Spacer(Modifier.width(10.dp))
        Icon(
            if (open) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
            if (open) "Collapse" else "Expand",
            tint = DesktopSecondary,
            modifier = Modifier.size(22.dp),
        )
    }
}

/** What the settings field is filtering on, or blank when it is empty. */
internal val LocalSettingsQuery = compositionLocalOf { "" }

/** Where a row tells its group that it survived the filter, so an empty group can hide its name. */
internal val LocalSettingsMatches = compositionLocalOf<MutableList<String>?> { null }

/**
 * Whether a row with this text belongs on screen, and registering it with its group when it does.
 * Rows call this first and return early when it is false.
 */
@Composable
private fun settingsRowVisible(title: String, subtitle: String = ""): Boolean {
    val query = LocalSettingsQuery.current
    if (query.isBlank()) return true
    val hit = title.contains(query, ignoreCase = true) || subtitle.contains(query, ignoreCase = true)
    val matches = LocalSettingsMatches.current
    DisposableEffect(hit, title, matches) {
        if (hit) matches?.add(title)
        onDispose { if (hit) matches?.remove(title) }
    }
    return hit
}

/** A settings row that opens something rather than toggling it. */
@Composable
private fun SettingsNavigationRow(title: String, subtitle: String, onClick: () -> Unit) {
    if (!settingsRowVisible(title, subtitle)) return
    Row(
        Modifier
            .fillMaxWidth()
            .desktopRowClickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = DesktopSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(10.dp))
        Icon(
            MusesIcons.ChevronRight,
            null,
            tint = DesktopSecondary,
            modifier = Modifier.size(18.dp),
        )
    }
}

/** A settings row whose control is a slider, with its value read out beside the title. */
/** Material's slider with the step ticks and end-stop dot taken off, as Android draws them. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DesktopBareSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val colors = SliderDefaults.colors(
        thumbColor = Color.White,
        activeTrackColor = Color.White,
        inactiveTrackColor = Color.White.copy(alpha = 0.24f),
    )
    Slider(
        value = value,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        valueRange = valueRange,
        steps = steps,
        colors = colors,
        track = { state ->
            SliderDefaults.Track(
                sliderState = state,
                colors = colors,
                drawStopIndicator = null,
                drawTick = { _, _ -> },
            )
        },
        modifier = modifier,
    )
}

@Composable
private fun SettingsToggle(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    SettingsToggle(title, subtitle, null, checked, onCheckedChange) // P07 hook: no detail
}

/** A toggle whose longer explanation sits behind a small info button ([detail], searchable). */
@Composable
private fun SettingsToggle(
    title: String,
    subtitle: String,
    detail: String?, // P07 hook
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    var detailOpen: Boolean by remember { mutableStateOf(false) }
    if (!settingsRowVisible(title, settingsMatchText(subtitle, detail))) return
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .desktopRowClickable { onCheckedChange(!checked) }
                .padding(vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(subtitle, color = DesktopSecondary, style = MaterialTheme.typography.bodyMedium, maxLines = 3)
            }
            if (detail != null) {
                Spacer(Modifier.width(8.dp))
                SettingsDetailButton(detailOpen) { detailOpen = !detailOpen }
            }
            Spacer(Modifier.width(18.dp))
            Switch(checked = checked, onCheckedChange = onCheckedChange, colors = desktopSwitchColors())
        }
        if (detail != null && settingsDetailShown(detailOpen, LocalSettingsQuery.current, detail)) {
            SettingsDetailText(detail)
        }
    }
}

@Composable
private fun SettingsRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    detail: String? = null, // P07 hook: before onClick so trailing-lambda callers still bind to onClick
    onClick: (() -> Unit)? = null,
) {
    var detailOpen: Boolean by remember { mutableStateOf(false) }
    if (!settingsRowVisible(title, settingsMatchText(subtitle, detail))) return
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .desktopRowClickable(enabled = onClick != null) { onClick?.invoke() }
                .padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(Color.White.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = DesktopAccent, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(subtitle, color = DesktopSecondary, style = MaterialTheme.typography.bodyMedium, maxLines = 3)
            }
            if (detail != null) {
                Spacer(Modifier.width(8.dp))
                SettingsDetailButton(detailOpen) { detailOpen = !detailOpen }
            }
            if (onClick != null) {
                Spacer(Modifier.width(10.dp))
                Icon(MusesIcons.ChevronRight, null, tint = DesktopSecondary, modifier = Modifier.size(18.dp))
            }
        }
        if (detail != null && settingsDetailShown(detailOpen, LocalSettingsQuery.current, detail)) {
            SettingsDetailText(detail)
        }
    }
}

@Composable
private fun DesktopActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(modifier.clip(CircleShape).background(DesktopAccent).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Color.Black, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, color = Color.Black, fontWeight = FontWeight.SemiBold)
    }
}

private fun SearchResult.key(): String = when (this) {
    is SearchResult.TopTrack -> "track:${song.videoId}"
    is SearchResult.Track -> "track:${song.videoId}"
    is SearchResult.Browse -> "browse:${item.browseId}"
}

private fun ShelfItem.toSong(): Song {
    val parts = subtitle.split(" • ", " · ", " | ").filter(String::isNotBlank)
    // Android's InnertubeParser uses the first non-type/non-tally segment.
    val artist = parts.firstOrNull {
        !it.matches(SHELF_DURATION) &&
            it.lowercase() !in SHELF_TYPE_WORDS &&
            !it.matches(SHELF_TALLY)
    } ?: "Unknown Artist"
    return Song(
        videoId = videoId.orEmpty(),
        title = title,
        artist = artist,
        thumbnailUrl = thumbnailUrl,
        durationText = parts.firstOrNull { it.matches(SHELF_DURATION) },
    )
}

private fun String.isUnknownArtist(): Boolean =
    trim().equals("unknown", ignoreCase = true) ||
        trim().equals("unknown artist", ignoreCase = true) ||
        trim().equals("unknown artist(s)", ignoreCase = true) ||
        isBlank()

private val SHELF_DURATION = Regex("""\d{1,2}:\d{2}(?::\d{2})?""")
private val SHELF_TALLY = Regex("[0-9,.]+\\s*(?:views?|likes?|songs?)", RegexOption.IGNORE_CASE)
private val SHELF_TYPE_WORDS = setOf("song", "video", "album", "ep", "single", "playlist", "mix")

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1_000L).coerceAtLeast(0L)
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

private fun formatCollectionDuration(totalSeconds: Long): String {
    val minutes = totalSeconds / 60L
    return if (minutes < 60L) {
        "$minutes min"
    } else {
        "${minutes / 60L} hr ${minutes % 60L} min"
    }
}

private fun formatSleepTimer(ms: Long): String = formatTime(ms)
