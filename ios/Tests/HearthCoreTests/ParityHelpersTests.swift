import Foundation
import XCTest
@testable import Helpers

final class ParityHelpersTests: XCTestCase {
    private struct SampleItem: Sendable, Equatable {
        let id: String
        let title: String
        let subtitle: String
        let kind: String?
    }

    // MARK: - Memory Grouping by Kind

    func testGroupNotesByKindOrdersSectionsCanonicallyAndDefaultsUnknownToNotes() {
        let items: [SampleItem] = [
            SampleItem(id: "1", title: "wifi", subtitle: "Hearth5G", kind: nil),
            SampleItem(id: "2", title: "pediatrician", subtitle: "Dr. Lin", kind: "person"),
            SampleItem(id: "3", title: "household_tz", subtitle: "America/Los_Angeles", kind: "profile"),
            SampleItem(id: "4", title: "park", subtitle: "Marymoor Park", kind: "place"),
            SampleItem(id: "5", title: "morning_routine", subtitle: "Pack lunches at 7:30", kind: "daily"),
            SampleItem(id: "6", title: "gardening", subtitle: "Plant bulbs in fall", kind: "topic"),
            SampleItem(id: "7", title: "misc", subtitle: "Spare key hook", kind: "unexpected_kind"),
        ]

        let grouped = HearthHelpers.groupNotesByKind(items, kindOf: \.kind)

        XCTAssertEqual(
            grouped.map(\.title),
            ["Profile", "People", "Places", "Topics", "Daily", "Notes"]
        )
        XCTAssertEqual(grouped.map(\.kind), [.profile, .person, .place, .topic, .daily, .note])
        XCTAssertEqual(grouped.last?.items.map(\.id), ["1", "7"])
    }

    func testGroupNotesByKindOmitsEmptySections() {
        let items: [SampleItem] = [
            SampleItem(id: "a", title: "Sam", subtitle: "Brother", kind: "People"),
            SampleItem(id: "b", title: "Library", subtitle: "Redmond branch", kind: "  PLACES "),
        ]

        let grouped = HearthHelpers.groupNotesByKind(items, kindOf: \.kind)
        XCTAssertEqual(grouped.map(\.title), ["People", "Places"])
        XCTAssertEqual(grouped[0].items.map(\.id), ["a"])
        XCTAssertEqual(grouped[1].items.map(\.id), ["b"])
        XCTAssertTrue(HearthHelpers.groupNotesByKind([SampleItem](), kindOf: \.kind).isEmpty)
    }

    // MARK: - Client-Side List Filtering

    func testFilterItemsMatchesCaseInsensitivelyAcrossFieldsAndReturnsAllOnBlankQuery() {
        let items: [SampleItem] = [
            SampleItem(id: "r1", title: "Soccer pickup", subtitle: "Marymoor field 4", kind: nil),
            SampleItem(id: "r2", title: "Dentist appointment", subtitle: "Bring insurance card", kind: nil),
            SampleItem(id: "r3", title: "Grocery run", subtitle: "Oat milk and berries", kind: nil),
        ]

        XCTAssertEqual(
            HearthHelpers.filterItems(items, query: nil) { [$0.title, $0.subtitle] },
            items
        )
        XCTAssertEqual(
            HearthHelpers.filterItems(items, query: "   ") { [$0.title, $0.subtitle] },
            items
        )

        let byTitle = HearthHelpers.filterItems(items, query: "  dentist ") { [$0.title, $0.subtitle] }
        XCTAssertEqual(byTitle.map(\.id), ["r2"])

        let bySubtitle = HearthHelpers.filterItems(items, query: "MARYMOOR") { [$0.title, $0.subtitle] }
        XCTAssertEqual(bySubtitle.map(\.id), ["r1"])

        let noMatch = HearthHelpers.filterItems(items, query: "xylophone") { [$0.title, $0.subtitle] }
        XCTAssertTrue(noMatch.isEmpty)
    }

    // MARK: - Approval-Arg Validation

    func testValidateCreateReminderArgsAcceptsISO8601AndValidRepeatRules() {
        let basic = HearthHelpers.validateCreateReminderArgs(
            title: "  Soccer cleats  ",
            dueAt: "2026-12-01T18:30:00Z",
            repeatRule: nil
        )
        XCTAssertNotNil(basic)
        XCTAssertEqual(basic?.title, "Soccer cleats")
        XCTAssertEqual(basic?.dueAtISO, "2026-12-01T18:30:00Z")
        XCTAssertEqual(basic?.repeatRule, "none")

        let repeating = HearthHelpers.validateCreateReminderArgs(
            title: "Trash night",
            dueAt: "2026-12-02T03:00:00.000Z",
            repeatRule: "  Weekly "
        )
        XCTAssertNotNil(repeating)
        XCTAssertEqual(repeating?.repeatRule, "weekly")
    }

    func testValidateCreateReminderArgsRejectsInvalidInputs() {
        XCTAssertNil(
            HearthHelpers.validateCreateReminderArgs(
                title: "   ",
                dueAt: "2026-12-01T18:30:00Z",
                repeatRule: "none"
            )
        )
        XCTAssertNil(
            HearthHelpers.validateCreateReminderArgs(
                title: "Call school",
                dueAt: "tomorrow morning",
                repeatRule: "none"
            )
        )
        XCTAssertNil(
            HearthHelpers.validateCreateReminderArgs(
                title: "Call school",
                dueAt: "",
                repeatRule: nil
            )
        )
        XCTAssertNil(
            HearthHelpers.validateCreateReminderArgs(
                title: "Call school",
                dueAt: "2026-12-01T18:30:00Z",
                repeatRule: "every_five_seconds"
            )
        )
    }

    func testValidateSaveMemoryArgsValidatesKeyValueAndKind() {
        let explicit = HearthHelpers.validateSaveMemoryArgs(
            key: "  pediatrician ",
            value: "  Dr. Lin  ",
            kind: "Person"
        )
        XCTAssertEqual(
            explicit,
            ValidatedMemoryApproval(key: "pediatrician", value: "Dr. Lin", kind: .person)
        )

        let defaulted = HearthHelpers.validateSaveMemoryArgs(
            key: "wifi_guest",
            value: "SunnyDay",
            kind: nil
        )
        XCTAssertEqual(
            defaulted,
            ValidatedMemoryApproval(key: "wifi_guest", value: "SunnyDay", kind: .note)
        )

        XCTAssertNil(HearthHelpers.validateSaveMemoryArgs(key: "", value: "val", kind: "note"))
        XCTAssertNil(HearthHelpers.validateSaveMemoryArgs(key: "key", value: "   ", kind: "note"))
        XCTAssertNil(HearthHelpers.validateSaveMemoryArgs(key: "key", value: "val", kind: "unknown_bucket"))
    }

    func testGoalProgressClampingAndFeedDefaults() {
        XCTAssertEqual(HearthHelpers.clampGoalProgress(-15), 0)
        XCTAssertEqual(HearthHelpers.clampGoalProgress(45), 45)
        XCTAssertEqual(HearthHelpers.clampGoalProgress(110), 100)
        XCTAssertEqual(HearthHelpers.defaultFeedTopics, ["family activities Seattle", "AI news"])
        XCTAssertTrue(HearthHelpers.isSafeWebURL("https://example.com/news"))
        XCTAssertTrue(HearthHelpers.isSafeWebURL("http://example.org/events"))
        XCTAssertFalse(HearthHelpers.isSafeWebURL("javascript:alert(1)"))
        XCTAssertFalse(HearthHelpers.isSafeWebURL(""))
    }
}
