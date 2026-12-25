package com.sandrox.fluvetro;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import java.util.Objects;

/**
 * Adds a draggable lens to equal-width native controls in a horizontal group.
 * Call {@link #syncSelection(int)} once with the initial selection and again
 * when the host accepts or restores a choice. A drag previews a choice without
 * changing the selected index. On a valid release the target child's
 * {@link View#performClick()} runs once, just as it does for a tap.
 */
public final class GlassSelection extends GlassMaterial {
    /** Evaluated on release. The preview can differ from the item under the finger. */
    public enum DragReleasePolicy {
        /** Commit the logical preview target, even outside the group. */
        PREVIEW,
        /** Commit the preview target only within the group's original bounds. */
        INSIDE,
        /** Commit the child under the release point, excluding group padding. */
        HIT_ITEM
    }

    public interface Content {
        /** Draw only this child's native label/icon in child-local coordinates. */
        void drawLabel(Canvas canvas, int index);
    }
    private final ViewGroup group;
    private final Content content;
    private final boolean allowVerticalScroll;
    private final SelectionMotion selection;
    private DragReleasePolicy dragReleasePolicy = DragReleasePolicy.PREVIEW;
    private final Paint focus = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final PathInterpolator easeOut = new PathInterpolator(0, 0, .58f, 1);
    private boolean initialized, pending, dragging, parentClaimed;
    private int pointer = -1;
    private float lastX, downX, downY;

    /**
     * Binds a group with a 4 dp inset on every edge. Supply one drawing callback for
     * the labels and let each child handle clicks. Set {@code allowVerticalScroll}
     * to give a vertically scrolling parent the first opportunity to handle vertical drags.
     *
     * @param count number of children in the group, at least two
     */
    public GlassSelection(ViewGroup group, GlassSession session, BackdropSource source, GlassAppearance appearance,
                          int count, boolean allowVerticalScroll, Content content) {
        super(requireContent(group, content), session, source, appearance, new SelectionMotion(count));
        this.group = group; this.content = content;
        this.allowVerticalScroll = allowVerticalScroll; selection = (SelectionMotion) motion;
    }

    private static ViewGroup requireContent(ViewGroup group, Content content) { Objects.requireNonNull(content, "content"); return group; }

    /** Returns the last index accepted by the host, initially zero. */
    public int selectedIndex() { return selection.selected(); }
    /** Returns the logical target of the moving lens, independent of its animated position. */
    public int previewTargetIndex() { return selection.destination(); }
    public boolean isPreviewing() { return selection.held(); }

    /** Changing the policy during a drag cancels that gesture without clicking a child. */
    public void setDragReleasePolicy(DragReleasePolicy policy) {
        GlassSession.requireMainThread();
        if (dragReleasePolicy == policy) return;
        dragReleasePolicy = Objects.requireNonNull(policy, "policy");
        if (selection.held()) cancelGesture();
    }

    /** Sets the zero-based selection without invoking a click or an application callback. */
    public void syncSelection(int index) {
        GlassSession.requireMainThread();
        if (!initialized || index != selection.selected()) {
            clearPointer(); selection.sync(index, initialized && isMaterialReady(), getHeight() / density);
            initialized = true; kick();
        }
    }

