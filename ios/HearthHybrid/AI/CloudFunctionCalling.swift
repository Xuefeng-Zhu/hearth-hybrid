import Foundation
import FirebaseAILogic
import Helpers

/// Output of a `PREFER_IN_CLOUD` turn that may invoke Sprite connector tools.
struct CloudToolTurnResult: Sendable, Equatable {
    let text: String
    let ranOn: ExecutionSide
    let executionConfirmed: Bool
    let webSearches: [WebSearchResponse]
    let emailDrafts: [EmailDraft]
    let reminderProposals: [ReminderApprovalProposal]
    let memoryProposals: [MemoryApprovalProposal]
    let toolRounds: Int
    let extraTextChars: Int

    init(
        text: String,
        ranOn: ExecutionSide,
        executionConfirmed: Bool = true,
        webSearches: [WebSearchResponse] = [],
        emailDrafts: [EmailDraft] = [],
        reminderProposals: [ReminderApprovalProposal] = [],
        memoryProposals: [MemoryApprovalProposal] = [],
        toolRounds: Int = 0,
        extraTextChars: Int = 0
    ) {
        self.text = text
        self.ranOn = ranOn
        self.executionConfirmed = executionConfirmed
        self.webSearches = webSearches
        self.emailDrafts = emailDrafts
        self.reminderProposals = reminderProposals
        self.memoryProposals = memoryProposals
        self.toolRounds = toolRounds
        self.extraTextChars = extraTextChars
    }
}

/// Isolated Firebase AI Logic function-calling helper for the `PREFER_IN_CLOUD` model ONLY.
///
/// Security & privacy invariants:
/// - Never used for `.classifier`, `.local` (`ONLY_ON_DEVICE`), `.hybrid` (`PREFER_ON_DEVICE`),
///   `keepOnDevice`, or `offline` turns.
/// - `web_search(query)` executes via `SpriteClient.webSearch` and returns sanitized `https://` results.
/// - `draft_email`, `create_reminder`, and `save_memory` NEVER execute automatically; they return
///   `awaiting_user_confirmation` and surface confirmation/approval cards in the UI.
enum CloudFunctionCalling {
    static let maxToolRounds = 3

    private static var webSearchDeclaration: FunctionDeclaration {
        FunctionDeclaration(
            name: "web_search",
            description: "Search the web for current information, local places, hours, weather, news, or links.",
            parameters: [
                "query": .string(description: "Concise search query string."),
            ]
        )
    }

    private static var draftEmailDeclaration: FunctionDeclaration {
        FunctionDeclaration(
            name: "draft_email",
            description: "Draft a plain-text email for the user to review and confirm in the app before sending. Does not send immediately.",
            parameters: [
                "to": .string(description: "Single recipient email address."),
                "subject": .string(description: "Email subject line."),
                "body": .string(description: "Plain-text email body."),
            ]
        )
    }

    private static var createReminderDeclaration: FunctionDeclaration {
        FunctionDeclaration(
            name: "create_reminder",
            description: "Propose a household reminder for the user to review and approve in the app before scheduling. Never creates immediately.",
            parameters: [
                "title": .string(description: "Short reminder title."),
                "due_at": .string(description: "ISO-8601 timestamp when the reminder is due (e.g. 2026-12-01T17:00:00Z)."),
                "repeat": .string(description: "Repeat schedule: none, daily, weekdays, weekly, or monthly (use 'none' if not repeating)."),
            ]
        )
    }

    private static var saveMemoryDeclaration: FunctionDeclaration {
        FunctionDeclaration(
            name: "save_memory",
            description: "Propose saving a household memory note for the user to review and approve in the app before saving. Never saves immediately.",
            parameters: [
                "key": .string(description: "Short key for the memory note (e.g. dentist, wifi_guest)."),
                "value": .string(description: "Fact or note content to remember."),
                "kind": .string(description: "Memory note kind: note, profile, person, place, topic, or daily."),
            ]
        )
    }

    static func isEmailEnabled(defaults: UserDefaults = .standard) -> Bool {
        if defaults.object(forKey: HearthSettingsKeys.showEmail) == nil {
            return true
        }
        return defaults.bool(forKey: HearthSettingsKeys.showEmail)
    }

    static func buildTools(
        for toolsStatus: ToolsStatus?,
        showEmail: Bool = isEmailEnabled()
    ) -> [Tool] {
        var declarations: [FunctionDeclaration] = []
        if let toolsStatus {
            if toolsStatus.webSearchAvailable {
                declarations.append(webSearchDeclaration)
            }
            if showEmail && toolsStatus.sendEmailAvailable {
                declarations.append(draftEmailDeclaration)
            }
        }
        declarations.append(createReminderDeclaration)
        declarations.append(saveMemoryDeclaration)
        return [.functionDeclarations(declarations)]
    }

