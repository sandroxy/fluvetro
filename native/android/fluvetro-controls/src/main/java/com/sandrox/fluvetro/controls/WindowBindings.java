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
import java.util.Objects;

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
            // Registration can happen outside a material callback. Apply the
            // same failure policy as an initial connection or a normal detach.
            GlassSession.Failure stage = GlassSession.Failure.CLEANUP;
            try {
                for (Subscription target : targets) target.disconnect();
                stage = GlassSession.Failure.INITIALIZATION;
                for (Subscription target : targets) target.bind();
            } catch (RuntimeException | LinkageError | OutOfMemoryError failure) {
                session.fail(stage, failure);
            }
        }
        void invalidate() {
            for (Subscription target : targets) target.invalidated.run();
        }
        BackdropSource.Connection connect(View target, Runnable invalidated, int color, boolean allowTextures) {
            Subscription subscription = new Subscription(target, invalidated, color, allowTextures);
            subscription.bind();
            targets.add(subscription);
            return subscription;
        }

        private final class Subscription implements BackdropSource.Connection {
            final View target;
            final Runnable invalidated;
            final int color;
            final boolean allowTextures;
            ViewBackdrop recording;
            BackdropSource.Connection connection;
            boolean closed;

            Subscription(View target, Runnable invalidated, int color, boolean allowTextures) {
                this.allowTextures = allowTextures;
                this.target = target; this.invalidated = invalidated; this.color = color;
            }

            void disconnect() {
                recording = null;
                BackdropSource.Connection previous = connection;
                connection = null;
                if (previous != null) previous.close();
            }

            void bind() {
                if (sources.size() == 1) {
                    GlassSource registration = sources.get(0);
                    Window window = windowOf(target);
                    if (window != null && window.peekDecorView() == registration.source.getRootView()) {
                        BackdropSource provider = registration.provider;
                        if (provider == null) {
                            // Share the frame's layer inventory, never target-relative geometry.
                            for (Subscription other : targets) {
                                if (other.recording != null && other.color == color && other.allowTextures == allowTextures) {
                                    recording = other.recording;
                                    break;
                                }
                            }
                            if (recording == null) recording = new ViewBackdrop(registration.source, window, color, allowTextures);
                            provider = recording;
                        }
                        connection = Objects.requireNonNull(provider.connect(target, invalidated), "backdrop connection");
                    }
                }
                invalidated.run();
            }

            @Override public BackdropSource.Availability availability() {
                if (closed || sources.isEmpty()) return BackdropSource.Availability.NOT_READY;
                return connection == null ? BackdropSource.Availability.UNSUPPORTED : connection.availability();
            }
            @Override public long bufferPixels() { return connection == null ? 0 : connection.bufferPixels(); }
            @Override public BackdropSource.Availability prepare() {
                return connection == null ? BackdropSource.Availability.NOT_READY : connection.prepare();
            }
            @Override public void releaseBuffer() { if (connection != null) connection.releaseBuffer(); }
            @Override public boolean updateGeometry() { return connection != null && connection.updateGeometry(); }
            @Override public void draw(Canvas canvas) {
                if (connection == null) throw new IllegalStateException("No live source is bound");
                connection.draw(canvas);
            }
            @Override public void close() {
                if (closed) return;
                closed = true; targets.remove(this); prune();
                disconnect();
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
