package com.sandrox.fluvetro.controls;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.Layout;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.LinearLayout;
import com.sandrox.fluvetro.BackdropSource;
import com.sandrox.fluvetro.GlassMaterial;
import com.sandrox.fluvetro.GlassSelection;
import com.sandrox.fluvetro.GlassSurface;
import com.sandrox.fluvetro.MaterialStatus;
import com.sandrox.fluvetro.PressFeedback;
import org.json.JSONException;

/**
 * A leaf in a framework layout. The Android children own text, clicks, focus and
 * selection. Configuration and discrete events are the only cross-runtime traffic.
 * All calls, including release, run on the Android UI thread.
 */
@android.annotation.SuppressLint("ViewConstructor")
public final class GlassControl extends LinearLayout implements AutoCloseable {
    public interface Listener {
        /** Index is -1 for a surface or cleared control. Only layout events carry a height in dp. */
        void onEvent(String kind, int index, String status, String message, int height);
    }

    private Listener listener;
    private ControlOptions options;
    private GlassMaterial material;
    private String configuration;
    private int selected = -1, requiredHeight;
    private boolean closed, presented = true, pendingLayout, pendingReport, reflow;
    private MaterialStatus lastStatus;
    private final Runnable reportHeight = () -> {
        if (isAttachedToWindow() && requiredHeight > 0) emit("layout", status().name(), "", requiredHeight);
    };
    private final Runnable report = () -> {
        pendingReport = false;
        if (closed || !isAttachedToWindow()) return;
        MaterialStatus status = status();
        if (lastStatus != status) {
            lastStatus = status;
            emit("status", status.name(), "", 0);
        }
    };

    public GlassControl(Context context) {
        super(context);
        setClipChildren(false); setClipToPadding(false); setGravity(Gravity.CENTER);
    }

    public void setListener(Listener value) {
        listener = value; lastStatus = null;
        if (listener != null && material != null) reportStatus();
    }

    /** Replaces all input atomically. A rejected update leaves the last valid configuration intact. */
    public void configure(String json) {
        if (closed) throw new IllegalStateException("Control is closed");
        // Replaying a snapshot after a native selection still has to restore its index.
        if (options != null && configuration.equals(json) && options.selected == selected) return;
        ControlOptions next;
        try { next = new ControlOptions(getContext(), json); }
        catch (JSONException malformed) { emit("error", "INVALID_CONFIGURATION", "Malformed or incomplete configuration", 0); return; }
        catch (IllegalArgumentException | Resources.NotFoundException invalid) {
            emit("error", "INVALID_CONFIGURATION", invalid.getMessage(), 0); return;
        }
        boolean rebuild = options == null || next.items.length != options.items.length
            || !next.source.equals(options.source) || next.baseColor != options.baseColor
            || next.allowVerticalScroll != options.allowVerticalScroll || next.allowTextures != options.allowTextures;
        if (rebuild) {
            unbind(); removeAllViews(); reflow = false;
            setOrientation(HORIZONTAL);
        }
        options = next; configuration = json; selected = options.selected;
        applyContentInset();
        setOnClickListener(options.clickable ? view -> {
            if (presented && options.active && isEnabled()) emit("press", status().name(), "", 0);
        } : null);
        setClickable(options.clickable); setFocusable(options.clickable);
        setImportantForAccessibility(options.clickable || options.selection() ? IMPORTANT_FOR_ACCESSIBILITY_YES : IMPORTANT_FOR_ACCESSIBILITY_NO);
        setContentDescription(options.clickable ? options.items[0].text : null);
        for (int i = 0; i < options.items.length; i++) {
            Label label;
            if (rebuild) {
                label = new Label(getContext());
                if (options.selection()) {
                    final int index = i;
                    label.setOnClickListener(view -> select(index));
                }
                addView(label, new LayoutParams(0, LayoutParams.MATCH_PARENT, 1));
            } else label = (Label) getChildAt(i);
            label.apply(options, i);
        }
        updateInput();
        updateFallback();
        if (material == null) bind();
        else {
            material.setAppearance(options.appearance);
            applyGeometry();
            updatePresentation();
            if (material instanceof GlassSelection) {
                GlassSelection binding = (GlassSelection) material;
                binding.setDragReleasePolicy(options.dragReleasePolicy);
                binding.syncSelection(selected);
            }
        }
        requestLayout(); invalidate(); scheduleLayout();
    }

