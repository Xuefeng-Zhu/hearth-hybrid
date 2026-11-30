package com.frankzhu.hearthhybrid.core

/**
 * Pure-Kotlin smart-routing engine mirroring `shared/routing-policy.json`,
 * `shared/reference_router.py`, and `web/src/router.js`.
 *
 * Zero Android or Firebase dependencies so JVM unit tests can validate every
 * vector in `shared/router-test-vectors.json` directly.
 */
enum class Complexity(val wireValue: String) {
    LOW("low"),
    HIGH("high");

    companion object {
        fun fromWire(value: String): Complexity = when (value.lowercase()) {
            "low" -> LOW
            "high" -> HIGH
            else -> throw IllegalArgumentException("Unknown complexity: $value")
        }
    }
}

enum class RouteKind(
    val wireValue: String,
    val inferenceMode: String,
    val defaultBadge: String,
) {
    LOCAL("local", "ONLY_ON_DEVICE", "On device"),
    HYBRID("hybrid", "PREFER_ON_DEVICE", "On device"),
    CLOUD("cloud", "PREFER_IN_CLOUD", "Cloud"),
    REDACT_THEN_CLOUD("redact_then_cloud", "LOCAL_REDACT_THEN_CLOUD", "Redacted → Cloud");

    companion object {
        fun fromWire(value: String): RouteKind = when (value) {
            "local" -> LOCAL
            "hybrid" -> HYBRID
            "cloud" -> CLOUD
            "redact_then_cloud" -> REDACT_THEN_CLOUD
            else -> throw IllegalArgumentException("Unknown route: $value")
        }
    }
}

enum class ActualSide(val wireValue: String) {
    ON_DEVICE("on_device"),
    CLOUD("cloud"),
    REDACTED_CLOUD("redacted_cloud"),
    OFFLINE_FALLBACK("offline_fallback"),
}

enum class RanOn {
    DEVICE,
    CLOUD,
}

data class ClassifierResult(
    val sensitive: Boolean,
    val complexity: Complexity,
    val needsWorldKnowledge: Boolean,
)

data class RouteRequest(
    val online: Boolean,
    val keepOnDevice: Boolean,
    val classifier: ClassifierResult,
    val onDeviceAvailable: Boolean = true,
)

data class RouteRule(
    val id: String,
    val description: String,
    val conditions: Map<String, Any>,
    val route: RouteKind,
    val badge: String,
    val reason: String,
)

data class RoutingPolicy(
    val version: String,
    val rules: List<RouteRule>,
)

data class RouteDecision(
    val route: RouteKind,
    val badge: String,
    val ruleId: String,
    val reason: String,
)

object Router {
    const val BADGE_ON_DEVICE = "On device"
    const val BADGE_CLOUD = "Cloud"
    const val BADGE_REDACTED_CLOUD = "Redacted → Cloud"
    const val BADGE_OFFLINE_FALLBACK = "Offline fallback"

