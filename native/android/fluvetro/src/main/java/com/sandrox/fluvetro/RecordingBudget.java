package com.sandrox.fluvetro;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;

/** Main-thread logical recording admission. These limits are not GPU-memory byte limits. */
public final class RecordingBudget {
    public static final int SOURCE_MARGIN = 32;
    public static final int MAX_EDGE = 4096;
    public static final long MAX_NODE_PIXELS = 786_432;
    public static final long MAX_SELECTION_PIXELS = 3_145_728;
    public static final long MAX_SESSION_PIXELS = 4_718_592;
    private final Map<Object, Long> reservations = new IdentityHashMap<>();
    private long used;

    RecordingBudget() { }

    public long pixels() { return used; }

    /** Replaces this owner's reservation only if the entire new reservation fits. */
    public boolean reserve(Object owner, int width, int height) {
        long w = (long) width + 2 * SOURCE_MARGIN, h = (long) height + 2 * SOURCE_MARGIN;
        if (width <= 0 || height <= 0 || w > MAX_EDGE || h > MAX_EDGE) return false;
        return reserve(owner, w * h, w * h, w, h);
    }

    /** Allows other native renderers to participate in the same session budget during integration. */
    public boolean reserve(Object owner, long largestNode, long total, long width, long height) {
        Objects.requireNonNull(owner, "owner");
        if (width <= 0 || height <= 0 || width > MAX_EDGE || height > MAX_EDGE
            || largestNode <= 0 || total < largestNode) return false;
        long previous = reservations.containsKey(owner) ? reservations.get(owner) : 0;
        if (largestNode > MAX_NODE_PIXELS || total > MAX_SESSION_PIXELS - used + previous) return false;
        if (total != previous) { reservations.put(owner, total); used += total - previous; }
        return true;
    }

    public void release(Object owner) {
        Long previous = reservations.remove(owner);
        if (previous != null) used -= previous;
    }

    void clear() { reservations.clear(); used = 0; }
}
