package com.eobsyyz.sheascealereo

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.eobsyyz.sheascealereo.security.BiometricHelper
import com.eobsyyz.sheascealereo.security.LocalCertHelper
import com.eobsyyz.sheascealereo.ui.MainScreen
import com.eobsyyz.sheascealereo.ui.SplashScreen
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    private val viewModel: AppViewModel by viewModels()

    private var pendingFileCallback: ValueCallback<Array<Uri>>? = null
    private var lockErrorText by mutableStateOf<String?>(null)
    private var connectivityManager: ConnectivityManager? = null

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            viewModel.onNetworkChanged()
        }

        override fun onLost(network: Network) {
            viewModel.onNetworkChanged()
        }
    }

    private val filePickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        pendingFileCallback?.onReceiveValue(uris.toTypedArray())
        pendingFileCallback = null
    }

    private val singleFilePickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        pendingFileCallback?.onReceiveValue(if (uri != null) arrayOf(uri) else emptyArray())
        pendingFileCallback = null
    }

    private val certInstallLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        viewModel.refreshCaStatus()
        Toast.makeText(this, "证书安装流程已结束，正在检查信任状态", Toast.LENGTH_SHORT).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        viewModel.attachActivity(this) { callback, params ->
            pendingFileCallback?.onReceiveValue(emptyArray())
            pendingFileCallback = callback
            val mimeTypes = params?.acceptTypes
                ?.filter { !it.isNullOrBlank() }
                ?.toTypedArray()
                ?.takeIf { it.isNotEmpty() }
                ?: arrayOf("*/*")
            val allowMultiple = params?.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE
            runCatching {
                if (allowMultiple) {
                    filePickerLauncher.launch(mimeTypes)
                } else {
                    singleFilePickerLauncher.launch(mimeTypes)
                }
                true
            }.getOrElse {
                pendingFileCallback?.onReceiveValue(emptyArray())
                pendingFileCallback = null
                false
            }
        }

        // Start local Go proxy core concurrently while 1s splash displays.
        viewModel.initializeCoreAndStart()

        registerNetworkWatcher()
        handleViewIntent(intent)

        lifecycleScope.launch {
            viewModel.settings.collect { s ->
                if (s.lockEnabled && s.privacyShield) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
        }

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    val active = viewModel.activeTab()
                    if (active != null && !active.isDirectory) {
                        viewModel.goBack()
                    } else {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                        isEnabled = true
                    }
                }
            },
        )

        setContent {
            val dark = isSystemInDarkTheme()
            val splashDone by viewModel.splashDone.collectAsState()

            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                if (!splashDone) {
                    SplashScreen(onFinished = { viewModel.markSplashDone() })
                } else {
                    MainScreen(
                        viewModel = viewModel,
                        canUseBiometric = BiometricHelper.canAuthenticate(this@MainActivity),
                        lockErrorText = lockErrorText,
                        onRequestUnlock = { triggerBiometricUnlock() },
                        onInstallCaCert = { launchCaInstall() },
                        onExportCaCert = { exportCaCert() },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleViewIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        viewModel.onAppForegrounded()
    }

    override fun onStop() {
        super.onStop()
        viewModel.onAppBackgrounded()
    }

    override fun onDestroy() {
        super.onDestroy()
        runCatching { connectivityManager?.unregisterNetworkCallback(networkCallback) }
    }

    private fun handleViewIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            val data = intent.dataString ?: return
            if (data.startsWith("http://") || data.startsWith("https://")) {
                viewModel.openUrl(data, newTab = false)
            }
        }
    }

    private fun registerNetworkWatcher() {
        runCatching {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            connectivityManager = cm
            cm.registerDefaultNetworkCallback(networkCallback)
        }
    }

    private fun triggerBiometricUnlock() {
        lockErrorText = null
        BiometricHelper.promptUnlock(
            activity = this,
            onSuccess = {
                lockErrorText = null
                viewModel.unlock()
            },
            onFailure = { msg ->
                lockErrorText = msg
            },
        )
    }

    private fun launchCaInstall() {
        val der = viewModel.caDerBytes.value
        if (der == null || der.isEmpty()) {
            Toast.makeText(this, "证书尚未生成，请稍候重试", Toast.LENGTH_SHORT).show()
            return
        }
        runCatching {
            certInstallLauncher.launch(LocalCertHelper.createInstallIntent(der))
        }.onFailure {
            Toast.makeText(this, "无法直接唤起系统安装器，请改为导出证书后手动安装", Toast.LENGTH_LONG).show()
        }
    }

    private fun exportCaCert() {
        val pem = viewModel.caPemText.value
        if (pem.isBlank()) {
            Toast.makeText(this, "证书尚未生成，请稍候重试", Toast.LENGTH_SHORT).show()
            return
        }
        LocalCertHelper.exportCaToDownloads(this, pem.toByteArray(Charsets.UTF_8))
            .onSuccess { path ->
                Toast.makeText(this, "已导出至：$path", Toast.LENGTH_LONG).show()
            }
            .onFailure {
                Toast.makeText(this, "导出失败：${it.message}", Toast.LENGTH_LONG).show()
            }
    }
}
