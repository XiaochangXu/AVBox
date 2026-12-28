package com.github.avbox.osc.sourcedata

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope

import com.github.avbox.osc.bean.SourceSubtitle
import com.github.avbox.osc.bean.SubtitleData
import com.github.avbox.osc.subtitle.SubtitleSourceClient
import com.github.avbox.osc.util.AppLog

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class SubtitleViewModel : ViewModel() {

    fun interface SubtitleLoader {
        fun loadSubtitle(subtitle: SourceSubtitle)
    }

    val searchResult = SourceChannel<SubtitleData?>()

    fun searchResult(title: String?, page: Int) {
        viewModelScope.launch { searchResultFromAssrt(title, page) }
    }

    fun searchResultSubtitleUrls(subtitle: SourceSubtitle) {
        viewModelScope.launch {
            val result = SubtitleSourceClient.files(subtitle)
            setSearchListData(result.getOrNull(), true, result.isFailure)
        }
    }

    fun getSubtitleUrl(subtitle: SourceSubtitle, subtitleLoader: SubtitleLoader) {
        viewModelScope.launch { subtitleUrlFromAssrt(subtitle, subtitleLoader, null) }
    }

    fun pickEpisodeSubtitle(releaseUrl: String?, episodeName: String?, fileNameHint: String?,
                            onPicked: SubtitleLoader?, onFailed: Runnable?) {
        if (releaseUrl.isNullOrEmpty() || onPicked == null) {
            if (onFailed != null) onFailed.run()
            return
        }
        viewModelScope.launch {
            val release = SourceSubtitle()
            release.url = releaseUrl
            val files = SubtitleSourceClient.files(release).getOrNull()
            if (files == null || files.isEmpty()) {
                if (onFailed != null) onFailed.run()
                return@launch
            }
            val names = ArrayList<String>()
            for (item in files) names.add(item.name ?: "")
            val index = SubtitleFilePicker.pick(names, episodeName, fileNameHint)
            if (index < 0) {
                if (onFailed != null) onFailed.run()
                return@launch
            }
            subtitleUrlFromAssrt(files[index], onPicked, onFailed)
        }
    }

    private fun setSearchListData(data: List<SourceSubtitle>?, isNew: Boolean, isZip: Boolean) {
        try {
            val subtitleData = SubtitleData()
            subtitleData.subtitleList = data
            subtitleData.isNew = isNew
            subtitleData.isZip = isZip
            searchResult.postValue(subtitleData)
        } catch (e: Throwable) {
            AppLog.e("SubtitleViewModel", e)
            searchResult.postValue(null)
        }
    }

    private var pagesTotal = -1

    private suspend fun searchResultFromAssrt(title: String?, page: Int) {
        try {
            if (pagesTotal > 0 && page > pagesTotal) {
                setSearchListData(ArrayList(), page <= 1, true)
                return
            }
            if (page == 1) pagesTotal = -1
            val result = SubtitleSourceClient.search(title, page)
            if (result == null) {
                setSearchListData(null, page <= 1, true)
                return
            }
            setSearchListData(result.items, page <= 1, true)
            if (result.pagesTotal > 0) pagesTotal = result.pagesTotal
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.e("SubtitleViewModel", e)
            setSearchListData(null, page <= 1, true)
        }
    }

    private suspend fun subtitleUrlFromAssrt(subtitle: SourceSubtitle, subtitleLoader: SubtitleLoader, onFailed: Runnable?) {
        val location = SubtitleSourceClient.resolveDownloadUrl(subtitle)
        if (location.isNullOrEmpty()) {
            if (onFailed != null) onFailed.run()
            return
        }
        subtitle.url = location
        subtitleLoader.loadSubtitle(subtitle)
    }
}
