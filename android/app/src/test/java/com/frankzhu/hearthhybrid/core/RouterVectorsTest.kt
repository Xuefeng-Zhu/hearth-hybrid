package com.frankzhu.hearthhybrid.core

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouterVectorsTest {
    private fun loadResourceText(name: String): String {
        val stream = checkNotNull(javaClass.classLoader?.getResourceAsStream(name)) {
            "Missing test resource: $name (run android/scripts/sync-shared-vectors.sh)"
        }
        return stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    private fun loadPolicyFromJson(): RoutingPolicy {
        val root = JSONObject(loadResourceText("routing-policy.json"))
        val rulesArray = root.getJSONArray("rules")
        val rules = buildList {
            for (i in 0 until rulesArray.length()) {
                val obj = rulesArray.getJSONObject(i)
                val whenObj = obj.getJSONObject("when")
                val conditions = linkedMapOf<String, Any>()
                val keys = whenObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    conditions[key] = whenObj.get(key)
                }
                add(
                    RouteRule(
                        id = obj.getString("id"),
                        description = obj.getString("description"),
                        conditions = conditions,
                        route = RouteKind.fromWire(obj.getString("route")),
                        badge = obj.getString("badge"),
                        reason = obj.getString("reason"),
                    )
                )
            }
        }
        return RoutingPolicy(
            version = root.getString("version"),
            rules = rules,
        )
    }

    @Test
    fun defaultPolicyMatchesSharedPolicyJson() {
        val jsonPolicy = loadPolicyFromJson()
        assertEquals(jsonPolicy.version, Router.DEFAULT_POLICY.version)
        assertEquals(jsonPolicy.rules.size, Router.DEFAULT_POLICY.rules.size)
        for (i in jsonPolicy.rules.indices) {
            assertEquals(jsonPolicy.rules[i], Router.DEFAULT_POLICY.rules[i])
        }
    }

    @Test
    fun allSharedRouterTestVectorsPass() {
        val jsonPolicy = loadPolicyFromJson()
        val root = JSONObject(loadResourceText("router-test-vectors.json"))
        val vectors = root.getJSONArray("vectors")
        assertEquals("Expected all 26 shared router vectors", 26, vectors.length())

        for (i in 0 until vectors.length()) {
            val vec = vectors.getJSONObject(i)
            val id = vec.getString("id")
            val input = vec.getJSONObject("input")
            val cls = input.getJSONObject("classifier")
            val expected = vec.getJSONObject("expected")

            val onDeviceAvailable = if (input.has("onDeviceAvailable") && !input.isNull("onDeviceAvailable")) {
                input.getBoolean("onDeviceAvailable")
            } else {
                true
            }

            val request = RouteRequest(
                online = input.getBoolean("online"),
                keepOnDevice = input.getBoolean("keepOnDevice"),
                onDeviceAvailable = onDeviceAvailable,
                classifier = ClassifierResult(
                    sensitive = cls.getBoolean("sensitive"),
                    complexity = Complexity.fromWire(cls.getString("complexity")),
                    needsWorldKnowledge = cls.getBoolean("needs_world_knowledge"),
                ),
            )

            // Verify against both the compiled default policy and the loaded JSON policy.
            for (policy in listOf(Router.DEFAULT_POLICY, jsonPolicy)) {
                val actual = Router.route(request, policy)
                assertEquals("$id: route mismatch", expected.getString("route"), actual.route.wireValue)
                assertEquals("$id: badge mismatch", expected.getString("badge"), actual.badge)
                assertEquals("$id: rule_id mismatch", expected.getString("rule_id"), actual.ruleId)
                assertTrue("$id: reason should not be blank", actual.reason.isNotBlank())
            }
        }
    }

    @Test
    fun resolveActualOutcomeReflectsRealInferenceSide() {
        val hybridDecision = Router.route(
            RouteRequest(
                online = true,
                keepOnDevice = false,
                classifier = ClassifierResult(false, Complexity.LOW, false),
            )
        )
        assertEquals(ActualSide.ON_DEVICE to "On device", Router.resolveActualOutcome(hybridDecision, RanOn.DEVICE))
        assertEquals(ActualSide.CLOUD to "Cloud", Router.resolveActualOutcome(hybridDecision, RanOn.CLOUD))

        val redactDecision = Router.route(
            RouteRequest(
                online = true,
                keepOnDevice = false,
                classifier = ClassifierResult(true, Complexity.HIGH, false),
            )
        )
        assertEquals(ActualSide.REDACTED_CLOUD to "Redacted → Cloud", Router.resolveActualOutcome(redactDecision, RanOn.CLOUD))
        assertEquals(ActualSide.ON_DEVICE to "On device", Router.resolveActualOutcome(redactDecision, RanOn.DEVICE))

        val offlineDecision = Router.route(
            RouteRequest(
                online = false,
                keepOnDevice = false,
                classifier = ClassifierResult(false, Complexity.HIGH, true),
            )
        )
        assertEquals(ActualSide.OFFLINE_FALLBACK to "Offline fallback", Router.resolveActualOutcome(offlineDecision, RanOn.DEVICE))

        val defaultAvailableRequest = RouteRequest(
            online = true,
            keepOnDevice = false,
            classifier = ClassifierResult(true, Complexity.LOW, false),
        )
        assertTrue(defaultAvailableRequest.onDeviceAvailable)
        assertEquals("sensitive_low_local", Router.route(defaultAvailableRequest).ruleId)
    }

    @Test
    fun fallbackClassifierCoversHouseholdScenarios() {
        val privateLow = FallbackClassifier.classify("Save our garage door code 4821")
        assertTrue(privateLow.sensitive)
        assertEquals(Complexity.LOW, privateLow.complexity)
        assertFalse(privateLow.needsWorldKnowledge)

        val sensitiveHigh = FallbackClassifier.classify(
            "Plan a budget for Dr. Sarah Lin's visit costing $320 for asthma therapy."
        )
        assertTrue(sensitiveHigh.sensitive)
        assertEquals(Complexity.HIGH, sensitiveHigh.complexity)

        val cloudMealPlan = FallbackClassifier.classify("Give me a 5-day vegetarian meal plan.")
        assertFalse(cloudMealPlan.sensitive)
        assertEquals(Complexity.HIGH, cloudMealPlan.complexity)

        val worldKnowledge = FallbackClassifier.classify("What is the weather forecast tomorrow?")
        assertFalse(worldKnowledge.sensitive)
        assertTrue(worldKnowledge.needsWorldKnowledge)
    }

    @Test
    fun parseClassifierJsonHandlesCleanAndFencedJson() {
        val parsed = FallbackClassifier.parseClassifierJson(
            """```json
            {"sensitive": true, "complexity": "high", "needs_world_knowledge": false}
            ```"""
        )
        assertNotNull(parsed)
        assertEquals(ClassifierResult(true, Complexity.HIGH, false), parsed)
        assertNull(FallbackClassifier.parseClassifierJson("not json at all"))
        assertNull(FallbackClassifier.parseClassifierJson("""{"sensitive": true, "complexity": "medium", "needs_world_knowledge": false}"""))
    }

    @Test
    fun labeledGarageCodesRemainSensitiveWhenClassifierMissesThem() {
        val prompt = "Remember my garage code is 4821"
        fun routeFor(classifier: ClassifierResult, onDeviceAvailable: Boolean = true): RouteKind = Router.route(
            RouteRequest(
                online = true,
                keepOnDevice = false,
                classifier = classifier,
                onDeviceAvailable = onDeviceAvailable,
            )
        ).route
        val low = ClassifierResult(false, Complexity.LOW, false)
        val high = low.copy(complexity = Complexity.HIGH)

        assertEquals(RouteKind.LOCAL, routeFor(FallbackClassifier.classify(prompt)))
        assertEquals(RouteKind.LOCAL, routeFor(FallbackClassifier.classify(prompt, onDeviceResult = low)))
        assertEquals(
            RouteKind.REDACT_THEN_CLOUD,
            routeFor(FallbackClassifier.classify(prompt), onDeviceAvailable = false),
        )
        assertTrue(FallbackClassifier.classify("Use [CODE_1]").sensitive)
        assertEquals(
            RouteKind.REDACT_THEN_CLOUD,
            routeFor(FallbackClassifier.classify(prompt, onDeviceResult = high)),
        )
    }
}
