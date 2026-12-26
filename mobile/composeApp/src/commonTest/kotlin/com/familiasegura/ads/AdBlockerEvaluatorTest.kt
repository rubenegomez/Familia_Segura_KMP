package com.familiasegura.ads

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AdBlockerEvaluatorTest {

    @Test
    fun sinkholeIpv4AndIpv6Detected() {
        assertTrue(AdBlockerEvaluator.isSinkholeIp("0.0.0.0"))
        assertTrue(AdBlockerEvaluator.isSinkholeIp("127.0.0.1"))
        assertTrue(AdBlockerEvaluator.isSinkholeIp("::"))
        assertTrue(AdBlockerEvaluator.isSinkholeIp("::1"))
        assertTrue(AdBlockerEvaluator.isSinkholeIp("0:0:0:0:0:0:0:0"))
        assertTrue(AdBlockerEvaluator.isSinkholeIp("0:0:0:0:0:0:0:1"))
        assertTrue(AdBlockerEvaluator.evaluateProbe(listOf("0.0.0.0", "104.18.10.20"), null, true))
    }

    @Test
    fun ipv4MappedIpv6AndPublicIpsAreNotSinkholes() {
        assertFalse(AdBlockerEvaluator.isSinkholeIp("::ffff:104.18.10.20"))
        assertFalse(AdBlockerEvaluator.isSinkholeIp("104.18.10.20"))
        assertFalse(AdBlockerEvaluator.evaluateProbe(listOf("::ffff:104.18.10.20", "104.18.10.20"), null, true))
    }

    @Test
    fun adDnsFailureWithControlResolvedDetectsBlocker() {
        assertTrue(AdBlockerEvaluator.evaluateProbe(listOf(null, "104.18.10.20"), "150.136.1.2", true))
    }

    @Test
    fun adDnsFailureWithControlFailureIsNotFalsePositive() {
        assertFalse(AdBlockerEvaluator.evaluateProbe(listOf(null, null), null, true))
        assertFalse(AdBlockerEvaluator.evaluateProbe(listOf(null, null), "0.0.0.0", true))
    }

    @Test
    fun withoutValidatedInternetReturnsFalse() {
        assertFalse(AdBlockerEvaluator.evaluateProbe(listOf("0.0.0.0", null), "150.136.1.2", false))
    }
}
