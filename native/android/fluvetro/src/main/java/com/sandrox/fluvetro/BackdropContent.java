package com.sandrox.fluvetro;

import android.graphics.Rect;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.webkit.WebView;
import java.util.ArrayList;

/** Shared index of exceptional layers. Ordinary rows have no per-target entries. */
final class BackdropContent implements ViewTreeObserver.OnPreDrawListener {
    private final ArrayList<View> special = new ArrayList<>();
    private final Rect bounds = new Rect();
    private ViewTreeObserver observer;
    private boolean scanned;

    void observe(View target) {
        if (observer != null && observer.isAlive()) return;
        observer = target.getViewTreeObserver();
        observer.addOnPreDrawListener(this);
    }

    void close() {
        if (observer != null && observer.isAlive()) observer.removeOnPreDrawListener(this);
        observer = null;
        reset();
    }

    void reset() { scanned = false; special.clear(); }

    @Override public boolean onPreDraw() {
        reset();
        return true;
    }

    ArrayList<View> layers(View source) {
        if (!scanned) {
            scan(source);
            scanned = true;
        }
        return special;
    }

    private void scan(View view) {
        if (view.getVisibility() != View.VISIBLE || view.getAlpha() <= 0) return;
        if (view instanceof SurfaceView || view instanceof WebView || view instanceof TextureView
            || view.getLayerType() == View.LAYER_TYPE_SOFTWARE || view.getTag(R.id.fluvetro_material) != null) {
            special.add(view);
        } else if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            // A clipped offscreen branch cannot contribute to any material.
            if (group.getClipChildren() && !group.getGlobalVisibleRect(bounds)) return;
            for (int i = 0; i < group.getChildCount(); i++) scan(group.getChildAt(i));
        }
    }
}
