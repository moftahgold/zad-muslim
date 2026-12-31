package com.zadalmuslim.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.zadalmuslim.app.BuildConfig
import com.zadalmuslim.app.R
import com.zadalmuslim.app.data.Muezzin
import com.zadalmuslim.app.data.PageFile
import com.zadalmuslim.app.data.Phone
import com.zadalmuslim.app.data.Recording
import com.zadalmuslim.app.zad
import java.io.IOException

/** What the page of a muezzin tells the screen around it. */
@Stable
internal class MuezzinPageState(val muezzin: Muezzin) {
    var isLoading by mutableStateOf(true)
    var isLost by mutableStateOf(false)

    /** The file whose button the user pressed. */
    var file by mutableStateOf<PageFile?>(null)
    var problem by mutableStateOf("")

    fun take(web: WebView, address: String) {
        if (file != null) return
        // On another page of the site it is the adhan of somebody else, and perhaps that of Fajr.
        if (!isAtHome(web)) {
            problem = "هذا الملف من صفحة أخرى. ارجع إلى صفحة ${muezzin.name}، ثم اضغط «${muezzin.button}»."
            return
        }
        problem = ""
        file = PageFile(address, muezzin.page, web.settings.userAgentString, CookieManager.getInstance()::getCookie)
    }

    /** The first page is where the address in the list led to, which can be a new one. */
    private fun isAtHome(web: WebView): Boolean {
        val way = web.copyBackForwardList()
        fun at(i: Int) = way.getItemAtIndex(i).url.substringBefore('#')
        return way.currentIndex <= 0 || at(way.currentIndex) == at(0)
    }
}

/**
 * The page of the muezzin on the site that has his adhan, as in a browser. The user presses the button of the
 * site, and what it gives goes into the app instead of the downloads. The app never presses it itself, as the
 * site gives its files to people for their own use only.
 */
@Composable
internal fun MuezzinPage(muezzin: Muezzin, onClose: () -> Unit, onOther: () -> Unit, onAdded: (Recording) -> Unit) {
    val context = LocalContext.current
    val state = remember(muezzin.id) { MuezzinPageState(muezzin) }
    // Null on the rare phone that has no browser inside.
    var round by remember(state) { mutableIntStateOf(0) }
    val web = remember(state, round) { webView(context, state) }
    if (web == null) {
        LaunchedEffect(Unit) { onOther() }
        return
    }
    var part by remember(state) { mutableFloatStateOf(0f) }
    LaunchedEffect(state.file) {
        val file = state.file ?: return@LaunchedEffect
        part = 0f
        try {
            onAdded(
                file.read({ context.assets.open("roots.pem") }, { part = it }) {
                    context.zad.recordings.add(it, muezzin.name, muezzin.fajr, muezzin.id)
                },
            )
        } catch (_: IOException) {
            state.problem = "لم يصل الأذان. حاول مرة أخرى، أو أضفه من المتصفح."
        }
        state.file = null
    }
    BackHandler { if (web.canGoBack() && !state.isLost) web.goBack() else onClose() }
    Column(Modifier.fillMaxSize().background(palette.ground).statusBarsPadding().navigationBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 6.dp),
            Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
        ) {
            RoundButton(R.drawable.ic_close, "أغلق", onClose, background = palette.card)
            Column(Modifier.weight(1f)) {
                Text(muezzin.name, size = 17.sp, weight = FontWeight.SemiBold, maxLines = 1)
                Text(muezzin.site, size = 13.sp, color = palette.muted, maxLines = 1)
            }
        }
        Column(Modifier.fillMaxWidth().background(palette.ground).background(palette.card).padding(horizontal = 18.dp, vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
            Text(
                when {
                    state.file != null -> "ينزل الأذان الآن، ثم يُضاف تلقائيًا."
                    state.problem.isNotEmpty() -> state.problem
                    else -> "مرّر الصفحة إلى أسفل واضغط «${muezzin.button}»، فيُضاف الأذان إلى التطبيق تلقائيًا."
                },
                Modifier.semantics { liveRegion = LiveRegionMode.Polite }, 15.sp, FontWeight.Medium,
                if (state.problem.isNotEmpty() && state.file == null) palette.amber else palette.ink,
            )
            if (state.file != null) ProgressLine(part)
        }
        Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
            key(web) { AndroidView({ web }, Modifier.fillMaxSize()) }
            if (state.isLoading || state.isLost) {
                // The page below is not to be pressed through it.
                Box(Modifier.fillMaxSize().background(palette.ground).pointerInput(Unit) {}, Alignment.Center) {
                    if (state.isLost) LostPage(state) { round++ } else Text("تُفتح صفحته الآن", size = 15.sp, color = palette.muted)
                }
            }
        }
        Line()
        SoftButton("أضفه من المتصفح أو من ملفاتك", onOther, Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), background = palette.card)
    }
    // What plays in the page stops with it.
    LifecycleResumeEffect(web) {
        web.onResume()
        onPauseOrDispose { web.onPause() }
    }
    DisposableEffect(web) {
        onDispose {
            web.clearCache(true)
            web.destroy()
            forget()
        }
    }
}

