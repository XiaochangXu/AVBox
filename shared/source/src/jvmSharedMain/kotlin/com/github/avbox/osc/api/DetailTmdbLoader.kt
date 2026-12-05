package com.github.avbox.osc.api

import com.github.avbox.osc.bean.DetailTmdbImages
import com.github.avbox.osc.bean.DetailTmdbPersonState
import com.github.avbox.osc.bean.DetailTmdbPosterPathState
import com.github.avbox.osc.bean.TmdbDetail
import com.github.avbox.osc.bean.TmdbEpisode
import com.github.avbox.osc.bean.TmdbPerson
import com.github.avbox.osc.util.TmdbImages
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class DetailTmdbLoader(private val scope: CoroutineScope) {

    private val _detail = MutableStateFlow<TmdbDetail?>(null)
    val detail: StateFlow<TmdbDetail?> = _detail.asStateFlow()

    private val _logoPath = MutableStateFlow<String?>(null)
    val logoPath: StateFlow<String?> = _logoPath.asStateFlow()

    private val _episodeMeta = MutableStateFlow<List<TmdbEpisode>?>(null)
    val episodeMeta: StateFlow<List<TmdbEpisode>?> = _episodeMeta.asStateFlow()

    private val _heroImages = MutableStateFlow<DetailTmdbImages?>(null)
    val heroImages: StateFlow<DetailTmdbImages?> = _heroImages.asStateFlow()

    private val _heroBackdrops = MutableStateFlow<DetailTmdbImages?>(null)
    val heroBackdrops: StateFlow<DetailTmdbImages?> = _heroBackdrops.asStateFlow()

    private val _person = MutableStateFlow<DetailTmdbPersonState?>(null)
    val person: StateFlow<DetailTmdbPersonState?> = _person.asStateFlow()

    private val _posterPath = MutableStateFlow<DetailTmdbPosterPathState?>(null)
    val posterPath: StateFlow<DetailTmdbPosterPathState?> = _posterPath.asStateFlow()

    private var detailKey: List<Any?>? = null
    private var logoKey: List<Any?>? = null
    private var episodeMetaKey: List<Any?>? = null

    fun seasonHintFor(name: String?, flag: String?): Int? =
        TmdbApi.parseSeasonHint(name) ?: TmdbApi.parseSeasonHint(flag)

    fun ensureDetail(name: String?, altName: String?, year: Int) {
        if (name.isNullOrBlank()) {
            _detail.value = null
            detailKey = null
            return
        }
        val epoch = TmdbImages.configEpoch.value
        val key = listOf(name, altName, year, epoch)
        if (detailKey == key) return
        detailKey = key
        val cached = TmdbPoster.cachedDetail(name, year, altName)
        _detail.value = cached
        if (cached == null) {
            scope.launch {
                val resolved = TmdbPoster.resolveDetail(name, year, altName)
                if (detailKey == key) _detail.value = resolved
            }
        }
    }

    fun ensureLogo(title: String?, altTitle: String?, year: Int) {
        if (title.isNullOrBlank()) {
            _logoPath.value = null
            logoKey = null
            return
        }
        val epoch = TmdbImages.configEpoch.value
        val key = listOf(title, altTitle, year, epoch)
        if (logoKey == key) return
        logoKey = key
        val cached = TmdbPoster.cachedLogo(title, year, altTitle)
        _logoPath.value = cached
        if (cached == null) {
            scope.launch {
                val resolved = TmdbPoster.resolveLogo(title, year, altTitle)
                if (logoKey == key) _logoPath.value = resolved
            }
        }
    }

    fun ensureEpisodeMeta(
        name: String?,
        altName: String?,
        year: Int,
        episodeCount: Int,
        seasonHint: Int?,
        sourceOrder: List<Int>,
    ) {
        if (name.isNullOrBlank() || episodeCount <= 0) {
            _episodeMeta.value = null
            episodeMetaKey = null
            return
        }
        val epoch = TmdbImages.configEpoch.value
        val key = listOf(name, altName, year, episodeCount, seasonHint, sourceOrder, epoch)
        if (episodeMetaKey == key) return
        episodeMetaKey = key
        val cached = TmdbPoster.cachedEpisodeMeta(name, episodeCount, seasonHint, sourceOrder, altName)
        _episodeMeta.value = cached
        if (cached == null) {
            scope.launch {
                val resolved = TmdbPoster.resolveEpisodeMeta(
                    name, year, episodeCount, seasonHint, sourceOrder, altName,
                )
                if (episodeMetaKey == key) _episodeMeta.value = resolved
            }
        }
    }

    fun ensureHeroImages(title: String?, altTitle: String?, year: Int) {
        ensureImages(
            title, altTitle, year,
            target = _heroImages,
            cached = { name, y, alt -> TmdbPoster.cachedImages(name, y, alt) },
            resolve = { name, y, alt -> TmdbPoster.resolveImages(name, y, alt) },
        )
    }

    fun ensureHeroBackdrops(title: String?, altTitle: String?, year: Int) {
        ensureImages(
            title, altTitle, year,
            target = _heroBackdrops,
            cached = { name, y, alt -> TmdbPoster.cachedBackdrops(name, y, alt) },
            resolve = { name, y, alt -> TmdbPoster.resolveBackdrops(name, y, alt) },
        )
    }

    private fun ensureImages(
        title: String?,
        altTitle: String?,
        year: Int,
        target: MutableStateFlow<DetailTmdbImages?>,
        cached: (String, Int, String?) -> List<String>?,
        resolve: suspend (String, Int, String?) -> List<String>,
    ) {
        if (title.isNullOrBlank()) {
            target.value = null
            return
        }
        val key = listOf(title, altTitle, year, TmdbImages.configEpoch.value)
        if (target.value?.key == key) return
        val cachedPaths = cached(title, year, altTitle)
        target.value = DetailTmdbImages(key, cachedPaths)
        if (cachedPaths == null) {
            scope.launch {
                val resolved = resolve(title, year, altTitle)
                if (target.value?.key == key) target.value = DetailTmdbImages(key, resolved)
            }
        }
    }

    fun ensurePerson(id: Int) {
        if (id <= 0) {
            _person.value = null
            return
        }
        val epoch = TmdbImages.configEpoch.value
        val existing = _person.value
        if (existing?.id == id && existing.epoch == epoch) return
        val cached = TmdbPoster.cachedPerson(id)
        _person.value = DetailTmdbPersonState(id, epoch, cached, cached == null)
        if (cached == null) {
            scope.launch {
                val resolved = TmdbPoster.resolvePerson(id)
                val current = _person.value
                if (current?.id == id && current.epoch == epoch) {
                    _person.value = DetailTmdbPersonState(id, epoch, resolved, false)
                }
            }
        }
    }

    fun ensurePosterPath(title: String?, altTitle: String?, year: Int) {
        val key = listOf(title, altTitle, year, TmdbImages.configEpoch.value)
        if (title.isNullOrBlank() || !TmdbImages.isActive()) {
            _posterPath.value = DetailTmdbPosterPathState(key, "")
            return
        }
        if (_posterPath.value?.key == key) return
        val cached = TmdbPoster.cachedPoster(title, year, altTitle) ?: ""
        _posterPath.value = DetailTmdbPosterPathState(key, cached)
        if (cached.isEmpty()) {
            scope.launch {
                val resolved = TmdbPoster.resolvePoster(title, year, altTitle) ?: ""
                if (_posterPath.value?.key == key) {
                    _posterPath.value = DetailTmdbPosterPathState(key, resolved)
                }
            }
        }
    }



}
