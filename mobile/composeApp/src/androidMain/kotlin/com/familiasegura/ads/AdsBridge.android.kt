package com.familiasegura.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetAddress
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.familiasegura.AppBuildConfig
import com.familiasegura.app.BuildConfig
import com.familiasegura.platform.AndroidPlatformHolder
import com.ironsource.mediationsdk.IronSource
import com.unity3d.mediation.LevelPlay
import com.unity3d.mediation.LevelPlayAdError
import com.unity3d.mediation.LevelPlayAdInfo
import com.unity3d.mediation.LevelPlayAdSize
import com.unity3d.mediation.LevelPlayConfiguration
import com.unity3d.mediation.LevelPlayInitError
import com.unity3d.mediation.LevelPlayInitListener
import com.unity3d.mediation.LevelPlayInitRequest
import com.unity3d.mediation.banner.LevelPlayBannerAdView
import com.unity3d.mediation.banner.LevelPlayBannerAdViewListener
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object FamiliaUnityAdsManager {
    private const val TAG = "FamiliaLevelPlay"
    val APP_KEY: String = BuildConfig.UNITY_APP_KEY
    val AD_UNIT_BANNER: String = BuildConfig.UNITY_BANNER_UNIT_ID

    val isConfigured: Boolean
        get() = APP_KEY.isNotBlank() && AD_UNIT_BANNER.isNotBlank()

    private val _initialized = MutableStateFlow(false)
    val initialized: StateFlow<Boolean> = _initialized.asStateFlow()

    private val _initFailed = MutableStateFlow(false)
    val initFailed: StateFlow<Boolean> = _initFailed.asStateFlow()

    @Volatile
    private var isInitializing = false

    fun init(context: Context) {
        if (!AppBuildConfig.ADS_ENABLED || !isConfigured) return
        if (_initialized.value) {
            isInitializing = false
            return
        }
        if (isInitializing) return
        isInitializing = true
        _initFailed.value = false

        if (context is Activity) {
            runCatching { IronSource.onResume(context) }
        }

        val initRequest = LevelPlayInitRequest.Builder(APP_KEY).build()
        LevelPlay.init(
            context,
            initRequest,
            object : LevelPlayInitListener {
                override fun onInitSuccess(configuration: LevelPlayConfiguration) {
                    Log.d(TAG, "LevelPlay inicializado (AppKey: $APP_KEY)")
                    _initialized.value = true
                    _initFailed.value = false
                    isInitializing = false
                }

                override fun onInitFailed(error: LevelPlayInitError) {
                    Log.w(TAG, "Error inicializando LevelPlay: ${error.errorCode} | ${error.errorMessage}")
                    _initialized.value = false
                    _initFailed.value = true
                    isInitializing = false
                }
            },
        )
    }

    fun onActivityResume(activity: Activity) {
        if (!AppBuildConfig.ADS_ENABLED || !isConfigured) return
        runCatching { IronSource.onResume(activity) }
    }

    fun onActivityPause(activity: Activity) {
        if (!AppBuildConfig.ADS_ENABLED || !isConfigured) return
        runCatching { IronSource.onPause(activity) }
    }
}

actual fun initAdsPlatform() {
    if (!AppBuildConfig.ADS_ENABLED) return
    FamiliaUnityAdsManager.init(AndroidPlatformHolder.appContext)
}

