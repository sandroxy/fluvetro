import XCTest
import UIKit
import Metal
@testable import Fluvetro

final class GlassControlTests: XCTestCase {
    private let fields = ##""source":"scene","dark":false,"baseColor":"#FFFFFF","fallbackColor":"#FFFFFF","color":"#000000","selectedColor":"#0000FF""##

    @MainActor func testSnapshotValidationAndReplay() throws {
        let view = GlassControl(frame: CGRect(x: 0, y: 0, width: 340, height: 64))
        let input = "{\(fields)," + ##""items":["A","B"],"selected":0}"##
        let invalid = [##""selected":true,"items":["A","B"]"##, ##""selected":2,"items":["A","B"]"##,
                       ##""textSize":false"##, ##""clickable":true"##, ##""darkMode":true"##, ##""label":null"##,
                       ##""bodyTint":"#xyz""##, ##""label":{"text":"A","icon":"missing-test-icon"}"##]
        var events = [String]()
        view.onEvent = { kind, _, _, _, _ in events.append(kind) }
        view.configure(input)
        view.layoutIfNeeded()
        for suffix in invalid { view.configure("{\(fields),\(suffix)}") }
        XCTAssertEqual(events, Array(repeating: "error", count: invalid.count))
        XCTAssertEqual(view.selectedIndex, 0)
        let button = try XCTUnwrap(view.subviews.compactMap { $0 as? UIButton }.last)
        button.sendActions(for: .primaryActionTriggered)
        button.sendActions(for: .primaryActionTriggered)
        XCTAssertEqual(events.filter { $0 == "change" }.count, 1)
        XCTAssertEqual(view.selectedIndex, 1)
        view.configure(input)
        XCTAssertEqual(view.selectedIndex, 0)
        view.setPresented(false)
        button.sendActions(for: .primaryActionTriggered)
        XCTAssertEqual(view.selectedIndex, 0)
        view.close()
        XCTAssertEqual(view.status, "CLOSED")
        XCTAssertNil(view.onEvent)
    }

    @MainActor func testBoundariesAndItemState() throws {
        let view = GlassControl(frame: CGRect(x: 0, y: 0, width: 90, height: 52))
        let items = [GlassLabel("First option"), GlassLabel("Second option", enabled: false)]
        var options = GlassOptions(.selection(items, selected: 0), dark: true, color: .white,
                                   selectedColor: .yellow, fallbackColor: .black)
        try view.apply(options)
        view.layoutIfNeeded()
        XCTAssertGreaterThanOrEqual(view.requiredHeight, 96)
        let buttons = view.subviews.compactMap { $0 as? UIButton }
        XCTAssertFalse(buttons[1].isEnabled)
        XCTAssertTrue(buttons[0].accessibilityTraits.contains(.selected))
        view.frame.size.width = 700
        view.layoutIfNeeded()
        XCTAssertLessThan(view.requiredHeight, 96)
        options.radius = .infinity
        XCTAssertThrowsError(try view.apply(options))
        XCTAssertEqual(view.selectedIndex, 0)
        view.clear()
        XCTAssertEqual(view.status, "NOT_READY")
        XCTAssertEqual(view.requiredHeight, 0)
        XCTAssertEqual(view.selectedIndex, -1)
    }

    @MainActor func testReleaseAtEachBoundaryRoundsInLogicalOrder() throws {
        let view = GlassControl(frame: CGRect(x: 0, y: 0, width: 384, height: 62))
        let labels = ["A", "B", "C", "D"].map { GlassLabel($0) }
        try view.apply(GlassOptions(.selection(labels, selected: 0), dark: false, color: .black,
                                    selectedColor: .blue, fallbackColor: .white))
        for direction in [UISemanticContentAttribute.forceLeftToRight, .forceRightToLeft] {
            view.semanticContentAttribute = direction
            view.setNeedsLayout()
            view.layoutIfNeeded()
            let rtl = direction == .forceRightToLeft
            let step: CGFloat = rtl ? -0.25 : 0.25
            for index in 0..<3 {
                let midpoint = CGFloat(4 + (rtl ? 3 - index : index + 1) * 94)
                XCTAssertEqual(view.releaseIndex(at: midpoint - step), index)
                XCTAssertEqual(view.releaseIndex(at: midpoint), index + 1)
                XCTAssertEqual(view.releaseIndex(at: midpoint + step), index + 1)
            }
        }
        XCTAssertEqual(view.selectedIndex, 0)
    }

    @MainActor func testDragReleaseUsesControlBoundsOrActualItemFrame() throws {
        let view = GlassControl(frame: CGRect(x: 0, y: 0, width: 384, height: 62))
        let labels = ["A", "B", "C", "D"].map { GlassLabel($0) }
        var options = GlassOptions(.selection(labels, selected: 0), dark: false, color: .black,
                                   selectedColor: .blue, fallbackColor: .white)
        XCTAssertEqual(options.dragReleasePolicy, .preview)
        for direction in [UISemanticContentAttribute.forceLeftToRight, .forceRightToLeft] {
            view.semanticContentAttribute = direction
            let rtl = direction == .forceRightToLeft
            let target: CGFloat = rtl ? 239 : 145
            let overThird = CGPoint(x: rtl ? 185 : 199, y: 31)
            let outside = [CGPoint(x: target, y: -1), CGPoint(x: target, y: 62),
                           CGPoint(x: -1, y: 31), CGPoint(x: 384, y: 31)]
            for policy in [GlassOptions.DragReleasePolicy.preview, .inside, .hitItem] {
                options.dragReleasePolicy = policy
                try view.apply(options)
                view.setNeedsLayout()
                view.layoutIfNeeded()
                for point in outside {
                    XCTAssertEqual(view.releaseIndex(at: point, previewCenter: target), policy == .preview ? 1 : 0)
                }
                for point in [CGPoint(x: target, y: 0), CGPoint(x: target, y: 58), CGPoint(x: 382, y: 31)] {
                    XCTAssertEqual(view.releaseIndex(at: point, previewCenter: target), policy == .hitItem ? 0 : 1)
                }
                XCTAssertEqual(view.releaseIndex(at: CGPoint(x: target, y: 4), previewCenter: target), 1)
                XCTAssertEqual(view.releaseIndex(at: overThird, previewCenter: target), policy == .hitItem ? 2 : 1)
                let edge = CGPoint(x: 192, y: 31)
                XCTAssertEqual(view.releaseIndex(at: edge, previewCenter: target), policy == .hitItem && !rtl ? 2 : 1)
            }
        }
        options.content = .surface
        XCTAssertThrowsError(try view.apply(options))
        XCTAssertEqual(view.selectedIndex, 0)
    }

    @MainActor func testDragReleaseSnapshotValidationAndDefaultRestoration() throws {
        let view = GlassControl(frame: CGRect(x: 0, y: 0, width: 384, height: 62))
        let selection = "{\(fields)," + ##""items":["A","B"],"selected":0"##
        var errors = 0
        view.onEvent = { kind, _, _, _, _ in if kind == "error" { errors += 1 } }
        let point = CGPoint(x: 300, y: 2)
        for policy in ["preview", "inside", "hitItem"] {
            view.configure(selection + ",\"dragReleasePolicy\":\"\(policy)\"}")
            view.layoutIfNeeded()
            XCTAssertEqual(view.releaseIndex(at: point, previewCenter: 290), policy == "hitItem" ? 0 : 1)
        }
        XCTAssertEqual(errors, 0)
        for raw in ["true", "null", "\"hititem\""] {
            view.configure(selection + ",\"dragReleasePolicy\":\(raw)}")
        }
        view.configure("{\(fields),\"label\":\"Open\",\"dragReleasePolicy\":\"preview\"}")
        XCTAssertEqual(errors, 4)
        XCTAssertEqual(view.releaseIndex(at: point, previewCenter: 290), 0)
        view.configure(selection + "}")
        XCTAssertEqual(view.releaseIndex(at: CGPoint(x: 300, y: -1), previewCenter: 290), 1)
    }

    @MainActor func testViewHierarchyAndSystemFallback() async throws {
        let window = UIWindow(frame: CGRect(x: 0, y: 0, width: 350, height: 600))
        window.rootViewController = UIViewController()
        window.isHidden = false
        defer { window.isHidden = true }
        let view = GlassControl(frame: CGRect(x: 12, y: 20, width: 240, height: 64))
        window.rootViewController?.view.addSubview(view)
        var statuses = [String]()
        view.onEvent = { kind, _, status, _, _ in if kind == "status" { statuses.append(status) } }
        view.configure("{\(fields)," + ##""label":"Open","bodyTint":"#33FAFAFA"}"##)
        view.layoutIfNeeded()
        if UIAccessibility.isReduceTransparencyEnabled { XCTAssertEqual(view.status, "POLICY_RESTRICTED") }
        else if #available(iOS 26, *) { XCTAssertEqual(view.status, "RENDERED") }
        else { XCTAssertEqual(view.status, "UNSUPPORTED") }
        view.setPresented(false)
        XCTAssertEqual(view.status, "DISABLED")
        view.clear()
        view.clear()
        await Task.yield()
        XCTAssertEqual(statuses, ["NOT_READY"])
        let child = UIButton(type: .system)
        let surface = GlassSurface(frame: view.frame)
        child.frame = surface.bounds
        surface.contentView.addSubview(child)
        window.addSubview(surface)
        surface.layoutIfNeeded()
        surface.setPressed(true)
        XCTAssertTrue(surface.hitTest(CGPoint(x: 10, y: 10), with: nil) === child)
        surface.removeFromSuperview()
        XCTAssertEqual(surface.status, "NOT_READY")
    }

    @MainActor private func foregroundScene() async throws -> UIWindowScene {
        // Hosted XCTest can start before UIKit has activated the first scene.
        func active() -> UIWindowScene? {
            UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
                .first { $0.activationState == .foregroundActive }
        }
        for _ in 0..<100 {
            if let scene = active() { return scene }
            try await Task.sleep(nanoseconds: 20_000_000)
        }
        return try XCTUnwrap(active())
    }

    @MainActor func testPreviewKeepsNativeControlsAndRestoresThemOnInterruption() async throws {
        guard #available(iOS 26, *), !UIAccessibility.isReduceMotionEnabled,
              !UIAccessibility.isReduceTransparencyEnabled else {
            throw XCTSkip("This test needs the animated system glass mode")
        }
        let scene = try await foregroundScene()
        let window = UIWindow(windowScene: scene)
        let root = UIViewController()
        window.rootViewController = root
        window.isHidden = false
        defer { window.isHidden = true }
        let view = GlassControl(frame: CGRect(x: 16, y: 100, width: 382, height: 62))
        root.view.addSubview(view)
        let items = ["Feed", "Tones", "Actions", "Details"].enumerated().map { index, title in
            GlassLabel(title, icon: UIImage(systemName: "star.fill"), enabled: index != 2)
        }
        var options = GlassOptions(.selection(items, selected: 0), dark: false,
                                   color: .clear, selectedColor: .blue, fallbackColor: .white)
        try view.apply(options)
        view.layoutIfNeeded()
        let buttons = view.subviews.compactMap { $0 as? UIButton }
        let first = try XCTUnwrap(buttons.first)
        let mask = SelectionPreview.labelMask(control: view, buttons: buttons, scale: 2)
        options.color = .black
        options.selectedColor = .clear
        try view.apply(options)
        view.layoutIfNeeded()
        let recolored = SelectionPreview.labelMask(control: view, buttons: buttons, scale: 2)
        XCTAssertEqual(try XCTUnwrap(mask.pngData()), try XCTUnwrap(recolored.pngData()))
        options.color = UIColor.red.withAlphaComponent(0.4)
        options.selectedColor = UIColor.blue.withAlphaComponent(0.6)
        try view.apply(options)
        view.layoutIfNeeded()
        let translucent = SelectionPreview.labelMask(control: view, buttons: buttons, scale: 2)
        XCTAssertEqual(try XCTUnwrap(mask.pngData()), try XCTUnwrap(translucent.pngData()))
        XCTAssertFalse(buttons[2].isEnabled)
        XCTAssertEqual(view.status, "RENDERED")
        let surface = try XCTUnwrap(view.subviews.compactMap { $0 as? GlassSurface }.first)
        let group = try XCTUnwrap(surface.subviews.flatMap { $0.subviews }
            .compactMap { $0 as? UIVisualEffectView }.first { $0.effect is UIGlassContainerEffect })
        let shapes = group.contentView.subviews.compactMap { $0 as? UIVisualEffectView }
            .filter { $0.effect is UIGlassEffect }
        XCTAssertEqual(shapes.count, 2)
        XCTAssertEqual(shapes.filter { !$0.isHidden }.count, 1)
        let contour = try XCTUnwrap(shapes.first { $0.isHidden })
        first.sendActions(for: .touchDown)
        let preview = try XCTUnwrap(view.subviews.compactMap { $0 as? SelectionPreview }.first)
        preview.drag(by: first.bounds.width * 1.5)
        try await Task.sleep(nanoseconds: 950_000_000)
        XCTAssertFalse(preview.updating)
        XCTAssertFalse(contour.isHidden)
        // The panel shifts and expands under the lens. Its contour must still
        // meet the refracted content on both sides of the original bar edge.
        let lens = try XCTUnwrap(view.subviews.compactMap { $0 as? SelectionLens }.first)
        let expected = lens.convert(lens.bounds, to: view)
        let actual = contour.convert(contour.bounds, to: view)
        XCTAssertLessThan(actual.minY, view.bounds.minY)
        XCTAssertGreaterThan(actual.maxY, view.bounds.maxY)
        XCTAssertEqual(actual.midX, expected.midX, accuracy: 0.01)
        XCTAssertEqual(actual.midY, expected.midY, accuracy: 0.01)
        XCTAssertEqual(actual.width, expected.width, accuracy: 0.01)
        XCTAssertEqual(actual.height, expected.height, accuracy: 0.01)
        XCTAssertTrue(buttons.allSatisfy { $0.layer.mask != nil })
        XCTAssertTrue(view.hitTest(first.center, with: nil) === first)
        XCTAssertTrue(first.accessibilityTraits.contains(.selected))
        view.setPresented(false)
        XCTAssertNil(group.superview)
        XCTAssertEqual(view.status, "DISABLED")
        XCTAssertEqual(view.selectedIndex, 0)
        XCTAssertFalse(view.subviews.contains { $0 is SelectionPreview })
        XCTAssertTrue(buttons.allSatisfy { $0.layer.mask == nil })
        view.setPresented(true)
        first.sendActions(for: .touchDown)
        first.sendActions(for: .touchCancel)
        try await Task.sleep(nanoseconds: 800_000_000)
        XCTAssertFalse(view.subviews.contains { $0 is SelectionPreview })
        XCTAssertTrue(buttons.allSatisfy { $0.layer.mask == nil })
        XCTAssertEqual(view.status, "RENDERED")
    }

    @MainActor func testRetargetAndReflowKeepCommittedSelectionAndAccessibility() async throws {
        guard #available(iOS 26, *), !UIAccessibility.isReduceMotionEnabled,
              !UIAccessibility.isReduceTransparencyEnabled else {
            throw XCTSkip("This test needs the animated system glass mode")
        }
        let scene = try await foregroundScene()
        let window = UIWindow(windowScene: scene)
        let root = UIViewController()
        window.rootViewController = root
        window.isHidden = false
        defer { window.isHidden = true }
        let view = GlassControl(frame: CGRect(x: 10, y: 120, width: 340, height: 60))
        view.semanticContentAttribute = .forceRightToLeft
        root.view.addSubview(view)
        let items = [GlassLabel("First"), GlassLabel("Second", enabled: false), GlassLabel("Third")]
        var options = GlassOptions(.selection(items, selected: 0), dark: true, color: .white,
                                   selectedColor: .yellow, fallbackColor: .black)
        options.radius = 12
        try view.apply(options)
        view.layoutIfNeeded()
        let buttons = view.subviews.compactMap { $0 as? UIButton }
        XCTAssertGreaterThan(buttons[0].center.x, buttons[2].center.x)
        var changes = [Int]()
        view.onEvent = { kind, index, _, _, _ in if kind == "change" { changes.append(index) } }
        buttons[1].sendActions(for: .primaryActionTriggered)
        XCTAssertTrue(changes.isEmpty)
        buttons[2].sendActions(for: .primaryActionTriggered)
        buttons[2].sendActions(for: .primaryActionTriggered)
        let preview = try XCTUnwrap(view.subviews.compactMap { $0 as? SelectionPreview }.first)
        XCTAssertEqual(changes, [2])
        XCTAssertTrue(buttons[2].accessibilityTraits.contains(.selected))
        try await Task.sleep(nanoseconds: 70_000_000)
        try view.apply(options)
        XCTAssertEqual(view.selectedIndex, 0)
        XCTAssertEqual(preview.targetCenter, buttons[0].center.x, accuracy: 0.01)
        XCTAssertEqual(changes, [2])
        XCTAssertTrue(buttons[0].accessibilityTraits.contains(.selected))
        root.traitOverrides.preferredContentSizeCategory = .accessibilityExtraExtraExtraLarge
        view.frame.size.width = 190
        view.setNeedsLayout()
        view.layoutIfNeeded()
        XCTAssertEqual(view.status, "UNSUPPORTED")
        XCTAssertGreaterThanOrEqual(view.requiredHeight, 3 * 44 + 8)
        XCTAssertTrue(buttons.allSatisfy { $0.layer.mask == nil })
        XCTAssertFalse(preview.updating)
        XCTAssertNil(preview.superview)
        buttons[2].sendActions(for: .primaryActionTriggered)
        XCTAssertEqual(changes, [2, 2])
        root.traitOverrides.preferredContentSizeCategory = .large
        view.frame.size.width = 340
        view.setNeedsLayout()
        view.layoutIfNeeded()
        XCTAssertEqual(view.status, "RENDERED")
        XCTAssertEqual(view.selectedIndex, 2)
        view.removeFromSuperview()
        XCTAssertEqual(view.status, "NOT_READY")
    }

    @MainActor func testRestingSelectionUsesTheSameShadeAsTheLastFrame() async throws {
        let scene = try await foregroundScene()
        let window = UIWindow(windowScene: scene)
        window.rootViewController = UIViewController()
        window.isHidden = false
        defer { window.isHidden = true }
        let lens = SelectionLens(frame: CGRect(x: 0, y: 0, width: 92, height: 54))
        window.addSubview(lens)
        for dark in [false, true] {
            lens.overrideUserInterfaceStyle = dark ? .dark : .light
            lens.layoutIfNeeded()
            XCTAssertEqual(lens.traitCollection.userInterfaceStyle, dark ? .dark : .light)
            lens.pressure = 1
            XCTAssertEqual(lens.backgroundColor, .clear)
            lens.pressure = 0
            lens.pressure = nil
            let opacity = SelectionInk.Lighting(dark: dark).restingOpacity
            XCTAssertEqual(lens.backgroundColor, UIColor.black.withAlphaComponent(CGFloat(opacity)))
        }
    }

    func testHeldLensRefractsPanelAndBothLabels() throws {
        let gpu = try SelectionInk.shared.get()
        let width = 384, height = 62
        let descriptor = MTLTextureDescriptor.texture2DDescriptor(pixelFormat: .bgra8Unorm,
            width: width, height: height, mipmapped: false)
        descriptor.usage = [.shaderRead, .renderTarget]
        descriptor.storageMode = .shared
        let labels = try XCTUnwrap(gpu.device.makeTexture(descriptor: descriptor))
        let result = try XCTUnwrap(gpu.device.makeTexture(descriptor: descriptor))
        var pixels = [UInt8](repeating: 0, count: width * height * 4)
        let centers = [51, 145, 239, 333]
        for center in centers {
            for x in center-12..<center+12 {
                for y in 15..<47 { pixels[4 * (y * width + x) + 3] = 255 }
            }
        }
        let region = MTLRegionMake2D(0, 0, width, height)
        pixels.withUnsafeBytes { labels.replace(region: region, mipmapLevel: 0, withBytes: $0.baseAddress!,
                                               bytesPerRow: width * 4) }
        func draw(dark: Bool, pressure: Float = 1, center: Float = 192) throws {
            let scale = 1 + pressure * (22.0 / 54)
            let frame = SelectionInk.Frame(viewport: [384, 62, 0, 0], slot: [94, 54, 27, pressure],
                                           lens: [center, 31, scale, scale], panel: [0, 31, pressure],
                                           lighting: .init(dark: dark), normal: [0, 0, 0, 1],
                                           selected: [0, 0, 1, 1], neutral: [1, 1, 1, 0.4])
            let command = try gpu.draw(frame, coverage: labels, into: result)
            command.commit()
            command.waitUntilCompleted()
            XCTAssertEqual(command.status, .completed)
            pixels.withUnsafeMutableBytes { result.getBytes($0.baseAddress!, bytesPerRow: width * 4,
                                                            from: region, mipmapLevel: 0) }
        }
        try draw(dark: false)
        func pixel(_ x: Int, _ y: Int) -> [UInt8] {
            let i = (y * width + x) * 4
            return Array(pixels[i..<(i + 4)])
        }
        XCTAssertEqual(pixel(51, 31), [0, 0, 0, 255])
        // At the center of the lens the two refracted gaps are more transparent
        // than the inset panel. Neither the ordinary bar nor its ink gets these holes.
        for y in [0, height - 1] {
            XCTAssertLessThan(pixel(192, y)[3], 56)
            XCTAssertGreaterThan(pixel(270, y)[3], 92)
            XCTAssertGreaterThan(pixel(192, y == 0 ? 7 : height - 8)[3], 130)
        }
        XCTAssertGreaterThan(pixel(192, 31)[3], 140)
        // Both choices use the accent, including pixels just outside the original glyphs.
        for x in [145, 158, 225, 239] { XCTAssertGreaterThan(pixel(x, 31)[0], 230) }
        for range in [125..<150, 234..<259] {
            let split = range.contains { x in
                (6..<56).contains { y in
                    let sample = pixel(x, y)
                    return abs(Int(sample[1]) - Int(sample[2])) > 30
                }
            }
            XCTAssertTrue(split, "Missing channel separation on the lens rim")
        }
        // Isolate illumination by keeping the input tint and label mask identical.
        let litPanel = pixel(192, 31)[0]
        let litRim = pixel(126, 31)[2]
        try draw(dark: true)
        XCTAssertLessThan(pixel(192, 31)[0], litPanel)
        XCTAssertGreaterThan(pixel(192, 31)[0], 102)
        XCTAssertLessThan(pixel(126, 31)[2], litRim)
        for y in [0, height - 1] { XCTAssertLessThan(pixel(192, y)[3], 56) }
        for x in [145, 158, 225, 239] { XCTAssertGreaterThan(pixel(x, 31)[0], 230) }
        // The shade should darken the fill, never the glyph handing off to UIKit.
        for dark in [false, true] {
            try draw(dark: dark, pressure: 0.5, center: 145)
            XCTAssertGreaterThan(pixel(145, 31)[0], 248)
            try draw(dark: dark, pressure: 0, center: 145)
            XCTAssertEqual(pixel(145, 31), [255, 0, 0, 255])
            XCTAssertEqual(Int(pixel(170, 31)[0]), dark ? 51 : 92, accuracy: 1)
        }
    }

    func testLensHoldsAcrossLabelsAndSettlesWithoutAnIdleClock() {
        var motion = SelectionMotion(position: 0, count: 4, slotHeight: 54)
        motion.drag(by: 141, slotWidth: 94)
        for _ in 0..<120 { motion.advance(1.0 / 60) }
        XCTAssertFalse(motion.running)
        XCTAssertTrue(motion.held)
        XCTAssertEqual(motion.offset, 1.5, accuracy: 0.001)
        XCTAssertEqual(motion.progress, 1)
        XCTAssertEqual(motion.glow, 1)
        XCTAssertGreaterThan(motion.panelOffset(width: 384), 1)
        XCTAssertLessThan(motion.panelOffset(width: 384), 4)
        XCTAssertEqual(motion.scale.width, 76.0 / 54, accuracy: 0.001)
        XCTAssertEqual(motion.scale.height, motion.scale.width)
        motion.settle(at: 2)
        motion.advance(1.0 / 60)
        XCTAssertEqual(motion.progress, 1)
        motion.hold(at: -1)
        for _ in 0..<120 { motion.advance(1.0 / 60) }
        XCTAssertEqual(motion.offset, 0)
        motion.settle(at: 0)
        for _ in 0..<120 { motion.advance(1.0 / 60) }
        XCTAssertFalse(motion.running)
        XCTAssertFalse(motion.held)
        XCTAssertEqual(motion.glow, 0)
        XCTAssertEqual(motion.panelOffset(width: 384), 0)
        XCTAssertEqual(motion.progress, 0)
        XCTAssertEqual(motion.scale.width, 1)
        XCTAssertEqual(motion.scale.height, 1)
    }

    func testOvershootDoesNotCreateADeadZoneWhenReversing() {
        var motion = SelectionMotion(position: 1, count: 3, slotHeight: 44)
        motion.drag(by: -210, slotWidth: 72)
        XCTAssertEqual(motion.target, 0)
        motion.drag(by: 38, slotWidth: 72)
        XCTAssertEqual(motion.target, 38.0 / 72, accuracy: 0.001)
        XCTAssertLessThan(motion.panelOffset(width: 224), 0)
        motion.drag(by: 800, slotWidth: 72)
        XCTAssertEqual(motion.target, 2)
        XCTAssertEqual(motion.panelOffset(width: 224), 4, accuracy: 0.001)
        motion.settle(at: 1)
        for _ in 0..<180 { motion.advance(1.0 / 120) }
        XCTAssertFalse(motion.running)
        XCTAssertEqual(motion.offset, 1)
        XCTAssertEqual(motion.panelOffset(width: 224), 0)
    }

    func testSharedPressResponseAndInterruptedRelease() {
        var motion = PressMotion()
        motion.setPressed(true)
        motion.advance(1.0 / 60)
        XCTAssertGreaterThan(motion.progress, 0)
        XCTAssertLessThan(motion.progress, 1)
        for _ in 0..<120 { motion.advance(1.0 / 60) }
        XCTAssertFalse(motion.running)
        XCTAssertEqual(motion.progress, 1)
        XCTAssertEqual(motion.glow, 1)
        motion.setPressed(false)
        motion.advance(1.0 / 60)
        XCTAssertTrue(motion.running)
        motion.setPressed(false, animated: false)
        XCTAssertFalse(motion.running)
        XCTAssertEqual(motion.progress, 0)
        XCTAssertEqual(motion.glow, 0)
    }
}
