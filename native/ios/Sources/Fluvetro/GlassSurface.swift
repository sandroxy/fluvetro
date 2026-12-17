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
    private let outside = MaterialShadow()
    private var light: CAGradientLayer?
    private var pressing = false
    private var selecting = false
    private var contour: (group: UIVisualEffectView, lens: UIVisualEffectView)?
    private var contrastRim: ContrastRim?
    private var pressMotion = PressMotion()
    private var clock: CADisplayLink?
    private var lastTime: CFTimeInterval = 0
    private var hotspotX: CGFloat?
    var onPressScale: ((CGFloat) -> Void)?
    var effectiveTint: UIColor {
        bodyTint ?? UIColor(white: (traitCollection.userInterfaceStyle == .dark ? 18 : 250) / 255, alpha: 0.4)
    }
    private var appliedStyle: MaterialStyle?

    var isSelector = false {
        didSet { if oldValue != isSelector { updateEffect() } }
    }

    public override init(frame: CGRect) {
        super.init(frame: frame)
        install()
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("Create a surface programmatically") }

    private func install() {
        shadow.isUserInteractionEnabled = false
        shadow.layer.addSublayer(outside.layer)
        backing.clipsToBounds = true
        backing.layer.cornerCurve = .circular
        addSubview(shadow)
        shadow.addSubview(backing)
        addSubview(contentView)
        for name in [UIApplication.willResignActiveNotification, UIScene.willDeactivateNotification] {
            NotificationCenter.default.addObserver(self, selector: #selector(suspended(_:)), name: name, object: nil)
        }
        for name in [UIAccessibility.reduceTransparencyStatusDidChangeNotification,
                     UIAccessibility.darkerSystemColorsStatusDidChangeNotification,
                     UIAccessibility.reduceMotionStatusDidChangeNotification] {
            NotificationCenter.default.addObserver(self, selector: #selector(preferencesChanged),
                                                   name: name, object: nil)
        }
    }

    @objc private func suspended(_ notification: Notification) {
        if let scene = notification.object as? UIScene, scene !== window?.windowScene { return }
        setPressed(false, animated: false)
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
        contour?.group.frame = shadow.bounds
        backing.frame = shadow.bounds
        contentView.frame = bounds
        let limit = max(0, min(bounds.height, bounds.width) / 2)
        let radius = min(limit, max(0, cornerRadius ?? limit))
        backing.layer.cornerRadius = radius
        if #available(iOS 26, *) { backing.cornerConfiguration = .corners(radius: .fixed(radius)) }
        outside.layout(in: shadow.bounds, radius: radius)
        if oldSize != bounds.size { updateEffect(); updatePress(animated: false) }
    }

    private func updateEffect() {
        let contrast = UIAccessibility.isDarkerSystemColorsEnabled
        let next: String
        if window == nil || bounds.isEmpty { next = "NOT_READY" }
        else if !active { next = "DISABLED" }
        else if UIAccessibility.isReduceTransparencyEnabled { next = "POLICY_RESTRICTED" }
        else if #available(iOS 26, *) { next = "RENDERED" }
        else { next = "UNSUPPORTED" }
        if #available(iOS 26, *), next == "RENDERED" {
            let style: MaterialStyle = contrast ? .regular : materialStyle
            if !(backing.effect is UIGlassEffect) || appliedStyle != style {
                appliedStyle = style
                backing.effect = glassEffect(style)
                contour?.lens.effect = glassEffect(style)
            }
        } else if next == "UNSUPPORTED" {
            if !(backing.effect is UIBlurEffect) { backing.effect = UIBlurEffect(style: .systemMaterial) }
        } else {
            backing.effect = nil
        }
        updateContour(enabled: next == "RENDERED" && isSelector && !UIAccessibility.isReduceMotionEnabled)
        applyTint()
        if status != next {
            status = next
            onStatusChange?(next)
        }
    }

    @available(iOS 26, *)
    private func glassEffect(_ style: MaterialStyle) -> UIGlassEffect {
        // Give each shape its own configured effect. Reusing the bar's resolved
        // effect can change the transparency of the moving shape.
        let effect = UIGlassEffect(style: style == .regular ? .regular : .clear)
        effect.isInteractive = false
        return effect
    }

    /// UIKit should light the union of the two shapes. A separate bar rim would
    /// show through the clear region between the lens and the refracted panel.
    private func updateContour(enabled: Bool) {
        guard enabled != (contour != nil) else { return }
        if #available(iOS 26, *), enabled, let appliedStyle {
            let effect = UIGlassContainerEffect()
            effect.spacing = 0
            let group = UIVisualEffectView(effect: effect)
            group.frame = shadow.bounds
            shadow.addSubview(group)
            group.contentView.addSubview(backing)
            let glass = UIVisualEffectView(effect: glassEffect(appliedStyle))
            glass.isHidden = true
            group.contentView.addSubview(glass)
            contour = (group, glass)
        } else if let contour {
            shadow.addSubview(backing)
            contour.group.removeFromSuperview()
            self.contour = nil
        }
    }

    private func applyTint() {
        let contrast = UIAccessibility.isDarkerSystemColorsEnabled
        let emphasis: UIColor = traitCollection.userInterfaceStyle == .dark ? .white : .black
        let material = backing.effect != nil
        // During selection the Metal pass composites both tints and their lighting in
        // refracted coordinates. Keep the UIKit backdrop live without tinting twice.
        backing.contentView.backgroundColor = material ? (selecting ? .clear : effectiveTint) : fallbackColor
        backing.layer.borderWidth = contrast && !selecting ? 1 : 0
        backing.layer.borderColor = emphasis.cgColor
        if contrast && selecting, let glass = contour?.lens {
            if contrastRim == nil {
                let rim = ContrastRim(bar: backing)
                shadow.layer.addSublayer(rim.layer)
                contrastRim = rim
            }
            contrastRim?.layer.strokeColor = emphasis.cgColor
            contrastRim?.exclude(glass)
        } else {
            contrastRim?.layer.removeFromSuperlayer()
            contrastRim = nil
        }
        outside.opacity = material ? 0.10 : 0
    }

    func showSelection(progress: CGFloat, offset: CGFloat, lens: UIView, radius: CGFloat) {
        if !selecting {
            selecting = true
            if #available(iOS 26, *), let glass = contour?.lens {
                glass.bounds = lens.bounds
                glass.center = CGPoint(x: shadow.bounds.midX, y: shadow.bounds.midY)
                glass.layer.cornerRadius = radius
                glass.cornerConfiguration = .corners(radius: .fixed(radius))
                glass.isHidden = false
            }
            applyTint()
        }
        let scale = 1 + 16 * progress / max(1, bounds.width)
        let panel = CGAffineTransform(a: scale, b: 0, c: 0, d: scale, tx: offset, ty: 0)
        shadow.transform = panel
        // Both shapes live under the moving panel. Cancel its transform so the
        // merged silhouette follows the same center and stretch as the Metal pass.
        var placement = lens.transform
        placement.tx = lens.center.x - bounds.midX
        placement.ty = lens.center.y - bounds.midY
        if let glass = contour?.lens {
            glass.transform = placement.concatenating(panel.inverted())
            contrastRim?.exclude(glass)
        }
    }

    func endSelection() {
        guard selecting else { return }
        selecting = false
        contour?.lens.isHidden = true
        shadow.transform = .identity
        applyTint()
    }

    /// Forward the horizontal location in surface points without moving the hit target.
    public func setPressLocation(_ x: CGFloat) {
        precondition(x.isFinite, "A press location must be finite")
        hotspotX = x
        if pressing && !selecting { drawPress() }
    }

    /// Call from an existing control's highlight changes. This never installs another recognizer.
    public func setPressed(_ value: Bool, animated: Bool = true) {
        guard value != pressing || !animated else { return }
        pressing = value
        updatePress(animated: animated)
    }

    private func updatePress(animated: Bool) {
        guard !selecting else { return }
        let enhanced = status == "RENDERED" && !UIAccessibility.isReduceMotionEnabled
        let animate = animated && enhanced
        pressMotion.setPressed(pressing && enhanced, animated: animate)
        guard animate, pressMotion.running else {
            clock?.invalidate()
            clock = nil
            drawPress()
            return
        }
        guard clock == nil else { return }
        let link = CADisplayLink(target: self, selector: #selector(stepPress))
        lastTime = CACurrentMediaTime()
        link.add(to: .main, forMode: .common)
        clock = link
    }

    @objc private func stepPress(_ link: CADisplayLink) {
        pressMotion.advance(CGFloat(max(0, link.targetTimestamp - lastTime)))
        lastTime = link.targetTimestamp
        drawPress()
        if !pressMotion.running {
            link.invalidate()
            clock = nil
        }
    }

    private func drawPress() {
        let scale = 1 + 16 * pressMotion.progress / max(1, bounds.width)
        shadow.transform = CGAffineTransform(scaleX: scale, y: scale)
        onPressScale?(scale)
        let glow = pressMotion.glow
        guard glow > 0, !bounds.isEmpty else {
            light?.removeFromSuperlayer()
            light = nil
            if !pressing { hotspotX = nil }
            return
        }
        // The light follows the same smooth falloff as the selection pass. It lives
        // behind content, so native text and custom subviews retain their own colors.
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        let gradient = light ?? CAGradientLayer()
        if light == nil {
            light = gradient
            gradient.type = .radial
            gradient.locations = [0, 0.5, 0.625, 0.75, 0.875, 1]
            gradient.colors = [1, 1, 0.84375, 0.5, 0.15625, 0].map {
                UIColor.white.withAlphaComponent(0.08 + 0.15 * $0).cgColor
            }
            backing.contentView.layer.addSublayer(gradient)
        }
        gradient.opacity = Float(glow)
        gradient.frame = backing.bounds
        let x = min(1, max(0, (hotspotX ?? bounds.midX) / bounds.width))
        gradient.startPoint = CGPoint(x: x, y: 0.5)
        gradient.endPoint = CGPoint(x: x + 1.5 * bounds.height / bounds.width, y: 2)
        CATransaction.commit()
    }
}

