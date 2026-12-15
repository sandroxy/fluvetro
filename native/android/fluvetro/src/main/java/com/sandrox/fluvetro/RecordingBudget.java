package com.sandrox.fluvetro;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Main-thread accounting of recording areas, not bytes or frame deadlines.
 * Native materials compete in a stable order. External reservations are fixed
 * until their owner releases or replaces them.
 */
public final class RecordingBudget {
    public static final int SOURCE_MARGIN = 32;
    public static final int MAX_EDGE = 4096;
    public static final long MAX_NODE_PIXELS = 2_097_152;
    public static final long MAX_SESSION_PIXELS = 16_777_216;
    /** Selectors and ordinary surfaces now use the same session limit. */
    @Deprecated public static final long MAX_SELECTION_PIXELS = MAX_SESSION_PIXELS;

    /** Breaks contention only. Neither shape, input handling nor optical quality changes. */
    public enum Priority { LOW, NORMAL, HIGH }

    static final class Request {
        final Runnable changed;
        Priority priority = Priority.NORMAL;
        boolean held, granted;
        long total, largest;
        Request(Runnable changed) { this.changed = changed; }
    }

    private final Map<Object, Long> external = new IdentityHashMap<>();
    private final ArrayList<Request> requests = new ArrayList<>();
    private long fixed, used;
    private long nodeLimit = MAX_NODE_PIXELS, limit = MAX_SESSION_PIXELS;

    RecordingBudget() { }

    /** Recording pixels reserved by current grants, including external clients. */
    public long pixels() { return used; }
    public long pixelLimit() { return limit; }
    public long nodePixelLimit() { return nodeLimit; }

    // Size the working set to the display, preserving room for small windows.
    // A layer may cover half a display; the stack includes several passes per
    // visible control. Absolute ceilings also apply on tablets and foldables.
    void resize(int width, int height) {
        if (width <= 0 || height <= 0) return;
        long area = Math.min((long) width * height, MAX_SESSION_PIXELS);
        long next = Math.min(MAX_SESSION_PIXELS, Math.max(4_718_592L, 4 * area));
        long node = Math.min(MAX_NODE_PIXELS, Math.max(786_432L, area / 2));
        if (next == limit && node == nodeLimit) return;
        limit = next; nodeLimit = node;
        distribute(null);
    }

    /** Replaces this owner's reservation only if the entire new reservation fits. */
    public boolean reserve(Object owner, int width, int height) {
        long w = (long) width + 2 * SOURCE_MARGIN, h = (long) height + 2 * SOURCE_MARGIN;
        if (width <= 0 || height <= 0 || w > MAX_EDGE || h > MAX_EDGE) return false;
        return reserve(owner, w * h, w * h, w, h);
    }

    /** Admits a renderer's largest node, total recording area and maximum dimensions together. */
    public boolean reserve(Object owner, long largestNode, long total, long width, long height) {
        Objects.requireNonNull(owner, "owner");
        if (width <= 0 || height <= 0 || width > MAX_EDGE || height > MAX_EDGE
            || largestNode <= 0 || total < largestNode || largestNode > MAX_NODE_PIXELS
            || total > MAX_SESSION_PIXELS) return false;
        if (owner instanceof Request) {
            Request request = (Request) owner;
            if (request.total == total && request.largest == largestNode) return request.granted;
            if (request.total == 0) requests.add(request);
            request.total = total;
            request.largest = largestNode;
            distribute(request);
            return request.granted;
        }
        long previous = external.containsKey(owner) ? external.get(owner) : 0;
        if (largestNode > nodeLimit || total > limit - used + previous) return false;
        if (total != previous) {
            external.put(owner, total);
            fixed += total - previous;
            distribute(null);
        }
        return true;
    }

    void rank(Request request, Priority priority, boolean held) {
        if (request.priority == priority && request.held == held) return;
        request.priority = priority;
        request.held = held;
        if (request.total != 0) distribute(null);
    }

    // Recompute only on a change in demand. A waiting control retains its
    // place without polling. Notify after accounting, never while iterating.
    private void distribute(Request caller) {
        long occupied = fixed;
        ArrayList<Request> changed = null;
        for (int rank = 3; rank >= 0; rank--) {
            for (int i = 0; i < requests.size(); i++) {
                Request r = requests.get(i);
                if ((r.held ? 3 : r.priority.ordinal()) != rank) continue;
                boolean granted = r.largest <= nodeLimit && r.total <= limit - occupied;
                if (granted) occupied += r.total;
                if (granted == r.granted) continue;
                r.granted = granted;
                if (r != caller) {
                    if (changed == null) changed = new ArrayList<>();
                    changed.add(r);
                }
            }
        }
        used = occupied;
        if (changed != null) for (Request request : changed) request.changed.run();
    }

    public void release(Object owner) {
        if (owner instanceof Request) {
            Request r = (Request) owner;
            if (r.total == 0) return;
            requests.remove(r);
            r.total = 0; r.granted = false; r.held = false;
        } else {
            Long previous = external.remove(owner);
            if (previous == null) return;
            fixed -= previous;
        }
        distribute(null);
    }

    void clear() {
        for (Request r : requests) { r.total = 0; r.granted = false; r.held = false; }
        requests.clear(); external.clear(); fixed = 0; used = 0;
    }
}
