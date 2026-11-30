import Foundation
import XCTest
@testable import Helpers

final class GeocodeTests: XCTestCase {
    func testBuildGeocodeURLEncodesTrimmedCityName() {
        let url = HearthHelpers.buildGeocodeURL(for: "  New York  ")
        XCTAssertEqual(
            url?.absoluteString,
            "https://geocoding-api.open-meteo.com/v1/search?count=1&name=New%20York"
        )
        XCTAssertNil(HearthHelpers.buildGeocodeURL(for: "   "))
        XCTAssertNil(HearthHelpers.buildGeocodeURL(for: nil))
    }

    func testParseGeocodeResponseExtractsNameAdmin1CountryAndCoords() {
        let raw = """
        {
          "results": [
            {
              "id": 5809844,
              "name": "Seattle",
              "latitude": 47.60621,
              "longitude": -122.33207,
              "admin1": "Washington",
              "country": "United States"
            }
          ]
        }
        """

        let parsed = HearthHelpers.parseGeocodeResponse(raw)
        XCTAssertNotNil(parsed)
        XCTAssertEqual(parsed?.name, "Seattle")
        XCTAssertEqual(parsed?.admin1, "Washington")
        XCTAssertEqual(parsed?.country, "United States")
        XCTAssertEqual(parsed?.label, "Seattle, Washington, United States")
        XCTAssertEqual(parsed?.lat ?? 0, 47.60621, accuracy: 1e-6)
        XCTAssertEqual(parsed?.lon ?? 0, -122.33207, accuracy: 1e-6)
    }

    func testParseGeocodeResponseHandlesMissingAdmin1() {
        let raw = """
        {
          "results": [
            {
              "name": "Singapore",
              "latitude": 1.28967,
              "longitude": 103.85007,
              "admin1": null,
              "country": "Singapore"
            }
          ]
        }
        """

        let parsed = HearthHelpers.parseGeocodeResponse(raw)
        XCTAssertNotNil(parsed)
        XCTAssertEqual(parsed?.label, "Singapore, Singapore")
    }

    func testParseGeocodeResponseReturnsNilForEmptyMalformedOrOutOfRange() {
        XCTAssertNil(HearthHelpers.parseGeocodeResponse(#"{"results": []}"#))
        XCTAssertNil(HearthHelpers.parseGeocodeResponse(#"{}"#))
        XCTAssertNil(HearthHelpers.parseGeocodeResponse("not-json"))
        XCTAssertNil(
            HearthHelpers.parseGeocodeResponse(
                #"{"results":[{"name":"Invalid","latitude":95.0,"longitude":10.0}]}"#
            )
        )
        XCTAssertNil(
            HearthHelpers.parseGeocodeResponse(
                #"{"results":[{"name":"   ","latitude":47.6,"longitude":-122.3}]}"#
            )
        )
    }
}