@Composable
private fun LostPage(state: MuezzinPageState, onAgain: () -> Unit) = Column(
    Modifier.widthIn(max = 340.dp).padding(horizontal = 24.dp).semantics { liveRegion = LiveRegionMode.Polite },
    Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
) {
    Text("تعذّر فتح الصفحة", size = 17.sp, weight = FontWeight.SemiBold, align = TextAlign.Center)
    Text("تأكد من اتصالك بالإنترنت. وإن كنت متصلًا فأضف الأذان من المتصفح.", size = 14.sp, color = palette.muted, align = TextAlign.Center)
    SoftButton("حاول مرة أخرى", {
        state.isLoading = true
        state.isLost = false
        onAgain()
    }, Modifier.padding(top = 6.dp), background = palette.tint)
}

/** The site is not to know the user the next time. */
private fun forget() {
    CookieManager.getInstance().removeAllCookies(null)
    WebStorage.getInstance().deleteAllData()
}

@SuppressLint("SetJavaScriptEnabled")
private fun webView(context: Context, state: MuezzinPageState): WebView? {
    val web = try {
        WebView(context)
    } catch (_: RuntimeException) {
        return null
    }
    web.settings.apply {
        // The site is made for browsers. It gets no way into the app, and no files.
        javaScriptEnabled = true
        domStorageEnabled = true
        allowFileAccess = false
        allowContentAccess = false
        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
    }
    web.webViewClient = MuezzinClient(state)
    web.setDownloadListener { address, _, _, _, _ -> state.take(web, address) }
    // Also here, as the phone can have ended the app before it came to that.
    forget()
    web.loadUrl(state.muezzin.page)
    return web
}

internal class MuezzinClient(private val state: MuezzinPageState) : WebViewClient() {
    private val host = Uri.parse(state.muezzin.page).host

    @RequiresApi(Build.VERSION_CODES.N)
    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
        request.isForMainFrame && goes(view, request.url)

    @Deprecated("Android 6 calls this one.")
    override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean = goes(view, Uri.parse(url))

    /** The file comes into the app, other pages of the site stay here, and all others belong into the browser. */
    private fun goes(view: WebView, to: Uri): Boolean {
        val isWeb = to.scheme == "https" || to.scheme == "http"
        return when {
            isWeb && PageFile.isSameSite(to.host, host) -> when {
                PageFile.isFile("$to") -> true.also { state.take(view, "$to") }
                // Android refuses connections that anybody on the way can read.
                to.scheme == "http" && !BuildConfig.DEBUG -> true.also { view.loadUrl("https" + "$to".drop(4)) }
                else -> false
            }
            isWeb -> true.also { Phone.openWeb(view.context, "$to") }
            else -> true
        }
    }

    // From here on it can be read, while some pictures may still be on the way.
    override fun onPageCommitVisible(view: WebView, url: String) {
        state.isLoading = false
    }

    override fun onPageFinished(view: WebView, url: String) {
        state.isLoading = false
    }

    override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
        handler.cancel()
        if (error.url == view.url || state.isLoading) state.isLost = true
    }

    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
        if (request.isForMainFrame) state.isLost = true
    }

    @RequiresApi(Build.VERSION_CODES.O)
    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        // The phone took the memory of the page back. Without this it would take the app too.
        state.isLost = true
        return true
    }
}
