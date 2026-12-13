package com.familiasegura.ads

import kotlin.test.Test
import kotlin.test.assertEquals

class AdProviderRotationTest {
    @Test
    fun unityConfiguredAndHealthyUsesUnityFirst() {
        val provider = resolveEffectiveBannerProvider(
            scheduled = AdBannerProvider.UNITY,
            unityConfigured = true,
            unityFailed = false,
            adsterraFailed = false,
        )
        assertEquals(AdBannerProvider.UNITY, provider)
    }

    @Test
    fun unityNotConfiguredFallsBackToAdsterra() {
        val provider = resolveEffectiveBannerProvider(
            scheduled = AdBannerProvider.UNITY,
            unityConfigured = false,
            unityFailed = false,
            adsterraFailed = false,
        )
        assertEquals(AdBannerProvider.ADSTERRA, provider)
    }

    @Test
    fun unityFailedFallsBackToAdsterra() {
        val provider = resolveEffectiveBannerProvider(
            scheduled = AdBannerProvider.UNITY,
            unityConfigured = true,
            unityFailed = true,
            adsterraFailed = false,
        )
        assertEquals(AdBannerProvider.ADSTERRA, provider)
    }

    @Test
    fun bothUnityAndAdsterraUnavailableFallsBackToHouse() {
        val fromUnity = resolveEffectiveBannerProvider(
            scheduled = AdBannerProvider.UNITY,
            unityConfigured = true,
            unityFailed = true,
            adsterraFailed = true,
        )
        val fromAdsterra = resolveEffectiveBannerProvider(
            scheduled = AdBannerProvider.ADSTERRA,
            unityConfigured = false,
            unityFailed = false,
            adsterraFailed = true,
        )
        assertEquals(AdBannerProvider.HOUSE, fromUnity)
        assertEquals(AdBannerProvider.HOUSE, fromAdsterra)
    }

    @Test
    fun scheduledHouseAlwaysUsesHouse() {
        val provider = resolveEffectiveBannerProvider(
            scheduled = AdBannerProvider.HOUSE,
            unityConfigured = true,
            unityFailed = false,
            adsterraFailed = false,
        )
        assertEquals(AdBannerProvider.HOUSE, provider)
    }
}
