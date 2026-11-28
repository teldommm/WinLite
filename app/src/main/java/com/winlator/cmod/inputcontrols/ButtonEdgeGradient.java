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

    private record Geometry(int width, int height, int radius) {}

    private ButtonEdgeGradient() {}

    static void draw(Canvas canvas, Paint paint, RectF bounds, float radius, int fill, int edgeAlpha) {
        if (edgeAlpha == 0 || bounds.isEmpty()) return;
        Geometry geometry = new Geometry(
                Math.round(bounds.width() * GEOMETRY_PRECISION),
                Math.round(bounds.height() * GEOMETRY_PRECISION),
                Math.round(radius * GEOMETRY_PRECISION));
        Bitmap mask = MASKS.get(geometry);
        if (mask == null) {
            mask = createMask(geometry);
            MASKS.put(geometry, mask);
        }

        int color = fill | 0xff000000;
        PorterDuffColorFilter tint = TINTS.get(color);
        if (tint == null) {
            tint = new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN);
            TINTS.put(color, tint);
        }

        // The edge is composited on top of a fill of the same color.
        int overlayAlpha = Math.round(edgeAlpha * 255f / (255 - (fill >>> 24)));
        boolean filterBitmap = paint.isFilterBitmap();
        paint.setFilterBitmap(true);
        paint.setColorFilter(tint);
        paint.setAlpha(overlayAlpha);
        canvas.drawBitmap(mask, null, bounds, paint);
        paint.setFilterBitmap(filterBitmap);
        paint.setColorFilter(null);
        paint.setColor(fill);
    }

    private static Bitmap createMask(Geometry geometry) {
        float width = geometry.width() / (float) GEOMETRY_PRECISION;
        float height = geometry.height() / (float) GEOMETRY_PRECISION;
        int columns = Math.max(1, Math.min(MAX_MASK_DIMENSION, (int) Math.ceil(width)));
        int rows = Math.max(1, Math.min(MAX_MASK_DIMENSION, (int) Math.ceil(height)));
        float halfWidth = width * 0.5f;
        float halfHeight = height * 0.5f;
        float halfShortSide = Math.min(halfWidth, halfHeight);
        float radius = Math.min(geometry.radius() / (float) GEOMETRY_PRECISION, halfShortSide);
        float falloff = Math.max(3f, halfShortSide * 0.30f);

        int[] pixels = new int[columns * rows];
        for (int y = 0; y < rows; y++) {
            float dy = Math.abs((y + 0.5f) * height / rows - halfHeight) - halfHeight + radius;
            for (int x = 0; x < columns; x++) {
                float dx = Math.abs((x + 0.5f) * width / columns - halfWidth) - halfWidth + radius;
                float outsideX = Math.max(dx, 0);
                float outsideY = Math.max(dy, 0);
                float distance = radius - (float) Math.sqrt(outsideX * outsideX + outsideY * outsideY)
                        - Math.min(Math.max(dx, dy), 0);
                float coverage = clampUnit(distance - 0.30f);
                float fade = clampUnit(1f - (distance - 0.80f) / falloff);
                int alpha = Math.round(255 * coverage * fade * fade * (3f - 2f * fade));
                pixels[y * columns + x] = (alpha << 24) | 0x00ffffff;
            }
        }
        return Bitmap.createBitmap(pixels, columns, rows, Bitmap.Config.ARGB_8888);
    }

    private static float clampUnit(float value) {
        return Math.max(0, Math.min(1f, value));
    }
}
