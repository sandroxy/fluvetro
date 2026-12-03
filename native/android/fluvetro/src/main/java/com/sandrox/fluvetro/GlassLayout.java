package com.sandrox.fluvetro;

import android.content.Context;
import android.graphics.Canvas;
import android.view.View;
import android.widget.FrameLayout;

/**
 * Native container for an ordinary glass surface. Children retain their normal
 * layout and accessibility; a clickable container uses View's native input path.
 * Set an ordinary background for fallback and keep source content in a separate
 * sibling hierarchy. Construction is programmatic because ownership is explicit.
 */
@android.annotation.SuppressLint("ViewConstructor")
public final class GlassLayout extends FrameLayout implements AutoCloseable {
    private final GlassSurface material;

    public GlassLayout(Context context, GlassSession session, BackdropSource source, GlassAppearance appearance) {
        super(context);
        setClipChildren(false); setClipToPadding(false);
        material = new GlassSurface(this, session, source, appearance, this::drawNativeContent);
    }

    public GlassSurface material() { return material; }
    private void drawNativeContent(Canvas canvas) { super.dispatchDraw(canvas); }

    @Override public void draw(Canvas canvas) {
        if (!material.draw(canvas)) super.draw(canvas);
        else super.onDrawForeground(canvas);
    }
    @Override protected void drawableStateChanged() {
        super.drawableStateChanged(); if (material != null) material.stateChanged();
    }
    @Override public void drawableHotspotChanged(float x, float y) {
        super.drawableHotspotChanged(x, y); if (material != null) material.hotspotChanged(x, y);
    }
    @Override public void onDescendantInvalidated(View child, View target) {
        if (android.os.Build.VERSION.SDK_INT >= 26) super.onDescendantInvalidated(child, target);
        if (material != null) material.inkChanged();
    }
    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (changed) material.geometryChangedByLayout(); material.updateRegistration();
    }
    @Override public void onRtlPropertiesChanged(int direction) {
        super.onRtlPropertiesChanged(direction); if (material != null) material.directionChanged();
    }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); material.attached(); }
    @Override protected void onDetachedFromWindow() { material.detach(); super.onDetachedFromWindow(); }
    @Override public void onStartTemporaryDetach() { material.startTemporaryDetach(); super.onStartTemporaryDetach(); }
    @Override public void onFinishTemporaryDetach() { super.onFinishTemporaryDetach(); material.finishTemporaryDetach(); }
    @Override protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility); if (material != null) material.updateRegistration();
    }
    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility); if (material != null) material.updateRegistration();
    }
    @Override public void onWindowFocusChanged(boolean focused) { super.onWindowFocusChanged(focused); material.focusChanged(focused); }
    @Override public void close() { material.close(); }
}
