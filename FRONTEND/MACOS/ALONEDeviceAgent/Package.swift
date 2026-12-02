// swift-tools-version: 6.0
import PackageDescription

let package = Package(
    name: "ALONEDeviceAgent",
    platforms: [
        .macOS(.v14)
    ],
    products: [
        .executable(
            name: "ALONEDeviceAgent",
            targets: ["ALONEDeviceAgent"]
        )
    ],
    targets: [
        .executableTarget(
            name: "ALONEDeviceAgent",
            path: "Sources"
        ),
        .testTarget(
            name: "ALONEDeviceAgentTests",
            dependencies: ["ALONEDeviceAgent"],
            path: "Tests"
        )
    ]
)
