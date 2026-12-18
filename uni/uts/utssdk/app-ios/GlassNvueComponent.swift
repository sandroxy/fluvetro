// HBuilderX copies mixed Swift sources into both exports. Vapor has no nvue SDK.
#if canImport(DCUniBase)
import DCUniBase
import Fluvetro
import UIKit

@objc(FLVGlassNvueComponent)
public final class GlassNvueComponent: DCUniComponent {
    private var binding: GlassBinding?
    private static let registration: Void = WXSDKEngine.registerComponent(
        "fluvetro-native-view", with: GlassNvueComponent.self
    )

    public static func register() { _ = registration }

    public override func loadView() -> UIView {
        let control = GlassBinding { [weak self] kind, index, status, message, height in
            self?.fireEvent("glassevent", params: ["detail": [
                "kind": kind, "index": index, "status": status, "message": message, "height": height
            ]])
        }
        binding = control
        return control.view
    }

    public override func viewDidLoad() {
        super.viewDidLoad()
        applyConfiguration(attributes["configuration"])
    }

    public override func updateAttributes(_ attributes: [String: Any]) {
        super.updateAttributes(attributes)
        if let value = attributes["configuration"] {
            applyConfiguration(value)
        }
    }

    private func applyConfiguration(_ value: Any?) {
        guard let binding else { return }
        if value == nil || value is NSNull {
            binding.configure("")
        } else if let snapshot = value as? String {
            binding.configure(snapshot)
        } else {
            let index = MainActor.assumeIsolated { binding.view.selectedIndex }
            fireEvent("glassevent", params: ["detail": [
                "kind": "error", "index": index, "status": "INVALID_CONFIGURATION",
                "message": "Expected a JSON string", "height": 0
            ]])
        }
    }

    public override func viewWillUnload() {
        binding?.close()
        binding = nil
        super.viewWillUnload()
    }
}
#endif
