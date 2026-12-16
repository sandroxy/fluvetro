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
    private var lensShadow: CALayer?
    private let lens: Bool
    private var pressing = false
    private var selectionPressure: CGFloat = 0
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
        if lens {
            // A shadow path under a translucent surface would darken its entire interior.
            let outside = CALayer()
            outside.shadowColor = UIColor.black.cgColor
            outside.shadowOffset = CGSize(width: 0, height: 4)
            outside.shadowRadius = 24
            let cutout = CAShapeLayer()
            cutout.fillRule = .evenOdd
            outside.mask = cutout
            shadow.layer.addSublayer(outside)
            lensShadow = outside
        } else {
            shadow.layer.shadowColor = UIColor.black.cgColor
            shadow.layer.shadowOffset = CGSize(width: 0, height: 4)
            shadow.layer.shadowRadius = 12
        }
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
        if let outside = lensShadow, let cutout = outside.mask as? CAShapeLayer {
            let margin = 2 * outside.shadowRadius
            outside.frame = shadow.bounds.insetBy(dx: -margin, dy: -margin)
            let silhouette = UIBezierPath(roundedRect: outside.bounds.insetBy(dx: margin, dy: margin),
                                         cornerRadius: radius)
            outside.shadowPath = silhouette.cgPath
            let hole = UIBezierPath(rect: outside.bounds)
            hole.append(silhouette)
            cutout.frame = outside.bounds
            cutout.path = hole.cgPath
        } else {
            shadow.layer.shadowPath = UIBezierPath(roundedRect: shadow.bounds, cornerRadius: radius).cgPath
        }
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
        applyTint(dark: dark, contrast: contrast, material: material, neutral: neutral)
        if status != next {
            status = next
            onStatusChange?(next)
        }
    }

    private func applyTint(dark: Bool, contrast: Bool, material: Bool, neutral: UIColor) {
        let emphasis: UIColor = dark ? .white : .black
        let ink = lens ? emphasis.withAlphaComponent(0.10 - 0.07 * selectionPressure) : bodyTint ?? neutral
        backing.contentView.backgroundColor = material ? ink : fallbackColor
        backing.layer.borderWidth = contrast ? 1 : (lens ? 0.8 * selectionPressure : 0)
        backing.layer.borderColor = (contrast ? emphasis : UIColor.white.withAlphaComponent(0.55)).cgColor
        (lensShadow ?? shadow.layer).shadowOpacity = material ? (lens ? Float(0.14 * selectionPressure) : 0.10) : 0
    }

    // The selection clock drives the material, optical sampling and shape in lockstep.
    func setSelectionProgress(_ progress: CGFloat) {
        guard selectionPressure != progress else { return }
        selectionPressure = progress
        if lens {
            let dark = traitCollection.userInterfaceStyle == .dark
            applyTint(dark: dark, contrast: UIAccessibility.isDarkerSystemColorsEnabled,
                      material: backing.effect != nil, neutral: .clear)
        } else {
            let scale = 1 + 16 * progress / max(1, bounds.width)
            shadow.transform = CGAffineTransform(scaleX: scale, y: scale)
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
        let target = moving && pressing ? CGAffineTransform(scaleX: x, y: x) : .identity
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
