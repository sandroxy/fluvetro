package com.sandrox.fluvetro;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import java.util.Objects;

/** An ordinary material with no choice count, selected item or selector layers. */
public final class GlassSurface extends GlassMaterial {
    public interface Content {
        /** Draw native content only, in local coordinates; do not call the owning View's draw(). */
        void draw(Canvas canvas);
    }
    private final Content content;
    private boolean preserveContentColors;

    /** Keep the original colors of children such as photos and badges instead of applying contentColor. */
    public void setPreserveContentColors(boolean preserve) {
        GlassSession.requireMainThread();
        if (preserveContentColors == preserve) return;
        preserveContentColors = preserve;
        inkChanged();
    }
    private final Paint focus = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float hotspotX = Float.NaN;

    public GlassSurface(View view, GlassSession session, BackdropSource source, GlassAppearance appearance, Content content) {
        super(requireContent(view, content), session, source, appearance, new PressMotion());
        this.content = content;
    }

    private static View requireContent(View view, Content content) { Objects.requireNonNull(content, "content"); return view; }

    /** Forward drawableStateChanged; native View input remains the sole click owner. */
    public void stateChanged() {
        if (!view.isEnabled()) { release(); invalidate(); return; }
        if (isMaterialReady()) {
            motion.setPressed(view.isPressed(), getHeight() / density);
            if (motion.running()) { startFrameTime(System.nanoTime()); kick(); }
        }
        invalidate();
    }

    /** Forward drawableHotspotChanged without capturing or synthesizing input events. */
    public void hotspotChanged(float x, float y) {
        if (Float.isNaN(x) || Float.isInfinite(x) || Float.isNaN(y) || Float.isInfinite(y)) throw new IllegalArgumentException("Hotspot must be finite");
        if (hotspotX != x) { hotspotX = x; invalidate(); }
    }

    @Override int choiceCount() { return 0; }
    @Override boolean held() { return view.isPressed(); }
    @Override float glowCenterX() { return Float.isNaN(hotspotX) ? getWidth() / 2f : Math.max(0, Math.min(getWidth(), hotspotX)); }
    @Override void interrupted() { hotspotX = Float.NaN; }
    @Override void prepareMargins() {
        marginX = marginY = 0;
        if (overflow == null || (!motion.running() && !held()) || getWidth() <= 0) return;
        float growth = dp(8) * motion.progress();
        marginX = 1 + (int) Math.ceil(growth);
        marginY = 1 + (int) Math.ceil(growth * getHeight() / getWidth());
    }
    @Override void drawFocus(Canvas canvas) {
        if (!view.isFocused() || view.isInTouchMode()) return;
        focus.setColor(focusColor()); focus.setStyle(Paint.Style.STROKE); focus.setStrokeWidth(dp(2));
        float radius = radius(getWidth(), getHeight());
        canvas.drawRoundRect(dp(2), dp(2), getWidth() - dp(2), getHeight() - dp(2), radius, radius, focus);
    }
    @Override void drawLabels(Canvas canvas, float width, float height, boolean colored, float scale) {
        if (preserveContentColors) {
            content.draw(canvas);
            return;
        }
        int layer = canvas.saveLayer(0, 0, width, height, normalInk);
        try { content.draw(canvas); }
        finally { canvas.restoreToCount(layer); }
    }
}
