import FirebaseAppCheck
import FirebaseCore
import SwiftUI

#if !DEBUG
/// Release App Check provider factory backed by Apple App Attest.
private final class HearthAppCheckProviderFactory: NSObject, AppCheckProviderFactory {
    func createProvider(with app: FirebaseApp) -> (any AppCheckProvider)? {
        AppAttestProvider(app: app)
    }
}
#endif

@main
struct HearthHybridApp: App {
    @State private var viewModel: HearthViewModel

    init() {
        Self.configureFirebaseAndAppCheck()

        let spriteClient = SpriteClient(
            appCheckTokenProvider: {
                guard FirebaseApp.app() != nil else { return nil }
                do {
                    let result = try await AppCheck.appCheck().token(forcingRefresh: false)
                    return result.token
                } catch {
                    return nil
                }
            }
        )
        let ai = FirebaseHybridAI()
        _viewModel = State(
            initialValue: HearthViewModel(
                ai: ai,
                spriteClient: spriteClient
            )
        )
    }

    var body: some Scene {
        WindowGroup {
            RootTabView(viewModel: viewModel)
        }
    }

    /// Configure App Check provider factory BEFORE `FirebaseApp.configure()`.
    /// Uses `AppCheckDebugProviderFactory` in DEBUG builds and `AppAttestProvider` in Release.
    private static func configureFirebaseAndAppCheck() {
        #if DEBUG
        let providerFactory = AppCheckDebugProviderFactory()
        #else
        let providerFactory = HearthAppCheckProviderFactory()
        #endif
        AppCheck.setAppCheckProviderFactory(providerFactory)

        // Guard configuration so the app still launches cleanly with a setup banner
        // before `GoogleService-Info.plist` is dropped into `ios/HearthHybrid/`.
        guard Bundle.main.path(forResource: "GoogleService-Info", ofType: "plist") != nil else {
            return
        }
        if FirebaseApp.app() == nil {
            FirebaseApp.configure()
        }
    }
}
