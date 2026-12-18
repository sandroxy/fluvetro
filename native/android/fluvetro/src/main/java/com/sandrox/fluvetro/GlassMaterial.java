package com.sandrox.fluvetro;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.os.Build;
import android.view.Choreographer;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import java.util.Objects;

/**
 * Main-thread rendering binding. The native View retains layout, hit testing and
 * accessibility. Forward its lifecycle hooks as described in the Android guide,
 * or use GlassLayout for an ordinary surface. A false draw result requires the
 * owner's existing native drawing; status() explains why it was not enhanced.
 */
public abstract class GlassMaterial implements GlassSession.Participant, Choreographer.FrameCallback, AutoCloseable {
    interface Renderer {
        void draw(Canvas canvas, GlassMaterial material);
        void drawOverflow(Canvas canvas);
        void release();
    }
    final View view;
    final GlassSession session;
    final PressMotion motion;
    final Paint normalInk = new Paint(Paint.ANTI_ALIAS_FLAG), selectedInk = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Rect visibleWindow = new Rect();
    float density;
    int x, y, marginX, marginY;
    private final BackdropSource source;
    private final RecordingBudget.Request allocation = new RecordingBudget.Request(this::allocationChanged);
    private final boolean nativeWillNotDraw;
    private final int[] location = new int[2];
    private BackdropSource.Connection connection;
    private GlassAppearance appearance;
    private ViewTreeObserver observed;
    private final ViewTreeObserver.OnPreDrawListener geometry = this::geometryChanged;
    private int width, height, layoutDirection;
    private float cornerRadius = -1, nativeElevation;
    private long sourceVersion, inkVersion, frameTime;
    private boolean materialVisible = true, registered, capturing, ready, posted, closed, opticalElevation;
    private boolean temporarilyDetached, restoreAfterTemporaryDetach, waitingForSource;
    private MaterialStatus lastStatus = MaterialStatus.NOT_READY;
    MaterialOverflow overflow;
    Renderer renderer;

    GlassMaterial(View view, GlassSession session, BackdropSource source, GlassAppearance appearance, PressMotion motion) {
        GlassSession.requireMainThread();
        this.view = Objects.requireNonNull(view, "view"); this.session = Objects.requireNonNull(session, "session");
        this.source = Objects.requireNonNull(source, "source"); this.motion = motion;
        if (view.getTag(R.id.fluvetro_material) != null) throw new IllegalStateException("View already has a glass material");
        density = view.getResources().getDisplayMetrics().density;
        layoutDirection = view.getLayoutDirection();
        setAppearance(appearance);
        session.watch(this);
        nativeWillNotDraw = view.willNotDraw();
        // ViewGroup can bypass draw(Canvas) entirely when its native background
        // is empty. The binding owns that draw path until it is closed.
        view.setWillNotDraw(false);
        view.setTag(R.id.fluvetro_material, this);
    }

    public final void setAppearance(GlassAppearance value) {
        GlassSession.requireMainThread();
        appearance = Objects.requireNonNull(value, "appearance");
        normalInk.setColorFilter(new PorterDuffColorFilter(value.contentColor, PorterDuff.Mode.SRC_IN));
        selectedInk.setColorFilter(new PorterDuffColorFilter(value.selectedContentColor, PorterDuff.Mode.SRC_IN));
        inkChanged();
    }

    /** Radius is an actual geometry input in pixels, not a component-specific optical preset. */
    public final void setCornerRadius(float pixels) {
        GlassSession.requireMainThread();
        if (Float.isNaN(pixels) || Float.isInfinite(pixels) || pixels < 0) throw new IllegalArgumentException("Radius must be finite and nonnegative");
        if (cornerRadius == pixels) return;
        cornerRadius = pixels; release(); contentChanged(); invalidate();
    }

    /** Uses half the shorter side; this is the default geometry. */
    public final void useCapsuleShape() {
        GlassSession.requireMainThread();
        if (cornerRadius == -1) return;
        cornerRadius = -1; release(); contentChanged(); invalidate();
    }

    /** Sets the relative importance under contention. Default is NORMAL. */
    public final void setPriority(RecordingBudget.Priority priority) {
        GlassSession.requireMainThread();
        session.budget().rank(allocation, Objects.requireNonNull(priority, "priority"), allocation.held);
    }

    private void allocationChanged() {
        if (!registered || closed) return;
        if (!allocation.granted) {
            dropBuffer();
            releaseRenderer();
            lastStatus = MaterialStatus.BUDGET_EXCEEDED;
        }
        view.postInvalidateOnAnimation();
    }