actual suspend fun isAdBlockerActivePlatform(): Boolean = withContext(Dispatchers.IO) {
    if (!AppBuildConfig.ADS_ENABLED) return@withContext false
    try {
        val ctx = AndroidPlatformHolder.appContext
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val network = cm?.activeNetwork ?: return@withContext false
        val caps = cm.getNetworkCapabilities(network) ?: return@withContext false
        val hasValidatedInternet =
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        if (!hasValidatedInternet) return@withContext false

        val resolvedIps = AdBlockerEvaluator.AD_TEST_HOSTS.map { host ->
            runCatching { InetAddress.getByName(host).hostAddress }.getOrNull()
        }
        val controlIp = if (resolvedIps.any { it == null }) {
            runCatching { InetAddress.getByName(AdBlockerEvaluator.CONTROL_HOST).hostAddress }.getOrNull()
        } else {
            null
        }
        AdBlockerEvaluator.evaluateProbe(
            adResolvedIps = resolvedIps,
            controlResolvedIp = controlIp,
            hasValidatedInternet = true,
        )
    } catch (_: Exception) {
        false
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun UnityBannerView(
    modifier: Modifier = Modifier,
    onBannerFailed: () -> Unit,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val isInitialized by FamiliaUnityAdsManager.initialized.collectAsState()
    val initFailed by FamiliaUnityAdsManager.initFailed.collectAsState()
    var bannerLoaded by remember { mutableStateOf(false) }

    if (!FamiliaUnityAdsManager.isConfigured || activity == null) {
        LaunchedEffect(Unit) { onBannerFailed() }
        return
    }

    if (!isInitialized) {
        LaunchedEffect(isInitialized, initFailed) {
            if (initFailed) {
                onBannerFailed()
                return@LaunchedEffect
            }
            FamiliaUnityAdsManager.init(activity)
            delay(5_000L)
            if (!FamiliaUnityAdsManager.initialized.value) {
                Log.w("FamiliaLevelPlay", "Timeout inicializando LevelPlay; aplicando fallback")
                onBannerFailed()
            }
        }
        HouseAdBanner(modifier = modifier.fillMaxWidth())
        return
    }

    LaunchedEffect(isInitialized) {
        delay(10_000L)
        if (!bannerLoaded) {
            Log.w("FamiliaLevelPlay", "Timeout esperando banner LevelPlay; aplicando fallback")
            onBannerFailed()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp),
    ) {
        if (!bannerLoaded) {
            HouseAdBanner(modifier = Modifier.fillMaxWidth())
        }
        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .alpha(if (bannerLoaded) 1f else 0f),
            factory = { _ ->
                LevelPlayBannerAdView(activity, FamiliaUnityAdsManager.AD_UNIT_BANNER).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    )
                    setAdSize(LevelPlayAdSize.BANNER)
                    setBannerListener(object : LevelPlayBannerAdViewListener {
                        override fun onAdLoaded(adInfo: LevelPlayAdInfo) {
                            Log.d("FamiliaLevelPlay", "Banner LevelPlay cargado: ${adInfo.getAdUnitId()}")
                            bannerLoaded = true
                        }

                        override fun onAdLoadFailed(error: LevelPlayAdError) {
                            Log.w(
                                "FamiliaLevelPlay",
                                "Banner falló: ${error.getErrorCode()} | ${error.getErrorMessage()}",
                            )
                            onBannerFailed()
                        }

                        override fun onAdDisplayed(adInfo: LevelPlayAdInfo) {}
                        override fun onAdDisplayFailed(adInfo: LevelPlayAdInfo, error: LevelPlayAdError) {
                            Log.w(
                                "FamiliaLevelPlay",
                                "Banner display falló: ${error.getErrorCode()} | ${error.getErrorMessage()}",
                            )
                            onBannerFailed()
                        }

                        override fun onAdClicked(adInfo: LevelPlayAdInfo) {}
                        override fun onAdLeftApplication(adInfo: LevelPlayAdInfo) {}
                        override fun onAdExpanded(adInfo: LevelPlayAdInfo) {}
                        override fun onAdCollapsed(adInfo: LevelPlayAdInfo) {}
                    })
                    loadAd()
                }
            },
            onRelease = { banner ->
                banner.destroy()
            },
        )
    }
}

