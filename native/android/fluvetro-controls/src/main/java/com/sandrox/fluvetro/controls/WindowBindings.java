package com.sandrox.fluvetro.controls;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Canvas;
import android.view.View;
import android.view.Window;
import com.sandrox.fluvetro.BackdropSource;
import com.sandrox.fluvetro.GlassSession;
import com.sandrox.fluvetro.ViewBackdrop;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/** One failure domain per native root. Removing the last control must not unlock it. */
final class WindowBindings {
    final GlassSession session;
    private final Map<String, Channel> channels = new HashMap<>();

    static WindowBindings forView(View attached) {
        View root = attached.getRootView();
        WindowBindings owner = (WindowBindings) root.getTag(R.id.fluvetro_window_bindings);
        if (owner == null) {
            owner = new WindowBindings(attached.getContext());
            root.setTag(R.id.fluvetro_window_bindings, owner);
        }
        return owner;
    }

    private WindowBindings(Context context) {
        session = new GlassSession(context);
        session.setEnabled(true);
    }

    Channel channel(String name) {
        Channel existing = channels.get(name);
        if (existing != null) return existing;
        Channel created = new Channel(name);
        channels.put(name, created);
        return created;
    }

    /** A duplicate name is ambiguous. Never select whichever page subscribed last. */
    final class Channel {
        private final String name;
        private final ArrayList<GlassSource> sources = new ArrayList<>();
        private final ArrayList<Subscription> targets = new ArrayList<>();

        Channel(String name) { this.name = name; }
        void add(GlassSource source) { sources.add(source); rebind(); }
        void remove(GlassSource source) { sources.remove(source); rebind(); prune(); }
        private void prune() { if (sources.isEmpty() && targets.isEmpty()) channels.remove(name); }
        private void rebind() {
            for (Subscription target : targets) target.rebind();
        }
        void invalidate() {
            for (Subscription target : targets) target.invalidated.run();
        }
        BackdropSource.Connection connect(View target, Runnable invalidated, int color) {
            Subscription subscription = new Subscription(target, invalidated, color);
            subscription.rebind();
            targets.add(subscription);
            return subscription;
        }

        private final class Subscription implements BackdropSource.Connection {
            final View target;
            final Runnable invalidated;
            final int color;
            BackdropSource.Connection connection;
            boolean closed;

            Subscription(View target, Runnable invalidated, int color) {
                this.target = target; this.invalidated = invalidated; this.color = color;
            }

            void rebind() {
                if (connection != null) { connection.close(); connection = null; }
                if (sources.size() == 1) {
                    View source = sources.get(0).source;
                    Window window = windowOf(target);
                    if (window != null && window.peekDecorView() == source.getRootView()) {
                        connection = new ViewBackdrop(source, window, color).connect(target, invalidated);
                    }
                }
                invalidated.run();
            }

            @Override public BackdropSource.Availability availability() {
                if (closed || sources.isEmpty()) return BackdropSource.Availability.NOT_READY;
                return connection == null ? BackdropSource.Availability.UNSUPPORTED : connection.availability();
            }
            @Override public boolean updateGeometry() { return connection != null && connection.updateGeometry(); }
            @Override public void draw(Canvas canvas) {
                if (connection == null) throw new IllegalStateException("No live source is bound");
                connection.draw(canvas);
            }
            @Override public void close() {
                if (closed) return;
                closed = true; targets.remove(this); prune();
                if (connection != null) { connection.close(); connection = null; }
            }
        }
    }

    private static Window windowOf(View target) {
        Context context = target.getContext();
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) return ((Activity) context).getWindow();
            Context next = ((ContextWrapper) context).getBaseContext();
            if (next == context) break;
            context = next;
        }
        return null;
    }
}