    public final void setMaterialVisible(boolean visible) {
        GlassSession.requireMainThread();
        if (materialVisible == visible) return;
        materialVisible = visible; updateRegistration(); invalidate();
    }

    /** Optional disjoint replay into an ancestor's overlay, clipped to the viewport's visible bounds. */
    public final void setOverflow(ViewGroup owner, View viewport) {
        GlassSession.requireMainThread();
        if (overflow != null) overflow.clear();
        overflow = owner == null ? null : new MaterialOverflow(this, owner, Objects.requireNonNull(viewport, "viewport"));
        release(); invalidate();
    }

    public final MaterialStatus status() {
        if (closed) return MaterialStatus.CLOSED;
        switch (session.state()) {
            case CLOSED: return MaterialStatus.CLOSED;
            case FAILED: return MaterialStatus.FAILED;
            case DISABLED: return MaterialStatus.DISABLED;
            case POLICY_RESTRICTED: return MaterialStatus.POLICY_RESTRICTED;
            default: return lastStatus;
        }
    }

    public final boolean isMaterialReady() { return ready && status() == MaterialStatus.RENDERED; }

    @Override public final void updateRegistration() {
        GlassSession.requireMainThread();
        boolean wanted = !closed && !temporarilyDetached && materialVisible && Build.VERSION.SDK_INT >= 33 && session.enabled()
            && view.isAttachedToWindow() && view.isShown() && view.hasWindowFocus()
            && view.getWindowVisibility() == View.VISIBLE && view.isHardwareAccelerated();
        if (wanted == registered) {
            // Native feedback still needs suspension when enhancement was already
            // unavailable or explicitly disabled before the View was hidden.
            if (!wanted) { release(); resetNativePress(); }
            return;
        }
        registered = wanted;
        if (wanted) {
            try {
                connection = Objects.requireNonNull(source.connect(view, this::contentChanged), "backdrop connection");
                observed = view.getViewTreeObserver();
                // The connection checks its own scrolling and content at pre-draw.
                // A tree-wide scroll callback would also invalidate unrelated sources.
                observed.addOnPreDrawListener(geometry);
                session.attach(this); contentChanged();
            } catch (RuntimeException | LinkageError | OutOfMemoryError unavailable) {
                detach(); session.fail(GlassSession.Failure.INITIALIZATION, unavailable);
            }
        } else {
            disconnect(); release(); resetNativePress(); session.detach(this);
        }
    }

    private void disconnect() {
        if (observed != null && observed.isAlive()) {
            observed.removeOnPreDrawListener(geometry);
        }
        observed = null;
        BackdropSource.Connection previous = connection; connection = null;
        try { if (previous != null) previous.close(); }
        catch (RuntimeException | LinkageError | OutOfMemoryError unavailable) { session.fail(GlassSession.Failure.CLEANUP, unavailable); }
    }

    private boolean geometryChanged() {
        updateRegistration();
        if (!registered) return true;
        geometryChangedByLayout();
        view.getLocationOnScreen(location);
        // Only a selection lens needs the window frame to constrain its horizontal travel.
        if (choiceCount() > 0) view.getWindowVisibleDisplayFrame(visibleWindow);
        try {
            boolean sourceMoved = connection.updateGeometry();
            if (x != location[0] || y != location[1] || sourceMoved) {
                // Pre-draw still belongs to this frame. A posted invalidation
                // alone leaves the previous recording under a moving target.
                x = location[0]; y = location[1]; sourceVersion++; view.invalidate();
            }
        } catch (RuntimeException | LinkageError | OutOfMemoryError unavailable) { session.fail(GlassSession.Failure.RENDERING, unavailable); }
        return true;
    }

    final void contentChanged() {
        if (capturing || closed) return;
        sourceVersion++;
        if (registered && session.allowed()) view.postInvalidateOnAnimation();
    }

    /** Forward content/label invalidation, excluding a draw callback currently being recorded. */
    public final void inkChanged() {
        if (capturing || closed) return;
        inkVersion++;
        if (registered && session.allowed()) view.postInvalidateOnAnimation();
    }

    /** Forward layout/size changes; no global pixel/dp conversion or rounding is introduced. */
    public final void geometryChangedByLayout() {
        float nextDensity = view.getResources().getDisplayMetrics().density;
        if (width == view.getWidth() && height == view.getHeight() && nextDensity == density) return;
        release(); width = view.getWidth(); height = view.getHeight(); density = nextDensity;
        inkVersion++; contentChanged();
    }

