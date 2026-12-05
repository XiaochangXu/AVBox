package com.github.avbox.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.sourcedata.SourceQueries
import com.github.avbox.osc.ui.DetailFlatBackdrop
import com.github.avbox.osc.ui.DetailHost
import com.github.avbox.osc.ui.DetailPage
import com.github.avbox.osc.ui.DetailPageState
import com.github.avbox.osc.ui.EpisodeSheet
import com.github.avbox.osc.ui.components.ImagePalette
import com.github.avbox.osc.ui.components.LocalTopBarGlassBackdrop
import com.github.avbox.osc.ui.flatHeroLayout
import com.github.avbox.osc.ui.platform.PlatformToast
import com.github.avbox.osc.ui.platform.platformSmallestWidthDp
import com.github.avbox.osc.ui.platform.screenHeightDp
import com.github.avbox.osc.ui.platform.screenWidthDp
import com.github.avbox.osc.ui.theme.LocalThemeConfig
import com.github.avbox.osc.ui.theme.customScheme
import com.github.avbox.osc.ui.theme.isDark
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.TmdbImages
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MusicUnsupportedText = "不支持进入音乐页"

private const val CastUnsupportedText = "不支持投屏"

private val BackdropRecordHeight = 320.dp

private const val TitleBarLightLuminanceThreshold = 0.55f

@Composable
internal fun DesktopDetailPage(
    queries: SourceQueries,
    vodId: String,
    sourceKey: String?,
    onBack: () -> Unit,
    onTitleBarLightContentChange: (Boolean?) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val controller = remember(queries, vodId, sourceKey) {
        DesktopDetailController(queries, scope)
    }
    DisposableEffect(controller) {
        controller.start(vodId, sourceKey)
        onDispose { controller.stop() }
    }

    val base = controller.page
    val playingVod = DesktopPlayer.playingVod()
    LaunchedEffect(playingVod) {
        val playing = playingVod ?: return@LaunchedEffect
        controller.syncPlaying(playing)
    }
    val detail by controller.tmdbDetail.collectAsState()
    val logoPath by controller.tmdbLogoPath.collectAsState()
    val episodeMeta by controller.tmdbEpisodeMeta.collectAsState()
    val heroImages by controller.tmdbHeroImages.collectAsState()
    val heroBackdrops by controller.tmdbHeroBackdrops.collectAsState()
    val posterPath by controller.tmdbPosterPath.collectAsState()
    val person by controller.tmdbPerson.collectAsState()
    val tmdbEpoch by TmdbImages.configEpoch.collectAsState()
    val posterStyleCode = remember(tmdbEpoch) { KV.get(KVKeys.TMDB_POSTER_STYLE, 0) }
    val state = base.copy(
        posterStyleCode = posterStyleCode,
        tmdbDetail = detail,
        tmdbLogoPath = logoPath,
        tmdbEpisodeMeta = episodeMeta,
        tmdbHeroImages = heroImages,
        tmdbHeroBackdrops = heroBackdrops,
        tmdbPosterPath = posterPath,
        tmdbPerson = person,
    )

    val back = rememberUpdatedState(onBack)
    val host = remember(controller) { DesktopDetailHost(controller) { back.value.invoke() } }
    val listState = rememberLazyListState()
    val flatHero = flatHeroLayout(platformSmallestWidthDp(), screenWidthDp(), screenHeightDp())
    val windowHeightDp = screenHeightDp()
    val luminanceRows = remember(windowHeightDp) {
        ImagePalette.topRowsFor(TitleBarHeight.value / windowHeightDp.coerceAtLeast(1).toFloat())
    }
    val pageBackdrop = rememberLayerBackdrop(onDraw = { drawContent() })
    val density = LocalDensity.current
    val backdropBounds: (Size) -> Rect = remember(density) {
        { size -> Rect(0f, 0f, size.width, minOf(size.height, with(density) { BackdropRecordHeight.toPx() })) }
    }
    val pauseBackdrop: () -> Boolean = remember { { DesktopRouteTransition.running } }
    var backdropSeed by remember { mutableStateOf<Int?>(null) }
    var heroTopLuminance by remember(vodId) { mutableStateOf<Float?>(null) }
    val reportTitleBarTone = rememberUpdatedState(onTitleBarLightContentChange)
    val lightContent = if (!flatHero) null else heroTopLuminance?.let { it >= TitleBarLightLuminanceThreshold }
    LaunchedEffect(lightContent) { reportTitleBarTone.value(lightContent) }
    val themeConfig = LocalThemeConfig.current
    val darkTheme = themeConfig.isDark(isSystemInDarkTheme()) || flatHero
    val schemeSeed = backdropSeed ?: if (flatHero) themeConfig.seedArgb else null
    val colorScheme = schemeSeed?.let { argb ->
        remember(argb, darkTheme) {
            customScheme(argb, darkTheme, themeConfig.style)
        }
    } ?: MaterialTheme.colorScheme
    MaterialTheme(colorScheme = colorScheme) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .testTag(DesktopTags.DETAIL_CONTENT),
        ) {
            if (flatHero) {
                DetailFlatBackdrop(
                    state = state,
                    host = host,
                    listState = listState,
                    layerModifier = Modifier.layerBackdrop(pageBackdrop, backdropBounds, pauseBackdrop),
                    onCurrentImage = { image ->
                        scope.launch {
                            val sample = withContext(Dispatchers.Default) {
                                ImagePalette.sampleOf(image, luminanceRows)
                            }
                            if (sample != null) {
                                if (sample.seedArgb != null && backdropSeed == null) backdropSeed = sample.seedArgb
                                heroTopLuminance = sample.topLuminance
                            }
                        }
                    },
                )
            }
            CompositionLocalProvider(LocalTopBarGlassBackdrop provides pageBackdrop) {
                DetailPage(
                    state = state,
                    host = host,
                    listState = listState,
                    topInset = TitleBarHeight,
                )
            }
            EpisodeSheet(state = state, host = host, slideFromEnd = true, showQuality = false)
        }
    }
}

