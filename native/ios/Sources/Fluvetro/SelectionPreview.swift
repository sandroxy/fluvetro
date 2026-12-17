import UIKit
import MetalKit

/// A short-lived foreground for an active selection. It records only the control's own
/// glyphs, once per gesture. The original buttons remain the touch and accessibility targets.
@MainActor final class SelectionPreview: UIView {
    override class var layerClass: AnyClass { CAMetalLayer.self }
    private var metal: CAMetalLayer { layer as! CAMetalLayer }
    private let pipeline: SelectionInk
    private let coverage: MTLTexture
    private let buttons: [UIButton]
    private let lens: SelectionLens
    private let body: GlassSurface
    private let slot: CGSize
    private var frameData: SelectionInk.Frame
    private var motion: SelectionMotion
    private var link: CADisplayLink?
    private var lastTime: CFTimeInterval = 0
    private var showingInk = false
    var finished: ((Error?) -> Void)?

    init(control: GlassControl, buttons: [UIButton], lens: SelectionLens, body: GlassSurface,
         options: GlassOptions) throws {
        let size = control.bounds.size
        let slot = lens.bounds.size
        let screenScale = control.traitCollection.displayScale
        guard slot.height > 0, slot.width > 0, screenScale > 0 else { throw SelectionInk.Failure.coverage }
        // A wide, two-item selector can extend much farther than the bar's own growth.
        // Bound the drawable by the visible window and the maximum spring stretch.
        let expansion = (slot.height + 25) * 1.25 / slot.height
        let window = control.window.map { control.convert($0.bounds, from: $0) } ?? control.bounds
        let visible = max(-window.minX, window.maxX - size.width)
        let dx = ceil(max(12, min(visible, slot.width * (expansion - 1) / 2)))
        let dy = ceil(max(14, (slot.height + 25) * 0.6 - size.height / 2, 8 * size.height / size.width))
        let extent = CGRect(origin: .zero, size: size).insetBy(dx: -dx, dy: -dy)
        let rasterScale = screenScale * 1.2
        let drawableSize = CGSize(width: ceil(extent.width * screenScale), height: ceil(extent.height * screenScale))
        guard max(drawableSize.width, drawableSize.height) <= 8192,
              drawableSize.width * drawableSize.height <= 2_097_152,
              max(size.width, size.height) * rasterScale <= 8192 else { throw SelectionInk.Failure.coverage }
        let pipeline = try SelectionInk.shared.get()
        self.pipeline = pipeline
        self.buttons = buttons
        self.lens = lens
        self.body = body
        self.slot = slot
        let panelRadius = min(min(size.width, size.height) / 2, options.radius ?? .infinity)
        let radius = min(panelRadius, min(slot.width, slot.height) / 2)
        func rgba(_ color: UIColor) throws -> SIMD4<Float> {
            var r: CGFloat = 0, g: CGFloat = 0, b: CGFloat = 0, a: CGFloat = 0
            guard color.resolvedColor(with: body.traitCollection).getRed(&r, green: &g, blue: &b, alpha: &a)
            else { throw SelectionInk.Failure.color }
            return SIMD4(Float(r), Float(g), Float(b), Float(a))
        }
        let neutral = body.effectiveTint
        frameData = try SelectionInk.Frame(
            viewport: SIMD4(Float(size.width), Float(size.height), Float(dx), Float(dy)),
            slot: SIMD4(Float(slot.width), Float(slot.height), Float(radius), 0),
            lens: .zero, panel: SIMD3(0, Float(panelRadius), 0),
            lighting: SelectionInk.Lighting(dark: options.dark),
            normal: rgba(options.color), selected: rgba(options.selectedColor), neutral: rgba(neutral))
        motion = SelectionMotion(position: (lens.center.x - 4) / slot.width - 0.5,
                                 count: buttons.count, slotHeight: slot.height)
        let image = Self.labelMask(control: control, buttons: buttons, scale: rasterScale)
        guard let mask = image.cgImage else { throw SelectionInk.Failure.coverage }
        coverage = try MTKTextureLoader(device: pipeline.device).newTexture(cgImage: mask, options: [.SRGB: false])
        super.init(frame: extent)
        isUserInteractionEnabled = false
        accessibilityElementsHidden = true
        isOpaque = false
        metal.device = pipeline.device
        metal.pixelFormat = .bgra8Unorm
        metal.colorspace = CGColorSpace(name: CGColorSpace.sRGB)
        metal.presentsWithTransaction = true
        metal.drawableSize = drawableSize
        control.addSubview(self)
    }

