package com.eobsyyz.sheascealereo.browser

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.http.SslError
import android.os.Environment
import android.os.Message
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.Toast
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import com.eobsyyz.sheascealereo.security.LocalCertHelper
import java.util.concurrent.Executors

class WebViewManager(
    private val context: Context,
    private val onTabUpdated: (tabId: String, url: String?, title: String?, loading: Boolean?, progress: Int?, canGoBack: Boolean, canGoForward: Boolean) -> Unit,
    private val onPageFinishedRecord: (title: String, url: String) -> Unit,
    private val onOpenPopupTab: (parentTabId: String) -> Pair<String, WebView>,
    private val onClosePopupTab: (tabId: String) -> Unit,
    private val onRequestFileChooser: (ValueCallback<Array<Uri>>, WebChromeClient.FileChooserParams?) -> Boolean,
    private val onOpenExternalHint: (String) -> Unit,
) {
    private val webViews = mutableMapOf<String, WebView>()
    private val proxyExecutor = Executors.newSingleThreadExecutor()

    private val mobileCleanUa: String by lazy {
        val raw = runCatching { WebSettings.getDefaultUserAgent(context) }
            .getOrDefault("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36")
        raw.replace("; wv", "").replace("Version/4.0 ", "")
    }

    private val desktopCleanUa: String =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private var thirdPartyCookiesEnabled: Boolean = true
    private var desktopModeEnabled: Boolean = false
    private var currentProxyAddr: String? = null

    fun applyProxy(addr: String, onDone: (Boolean, String?) -> Unit = { _, _ -> }) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            onDone(false, "当前系统 WebView 版本过旧，不支持 ProxyOverride，请更新 Android System WebView")
            return
        }
        val clean = addr.trim()
        if (clean.isEmpty()) {
            onDone(false, "代理地址为空")
            return
        }
        currentProxyAddr = clean
        val proxyConfig = ProxyConfig.Builder()
            .addProxyRule("http://$clean")
            .addBypassRule("localhost")
            .addBypassRule("127.0.0.1")
            .addBypassRule("<local>")
            .build()
        runCatching {
            ProxyController.getInstance().setProxyOverride(proxyConfig, proxyExecutor) {
                onDone(true, null)
            }
        }.onFailure {
            onDone(false, it.message ?: "设置代理失败")
        }
    }

    fun clearProxy(onDone: () -> Unit = {}) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            onDone()
            return
        }
        currentProxyAddr = null
        runCatching {
            ProxyController.getInstance().clearProxyOverride(proxyExecutor, onDone)
        }.onFailure {
            onDone()
        }
    }

    fun getCurrentProxyAddr(): String? = currentProxyAddr

    fun setThirdPartyCookies(enabled: Boolean) {
        thirdPartyCookiesEnabled = enabled
        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)
        webViews.values.forEach { wv ->
            cm.setAcceptThirdPartyCookies(wv, enabled)
        }
        flushCookies()
    }

    fun setDesktopMode(enabled: Boolean) {
        desktopModeEnabled = enabled
        val ua = if (enabled) desktopCleanUa else mobileCleanUa
        webViews.values.forEach { wv ->
            wv.settings.userAgentString = ua
            wv.settings.useWideViewPort = true
            wv.settings.loadWithOverviewMode = true
        }
    }

    fun flushCookies() {
        runCatching { CookieManager.getInstance().flush() }
    }

    fun clearAllCookiesAndCache(onComplete: () -> Unit = {}) {
        val cm = CookieManager.getInstance()
        cm.removeAllCookies {
            cm.flush()
            webViews.values.forEach { it.clearCache(true) }
            onComplete()
        }
    }

    fun getOrCreate(tabId: String, activityContext: Context = context): WebView {
        webViews[tabId]?.let { return it }
        val wv = createConfiguredWebView(tabId, activityContext)
        webViews[tabId] = wv
        return wv
    }

    fun get(tabId: String): WebView? = webViews[tabId]

    fun destroyTab(tabId: String) {
        webViews.remove(tabId)?.let { wv ->
            runCatching {
                wv.stopLoading()
                wv.loadUrl("about:blank")
                wv.clearHistory()
                wv.removeAllViews()
                wv.destroy()
            }
        }
    }

    fun destroyAll() {
        val ids = webViews.keys.toList()
        ids.forEach { destroyTab(it) }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createConfiguredWebView(tabId: String, activityContext: Context): WebView {
        val wv = WebView(activityContext)
        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)
        cm.setAcceptThirdPartyCookies(wv, thirdPartyCookiesEnabled)

        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(true)
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            allowFileAccess = false
            allowContentAccess = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            useWideViewPort = true
            loadWithOverviewMode = true
            cacheMode = WebSettings.LOAD_DEFAULT
            mediaPlaybackRequiresUserGesture = false
            userAgentString = if (desktopModeEnabled) desktopCleanUa else mobileCleanUa
        }

        wv.setDownloadListener(DownloadListener { url, userAgent, contentDisposition, mimetype, _ ->
            runCatching {
                val request = DownloadManager.Request(Uri.parse(url)).apply {
                    if (!mimetype.isNullOrBlank()) setMimeType(mimetype)
                    val cookies = CookieManager.getInstance().getCookie(url)
                    if (!cookies.isNullOrBlank()) addRequestHeader("cookie", cookies)
                    if (!userAgent.isNullOrBlank()) addRequestHeader("User-Agent", userAgent)
                    val fileName = URLUtil.guessFileName(url, contentDisposition, mimetype)
                    setTitle(fileName)
                    setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                }
                val dm = activityContext.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                dm.enqueue(request)
                Toast.makeText(activityContext, "已开始下载文件", Toast.LENGTH_SHORT).show()
            }.onFailure {
                onOpenExternalHint(url)
            }
        })

        wv.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val uri = request?.url ?: return false
                val scheme = uri.scheme?.lowercase() ?: return false
                if (scheme == "http" || scheme == "https" || scheme == "about" || scheme == "blob" || scheme == "data") {
                    return false
                }
                return handleExternalScheme(activityContext, uri)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                super.onPageStarted(view, url, favicon)
                onTabUpdated(
                    tabId,
                    url,
                    view?.title,
                    true,
                    10,
                    view?.canGoBack() ?: false,
                    view?.canGoForward() ?: false,
                )
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                flushCookies()
                val title = view?.title?.takeIf { it.isNotBlank() }
                onTabUpdated(
                    tabId,
                    url,
                    title,
                    false,
                    100,
                    view?.canGoBack() ?: false,
                    view?.canGoForward() ?: false,
                )
                if (!url.isNullOrBlank() && !url.startsWith("about:")) {
                    onPageFinishedRecord(title ?: url, url)
                }
            }

            override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                if (handler == null) return
                // Strict anchor-pinned check: only proceed if signed by our local Root CA.
                if (LocalCertHelper.isSignedByLocalCa(error?.certificate)) {
                    handler.proceed()
                } else {
                    handler.cancel()
                }
            }
        }

        wv.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                super.onProgressChanged(view, newProgress)
                onTabUpdated(
                    tabId,
                    view?.url,
                    view?.title?.takeIf { it.isNotBlank() },
                    newProgress < 100,
                    newProgress,
                    view?.canGoBack() ?: false,
                    view?.canGoForward() ?: false,
                )
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                super.onReceivedTitle(view, title)
                if (!title.isNullOrBlank()) {
                    onTabUpdated(
                        tabId,
                        view?.url,
                        title,
                        null,
                        null,
                        view?.canGoBack() ?: false,
                        view?.canGoForward() ?: false,
                    )
                }
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?,
            ): Boolean {
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                val (_, popupWv) = onOpenPopupTab(tabId)
                transport.webView = popupWv
                resultMsg.sendToTarget()
                return true
            }

            override fun onCloseWindow(window: WebView?) {
                super.onCloseWindow(window)
                onClosePopupTab(tabId)
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?,
            ): Boolean {
                if (filePathCallback == null) return false
                return onRequestFileChooser(filePathCallback, fileChooserParams)
            }

            override fun onJsAlert(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                runCatching {
                    AlertDialog.Builder(activityContext)
                        .setTitle("网页提示")
                        .setMessage(message ?: "")
                        .setPositiveButton("确定") { _, _ -> result?.confirm() }
                        .setOnCancelListener { result?.cancel() }
                        .show()
                }.onFailure { result?.cancel() }
                return true
            }

            override fun onJsConfirm(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                runCatching {
                    AlertDialog.Builder(activityContext)
                        .setTitle("请确认")
                        .setMessage(message ?: "")
                        .setPositiveButton("确定") { _, _ -> result?.confirm() }
                        .setNegativeButton("取消") { _, _ -> result?.cancel() }
                        .setOnCancelListener { result?.cancel() }
                        .show()
                }.onFailure { result?.cancel() }
                return true
            }

            override fun onJsPrompt(
                view: WebView?,
                url: String?,
                message: String?,
                defaultValue: String?,
                result: JsPromptResult?,
            ): Boolean {
                val input = EditText(activityContext).apply { setText(defaultValue ?: "") }
                runCatching {
                    AlertDialog.Builder(activityContext)
                        .setTitle(message ?: "输入")
                        .setView(input)
                        .setPositiveButton("确定") { _, _ -> result?.confirm(input.text.toString()) }
                        .setNegativeButton("取消") { _, _ -> result?.cancel() }
                        .setOnCancelListener { result?.cancel() }
                        .show()
                }.onFailure { result?.cancel() }
                return true
            }
        }

        return wv
    }

    private fun handleExternalScheme(activityContext: Context, uri: Uri): Boolean {
        return runCatching {
            val intent = if (uri.scheme.equals("intent", ignoreCase = true)) {
                Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME)
            } else {
                Intent(Intent.ACTION_VIEW, uri)
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            activityContext.startActivity(intent)
            true
        }.getOrElse {
            false
        }
    }
}
