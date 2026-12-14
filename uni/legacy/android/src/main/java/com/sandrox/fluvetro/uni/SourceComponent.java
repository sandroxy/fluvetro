package com.sandrox.fluvetro.uni;

import android.content.Context;
import io.dcloud.feature.uniapp.UniSDKInstance;
import io.dcloud.feature.uniapp.ui.action.AbsComponentData;
import io.dcloud.feature.uniapp.ui.component.AbsVContainer;
import io.dcloud.feature.uniapp.ui.component.UniComponent;
import io.dcloud.feature.uniapp.ui.component.UniComponentProp;
import com.sandrox.fluvetro.controls.BackdropMarker;

public final class SourceComponent extends UniComponent<BackdropMarker> {
    public SourceComponent(UniSDKInstance instance, AbsVContainer parent, AbsComponentData data) {
        super(instance, parent, data);
    }

    @Override protected BackdropMarker initComponentHostView(Context context) { return new BackdropMarker(context); }

    @UniComponentProp(name = "source")
    public void setSource(String name) { getHostView().setSourceName(name); }

    @UniComponentProp(name = "revision")
    public void setRevision(int revision) { getHostView().refresh(); }

    @Override public void destroy() {
        if (getHostView() != null) getHostView().close();
        super.destroy();
    }
}
