package com.sandrox.fluvetro.uni;

import android.content.Context;
import io.dcloud.feature.uniapp.UniSDKInstance;
import io.dcloud.feature.uniapp.ui.action.AbsComponentData;
import io.dcloud.feature.uniapp.ui.component.AbsVContainer;
import io.dcloud.feature.uniapp.ui.component.UniComponent;
import io.dcloud.feature.uniapp.ui.component.UniComponentProp;
import com.sandrox.fluvetro.controls.GlassControl;
import java.util.HashMap;
import java.util.Map;

public final class ControlComponent extends UniComponent<GlassControl> {
    public ControlComponent(UniSDKInstance instance, AbsVContainer parent, AbsComponentData data) {
        super(instance, parent, data);
    }

    @Override protected GlassControl initComponentHostView(Context context) {
        GlassControl view = new GlassControl(context);
        view.setListener((kind, index, status, message, height) -> {
            Map<String, Object> detail = new HashMap<>();
            detail.put("kind", kind);
            detail.put("index", index);
            detail.put("status", status);
            detail.put("message", message);
            detail.put("height", height);
            Map<String, Object> event = new HashMap<>();
            event.put("detail", detail);
            fireEvent("glassevent", event);
        });
        return view;
    }

    @UniComponentProp(name = "configuration")
    public void setConfiguration(String value) {
        if (value == null || value.isEmpty()) getHostView().clear();
        else getHostView().configure(value);
    }

    @Override public void onActivityPause() {
        if (getHostView() != null) getHostView().setPresented(false);
        super.onActivityPause();
    }
    @Override public void onActivityResume() {
        super.onActivityResume();
        if (getHostView() != null) getHostView().setPresented(true);
    }
    @Override public void destroy() {
        if (getHostView() != null) getHostView().close();
        super.destroy();
    }
}
