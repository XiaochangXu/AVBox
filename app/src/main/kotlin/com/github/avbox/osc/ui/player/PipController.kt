package com.github.avbox.osc.ui.player

import android.app.Activity
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.pm.PackageManager
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.util.Rational
import android.view.View
import com.github.avbox.osc.R
import com.github.avbox.osc.data.settings.PlaybackSettingsStore
import com.github.avbox.osc.player.PlaybackController
import com.github.avbox.osc.player.PlaybackService
import com.github.avbox.osc.player.state.PipEligibility
import com.github.avbox.osc.player.state.aspectRatio
import com.github.avbox.osc.player.state.canEnter as canEnterPip
import com.github.avbox.osc.player.state.displaySize
import com.github.avbox.osc.util.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

class PipController(
    private val activity: Activity,
    private val containerProvider: () -> PlayContainer?,
) : View.OnLayoutChangeListener {

    var suppressPipOnce = false
        private set

    var isEntering = false
        private set

    val isInPip: Boolean
        get() = activity.isInPictureInPictureMode

    val supported: Boolean
        get() = activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    val isEnabled: Boolean
        get() = PlaybackSettingsStore.current.pictureInPicture

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var trackedContainer: PlayContainer? = null
    private var stateJob: Job? = null

    fun suppressOnce() {
        suppressPipOnce = true
    }

    fun clearSuppression() {
        suppressPipOnce = false
    }

    fun track(container: PlayContainer) {
        if (trackedContainer === container) return
        trackedContainer?.removeOnLayoutChangeListener(this)
        trackedContainer?.videoSizeChangedListener = null
        trackedContainer = container
        container.addOnLayoutChangeListener(this)
        container.videoSizeChangedListener = { _, _ -> updateParams() }
    }

    fun enterIfAllowed(): Boolean {
        if (suppressPipOnce) {
            suppressPipOnce = false
            return false
        }
        if (!canEnter()) return false
        return enter()
    }

    fun shouldSkipPause(): Boolean = isEnabled && (isEntering || isInPip)

    fun onStop(): Boolean {
        if (!isEntering || isInPip) return false
        isEntering = false
        return true
    }

    fun onModeChanged(inPip: Boolean) {
        isEntering = false
        if (inPip) {
            startStateRefresh()
            updateParams()
        } else {
            stopStateRefresh()
        }
    }

    fun release() {
        stopStateRefresh()
        scope.cancel()
        trackedContainer?.removeOnLayoutChangeListener(this)
        trackedContainer?.videoSizeChangedListener = null
        trackedContainer = null
        isEntering = false
        suppressPipOnce = false
    }

    override fun onLayoutChange(
        v: View?,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        oldLeft: Int,
        oldTop: Int,
        oldRight: Int,
        oldBottom: Int,
    ) {
        updateParams()
    }

    private fun canEnter(): Boolean {
        if (!PlaybackSettingsStore.current.pictureInPicture || !supported) return false
        val container = containerProvider() ?: return false
        val engine = PlaybackService.peek() ?: return false
        if (engine.isReleased() || engine.attachedPage() !== container) return false
        val controller = engine.controller()
        val urlAudioOnly = PlaybackController.looksLikeAudioUrl(controller.webPlayUrl())
        return canEnterPip(
            PipEligibility(
                switchEnabled = PlaybackSettingsStore.current.pictureInPicture,
                supported = supported,
                hasPage = true,
                isLiveMode = engine.isLiveMode(),
                isCastPrepareOnly = controller.isCastPrepareOnly(),
                isAudioOnlyContent = urlAudioOnly || controller.isAudioOnlyContent(),
                isConfirmedAudioOnly = controller.isConfirmedAudioOnly(),
                hasVideoTrack = container.hasVideoTrack(),
                playState = engine.player().playState,
            ),
        )
    }

    private fun enter(): Boolean {
        val container = containerProvider() ?: return false
        val rect = sourceRect(container) ?: return false
        val params = buildParams(rect, container)
        isEntering = try {
            activity.enterPictureInPictureMode(params)
        } catch (th: Throwable) {
            AppLog.e("PipController", th)
            false
        }
        if (!isEntering) AppLog.i("echo-pip enter failed")
        return isEntering
    }

    private fun startStateRefresh() {
        stopStateRefresh()
        val view = PlaybackService.peek()?.player() ?: return
        stateJob = scope.launch {
            view.playStateFlow.collect { updateParams() }
        }
    }

    private fun stopStateRefresh() {
        stateJob?.cancel()
        stateJob = null
    }

    private fun updateParams() {
        if (!isEntering && !isInPip) return
        if (!PlaybackSettingsStore.current.pictureInPicture) return
        val container = trackedContainer ?: return
        val rect = sourceRect(container) ?: return
        activity.setPictureInPictureParams(buildParams(rect, container))
    }

    private fun sourceRect(container: PlayContainer): Rect? {
        val rect = Rect()
        if (!container.getGlobalVisibleRect(rect)) return null
        if (rect.isEmpty) return null
        return rect
    }

    private fun buildParams(sourceRect: Rect, container: PlayContainer): PictureInPictureParams {
        val builder = PictureInPictureParams.Builder()
            .setSourceRectHint(sourceRect)
            .setSeamlessResizeEnabled(true)
        val actions = buildActions(container)
        if (actions.isNotEmpty()) builder.setActions(actions)
        val view = PlaybackService.peek()?.player()
        if (view != null) {
            val size = view.videoSize
            if (size.size >= 2) {
                val display = displaySize(size[0], size[1], view.videoRotationDegrees)
                val ratio = aspectRatio(display[0], display[1])
                builder.setAspectRatio(Rational(ratio[0], ratio[1]))
            }
        }
        return builder.build()
    }

    private fun buildActions(container: PlayContainer): List<RemoteAction> {
        val view = PlaybackService.peek()?.player() ?: return emptyList()
        val playing = view.isPlaying
        val actions = ArrayList<RemoteAction>(3)
        if (container.hasPreviousEpisode()) {
            actions.add(
                remoteAction(
                    iconRes = R.drawable.exo_icon_previous,
                    titleRes = R.string.exo_controls_previous_description,
                    action = PlaybackService.ACTION_PREVIOUS,
                ),
            )
        }
        actions.add(
            remoteAction(
                iconRes = if (playing) R.drawable.exo_icon_pause else R.drawable.exo_icon_play,
                titleRes = if (playing) {
                    R.string.exo_controls_pause_description
                } else {
                    R.string.exo_controls_play_description
                },
                action = if (playing) PlaybackService.ACTION_PAUSE else PlaybackService.ACTION_PLAY,
            ),
        )
        if (container.hasNextEpisode()) {
            actions.add(
                remoteAction(
                    iconRes = R.drawable.exo_icon_next,
                    titleRes = R.string.player_notification_next,
                    action = PlaybackService.ACTION_NEXT,
                ),
            )
        }
        return actions
    }

    private fun remoteAction(iconRes: Int, titleRes: Int, action: String): RemoteAction {
        val label = activity.getString(titleRes)
        return RemoteAction(
            Icon.createWithResource(activity, iconRes),
            label,
            label,
            PlaybackService.actionIntent(activity, action),
        )
    }
}
