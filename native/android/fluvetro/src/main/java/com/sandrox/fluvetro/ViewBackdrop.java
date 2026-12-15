package com.sandrox.fluvetro;

import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.SurfaceTexture;
import android.os.Build;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Objects;

/**
 * Live hardware recording in one explicit window. The default accepts ordinary
 * Views. Opt in to trusted TextureView content only when the host owns its display
 * rights. No listener or buffer ownership is transferred to Fluvetro.
 */
public final class ViewBackdrop implements BackdropSource {
    private final BackdropContent content = new BackdropContent();
    private final boolean allowTextures;
    private final View source;
    private final Window window;
    private int baseColor;
    private Lease[] leases = new Lease[0];

    public ViewBackdrop(View source, Window window, int baseColor) {
        this(source, window, baseColor, false);
    }

    /** Allows hardware TextureViews in this source. SurfaceView and WebView remain excluded. */
    public ViewBackdrop(View source, Window window, int baseColor, boolean allowTextures) {
        this.allowTextures = allowTextures;
        GlassSession.requireMainThread();
        this.source = Objects.requireNonNull(source, "source");
        this.window = Objects.requireNonNull(window, "window");
        this.baseColor = baseColor;
    }

    /** Color behind transparent source pixels, supplied explicitly by the owner. */
    public void setBaseColor(int color) {
        GlassSession.requireMainThread();
        if (baseColor == color) return;
        baseColor = color; invalidate();
    }

    /** Invalidate after content changes, including changes to custom Canvas content. */
    public void invalidate() {
        GlassSession.requireMainThread();
        content.reset();
        // The snapshot changes on subscription changes only, not on every frame.
        for (Lease lease : leases) if (!lease.closed) lease.invalidated.run();
    }

    @Override public Connection connect(View target, Runnable invalidated) {
        GlassSession.requireMainThread();
        content.observe(target);
        Lease lease = new Lease(Objects.requireNonNull(target, "target"), Objects.requireNonNull(invalidated, "invalidated"));
        leases = Arrays.copyOf(leases, leases.length + 1); leases[leases.length - 1] = lease;
        return lease;
    }

    private final class Lease implements Connection {
        private final View target;
        private final Runnable invalidated;
        private final int[] origin = new int[2], position = new int[2];
        private final Rect region = new Rect(), bounds = new Rect(), sourceVisible = new Rect();
        private final Rect previousVisible = new Rect(), ancestorClip = new Rect();
        private final int[] ancestorOrigin = new int[2];
        private final int[] rootOrigin = new int[2];
        private boolean waitingForBuffer;
        private final Runnable bufferCheck = this::checkBuffer;
        private boolean closed, sourceShown, sourceAligned, targetAligned, secure;
        private int sourceX, sourceY, targetX, targetY, sourceWidth, sourceHeight, targetWidth, targetHeight;
        private int scrollX, scrollY;
        private final ArrayList<TextureView> textures = new ArrayList<>();

        Lease(View target, Runnable invalidated) { this.target = target; this.invalidated = invalidated; }

        @Override public Availability availability() {
            textures.clear();
            if (closed || !source.isAttachedToWindow() || !target.isAttachedToWindow()
                || !source.isShown() || !target.isShown() || source.getWidth() <= 0 || source.getHeight() <= 0
                || target.getWidth() <= 0 || target.getHeight() <= 0 || window.peekDecorView() == null) return Availability.NOT_READY;
            if ((window.getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) != 0
                || source.getWindowToken() != target.getWindowToken()
                || source.getRootView() != target.getRootView() || source.getRootView() != window.peekDecorView()
                || !aligned(source, true) || !aligned(target, false)) return Availability.UNSUPPORTED;
            for (View ancestor = target; ancestor != null; ancestor = ancestor.getParent() instanceof View ? (View) ancestor.getParent() : null) {
                if (ancestor == source) return Availability.UNSUPPORTED;
            }
            if (!visibleSource() || !visibleOnScreen(target, region)
                || !Rect.intersects(sourceVisible, region)) return Availability.NOT_READY;
            int marginX = RecordingBudget.SOURCE_MARGIN + (int) Math.ceil(12 * target.getResources().getDisplayMetrics().density);
            int marginY = RecordingBudget.SOURCE_MARGIN + (int) Math.ceil(14 * target.getResources().getDisplayMetrics().density);
            region.inset(-marginX, -marginY);
            ArrayList<View> layers = content.layers(source);
            Availability result = Availability.READY;
            for (int i = 0; i < layers.size(); i++) {
                View layer = layers.get(i);
                if (!visibleOnScreen(layer, bounds) || !Rect.intersects(region, bounds)) continue;
                if (!allowTextures || Build.VERSION.SDK_INT < 33 || !(layer instanceof TextureView) || !aligned(layer, true)
                    || !layer.isHardwareAccelerated()) return Availability.UNSUPPORTED;
                TextureView texture = (TextureView) layer;
                textures.add(texture);
                SurfaceTexture stream = texture.getSurfaceTexture();
                if (!texture.isAvailable() || stream == null || stream.isReleased() || stream.getTimestamp() == 0) {
                    // The first buffer can latch on the render thread after
                    // this traversal. Check once per invalidation, never poll.
                    if (!waitingForBuffer) {
                        waitingForBuffer = true;
                        target.postOnAnimation(bufferCheck);
                    }
                    result = Availability.NOT_READY;
                }
            }
            return result;
        }

