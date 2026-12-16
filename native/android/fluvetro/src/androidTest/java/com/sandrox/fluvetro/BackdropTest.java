package com.sandrox.fluvetro;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.SurfaceTexture;
import android.view.TextureView;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import org.junit.Test;
import org.junit.runner.RunWith;
import static com.sandrox.fluvetro.MaterialLifecycleTest.*;
import static com.sandrox.fluvetro.MaterialPixelsTest.pixels;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion = 33)
public final class BackdropTest {
    private static GlassLayout glass(MaterialTestActivity host, BackdropSource source, int x) {
        GlassLayout target = new GlassLayout(host, host.session, source,
            new GlassAppearance(true, Color.WHITE, Color.WHITE));
        target.setBackgroundColor(Color.BLACK);
        host.root.addView(target, host.positioned(120, 52, x, 120));
        return target;
    }

    @Test public void aLongListStillRejectsAnIntersectingLateLayer() throws Exception {
        MaterialTestActivity host = start();
        FrameLayout[] list = new FrameLayout[1]; View[] late = new View[1];
        GlassLayout[] buttons = new GlassLayout[2];
        try {
            awaitReady(host);
            main(() -> {
                host.root.removeAllViews();
                list[0] = new FrameLayout(host);
                host.root.addView(list[0], new FrameLayout.LayoutParams(-1, -1));
                for (int i = 0; i < 200; i++) {
                    View row = new View(host);
                    list[0].addView(row, host.positioned(120, 16, 12, 16 * i));
                }
                late[0] = new View(host);
                late[0].setLayerType(View.LAYER_TYPE_SOFTWARE, null);
                list[0].addView(late[0], host.positioned(40, 40, 28, 123));
                ViewBackdrop source = new ViewBackdrop(list[0], host.getWindow(), Color.BLUE);
                buttons[0] = glass(host, source, 15); buttons[1] = glass(host, source, 200);
            });
            await(() -> buttons[0].material().status() == MaterialStatus.UNSUPPORTED
                && buttons[1].material().isMaterialReady());
            main(() -> list[0].removeView(late[0]));
            await(() -> buttons[0].material().isMaterialReady());
        } finally { finish(host); }
    }

    @Test public void nestedScrollChangesGlassPixelsBehindAnOpaqueCover() throws Exception {
        MaterialTestActivity host = start();
        ScrollView[] scroll = new ScrollView[1];
        GlassLayout[] target = new GlassLayout[1];
        try {
            awaitReady(host);
            main(() -> {
                host.root.removeAllViews();
                FrameLayout scene = new FrameLayout(host);
                host.root.addView(scene, new FrameLayout.LayoutParams(-1, -1));
                scroll[0] = new ScrollView(host);
                scene.addView(scroll[0], new FrameLayout.LayoutParams(-1, host.dp(240)));
                FrameLayout colors = new FrameLayout(host);
                colors.setBackgroundColor(Color.RED);
                View green = new View(host); green.setBackgroundColor(Color.GREEN);
                colors.addView(green, host.positioned(320, 240, 0, 240));
                scroll[0].addView(colors, new FrameLayout.LayoutParams(-1, host.dp(480)));
                View cover = new View(host); cover.setBackgroundColor(Color.BLACK);
                host.root.addView(cover, new FrameLayout.LayoutParams(-1, -1));
                target[0] = glass(host, new ViewBackdrop(scene, host.getWindow(), Color.BLACK), 20);
            });
            await(() -> target[0].material().isMaterialReady());
            frame(host.root);
            assertCenter(host, target[0], Color.RED);
            main(() -> scroll[0].scrollTo(0, host.dp(240)));
            frame(host.root);
            assertCenter(host, target[0], Color.GREEN);
            main(() -> scroll[0].scrollTo(0, 0));
            frame(host.root);
            assertCenter(host, target[0], Color.RED);
        } finally { finish(host); }
    }

    @Test public void texturePermissionDoesNotAuthorizeWebContentOrSeparateSurfaces() throws Exception {
        MaterialTestActivity host = start();
        WebView[] web = new WebView[1];
        GlassLayout[] button = new GlassLayout[1];
        FrameLayout[] content = new FrameLayout[1];
        SurfaceView[] surface = new SurfaceView[1];
        try {
            awaitReady(host);
            main(() -> {
                host.root.removeAllViews();
                content[0] = new FrameLayout(host);
                host.root.addView(content[0], new FrameLayout.LayoutParams(-1, -1));
                web[0] = new WebView(host);
                content[0].addView(web[0], host.positioned(150, 80, 10, 100));
                button[0] = glass(host, new ViewBackdrop(content[0], host.getWindow(), Color.BLUE, true), 15);
            });
            await(() -> button[0].material().status() == MaterialStatus.UNSUPPORTED);
            main(() -> content[0].removeView(web[0]));
            await(() -> button[0].material().isMaterialReady());
            main(() -> {
                surface[0] = new SurfaceView(host);
                content[0].addView(surface[0], host.positioned(150, 80, 10, 100));
            });
            await(() -> button[0].material().status() == MaterialStatus.UNSUPPORTED);
            main(() -> {
                assertEquals(0L, host.session.budget().pixels());
                content[0].removeView(surface[0]);
            });
            await(() -> button[0].material().isMaterialReady());
        } finally {
            main(() -> {
                if (web[0] != null) {
                    content[0].removeView(web[0]);
                    web[0].destroy();
                }
            });
            finish(host);
        }
    }

