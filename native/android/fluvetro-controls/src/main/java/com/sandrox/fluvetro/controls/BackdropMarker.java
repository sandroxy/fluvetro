package com.sandrox.fluvetro.controls;

import android.content.Context;
import android.view.View;
import java.util.Objects;

/**
 * A transparent, noninteractive child that explicitly names its immediate native
 * parent as the source. Mount it inside a separate, non-flattened background.
 */
@android.annotation.SuppressLint("ViewConstructor")
public final class BackdropMarker extends View implements AutoCloseable {
    private String name;
    private GlassSource registration;
    public BackdropMarker(Context context) {
        super(context); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    public void setSourceName(String value) {
        if (Objects.equals(name, value)) return;
        unregister();
        name = ControlOptions.validName(value) ? value : null;
        if (name == null && value != null && !value.isEmpty()) {
            android.util.Log.w("Fluvetro", "Invalid backdrop name. The source has been unregistered.");
        }
        register();
    }
    public void refresh() { if (registration != null) registration.invalidate(); }
    private void register() {
        if (name != null && registration == null && isAttachedToWindow() && getParent() instanceof View) {
            registration = new GlassSource((View) getParent(), name);
        }
    }
    private void unregister() { if (registration != null) { registration.close(); registration = null; } }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); register(); }
    @Override protected void onDetachedFromWindow() { unregister(); super.onDetachedFromWindow(); }
    @Override public void onStartTemporaryDetach() { unregister(); super.onStartTemporaryDetach(); }
    @Override public void onFinishTemporaryDetach() { super.onFinishTemporaryDetach(); register(); }
    @Override public void close() { unregister(); name = null; }
}