    /** Forward onRtlPropertiesChanged after the View resolves its layout direction. */
    public final void directionChanged() {
        int resolved = view.getLayoutDirection();
        // Remeasurement may resolve the same direction between gestures or during a drag.
        // Refresh text and icons without interrupting input unless the physical order changes.
        if (layoutDirection == resolved) { inkChanged(); return; }
        layoutDirection = resolved;
        release(); inkVersion++; contentChanged();
    }

    /** Draws the material and its supplied content. It does not call View.draw or handle clicks. */
    public final boolean draw(Canvas canvas) {
        GlassSession.requireMainThread();
        Objects.requireNonNull(canvas, "canvas");
        if (capturing) throw new IllegalStateException("A backdrop or content callback recursively drew its own material");
        if (restoreAfterTemporaryDetach) { restoreAfterTemporaryDetach = false; temporarilyDetached = false; updateRegistration(); }
        boolean rendered = false;
        waitingForSource = false;
        MaterialStatus outcome = MaterialStatus.NOT_READY;
        int save = canvas.save();
        try {
            outcome = eligibility(canvas);
            if (outcome == MaterialStatus.RENDERED) {
                capturing = true;
                if (renderer == null && Build.VERSION.SDK_INT >= 33) renderer = OpticalRenderer.create();
                if (renderer != null) { renderer.draw(canvas, this); rendered = true; }
            }
        } catch (RuntimeException | LinkageError | OutOfMemoryError unavailable) {
            session.fail(GlassSession.Failure.RENDERING, unavailable); outcome = MaterialStatus.FAILED;
        } finally { capturing = false; canvas.restoreToCount(save); }
        ready = rendered;
        updateElevation(rendered);
        if (rendered) drawFocus(canvas);
        else if (waitingForSource) releaseRenderer();
        else if (outcome == MaterialStatus.BUDGET_EXCEEDED && !allocation.granted) {
            dropBuffer();
            releaseRenderer();
        }
        else release();
        lastStatus = rendered ? MaterialStatus.RENDERED : outcome;
        return rendered;
    }

    private MaterialStatus eligibility(Canvas canvas) {
        if (closed || session.state() == GlassSession.State.CLOSED) return MaterialStatus.CLOSED;
        if (session.state() == GlassSession.State.FAILED) return MaterialStatus.FAILED;
        if (!session.enabled() || !view.isEnabled() || !materialVisible) return MaterialStatus.DISABLED;
        if (!session.allowed()) return MaterialStatus.POLICY_RESTRICTED;
        if (Build.VERSION.SDK_INT < 33 || !canvas.isHardwareAccelerated() || !view.isHardwareAccelerated()) return MaterialStatus.UNSUPPORTED;
        if (!registered || connection == null) return MaterialStatus.NOT_READY;
        BackdropSource.Availability contentState = contentAvailability();
        if (contentState != BackdropSource.Availability.READY) return contentState == BackdropSource.Availability.UNSUPPORTED
            ? MaterialStatus.UNSUPPORTED : MaterialStatus.NOT_READY;
        BackdropSource.Availability sourceState = connection.availability();
        if (sourceState != BackdropSource.Availability.READY) return sourceState == BackdropSource.Availability.UNSUPPORTED
            ? MaterialStatus.UNSUPPORTED : MaterialStatus.NOT_READY;
        prepareMargins();
        session.budget().rank(allocation, allocation.priority, ready && held());
        if (!GlassGeometry.reserve(session.budget(), allocation, getWidth(), getHeight(), density,
            choiceCount(), marginX, marginY, connection.bufferPixels())) return MaterialStatus.BUDGET_EXCEEDED;
        BackdropSource.Availability prepared = connection.prepare();
        if (prepared == BackdropSource.Availability.READY) return MaterialStatus.RENDERED;
        if (prepared == BackdropSource.Availability.UNSUPPORTED) return MaterialStatus.UNSUPPORTED;
        waitingForSource = true;
        return MaterialStatus.NOT_READY;
    }

