// Optical programs and layer recipe: Copyright 2025 Kyant, Apache-2.0.
// Native rendering changes: see META-INF/fluvetro/backdrop-NOTICE.txt.
package com.sandrox.fluvetro;

import android.graphics.BlendMode;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import androidx.annotation.DoNotInline;
import androidx.annotation.RequiresApi;
import java.util.ArrayList;
import java.util.List;

/** Hardware-only optical layers. Its owner admits geometry before constructing any shaders. */
@RequiresApi(33)
final class OpticalRenderer implements GlassMaterial.Renderer {
    private static final ColorMatrixColorFilter VIBRANCY = new ColorMatrixColorFilter(new float[] {
        1.3935f, -.3575f, -.036f, 0, 0, -.1065f, 1.1425f, -.036f, 0, 0,
        -.1065f, -.3575f, 1.464f, 0, 0, 0, 0, 0, 1, 0
    });
    interface ShaderCompiler { RuntimeShader compile(String program); }
    private final ShaderCompiler shaders;
    private final List<RenderNode> nodes = new ArrayList<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint erase = new Paint(Paint.ANTI_ALIAS_FLAG), plus = new Paint();
    private final Path clip = new Path();
    private final Rect replayBounds = new Rect();
    private RenderNode source, ink, movingFrame;
    private Surface base, selectedInk, lens;
    private long sourceVersion = Long.MIN_VALUE, inkVersion = Long.MIN_VALUE;
    private float inkPress = -1, inkOffset, inkPosition, inkGlow;
    private int sourceWidth, sourceHeight;

    @DoNotInline static GlassMaterial.Renderer create() { return new OpticalRenderer(RuntimeShader::new); }
    OpticalRenderer(ShaderCompiler shaders) { this.shaders = shaders; erase.setBlendMode(BlendMode.CLEAR); plus.setBlendMode(BlendMode.PLUS); }
    private RenderNode node(String name) {
        RenderNode result = new RenderNode(name); result.setClipToBounds(false); nodes.add(result); return result;
    }
    @Override public void draw(Canvas canvas, GlassMaterial material) {
        if (material.overflow == null || (!material.motion.running() && !material.held())) {
            if (movingFrame != null && movingFrame.hasDisplayList()) movingFrame.discardDisplayList();
            drawLayers(canvas, material);
            if (material.overflow != null) {
                // A clipping parent discards the part of the resting shadow outside the hit box.
                // Replay that region from the existing node without recording an idle frame.
                if (material.overflow.clipsChild()) {
                    material.overflow.update(replayBounds);
                } else material.overflow.clear();
            }
            return;
        }
        // Replay one display list in two disjoint clips. No extra backdrop, bitmap
        // or compositing layer is allocated for the part outside the native hit box.
        int width = material.getWidth(), height = material.getHeight();
        int mx = material.marginX, my = material.marginY;
        if (movingFrame == null) movingFrame = node("Material frame");
        movingFrame.setPosition(-mx, -my, width + mx, height + my);
        Canvas frame = movingFrame.beginRecording(width + 2 * mx, height + 2 * my);
        try { frame.translate(mx, my); drawLayers(frame, material); }
        finally { movingFrame.endRecording(); }
        int save = canvas.save();
        canvas.clipRect(0, 0, width, height); canvas.drawRenderNode(movingFrame); canvas.restoreToCount(save);
        material.overflow.update(replayBounds);
    }
    @Override public void drawOverflow(Canvas canvas) {
        if (movingFrame != null && movingFrame.hasDisplayList()) canvas.drawRenderNode(movingFrame);
        else if (base != null && base.outer.hasDisplayList()) canvas.drawRenderNode(base.outer);
    }
    private void drawLayers(Canvas canvas, GlassMaterial material) {
        float width = material.getWidth(), height = material.getHeight(), density = material.density;
        float inkHeight = height - material.dp(8), progress = material.motion.progress();
        replayBounds.set(-material.marginX, -material.marginY,
            material.getWidth() + material.marginX, material.getHeight() + material.marginY);
        if (base == null) {
            source = node("Material source"); source.setUseCompositingLayer(true, null);
            base = new Surface("Material base", false);
            if (material.choiceCount() > 0) {
                ink = node("Selected content");
                selectedInk = new Surface("Colored content", false);
                lens = new Surface("Selection lens", true);
            }
        }
        // Keep the sampling region stable as the material expands under pressure.
        int overflowX = (int) Math.ceil(material.dp(12)), overflowY = (int) Math.ceil(material.dp(14));
        int widthWithOverflow = (int) Math.ceil(width + material.dp(24));
        int heightWithOverflow = (int) Math.ceil(height + material.dp(28));
        boolean sourceChanged = sourceVersion != material.sourceVersion() || sourceWidth != widthWithOverflow || sourceHeight != heightWithOverflow;
        if (sourceChanged) {
            sourceWidth = widthWithOverflow; sourceHeight = heightWithOverflow;
            if (source != null) {
                int margin = GlassGeometry.SOURCE_MARGIN;
                source.setPosition(-overflowX - margin, -overflowY - margin,
                    sourceWidth - overflowX + margin, sourceHeight - overflowY + margin);
                Canvas content = source.beginRecording(sourceWidth + 2 * margin, sourceHeight + 2 * margin);
                try { content.translate(overflowX + margin, overflowY + margin); material.drawSource(content); }
                finally { source.endRecording(); }
            }
            sourceVersion = material.sourceVersion();
        }
        float offset = material.panelOffset(), baseScale = 1 + material.dp(16) / width * progress;
        base.draw(canvas, material, offset, 0, width, height, baseScale, baseScale,
                8 * density, 24 * density, 24 * density, 1, 1, 0, false, false);
        if (material.choiceCount() == 0) return;
        if (!ink.hasDisplayList() || inkVersion != material.inkVersion() || inkPress != progress || inkOffset != offset
            || inkPosition != material.visualPosition() || inkGlow != (float) material.motion.glow.value) {
            ink.setPosition(-overflowX, -overflowY, sourceWidth - overflowX, sourceHeight - overflowY);
            Canvas content = ink.beginRecording(sourceWidth, sourceHeight);
            try {
                content.translate(overflowX, overflowY);
                selectedInk.draw(content, material, offset, material.dp(4), width, inkHeight, 1, 1,
                    8 * density, 24 * density * progress, 24 * density * progress, progress, 1, 0, true, false);
            } finally { ink.endRecording(); }
            inkVersion = material.inkVersion(); inkPress = progress; inkOffset = offset;
            inkPosition = material.visualPosition(); inkGlow = (float) material.motion.glow.value;
        }
        lens.draw(canvas, material, material.lensX(), material.dp(4), material.slotWidth(), inkHeight,
            material.lensScaleX(), material.lensScaleY(), 0, 10 * density * progress, 14 * density * progress,
            progress, progress, 8 * density * progress, false, true);
    }
    private void roundClip(Canvas canvas, float width, float height, float radius) {
        clip.reset(); clip.addRoundRect(0, 0, width, height, radius, radius, Path.Direction.CW); canvas.clipPath(clip);
    }
    private final class Surface {
        final RenderNode image, outer, inner, highlight;
        final RuntimeShader refraction, highlightShader, glowShader;
        final Paint highlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private RenderEffect blurredContent;
        float oldWidth = -1, oldHeight = -1, oldBlur = -1, oldBand = -1, oldAmount = -1, oldRadius = -1;
        float outerBlur = -1, innerBlur = -1, highlightBlur = -1;
        int oldPadding = -1;
        int shadowOpacity = -1, highlightOpacity = -1;
        float recordedX = Float.NaN, recordedY, recordedScaleX, recordedScaleY;

