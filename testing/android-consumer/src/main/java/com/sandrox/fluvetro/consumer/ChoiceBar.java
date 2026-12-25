package com.sandrox.fluvetro.consumer;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;

import com.sandrox.fluvetro.BackdropSource;
import com.sandrox.fluvetro.GlassAppearance;
import com.sandrox.fluvetro.GlassSelection;
import com.sandrox.fluvetro.GlassSession;

/** Two native choices. The same click handler accepts taps, accessibility actions and drag releases. */
@SuppressLint("ViewConstructor") // A session and backdrop are required at construction, so XML inflation is unsupported.
public final class ChoiceBar extends LinearLayout implements AutoCloseable {
    public interface Listener {
        void onChoice(int index);
    }

    private final GlassSelection selection;
    private final GlassAppearance appearance;

    public ChoiceBar(Context context, GlassSession session, BackdropSource backdrop,
                     GlassAppearance appearance, int initialIndex, Listener listener) {
        super(context);
        this.appearance = appearance;
        setOrientation(HORIZONTAL);
        int inset = dp(4);
        setPadding(inset, inset, inset, inset);
        GradientDrawable fallback = new GradientDrawable();
        fallback.setColor(appearance.dark ? 0xFF24242A : 0xFFF7F7FA);
        fallback.setCornerRadius(dp(28));
        setBackground(fallback);
        addChoice(R.string.circles, listener);
        addChoice(R.string.stripes, listener);

        selection = new GlassSelection(this, session, backdrop, appearance, getChildCount(),
                false, (canvas, index) -> ((Choice) getChildAt(index)).drawLabel(canvas));
        selection.setDragReleasePolicy(GlassSelection.DragReleasePolicy.INSIDE);
        select(initialIndex);
    }

    private void addChoice(int title, Listener listener) {
        int index = getChildCount();
        Choice child = new Choice(getContext());
        child.setText(title);
        child.setGravity(Gravity.CENTER);
        child.setMinHeight(dp(48));
        child.setMinWidth(0);
        child.setSingleLine(false);
        child.setAllCaps(false);
        child.setEllipsize(null);
        child.setOnClickListener(view -> {
            if (index == selection.selectedIndex()) return;
            select(index);
            listener.onChoice(index);
        });
        addView(child, new LayoutParams(0, LayoutParams.MATCH_PARENT, 1));
    }

    /** Restore a value supplied by the app without reporting another user action. */
    public void select(int index) {
        selection.syncSelection(index);
        for (int i = 0; i < getChildCount(); i++) {
            Choice child = (Choice) getChildAt(i);
            child.setSelected(i == index);
            child.setTextColor(i == index ? appearance.selectedContentColor : appearance.contentColor);
        }
        selection.inkChanged();
    }

    public void setPresented(boolean visible) {
        selection.setMaterialVisible(visible);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override public void draw(Canvas canvas) {
        if (!selection.draw(canvas)) super.draw(canvas);
        else super.onDrawForeground(canvas);
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent event) {
        return selection.intercept(event);
    }

    // GlassSelection invokes the target button's performClick(). The bar itself has no action.
    @SuppressLint("ClickableViewAccessibility")
    @Override public boolean onTouchEvent(MotionEvent event) {
        return selection.touch(event) || super.onTouchEvent(event);
    }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (changed) selection.geometryChangedByLayout();
        selection.updateRegistration();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        selection.attached();
    }

    @Override protected void onDetachedFromWindow() {
        selection.detach();
        super.onDetachedFromWindow();
    }

    @Override public void onStartTemporaryDetach() {
        selection.startTemporaryDetach();
        super.onStartTemporaryDetach();
    }

    @Override public void onFinishTemporaryDetach() {
        super.onFinishTemporaryDetach();
        selection.finishTemporaryDetach();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        selection.focusChanged(focused);
    }

    @Override protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (selection != null) selection.updateRegistration();
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (selection != null) selection.updateRegistration();
    }

    @Override public void onRtlPropertiesChanged(int direction) {
        super.onRtlPropertiesChanged(direction);
        if (selection != null) selection.directionChanged();
    }

    @Override public void onDescendantInvalidated(View child, View target) {
        if (android.os.Build.VERSION.SDK_INT >= 26) super.onDescendantInvalidated(child, target);
        if (selection != null) selection.inkChanged();
    }

    @Override public void close() {
        selection.close();
    }

    private static final class Choice extends Button {
        Choice(Context context) { super(context); }

        // Draw only the label into the lens. The normal button keeps its own background.
        @SuppressLint("WrongCall") // View.draw() would also record the native button background.
        void drawLabel(Canvas canvas) { super.onDraw(canvas); }
    }
}
