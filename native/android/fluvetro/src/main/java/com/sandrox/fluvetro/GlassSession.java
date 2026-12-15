package com.sandrox.fluvetro;

import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.ComponentCallbacks2;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.database.ContentObserver;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Main-thread resource and failure domain for related surfaces. Retain it across
 * temporary hiding; closing or recreating a view must not reset a rendering failure.
 */
public final class GlassSession implements ComponentCallbacks2, AutoCloseable {
    public enum State { DISABLED, AVAILABLE, POLICY_RESTRICTED, FAILED, CLOSED }
    public enum Failure { MEMORY, INITIALIZATION, RENDERING, CLEANUP }

    /** Other renderers may join the same budget and failure domain without joining the optical engine. */
    public interface Participant {
        void updateRegistration();
        void release();
        void invalidate();
    }
    interface Thermal { void close(); }
    interface ThermalChanged { void accept(int status); }

    private final RecordingBudget budget = new RecordingBudget();
    private final Context context;
    private final Set<Participant> active = new LinkedHashSet<>();
    private final Set<Participant> watched = Collections.newSetFromMap(new WeakHashMap<>());
    private boolean enabled, restricted, thermalLimited, closed;
    private boolean observerRegistered, receiverRegistered, callbacksRegistered;
    private Failure failure;
    private Throwable failureCause;
    private Thermal thermal;
    private float animationScale = 1;
    private final ContentObserver observer = new ContentObserver(new Handler(Looper.getMainLooper())) {
        @Override public void onChange(boolean selfChange) { refreshPolicy(); }
    };
    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context receivedContext, Intent intent) { refreshPolicy(); }
    };

    public GlassSession(Context context) {
        requireMainThread();
        this.context = Objects.requireNonNull(Objects.requireNonNull(context, "context").getApplicationContext(), "application context");
        sizeRecordings();
    }

    private void sizeRecordings() {
        android.util.DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        budget.resize(metrics.widthPixels, metrics.heightPixels);
    }

    static void requireMainThread() {
        if (Looper.myLooper() != Looper.getMainLooper()) throw new IllegalStateException("Fluvetro requires the main thread");
    }

    public State state() {
        if (closed) return State.CLOSED;
        if (failure != null) return State.FAILED;
        if (!enabled) return State.DISABLED;
        return restricted ? State.POLICY_RESTRICTED : State.AVAILABLE;
    }

    /** Null until this session locks. Re-enabling never clears this value. */
    public Failure failure() { return failure; }
    /** First exception associated with the lock, or null for a policy-detected memory failure. */
    public Throwable failureCause() { return failureCause; }
    public boolean allowed() { return state() == State.AVAILABLE; }
    public boolean enabled() { return enabled && !closed && failure == null; }
    public float animationScale() { return animationScale; }
    public RecordingBudget budget() { return budget; }

    public void setEnabled(boolean value) {
        requireMainThread();
        if (closed) throw new IllegalStateException("Session is closed");
        if (enabled == value) return;
        enabled = value;
        refresh();
    }

    public void watch(Participant participant) {
        requireMainThread();
        if (closed) throw new IllegalStateException("Session is closed");
        watched.add(Objects.requireNonNull(participant, "participant"));
    }

    public void unwatch(Participant participant) {
        requireMainThread();
        detach(participant);
        watched.remove(participant);
    }

    /** Reassesses visibility and readiness without resetting policy or a failure lock. */
    public void refresh() {
        requireMainThread();
        for (Participant participant : new ArrayList<>(watched)) {
            try { participant.updateRegistration(); participant.invalidate(); }
            catch (RuntimeException | LinkageError | OutOfMemoryError unavailable) { fail(Failure.INITIALIZATION, unavailable); }
        }
    }

    public void attach(Participant participant) {
        requireMainThread();
        Objects.requireNonNull(participant, "participant");
        if (!enabled() || !active.add(participant)) return;
        if (active.size() == 1) {
            try {
                sizeRecordings();
                ActivityManager manager = context.getSystemService(ActivityManager.class);
                if (manager == null || manager.isLowRamDevice()) { fail(Failure.MEMORY); return; }
                ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo(); manager.getMemoryInfo(info);
                if (info.lowMemory) { fail(Failure.MEMORY); return; }
                context.getContentResolver().registerContentObserver(Settings.Secure.getUriFor("high_text_contrast_enabled"), false, observer);
                observerRegistered = true;
                context.getContentResolver().registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer);
                if (Build.VERSION.SDK_INT >= 33) {
                    context.registerReceiver(receiver, new IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), Context.RECEIVER_NOT_EXPORTED);
                    receiverRegistered = true;
                }
                context.registerComponentCallbacks(this); callbacksRegistered = true;
                if (Build.VERSION.SDK_INT >= 29) thermal = ThermalPolicy.register(context, this::thermalChanged);
            } catch (RuntimeException | LinkageError | OutOfMemoryError unavailable) { fail(Failure.INITIALIZATION, unavailable); }
        }
        if (failure == null) refreshPolicy();
    }

    public void detach(Participant participant) {
        requireMainThread();
        active.remove(participant); budget.release(participant);
        if (active.isEmpty()) unregister();
    }

    private void refreshPolicy() {
        if (closed || failure != null) return;
        boolean next;
        try {
            PowerManager power = context.getSystemService(PowerManager.class);
            animationScale = Settings.Global.getFloat(context.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1);
            next = power == null || power.isPowerSaveMode() || thermalLimited
                || Float.isNaN(animationScale) || Float.isInfinite(animationScale) || animationScale <= 0
                || Settings.Secure.getInt(context.getContentResolver(), "high_text_contrast_enabled", 0) == 1;
        } catch (RuntimeException unavailable) { next = true; }
        if (restricted == next) return;
        restricted = next;
        for (Participant participant : new ArrayList<>(active)) {
            try { participant.release(); participant.invalidate(); }
            catch (RuntimeException | LinkageError | OutOfMemoryError unavailable) { fail(Failure.CLEANUP, unavailable); }
        }
    }

    void thermalChanged(int status) {
        if (status >= 3) thermalLimited = true;
        else if (status <= 1) thermalLimited = false;
        refreshPolicy();
    }

    /** Locks every participant in this logical session, including after subsequent enable calls. */
    public void fail(Failure reason) {
        fail(reason, null);
    }

    /** Records the first failure and its cause without retaining an unbounded error history. */
    public void fail(Failure reason, Throwable cause) {
        requireMainThread();
        Objects.requireNonNull(reason, "reason");
        if (failure != null || closed) return;
        failure = reason;
        failureCause = cause;
        releaseParticipants(); budget.clear(); unregister();
    }

    private void releaseParticipants() {
        while (!active.isEmpty()) {
            java.util.Iterator<Participant> iterator = active.iterator();
            Participant participant = iterator.next(); iterator.remove();
            try { participant.release(); }
            catch (RuntimeException | LinkageError | OutOfMemoryError unavailable) { rememberCleanupFailure(unavailable); }
            try { participant.updateRegistration(); participant.invalidate(); }
            catch (RuntimeException | LinkageError | OutOfMemoryError unavailable) { rememberCleanupFailure(unavailable); }
            budget.release(participant);
        }
    }

    private void unregister() {
        // Each successfully acquired listener is released even after partial initialization.
        try { if (observerRegistered) context.getContentResolver().unregisterContentObserver(observer); }
        catch (RuntimeException | LinkageError | OutOfMemoryError unavailable) { rememberCleanupFailure(unavailable); }
        try { if (receiverRegistered) context.unregisterReceiver(receiver); }
        catch (RuntimeException | LinkageError | OutOfMemoryError unavailable) { rememberCleanupFailure(unavailable); }
        try { if (callbacksRegistered) context.unregisterComponentCallbacks(this); }
        catch (RuntimeException | LinkageError | OutOfMemoryError unavailable) { rememberCleanupFailure(unavailable); }
        try { if (thermal != null) thermal.close(); }
        catch (RuntimeException | LinkageError | OutOfMemoryError unavailable) { rememberCleanupFailure(unavailable); }
        observerRegistered = receiverRegistered = callbacksRegistered = false; thermal = null;
    }

    private void rememberCleanupFailure(Throwable cause) {
        if (failure == null) { failure = Failure.CLEANUP; failureCause = cause; }
    }

    @Override public void close() {
        requireMainThread();
        if (closed) return;
        closed = true;
        releaseParticipants(); watched.clear(); budget.clear(); unregister();
    }

    @Override public void onConfigurationChanged(Configuration configuration) { sizeRecordings(); refreshPolicy(); }
    @SuppressWarnings("deprecation")
    @Override public void onLowMemory() { fail(Failure.MEMORY); }
    @SuppressWarnings("deprecation")
    @Override public void onTrimMemory(int level) {
        // Moving onto the background LRU list is a visibility event, not
        // evidence that this renderer failed to allocate.
        if (level == TRIM_MEMORY_UI_HIDDEN || level == TRIM_MEMORY_BACKGROUND) {
            for (Participant participant : new ArrayList<>(active)) {
                try { participant.release(); }
                catch (RuntimeException | LinkageError | OutOfMemoryError unavailable) { fail(Failure.CLEANUP, unavailable); }
            }
        } else if (level >= TRIM_MEMORY_RUNNING_LOW) fail(Failure.MEMORY);
    }
}