/// The shadow is cut out of the interior so a translucent material never darkens
/// its own backdrop. Only this layer is masked, never the system effect's parent.
@MainActor final class MaterialShadow {
    let layer = CALayer()
    private let cutout = CAShapeLayer()

    init() {
        layer.shadowColor = UIColor.black.cgColor
        layer.shadowOffset = CGSize(width: 0, height: 4)
        layer.shadowRadius = 24
        cutout.fillRule = .evenOdd
        layer.mask = cutout
    }

    var opacity: Float {
        get { layer.shadowOpacity }
        set {
            CATransaction.begin()
            CATransaction.setDisableActions(true)
            layer.shadowOpacity = newValue
            CATransaction.commit()
        }
    }

    func layout(in bounds: CGRect, radius: CGFloat) {
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        let margin = 2 * layer.shadowRadius
        layer.frame = bounds.insetBy(dx: -margin, dy: -margin)
        let silhouette = UIBezierPath(roundedRect: layer.bounds.insetBy(dx: margin, dy: margin),
                                     cornerRadius: radius)
        layer.shadowPath = silhouette.cgPath
        let hole = UIBezierPath(rect: layer.bounds)
        hole.append(silhouette)
        cutout.frame = layer.bounds
        cutout.path = hole.cgPath
        CATransaction.commit()
    }
}

/// The accessibility stroke is a separate layer from UIKit's glass highlight.
/// Trim just its centerline, leaving both the glass and the lens border intact.
@MainActor private struct ContrastRim {
    let layer = CAShapeLayer()
    private let edge: CGPath

    init(bar: UIView) {
        let r = max(0, bar.layer.cornerRadius - 0.5)
        edge = CGPath(roundedRect: bar.bounds.insetBy(dx: 0.5, dy: 0.5),
                      cornerWidth: r, cornerHeight: r, transform: nil)
        layer.frame = bar.bounds
        layer.contentsScale = bar.traitCollection.displayScale
        layer.fillColor = nil
        layer.lineWidth = 1
    }

    func exclude(_ lens: UIView) {
        if #available(iOS 26, *) {
            var transform = lens.transform
            transform.tx += lens.center.x
            transform.ty += lens.center.y
            let centered = lens.bounds.offsetBy(dx: -lens.bounds.midX, dy: -lens.bounds.midY)
            let radius = lens.layer.cornerRadius
            let hole = CGPath(roundedRect: centered, cornerWidth: radius, cornerHeight: radius,
                              transform: &transform)
            layer.path = edge.lineSubtracting(hole)
        }
    }
}