    @Override BackdropSource.Availability contentAvailability() {
        if (group.getChildCount() != selection.count()) return BackdropSource.Availability.NOT_READY;
        for (int index = 0; index < group.getChildCount(); index++) {
            View child = group.getChildAt(index);
            if (child.getWidth() <= 0 || child.getHeight() <= 0 || child.getVisibility() != View.VISIBLE) return BackdropSource.Availability.NOT_READY;
            int visualIndex = group.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? selection.count() - 1 - index : index;
            float expectedCenter = dp(4) + (visualIndex + .5f) * slotWidth();
            // Allow native integer layout rounding, but do not paint a horizontal
            // selector over a vertical/reflowed or unequal-slot native layout.
            if (Math.abs((child.getLeft() + child.getRight()) / 2f - expectedCenter) > 1.5f
                || Math.abs(child.getWidth() - slotWidth()) > 1.5f
                || Math.abs(child.getTop() - dp(4)) > 1.5f
                || Math.abs(child.getHeight() - (getHeight() - dp(8))) > 1.5f) return BackdropSource.Availability.UNSUPPORTED;
        }
        return BackdropSource.Availability.READY;
    }
    @Override int choiceCount() { return selection.count(); }
    @Override boolean held() { return selection.held(); }
    @Override float slotWidth() { return (getWidth() - dp(8)) / selection.count(); }
    @Override float visualPosition() {
        return group.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL
            ? selection.count() - 1 - (float) selection.position.value : (float) selection.position.value;
    }
    @Override float panelOffset() {
        float fraction = Math.max(-1, Math.min(1, (float) motion.panel.value / getWidth()));
        return dp(4) * Math.signum(fraction) * easeOut.getInterpolation(Math.abs(fraction));
    }
    @Override float lensX() {
        float desired = dp(4) + visualPosition() * slotWidth() + panelOffset();
        if (visibleWindow.isEmpty()) return desired;
        return GlassGeometry.constrainLens(desired, slotWidth(), lensScaleX(),
            visibleWindow.left - x + dp(1), visibleWindow.right - x - dp(1));
    }
    @Override float lensScaleX() {
        return (float) motion.scaleX.value / (1 - Math.max(-.2f, Math.min(.2f, (float) motion.speed.value / 10 * .75f)));
    }
    @Override float lensScaleY() {
        return (float) motion.scaleY.value * (1 - Math.max(-.2f, Math.min(.2f, (float) motion.speed.value / 10 * .25f)));
    }
    @Override float glowCenterX() { return (visualPosition() + .5f) * slotWidth() + panelOffset(); }

    @Override void prepareMargins() {
        marginX = marginY = 0;
        if (overflow == null || (!motion.running() && !selection.held()) || getWidth() <= dp(8) || getHeight() <= dp(8)) return;
        float growth = dp(8) * motion.progress(), slot = slotWidth(), scale = lensScaleX();
        float left = lensX() - (scale - 1) * slot / 2;
        marginX = 1 + (int) Math.ceil(Math.max(Math.abs(panelOffset()) + growth, Math.max(-left, left + scale * slot - getWidth())));
        marginY = 1 + (int) Math.ceil(Math.max(growth * getHeight() / getWidth(), (lensScaleY() * (getHeight() - dp(8)) - getHeight()) / 2));
    }

    @Override void drawLabels(Canvas canvas, float width, float height, boolean colored, float scale) {
        int layer = canvas.saveLayer(0, 0, width, height, colored ? selectedInk : normalInk);
        try {
            float vertical = (height - getHeight()) / 2;
            for (int index = 0; index < group.getChildCount(); index++) {
                View child = group.getChildAt(index);
                int save = canvas.save();
                try {
                    canvas.translate(child.getLeft(), child.getTop() + vertical);
                    canvas.scale(scale, scale, child.getWidth() / 2f, child.getHeight() / 2f);
                    content.drawLabel(canvas, index);
                } finally { canvas.restoreToCount(save); }
            }
        } finally { canvas.restoreToCount(layer); }
    }
    @Override void drawFocus(Canvas canvas) {
        if (group.isInTouchMode()) return;
        focus.setColor(focusColor()); focus.setStyle(Paint.Style.STROKE); focus.setStrokeWidth(dp(2));
        for (int index = 0; index < group.getChildCount(); index++) {
            View child = group.getChildAt(index);
            if (child.hasFocus()) canvas.drawRoundRect(child.getLeft() + dp(2), child.getTop() + dp(2),
                child.getRight() - dp(2), child.getBottom() - dp(2), dp(25), dp(25), focus);
        }
    }

