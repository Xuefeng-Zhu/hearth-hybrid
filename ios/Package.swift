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
            targets: ["Router", "Redaction"]
        ),
        .library(
            name: "Router",
            targets: ["Router"]
        ),
        .library(
            name: "Redaction",
            targets: ["Redaction"]
        ),
    ],
    targets: [
        .target(
            name: "Router",
            path: "Sources/Router"
        ),
        .target(
            name: "Redaction",
            path: "Sources/Redaction"
        ),
        .testTarget(
            name: "HearthCoreTests",
            dependencies: ["Router", "Redaction"],
            path: "Tests/HearthCoreTests",
            resources: [
                .copy("Resources"),
            ]
        ),
    ],
    swiftLanguageModes: [.v6]
)
