package com.sandrox.fluvetro;

/** Bounds every recording before any shader or RenderNode is created. */
final class GlassGeometry {
    private GlassGeometry() { }
    static final int SOURCE_MARGIN = RecordingBudget.SOURCE_MARGIN;

    static float constrainLens(float position, float width, float scale, float left, float right) {
        float overflow = width * (scale - 1) / 2;
        float minimum = left + overflow, maximum = right - width - overflow;
        return minimum > maximum ? (left + right - width) / 2 : Math.max(minimum, Math.min(maximum, position));
    }

    static boolean reserve(RecordingBudget budget, Object owner, int width, int height, float density,
                           int choices, int marginX, int marginY) {
        return reserve(budget, owner, width, height, density, choices, marginX, marginY, 0);
    }

    static boolean reserve(RecordingBudget budget, Object owner, int width, int height, float density,
                           int choices, int marginX, int marginY, long buffer) {
        if (buffer < 0 || buffer > RecordingBudget.MAX_NODE_PIXELS || width <= 0 || height <= 0 || Float.isNaN(density) || Float.isInfinite(density) || density <= 0
            || (choices != 0 && choices < 2) || width > RecordingBudget.MAX_EDGE || height > RecordingBudget.MAX_EDGE
            || height <= 8 * density || width <= 8 * density || marginX < 0 || marginY < 0) return false;
        double inkHeight = height - 8 * density;
        long sourceWidth = (long) Math.ceil(width + 24 * density) + 2 * SOURCE_MARGIN;
        long sourceHeight = (long) Math.ceil(height + 28 * density) + 2 * SOURCE_MARGIN;
        sourceWidth = Math.max(sourceWidth, width + 2L * marginX);
        sourceHeight = Math.max(sourceHeight, height + 2L * marginY);
        long shadowMargin = (long) Math.ceil(48 * density);
        long edgeWidth = Math.max(sourceWidth, width + 2 * shadowMargin);
        long edgeHeight = Math.max(sourceHeight, (long) Math.ceil(height + 4 * density) + 2 * shadowMargin);
        if (edgeWidth > RecordingBudget.MAX_EDGE || edgeHeight > RecordingBudget.MAX_EDGE) return false;
        long source = sourceWidth * sourceHeight;
        long largest = Math.max(source, shadow(width, height, density));
        // Only the colored-content pass can need blur padding. Its largest
        // footprint is at rest. Reserve that envelope across press and release.
        long required = source + surface(width, height, density, 0);
        if (choices > 0) {
            required += area(width + 24 * density, height + 28 * density)
                + surface(width, inkHeight, density, Math.ceil(8 * density) * 2)
                + surface((width - 8 * density) / choices, inkHeight, density, 0)
                + area((width - 8 * density) / choices, inkHeight); // lens inner shadow
        }
        return budget.reserve(owner, Math.max(largest, buffer), required + buffer, edgeWidth, edgeHeight);
    }

    private static long area(double width, double height) { return (long) Math.ceil(width) * (long) Math.ceil(height); }
    private static long surface(double width, double height, float density, double padding) {
        return area(width + padding, height + padding)
            + shadow(width, height, density) + area(width + 2, height + 2) + area(width, height);
    }
    private static long shadow(double width, double height, float density) {
        long margin = (long) Math.ceil(48 * density);
        return ((long) Math.ceil(width) + 2 * margin) * ((long) Math.ceil(height + 4 * density) + 2 * margin);
    }
}
