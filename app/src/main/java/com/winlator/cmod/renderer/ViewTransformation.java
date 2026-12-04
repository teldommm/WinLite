package com.winlator.cmod.renderer;

public class ViewTransformation {
    public int viewOffsetX;
    public int viewOffsetY;
    public int viewWidth;
    public int viewHeight;
    public float aspect;
    public float sceneScaleX;
    public float sceneScaleY;
    public float sceneOffsetX;
    public float sceneOffsetY;

    public void update(int outerWidth, int outerHeight, int innerWidth, int innerHeight) {
        update(outerWidth, outerHeight, innerWidth, innerHeight, false);
    }

    public void update(int outerWidth, int outerHeight, int innerWidth, int innerHeight, boolean integerScaling) {
        if (outerWidth <= 0 || outerHeight <= 0 || innerWidth <= 0 || innerHeight <= 0) return;
        double scale = Math.min((double)outerWidth / innerWidth, (double)outerHeight / innerHeight);
        if (integerScaling && scale >= 1) scale = Math.floor(scale);
        aspect = (float)scale;
        viewWidth = Math.max(1, (int)Math.round(innerWidth * scale));
        viewHeight = Math.max(1, (int)Math.round(innerHeight * scale));
        viewOffsetX = (outerWidth - viewWidth) / 2;
        viewOffsetY = (outerHeight - viewHeight) / 2;
        sceneScaleX = (float)viewWidth / outerWidth;
        sceneScaleY = (float)viewHeight / outerHeight;
        sceneOffsetX = (float)viewOffsetX * innerWidth / outerWidth;
        sceneOffsetY = (float)viewOffsetY * innerHeight / outerHeight;
    }
}
