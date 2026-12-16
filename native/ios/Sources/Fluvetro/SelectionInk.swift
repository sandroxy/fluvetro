import Foundation
import Metal

/// Only the selector's foreground ink goes through this pipeline. UIKit owns every backdrop pixel.
final class SelectionInk {
    struct Frame {
        // All positions and distances are in points, independent of the render target scale.
        var viewport: SIMD4<Float>   // control width, height, horizontal and vertical padding
        var slot: SIMD4<Float>       // width, height, corner radius, pressure
        var lens: SIMD4<Float>       // center x, center y, horizontal and vertical scale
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
    // A transparent foreground has per-channel coverage instead of opaque scene samples.
    private static let source = """
    #include <metal_stdlib>
    using namespace metal;
    struct Frame { float4 viewport, slot, lens, normal, selected, neutral; };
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
    fragment float4 ink(Vertex v [[stage_in]], constant Frame &f [[buffer(0)]],
                        texture2d<float> labels [[texture(0)]]) {
        float2 point = v.uv * (f.viewport.xy + 2 * f.viewport.zw) - f.viewport.zw;
        float2 halfSize = f.slot.xy * .5;
        float2 p = (point - f.lens.xy) / f.lens.zw;
        float radius = f.slot.z;
        float2 q = abs(p) - halfSize + radius;
        float sd = length(max(q, 0.0f)) + min(max(q.x, q.y), 0.0f) - radius;
        float pressure = f.slot.w;
        if (sd > 0) {
            float bodyScale = 1 + 16 * pressure / f.viewport.x;
            float2 center = f.viewport.xy * .5;
            float a = f.normal.a * alphaAt(labels, center + (point - center) / bodyScale, f, 1);
            return float4(f.normal.rgb * a, a);
        }
        float band = 10 * pressure;
        float magnification = 1 + .2 * pressure;
        if (-sd >= band) {
            float a = f.selected.a * alphaAt(labels, point, f, magnification);
            return float4(f.selected.rgb * a, a);
        }
        float2 corner = abs(p) - halfSize + min(1.5 * radius, min(halfSize.x, halfSize.y));
        float2 direction = max(corner, 0.0f);
        float2 grad = sign(p) * (length(direction) > 0 ? normalize(direction) :
                                (corner.x >= corner.y ? float2(1, 0) : float2(0, 1)));
        float t = saturate(1 + sd / band);
        float distance = -14 * pressure * (1 - sqrt(1 - t * t));
        float2 shift = distance * grad * f.lens.zw;
        float2 source = point + shift;
        float2 dispersion = shift * (p.x * p.y) / (halfSize.x * halfSize.y);
        float r = alphaAt(labels, source + dispersion, f, magnification);
        float o = alphaAt(labels, source + dispersion * (2.0 / 3.0), f, magnification);
        float y = alphaAt(labels, source + dispersion / 3, f, magnification);
        float g = alphaAt(labels, source, f, magnification);
        float c = alphaAt(labels, source - dispersion / 3, f, magnification);
        float b = alphaAt(labels, source - dispersion * (2.0 / 3.0), f, magnification);
        float m = alphaAt(labels, source - dispersion, f, magnification);
        float3 coverage = float3((2 * (r + o + y) + m) / 7, (o + 2 * (y + g + c)) / 7, (c + b + m) / 3);
        float alpha = max(coverage.r, max(coverage.g, coverage.b));
        // Only the split edges need a neutral contribution. Leave empty glass fully transparent.
        float3 rgb = f.selected.rgb * coverage + f.neutral.rgb * (alpha - coverage);
        return float4(rgb, alpha) * f.selected.a;
    }
    """
}