private class DesktopDetailHost(
    private val controller: DesktopDetailController,
    private val onBack: () -> Unit,
) : DetailHost {

    override fun onBack() {
        onBack.invoke()
    }

    override fun onPlay() {
        controller.requestPlay()
    }

    override fun onMusic() {
        PlatformToast.show(MusicUnsupportedText)
    }

    override fun onCast() {
        PlatformToast.show(CastUnsupportedText)
    }

    override fun onCollectToggle() {
        controller.toggleCollect()
    }

    override fun onFollowSave(days: Set<Int>, hour: Int) {
        controller.saveFollow(days, hour)
    }

    override fun onEpisodeClick(index: Int) {
        controller.selectEpisode(index)
    }

    override fun onEpisodeSheetOpen() {
        controller.openEpisodeSheet()
    }

    override fun onEpisodeSheetDismiss() {
        controller.dismissEpisodeSheet()
    }

    override fun onFlagClick(flag: String) {
        controller.selectFlag(flag)
    }

    override fun onToggleReverse() {
        controller.toggleReverse()
    }

    override fun seasonHintFor(name: String?, flag: String?): Int? = controller.seasonHintFor(name, flag)

    override fun ensureTmdbDetail(name: String?, altName: String?, year: Int) {
        controller.ensureDetail(name, altName, year)
    }

    override fun ensureTmdbLogo(title: String?, altTitle: String?, year: Int) {
        controller.ensureLogo(title, altTitle, year)
    }

    override fun ensureTmdbEpisodeMeta(
        name: String?,
        altName: String?,
        year: Int,
        episodeCount: Int,
        seasonHint: Int?,
        episodeNumbers: List<Int>,
    ) {
        controller.ensureEpisodeMeta(name, altName, year, episodeCount, seasonHint, episodeNumbers)
    }

    override fun ensureTmdbHeroImages(title: String?, altTitle: String?, year: Int) {
        controller.ensureHeroImages(title, altTitle, year)
    }

    override fun ensureTmdbHeroBackdrops(title: String?, altTitle: String?, year: Int) {
        controller.ensureHeroBackdrops(title, altTitle, year)
    }

    override fun ensureTmdbPerson(id: Int) {
        controller.ensurePerson(id)
    }

    override fun ensureTmdbPosterPath(title: String?, altTitle: String?, year: Int) {
        controller.ensurePosterPath(title, altTitle, year)
    }
}
