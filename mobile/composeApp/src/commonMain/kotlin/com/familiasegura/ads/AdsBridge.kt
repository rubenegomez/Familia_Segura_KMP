package com.familiasegura.ads

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.familiasegura.resources.Res
import com.familiasegura.resources.banner_arena_ad
import com.familiasegura.resources.banner_bondi_ad
import com.familiasegura.resources.banner_familiasegura_ad
import com.familiasegura.resources.banner_fondos_ad
import com.familiasegura.resources.banner_timetracker_ad
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

enum class AdBannerProvider {
    UNITY,
    ADSTERRA,
    HOUSE,
}

fun resolveEffectiveBannerProvider(
    scheduled: AdBannerProvider,
    unityConfigured: Boolean,
    unityFailed: Boolean,
    adsterraFailed: Boolean,
): AdBannerProvider {
    val unityAvailable = unityConfigured && !unityFailed
    val adsterraAvailable = !adsterraFailed
    return when (scheduled) {
        AdBannerProvider.UNITY -> when {
            unityAvailable -> AdBannerProvider.UNITY
            adsterraAvailable -> AdBannerProvider.ADSTERRA
            else -> AdBannerProvider.HOUSE
        }

        AdBannerProvider.ADSTERRA -> when {
            adsterraAvailable -> AdBannerProvider.ADSTERRA
            unityAvailable -> AdBannerProvider.UNITY
            else -> AdBannerProvider.HOUSE
        }

        AdBannerProvider.HOUSE -> AdBannerProvider.HOUSE
    }
}

object AdBlockerEvaluator {
    val AD_TEST_HOSTS = listOf(
        "auction.unityads.unity3d.com",
        "www.highrevenueformat.com",
    )
    const val CONTROL_HOST = "ellocodelpedal.duckdns.org"

    private val SINKHOLE_IPS = setOf(
        "0.0.0.0",
        "127.0.0.1",
        "::",
        "::1",
        "0:0:0:0:0:0:0:0",
        "0:0:0:0:0:0:0:1",
    )

    fun isSinkholeIp(ip: String?): Boolean {
        val normalized = ip?.trim()?.lowercase() ?: return false
        return normalized in SINKHOLE_IPS
    }

    fun evaluateProbe(
        adResolvedIps: List<String?>,
        controlResolvedIp: String?,
        hasValidatedInternet: Boolean,
    ): Boolean {
        if (!hasValidatedInternet) return false
        if (adResolvedIps.any { isSinkholeIp(it) }) return true
        val anyAdFailed = adResolvedIps.any { it == null }
        if (anyAdFailed) {
            return controlResolvedIp != null && !isSinkholeIp(controlResolvedIp)
        }
        return false
    }
}

expect fun initAdsPlatform()

expect suspend fun isAdBlockerActivePlatform(): Boolean

@Composable
expect fun UnifiedAdBanner(modifier: Modifier = Modifier)

private data class HouseBannerGraphic(
    val title: String,
    val resource: DrawableResource,
    val targetUrl: String,
)

private data class HouseAppPromo(
    val name: String,
    val title: String,
    val targetUrl: String,
    val badgeText: String,
    val gradientColors: List<Color>,
)

private val housePromos = listOf(
    HouseAppPromo(
        name = "Arena Prode 2026",
        title = "Prode y Fixture Mundial 2026",
        targetUrl = "https://ellocodelpedal.duckdns.org/arena.html",
        badgeText = "AP",
        gradientColors = listOf(Color(0xFF2E7D32), Color(0xFF1565C0)),
    ),
    HouseAppPromo(
        name = "Bondi Maps",
        title = "Horarios de colectivo y saldo SUBE",
        targetUrl = "https://ellocodelpedal.duckdns.org/bondi.html",
        badgeText = "BM",
        gradientColors = listOf(Color(0xFF00ACC1), Color(0xFF1565C0)),
    ),
    HouseAppPromo(
        name = "Los Fondos",
        title = "Wallpapers HD de Ciclismo",
        targetUrl = "https://ellocodelpedal.duckdns.org/fondos.html",
        badgeText = "LF",
        gradientColors = listOf(Color(0xFF8E24AA), Color(0xFF00ACC1)),
    ),
    HouseAppPromo(
        name = "Time-Tracker Pro",
        title = "Control de jornada y horas extra",
        targetUrl = "https://ellocodelpedal.duckdns.org/timetracker.html",
        badgeText = "TT",
        gradientColors = listOf(Color(0xFFE65100), Color(0xFFC2185B)),
    ),
    HouseAppPromo(
        name = "El Loco del Pedal",
        title = "Apps y comunidad oficial",
        targetUrl = "https://ellocodelpedal.duckdns.org/index.html",
        badgeText = "LP",
        gradientColors = listOf(Color(0xFF1565C0), Color(0xFF00838F)),
    ),
)

@Composable
fun HouseAdBanner(modifier: Modifier = Modifier) {
    val uriHandler = LocalUriHandler.current

    val graphicBanners = remember {
        listOf(
            HouseBannerGraphic(
                title = "Familia Segura",
                resource = Res.drawable.banner_familiasegura_ad,
                targetUrl = "https://ellocodelpedal.duckdns.org/familia-segura.html",
            ),
            HouseBannerGraphic(
                title = "Arena Prode y Torneos",
                resource = Res.drawable.banner_arena_ad,
                targetUrl = "https://ellocodelpedal.duckdns.org/arena.html",
            ),
            HouseBannerGraphic(
                title = "Bondi Horarios y SUBE",
                resource = Res.drawable.banner_bondi_ad,
                targetUrl = "https://ellocodelpedal.duckdns.org/bondi.html",
            ),
            HouseBannerGraphic(
                title = "Los Fondos del Loco",
                resource = Res.drawable.banner_fondos_ad,
                targetUrl = "https://ellocodelpedal.duckdns.org/fondos.html",
            ),
            HouseBannerGraphic(
                title = "Time-Tracker Pro",
                resource = Res.drawable.banner_timetracker_ad,
                targetUrl = "https://ellocodelpedal.duckdns.org/timetracker.html",
            ),
        )
    }

    var bannerIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            bannerIndex = (bannerIndex + 1) % (graphicBanners.size + housePromos.size)
        }
    }

    if (bannerIndex < graphicBanners.size) {
        val banner = graphicBanners[bannerIndex]
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .height(50.dp)
                .clickable {
                    runCatching { uriHandler.openUri(banner.targetUrl) }
                },
            shape = RoundedCornerShape(8.dp),
            color = Color(0xFF0A0F1D),
        ) {
            Image(
                painter = painterResource(banner.resource),
                contentDescription = banner.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.FillBounds,
            )
        }
    } else {
        val promo = housePromos[bannerIndex - graphicBanners.size]
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .height(50.dp)
                .clickable {
                    runCatching { uriHandler.openUri(promo.targetUrl) }
                },
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(promo.gradientColors)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = promo.badgeText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = promo.name,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(3.dp),
                            ) {
                                Text(
                                    text = "PROMO",
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp),
                                )
                            }
                        }
                        Text(
                            text = promo.title,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text(
                        text = "VER",
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}
