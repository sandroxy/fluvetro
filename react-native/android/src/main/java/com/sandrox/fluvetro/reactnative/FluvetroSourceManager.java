package com.sandrox.fluvetro.reactnative;

import com.facebook.react.uimanager.SimpleViewManager;
import com.facebook.react.uimanager.ThemedReactContext;
import com.facebook.react.uimanager.ViewManagerDelegate;
import com.facebook.react.uimanager.annotations.ReactProp;
import com.facebook.react.viewmanagers.FluvetroSourceManagerDelegate;
import com.facebook.react.viewmanagers.FluvetroSourceManagerInterface;
import com.sandrox.fluvetro.controls.BackdropMarker;

public final class FluvetroSourceManager extends SimpleViewManager<BackdropMarker>
        implements FluvetroSourceManagerInterface<BackdropMarker> {
    private final ViewManagerDelegate<BackdropMarker> delegate = new FluvetroSourceManagerDelegate<>(this);

    @Override protected ViewManagerDelegate<BackdropMarker> getDelegate() { return delegate; }
    @Override public String getName() { return "FluvetroSource"; }
    @Override protected BackdropMarker createViewInstance(ThemedReactContext context) { return new BackdropMarker(context); }

    @ReactProp(name = "sourceName")
    @Override public void setSourceName(BackdropMarker view, String name) { view.setSourceName(name); }
    @ReactProp(name = "revision")
    @Override public void setRevision(BackdropMarker view, int revision) { view.refresh(); }

    @Override public void onDropViewInstance(BackdropMarker view) {
        view.close(); super.onDropViewInstance(view);
    }
}
