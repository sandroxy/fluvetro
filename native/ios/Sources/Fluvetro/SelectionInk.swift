import Foundation
import Metal

/// Draws the selector's own tint, lighting and glyphs. UIKit supplies the live backdrop.
final class SelectionInk {
    /// UIKit already reflects the live scene at the outer edge. In dark appearance
    /// the synthetic light contributes less there than on the refracted inner edge.
    /// The resting opacity is shared with the native view for the handoff on release.
    struct Lighting {
        let restingOpacity: Float
        let press: Float
        let inset: Float
        let rim: Float

        init(dark: Bool) {
            restingOpacity = dark ? 0.5 : 0.1
            press = dark ? 0.6 : 1
            inset = dark ? 0.45 : 1
            rim = dark ? 0.14 : 1
        }
    }

    struct Frame {
        // All positions and distances are in points, independent of the render target scale.
        var viewport: SIMD4<Float>   // control width, height, horizontal and vertical padding
        var slot: SIMD4<Float>       // width, height, corner radius, pressure
        var lens: SIMD4<Float>       // center x, center y, horizontal and vertical scale
        var panel: SIMD3<Float>      // horizontal displacement, radius, glow
        let lighting: Lighting
        var normal: SIMD4<Float>
        var selected: SIMD4<Float>
        var neutral: SIMD4<Float>
    }

    static let shared = Result { try SelectionInk() }
    let device: MTLDevice
    private let queue: MTLCommandQueue
    private let pipeline: MTLRenderPipelineState

    enum Failure: String, LocalizedError {
        case unavailable = "The selection lens needs a Metal command queue."
        case functions = "The selection lens shader entry points are missing."
        case frame = "The selection lens could not encode its foreground."
        case drawable = "The selection lens could not acquire a drawable."
        case coverage = "The label coverage exceeds the texture budget or cannot be rendered."
        case color = "The selection lens requires RGB-compatible colors."

        var errorDescription: String? { rawValue }
    }

    private init() throws {
        guard let gpu = MTLCreateSystemDefaultDevice(), let commands = gpu.makeCommandQueue() else {
            throw Failure.unavailable
        }
        device = gpu
        queue = commands
        let library = try gpu.makeLibrary(source: Self.source, options: nil)
        let descriptor = MTLRenderPipelineDescriptor()
        descriptor.vertexFunction = library.makeFunction(name: "inkVertex")
        descriptor.fragmentFunction = library.makeFunction(name: "ink")
        guard descriptor.vertexFunction != nil, descriptor.fragmentFunction != nil else { throw Failure.functions }
        descriptor.colorAttachments[0].pixelFormat = .bgra8Unorm
        pipeline = try gpu.makeRenderPipelineState(descriptor: descriptor)
    }

    func draw(_ frame: Frame, coverage: MTLTexture, into target: MTLTexture) throws -> MTLCommandBuffer {
        let pass = MTLRenderPassDescriptor()
        pass.colorAttachments[0].texture = target
        pass.colorAttachments[0].loadAction = .dontCare
        pass.colorAttachments[0].storeAction = .store
        guard let command = queue.makeCommandBuffer(), let encoder = command.makeRenderCommandEncoder(descriptor: pass)
        else { throw Failure.frame }
        encoder.setRenderPipelineState(pipeline)
        var parameters = frame
        encoder.setFragmentBytes(&parameters, length: MemoryLayout<Frame>.stride, index: 0)
        encoder.setFragmentTexture(coverage, index: 0)
        encoder.drawPrimitives(type: .triangle, vertexStart: 0, vertexCount: 3)
        encoder.endEncoding()
        return command
    }