        Surface(String name, boolean dispersion) {
            image = node(name + " backdrop"); outer = node(name + " shadow");
            inner = dispersion ? node(name + " inner shadow") : null; highlight = node(name + " highlight");
            refraction = shaders.compile(dispersion ? OpticalPrograms.DISPERSION : OpticalPrograms.REFRACTION);
            highlightShader = shaders.compile(OpticalPrograms.HIGHLIGHT);
            glowShader = dispersion ? null : shaders.compile(OpticalPrograms.INTERACTIVE);
            if (dispersion) refraction.setFloatUniform("chromaticAberration", 1);
        }
        void configure(float width, float height, float radius, float blur, float band, float amount, int padding) {
            if (width == oldWidth && height == oldHeight && radius == oldRadius && blur == oldBlur && band == oldBand && amount == oldAmount && padding == oldPadding) return;
            // Shadow and rim have no background input. Their display lists remain valid
            // across source updates and are transformed by the caller during motion.
            if (width != oldWidth || height != oldHeight || radius != oldRadius) {
                shadowOpacity = highlightOpacity = -1;
            }
            if (width != oldWidth || height != oldHeight || padding != oldPadding) recordedX = Float.NaN;
            if (blur != oldBlur) {
                blurredContent = blur > 0 ? RenderEffect.createBlurEffect(blur, blur,
                    RenderEffect.createColorFilterEffect(VIBRANCY), Shader.TileMode.CLAMP) : null;
            }
            RenderEffect effect = blurredContent;
            if (band > 0 && amount > 0) {
                refraction.setFloatUniform("size", width, height); refraction.setFloatUniform("offset", -padding, -padding);
                refraction.setFloatUniform("cornerRadii", radius, radius, radius, radius);
                refraction.setFloatUniform("refractionHeight", band); refraction.setFloatUniform("refractionAmount", -amount);
                refraction.setFloatUniform("depthEffect", 0);
                RenderEffect optical = RenderEffect.createRuntimeShaderEffect(refraction, "content");
                effect = effect == null ? optical : RenderEffect.createChainEffect(optical, effect);
            }
            image.setRenderEffect(effect); oldWidth = width; oldHeight = height; oldBlur = blur;
            oldBand = band; oldAmount = amount; oldPadding = padding; oldRadius = radius;
        }
        void draw(Canvas target, GlassMaterial material, float x, float y, float width, float height,
                  float scaleX, float scaleY, float blur, float band, float amount,
                  float highlightAlpha, float shadowAlpha, float innerRadius, boolean colored, boolean selector) {
            float density = material.density, progress = material.motion.progress();
            int padding = (int) Math.ceil(Math.max(0, blur - band));
            float radius = material.radius(width, height);
            configure(width, height, radius, blur, band, amount, padding);
            // The display list points to live child nodes. Recording new source pixels
            // does not change the inverse transform or the node references.
            if (!image.hasDisplayList() || recordedX != x || recordedY != y
                || recordedScaleX != scaleX || recordedScaleY != scaleY) {
                image.setPosition(-padding, -padding, (int) Math.ceil(width) + padding, (int) Math.ceil(height) + padding);
                Canvas recorded = image.beginRecording((int) Math.ceil(width) + 2 * padding, (int) Math.ceil(height) + 2 * padding);
                try {
                    recorded.translate(padding, padding); recorded.scale(1 / scaleX, 1 / scaleY);
                    recorded.translate(-(x + (1 - scaleX) * width / 2), -(y + (1 - scaleY) * height / 2));
                    recorded.drawRenderNode(source);
                    if (selector) recorded.drawRenderNode(ink);
                } finally { image.endRecording(); }
                recordedX = x; recordedY = y; recordedScaleX = scaleX; recordedScaleY = scaleY;
            }
            int shadow = target.save();
            target.translate(x, y); target.scale(scaleX, scaleY, width / 2, height / 2);
            drawOuter(target, width, height, radius, 24 * density, 4 * density, shadowAlpha);
            if (material.overflow != null && shadowAlpha > 0) {
                // The unbounded display list reuses the existing shadow nodes. Expand the replay clip,
                // not the backdrop recording, to cover each node after its pivot scale and translation.
                float left = x + (1 - scaleX) * width / 2, top = y + (1 - scaleY) * height / 2;
                replayBounds.union((int) Math.floor(left + outer.getLeft() * scaleX),
                    (int) Math.floor(top + outer.getTop() * scaleY),
                    (int) Math.ceil(left + outer.getRight() * scaleX),
                    (int) Math.ceil(top + outer.getBottom() * scaleY));
            }
            target.restoreToCount(shadow);
            int save = target.save(); target.translate(x, y); target.scale(scaleX, scaleY, width / 2, height / 2);
            int body = target.save(); roundClip(target, width, height, radius); target.drawRenderNode(image);
            paint.setShader(null); paint.setBlendMode(BlendMode.SRC_OVER); paint.setStyle(Paint.Style.FILL);
            if (selector) {
                paint.setColor(material.dark() ? Color.WHITE : Color.BLACK); paint.setAlpha(Math.round(255 * .1f * (1 - progress)));
                target.drawRect(0, 0, width, height, paint);
                paint.setColor(Color.BLACK); paint.setAlpha(Math.round(255 * .03f * progress)); target.drawRect(0, 0, width, height, paint);
            } else {
                paint.setColor(material.bodyTint()); target.drawRect(0, 0, width, height, paint);
                drawGlow(target, material, width, height);
                material.drawLabels(target, width, height, colored, colored ? 1 + .2f * progress : 1);
            }
            target.restoreToCount(body);
            drawHighlight(target, width, height, radius, density, highlightAlpha);
            if (innerRadius > 0) drawInner(target, width, height, radius, innerRadius, progress);
            target.restoreToCount(save);
        }
        void drawOuter(Canvas canvas, float width, float height, float corner, float radius, float offset, float alpha) {
            if (alpha <= 0) return;
            int opacity = Math.round(25.5f * alpha);
            if (shadowOpacity != opacity || outerBlur != radius || !outer.hasDisplayList()) {
                int margin = (int) Math.ceil(radius * 2), w = (int) Math.ceil(width) + margin * 2, h = (int) Math.ceil(height + offset) + margin * 2;
                outer.setPosition(-margin, -margin, w - margin, h - margin);
                if (outerBlur != radius) { outer.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.DECAL)); outerBlur = radius; }
                Canvas shadow = outer.beginRecording(w, h);
                try {
                    shadow.translate(margin, margin); paint.setStyle(Paint.Style.FILL); paint.setShader(null);
                    paint.setBlendMode(BlendMode.SRC_OVER); paint.setColor(Color.BLACK); paint.setAlpha(opacity);
                    shadow.drawRoundRect(0, offset, width, height + offset, corner, corner, paint);
                } finally { outer.endRecording(); }
                shadowOpacity = opacity;
            }
            // Blur the silhouette, then remove the unshifted interior.
            int outside = canvas.save(); clip.reset();
            clip.addRoundRect(0, 0, width, height, corner, corner, Path.Direction.CW);
            canvas.clipOutPath(clip); canvas.drawRenderNode(outer); canvas.restoreToCount(outside);
        }
        void drawHighlight(Canvas canvas, float width, float height, float radius, float density, float alpha) {
            if (alpha <= 0) return;
            int opacity = Math.round(127.5f * alpha);
            if (highlightOpacity != opacity || highlightBlur != density || !highlight.hasDisplayList()) {
                highlightShader.setFloatUniform("size", width, height);
                highlightShader.setFloatUniform("cornerRadii", radius, radius, radius, radius);
                highlightShader.setColorUniform("color", Color.WHITE); highlightShader.setFloatUniform("angle", (float) Math.PI / 4);
                highlightShader.setFloatUniform("falloff", 1);
                highlightPaint.setShader(highlightShader); highlightPaint.setColor(Color.WHITE); highlightPaint.setAlpha(opacity);
                highlightPaint.setStyle(Paint.Style.STROKE); highlightPaint.setStrokeWidth((float) Math.ceil(.5f * density) * 2);
                highlight.setPosition(-1, -1, (int) Math.ceil(width) + 1, (int) Math.ceil(height) + 1);
                if (highlightBlur != density) {
                    highlight.setRenderEffect(RenderEffect.createBlurEffect(.25f * density, .25f * density, Shader.TileMode.DECAL)); highlightBlur = density;
                }
                Canvas outline = highlight.beginRecording((int) Math.ceil(width) + 2, (int) Math.ceil(height) + 2);
                try { outline.translate(1, 1); roundClip(outline, width, height, radius); outline.drawRoundRect(0, 0, width, height, radius, radius, highlightPaint); }
                finally { highlight.endRecording(); }
                highlightOpacity = opacity;
            }
            int layer = canvas.saveLayer(0, 0, width, height, plus); canvas.drawRenderNode(highlight); canvas.restoreToCount(layer);
        }
        void drawInner(Canvas canvas, float width, float height, float corner, float radius, float alpha) {
            inner.setPosition(0, 0, (int) Math.ceil(width), (int) Math.ceil(height));
            if (innerBlur != radius) { inner.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.DECAL)); innerBlur = radius; }
            Canvas shadow = inner.beginRecording((int) Math.ceil(width), (int) Math.ceil(height));
            try {
                roundClip(shadow, width, height, corner); paint.setShader(null); paint.setStyle(Paint.Style.FILL); paint.setBlendMode(BlendMode.SRC_OVER);
                paint.setColor(Color.BLACK); paint.setAlpha(Math.round(255 * .15f * alpha));
                shadow.drawRoundRect(0, 0, width, height, corner, corner, paint);
                shadow.drawRoundRect(0, radius, width, height + radius, corner, corner, erase);
            } finally { inner.endRecording(); }
            int save = canvas.save(); roundClip(canvas, width, height, corner); canvas.drawRenderNode(inner); canvas.restoreToCount(save);
        }
        void drawGlow(Canvas canvas, GlassMaterial material, float width, float height) {
            float glow = (float) material.motion.glow.value;
            if (glow <= 0) return;
            paint.setBlendMode(BlendMode.PLUS); paint.setColor(Color.WHITE); paint.setAlpha(Math.round(255 * .08f * glow));
            canvas.drawRect(0, 0, width, height, paint);
            // Keep the shader opaque: Paint alpha premultiplies the additive light correctly.
            float center = material.glowCenterX();
            glowShader.setFloatUniform("size", width, height); glowShader.setColorUniform("color", Color.WHITE);
            glowShader.setFloatUniform("radius", height * 1.5f); glowShader.setFloatUniform("position", Math.max(0, Math.min(width, center)), height / 2);
            paint.setShader(glowShader); paint.setAlpha(Math.round(255 * .15f * Math.max(0, Math.min(1, glow))));
            canvas.drawRect(0, 0, width, height, paint); paint.setShader(null); paint.setBlendMode(BlendMode.SRC_OVER);
        }
    }
    @Override public void release() {
        for (RenderNode node : nodes) { node.setRenderEffect(null); node.setUseCompositingLayer(false, null); node.discardDisplayList(); }
        nodes.clear(); source = null; ink = null; movingFrame = null; base = null; selectedInk = null; lens = null;
    }
}
