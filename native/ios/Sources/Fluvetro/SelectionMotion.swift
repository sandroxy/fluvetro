// Analytic motion adapted from Fluvetro's Android selector and AndroidLiquidGlass.
// Copyright 2025 Kyant, Apache-2.0. This variant works in UIKit points.
import Foundation

/// The committed choice lives on GlassControl. The lens may still be between two labels.
struct SelectionMotion {
    private var position: Spring
    private var interaction = PressMotion()
    private var panel = Spring(0, damping: 1, stiffness: 300, threshold: 0.5)
    private var horizontal = Spring(1, damping: 0.6, stiffness: 250)
    private var vertical = Spring(1, damping: 0.7, stiffness: 250)
    private var speed = Spring(0, damping: 0.5, stiffness: 300, threshold: 0.01)
    private let intervals: CGFloat
    private let expansion: CGFloat
    private(set) var held = true
    private var releasing = false

    init(position: CGFloat, count: Int, slotHeight: CGFloat) {
        self.position = Spring(position, damping: 1, stiffness: 1000)
        intervals = CGFloat(count - 1)
        expansion = (slotHeight + 22) / slotHeight
        hold(at: position)
    }

    var offset: CGFloat { position.value }
    var progress: CGFloat { interaction.progress }
    var glow: CGFloat { interaction.glow }
    var target: CGFloat { position.target }

    /// The panel follows the finger by at most four points. Invert the time coordinate
    /// of the same cubic ease-out curve (0, 0, 0.58, 1) used by the Android selector.
    func panelOffset(width: CGFloat) -> CGFloat {
        guard width > 0, panel.value != 0 else { return 0 }
        let x = min(1, abs(panel.value) / width)
        var lower: CGFloat = 0, upper: CGFloat = 1
        for _ in 0..<12 {
            let t = (lower + upper) / 2
            if t * t * (1.74 - 0.74 * t) < x { lower = t } else { upper = t }
        }
        let t = (lower + upper) / 2
        return (panel.value < 0 ? -4 : 4) * t * t * (3 - 2 * t)
    }

    var scale: CGSize {
        let stretch = min(0.2, max(-0.2, speed.value * 0.075))
        let squash = min(0.2, max(-0.2, speed.value * 0.025))
        return CGSize(width: horizontal.value / (1 - stretch), height: vertical.value * (1 - squash))
    }
    var running: Bool {
        releasing || position.running || interaction.running || panel.running || horizontal.running || vertical.running || speed.running
    }

    mutating func hold(at target: CGFloat) {
        held = true
        releasing = false
        position.target = min(intervals, max(0, target))
        horizontal.target = expansion
        vertical.target = expansion
        interaction.setPressed(true)
    }

    mutating func drag(by delta: CGFloat, slotWidth: CGFloat) {
        guard held, slotWidth > 0 else { return }
        position.target = min(intervals, max(0, position.target + delta / slotWidth))
        panel.snap(panel.value + delta)
    }

    mutating func settle(at target: CGFloat) {
        held = false
        position.target = min(intervals, max(0, target))
        panel.target = 0
        horizontal.target = expansion
        vertical.target = expansion
        interaction.setPressed(true, illuminated: false)
        speed.target = 0
        releasing = true
    }

    mutating func advance(_ seconds: CGFloat) {
        position.advance(seconds)
        if held { speed.target = position.velocity / intervals }
        speed.advance(seconds)
        panel.advance(seconds)
        if releasing && abs(position.value - position.target) < intervals * 0.025 {
            releasing = false
            horizontal.target = 1
            vertical.target = 1
            interaction.setPressed(false)
        }
        interaction.advance(seconds)
        horizontal.advance(seconds)
        vertical.advance(seconds)
    }
}

/// Ordinary surfaces and moving lenses share the pressure and illumination response.
/// The light fades on release even while the lens is still travelling.
struct PressMotion {
    private var pressure = Spring(0, damping: 1, stiffness: 1000)
    private var light = Spring(0, damping: 0.5, stiffness: 300)
    var progress: CGFloat { min(1, max(0, pressure.value)) }
    var glow: CGFloat { max(0, light.value) }
    var running: Bool { pressure.running || light.running }

    mutating func setPressed(_ pressed: Bool, illuminated: Bool = true, animated: Bool = true) {
        pressure.target = pressed ? 1 : 0
        light.target = pressed && illuminated ? 1 : 0
        if !animated {
            pressure.snap(pressure.target)
            light.snap(light.target)
        }
    }

    mutating func advance(_ seconds: CGFloat) {
        pressure.advance(seconds)
        light.advance(seconds)
    }
}

private struct Spring {
    var value: CGFloat
    var target: CGFloat
    var velocity: CGFloat = 0
    let damping, stiffness, threshold: CGFloat

    init(_ value: CGFloat, damping: CGFloat, stiffness: CGFloat, threshold: CGFloat = 0.001) {
        self.value = value
        target = value
        self.damping = damping
        self.stiffness = stiffness
        self.threshold = threshold
    }

    var running: Bool { abs(value - target) > threshold || abs(velocity) > threshold * 62.5 }

    mutating func snap(_ next: CGFloat) {
        value = next
        target = next
        velocity = 0
    }

    mutating func advance(_ seconds: CGFloat) {
        let displacement = value - target
        let frequency = sqrt(stiffness)
        let decay = damping * frequency
        let envelope = exp(-decay * seconds)
        if damping < 1 {
            let w = frequency * sqrt(1 - damping * damping)
            let coefficient = (velocity + decay * displacement) / w
            let c = cos(w * seconds), s = sin(w * seconds)
            let wave = displacement * c + coefficient * s
            value = target + envelope * wave
            velocity = envelope * (w * (coefficient * c - displacement * s) - decay * wave)
        } else {
            let coefficient = velocity + decay * displacement
            let wave = displacement + coefficient * seconds
            value = target + wave * envelope
            velocity = (coefficient - decay * wave) * envelope
        }
        if !running { value = target; velocity = 0 }
    }
}