    /** Forward onInterceptTouchEvent before the ViewGroup's own implementation. */
    public boolean intercept(MotionEvent event) {
        if (!group.isEnabled()) { if (selection.held()) cancelGesture(); return false; }
        if (!isMaterialReady()) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastX = downX = event.getX(); downY = event.getY(); pointer = event.getPointerId(0);
                View current = group.getChildAt(selection.selected());
                if (current != null && current.isEnabled() && hitSelection(current, downX)) {
                    startFrameTime(event.getEventTime() * 1_000_000L);
                    pending = allowVerticalScroll; dragging = !allowVerticalScroll;
                    selection.hold(getHeight() / density); if (!allowVerticalScroll) parentIntercept(true);
                    kick(); return !allowVerticalScroll;
                }
                return false;
            case MotionEvent.ACTION_MOVE:
                int at = event.findPointerIndex(pointer);
                if (pending && at < 0) { cancelGesture(); return false; }
                if (pending) {
                    float dx = event.getX(at) - downX, dy = event.getY(at) - downY;
                    int slop = ViewConfiguration.get(group.getContext()).getScaledTouchSlop();
                    if (Math.abs(dy) > slop && Math.abs(dy) >= Math.abs(dx)) { cancelGesture(); return false; }
                    if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy)) {
                        pending = false; dragging = true; parentIntercept(true); return true;
                    }
                }
                return dragging;
            case MotionEvent.ACTION_POINTER_UP:
                if (pending && event.getPointerId(event.getActionIndex()) == pointer) {
                    int next = event.getActionIndex() == 0 ? 1 : 0;
                    if (next < event.getPointerCount()) {
                        pointer = event.getPointerId(next); lastX = downX = event.getX(next); downY = event.getY(next);
                    } else cancelGesture();
                }
                return dragging;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (pending) cancelGesture();
                return dragging;
            default: return dragging;
        }
    }

    /** Forward onTouchEvent. Successful release uses the native child's performClick exactly once. */
    public boolean touch(MotionEvent event) {
        if (!group.isEnabled()) { if (selection.held()) cancelGesture(); return false; }
        if (!isMaterialReady()) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: return true;
            case MotionEvent.ACTION_MOVE:
                int at = event.findPointerIndex(pointer);
                if (at < 0) { cancelGesture(); return true; }
                dragTo(event.getX(at)); return true;
            case MotionEvent.ACTION_POINTER_UP:
                if (event.getPointerId(event.getActionIndex()) == pointer) {
                    int next = event.getActionIndex() == 0 ? 1 : 0;
                    if (next < event.getPointerCount()) { pointer = event.getPointerId(next); lastX = event.getX(next); }
                    else cancelGesture();
                }
                return true;
            case MotionEvent.ACTION_UP:
                int released = event.findPointerIndex(pointer);
                if (selection.held() && released >= 0) {
                    float x = event.getX(released);
                    dragTo(x);
                    int destination = releaseIndex(x, event.getY(released));
                    View child = destination < 0 ? null : group.getChildAt(destination);
                    if (child == null || !child.isEnabled() || child.getVisibility() != View.VISIBLE
                        || contentAvailability() != BackdropSource.Availability.READY) { cancelGesture(); return true; }
                    selection.settle(destination, getHeight() / density); clearPointer();
                    child.performClick();
                    // Native state remains authoritative if the owner rejects or ignores the action.
                    if (selection.selected() != destination) selection.cancel(getHeight() / density);
                    kick();
                } else cancelGesture();
                return true;
            case MotionEvent.ACTION_CANCEL: cancelGesture(); return true;
            default: return true;
        }
    }

    private int releaseIndex(float x, float y) {
        if (dragReleasePolicy == DragReleasePolicy.PREVIEW) return selection.destination();
        if (x < 0 || x >= group.getWidth() || y < 0 || y >= group.getHeight()) return -1;
        if (dragReleasePolicy == DragReleasePolicy.INSIDE) return selection.destination();
        // Layout coordinates already account for RTL and integer slot rounding.
        for (int i = 0; i < group.getChildCount(); i++) {
            View item = group.getChildAt(i);
            if (x >= item.getLeft() && x < item.getRight() && y >= item.getTop() && y < item.getBottom()) return i;
        }
        return -1;
    }

    private boolean hitSelection(View current, float x) {
        // A new drag may catch the moving lens or start on the native item it is settling onto.
        if (x >= current.getLeft() && x < current.getRight()) return true;
        float left = lensX();
        return x >= left && x <= left + slotWidth();
    }

    private void dragTo(float value) {
        float delta = value - lastX; lastX = value;
        if (selection.held()) {
            selection.drag(delta / slotWidth() * (group.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? -1 : 1), delta);
            invalidate(); kick();
        }
    }
    private void cancelGesture() { selection.cancel(getHeight() / density); clearPointer(); kick(); }
    private void clearPointer() { pointer = -1; pending = false; dragging = false; parentIntercept(false); }
    private void parentIntercept(boolean disallow) {
        if (parentClaimed == disallow) return;
        parentClaimed = disallow;
        if (group.getParent() != null) group.getParent().requestDisallowInterceptTouchEvent(disallow);
    }
    @Override void interrupted() { clearPointer(); }
}
