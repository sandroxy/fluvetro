package com.sandrox.fluvetro.consumer;

import android.app.Activity;
import android.content.res.Configuration;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.sandrox.fluvetro.GlassAppearance;
import com.sandrox.fluvetro.GlassLayout;
import com.sandrox.fluvetro.GlassSession;
import com.sandrox.fluvetro.PressFeedback;
import com.sandrox.fluvetro.ViewBackdrop;

/** A glass button and selector backed by one native drawing and a shared session. */
public final class ConsumerActivity extends Activity {
    private GlassSession session;
    private ViewBackdrop backdrop;
    private GlassLayout surface;
    private Pattern background;
    private ChoiceBar choices;
    private int pattern;
    private int presses;

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        FrameLayout root = new FrameLayout(this); root.setClipChildren(false);
        setContentView(root);
        boolean dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        int base = dark ? 0xFF141823 : 0xFFF0E5CD;
        background = new Pattern(); root.addView(background, new FrameLayout.LayoutParams(-1, -1));
        session = new GlassSession(this); session.setEnabled(true);
        backdrop = new ViewBackdrop(background, getWindow(), base);
        GlassAppearance appearance = new GlassAppearance(dark, dark ? Color.WHITE : 0xFF172235, dark ? 0xFFBCA9FF : 0xFF4720A0);
        surface = new GlassLayout(this, session, backdrop, appearance);
        GradientDrawable fallback = new GradientDrawable(); fallback.setColor(dark ? 0xFF303441 : 0xFFE1DEE9); fallback.setCornerRadius(dp(28));
        surface.setBackground(new PressFeedback(new RippleDrawable(ColorStateList.valueOf(dark ? 0x33FFFFFF : 0x22172235), fallback, null)));
        surface.setFocusable(true);
        TextView label = new TextView(this); label.setText(R.string.change_background); label.setTextSize(16);
        label.setTextColor(dark ? Color.WHITE : 0xFF172235); label.setGravity(Gravity.CENTER);
        label.setMinHeight(dp(56)); label.setPadding(dp(16), dp(12), dp(16), dp(12));
        surface.addView(label, new FrameLayout.LayoutParams(-1, -2));
        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.VERTICAL);
        controls.setClipChildren(false);
        root.addView(controls, new FrameLayout.LayoutParams(dp(240), -2, Gravity.CENTER));
        controls.addView(surface, new LinearLayout.LayoutParams(-1, -2));

        pattern = savedInstanceState == null ? 1 : savedInstanceState.getInt("pattern", 1);
        choices = new ChoiceBar(this, session, backdrop, appearance, pattern, index -> {
            pattern = index;
            background.invalidate();
            backdrop.invalidate();
        });
        LinearLayout.LayoutParams placement = new LinearLayout.LayoutParams(-1, -2);
        placement.topMargin = dp(32);
        controls.addView(choices, placement);
        surface.setOnClickListener(view -> {
            presses++; background.invalidate(); backdrop.invalidate();
        });
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("pattern", pattern);
    }

    @Override protected void onPause() {
        choices.setPresented(false);
        surface.material().setMaterialVisible(false);
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        surface.material().setMaterialVisible(true);
        choices.setPresented(true);
    }

    @Override protected void onDestroy() {
        choices.close();
        surface.close();
        session.close();
        super.onDestroy();
    }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private final class Pattern extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Pattern() { super(ConsumerActivity.this); }
        @Override protected void onDraw(Canvas canvas) {
            canvas.drawColor(0xFF275C7B);
            int step = dp(44), shift = presses * dp(13) % step;
            paint.setColor(0xFFCB917F);
            for (int x = -step; x < getWidth(); x += step) {
                if (pattern == 1) {
                    canvas.drawRect(x + shift, 0, x + shift + step / 2f, getHeight(), paint);
                } else {
                    for (int y = 0; y < getHeight(); y += step) canvas.drawCircle(x + shift, y, dp(14), paint);
                }
            }
        }
    }
}
