package com.sandrox.fluvetro;

import android.content.Context;
import android.os.PowerManager;
import androidx.annotation.RequiresApi;

/** Keeps API-29 listener types out of the minSdk-23 session's signatures. */
@RequiresApi(29)
final class ThermalPolicy implements GlassSession.Thermal {
    private final PowerManager manager;
    private final PowerManager.OnThermalStatusChangedListener listener;
    private boolean active = true;

    private ThermalPolicy(PowerManager manager, GlassSession.ThermalChanged changed) {
        this.manager = manager;
        listener = status -> { if (active) changed.accept(status); };
        manager.addThermalStatusListener(listener);
    }

    static GlassSession.Thermal register(Context context, GlassSession.ThermalChanged changed) {
        PowerManager manager = context.getSystemService(PowerManager.class);
        if (manager == null) throw new IllegalStateException("Power service unavailable");
        changed.accept(manager.getCurrentThermalStatus());
        return new ThermalPolicy(manager, changed);
    }

    @Override public void close() { active = false; manager.removeThermalStatusListener(listener); }
}