    static func runCloudChatWithTools(
        cloudModelName: String,
        systemPrompt: String,
        prompt: String,
        spriteClient: SpriteClient?,
        toolsStatus: ToolsStatus?,
        showEmail: Bool = isEmailEnabled(),
        maxRounds: Int = maxToolRounds
    ) async throws -> CloudToolTurnResult {
        let tools = buildTools(for: toolsStatus, showEmail: showEmail)
        let ai = FirebaseAI.firebaseAI(backend: .googleAI())
        let systemParts: [any Part] = [TextPart(systemPrompt)]
        let model = ai.generativeModel(
            modelName: cloudModelName,
            tools: tools.isEmpty ? nil : tools,
            systemInstruction: ModelContent(role: "system", parts: systemParts)
        )

        let chat = model.startChat()
        var response = try await chat.sendMessage(prompt)
        var rounds = 0
        var extraChars = 0
        var webSearches: [WebSearchResponse] = []
        var emailDrafts: [EmailDraft] = []
        var reminderProposals: [ReminderApprovalProposal] = []
        var memoryProposals: [MemoryApprovalProposal] = []

        while rounds < maxRounds {
            let calls = response.functionCalls
            if calls.isEmpty { break }

            rounds += 1
            var responseParts: [any Part] = []

            for call in calls {
                extraChars += estimateJSONObjectLength(call.args)
                let dispatched = await dispatchCall(call, spriteClient: spriteClient)
                if let search = dispatched.webSearch {
                    webSearches.append(search)
                }
                if let draft = dispatched.emailDraft {
                    emailDrafts.append(draft)
                }
                if let reminderProposal = dispatched.reminderProposal {
                    reminderProposals.append(reminderProposal)
                }
                if let memoryProposal = dispatched.memoryProposal {
                    memoryProposals.append(memoryProposal)
                }
                extraChars += estimateJSONObjectLength(dispatched.responseJSON)
                responseParts.append(
                    FunctionResponsePart(
                        name: dispatched.name,
                        response: dispatched.responseJSON
                    )
                )
            }

            response = try await chat.sendMessage([
                ModelContent(role: "function", parts: responseParts),
            ])
        }

        var finalText = (response.text ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        if finalText.isEmpty && !emailDrafts.isEmpty {
            finalText = "I prepared an email draft below. Review the details and tap Send to deliver it."
        } else if finalText.isEmpty && (!reminderProposals.isEmpty || !memoryProposals.isEmpty) {
            finalText = "I prepared a proposal below. Review the details and tap Approve to apply it."
        } else if finalText.isEmpty && !webSearches.isEmpty {
            finalText = "Here are the web search results I found."
        }
        guard !finalText.isEmpty else {
            throw HybridAIError.emptyResponse
        }

        return CloudToolTurnResult(
            text: finalText,
            ranOn: .cloud,
            webSearches: webSearches,
            emailDrafts: emailDrafts,
            reminderProposals: reminderProposals,
            memoryProposals: memoryProposals,
            toolRounds: rounds,
            extraTextChars: extraChars
        )
    }

    // MARK: - Tool Dispatch

    private struct DispatchedCall {
        let name: String
        let responseJSON: JSONObject
        var webSearch: WebSearchResponse? = nil
        var emailDraft: EmailDraft? = nil
        var reminderProposal: ReminderApprovalProposal? = nil
        var memoryProposal: MemoryApprovalProposal? = nil
    }

    private static func dispatchCall(
        _ call: FunctionCallPart,
        spriteClient: SpriteClient?
    ) async -> DispatchedCall {
        switch call.name {
        case "web_search":
            let query = stringArg("query", in: call.args).trimmingCharacters(in: .whitespacesAndNewlines)
            guard !query.isEmpty else {
                return DispatchedCall(
                    name: "web_search",
                    responseJSON: ["error": .string("query is required.")]
                )
            }
            guard let spriteClient else {
                return DispatchedCall(
                    name: "web_search",
                    responseJSON: ["error": .string("Web search connector is unavailable.")]
                )
            }

            do {
                let data = try await spriteClient.webSearch(query: query, maxResults: 5)
                let safeItems = data.results.filter { HearthHelpers.isSafeHttpsURL($0.url) }
                let sanitized = WebSearchResponse(
                    provider: data.provider ?? "exa",
                    query: data.query.isEmpty ? query : data.query,
                    results: safeItems
                )
                let jsonItems: [JSONValue] = safeItems.map { item in
                    var obj: JSONObject = [
                        "title": .string(item.title),
                        "url": .string(item.url),
                        "snippet": .string(item.snippet),
                    ]
                    if let published = item.published {
                        obj["published"] = .string(published)
                    }
                    return .object(obj)
                }
                let responseObj: JSONObject = [
                    "provider": .string(sanitized.provider ?? "exa"),
                    "query": .string(sanitized.query),
                    "results": .array(jsonItems),
                ]
                return DispatchedCall(
                    name: "web_search",
                    responseJSON: responseObj,
                    webSearch: sanitized
                )
            } catch {
                return DispatchedCall(
                    name: "web_search",
                    responseJSON: ["error": .string(error.localizedDescription)]
                )
            }

        case "draft_email":
            let to = stringArg("to", in: call.args).trimmingCharacters(in: .whitespacesAndNewlines)
            let subject = stringArg("subject", in: call.args).trimmingCharacters(in: .whitespacesAndNewlines)
            let rawBody = stringArg("body", in: call.args)
            let fallbackBody = rawBody.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                ? stringArg("text", in: call.args)
                : rawBody
            let body = fallbackBody.trimmingCharacters(in: .whitespacesAndNewlines)

            return DispatchedCall(
                name: "draft_email",
                responseJSON: ["status": .string("awaiting_user_confirmation")],
                emailDraft: EmailDraft(to: to, subject: subject, body: body)
            )

        case "create_reminder":
            let title = stringArg("title", in: call.args)
            let dueAt = stringArg("due_at", in: call.args)
            let repeatRule = stringArg("repeat", in: call.args)

            guard let validated = HearthHelpers.validateCreateReminderArgs(
                title: title,
                dueAt: dueAt,
                repeatRule: repeatRule
            ) else {
                return DispatchedCall(
                    name: "create_reminder",
                    responseJSON: [
                        "error": .string(
                            "Invalid create_reminder arguments: non-empty title and ISO-8601 due_at are required, and repeat must be none, daily, weekdays, weekly, or monthly."
                        ),
                    ]
                )
            }

            // NEVER execute automatically: surface approval card in UI.
            return DispatchedCall(
                name: "create_reminder",
                responseJSON: ["status": .string("awaiting_user_confirmation")],
                reminderProposal: ReminderApprovalProposal(
                    title: validated.title,
                    dueAt: validated.dueAtISO,
                    repeatRule: validated.repeatRule
                )
            )

        case "save_memory":
            let key = stringArg("key", in: call.args)
            let value = stringArg("value", in: call.args)
            let kind = stringArg("kind", in: call.args)

            guard let validated = HearthHelpers.validateSaveMemoryArgs(
                key: key,
                value: value,
                kind: kind
            ) else {
                return DispatchedCall(
                    name: "save_memory",
                    responseJSON: [
                        "error": .string(
                            "Invalid save_memory arguments: non-empty key and value are required, and kind must be note, profile, person, place, topic, or daily."
                        ),
                    ]
                )
            }

            // NEVER execute automatically: surface approval card in UI.
            return DispatchedCall(
                name: "save_memory",
                responseJSON: ["status": .string("awaiting_user_confirmation")],
                memoryProposal: MemoryApprovalProposal(
                    key: validated.key,
                    value: validated.value,
                    kind: validated.kind.rawValue
                )
            )

        default:
            let safeName = call.name.isEmpty ? "unknown" : call.name
            return DispatchedCall(
                name: safeName,
                responseJSON: ["error": .string("Unknown tool: \(safeName)")]
            )
        }
    }

    private static func stringArg(_ key: String, in args: JSONObject) -> String {
        guard let value = args[key] else { return "" }
        switch value {
        case .string(let str):
            return str
        case .number(let num):
            return String(num)
        case .bool(let flag):
            return String(flag)
        default:
            return ""
        }
    }

    private static func estimateJSONObjectLength(_ obj: JSONObject) -> Int {
        var total = 2
        for (key, value) in obj {
            total += key.count + 3 + estimateJSONValueLength(value)
        }
        return total
    }

    private static func estimateJSONValueLength(_ value: JSONValue) -> Int {
        switch value {
        case .string(let s):
            return s.count + 2
        case .number(let n):
            return String(n).count
        case .bool(let b):
            return b ? 4 : 5
        case .null:
            return 4
        case .array(let items):
            return items.reduce(2) { $0 + estimateJSONValueLength($1) + 1 }
        case .object(let nested):
            return estimateJSONObjectLength(nested)
        @unknown default:
            return 8
        }
    }
}
