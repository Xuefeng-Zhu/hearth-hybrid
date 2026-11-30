import Foundation
import XCTest
@testable import Router

private struct RouterVectorFile: Decodable {
    let version: String
    let policy: String
    let vectors: [RouterVector]
}

private struct RouterVector: Decodable {
    let id: String
    let description: String
    let input: RoutingRequest
    let expected: ExpectedDecision
}

private struct ExpectedDecision: Decodable {
    let route: Route
    let badge: String
    let ruleID: String

    enum CodingKeys: String, CodingKey {
        case route
        case badge
        case ruleID = "rule_id"
    }
}

final class RouterTests: XCTestCase {
    private func loadResource(_ name: String) throws -> Data {
        let url = Bundle.module.url(forResource: name, withExtension: "json", subdirectory: "Resources")
            ?? Bundle.module.url(forResource: name, withExtension: "json")
        guard let url else {
            throw NSError(
                domain: "HearthCoreTests",
                code: 1,
                userInfo: [NSLocalizedDescriptionKey: "Missing test resource \(name).json"]
            )
        }
        return try Data(contentsOf: url)
    }

    func testAllSharedRouterVectorsAgainstLoadedPolicyAndDefault() throws {
        let policyData = try loadResource("routing-policy")
        let loadedPolicy = try RoutingPolicy.load(from: policyData)

        let vectorsData = try loadResource("router-test-vectors")
        let vectorFile = try JSONDecoder().decode(RouterVectorFile.self, from: vectorsData)
        XCTAssertEqual(vectorFile.vectors.count, 26, "Expected all 26 shared router vectors")

        for vector in vectorFile.vectors {
            let loadedDecision = try SmartRouter.route(vector.input, policy: loadedPolicy)
            XCTAssertEqual(loadedDecision.route, vector.expected.route, "[\(vector.id)] route mismatch (loaded policy)")
            XCTAssertEqual(loadedDecision.badge, vector.expected.badge, "[\(vector.id)] badge mismatch (loaded policy)")
            XCTAssertEqual(loadedDecision.ruleID, vector.expected.ruleID, "[\(vector.id)] rule_id mismatch (loaded policy)")
            XCTAssertFalse(loadedDecision.reason.isEmpty, "[\(vector.id)] reason should be non-empty")

            let defaultDecision = try SmartRouter.route(vector.input, policy: .default)
            XCTAssertEqual(defaultDecision, loadedDecision, "[\(vector.id)] built-in default policy drifted from routing-policy.json")
        }
    }

    func testMissingOnDeviceAvailableDefaultsToTrue() throws {
        let rawWithoutFlag = """
        {
          "online": true,
          "keepOnDevice": false,
          "classifier": {
            "sensitive": true,
            "complexity": "low",
            "needs_world_knowledge": false
          }
        }
        """
        let decoded = try JSONDecoder().decode(RoutingRequest.self, from: Data(rawWithoutFlag.utf8))
        XCTAssertTrue(decoded.onDeviceAvailable)
        let decision = try SmartRouter.route(decoded)
        XCTAssertEqual(decision.ruleID, "sensitive_low_local")
        XCTAssertEqual(decision.route, .local)
    }

    func testFallbackClassifierMatchesExpectedSignals() {
        let privateNote = FallbackClassifier.classify("Note our alarm code is 4829 and Mia's pediatrician is Dr. Sarah Lin.")
        XCTAssertTrue(privateNote.sensitive)
        XCTAssertEqual(privateNote.complexity, .low)
        XCTAssertFalse(privateNote.needsWorldKnowledge)

        let healthBudget = FallbackClassifier.classify(
            "Plan a budget for Dr. Sarah Lin's visit at 1205 Oak Ave (415-555-0123) costing $320 for asthma therapy."
        )
        XCTAssertTrue(healthBudget.sensitive)
        XCTAssertEqual(healthBudget.complexity, .high)

        let mealPlan = FallbackClassifier.classify("Give me a 5-day vegetarian dinner plan with quick prep times.")
        XCTAssertFalse(mealPlan.sensitive)
        XCTAssertEqual(mealPlan.complexity, .high)
        XCTAssertFalse(mealPlan.needsWorldKnowledge)

        let simpleChore = FallbackClassifier.classify("Remind me to pack soccer cleats tonight.")
        XCTAssertFalse(simpleChore.sensitive)
        XCTAssertEqual(simpleChore.complexity, .low)
        XCTAssertFalse(simpleChore.needsWorldKnowledge)

        let weatherQuery = FallbackClassifier.classify("What is the weather forecast tomorrow?")
        XCTAssertFalse(weatherQuery.sensitive)
        XCTAssertEqual(weatherQuery.complexity, .low)
        XCTAssertTrue(weatherQuery.needsWorldKnowledge)
    }

    func testParseClassifierJSONExtractsWrappedJSON() {
        let raw = """
        ```json
        {"sensitive": true, "complexity": "high", "needs_world_knowledge": false}
        ```
        """
        let parsed = FallbackClassifier.parseClassifierJSON(raw)
        XCTAssertEqual(
            parsed,
            ClassifierResult(sensitive: true, complexity: .high, needsWorldKnowledge: false)
        )
        XCTAssertNil(FallbackClassifier.parseClassifierJSON("not json at all"))
    }

    func testLabeledGarageCodesRemainSensitiveWhenClassifierMissesThem() throws {
        let prompt = "Remember my garage code is 4821"
        func routeFor(_ classifier: ClassifierResult, onDeviceAvailable: Bool = true) throws -> Route {
            try SmartRouter.route(
                RoutingRequest(
                    online: true, keepOnDevice: false, onDeviceAvailable: onDeviceAvailable,
                    classifier: classifier
                )
            ).route
        }
        let low = ClassifierResult(sensitive: false, complexity: .low, needsWorldKnowledge: false)
        let high = ClassifierResult(sensitive: false, complexity: .high, needsWorldKnowledge: false)

        XCTAssertEqual(try routeFor(FallbackClassifier.classify(prompt)), .local)
        XCTAssertEqual(
            try routeFor(FallbackClassifier.classify(prompt), onDeviceAvailable: false),
            .redactThenCloud
        )
        XCTAssertEqual(try routeFor(FallbackClassifier.classify(prompt, onDeviceResult: low)), .local)
        XCTAssertEqual(
            try routeFor(FallbackClassifier.classify(prompt, onDeviceResult: high)),
            .redactThenCloud
        )
    }
}
