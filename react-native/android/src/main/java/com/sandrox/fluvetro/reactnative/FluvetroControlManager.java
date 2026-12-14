package com.sandrox.fluvetro.reactnative;

import com.facebook.react.bridge.Arguments;
import com.facebook.react.bridge.WritableMap;
import com.facebook.react.uimanager.SimpleViewManager;
import com.facebook.react.uimanager.ThemedReactContext;
import com.facebook.react.uimanager.UIManagerHelper;
import com.facebook.react.uimanager.ViewManagerDelegate;
import com.facebook.react.uimanager.annotations.ReactProp;
import com.facebook.react.uimanager.events.Event;
import com.facebook.react.uimanager.events.EventDispatcher;
import com.facebook.react.viewmanagers.FluvetroControlManagerDelegate;
import com.facebook.react.viewmanagers.FluvetroControlManagerInterface;
import com.sandrox.fluvetro.controls.GlassControl;
import java.util.Collections;
import java.util.Map;

public final class FluvetroControlManager extends SimpleViewManager<GlassControl>
        implements FluvetroControlManagerInterface<GlassControl> {
    private static final String EVENT = "topGlassEvent";
    private final ViewManagerDelegate<GlassControl> delegate = new FluvetroControlManagerDelegate<>(this);

    @Override protected ViewManagerDelegate<GlassControl> getDelegate() { return delegate; }
    @Override public String getName() { return "FluvetroControl"; }

    @Override protected GlassControl createViewInstance(ThemedReactContext context) {
        GlassControl control = new GlassControl(context);
        control.setListener((kind, index, status, message, height) -> {
            EventDispatcher dispatcher = UIManagerHelper.getEventDispatcherForReactTag(context, control.getId());
            if (dispatcher == null) return; // The owning React runtime has been torn down.
            WritableMap payload = Arguments.createMap();
            payload.putString("kind", kind);
            payload.putInt("index", index);
            payload.putString("status", status);
            payload.putString("message", message);
            payload.putInt("height", height);
            dispatcher.dispatchEvent(new GlassEvent(control, payload));
        });
        return control;
    }

    @ReactProp(name = "configuration")
    @Override public void setConfiguration(GlassControl control, String json) {
        if (json == null) control.clear();
        else control.configure(json);
    }

    @Override public Map<String, Object> getExportedCustomDirectEventTypeConstants() {
        return Collections.singletonMap(EVENT, Collections.singletonMap("registrationName", "onGlassEvent"));
    }

    @Override public void onDropViewInstance(GlassControl control) {
        control.close(); super.onDropViewInstance(control);
    }

    private static final class GlassEvent extends Event<GlassEvent> {
        private final WritableMap payload;
        GlassEvent(GlassControl control, WritableMap payload) {
            super(UIManagerHelper.getSurfaceId(control), control.getId());
            this.payload = payload;
        }
        @Override public String getEventName() { return EVENT; }
        @Override public boolean canCoalesce() { return false; }
        @Override protected WritableMap getEventData() { return payload; }
    }
}
