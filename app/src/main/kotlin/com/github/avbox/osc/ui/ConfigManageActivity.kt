package com.github.avbox.osc.ui

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.ViewModelProvider
import com.github.avbox.osc.ui.platform.PlatformToast
import com.github.avbox.osc.R
import com.github.avbox.osc.ui.base.BaseActivity
import com.github.avbox.osc.io.cancelLocalConfig
import com.github.avbox.osc.io.handleLocalConfigResult
import com.github.avbox.osc.io.handleLocalSourceTreeResult
import com.github.avbox.osc.io.importLocalSource
import com.github.avbox.osc.io.startLocalConfig
import com.github.avbox.osc.boot.AppBootstrap
import com.github.avbox.osc.ui.page.ConfigManageScreenHost
import com.github.avbox.osc.ui.page.ConfigManageViewModel
import com.github.avbox.osc.ui.page.ConfigMode
import com.github.avbox.osc.ui.settings.AppThemeHost
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.PermissionHelper
import com.itos.coui.overlay.CouiOverlayHost

class ConfigManageActivity : BaseActivity() {

    companion object {
        private const val EXTRA_MODE = "config_mode"

        fun start(context: Context, mode: ConfigMode = ConfigMode.Vod) {
            context.startActivity(
                Intent(context, ConfigManageActivity::class.java)
                    .putExtra(EXTRA_MODE, mode.name),
            )
        }

        private fun modeFrom(intent: Intent?): ConfigMode {
            val key = intent?.getStringExtra(EXTRA_MODE) ?: return ConfigMode.Vod
            return ConfigMode.entries.firstOrNull { it.name == key } ?: ConfigMode.Vod
        }
    }

    private val modeState = mutableStateOf(ConfigMode.Vod)

    private val configVm by lazy {
        ViewModelProvider(this, ConfigManageViewModel.defaultFactory())[ConfigManageViewModel::class.java]
    }

    private val localConfigLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                handleLocalConfigResult(this, uri) { needTree -> if (needTree) settleUnreachableSource(uri) }
            } else {
                cancelLocalConfig()
            }
        }

    private val sourceTreeLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            handleLocalSourceTreeResult(this, uri)
        }

    fun launchLocalConfig(onResult: (name: String, api: String) -> Unit) {
        startLocalConfig(localConfigLauncher) { name, api -> onResult(name, api) }
    }

    private fun launchSourceTree() {
        sourceTreeLauncher.launch(null)
    }

    private fun settleUnreachableSource(uri: Uri) {
        if (PermissionHelper.isStorageGranted(this)) {
            launchSourceTree()
            return
        }
        PermissionHelper.requestStorage(this) { granted, _ ->
            if (granted.isNullOrEmpty()) {
                launchSourceTree()
            } else {
                handleLocalConfigResult(this, uri) { needTree -> if (needTree) launchSourceTree() }
            }
        }
    }

    override fun shouldRefreshAutoSize(): Boolean = true

    override fun hideSysBar() {
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        modeState.value = modeFrom(intent)
        super.onCreate(savedInstanceState)
        AppBootstrap.start()
        if (savedInstanceState == null) handleViewIntent(intent)
    }

    override fun init() {
        enableTransparentEdgeToEdge()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                leavePage()
            }
        })
        findViewById<ComposeView>(R.id.compose_view).setContent {
            AppThemeHost {
                CouiOverlayHost {
                    ConfigManageScreenHost(
                        mode = modeState.value,
                        onNavigateBack = { leavePage() },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        modeState.value = modeFrom(intent)
        handleViewIntent(intent)
    }

    private fun handleViewIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val uri = intent.data ?: return
        modeState.value = ConfigMode.Vod
        importLocalSource(
            this,
            uri,
            onImported = { name, api ->
                if (configVm.addLocalSource(name, api)) {
                    PlatformToast.show(this.getString(R.string.toast_local_source_already_imported))
                } else {
                    PlatformToast.show(getString(R.string.toast_local_source_imported, name))
                }
            },
            onFailed = { unsupported ->
                val tip = if (unsupported) {
                    R.string.toast_local_source_unsupported
                } else {
                    R.string.toast_local_config_read_failed
                }
                PlatformToast.show(getString(tip))
            },
        )
    }

    private fun inForeignTask(): Boolean {
        val tasks = try {
            (getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.appTasks
        } catch (th: Throwable) {
            AppLog.e("ConfigManageActivity", th)
            null
        } ?: return false
        return tasks.none { it.taskInfo?.taskId == taskId }
    }

    private fun leavePage() {
        if (inForeignTask()) {
            startActivity(
                Intent(this, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP,
                ),
            )
        }
        finish()
    }
}