private const val ADSTERRA_TAG = "FamiliaAdsterra"
private const val ADSTERRA_BANNER_KEY = "0911397d317b072b7071544159b4d692"
private const val ADSTERRA_BANNER_SCRIPT_URL = "https://www.highrevenueformat.com/0911397d317b072b7071544159b4d692/invoke.js"
private const val ADSTERRA_FALLBACK_SCRIPT_URL = "https://bauval.org/22/0911397d317b072b7071544159b4d692"
// Native Banner Adsterra (351dfd05658cf65a9fd4774a93dd459a, https://bauval.org/21/351dfd05658cf65a9fd4774a93dd459a)
// reservado para la web oficial o slots altos para evitar recorte en la franja inferior de 50.dp.

@Composable
private fun AdsterraBannerView(
    modifier: Modifier = Modifier,
    onBannerFailed: () -> Unit,
) {
    val htmlContent = remember {
        """
        <!DOCTYPE html>
        <html>
        <head>
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
            <style>
                body { margin: 0; padding: 0; background-color: transparent; display: flex; justify-content: center; align-items: center; overflow: hidden; }
            </style>
        </head>
        <body>
            <script type="text/javascript">
                atOptions = {
                    'key' : '$ADSTERRA_BANNER_KEY',
                    'format' : 'iframe',
                    'height' : 50,
                    'width' : 320,
                    'params' : {}
                };
                function loadFallbackAdsterra() {
                    var s = document.createElement('script');
                    s.src = '$ADSTERRA_FALLBACK_SCRIPT_URL';
                    s.setAttribute('data-cfasync', 'false');
                    document.body.appendChild(s);
                }
            </script>
            <script type="text/javascript" src="$ADSTERRA_BANNER_SCRIPT_URL" onerror="loadFallbackAdsterra()"></script>
        </body>
        </html>
        """.trimIndent()
    }

    var adFilled by remember { mutableStateOf(false) }
    var httpErrorOccurred by remember { mutableStateOf(false) }
    var primaryScriptFailed by remember { mutableStateOf(false) }
    var fallbackScriptFailed by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        val checkFillJs = "(function(){" +
            "var imgs=document.querySelectorAll('img');" +
            "for(var i=0;i<imgs.length;i++){if(imgs[i].complete&&imgs[i].naturalWidth>0&&imgs[i].offsetHeight>0)return '1';}" +
            "var links=document.querySelectorAll('a');" +
            "for(var i=0;i<links.length;i++){if(links[i].offsetHeight>0&&links[i].offsetWidth>0&&(links[i].innerText.trim().length>0||links[i].querySelector('img')))return '1';}" +
            "var iframes=document.querySelectorAll('iframe');" +
            "for(var i=0;i<iframes.length;i++){if(iframes[i].offsetHeight>0&&iframes[i].offsetWidth>0&&iframes[i].getAttribute('src'))return '1';}" +
            "return '0';})();"
        delay(3_000L)
        if (!httpErrorOccurred) {
            wv.evaluateJavascript(checkFillJs) { res ->
                if (!httpErrorOccurred && res?.contains("1") == true) {
                    adFilled = true
                    Log.d(ADSTERRA_TAG, "Banner Adsterra cargado")
                }
            }
        }
        delay(3_000L)
        if (!adFilled) {
            if (httpErrorOccurred) {
                onBannerFailed()
            } else {
                wv.evaluateJavascript(checkFillJs) { res ->
                    if (!httpErrorOccurred && res?.contains("1") == true) {
                        adFilled = true
                        Log.d(ADSTERRA_TAG, "Banner Adsterra cargado")
                    } else {
                        Log.w(ADSTERRA_TAG, "Banner Adsterra sin contenido visible tras 6s; aplicando fallback")
                        onBannerFailed()
                    }
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp),
    ) {
        if (!adFilled) {
            HouseAdBanner(modifier = Modifier.fillMaxWidth())
        }
        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .alpha(if (adFilled) 1f else 0f),
            factory = { ctx ->
                WebView(ctx).apply {
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    settings.mediaPlaybackRequiresUserGesture = true
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                    settings.setSupportMultipleWindows(false)
                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    webViewClient = object : WebViewClient() {
                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: WebResourceError?,
                        ) {
                            if (request?.isForMainFrame == true) {
                                Log.w(ADSTERRA_TAG, "Error main frame Adsterra: ${error?.description}")
                                onBannerFailed()
                            }
                        }

                        override fun onReceivedHttpError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            errorResponse: WebResourceResponse?,
                        ) {
                            val url = request?.url?.toString().orEmpty()
                            val code = errorResponse?.statusCode ?: 0
                            if (code >= 400 && (url.contains("bauval.org") || url.contains("highrevenueformat.com"))) {
                                Log.w(ADSTERRA_TAG, "HTTP $code en Adsterra ($url)")
                                if (url.contains("highrevenueformat.com")) {
                                    primaryScriptFailed = true
                                }
                                if (url.contains("bauval.org")) {
                                    fallbackScriptFailed = true
                                }
                                if ((primaryScriptFailed && fallbackScriptFailed) ||
                                    url.contains("bauval.org") ||
                                    request?.isForMainFrame == true
                                ) {
                                    httpErrorOccurred = true
                                    adFilled = false
                                    onBannerFailed()
                                }
                            }
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean {
                            if (request?.hasGesture() != true) return false
                            val url = request.url?.toString() ?: return false
                            if (!url.startsWith("https://") && !url.startsWith("http://")) return false
                            return runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                ctx.startActivity(intent)
                                true
                            }.getOrDefault(false)
                        }
                    }
                    webViewRef = this
                    loadDataWithBaseURL("https://www.highrevenueformat.com", htmlContent, "text/html", "UTF-8", null)
                }
            },
            onRelease = { webView ->
                if (webViewRef === webView) webViewRef = null
                webView.stopLoading()
                webView.destroy()
            },
        )
    }
}