    val DEFAULT_POLICY = RoutingPolicy(
        version = "1.0.0",
        rules = listOf(
            RouteRule(
                id = "user_keep_on_device",
                description = "User toggled 'Keep on device' override; always stay on device.",
                conditions = mapOf("keepOnDevice" to true),
                route = RouteKind.LOCAL,
                badge = BADGE_ON_DEVICE,
                reason = "You selected Keep on device.",
            ),
            RouteRule(
                id = "offline_fallback",
                description = "Device is offline; run locally without network.",
                conditions = mapOf("online" to false),
                route = RouteKind.LOCAL,
                badge = BADGE_OFFLINE_FALLBACK,
                reason = "Device is offline; running on device.",
            ),
            RouteRule(
                id = "ondevice_unavailable_sensitive",
                description = "No on-device model on this device; private request is redacted on device (regex) before falling back to cloud.",
                conditions = mapOf(
                    "onDeviceAvailable" to false,
                    "classifier.sensitive" to true,
                ),
                route = RouteKind.REDACT_THEN_CLOUD,
                badge = BADGE_REDACTED_CLOUD,
                reason = "No on-device model here; private details redacted before cloud.",
            ),
            RouteRule(
                id = "ondevice_unavailable_cloud",
                description = "No on-device model on this device; fall back to cloud by default.",
                conditions = mapOf("onDeviceAvailable" to false),
                route = RouteKind.CLOUD,
                badge = BADGE_CLOUD,
                reason = "No on-device model on this device; using cloud.",
            ),
            RouteRule(
                id = "sensitive_low_local",
                description = "Private or sensitive request with low complexity stays strictly on device.",
                conditions = mapOf(
                    "classifier.sensitive" to true,
                    "classifier.complexity" to "low",
                ),
                route = RouteKind.LOCAL,
                badge = BADGE_ON_DEVICE,
                reason = "Contains private details and can be handled on device.",
            ),
            RouteRule(
                id = "sensitive_high_redact_cloud",
                description = "Private or sensitive request with high complexity is redacted on device before calling cloud, then placeholders are restored locally.",
                conditions = mapOf(
                    "classifier.sensitive" to true,
                    "classifier.complexity" to "high",
                ),
                route = RouteKind.REDACT_THEN_CLOUD,
                badge = BADGE_REDACTED_CLOUD,
                reason = "Complex private request: redacted on device before cloud inference.",
            ),
            RouteRule(
                id = "low_complexity_hybrid",
                description = "Non-sensitive, low-complexity request that does not need fresh world knowledge prefers on-device via hybrid mode.",
                conditions = mapOf(
                    "classifier.complexity" to "low",
                    "classifier.needs_world_knowledge" to false,
                ),
                route = RouteKind.HYBRID,
                badge = BADGE_ON_DEVICE,
                reason = "Simple non-private request; prefers on-device model.",
            ),
            RouteRule(
                id = "default_cloud",
                description = "All other non-sensitive requests (high complexity or needing world knowledge) run in cloud.",
                conditions = emptyMap(),
                route = RouteKind.CLOUD,
                badge = BADGE_CLOUD,
                reason = "Complex or world-knowledge request; running in cloud.",
            ),
        ),
    )

    /**
     * Evaluate a routing request against [policy] (first match wins).
     * Mirrors `shared/reference_router.py:route_request` and `web/src/router.js:routeRequest`.
     */
    fun route(
        request: RouteRequest,
        policy: RoutingPolicy = DEFAULT_POLICY,
    ): RouteDecision {
        for (rule in policy.rules) {
            val matched = rule.conditions.all { (key, expected) ->
                lookup(request, key) == expected
            }
            if (matched) {
                return RouteDecision(
                    route = rule.route,
                    badge = rule.badge,
                    ruleId = rule.id,
                    reason = rule.reason,
                )
            }
        }
        throw IllegalStateException("Routing policy has no matching default rule")
    }

    /**
     * Resolve the real badge and telemetry side after inference finishes, reflecting
     * where the model actually ran (rather than only the intended route).
     */
    fun resolveActualOutcome(
        decision: RouteDecision,
        ranOn: RanOn,
    ): Pair<ActualSide, String> {
        return when {
            decision.ruleId == "offline_fallback" ->
                ActualSide.OFFLINE_FALLBACK to BADGE_OFFLINE_FALLBACK

            decision.route == RouteKind.REDACT_THEN_CLOUD -> {
                if (ranOn == RanOn.CLOUD) {
                    ActualSide.REDACTED_CLOUD to BADGE_REDACTED_CLOUD
                } else {
                    ActualSide.ON_DEVICE to BADGE_ON_DEVICE
                }
            }

            ranOn == RanOn.DEVICE ->
                ActualSide.ON_DEVICE to BADGE_ON_DEVICE

            else ->
                ActualSide.CLOUD to BADGE_CLOUD
        }
    }

    private fun lookup(request: RouteRequest, dottedKey: String): Any? = when (dottedKey) {
        "online" -> request.online
        "keepOnDevice" -> request.keepOnDevice
        "onDeviceAvailable" -> request.onDeviceAvailable
        "classifier.sensitive" -> request.classifier.sensitive
        "classifier.complexity" -> request.classifier.complexity.wireValue
        "classifier.needs_world_knowledge" -> request.classifier.needsWorldKnowledge
        else -> null
    }
}
