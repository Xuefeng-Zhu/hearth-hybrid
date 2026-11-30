package com.frankzhu.hearthhybrid.assistant

import com.frankzhu.hearthhybrid.core.ActualSide
import com.frankzhu.hearthhybrid.core.ClassifierResult
import com.frankzhu.hearthhybrid.core.Complexity
import com.frankzhu.hearthhybrid.core.RanOn
import com.frankzhu.hearthhybrid.core.RouteDecision
import com.frankzhu.hearthhybrid.core.RouteKind
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantResultPrivacyTest {
    private val cloud = AssistantResult(
        text = "Public reply",
        routeDecision = RouteDecision(RouteKind.CLOUD, "Cloud", "default_cloud", "Complex request"),
        ranOn = RanOn.CLOUD,
        actualSide = ActualSide.CLOUD,
        badge = "Cloud",
        latencyMs = 1,
        classifier = ClassifierResult(false, Complexity.HIGH, false),
        usedFallbackClassifier = false,
        cloudVerified = true,
    )

    @Test
    fun onlyConfirmedPublicCloudTurnsMaySync() {
        val hybrid = cloud.copy(routeDecision = cloud.routeDecision.copy(route = RouteKind.HYBRID))
        assertTrue(cloud.canSyncThreadTurn())
        assertTrue(hybrid.canSyncThreadTurn())
        assertFalse(cloud.copy(cloudVerified = false).canSyncThreadTurn())
        assertFalse(hybrid.copy(ranOn = RanOn.DEVICE, actualSide = ActualSide.ON_DEVICE).canSyncThreadTurn())
        assertFalse(cloud.copy(classifier = cloud.classifier.copy(sensitive = true)).canSyncThreadTurn())
        assertFalse(cloud.copy(actualSide = ActualSide.OFFLINE_FALLBACK).canSyncThreadTurn())
        assertFalse(cloud.copy(actualSide = ActualSide.REDACTED_CLOUD).canSyncThreadTurn())
        assertFalse(cloud.copy(
            routeDecision = cloud.routeDecision.copy(route = RouteKind.REDACT_THEN_CLOUD),
        ).canSyncThreadTurn())
        assertFalse(cloud.copy(
            routeDecision = cloud.routeDecision.copy(route = RouteKind.LOCAL, ruleId = "user_keep_on_device"),
        ).canSyncThreadTurn())
    }
}
