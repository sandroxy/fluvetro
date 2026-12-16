import UIKit

/// A passive material under ordinary UIKit content. UIKit owns backdrop composition.
/// The content remains in a separate hierarchy so its colors and hit targets are unchanged.
@MainActor public final class GlassSurface: UIView {
    public enum MaterialStyle { case clear, regular }

    /// Clear retains more scene color. Choose regular when the background competes with foreground detail.
    public var materialStyle: MaterialStyle = .clear {
        didSet { if oldValue != materialStyle { updateEffect() } }
    }
    public let contentView = UIView()
    public var bodyTint: UIColor? { didSet { updateEffect() } }
    public var fallbackColor: UIColor = .secondarySystemBackground { didSet { updateEffect() } }
    public var cornerRadius: CGFloat? { didSet { setNeedsLayout() } }
    public var active = true {
        didSet {
            guard oldValue != active else { return }
            if !active { pressing = false }
            updateEffect()
            updatePress(animated: false)
        }
    }
    public private(set) var status = "NOT_READY"
    public var onStatusChange: ((String) -> Void)?
    private let shadow = UIView()
    private let backing = UIVisualEffectView()
    private let lens: Bool
    private var pressing = false
    private var appliedStyle: MaterialStyle?

    public override init(frame: CGRect) {
        lens = false
        super.init(frame: frame)
        install()
    }

    internal init(lens: Bool) {
        self.lens = lens
        super.init(frame: .zero)
        install()
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("Create a surface programmatically") }

    private func install() {
        shadow.isUserInteractionEnabled = false
        shadow.layer.shadowColor = UIColor.black.cgColor
        shadow.layer.shadowOffset = CGSize(width: 0, height: lens ? 2 : 4)
        shadow.layer.shadowRadius = lens ? 6 : 12
        backing.clipsToBounds = true
        backing.layer.cornerCurve = .continuous
        addSubview(shadow)
        shadow.addSubview(backing)
        addSubview(contentView)
        for name in [UIAccessibility.reduceTransparencyStatusDidChangeNotification,
                     UIAccessibility.darkerSystemColorsStatusDidChangeNotification,
                     UIAccessibility.reduceMotionStatusDidChangeNotification] {
            NotificationCenter.default.addObserver(self, selector: #selector(preferencesChanged),
                                                   name: name, object: nil)
        }
    }

    @objc private func preferencesChanged() {
        updateEffect()
        updatePress(animated: false)
    }

    public override func didMoveToWindow() {
        super.didMoveToWindow()
        if window == nil { pressing = false }
        updateEffect()
        updatePress(animated: false)
    }

    public override func traitCollectionDidChange(_ previous: UITraitCollection?) {
        super.traitCollectionDidChange(previous)
        if previous?.userInterfaceStyle != traitCollection.userInterfaceStyle { updateEffect() }
    }

    public override func layoutSubviews() {
        super.layoutSubviews()
        let oldSize = shadow.bounds.size
        shadow.bounds = CGRect(origin: .zero, size: bounds.size)
        shadow.center = CGPoint(x: bounds.midX, y: bounds.midY)
        backing.frame = shadow.bounds
        contentView.frame = bounds
        let limit = max(0, min(bounds.height, bounds.width) / 2)
        let radius = min(limit, max(0, cornerRadius ?? limit))
        backing.layer.cornerRadius = radius
        if #available(iOS 26, *) { backing.cornerConfiguration = .corners(radius: .fixed(radius)) }
        shadow.layer.shadowPath = UIBezierPath(roundedRect: shadow.bounds, cornerRadius: radius).cgPath
        if oldSize != bounds.size { updateEffect(); updatePress(animated: false) }
    }

    private func updateEffect() {
        let dark = traitCollection.userInterfaceStyle == .dark
        let contrast = UIAccessibility.isDarkerSystemColorsEnabled
        let next: String
        if window == nil || bounds.isEmpty { next = "NOT_READY" }
        else if !active { next = "DISABLED" }
        else if UIAccessibility.isReduceTransparencyEnabled { next = "POLICY_RESTRICTED" }
        else if #available(iOS 26, *) { next = "RENDERED" }
        else { next = "UNSUPPORTED" }
        if #available(iOS 26, *), next == "RENDERED" {
            let style: MaterialStyle = contrast && !lens ? .regular : materialStyle
            if !(backing.effect is UIGlassEffect) || appliedStyle != style {
                let effect = UIGlassEffect(style: style == .regular ? .regular : .clear)
                appliedStyle = style
                // The gesture owner supplies press feedback without changing the touch bounds.
                effect.isInteractive = false
                backing.effect = effect
            }
        } else if next == "UNSUPPORTED" {
            if !(backing.effect is UIBlurEffect) { backing.effect = UIBlurEffect(style: .systemMaterial) }
        } else {
            backing.effect = nil
        }
        let material = backing.effect != nil
        let neutral = UIColor(white: (dark ? 18 : 250) / 255, alpha: 0.4)
        let emphasis: UIColor = dark ? .white : .black
        let ink = lens ? emphasis.withAlphaComponent(pressing ? 0.03 : 0.10) : bodyTint ?? neutral
        backing.contentView.backgroundColor = material ? ink : fallbackColor
        backing.layer.borderWidth = contrast ? 1 : (lens && pressing ? 0.8 : 0)
        backing.layer.borderColor = (contrast ? emphasis : UIColor.white.withAlphaComponent(0.55)).cgColor
        shadow.layer.shadowOpacity = material ? (lens ? (pressing ? 0.14 : 0) : 0.10) : 0
        if status != next {
            status = next
            onStatusChange?(next)
        }
    }

    /// Call from an existing control's highlight changes. This never installs another recognizer.
    public func setPressed(_ value: Bool, animated: Bool = true) {
        guard value != pressing else { return }
        pressing = value
        updateEffect()
        updatePress(animated: animated)
    }

    private func updatePress(animated: Bool) {
        let moving = !UIAccessibility.isReduceMotionEnabled && status == "RENDERED"
        let x = 1 + 16 / max(bounds.width, 44)
        let y = lens ? 1 + 22 / max(bounds.height - 8, 36) : x
        let target = moving && pressing ? CGAffineTransform(scaleX: x, y: y) : .identity
        guard moving && animated else {
            shadow.layer.removeAllAnimations()
            shadow.transform = target
            return
        }
        UIView.animate(withDuration: pressing ? 0.22 : 0.32, delay: 0,
                       usingSpringWithDamping: pressing ? 0.78 : 0.88, initialSpringVelocity: 0,
                       options: [.allowUserInteraction, .beginFromCurrentState]) {
            self.shadow.transform = target
        }
    }
}