    /// Record untinted coverage so the shader applies the host's foreground alpha exactly once.
    /// The image and text follow the control's layout, including Dynamic Type and RTL order.
    static func labelMask(control: GlassControl, buttons: [UIButton], scale: CGFloat) -> UIImage {
        let format = UIGraphicsImageRendererFormat()
        format.scale = scale
        format.preferredRange = .standard
        let text = UILabel()
        text.textColor = .white
        text.numberOfLines = 0
        text.textAlignment = .center
        var neutralIcon: UIImageView?
        return UIGraphicsImageRenderer(size: control.bounds.size, format: format).image { context in
            let canvas = context.cgContext
            for button in buttons {
                button.layoutIfNeeded()
                canvas.saveGState()
                canvas.setAlpha(button.isEnabled ? 1 : 0.5)
                if let label = button.titleLabel {
                    text.font = label.font
                    text.text = label.text
                    text.drawText(in: label.convert(label.bounds, to: control))
                }
                if let image = button.currentImage, let view = button.imageView {
                    let rect = view.convert(view.bounds, to: control)
                    canvas.translateBy(x: rect.minX, y: rect.minY)
                    // Reuse the resolved symbol at its native layout. A translucent tint
                    // would bake foreground alpha into the mask before Metal applies it.
                    if view.alpha == 1, view.tintColor.resolvedColor(with: view.traitCollection).cgColor.alpha == 1 {
                        view.layer.render(in: canvas)
                    } else {
                        let icon = neutralIcon ?? UIImageView()
                        neutralIcon = icon
                        icon.contentMode = .scaleAspectFit
                        icon.tintColor = .white
                        icon.bounds = CGRect(origin: .zero, size: rect.size)
                        icon.image = image
                        icon.layer.render(in: canvas)
                    }
                }
                canvas.restoreGState()
            }
            // Keep only coverage, independent of either foreground color.
            canvas.setBlendMode(.sourceIn)
            canvas.setFillColor(UIColor.white.cgColor)
            canvas.fill(CGRect(origin: .zero, size: control.bounds.size))
        }
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("Create a preview programmatically") }

    var targetCenter: CGFloat { 4 + (motion.target + 0.5) * slot.width }
    var updating: Bool { link != nil }

    func hold() {
        motion.hold(at: motion.target)
        wake()
    }

    func drag(by delta: CGFloat) {
        motion.drag(by: delta, slotWidth: slot.width)
        wake()
    }

    func settle(at x: CGFloat) {
        motion.settle(at: (x - 4) / slot.width - 0.5)
        wake()
    }

