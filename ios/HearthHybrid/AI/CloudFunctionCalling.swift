import Foundation
import FirebaseAILogic
import Helpers

/// Output of a `PREFER_IN_CLOUD` turn that may invoke Sprite connector tools.
struct CloudToolTurnResult: Sendable, Equatable {
    let text: String
    let ranOn: ExecutionSide
    let webSearches: [WebSearchResponse]
    let emailDrafts: [EmailDraft]
    let toolRounds: Int
    let extraTextChars: Int

    init(
        text: String,
        ranOn: ExecutionSide,
        webSearches: [WebSearchResponse] = [],
        emailDrafts: [EmailDraft] = [],
        toolRounds: Int = 0,
        extraTextChars: Int = 0
    ) {
        self.text = text
        self.ranOn = ranOn
        self.webSearches = webSearches
        self.emailDrafts = emailDrafts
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
/// - `draft_email(to, subject, body)` NEVER sends email; it returns `awaiting_user_confirmation`
///   and surfaces an `EmailDraft` card in the UI for explicit user confirmation.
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
        guard let toolsStatus else { return [] }
        var declarations: [FunctionDeclaration] = []
        if toolsStatus.webSearchAvailable {
            declarations.append(webSearchDeclaration)
        }
        if showEmail && toolsStatus.sendEmailAvailable {
            declarations.append(draftEmailDeclaration)
        }
        guard !declarations.isEmpty else { return [] }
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
