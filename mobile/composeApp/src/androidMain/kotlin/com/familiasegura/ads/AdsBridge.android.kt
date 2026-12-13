package com.familiasegura.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.view.ViewGroup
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

object FamiliaUnityAdsManager {
    private const val TAG = "FamiliaLevelPlay"
    val APP_KEY: String = BuildConfig.UNITY_APP_KEY
    val AD_UNIT_BANNER: String = BuildConfig.UNITY_BANNER_UNIT_ID

    val isConfigured: Boolean
        get() = APP_KEY.isNotBlank() && AD_UNIT_BANNER.isNotBlank()

    @Volatile
    private var isInitialized = false

    @Volatile
    private var isInitializing = false

    fun init(context: Context) {
        if (!AppBuildConfig.ADS_ENABLED || !isConfigured) return
        if (isInitialized || isInitializing) return
        isInitializing = true

        val initRequest = LevelPlayInitRequest.Builder(APP_KEY).build()
        LevelPlay.init(
            context.applicationContext,
            initRequest,
            object : LevelPlayInitListener {
                override fun onInitSuccess(configuration: LevelPlayConfiguration) {
                    Log.d(TAG, "LevelPlay inicializado para Familia Segura")
                    isInitialized = true
                    isInitializing = false
                }

                override fun onInitFailed(error: LevelPlayInitError) {
                    Log.w(TAG, "Error inicializando LevelPlay: ${error.errorCode} | ${error.errorMessage}")
                    isInitialized = false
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
    if (!FamiliaUnityAdsManager.isConfigured || activity == null) {
        LaunchedEffect(Unit) { onBannerFailed() }
        return
    }

    AndroidView(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp),
        factory = {
            FamiliaUnityAdsManager.init(activity)
            LevelPlayBannerAdView(activity, FamiliaUnityAdsManager.AD_UNIT_BANNER).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                )
                setAdSize(LevelPlayAdSize.BANNER)
                setBannerListener(object : LevelPlayBannerAdViewListener {
                    override fun onAdLoaded(adInfo: LevelPlayAdInfo) {}

                    override fun onAdLoadFailed(error: LevelPlayAdError) {
                        Log.w("FamiliaLevelPlay", "Banner falló: ${error.getErrorCode()} | ${error.getErrorMessage()}")
                        onBannerFailed()
                    }

                    override fun onAdDisplayed(adInfo: LevelPlayAdInfo) {}
                    override fun onAdDisplayFailed(adInfo: LevelPlayAdInfo, error: LevelPlayAdError) {}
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
                    'key' : '0911397d317b072b7071544159b4d692',
                    'format' : 'iframe',
                    'height' : 50,
                    'width' : 320,
                    'params' : {}
                };
            </script>
            <script type="text/javascript" src="https://www.highrevenueformat.com/0911397d317b072b7071544159b4d692/invoke.js"></script>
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
                loadDataWithBaseURL("https://www.highrevenueformat.com", htmlContent, "text/html", "UTF-8", null)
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