    private func wake() {
        guard link == nil else { return }
        lastTime = CACurrentMediaTime()
        let clock = CADisplayLink(target: self, selector: #selector(tick))
        clock.add(to: .main, forMode: .common)
        link = clock
    }

    func stop() {
        link?.invalidate()
        link = nil
        finished = nil
        if showingInk {
            for button in buttons { button.layer.mask = nil }
            showingInk = false
        }
        lens.transform = .identity
        lens.pressure = nil
        body.endSelection()
        removeFromSuperview()
    }

    @objc private func tick(_ clock: CADisplayLink) {
        guard window != nil, body.status == "RENDERED", !UIAccessibility.isReduceMotionEnabled else {
            finished?(nil)
            return
        }
        motion.advance(CGFloat(max(0, clock.targetTimestamp - lastTime)))
        lastTime = clock.targetTimestamp
        if !motion.running {
            link?.invalidate()
            link = nil
            if !motion.held { finished?(nil); return }
        }
        do { try drawFrame() }
        catch { finished?(error) }
    }

    private func drawFrame() throws {
        let scale = motion.scale
        let y = CGFloat(frameData.viewport.y) / 2
        let shift = motion.panelOffset(width: CGFloat(frameData.viewport.x))
        var x = 4 + (motion.offset + 0.5) * slot.width + shift
        if let parent = superview, let window {
            let edges = parent.convert(window.bounds, from: window)
            let margin = slot.width * scale.width / 2 + 1
            x = edges.width > margin * 2 ? min(edges.maxX - margin, max(edges.minX + margin, x)) : edges.midX
        }
        frameData.panel.x = Float(shift)
        frameData.panel.z = Float(motion.glow)
        frameData.slot.w = Float(motion.progress)
        frameData.lens = SIMD4(Float(x), Float(y), Float(scale.width), Float(scale.height))
        guard let drawable = metal.nextDrawable() else { throw SelectionInk.Failure.drawable }
        let command = try pipeline.draw(frameData, coverage: coverage, into: drawable.texture)
        command.addCompletedHandler { [weak self] buffer in
            if let error = buffer.error { DispatchQueue.main.async { [weak self] in self?.finished?(error) } }
        }
        command.commit()
        command.waitUntilScheduled()
        // The drawable, glyph cutout and native lens must enter the same Core Animation transaction.
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        if !showingInk {
            for button in buttons { button.layer.mask = CALayer() }
            showingInk = true
        }
        lens.pressure = motion.progress
        lens.center = CGPoint(x: x, y: y)
        lens.transform = CGAffineTransform(scaleX: scale.width, y: scale.height)
        body.showSelection(progress: motion.progress, offset: shift, lens: lens,
                           radius: CGFloat(frameData.slot.z))
        drawable.present()
        CATransaction.commit()
    }
}

/// Resting selection and moving shadow. The surface owns the combined glass contour.
@MainActor final class SelectionLens: UIView {
    private let outside = MaterialShadow()
    var radius: CGFloat? { didSet { setNeedsLayout() } }
    var pressure: CGFloat? {
        didSet {
            guard pressure != oldValue else { return }
            if pressure == nil || oldValue == nil { updateTint() }
            outside.opacity = 0.10 * Float(pressure ?? 0)
        }
    }

    override init(frame: CGRect) {
        super.init(frame: frame)
        isUserInteractionEnabled = false
        layer.addSublayer(outside.layer)
        updateTint()
        NotificationCenter.default.addObserver(self, selector: #selector(updateTint),
            name: UIAccessibility.darkerSystemColorsStatusDidChangeNotification, object: nil)
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("Create a lens programmatically") }

    override func layoutSubviews() {
        super.layoutSubviews()
        let r = min(radius ?? .infinity, min(bounds.width, bounds.height) / 2)
        layer.cornerRadius = r
        outside.layout(in: bounds, radius: r)
    }

    override func traitCollectionDidChange(_ previous: UITraitCollection?) {
        super.traitCollectionDidChange(previous)
        if previous?.userInterfaceStyle != traitCollection.userInterfaceStyle { updateTint() }
    }

    @objc private func updateTint() {
        let dark = traitCollection.userInterfaceStyle == .dark
        let lighting = SelectionInk.Lighting(dark: dark)
        backgroundColor = pressure == nil
            ? UIColor.black.withAlphaComponent(CGFloat(lighting.restingOpacity)) : .clear
        layer.borderWidth = UIAccessibility.isDarkerSystemColorsEnabled ? 1 : 0
        layer.borderColor = (dark ? UIColor.white : .black).cgColor
    }
}
