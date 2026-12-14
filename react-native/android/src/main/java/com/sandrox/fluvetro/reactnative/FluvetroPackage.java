package com.sandrox.fluvetro.reactnative;

import com.facebook.react.ReactPackage;
import com.facebook.react.bridge.NativeModule;
import com.facebook.react.bridge.ReactApplicationContext;
import com.facebook.react.uimanager.ViewManager;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class FluvetroPackage implements ReactPackage {
    @SuppressWarnings("deprecation")
    @Override public List<NativeModule> createNativeModules(ReactApplicationContext context) {
        return Collections.emptyList();
    }

    @Override public List<ViewManager> createViewManagers(ReactApplicationContext context) {
        return Arrays.asList(new FluvetroControlManager(), new FluvetroSourceManager());
    }
}
