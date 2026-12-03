package com.sandrox.fluvetro;

import android.graphics.Rect;
import java.util.Objects;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;

/** Native press feedback whose pending animations cannot outlive the visible control. */
public final class PressFeedback extends LayerDrawable {
    private boolean hadPress;

    /**
     * Wraps one view's native ripple without changing its colors or geometry.
     * Its content and mask must expose ConstantState so pending animations can
     * be discarded by recreating the same drawable. Do not share this wrapper.
     */
    public PressFeedback(RippleDrawable ripple) {
        super(new Drawable[] {requireRecreatable(ripple)});
    }

    private static RippleDrawable requireRecreatable(RippleDrawable ripple) {
        Objects.requireNonNull(ripple, "ripple");
        if (ripple.getConstantState() == null) throw new IllegalArgumentException("Native ripple content must be recreatable");
        return ripple;
    }

    @Override protected boolean onStateChange(int[] state) {
        if (pressed(state)) hadPress = true;
        return super.onStateChange(state);
    }

    @Override public boolean setVisible(boolean visible, boolean restart) {
        if (visible && !isVisible()) discardPress();
        return super.setVisible(visible, restart);
    }

    @Override public void jumpToCurrentState() {
        if (!pressed(getState())) discardPress();
        super.jumpToCurrentState();
    }

    private void discardPress() {
        if (!hadPress) return;
        Drawable previous = getDrawable(0);
        // Patterned RippleDrawable queues its first animation until draw(). Neither
        // hiding nor jumpToCurrentState clears that pending start on affected systems.
        // A fresh native drawable keeps the recipe without replaying an old touch.
        Drawable replacement = Objects.requireNonNull(previous.getConstantState(), "Native ripple content is no longer recreatable").newDrawable().mutate();
        previous.jumpToCurrentState();
        setDrawable(0, replacement);
        replacement.setLayoutDirection(getLayoutDirection());
        replacement.setLevel(getLevel());
        replacement.setVisible(isVisible(), false);
        replacement.setState(getState());
        Rect hotspot = new Rect(); getHotspotBounds(hotspot);
        replacement.setHotspotBounds(hotspot.left, hotspot.top, hotspot.right, hotspot.bottom);
        hadPress = pressed(getState());
        invalidateSelf();
    }

    @Override public ConstantState getConstantState() {
        // These per-view feedback instances also own lifecycle state; cloning a plain
        // LayerDrawable would drop that behavior.
        return null;
    }

    private static boolean pressed(int[] state) {
        for (int value : state) if (value == android.R.attr.state_pressed) return true;
        return false;
    }
}
