package com.sandrox.fluvetro;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.view.PixelCopy;
import android.view.SurfaceView;
import android.view.SurfaceHolder;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import androidx.annotation.RequiresApi;
import java.util.ArrayList;
import java.util.Objects;

/**
 * Host-published, settled frames from one unprotected SurfaceView. Only use for
 * content the producer authorizes. The source does not include any sibling views.
 * Call beginUpdate before motion and frameAvailable after the next stable buffer
 * is queued. This is asynchronous and unsuitable for continuous video.
 */
@RequiresApi(33)
public final class SurfaceBackdrop implements BackdropSource, AutoCloseable {
    private final SurfaceView source;
    private final Window window;
    private final int baseColor;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ArrayList<Lease> targets = new ArrayList<>();
    private boolean published, disposed;
    private final SurfaceHolder.Callback lifetime = new SurfaceHolder.Callback() {
        @Override public void surfaceCreated(SurfaceHolder holder) { beginUpdate(); }
        @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) { beginUpdate(); }
        @Override public void surfaceDestroyed(SurfaceHolder holder) { beginUpdate(); }
    };

    public SurfaceBackdrop(SurfaceView source, Window window, int baseColor) {
        GlassSession.requireMainThread();
        this.source = Objects.requireNonNull(source, "source");
        this.window = Objects.requireNonNull(window, "window");
        this.baseColor = baseColor;
        source.getHolder().addCallback(lifetime);
    }

    /** Retires every displayed or pending region before the source changes. */
    public void beginUpdate() {
        GlassSession.requireMainThread();
        published = false;
        invalidateRegions();
    }

    /** Signals a new stable frame. Never pass secure content or a window screenshot. */
    public void frameAvailable() {
        GlassSession.requireMainThread();
        if (disposed) throw new IllegalStateException("Source is closed");
        published = true;
        invalidateRegions();
    }

    private void invalidateRegions() {
        for (Lease lease : new ArrayList<>(targets)) {
            lease.reset();
            lease.invalidated.run();
        }
    }

    /** Removes the holder callback. Existing consumers return to native drawing. */
    @Override public void close() {
        GlassSession.requireMainThread();
        if (disposed) return;
        disposed = true;
        source.getHolder().removeCallback(lifetime);
        beginUpdate();
    }

    @Override public Connection connect(View target, Runnable invalidated) {
        GlassSession.requireMainThread();
        if (disposed) throw new IllegalStateException("Source is closed");
        Lease lease = new Lease(Objects.requireNonNull(target), Objects.requireNonNull(invalidated));
        targets.add(lease);
        return lease;
    }

    private final class Lease implements Connection {
        private final View target;
        private final Runnable invalidated;
        private final Rect region = new Rect(), visible = new Rect(), next = new Rect();
        private final int[] position = new int[2], origin = new int[2];
        private Availability state = Availability.NOT_READY;
        private int left, top;
        private long revision;
        private boolean copying, closed;
        private Bitmap image;
        private Integer error;

        Lease(View target, Runnable invalidated) { this.target = target; this.invalidated = invalidated; }

        private Availability measure() {
            if (closed || !source.isAttachedToWindow() || !target.isAttachedToWindow()
                || !source.isShown() || !target.isShown() || !source.getLocalVisibleRect(visible)
                || !target.getLocalVisibleRect(next)) return Availability.NOT_READY;
            if ((window.getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) != 0
                || source.getRootView() != window.peekDecorView() || target.getRootView() != source.getRootView()
                || source.getWindowToken() != target.getWindowToken() || !ViewBackdrop.aligned(source, window, true)
                || !ViewBackdrop.aligned(target, window, false)) return Availability.UNSUPPORTED;
            if (!published || !source.getHolder().getSurface().isValid()) return Availability.NOT_READY;
            Rect frame = source.getHolder().getSurfaceFrame();
            if (frame.width() != source.getWidth() || frame.height() != source.getHeight()) return Availability.UNSUPPORTED;
            source.getLocationInWindow(origin);
            target.getLocationInWindow(position);
            int x = position[0] - origin[0], y = position[1] - origin[1];
            next.offset(x, y);
            if (!visible.contains(next)) return Availability.NOT_READY;
            float density = target.getResources().getDisplayMetrics().density;
            int mx = RecordingBudget.SOURCE_MARGIN + (int) Math.ceil(12 * density);
            int my = RecordingBudget.SOURCE_MARGIN + (int) Math.ceil(14 * density);
            next.set(x - mx, y - my, x + target.getWidth() + mx, y + target.getHeight() + my);
            if (!next.intersect(visible)) return Availability.NOT_READY;
            return Availability.READY;
        }

        @Override public boolean updateGeometry() {
            Availability now = measure();
            int dx = origin[0] - position[0], dy = origin[1] - position[1];
            if (now == state && (now != Availability.READY
                || (region.equals(next) && left == dx && top == dy))) return false;
            state = now;
            region.set(next); left = dx; top = dy;
            reset();
            return true;
        }

        @Override public Availability availability() {
            updateGeometry();
            if (error == null) return state;
            return error == PixelCopy.ERROR_SOURCE_NO_DATA || error == PixelCopy.ERROR_TIMEOUT
                ? Availability.NOT_READY : Availability.UNSUPPORTED;
        }

        @Override public long bufferPixels() { return (long) region.width() * region.height(); }

        @Override public Availability prepare() {
            if (state != Availability.READY || error != null) return availability();
            if (image != null) return Availability.READY;
            if (copying) return Availability.NOT_READY;
            long token = revision;
            Bitmap buffer = Bitmap.createBitmap(region.width(), region.height(), Bitmap.Config.ARGB_8888);
            buffer.setDensity(Bitmap.DENSITY_NONE);
            copying = true;
            try {
                PixelCopy.request(source, new Rect(region), buffer, status -> {
                    copying = false;
                    if (closed || updateGeometry() || token != revision) {
                        buffer.recycle();
                    } else if (status == PixelCopy.SUCCESS) {
                        image = buffer;
                    } else {
                        buffer.recycle();
                        error = status;
                    }
                    if (!closed) invalidated.run();
                }, handler);
            } catch (IllegalArgumentException unavailable) {
                // A surface can disappear between validation and enqueue.
                copying = false;
                buffer.recycle();
                if (source.getHolder().getSurface().isValid()) throw unavailable;
                state = Availability.NOT_READY;
            }
            return Availability.NOT_READY;
        }

        @Override public void draw(Canvas canvas) {
            if (image == null || closed) throw new IllegalStateException("No current surface frame");
            canvas.drawColor(baseColor);
            canvas.drawBitmap(image, region.left + left, region.top + top, null);
        }

        private void reset() { releaseBuffer(); error = null; }

        @Override public void releaseBuffer() {
            // Published bitmaps may still belong to a hardware display list.
            // Only unpresented callback buffers can be recycled immediately.
            revision++;
            image = null;
        }

        @Override public void close() {
            if (closed) return;
            closed = true;
            targets.remove(this);
            reset();
        }
    }
}
