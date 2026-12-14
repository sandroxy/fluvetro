package com.sandrox.fluvetro.controls;

import android.view.View;
import java.util.Objects;

/**
 * Registers one explicit native background for its attached lifetime. Dispose
 * when its owner is destroyed. Multiple controls may refer to the same name.
 */
public final class GlassSource implements View.OnAttachStateChangeListener, AutoCloseable {
    final View source;
    private final String name;
    private WindowBindings.Channel channel;

    public GlassSource(View source, String name) {
        this.source = Objects.requireNonNull(source, "source");
        this.name = ControlOptions.sourceName(name);
        source.addOnAttachStateChangeListener(this);
        if (source.isAttachedToWindow()) onViewAttachedToWindow(source);
    }

    @Override public void onViewAttachedToWindow(View view) {
        if (channel != null) return;
        channel = WindowBindings.forView(source).channel(name);
        channel.add(this);
    }
    @Override public void onViewDetachedFromWindow(View view) {
        if (channel != null) { channel.remove(this); channel = null; }
    }
    /** Explicit content invalidation for sources that change without invalidating their View. */
    public void invalidate() { if (channel != null) channel.invalidate(); }
    @Override public void close() {
        source.removeOnAttachStateChangeListener(this); onViewDetachedFromWindow(source);
    }
}
