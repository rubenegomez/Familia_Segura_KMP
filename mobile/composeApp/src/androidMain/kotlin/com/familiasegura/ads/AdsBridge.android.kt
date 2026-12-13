package com.familiasegura.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.familiasegura.AppBuildConfig
import com.familiasegura.app.BuildConfig
import com.familiasegura.platform.AndroidPlatformHolder
import com.unity3d.ads.IUnityAdsInitializationListener
import com.unity3d.ads.UnityAds
import com.unity3d.services.banners.BannerErrorInfo
import com.unity3d.services.banners.BannerView
import com.unity3d.services.banners.UnityBannerSize
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object FamiliaUnityAdsManager {
    private const val TAG = "FamiliaUnityAds"
    val GAME_ID: String = BuildConfig.UNITY_GAME_ID
    val BANNER_PLACEMENT_ID: String = BuildConfig.UNITY_BANNER_PLACEMENT

    val isConfigured: Boolean
        get() = GAME_ID.isNotBlank() && BANNER_PLACEMENT_ID.isNotBlank()

    private val _initialized = MutableStateFlow(false)
    val initialized: StateFlow<Boolean> = _initialized.asStateFlow()

    private val _initFailed = MutableStateFlow(false)
    val initFailed: StateFlow<Boolean> = _initFailed.asStateFlow()

    @Volatile
    private var isInitializing = false

    fun init(context: Context) {
        if (!AppBuildConfig.ADS_ENABLED || !isConfigured) return
        if (UnityAds.isInitialized) {
            _initialized.value = true
            _initFailed.value = false
            isInitializing = false
            return
        }
        if (isInitializing) return
        isInitializing = true
        _initFailed.value = false

        UnityAds.initialize(
            context.applicationContext,
            GAME_ID,
            false,
            object : IUnityAdsInitializationListener {
                override fun onInitializationComplete() {
                    Log.d(TAG, "Unity Ads inicializado (GameID: $GAME_ID)")
                    _initialized.value = true
                    _initFailed.value = false
                    isInitializing = false
                }

                override fun onInitializationFailed(
                    error: UnityAds.UnityAdsInitializationError?,
                    message: String?,
                ) {
                    Log.w(TAG, "Error inicializando Unity Ads: $error | $message")
                    _initialized.value = false
                    _initFailed.value = true
                    isInitializing = false
                }
            },
        )
    }
}

actual fun initAdsPlatform() {
    if (!AppBuildConfig.ADS_ENABLED) return
    FamiliaUnityAdsManager.init(AndroidPlatformHolder.appContext)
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
            delay(4_000L)
            if (!FamiliaUnityAdsManager.initialized.value) {
                onBannerFailed()
            }
        }
        return
    }

    AndroidView(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp),
        factory = { _ ->
            BannerView(
                activity,
                FamiliaUnityAdsManager.BANNER_PLACEMENT_ID,
                UnityBannerSize(320, 50),
            ).apply {
                listener = object : BannerView.Listener() {
                    override fun onBannerLoaded(bannerAdView: BannerView?) {
                        Log.d("FamiliaUnityAds", "Banner Unity cargado")
                    }

                    override fun onBannerFailedToLoad(
                        bannerAdView: BannerView?,
                        errorInfo: BannerErrorInfo?,
                    ) {
                        Log.w(
                            "FamiliaUnityAds",
                            "Banner falló: ${errorInfo?.errorCode} | ${errorInfo?.errorMessage}",
                        )
                        onBannerFailed()
                    }
                }
                load()
            }
        },
        onRelease = { bannerView ->
            bannerView.destroy()
        },
    )
}

private const val ADSTERRA_BANNER_KEY = "0911397d317b072b7071544159b4d692"
private const val ADSTERRA_BANNER_SCRIPT_URL = "https://bauval.org/22/0911397d317b072b7071544159b4d692"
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
                html, body { margin: 0; padding: 0; width: 100%; height: 100%; background-color: transparent; display: flex; justify-content: center; align-items: center; overflow: hidden; }
            </style>
        </head>
        <body>
            <script>
                atOptions = {
                    'key' : '$ADSTERRA_BANNER_KEY',
                    'format' : 'iframe',
                    'height' : 50,
                    'width' : 320,
                    'params' : {}
                };
            </script>
            <script data-cfasync="false" src="$ADSTERRA_BANNER_SCRIPT_URL"></script>
        </body>
        </html>
        """.trimIndent()
    }

    AndroidView(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp),
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                settings.mediaPlaybackRequiresUserGesture = true
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                webViewClient = object : WebViewClient() {
                    override fun onReceivedError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        error: WebResourceError?,
                    ) {
                        if (request?.isForMainFrame == true) {
                            onBannerFailed()
                        }
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): Boolean {
                        val url = request?.url?.toString() ?: return false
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
                loadDataWithBaseURL("https://ellocodelpedal.duckdns.org/", htmlContent, "text/html", "UTF-8", null)
            }
        },
        onRelease = { webView ->
            webView.stopLoading()
            webView.destroy()
        },
    )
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
