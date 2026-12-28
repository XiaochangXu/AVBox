package com.github.avbox.osc.ui.page

import android.content.Context
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.avbox.osc.api.TmdbPoster
import com.github.avbox.osc.data.settings.SearchSettingsStore
import com.github.avbox.osc.data.settings.UiSettingsStore
import com.github.avbox.osc.util.AppContextHolder
import com.github.avbox.osc.io.FileUtils
import com.github.avbox.osc.ui.settings.SearchSettingsUi
import com.github.avbox.osc.ui.settings.UiSettingsActions
import com.github.avbox.osc.ui.settings.UiSettingsUi
import com.github.avbox.osc.ui.settings.toUi
import com.github.avbox.osc.ui.settings.uiSettingsActions
import com.github.avbox.osc.util.BrandAvatarFiles
import com.github.avbox.osc.util.VodImages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil

private const val CACHE_SIZE_REFRESH_MIN_INTERVAL_MS = 60_000L

private const val AvatarDecodeMaxSide = 1280

data class SettingsState(
    val cacheSizeText: String = "",
)

data class AvatarUi(
    val saved: ImageBitmap? = null,
    val draft: ImageBitmap? = null,
)

data class AvatarCrop(
    val left: Int,
    val top: Int,
    val size: Int,
)

class SettingsViewModel : ViewModel() {
    private var cacheSizeText: String = ""
    private var cacheSizeRefreshedAt = 0L

    private val _state = mutableStateOf(loadState())

    private val _avatar = mutableStateOf(AvatarUi())

    init {
        refresh()
        loadSavedAvatar()
    }

    val state: State<SettingsState> = _state

    val avatar: State<AvatarUi> = _avatar

    val searchSettings: StateFlow<SearchSettingsUi> = SearchSettingsStore.state
        .map { it.toUi() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, SearchSettingsStore.current.toUi())

    val uiSettings: StateFlow<UiSettingsUi> = UiSettingsStore.state
        .map { it.toUi() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, UiSettingsStore.current.toUi())

    val uiActions: UiSettingsActions = uiSettingsActions()

    fun setHistoryNumIndex(index: Int) = SearchSettingsStore.setHistoryNumIndex(index)

    fun loadAvatarDraft(uri: Uri) {
        val context = AppContextHolder.context() ?: return
        viewModelScope.launch {
            val image = withContext(Dispatchers.IO) { decodeAvatarDraft(context, uri) }
            if (image != null) _avatar.value = _avatar.value.copy(draft = image)
        }
    }

    fun discardAvatarDraft() {
        if (_avatar.value.draft != null) _avatar.value = _avatar.value.copy(draft = null)
    }

    fun saveAvatar(crop: AvatarCrop) {
        val context = AppContextHolder.context() ?: return
        val draft = _avatar.value.draft ?: return
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                if (!BrandAvatarFiles.store(context, draft.asAndroidBitmap(), crop.left, crop.top, crop.size)) {
                    return@withContext null
                }
                BrandAvatarFiles.load(context)?.asImageBitmap()
            }
            _avatar.value = AvatarUi(saved = saved ?: _avatar.value.saved, draft = null)
        }
    }

    fun resetAvatar() {
        val context = AppContextHolder.context() ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { BrandAvatarFiles.delete(context) }
            _avatar.value = AvatarUi()
        }
    }

    fun refresh() {
        _state.value = loadState()
        refreshCacheSize()
    }

    fun refreshState() {
        _state.value = loadState()
    }

    fun refreshCacheSize() {
        cacheSizeRefreshedAt = SystemClock.elapsedRealtime()
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) { cacheSizeText() }
            applyCacheSizeText(text)
        }
    }

    fun refreshCacheSizeIfStale() {
        if (SystemClock.elapsedRealtime() - cacheSizeRefreshedAt < CACHE_SIZE_REFRESH_MIN_INTERVAL_MS) return
        refreshCacheSize()
    }

    fun clearCache(onCleared: () -> Unit = {}) {
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) {
                VodImages.resetPicCache()
                VodImages.clearDiskCache()
                FileUtils.clearCache()
                TmdbPoster.clearCachedPosters()
                cacheSizeText()
            }
            applyCacheSizeText(text)
            onCleared()
        }
    }

    private fun cacheSizeText(): String =
        FileUtils.formatCacheSize(FileUtils.cacheSize())

    private fun applyCacheSizeText(text: String) {
        if (text != cacheSizeText) {
            cacheSizeText = text
            _state.value = _state.value.copy(cacheSizeText = text)
        }
    }

    private fun loadSavedAvatar() {
        val context = AppContextHolder.context() ?: return
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { BrandAvatarFiles.load(context)?.asImageBitmap() }
            if (saved != null) _avatar.value = _avatar.value.copy(saved = saved)
        }
    }

    private fun decodeAvatarDraft(context: Context, uri: Uri): ImageBitmap? = runCatching {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = false
            val maxSide = maxOf(info.size.width, info.size.height)
            if (maxSide > AvatarDecodeMaxSide) {
                decoder.setTargetSampleSize(ceil(maxSide / AvatarDecodeMaxSide.toFloat()).toInt())
            }
        }.asImageBitmap()
    }.getOrNull()

    private fun loadState(): SettingsState = SettingsState(
        cacheSizeText = cacheSizeText,
    )
}
