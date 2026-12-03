package com.sandrox.fluvetro;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Test-owned native content, independent surfaces and a generic choice group. */
public final class MaterialTestActivity extends Activity {
    FrameLayout root;
    GlassSession session;
    ViewBackdrop backdrop;
    CountingSource source;
    Background background;
    GlassLayout pill, circle, rectangle;
    Choices choices;
    int clicks;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        root = new FrameLayout(this); root.setClipChildren(false); setContentView(root);
        background = new Background(this); root.addView(background, new FrameLayout.LayoutParams(-1, -1));
        backdrop = new ViewBackdrop(background, getWindow(), Color.WHITE); source = new CountingSource(backdrop);
        session = new GlassSession(this); session.setEnabled(true);
        GlassAppearance appearance = new GlassAppearance(false, Color.DKGRAY, 0xFF7654D5);
        pill = surface(appearance, "Action", 124, 48, 24, 120);
        pill.setOnClickListener(view -> clicks++);
        circle = surface(appearance, "+", 48, 48, 204, 120);
        rectangle = surface(appearance, "Details", 140, 56, 24, 220);
        rectangle.material().setCornerRadius(dp(8));
        choices = new Choices(this, session, source, appearance);
        root.addView(choices, positioned(300, 56, 24, 330));
    }

    private GlassLayout surface(GlassAppearance appearance, String label, int width, int height, int left, int top) {
        GlassLayout surface = new GlassLayout(this, session, source, appearance);
        GradientDrawable fallback = new GradientDrawable(); fallback.setColor(0xFFE4E1EC); fallback.setCornerRadius(dp(height / 2));
        surface.setBackground(fallback); surface.setFocusable(true);
        TextView text = new TextView(this); text.setText(label); text.setTextSize(16); text.setGravity(android.view.Gravity.CENTER);
        surface.addView(text, new FrameLayout.LayoutParams(-1, -1));
        root.addView(surface, positioned(width, height, left, top));
        return surface;
    }
    FrameLayout.LayoutParams positioned(int width, int height, int left, int top) {
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(dp(width), dp(height));
        params.leftMargin = dp(left); params.topMargin = dp(top); return params;
    }
    int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    void changeBackground() { background.phase += dp(17); background.invalidate(); backdrop.invalidate(); }
    @Override protected void onDestroy() { session.close(); super.onDestroy(); }

    static final class CountingSource implements BackdropSource {
        final BackdropSource actual;
        int connections, recordings;
        CountingSource(BackdropSource actual) { this.actual = actual; }
        @Override public Connection connect(View target, Runnable invalidated) {
            Connection connection = actual.connect(target, invalidated); connections++;
            return new Connection() {
                private boolean closed;
                @Override public Availability availability() { return connection.availability(); }
                @Override public boolean updateGeometry() { return connection.updateGeometry(); }
                @Override public void draw(Canvas canvas) { recordings++; connection.draw(canvas); }
                @Override public void close() { if (!closed) { closed = true; connections--; connection.close(); } }
            };
        }
    }

    static final class Background extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        int phase;
        Background(Context context) { super(context); }
        @Override protected void onDraw(Canvas canvas) {
            canvas.drawColor(0xFFF0D9AB);
            int stripe = Math.round(31 * getResources().getDisplayMetrics().density);
            for (int x = -stripe * 2; x < getWidth() + stripe * 2; x += stripe) {
                paint.setColor(((x / stripe) & 1) == 0 ? 0xFF246A91 : 0xFFBA526F);
                canvas.drawRect(x + phase % stripe, 0, x + stripe / 2f + phase % stripe, getHeight(), paint);
            }
            paint.setColor(Color.WHITE); paint.setTextSize(android.util.TypedValue.applyDimension(
                android.util.TypedValue.COMPLEX_UNIT_SP, 24, getResources().getDisplayMetrics()));
            canvas.drawText("Live native background", 18, 80, paint);
        }
    }

    @android.annotation.SuppressLint("ViewConstructor")
    static final class Choices extends LinearLayout {
        final GlassSelection material;
        int commits;
        Choices(Context context, GlassSession session, BackdropSource source, GlassAppearance appearance) {
            super(context); setOrientation(HORIZONTAL); setClipChildren(false); setClipToPadding(false);
            int inset = Math.round(4 * getResources().getDisplayMetrics().density); setPadding(inset, inset, inset, inset);
            material = new GlassSelection(this, session, source, appearance, 3, true,
                (canvas, index) -> ((Choice) getChildAt(index)).drawLabel(canvas));
            for (int index = 0; index < 3; index++) {
                final int selected = index;
                Choice choice = new Choice(context); choice.setText(new String[] {"One", "Two", "Three"}[index]);
                choice.setOnClickListener(view -> {
                    if (material.selectedIndex() != selected) commits++;
                    for (int child = 0; child < getChildCount(); child++) getChildAt(child).setSelected(child == selected);
                    material.syncSelection(selected);
                });
                addView(choice, new LayoutParams(0, -1, 1));
            }
            material.syncSelection(0); getChildAt(0).setSelected(true);
        }
        @Override public void draw(Canvas canvas) { if (!material.draw(canvas)) super.draw(canvas); }
        @Override public boolean onInterceptTouchEvent(MotionEvent event) { return material.intercept(event); }
        @android.annotation.SuppressLint("ClickableViewAccessibility") // The binding dispatches the native child's performClick.
        @Override public boolean onTouchEvent(MotionEvent event) { return material.touch(event) || super.onTouchEvent(event); }
        @Override public void onDescendantInvalidated(View child, View target) {
            if (android.os.Build.VERSION.SDK_INT >= 26) super.onDescendantInvalidated(child, target);
            if (material != null) material.inkChanged();
        }
        @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            super.onLayout(changed, left, top, right, bottom);
            if (changed) material.geometryChangedByLayout(); material.updateRegistration();
        }
        @Override public void onRtlPropertiesChanged(int direction) { super.onRtlPropertiesChanged(direction); if (material != null) material.directionChanged(); }
        @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); material.attached(); }
        @Override protected void onDetachedFromWindow() { material.detach(); super.onDetachedFromWindow(); }
        @Override public void onStartTemporaryDetach() { material.startTemporaryDetach(); super.onStartTemporaryDetach(); }
        @Override public void onFinishTemporaryDetach() { super.onFinishTemporaryDetach(); material.finishTemporaryDetach(); }
        @Override protected void onVisibilityChanged(View changed, int visibility) { super.onVisibilityChanged(changed, visibility); if (material != null) material.updateRegistration(); }
        @Override protected void onWindowVisibilityChanged(int visibility) { super.onWindowVisibilityChanged(visibility); if (material != null) material.updateRegistration(); }
        @Override public void onWindowFocusChanged(boolean focused) { super.onWindowFocusChanged(focused); material.focusChanged(focused); }
    }

    private static final class Choice extends Button {
        Choice(Context context) { super(context); setMinWidth(0); setMinimumWidth(0); setPadding(0, 0, 0, 0); setTextSize(14); }
        @android.annotation.SuppressLint("WrongCall") // Record native text only, excluding the native fallback background.
        void drawLabel(Canvas canvas) { super.onDraw(canvas); }
    }
}