    @Test public void surfaceCopyIsLocalAndRetiresOnMotionAndClose() throws Exception {
        MaterialTestActivity host = start();
        SurfaceView[] surface = new SurfaceView[1];
        SurfaceBackdrop[] source = new SurfaceBackdrop[1];
        GlassLayout[] button = new GlassLayout[1];
        try {
            awaitReady(host);
            main(() -> {
                host.root.removeAllViews();
                surface[0] = new SurfaceView(host);
                host.root.addView(surface[0], new FrameLayout.LayoutParams(-1, host.dp(280)));
                View cover = new View(host); cover.setBackgroundColor(Color.BLACK);
                host.root.addView(cover, new FrameLayout.LayoutParams(-1, -1));
                source[0] = new SurfaceBackdrop(surface[0], host.getWindow(), Color.BLACK);
                button[0] = glass(host, source[0], 15);
            });
            await(() -> surface[0].getHolder().getSurface().isValid() && surface[0].getWidth() > 0);
            main(() -> {
                assertFalse(button[0].material().isMaterialReady());
                Canvas frame = surface[0].getHolder().lockCanvas();
                assertNotNull(frame);
                try {
                    frame.drawColor(Color.RED);
                    frame.clipRect(frame.getWidth() / 2, 0, frame.getWidth(), frame.getHeight());
                    frame.drawColor(Color.GREEN);
                } finally { surface[0].getHolder().unlockCanvasAndPost(frame); }
                source[0].frameAvailable();
            });
            await(() -> button[0].material().isMaterialReady());
            frame(host.root);
            assertCenter(host, button[0], Color.RED);
            main(() -> button[0].setTranslationX(host.dp(180)));
            frame(host.root);
            await(() -> button[0].material().isMaterialReady());
            frame(host.root);
            assertCenter(host, button[0], Color.GREEN);
            main(() -> {
                BackdropSource.Connection pending = source[0].connect(button[0], () -> { });
                try {
                    assertEquals(BackdropSource.Availability.READY, pending.availability());
                    assertTrue(pending.bufferPixels() > 0);
                    assertTrue(pending.bufferPixels() < (long) surface[0].getWidth() * surface[0].getHeight());
                    assertEquals(BackdropSource.Availability.NOT_READY, pending.prepare());
                    source[0].beginUpdate();
                } finally { pending.close(); }
            });
            await(() -> button[0].material().status() == MaterialStatus.NOT_READY);
            main(() -> {
                assertEquals(0, host.session.budget().pixels());
                source[0].frameAvailable();
            });
            await(() -> button[0].material().isMaterialReady());
            main(() -> source[0].close());
            await(() -> !button[0].material().isMaterialReady());
            main(() -> assertNull(host.session.failure()));
        } finally {
            main(() -> { if (source[0] != null) source[0].close(); });
            finish(host);
        }
    }

    private static void assertCenter(MaterialTestActivity host, GlassLayout button, int color) throws Exception {
        int[] image = pixels(host, button);
        int center = image[image.length / 2 + button.getWidth() / 2];
        int delta = Color.red(center) - Color.green(center);
        assertTrue("Wrong sampled pixels " + Integer.toHexString(center),
            color == Color.RED ? delta > 60 : delta < -60);
    }

    @Test public void aHardwareTextureChangesBothLensesWithoutReplacingItsListener() throws Exception {
        MaterialTestActivity host = start();
        TextureView[] texture = new TextureView[1];
        GlassLayout[] buttons = new GlassLayout[2];
        int[] frames = {0};
        TextureView.SurfaceTextureListener listener = new TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureUpdated(SurfaceTexture stream) { frames[0]++; }
            @Override public void onSurfaceTextureAvailable(SurfaceTexture stream, int width, int height) { }
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture stream, int width, int height) { }
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture stream) { return true; }
        };
        try {
            awaitReady(host);
            main(() -> {
                host.root.removeAllViews();
                FrameLayout content = new FrameLayout(host);
                host.root.addView(content, new FrameLayout.LayoutParams(-1, -1));
                texture[0] = new TextureView(host);
                texture[0].setSurfaceTextureListener(listener);
                content.addView(texture[0], new FrameLayout.LayoutParams(-1, host.dp(250)));
                // A black sibling makes a transparent or stale result detectable.
                View cover = new View(host); cover.setBackgroundColor(Color.BLACK);
                host.root.addView(cover, new FrameLayout.LayoutParams(-1, -1));
                ViewBackdrop source = new ViewBackdrop(content, host.getWindow(), Color.BLACK, true);
                buttons[0] = glass(host, source, 15); buttons[1] = glass(host, source, 200);
            });
            await(() -> texture[0].isAvailable());
            frame(host.root);
            main(() -> {
                assertEquals("No buffer has been published", MaterialStatus.NOT_READY, buttons[0].material().status());
                BackdropSource.Connection ordinary = new ViewBackdrop(texture[0], host.getWindow(), Color.BLUE)
                    .connect(buttons[0], () -> { });
                try { assertEquals(BackdropSource.Availability.UNSUPPORTED, ordinary.availability()); }
                finally { ordinary.close(); }
            });
            for (int color : new int[]{Color.RED, Color.GREEN, Color.RED}) {
                int[] previous = new int[1];
                main(() -> {
                    previous[0] = frames[0];
                    Canvas frame = texture[0].lockCanvas(null);
                    assertNotNull(frame);
                    try { frame.drawColor(color); }
                    finally { texture[0].unlockCanvasAndPost(frame); }
                });
                await(() -> frames[0] > previous[0] && buttons[0].material().isMaterialReady()
                    && buttons[1].material().isMaterialReady());
                frame(host.root);
                for (GlassLayout button : buttons) assertCenter(host, button, color);
            }
            main(() -> {
                assertSame(listener, texture[0].getSurfaceTextureListener());
                host.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            });
            await(() -> buttons[0].material().status() == MaterialStatus.UNSUPPORTED);
        } finally { finish(host); }
    }
}