        private boolean aligned(View start, boolean recordingSource) {
            for (View view = start; view != null; view = view.getParent() instanceof View ? (View) view.getParent() : null) {
                if (view.getAlpha() != 1 || view.getScaleX() != 1 || view.getScaleY() != 1
                    || view.getRotation() != 0 || view.getRotationX() != 0 || view.getRotationY() != 0
                    || view.getLayerType() == View.LAYER_TYPE_SOFTWARE
                    // The shared window outline clips the final composition; it
                    // is not an outline of the source subtree being recorded.
                    || (recordingSource && view != window.peekDecorView() && view.getClipToOutline())) return false;
            }
            return true;
        }

        private boolean visibleSource() {
            sourceVisible.setEmpty();
            if (!visibleOnScreen(source, sourceVisible)) return false;
            // View.draw records content without the source RenderNode's own
            // clipBounds, so apply explicit rectangular ancestor clips here.
            for (View view = source; view != null; view = view.getParent() instanceof View ? (View) view.getParent() : null) {
                if (!view.getClipBounds(ancestorClip)) continue;
                view.getLocationOnScreen(ancestorOrigin); ancestorClip.offset(ancestorOrigin[0], ancestorOrigin[1]);
                if (!sourceVisible.intersect(ancestorClip)) { sourceVisible.setEmpty(); return false; }
            }
            return true;
        }

        private boolean visibleOnScreen(View view, Rect result) {
            if (!view.getGlobalVisibleRect(result)) return false;
            view.getRootView().getLocationOnScreen(rootOrigin);
            result.offset(rootOrigin[0], rootOrigin[1]);
            return true;
        }

        private void checkBuffer() {
            waitingForBuffer = false;
            if (closed || Build.VERSION.SDK_INT < 33 || textures.isEmpty()) return;
            for (int i = 0; i < textures.size(); i++) {
                SurfaceTexture stream = textures.get(i).getSurfaceTexture();
                if (stream == null || stream.isReleased() || stream.getTimestamp() == 0) return;
            }
            invalidated.run();
        }

        private boolean textureChanged() {
            for (int i = 0; i < textures.size(); i++) {
                TextureView view = textures.get(i);
                if (!view.isAttachedToWindow() || view.isDirty() || !view.isShown()) return true;
            }
            return false;
        }

        @Override public boolean updateGeometry() {
            if (closed) return false;
            content.observe(target);
            source.getLocationOnScreen(origin); target.getLocationOnScreen(position);
            boolean shown = source.isAttachedToWindow() && source.isShown() && visibleSource();
            boolean canSample = aligned(source, true), canDraw = aligned(target, false);
            boolean protectedWindow = (window.getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) != 0;
            if (!shown) sourceVisible.setEmpty();
            boolean changed = sourceX != origin[0] || sourceY != origin[1] || targetX != position[0] || targetY != position[1]
                || sourceWidth != source.getWidth() || sourceHeight != source.getHeight()
                || targetWidth != target.getWidth() || targetHeight != target.getHeight()
                || scrollX != source.getScrollX() || scrollY != source.getScrollY() || (shown && (source.isDirty() || textureChanged()))
                || sourceShown != shown || sourceAligned != canSample || targetAligned != canDraw || secure != protectedWindow
                || !previousVisible.equals(sourceVisible);
            sourceShown = shown; sourceAligned = canSample; targetAligned = canDraw; secure = protectedWindow;
            sourceX = origin[0]; sourceY = origin[1]; targetX = position[0]; targetY = position[1];
            sourceWidth = source.getWidth(); sourceHeight = source.getHeight(); targetWidth = target.getWidth(); targetHeight = target.getHeight();
            scrollX = source.getScrollX(); scrollY = source.getScrollY();
            previousVisible.set(sourceVisible);
            return changed;
        }

        @Override public void draw(Canvas canvas) {
            if (closed) throw new IllegalStateException("Backdrop connection is closed");
            source.getLocationOnScreen(origin); target.getLocationOnScreen(position);
            int save = canvas.save();
            try {
                canvas.drawColor(baseColor);
                if (visibleSource()) {
                    canvas.clipRect(sourceVisible.left - position[0], sourceVisible.top - position[1],
                        sourceVisible.right - position[0], sourceVisible.bottom - position[1]);
                    canvas.translate(-(position[0] - origin[0]) - source.getScrollX(), -(position[1] - origin[1]) - source.getScrollY());
                    source.draw(canvas);
                }
            } finally { canvas.restoreToCount(save); }
        }

        @Override public void close() {
            GlassSession.requireMainThread();
            if (closed) return;
            closed = true;
            target.removeCallbacks(bufferCheck);
            for (int index = 0; index < leases.length; index++) {
                if (leases[index] != this) continue;
                Lease[] next = new Lease[leases.length - 1];
                System.arraycopy(leases, 0, next, 0, index);
                System.arraycopy(leases, index + 1, next, index, next.length - index);
                leases = next;
                if (next.length == 0) content.close();
                textures.clear(); break;
            }
        }
    }
}
