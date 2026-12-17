import UIKit

public struct GlassLabel {
    public let text: String
    public let icon: UIImage?
    public let enabled: Bool

    public init(_ text: String, icon: UIImage? = nil, enabled: Bool = true) {
        self.text = text
        self.icon = icon
        self.enabled = enabled
    }
}

public struct GlassOptions {
    public enum Content {
        case surface
        case label(GlassLabel, clickable: Bool)
        case selection([GlassLabel], selected: Int, allowVerticalScroll: Bool = false)
    }

    public enum DragReleasePolicy: String {
        /// Commit the logical preview target, even outside the control.
        case preview
        /// Commit the preview target only within the original control bounds.
        case inside
        /// Commit the item under the release point, excluding control padding.
        case hitItem
    }

    public var content: Content
    public var dragReleasePolicy: DragReleasePolicy = .preview
    public var dark: Bool
    public var color: UIColor
    public var selectedColor: UIColor
    public var fallbackColor: UIColor
    public var bodyTint: UIColor?
    public var radius: CGFloat?
    public var textSize: CGFloat = 14
    public var enabled = true
    public var active = true

    public init(_ content: Content, dark: Bool, color: UIColor, selectedColor: UIColor, fallbackColor: UIColor) {
        self.content = content
        self.dark = dark
        self.color = color
        self.selectedColor = selectedColor
        self.fallbackColor = fallbackColor
    }

    var labels: [GlassLabel] {
        switch content {
        case .surface: return []
        case let .label(label, _): return [label]
        case let .selection(labels, _, _): return labels
        }
    }

    var index: Int {
        if case let .selection(_, index, _) = content { return index }
        return -1
    }

    func validate() throws {
        guard (1...256).contains(textSize), (0...4096).contains(radius ?? 0) else {
            throw Invalid("Invalid text size or corner radius")
        }
        if case let .selection(items, selected, _) = content {
            guard (2...32).contains(items.count), items.indices.contains(selected) else {
                throw Invalid("Expected 2 to 32 items and a valid selected index")
            }
        } else if dragReleasePolicy != .preview {
            throw Invalid("A drag release policy requires a selection")
        }
        for label in labels {
            guard !label.text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty,
                  label.text.utf16.count <= 1024 else { throw Invalid("Expected a nonempty label up to 1024 characters") }
        }
    }
}

private struct Invalid: LocalizedError {
    let errorDescription: String?
    init(_ message: String) { errorDescription = message }
}

/// Decode bridge input strictly. NSNumber also bridges booleans, which are not valid sizes or indices.
private struct Fields {
    let values: [String: Any]

    init(_ object: Any, names: Set<String>) throws {
        guard let values = object as? [String: Any] else { throw Invalid("Expected an object") }
        if let key = values.keys.first(where: { !names.contains($0) }) { throw Invalid("Unknown option " + key) }
        self.values = values
    }

    func string(_ key: String) throws -> String {
        guard let text = values[key] as? String else { throw Invalid("Expected string for " + key) }
        return text
    }

    func flag(_ key: String, _ fallback: Bool? = nil) throws -> Bool {
        if values[key] == nil, let fallback { return fallback }
        guard let n = values[key] as? NSNumber, CFGetTypeID(n) == CFBooleanGetTypeID() else {
            throw Invalid("Expected boolean for " + key)
        }
        return n.boolValue
    }

    func number(_ key: String) throws -> CGFloat {
        guard let n = values[key] as? NSNumber, CFGetTypeID(n) != CFBooleanGetTypeID(), n.doubleValue.isFinite else {
            throw Invalid("Expected number for " + key)
        }
        return CGFloat(n.doubleValue)
    }

    func color(_ key: String) throws -> UIColor {
        let value = try string(key)
        guard value.range(of: #"\A#(?:[a-fA-F0-9]{6}|[a-fA-F0-9]{8})\z"#, options: .regularExpression) != nil,
              let bits = UInt32(value.dropFirst(), radix: 16) else { throw Invalid("Expected #RRGGBB or #AARRGGBB for " + key) }
        func component(_ shift: Int) -> CGFloat { CGFloat((bits >> shift) & 255) / 255 }
        return UIColor(red: component(16), green: component(8), blue: component(0), alpha: value.count == 9 ? component(24) : 1)
    }

    @MainActor static func label(_ object: Any) throws -> GlassLabel {
        if let text = object as? String { return GlassLabel(text) }
        let f = try Fields(object, names: ["text", "icon", "enabled"])
        var image: UIImage?
        if f.values["icon"] != nil {
            let name = try f.string("icon")
            if name.hasPrefix("system:") { image = UIImage(systemName: String(name.dropFirst(7))) }
            else { image = UIImage(named: name) }
            guard image != nil else { throw Invalid("Missing icon " + name) }
        }
        return try GlassLabel(f.string("text"), icon: image, enabled: f.flag("enabled", true))
    }
}

extension GlassOptions {
    @MainActor init(json: String) throws {
        guard json.utf16.count <= 32768 else { throw Invalid("Configuration exceeds 32768 characters") }
        let object = try JSONSerialization.jsonObject(with: Data(json.utf8))
        let f = try Fields(object, names: ["source", "baseColor", "fallbackColor", "bodyTint", "dark", "color",
            "selectedColor", "radius", "textSize", "active", "enabled", "priority", "allowTextures",
            "items", "label", "clickable", "selected", "allowVerticalScroll", "dragReleasePolicy"])
        // Android capture metadata travels in shared snapshots. UIKit composites the actual view hierarchy.
        guard try f.string("source").range(of: #"\A[A-Za-z0-9_.-]{1,128}\z"#, options: .regularExpression) != nil
        else { throw Invalid("Invalid source name") }
        _ = try f.color("baseColor")
        _ = try f.flag("allowTextures", false)
        if f.values["priority"] != nil, !["high", "normal", "low"].contains(try f.string("priority")) {
            throw Invalid("Expected priority low, normal or high")
        }
        let content: Content
        if let raw = f.values["items"] {
            guard f.values["label"] == nil, f.values["clickable"] == nil,
                  let items = raw as? [Any], (2...32).contains(items.count),
                  let selected = Int(exactly: try f.number("selected")) else { throw Invalid("Invalid selection") }
            content = try .selection(items.map(Fields.label), selected: selected, allowVerticalScroll: f.flag("allowVerticalScroll", false))
        } else {
            guard f.values["selected"] == nil, f.values["allowVerticalScroll"] == nil,
                  f.values["dragReleasePolicy"] == nil else { throw Invalid("Selection requires items") }
            if let label = f.values["label"] {
                content = try .label(Fields.label(label), clickable: f.flag("clickable", true))
            } else {
                guard try !f.flag("clickable", false) else { throw Invalid("A clickable surface needs a label") }
                content = .surface
            }
        }
        try self.init(content, dark: f.flag("dark"), color: f.color("color"), selectedColor: f.color("selectedColor"),
                      fallbackColor: f.color("fallbackColor"))
        if f.values["dragReleasePolicy"] != nil {
            guard let policy = DragReleasePolicy(rawValue: try f.string("dragReleasePolicy")) else {
                throw Invalid("Expected dragReleasePolicy preview, inside or hitItem")
            }
            dragReleasePolicy = policy
        }
        if f.values["bodyTint"] != nil { bodyTint = try f.color("bodyTint") }
        if f.values["radius"] != nil { radius = try f.number("radius") }
        if f.values["textSize"] != nil { textSize = try f.number("textSize") }
        enabled = try f.flag("enabled", true)
        active = try f.flag("active", true)
        try validate()
    }
}
