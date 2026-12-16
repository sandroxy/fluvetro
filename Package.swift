// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "Fluvetro",
    platforms: [.iOS(.v13)],
    products: [.library(name: "Fluvetro", targets: ["Fluvetro"])],
    targets: [
        .target(name: "Fluvetro", path: "native/ios/Sources/Fluvetro"),
        .testTarget(name: "FluvetroTests", dependencies: ["Fluvetro"], path: "native/ios/Tests/FluvetroTests")
    ]
)