@Composable
actual fun UnifiedAdBanner(modifier: Modifier) {
    if (!AppBuildConfig.ADS_ENABLED) return

    val unityConfigured = remember { FamiliaUnityAdsManager.isConfigured }
    var scheduledProvider by remember(unityConfigured) {
        mutableStateOf(if (unityConfigured) AdBannerProvider.UNITY else AdBannerProvider.ADSTERRA)
    }
    var unityFailed by remember { mutableStateOf(false) }
    var adsterraFailed by remember { mutableStateOf(false) }

    LaunchedEffect(unityConfigured) {
        while (true) {
            if (unityConfigured) {
                scheduledProvider = AdBannerProvider.UNITY
                unityFailed = false
                adsterraFailed = false
                delay(120_000L)
            }

            scheduledProvider = AdBannerProvider.ADSTERRA
            unityFailed = false
            adsterraFailed = false
            delay(120_000L)

            scheduledProvider = AdBannerProvider.HOUSE
            unityFailed = false
            adsterraFailed = false
            delay(60_000L)
        }
    }

    val effectiveProvider = resolveEffectiveBannerProvider(
        scheduled = scheduledProvider,
        unityConfigured = unityConfigured,
        unityFailed = unityFailed,
        adsterraFailed = adsterraFailed,
    )

    Box(modifier = modifier.fillMaxWidth()) {
        when (effectiveProvider) {
            AdBannerProvider.UNITY -> UnityBannerView(
                modifier = Modifier.fillMaxWidth(),
                onBannerFailed = { unityFailed = true },
            )

            AdBannerProvider.ADSTERRA -> AdsterraBannerView(
                modifier = Modifier.fillMaxWidth(),
                onBannerFailed = { adsterraFailed = true },
            )

            AdBannerProvider.HOUSE -> HouseAdBanner(modifier = Modifier.fillMaxWidth())
        }

        val dotCount = when (effectiveProvider) {
            AdBannerProvider.UNITY -> 1
            AdBannerProvider.ADSTERRA -> 2
            AdBannerProvider.HOUSE -> 3
        }
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 3.dp, end = 4.dp)
                .background(Color.Black.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                .padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            repeat(dotCount) {
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .background(Color.White.copy(alpha = 0.85f), CircleShape),
                )
            }
        }
    }
}
