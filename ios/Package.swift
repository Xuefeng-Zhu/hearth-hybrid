// swift-tools-version: 6.0

import PackageDescription

let package = Package(
    name: "HearthCore",
    platforms: [
        .iOS("26.0"),
        .macOS(.v15),
    ],
    products: [
        .library(
            name: "HearthCore",
            targets: ["Router", "Redaction", "Helpers"]
        ),
        .library(
            name: "Router",
            targets: ["Router"]
        ),
        .library(
            name: "Redaction",
            targets: ["Redaction"]
        ),
        .library(
            name: "Helpers",
            targets: ["Helpers"]
        ),
    ],
    targets: [
        .target(
            name: "Router",
            dependencies: ["Redaction"],
            path: "Sources/Router"
        ),
        .target(
            name: "Redaction",
            path: "Sources/Redaction"
        ),
        .target(
            name: "Helpers",
            dependencies: ["Router", "Redaction"],
            path: "Sources/Helpers"
        ),
        .testTarget(
            name: "HearthCoreTests",
            dependencies: ["Router", "Redaction", "Helpers"],
            path: "Tests/HearthCoreTests",
            resources: [
                .copy("Resources"),
            ]
        ),
    ],
    swiftLanguageModes: [.v6]
)
