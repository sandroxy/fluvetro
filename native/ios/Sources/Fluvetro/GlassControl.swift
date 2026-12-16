import UIKit

/// Native action or single-choice control. Configuration is atomic and selection commits before notification.
@MainActor @objc(FLVGlassControl) public final class GlassControl: UIView, UIGestureRecognizerDelegate {
    private let body = GlassSurface(frame: .zero)
    private let lens = GlassSurface(lens: true)
    public var materialStyle: GlassSurface.MaterialStyle {
        get { body.materialStyle }
        set { body.materialStyle = newValue }
    }
    private var buttons = [GlassButton]()
    private var options: GlassOptions?
    private var snapshot: String?
    private var presented = true
    private var closed = false
    private var stacked = false
    private var dragging = false
    private var dragCenter: CGFloat = 0
    private var lastSize = CGSize.zero
    private var lastDirection: UIUserInterfaceLayoutDirection?
    private var lastStatus: String?
    private var lastHeight = 0
    private var reporting = false
    private lazy var pan = UIPanGestureRecognizer(target: self, action: #selector(drag))
    @objc public private(set) var selectedIndex = -1
    @objc public private(set) var requiredHeight = 0
    @objc public var onEvent: ((String, Int, String, String, Int) -> Void)?
    @objc public var status: String {
        if closed { return "CLOSED" }
        guard let options, window != nil else { return "NOT_READY" }
        if !enabled(options) { return "DISABLED" }
        return stacked ? "UNSUPPORTED" : body.status
    }

    public override init(frame: CGRect) {
        super.init(frame: frame)
        isAccessibilityElement = false
        isUserInteractionEnabled = false
        body.isHidden = true
        body.isUserInteractionEnabled = false
        lens.isUserInteractionEnabled = false
        lens.isHidden = true
        addSubview(body)
        addSubview(lens)
        body.onStatusChange = { [weak self] _ in self?.report() }
        pan.delegate = self
        pan.maximumNumberOfTouches = 1
        addGestureRecognizer(pan)
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("Create a control programmatically") }

    @objc public func configure(_ json: String) {
        guard !closed else { return }
        if json.isEmpty { clear(); return }
        if snapshot == json && selectedIndex == options?.index { return }
        do {
            let next = try GlassOptions(json: json)
            try apply(next)
            snapshot = json
        } catch {
            onEvent?("error", selectedIndex, "INVALID_CONFIGURATION", error.localizedDescription, 0)
        }
    }

    public func apply(_ next: GlassOptions) throws {
        precondition(!closed, "A closed control cannot be reused")
        try next.validate()
        snapshot = nil
        if dragging || next.index != selectedIndex || !enabled(next) || next.labels.count != buttons.count { interrupt() }
        options = next
        selectedIndex = next.index
        body.isHidden = false
        body.fallbackColor = next.fallbackColor
        body.bodyTint = next.bodyTint
        body.cornerRadius = next.radius
        let style: UIUserInterfaceStyle = next.dark ? .dark : .light
        body.overrideUserInterfaceStyle = style
        lens.overrideUserInterfaceStyle = style
        lens.fallbackColor = next.selectedColor.withAlphaComponent(0.18)
        let items = next.labels
        if buttons.count != items.count {
            buttons.forEach { $0.removeFromSuperview() }
            buttons = items.indices.map { index in
                let button = GlassButton()
                button.tag = index
                if #available(iOS 14, *) {
                    button.addAction(UIAction { [weak self, weak button] _ in
                        if let button { self?.activate(button) }
                    }, for: .primaryActionTriggered)
                } else {
                    button.addTarget(self, action: #selector(activate), for: .touchUpInside)
                }
                button.addTarget(self, action: #selector(press), for: [.touchDown, .touchDragEnter])
                button.addTarget(self, action: #selector(releasePress), for: [.touchDragExit, .touchUpOutside, .touchCancel, .touchUpInside])
                addSubview(button)
                return button
            }
        }
        for (index, item) in items.enumerated() {
            let button = buttons[index]
            button.setTitle(item.text, for: .normal)
            button.setImage(item.icon?.withRenderingMode(.alwaysTemplate), for: .normal)
            button.titleLabel?.numberOfLines = 0
            button.titleLabel?.textAlignment = .center
            button.accessibilityLabel = item.text
            button.accessibilityIdentifier = accessibilityIdentifier.map { "\($0).item.\(index)" }
        }
        updateInput()
        setNeedsLayout()
    }

    @objc public func setPresented(_ visible: Bool) {
        guard presented != visible, !closed else { return }
        presented = visible
        interrupt()
        updateInput()
    }

    @objc public func clear() {
        guard options != nil else { return }
        interrupt()
        options = nil
        snapshot = nil
        body.isHidden = true
        body.active = false
        lens.isHidden = true
        lens.active = false
        isUserInteractionEnabled = false
        buttons.forEach { $0.removeFromSuperview() }
        buttons.removeAll()
        requiredHeight = 0
        lastHeight = 0
        selectedIndex = -1
        stacked = false
        report()
    }

    @objc public func close() {
        closed = true
        onEvent = nil
        clear()
    }

    public override func didMoveToWindow() {
        super.didMoveToWindow()
        if window == nil {
            interrupt()
            lastStatus = nil
            lastHeight = 0
        } else { setNeedsLayout() }
    }

    public override func traitCollectionDidChange(_ previous: UITraitCollection?) {
        super.traitCollectionDidChange(previous)
        if previous?.preferredContentSizeCategory != traitCollection.preferredContentSizeCategory {
            setNeedsLayout()
        }
    }

    private func enabled(_ o: GlassOptions) -> Bool {
        guard presented && o.active && o.enabled else { return false }
        if case let .label(label, _) = o.content { return label.enabled }
        return true
    }

    private func updateInput() {
        guard let o = options else { return }
        let active = enabled(o)
        body.active = active && !stacked
        lens.active = active && selectedIndex >= 0 && !stacked
        lens.isHidden = selectedIndex < 0 || stacked
        pan.isEnabled = lens.active
        var clickable = selectedIndex >= 0
        if case let .label(_, value) = o.content { clickable = value }
        isUserInteractionEnabled = active && clickable
        let labels = o.labels
        for button in buttons {
            button.isEnabled = active && labels[button.tag].enabled
            button.isUserInteractionEnabled = clickable
            button.accessibilityTraits = clickable ? .button : .staticText
            if !button.isEnabled { button.accessibilityTraits.insert(.notEnabled) }
        }
        updateColors()
        report()
    }

    private func updateColors() {
        guard let o = options else { return }
        for button in buttons {
            let chosen = button.tag == selectedIndex
            let color = chosen ? o.selectedColor : o.color
            button.tintColor = color
            button.setTitleColor(color, for: .normal)
            button.setTitleColor(color, for: .disabled)
            button.alpha = button.isEnabled ? 1 : 0.5
            if chosen { button.accessibilityTraits.insert(.selected) }
            else { button.accessibilityTraits.remove(.selected) }
        }
    }

    private func report() {
        guard window != nil, !closed, !reporting else { return }
        reporting = true
        DispatchQueue.main.async { [weak self] in
            guard let self else { return }
            self.reporting = false
            guard self.window != nil, !self.closed else { return }
            if self.lastStatus != self.status {
                self.lastStatus = self.status
                self.onEvent?("status", self.selectedIndex, self.status, "", 0)
            }
            if self.window != nil && !self.closed && self.requiredHeight > 0 && self.lastHeight != self.requiredHeight {
                self.lastHeight = self.requiredHeight
                self.onEvent?("layout", self.selectedIndex, self.status, "", self.requiredHeight)
            }
        }
    }

    public override func layoutSubviews() {
        super.layoutSubviews()
        guard let o = options else { return }
        let direction = effectiveUserInterfaceLayoutDirection
        if lastSize != bounds.size || lastDirection != direction { interrupt() }
        lastSize = bounds.size
        lastDirection = direction
        body.frame = bounds
        let inset: CGFloat = selectedIndex >= 0 ? 4 : 0
        let rect = bounds.insetBy(dx: inset, dy: inset)
        let width = max(0, bounds.width - inset * 2)
        let slot = width / CGFloat(max(1, buttons.count))
        let font = UIFontMetrics.default.scaledFont(for: .systemFont(ofSize: o.textSize, weight: .medium),
                                                   compatibleWith: traitCollection)
        for button in buttons { button.titleLabel?.font = font }
        let vertical = selectedIndex >= 0 && buttons.contains { $0.naturalWidth > slot }
        if vertical != stacked { interrupt(); stacked = vertical; updateInput() }
        let cellWidth = stacked ? width : slot
        let height = buttons.map { $0.minimumHeight(cellWidth) }.max() ?? 0
        let rows = CGFloat(stacked ? buttons.count : 1)
        requiredHeight = Int(ceil(height * rows + 2 * inset))
        let cellHeight = max(0, bounds.height - 2 * inset) / rows
        for button in buttons {
            let visual = direction == .rightToLeft ? buttons.count - 1 - button.tag : button.tag
            button.frame = CGRect(x: rect.minX + (stacked ? 0 : CGFloat(visual) * cellWidth),
                                  y: rect.minY + (stacked ? CGFloat(button.tag) * cellHeight : 0),
                                  width: cellWidth, height: cellHeight)
        }
        if !dragging && !lens.isHidden && buttons.indices.contains(selectedIndex) {
            lens.cornerRadius = o.radius.map { max(0, $0 - inset) }
            lens.frame = buttons[selectedIndex].frame
        }
        report()
    }

    @objc private func activate(_ sender: UIButton) {
        guard !dragging, sender.isEnabled, isUserInteractionEnabled else { return }
        if selectedIndex < 0 { onEvent?("press", -1, status, "", 0) }
        else { commit(sender.tag) }
    }

    @objc private func press(_ sender: UIButton) {
        if selectedIndex < 0 { body.setPressed(true) }
        else if sender.tag == selectedIndex { lens.setPressed(true) }
    }

    @objc private func releasePress() {
        if !dragging { lens.setPressed(false); body.setPressed(false) }
    }

    private func interrupt() {
        dragging = false
        pan.isEnabled = false
        pan.isEnabled = lens.active && !lens.isHidden
        lens.layer.removeAllAnimations()
        lens.setPressed(false, animated: false)
        body.setPressed(false, animated: false)
        if buttons.indices.contains(selectedIndex) { lens.frame = buttons[selectedIndex].frame }
    }

    private func commit(_ index: Int) {
        let previous = selectedIndex
        if buttons.indices.contains(index) && buttons[index].isEnabled { selectedIndex = index }
        updateColors()
        if !lens.isHidden {
            let frame = buttons[selectedIndex].frame
            UIView.animate(withDuration: UIAccessibility.isReduceMotionEnabled ? 0 : 0.26, delay: 0,
                           usingSpringWithDamping: 0.85, initialSpringVelocity: 0,
                           options: [.allowUserInteraction, .beginFromCurrentState]) { self.lens.frame = frame }
        }
        if previous != selectedIndex { onEvent?("change", selectedIndex, status, "", 0) }
    }

    public override func gestureRecognizerShouldBegin(_ recognizer: UIGestureRecognizer) -> Bool {
        guard recognizer === pan else { return super.gestureRecognizerShouldBegin(recognizer) }
        guard let o = options, buttons.indices.contains(selectedIndex), case let .selection(_, _, allowScroll) = o.content else { return false }
        let speed = pan.velocity(in: self)
        let p = pan.location(in: self), delta = pan.translation(in: self)
        let origin = CGPoint(x: p.x - delta.x, y: p.y - delta.y)
        let current = buttons[selectedIndex]
        let visual = lens.layer.presentation()?.frame ?? lens.frame
        return current.isEnabled && (!allowScroll || abs(speed.x) > abs(speed.y))
            && (current.frame.contains(origin) || visual.contains(origin))
    }

    @objc private func drag() {
        guard buttons.indices.contains(selectedIndex), !stacked else { return }
        let translation = pan.translation(in: self).x
        switch pan.state {
        case .began, .changed:
            if !dragging {
                dragCenter = lens.layer.presentation()?.frame.midX ?? lens.center.x
                lens.layer.removeAllAnimations()
            }
            dragging = true
            lens.setPressed(true)
            let margin = lens.bounds.width / 2 + 4
            lens.center.x = min(bounds.maxX - margin, max(bounds.minX + margin, dragCenter + translation))
        case .ended, .cancelled, .failed:
            guard dragging else { return }
            dragging = false
            releasePress()
            let position = dragCenter + translation
            let destination = buttons.min { abs($0.center.x - position) < abs($1.center.x - position) }
            commit(pan.state == .ended ? destination?.tag ?? selectedIndex : selectedIndex)
        default: break
        }
    }
}

/// Keep the icon and text in one native accessibility control at every font size.
@MainActor private final class GlassButton: UIButton {
    private var iconSide: CGFloat { currentImage == nil ? 0 : 21 }
    private var titleWidth: CGFloat { ceil(titleLabel?.intrinsicContentSize.width ?? 0) }
    var naturalWidth: CGFloat { max(titleWidth, iconSide) + 12 }

    func minimumHeight(_ width: CGFloat) -> CGFloat {
        let fitting = CGSize(width: max(1, width - 12), height: .greatestFiniteMagnitude)
        let height = titleLabel?.sizeThatFits(fitting).height ?? 0
        return max(44, ceil(height) + iconSide + 10)
    }

    override func layoutSubviews() {
        super.layoutSubviews()
        let width = max(0, bounds.width - 12)
        let height = titleLabel?.sizeThatFits(CGSize(width: max(1, width), height: .greatestFiniteMagnitude)).height ?? 0
        let top = (bounds.height - iconSide - height) / 2
        imageView?.frame = CGRect(x: (bounds.width - iconSide) / 2, y: top, width: iconSide, height: iconSide)
        imageView?.contentMode = .scaleAspectFit
        titleLabel?.frame = CGRect(x: 6, y: top + iconSide, width: width, height: height)
    }
}