    /** Withdraws content and input. An attached, cleared control reports NOT_READY. */
    public void clear() {
        if (options == null) return;
        cancelPendingInputEvents();
        unbind(); options = null; configuration = null; selected = -1;
        removeAllViews(); setOnClickListener(null); setClickable(false); setFocusable(false);
        setContentDescription(null); setBackground(null); invalidate();
        reportStatus();
    }

    public MaterialStatus status() {
        if (closed) return MaterialStatus.CLOSED;
        if (options == null || material == null) return MaterialStatus.NOT_READY;
        if (!presented || !options.active || !isEnabled()) return MaterialStatus.DISABLED;
        if (reflow) return MaterialStatus.UNSUPPORTED;
        return material.status();
    }

    /** Page visibility is independent of Android attachment and the user's enabled state. */
    public void setPresented(boolean value) {
        if (presented == value || closed) return;
        presented = value;
        if (options != null) { updateInput(); updatePresentation(); }
    }

    private void updateInput() {
        boolean enabled = presented && options.active && options.enabled;
        setEnabled(enabled && (options.selection() || options.items.length == 0 || options.items[0].enabled));
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).setEnabled(enabled && options.items[i].enabled);
        }
    }

    private void bind() {
        if (closed || options == null || material != null || !isAttachedToWindow()) return;
        WindowBindings root = WindowBindings.forView(this);
        BackdropSource source = (target, invalidated) -> root.channel(options.source).connect(target, invalidated, options.baseColor, options.allowTextures);
        if (options.selection()) {
            GlassSelection binding = new GlassSelection(this, root.session, source, options.appearance, options.items.length,
                options.allowVerticalScroll, (canvas, index) -> ((Label) getChildAt(index)).drawLabel(canvas));
            binding.setDragReleasePolicy(options.dragReleasePolicy);
            binding.syncSelection(selected); material = binding;
        } else {
            material = new GlassSurface(this, root.session, source, options.appearance, this::drawContent);
        }
        applyGeometry();
        if (getParent() instanceof android.view.ViewGroup) {
            android.view.ViewGroup parent = (android.view.ViewGroup) getParent();
            material.setOverflow(parent, parent);
        }
        updatePresentation();
        material.attached(); invalidate();
    }
    private void unbind() {
        removeCallbacks(report); pendingReport = false;
        removeCallbacks(reportHeight); requiredHeight = 0;
        if (material != null) { material.close(); material = null; }
    }
    private void applyGeometry() {
        material.setPriority(options.priority);
        if (options.radius < 0) material.useCapsuleShape();
        else material.setCornerRadius(options.radius * getResources().getDisplayMetrics().density);
    }
    private void updatePresentation() {
        if (material == null) return;
        boolean active = presented && options.active && isEnabled();
        material.setMaterialVisible(active && !reflow);
        if (!active) { cancelPendingInputEvents(); setPressed(false); jumpDrawablesToCurrentState(); }
        reportStatus();
    }
    private void updateFallback() {
        GradientDrawable body = new GradientDrawable();
        body.setColor(options.fallbackColor);
        body.setCornerRadius(options.radius < 0 ? Float.MAX_VALUE : options.radius * getResources().getDisplayMetrics().density);
        setBackground(options.clickable ? feedback(body, options.appearance.contentColor) : body);
    }
    private static PressFeedback feedback(GradientDrawable content, int color) {
        return new PressFeedback(new RippleDrawable(ColorStateList.valueOf((color & 0x00FFFFFF) | 0x33000000), content, null));
    }
    private void select(int index) {
        if (!isEnabled() || !presented || options == null || !options.active || !options.items[index].enabled || index == selected) return;
        selected = index;
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).setSelected(i == selected);
        if (material instanceof GlassSelection) ((GlassSelection) material).syncSelection(index);
        emit("change", status().name(), "", 0);
    }
    private void emit(String kind, String status, String message, int height) {
        if (listener != null && !closed) listener.onEvent(kind, selected, status, message == null ? "" : message, height);
    }
    private void reportStatus() {
        if (listener != null && !pendingReport && isAttachedToWindow() && lastStatus != status()) {
            pendingReport = true; post(report);
        }
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private void drawContent(Canvas canvas) { super.dispatchDraw(canvas); }

    @Override public void draw(Canvas canvas) {
        if (material == null || !material.draw(canvas)) super.draw(canvas);
        else super.onDrawForeground(canvas);
        if (material != null) reportStatus();
    }
    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        return presented && options != null && options.active && isEnabled() && super.dispatchTouchEvent(event);
    }
    @Override public boolean onInterceptTouchEvent(MotionEvent event) {
        return material instanceof GlassSelection && ((GlassSelection) material).intercept(event);
    }
    @android.annotation.SuppressLint("ClickableViewAccessibility") // The binding dispatches the native child's performClick.
    @Override public boolean onTouchEvent(MotionEvent event) {
        return (material instanceof GlassSelection && ((GlassSelection) material).touch(event)) || super.onTouchEvent(event);
    }
    @Override protected void drawableStateChanged() {
        super.drawableStateChanged();
        if (material instanceof GlassSurface) ((GlassSurface) material).stateChanged();
    }
    @Override public void drawableHotspotChanged(float x, float y) {
        super.drawableHotspotChanged(x, y);
        if (material instanceof GlassSurface) ((GlassSurface) material).hotspotChanged(x, y);
    }
    @Override public void onDescendantInvalidated(View child, View target) {
        if (android.os.Build.VERSION.SDK_INT >= 26) super.onDescendantInvalidated(child, target);
        if (material != null) material.inkChanged();
    }
    @Override public void onRtlPropertiesChanged(int direction) {
        super.onRtlPropertiesChanged(direction); if (material != null) material.directionChanged();
    }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); bind(); scheduleLayout(); }
    @Override protected void onDetachedFromWindow() {
        removeCallbacks(layoutChildren); pendingLayout = false;
        unbind(); lastStatus = null;
        super.onDetachedFromWindow();
    }
    @Override public void onStartTemporaryDetach() { if (material != null) material.startTemporaryDetach(); super.onStartTemporaryDetach(); }
    @Override public void onFinishTemporaryDetach() { super.onFinishTemporaryDetach(); if (material != null) material.finishTemporaryDetach(); }
    @Override protected void onVisibilityChanged(View view, int visibility) {
        super.onVisibilityChanged(view, visibility); if (material != null) material.updateRegistration();
    }
    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility); if (material != null) material.updateRegistration();
    }
    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused); if (material != null) material.focusChanged(focused);
    }
    @Override public void close() {
        if (closed) return;
        closed = true; listener = null;
        removeCallbacks(layoutChildren); removeCallbacks(report);
        clear();
    }

    // Some framework parents lay out only their managed children. A prop change
    // can require new native label measurements without changing the outer box.
    private final Runnable layoutChildren = () -> {
        pendingLayout = false;
        if (!isAttachedToWindow() || getWidth() <= 0 || getHeight() <= 0 || !isLayoutRequested()) return;
        measure(MeasureSpec.makeMeasureSpec(getWidth(), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(getHeight(), MeasureSpec.EXACTLY));
        layout(getLeft(), getTop(), getRight(), getBottom());
    };
    private void scheduleLayout() {
        if (isAttachedToWindow() && !pendingLayout) { pendingLayout = true; post(layoutChildren); }
    }

    @Override protected void onConfigurationChanged(Configuration next) {
        super.onConfigurationChanged(next);
        if (options == null) return;
        // A framework may consume font-scale changes without recreating the Activity.
        for (int i = 0; i < getChildCount(); i++) ((Label) getChildAt(i)).setTextSize(options.textSize);
        requestLayout(); scheduleLayout();
    }

    private void applyContentInset() {
        int inset = options.selection() ? dp(4) : 0;
        if (getPaddingLeft() != inset || getPaddingRight() != inset ||
            getPaddingTop() != inset || getPaddingBottom() != inset) {
            setPadding(inset, inset, inset, inset);
        }
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        if (options == null || getChildCount() == 0) { super.onMeasure(widthSpec, heightSpec); return; }
        // Framework layout can reset padding after configure(). Slot and lens geometry must agree.
        applyContentInset();
        int contentWidth = Math.max(1, MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight());
        int slot = contentWidth / getChildCount();
        boolean vertical = false;
        if (options.selection()) {
            for (int i = 0; i < getChildCount(); i++) {
                Label child = (Label) getChildAt(i);
                if (child.naturalWidth() > slot) { vertical = true; break; }
            }
        }
        if (reflow != vertical) {
            reflow = vertical; setOrientation(vertical ? VERTICAL : HORIZONTAL);
            for (int i = 0; i < getChildCount(); i++) {
                LayoutParams params = (LayoutParams) getChildAt(i).getLayoutParams();
                params.width = vertical ? LayoutParams.MATCH_PARENT : 0;
                params.height = vertical ? 0 : LayoutParams.MATCH_PARENT;
            }
            updatePresentation();
        }
        int tallest = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View label = getChildAt(i);
            label.measure(MeasureSpec.makeMeasureSpec(vertical ? contentWidth : slot, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            tallest = Math.max(tallest, label.getMeasuredHeight());
        }
        int minimum = tallest * (vertical ? getChildCount() : 1) + getPaddingTop() + getPaddingBottom();
        int height = (int) Math.ceil(minimum / getResources().getDisplayMetrics().density);
        if (requiredHeight != height) {
            // Several measurements can precede dispatch, even returning to the
            // same height. Only the current binding may report the final value.
            removeCallbacks(reportHeight);
            requiredHeight = height;
            post(reportHeight);
        }
        super.onMeasure(widthSpec, heightSpec);
    }
    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (material != null) {
            if (changed) material.geometryChangedByLayout();
            material.updateRegistration();
        }
    }

    @Override public CharSequence getAccessibilityClassName() {
        return isClickable() ? Button.class.getName() : super.getAccessibilityClassName();
    }
    @SuppressWarnings("deprecation")
    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        if (options != null && options.selection()) {
            info.setCollectionInfo(AccessibilityNodeInfo.CollectionInfo.obtain(reflow ? getChildCount() : 1,
                reflow ? 1 : getChildCount(), false, AccessibilityNodeInfo.CollectionInfo.SELECTION_MODE_SINGLE));
        }
    }

    private static final class Label extends Button {
        Label(Context context) {
            super(context, null, 0);
            setGravity(Gravity.CENTER); setMinHeight(0); setMinWidth(0);
            setMinimumHeight(0); setMinimumWidth(0); setPadding(0, 0, 0, 0); setAllCaps(false);
            setSingleLine(false); setEllipsize(null);
        }
        void apply(ControlOptions config, int index) {
            ControlOptions.Item item = config.items[index];
            setText(item.text); setTextSize(config.textSize);
            setCompoundDrawablesWithIntrinsicBounds(null, item.icon, null, null);
            int selected = config.appearance.selectedContentColor, normal = config.appearance.contentColor;
            // The lens draws labels directly. Resolve opacity in the mask for both
            // an individually disabled item and an entire disabled group.
            TypedValue value = new TypedValue();
            float opacity = getContext().getTheme().resolveAttribute(android.R.attr.disabledAlpha, value, true)
                && value.type == TypedValue.TYPE_FLOAT ? value.getFloat() : .5f;
            setTextColor(new ColorStateList(new int[][] {
                {-android.R.attr.state_enabled, android.R.attr.state_selected},
                {-android.R.attr.state_enabled}, {android.R.attr.state_selected}, {}
            }, new int[] {dim(selected, opacity), dim(normal, opacity), selected, normal}));
            setCompoundDrawableTintList(getTextColors());
            setSelected(config.selected == index);
            setFocusable(config.selection()); setClickable(config.selection());
            setImportantForAccessibility(config.selection() || !config.clickable ? IMPORTANT_FOR_ACCESSIBILITY_YES : IMPORTANT_FOR_ACCESSIBILITY_NO);
            setBackground(config.selection() ? feedback(null, config.appearance.contentColor) : null);
        }
        private static int dim(int color, float opacity) {
            int alpha = Math.round(Color.alpha(color) * Math.max(0, Math.min(1, opacity)));
            return (color & 0x00FFFFFF) | (alpha << 24);
        }
        @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            super.onLayout(changed, left, top, right, bottom);
            // TextView centers its text but pins a top drawable to the padding edge.
            // Offset the icon within the full-sized native focus and click target.
            Drawable icon = getCompoundDrawables()[1];
            if (icon == null || getLayout() == null) return;
            int available = getHeight() - getCompoundPaddingTop() - getCompoundPaddingBottom();
            int offset = Math.max(0, (available - getLayout().getHeight()) / 2);
            icon.setBounds(0, offset, icon.getIntrinsicWidth(), offset + icon.getIntrinsicHeight());
        }
        float naturalWidth() {
            return Math.max(Layout.getDesiredWidth(getText(), getPaint()), getCompoundDrawables()[1] == null
                ? 0 : getCompoundDrawables()[1].getIntrinsicWidth()) + getCompoundPaddingLeft() + getCompoundPaddingRight();
        }
        @android.annotation.SuppressLint("WrongCall") // Native content only. The optical layer owns the background.
        void drawLabel(Canvas canvas) { super.onDraw(canvas); }
        @Override public CharSequence getAccessibilityClassName() {
            return isClickable() ? Button.class.getName() : android.widget.TextView.class.getName();
        }
    }
}
