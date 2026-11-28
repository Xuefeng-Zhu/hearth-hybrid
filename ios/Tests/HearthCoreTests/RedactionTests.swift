import Foundation
import XCTest
@testable import Redaction

private struct RedactionVectorFile: Decodable {
    let version: String
    let spec: String
    let vectors: [RedactionVector]
}

private struct RedactionVector: Decodable {
    let id: String
    let description: String
    let input: String
    let expectedRedacted: String
    let expectedMapping: [String: String]

    enum CodingKeys: String, CodingKey {
        case id
        case description
        case input
        case expectedRedacted = "expected_redacted"
        case expectedMapping = "expected_mapping"
    }
}

final class RedactionTests: XCTestCase {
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

    func testAllSharedRedactionVectorsAndRoundTripReinsert() throws {
        let data = try loadResource("redaction-test-vectors")
        let vectorFile = try JSONDecoder().decode(RedactionVectorFile.self, from: data)
        XCTAssertEqual(vectorFile.vectors.count, 8, "Expected all 8 shared redaction vectors")

        for vector in vectorFile.vectors {
            let result = Redactor.redact(vector.input)
            XCTAssertEqual(result.redacted, vector.expectedRedacted, "[\(vector.id)] redacted output mismatch")
            XCTAssertEqual(result.mapping, vector.expectedMapping, "[\(vector.id)] mapping mismatch")

            let restored = Redactor.reinsert(result.redacted, mapping: result.mapping)
            XCTAssertEqual(restored, vector.input, "[\(vector.id)] round-trip reinsert mismatch")
        }
    }

    func testReinsertPreservesUnknownPlaceholders() {
        let mapping = ["[PERSON_1]": "Maya Chen"]
        let reply = "Confirm [PERSON_1]'s appointment and bring [UNKNOWN_9] to the clinic."
        let restored = Redactor.reinsert(reply, mapping: mapping)
        XCTAssertEqual(restored, "Confirm Maya Chen's appointment and bring [UNKNOWN_9] to the clinic.")
    }
}
