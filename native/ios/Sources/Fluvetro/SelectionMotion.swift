// Analytic motion adapted from Fluvetro's Android selector and AndroidLiquidGlass.
// Copyright 2025 Kyant, Apache-2.0. This variant works in UIKit points.
import Foundation

/// The committed choice lives on GlassControl. The lens may still be between two labels.
struct SelectionMotion {
    private var position: Spring
    private var press = Spring(0, damping: 1, stiffness: 1000)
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
    var progress: CGFloat { min(1, max(0, press.value)) }
    var scale: CGSize {
        let stretch = min(0.2, max(-0.2, speed.value * 0.075))
        let squash = min(0.2, max(-0.2, speed.value * 0.025))
        return CGSize(width: horizontal.value / (1 - stretch), height: vertical.value * (1 - squash))
    }
    var running: Bool {
        releasing || position.running || press.running || horizontal.running || vertical.running || speed.running
    }

    mutating func hold(at target: CGFloat) {
        held = true
        releasing = false
        position.target = min(intervals, max(0, target))
        horizontal.target = expansion
        vertical.target = expansion
        press.target = 1
    }

    mutating func settle(at target: CGFloat) {
        held = false
        position.target = target
        speed.target = 0
        releasing = true
    }

    mutating func advance(_ seconds: CGFloat) {
        position.advance(seconds)
        if held { speed.target = position.velocity / intervals }
        speed.advance(seconds)
        if releasing && abs(position.value - position.target) < intervals * 0.025 {
            releasing = false
            horizontal.target = 1
            vertical.target = 1
            press.target = 0
        }
        press.advance(seconds)
        horizontal.advance(seconds)
        vertical.advance(seconds)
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
}