    // Metal adaptation of AndroidLiquidGlass's dispersion program (Copyright 2025 Kyant,
    // Apache-2.0). The signed distance, circle map and seven weights mirror OpticalPrograms.
    // The inset surface and its ink are sampled together, with per-channel coverage over UIKit.
    private static let source = """
    #include <metal_stdlib>
    using namespace metal;
    struct Lighting { float restingOpacity, press, inset, rim; };
    struct Frame {
        float4 viewport, slot, lens;
        float3 panel;
        Lighting lighting;
        float4 normal, selected, neutral;
    };
    struct Vertex { float4 position [[position]]; float2 uv; };
    vertex Vertex inkVertex(uint id [[vertex_id]]) {
        float2 point = float2((id << 1) & 2, id & 2);
        return {float4(point * float2(2, -2) + float2(-1, 1), 0, 1), point};
    }
    float alphaAt(texture2d<float> labels, float2 point, constant Frame &f, float scale) {
        constexpr sampler linearSampler(coord::normalized, address::clamp_to_zero, filter::linear);
        // Each label grows around its own center. Adjacent labels can both intersect one lens.
        float index = clamp(floor((point.x - 4) / f.slot.x), 0.0f,
                            round((f.viewport.x - 8) / f.slot.x) - 1);
        float2 center = float2(4 + (index + .5) * f.slot.x, f.viewport.y * .5);
        return labels.sample(linearSampler, (center + (point - center) / scale) / f.viewport.xy).a;
    }
    float distanceToPanel(float2 p, float2 halfSize, float radius) {
        float2 q = abs(p) - halfSize + radius;
        return length(max(q, 0.0f)) + min(max(q.x, q.y), 0.0f) - radius;
    }
    float2 gradient(float2 p, float2 halfSize, float radius) {
        float2 corner = abs(p) - halfSize + min(1.5 * radius, min(halfSize.x, halfSize.y));
        float2 direction = max(corner, 0.0f);
        return sign(p) * (length(direction) > 0 ? normalize(direction) :
                          (corner.x >= corner.y ? float2(1, 0) : float2(0, 1)));
    }
    float4 over(float4 under, float4 color) {
        return mix(under, float4(color.rgb, 1), color.a);
    }
    float4 illuminate(float4 value, float light) {
        // Bound additive light to a valid premultiplied foreground for Core Animation.
        float3 rgb = saturate(value.rgb + light);
        return float4(rgb, max(value.a, max(rgb.r, max(rgb.g, rgb.b))));
    }
    float reflection(float2 p, float2 halfSize, float radius, float sd) {
        float rim = 1 - smoothstep(0.0f, 1.0f, abs(sd + .25));
        return .5 * rim * abs(dot(gradient(p, halfSize, radius), float2(.70710678)));
    }
    float4 surface(texture2d<float> labels, float2 point, constant Frame &f, bool selected) {
        float pressure = f.slot.w;
        float2 center = f.viewport.xy * .5;
        float2 local = point - center - float2(f.panel.x, 0);
        if (!selected) local /= 1 + 16 * pressure / f.viewport.x;
        // The selected content occupies the inner height and spans the whole bar.
        // Its edge can be refracted twice by the lens. Outside it only the shadow remains.
        float2 halfSize = selected ? float2(center.x, f.slot.y * .5) : center;
        float radius = min(f.panel.y, min(halfSize.x, halfSize.y));
        float sd = distanceToPanel(local, halfSize, radius);
        float d = distanceToPanel(local - float2(0,4), halfSize, radius);
        float4 shadow = float4(0, 0, 0, selected ? .1 * (1 - smoothstep(-48.0f, 48.0f, d)) : 0);
        if (sd > .5) return shadow;
        float4 value = over(float4(0), f.neutral);
        float spot = clamp(f.lens.x - 4, 0.0f, f.viewport.x) - center.x;
        float dist = length(local - float2(spot, 0));
        float glow = .08 * f.panel.z + .15 * saturate(f.panel.z) *
                     (1 - smoothstep(halfSize.y * 1.5, halfSize.y * 3, dist));
        value = illuminate(value, f.lighting.press * glow);
        // The resting lens sits behind the native buttons. Keep that layer
        // order during the transition so the accent does not flash on release.
        if (selected) {
            value = over(value, float4(0, 0, 0, f.lighting.restingOpacity * (1 - pressure)));
        }
        float4 color = selected ? f.selected : f.normal;
        color.a *= alphaAt(labels, center + local, f, selected ? 1 + .2 * pressure : 1);
        value = over(value, color);
        if (selected) {
            value = illuminate(value, f.lighting.inset * pressure * reflection(local, halfSize, radius, sd));
        }
        return mix(value, shadow, smoothstep(-.5f, .5f, sd));
    }
    float3 spectrum(float4 r, float4 o, float4 y, float4 g, float4 c, float4 b, float4 m) {
        return float3((2 * (r.r + o.r + y.r) + m.r) / 7, (o.g + 2 * (y.g + g.g + c.g)) / 7,
                      (c.b + b.b + m.b) / 3);
    }
    fragment float4 ink(Vertex v [[stage_in]], constant Frame &f [[buffer(0)]],
                        texture2d<float> labels [[texture(0)]]) {
        float2 point = v.uv * (f.viewport.xy + 2 * f.viewport.zw) - f.viewport.zw;
        float2 halfSize = f.slot.xy * .5;
        float2 p = (point - f.lens.xy) / f.lens.zw;
        float radius = f.slot.z;
        float sd = distanceToPanel(p, halfSize, radius);
        if (sd > .25) return surface(labels, point, f, false);
        float pressure = f.slot.w;
        float band = 10 * pressure;
        float4 value;
        if (band <= 0 || -sd >= band) {
            value = surface(labels, point, f, true);
        } else {
            float t = saturate(1 + sd / band);
            float displacement = -14 * pressure * (1 - sqrt(1 - t * t));
            float2 shift = displacement * gradient(p, halfSize, radius) * f.lens.zw;
            float2 source = point + shift;
            float2 dispersion = shift * (p.x * p.y) / (halfSize.x * halfSize.y);
            float4 r = surface(labels, source + dispersion, f, true);
            float4 o = surface(labels, source + dispersion * (2.0 / 3.0), f, true);
            float4 y = surface(labels, source + dispersion / 3, f, true);
            float4 g = surface(labels, source, f, true);
            float4 c = surface(labels, source - dispersion / 3, f, true);
            float4 b = surface(labels, source - dispersion * (2.0 / 3.0), f, true);
            float4 m = surface(labels, source - dispersion, f, true);
            float3 rgb = spectrum(r, o, y, g, c, b, m);
            float3 coverage = spectrum(r.aaaa, o.aaaa, y.aaaa, g.aaaa, c.aaaa, b.aaaa, m.aaaa);
            float alpha = max(coverage.r, max(coverage.g, coverage.b));
            value = float4(rgb + f.neutral.rgb * (alpha - coverage), alpha);
        }
        value = over(value, float4(0, 0, 0, .03 * pressure));
        value = illuminate(value, f.lighting.rim * pressure * reflection(p, halfSize, radius, sd));
        // Approximate the blurred difference of the two vertically displaced silhouettes
        // along the lens normal. The shadow disappears as the selection contracts.
        float blur = 8 * pressure;
        if (blur > 0) {
            float inset = distanceToPanel(p - float2(0, blur), halfSize, radius);
            float shade = smoothstep(-2 * blur, 2 * blur, inset) - smoothstep(-2 * blur, 2 * blur, sd);
            value = over(value, float4(0, 0, 0, .15 * pressure * max(0.0f, shade)));
        }
        if (sd > -.25) {
            return mix(value, surface(labels, point, f, false), smoothstep(-.25f, .25f, sd));
        }
        return value;
    }
    """
}
