package com.winlator.cmod.inputcontrols;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.util.LruCache;

final class ButtonEdgeGradient {
    static final int EDGE_ALPHA = 18;
    private static final int MAX_MASK_DIMENSION = 256;
    private static final int GEOMETRY_PRECISION = 16;
    private static final LruCache<Geometry, Bitmap> MASKS = new LruCache<>(2 * 1024 * 1024) {
        @Override
        protected int sizeOf(Geometry geometry, Bitmap mask) {
            return mask.getByteCount();
        }
    };
    private static final LruCache<Integer, PorterDuffColorFilter> TINTS = new LruCache<>(32);

    private record Geometry(int width, int height, int radius, int haloSigma) {
        float sigma() {
            return haloSigma / (float) GEOMETRY_PRECISION;
        }

        int padding() {
            return haloSigma == 0 ? 0 : (int) Math.ceil(sigma() * 3f) + 1;
        }
    }

    private ButtonEdgeGradient() {}

    static void draw(Canvas canvas, Paint paint, RectF bounds, float radius, int fill, int edgeAlpha) {
        if (edgeAlpha == 0 || bounds.isEmpty()) return;

        // The edge is composited on top of a fill of the same color.
        int overlayAlpha = Math.round(edgeAlpha * 255f / (255 - (fill >>> 24)));
        drawMask(canvas, paint, bounds, geometryFor(bounds, radius, 0), fill, overlayAlpha);
    }

    static void drawPressedHalo(Canvas canvas, Paint paint, RectF bounds, float radius,
                                float sigma, int color) {
        int alpha = color >>> 24;
        int quantizedSigma = Math.round(sigma * GEOMETRY_PRECISION);
        if (alpha == 0 || quantizedSigma <= 0 || bounds.isEmpty()) return;

        Geometry geometry = geometryFor(bounds, radius, quantizedSigma);
        int padding = geometry.padding();
        bounds.inset(-padding, -padding);
        drawMask(canvas, paint, bounds, geometry, color, alpha);
        bounds.inset(padding, padding);
    }

    private static Geometry geometryFor(RectF bounds, float radius, int haloSigma) {
        return new Geometry(
                Math.round(bounds.width() * GEOMETRY_PRECISION),
                Math.round(bounds.height() * GEOMETRY_PRECISION),
                Math.round(radius * GEOMETRY_PRECISION),
                haloSigma);
    }

    private static void drawMask(Canvas canvas, Paint paint, RectF bounds, Geometry geometry,
                                 int tintColor, int alpha) {
        Bitmap mask = MASKS.get(geometry);
        if (mask == null) {
            mask = createMask(geometry);
            MASKS.put(geometry, mask);
        }

        int color = tintColor | 0xff000000;
        PorterDuffColorFilter tint = TINTS.get(color);
        if (tint == null) {
            tint = new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN);
            TINTS.put(color, tint);
        }

        int originalColor = paint.getColor();
        boolean filterBitmap = paint.isFilterBitmap();
        paint.setFilterBitmap(true);
        paint.setColorFilter(tint);
        paint.setAlpha(alpha);
        canvas.drawBitmap(mask, null, bounds, paint);
        paint.setFilterBitmap(filterBitmap);
        paint.setColorFilter(null);
        paint.setColor(originalColor);
    }

    private static Bitmap createMask(Geometry geometry) {
        float width = geometry.width() / (float) GEOMETRY_PRECISION;
        float height = geometry.height() / (float) GEOMETRY_PRECISION;
        int padding = geometry.padding();
        float maskWidth = width + 2 * padding;
        float maskHeight = height + 2 * padding;
        int columns = Math.max(1, Math.min(MAX_MASK_DIMENSION, (int) Math.ceil(maskWidth)));
        int rows = Math.max(1, Math.min(MAX_MASK_DIMENSION, (int) Math.ceil(maskHeight)));
        float halfWidth = width * 0.5f;
        float halfHeight = height * 0.5f;
        float halfShortSide = Math.min(halfWidth, halfHeight);
        float radius = Math.min(geometry.radius() / (float) GEOMETRY_PRECISION, halfShortSide);
        float falloff = Math.max(3f, halfShortSide * 0.30f);
        float sigma = geometry.sigma();

        int[] pixels = new int[columns * rows];
        for (int y = 0; y < rows; y++) {
            float dy = Math.abs((y + 0.5f) * maskHeight / rows - maskHeight * 0.5f) - halfHeight + radius;
            for (int x = 0; x < columns; x++) {
                float dx = Math.abs((x + 0.5f) * maskWidth / columns - maskWidth * 0.5f) - halfWidth + radius;
                float outsideX = Math.max(dx, 0);
                float outsideY = Math.max(dy, 0);
                float distance = radius - (float) Math.sqrt(outsideX * outsideX + outsideY * outsideY)
                        - Math.min(Math.max(dx, dy), 0);
                int alpha;
                if (sigma > 0f) {
                    // Signed distance is positive inside the control. Glow fades outwards.
                    if (distance >= 0.5f || distance < -3f * sigma) continue;
                    float normalizedDistance = distance / sigma;
                    float fade = (float) Math.exp(-0.5f * normalizedDistance * normalizedDistance);
                    alpha = Math.round(255 * clampUnit(0.5f - distance) * fade);
                } else {
                    float coverage = clampUnit(distance - 0.30f);
                    float fade = clampUnit(1f - (distance - 0.80f) / falloff);
                    alpha = Math.round(255 * coverage * fade * fade * (3f - 2f * fade));
                }
                pixels[y * columns + x] = (alpha << 24) | 0x00ffffff;
            }
        }
        return Bitmap.createBitmap(pixels, columns, rows, Bitmap.Config.ARGB_8888);
    }

    private static float clampUnit(float value) {
        return Math.max(0, Math.min(1f, value));
    }
}
