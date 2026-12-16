import UIKit

/// DCloud calls native component hooks on the UI thread, but its generated Swift
/// overrides are nonisolated. Check the executor without deferring updates past unmount.
@objc public final class GlassBinding: NSObject {
    public let view: GlassControl

    public init(_ emit: @escaping (String, Int, String, String, Int) -> Void) {
        view = MainActor.assumeIsolated {
            let control = GlassControl(frame: .zero)
            control.onEvent = emit
            return control
        }
    }

    public func configure(_ snapshot: String) {
        MainActor.assumeIsolated { view.configure(snapshot) }
    }

    public func setPresented(_ visible: Bool) {
        MainActor.assumeIsolated { view.setPresented(visible) }
    }

    public func close() {
        MainActor.assumeIsolated { view.close() }
    }
}
