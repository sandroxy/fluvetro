import XCTest
import UIKit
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
}
