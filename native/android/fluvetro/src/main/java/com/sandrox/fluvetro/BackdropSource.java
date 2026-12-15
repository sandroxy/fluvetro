package com.sandrox.fluvetro;

import android.graphics.Canvas;
import android.view.View;

/**
 * A main-thread source of current background content. It must exclude the material
 * itself. Each connection owns its subscription and target-relative coordinates.
 */
public interface BackdropSource {
    enum Availability { READY, NOT_READY, UNSUPPORTED }

    /** The callback schedules an existing native frame; a source must not start a polling loop. */
    Connection connect(View target, Runnable invalidated);

    interface Connection extends AutoCloseable {
        /** Validates access and geometry before any allocation. */
        Availability availability();
        /** Largest additional staging bitmap, in physical pixels. No buffer is the default. */
        default long bufferPixels() { return 0; }
        /** Called after admission. Async sources invalidate when a pending frame completes. */
        default Availability prepare() { return Availability.READY; }
        /** Drop staged content on suspension or lost admission. The connection can be reused. */
        default void releaseBuffer() { }
        /** Checks movement, scrolling and size on an existing pre-draw event. */
        boolean updateGeometry();
        /** Draws live content in the target's local coordinates, preserving the caller's Canvas state. */
        void draw(Canvas canvas);
        /** Unsubscribes only this connection. Repeated close calls are harmless. */
        @Override void close();
    }
}
