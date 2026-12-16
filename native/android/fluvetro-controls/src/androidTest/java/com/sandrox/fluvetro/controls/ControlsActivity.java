package com.sandrox.fluvetro.controls;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;
import com.sandrox.fluvetro.GlassAppearance;
import com.sandrox.fluvetro.GlassLayout;
import com.sandrox.fluvetro.ViewBackdrop;
import java.util.ArrayList;

public class ControlsActivity extends Activity {
    public static final class SoftwareWindow extends ControlsActivity { }

    static final String APPEARANCE = "\"source\":\"scene\",\"baseColor\":\"#FFFFFF\",\"dark\":false,"
        + "\"color\":\"#102040\",\"selectedColor\":\"#005BCD\",\"fallbackColor\":\"#DDDDDD\"";
    static final String ACTION = "{" + APPEARANCE + ",\"label\":\"Action\"}";
    static final String SELECTOR = "{" + APPEARANCE + ",\"items\":[\"One\",\"Two\",\"Three\"],\"selected\":0}";
    final ArrayList<String> events = new ArrayList<>();
    FrameLayout root, background;
    View band;
    BackdropMarker marker;
    GlassControl surface, choices;
    GlassLayout reference;
    int height;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        root = new FrameLayout(this); setContentView(root);
        background = new FrameLayout(this); background.setBackgroundColor(0xFF83A9D3);
        root.addView(background, new FrameLayout.LayoutParams(-1, -1));
        band = new View(this); band.setBackgroundColor(0xFFD05F69);
        background.addView(band, bounds(70, 600, 60, 0));
        marker = new BackdropMarker(this); marker.setSourceName("scene");
        background.addView(marker, new FrameLayout.LayoutParams(1, 1));
        surface = add(ACTION, 160, 54, 80);
        choices = add(SELECTOR, 300, 56, 190);
        reference = new GlassLayout(this, WindowBindings.forView(root).session, new ViewBackdrop(background, getWindow(), Color.WHITE),
            new GlassAppearance(false, 0xFF102040, 0xFF005BCD));
        reference.setVisibility(View.GONE);
        root.addView(reference, bounds(160, 54, 28, 80));
    }

    GlassControl add(String config, int width, int height, int top) {
        GlassControl view = new GlassControl(this);
        view.setListener((kind, index, status, message, minimum) -> {
            events.add(kind + ":" + index + ":" + status);
            if (kind.equals("layout")) this.height = minimum;
        });
        view.configure(config);
        root.addView(view, bounds(width, height, 28, top));
        return view;
    }

    FrameLayout.LayoutParams bounds(int width, int height, int left, int top) {
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(dp(width), dp(height));
        params.leftMargin = dp(left); params.topMargin = dp(top); return params;
    }
    int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
