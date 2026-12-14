package com.sandrox.fluvetro;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;

/** Replays one display list through a disjoint clip without changing native input bounds. */
final class MaterialOverflow extends Drawable {
    private final GlassMaterial material;
    private final ViewGroup owner;
    private final View viewport;
    private final int[] origin = new int[2], location = new int[2];
    private final int[] rootOrigin = new int[2];
    private final Rect visible = new Rect();
    private int left, top;
    private boolean attached;

    MaterialOverflow(GlassMaterial material, ViewGroup owner, View viewport) {
        this.material = material; this.owner = owner; this.viewport = viewport;
        boolean ancestor = false;
        for (View view = material.view; view != null; view = view.getParent() instanceof View ? (View) view.getParent() : null) {
            if (view == owner) { ancestor = true; break; }
        }
        if (!ancestor) throw new IllegalArgumentException("Overflow owner must be an existing ancestor of the material View");
    }

    boolean clipsChild() {
        return owner == material.view.getParent() && owner.getClipChildren();
    }

    void update(int marginX, int marginY) {
        View target = material.view;
        if (!target.getLocalVisibleRect(visible) || !viewport.getGlobalVisibleRect(visible)
            || owner.getWindowToken() != viewport.getWindowToken() || owner.getWindowToken() != target.getWindowToken()) { clear(); return; }
        owner.getLocationOnScreen(origin); target.getLocationOnScreen(location);
        viewport.getRootView().getLocationOnScreen(rootOrigin); visible.offset(rootOrigin[0], rootOrigin[1]);
        int previousLeft = left, previousTop = top;
        left = location[0] - origin[0]; top = location[1] - origin[1];
        visible.offset(-origin[0], -origin[1]);
        if (!visible.intersect(Math.max(0, left - marginX), Math.max(0, top - marginY),
            Math.min(owner.getWidth(), left + target.getWidth() + marginX), Math.min(owner.getHeight(), top + target.getHeight() + marginY))) { clear(); return; }
        boolean moved = previousLeft != left || previousTop != top || !visible.equals(getBounds());
        setBounds(visible);
        if (!attached) owner.getOverlay().add(this);
        else if (moved) invalidateSelf();
        attached = true;
    }

    @Override public void draw(Canvas canvas) {
        if (!attached || android.os.Build.VERSION.SDK_INT < 33 || !canvas.isHardwareAccelerated() || !material.view.isShown()) return;
        int save = canvas.save();
        try {
            canvas.clipRect(getBounds()); canvas.translate(left, top);
            canvas.clipOutRect(0, 0, material.getWidth(), material.getHeight()); material.drawOverflow(canvas);
        } finally { canvas.restoreToCount(save); }
    }

    void clear() { if (attached) { attached = false; owner.getOverlay().remove(this); } }
    @Override public void setAlpha(int alpha) { }
    @Override public void setColorFilter(ColorFilter filter) { }
    @SuppressWarnings("deprecation")
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
