import Foundation
import Network
import Observation

private final class PathMonitorHolder: @unchecked Sendable {
    let monitor = NWPathMonitor()
    let queue = DispatchQueue(label: "com.frankzhu.hearthhybrid.network-monitor")

    func cancel() {
        monitor.cancel()
    }
}

/// Observes live network reachability via `NWPathMonitor` so offline prompts
/// automatically route to the on-device model with the "Offline fallback" badge.
@Observable
@MainActor
final class NetworkMonitor {
    private(set) var isOnline: Bool = true
    private let holder = PathMonitorHolder()

    init() {
        holder.monitor.pathUpdateHandler = { [weak self] path in
            let satisfied = path.status == .satisfied
            Task { @MainActor [weak self] in
                self?.isOnline = satisfied
            }
        }
        holder.monitor.start(queue: holder.queue)
    }

    deinit {
        holder.cancel()
    }
}
