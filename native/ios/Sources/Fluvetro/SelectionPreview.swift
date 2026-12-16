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
    private let lens: GlassSurface
    private let body: GlassSurface
    private let slot: CGSize
    private var frameData: SelectionInk.Frame
    private var motion: SelectionMotion
    private var link: CADisplayLink?
    private var lastTime: CFTimeInterval = 0
    private var showingInk = false
    var finished: ((Error?) -> Void)?

    init(control: GlassControl, buttons: [UIButton], lens: GlassSurface, body: GlassSurface,
         options: GlassOptions) throws {
        let size = control.bounds.size
        let slot = lens.bounds.size
        let screenScale = control.traitCollection.displayScale
        let extent = CGRect(origin: .zero, size: size).insetBy(dx: -12, dy: -14)
        let rasterScale = screenScale * 1.2
        let drawableSize = CGSize(width: ceil(extent.width * screenScale), height: ceil(extent.height * screenScale))
        guard slot.height > 0, slot.width > 0, screenScale > 0,
              drawableSize.width * drawableSize.height <= 2_097_152,
              max(size.width, size.height) * rasterScale <= 8192 else { throw SelectionInk.Failure.coverage }
        let pipeline = try SelectionInk.shared.get()
        self.pipeline = pipeline
        self.buttons = buttons
        self.lens = lens
        self.body = body
        self.slot = slot
        let radius = min(min(slot.width, slot.height) * 0.5, options.radius.map { max(0, $0 - 4) } ?? .infinity)
        func rgba(_ color: UIColor) throws -> SIMD4<Float> {
            var r: CGFloat = 0, g: CGFloat = 0, b: CGFloat = 0, a: CGFloat = 0
            guard color.resolvedColor(with: control.traitCollection).getRed(&r, green: &g, blue: &b, alpha: &a)
            else { throw SelectionInk.Failure.color }
            return SIMD4(Float(r), Float(g), Float(b), Float(a))
        }
        let neutral = options.bodyTint ?? UIColor(white: (options.dark ? 18 : 250) / 255, alpha: 0.4)
        frameData = try SelectionInk.Frame(
            viewport: SIMD4(Float(size.width), Float(size.height), 12, 14),
            slot: SIMD4(Float(slot.width), Float(slot.height), Float(radius), 0),
            lens: .zero, normal: rgba(options.color), selected: rgba(options.selectedColor), neutral: rgba(neutral))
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
        let icon = UIImageView()
        icon.contentMode = .scaleAspectFit
        icon.tintColor = .white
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
                    icon.bounds = CGRect(origin: .zero, size: rect.size)
                    icon.image = image
                    canvas.translateBy(x: rect.minX, y: rect.minY)
                    icon.layer.render(in: canvas)
                }
                canvas.restoreGState()
            }
        }
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("Create a preview programmatically") }

    func hold(at x: CGFloat) {
        motion.hold(at: (x - 4) / slot.width - 0.5)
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
        lens.setSelectionProgress(0)
        body.setSelectionProgress(0)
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
        let y = bounds.midY - 14
        var x = 4 + (motion.offset + 0.5) * slot.width
        if let parent = superview, let window {
            let edges = parent.convert(window.bounds, from: window)
            let margin = slot.width * scale.width / 2 + 1
            if edges.width > margin * 2 { x = min(edges.maxX - margin, max(edges.minX + margin, x)) }
        }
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
        body.setSelectionProgress(motion.progress)
        lens.setSelectionProgress(motion.progress)
        lens.center = CGPoint(x: x, y: y)
        lens.transform = CGAffineTransform(scaleX: scale.width, y: scale.height)
        drawable.present()
        CATransaction.commit()
    }
}