    void prepareMargins() { marginX = marginY = 0; }
    BackdropSource.Availability contentAvailability() { return BackdropSource.Availability.READY; }
    abstract int choiceCount();
    abstract void drawLabels(Canvas canvas, float width, float height, boolean colored, float scale);
    void drawFocus(Canvas canvas) { }
    final void drawSource(Canvas canvas) { connection.draw(canvas); }
    final int getWidth() { return view.getWidth(); }
    final int getHeight() { return view.getHeight(); }
    final float dp(float value) { return value * density; }
    final float radius(float width, float height) { return Math.min(cornerRadius < 0 ? height / 2 : cornerRadius, Math.min(width, height) / 2); }
    final int bodyTint() { return appearance.bodyTint; }
    final boolean dark() { return appearance.dark; }
    final int focusColor() { return appearance.selectedContentColor; }
    final long sourceVersion() { return sourceVersion; }
    final long inkVersion() { return inkVersion; }
    float panelOffset() { return 0; }
    float visualPosition() { return 0; }
    float slotWidth() { return 0; }
    float lensX() { return 0; }
    float lensScaleX() { return 1; }
    float lensScaleY() { return 1; }
    float glowCenterX() { return getWidth() / 2f; }
    boolean held() { return false; }

    final void drawOverflow(Canvas canvas) {
        if (!ready || renderer == null) return;
        try { renderer.drawOverflow(canvas); }
        catch (RuntimeException | LinkageError | OutOfMemoryError unavailable) { session.fail(GlassSession.Failure.RENDERING, unavailable); }
    }

    private void updateElevation(boolean enhanced) {
        if (enhanced == opticalElevation) return;
        if (enhanced) { nativeElevation = view.getElevation(); view.setElevation(0); }
        else view.setElevation(nativeElevation);
        opticalElevation = enhanced;
    }

    final void startFrameTime(long timeNanos) { if (frameTime == 0) frameTime = timeNanos; }
    final void kick() {
        // Protect an ongoing drag even if another control draws before our next frame.
        if (ready && held()) session.budget().rank(allocation, allocation.priority, true);
        if (!posted && registered && ready && session.allowed() && motion.running()) {
            posted = true; Choreographer.getInstance().postFrameCallback(this);
        }
    }
    @Override public final void doFrame(long now) {
        posted = false;
        if (!registered || !session.allowed() || !view.isShown()) { stopMotion(); return; }
        now = Math.max(now, frameTime);
        double seconds = frameTime == 0 ? 0 : (now - frameTime) / 1e9 / session.animationScale();
        frameTime = now; motion.step(seconds); invalidate();
        if (motion.running()) kick(); else frameTime = 0;
    }
    void interrupted() { }
    private void stopMotion() {
        if (posted) Choreographer.getInstance().removeFrameCallback(this);
        posted = false; frameTime = 0; interrupted(); motion.stop();
    }
    private void dropBuffer() {
        if (connection == null) return;
        try { connection.releaseBuffer(); }
        catch (RuntimeException | LinkageError | OutOfMemoryError unavailable) { session.fail(GlassSession.Failure.CLEANUP, unavailable); }
    }

    @Override public final void release() {
        session.budget().release(allocation);
        dropBuffer();
        releaseRenderer();
    }

    private void releaseRenderer() {
        ready = false; lastStatus = MaterialStatus.NOT_READY; stopMotion(); updateElevation(false);
        if (overflow != null) overflow.clear();
        Renderer previous = renderer; renderer = null;
        try { if (previous != null) previous.release(); }
        catch (RuntimeException | LinkageError | OutOfMemoryError unavailable) { session.fail(GlassSession.Failure.CLEANUP, unavailable); }
    }
    public final void detach() {
        registered = false; disconnect(); release(); resetNativePress(); session.detach(this);
    }
    public final void focusChanged(boolean focused) {
        if (!focused) { release(); resetNativePress(); }
        updateRegistration(); invalidate();
    }
    public final void startTemporaryDetach() { temporarilyDetached = true; restoreAfterTemporaryDetach = false; detach(); }
    public final void finishTemporaryDetach() { restoreAfterTemporaryDetach = true; invalidate(); }
    public final void attached() { temporarilyDetached = false; restoreAfterTemporaryDetach = false; updateRegistration(); }
    private void resetNativePress() { view.setPressed(false); view.jumpDrawablesToCurrentState(); }
    @Override public final void invalidate() { view.invalidate(); if (overflow != null) overflow.invalidateSelf(); }
    @Override public final void close() {
        GlassSession.requireMainThread();
        if (closed) return;
        closed = true; detach(); session.unwatch(this);
        view.setWillNotDraw(nativeWillNotDraw);
        if (view.getTag(R.id.fluvetro_material) == this) view.setTag(R.id.fluvetro_material, null);
    }
}
