package io.github.huhci.cineshelf;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.widget.ImageView;

/** Fills a background frame while keeping the locally detected focal point in view. */
public final class SmartCropImageView extends ImageView {

    private final Matrix cropMatrix = new Matrix();
    private float focusX = 0.5f;
    private float focusY = 0.4f;
    private boolean manualFocus;

    public SmartCropImageView(Context context) {
        super(context);
        setScaleType(ScaleType.MATRIX);
    }

    public SmartCropImageView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setScaleType(ScaleType.MATRIX);
    }

    public SmartCropImageView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setScaleType(ScaleType.MATRIX);
    }

    public void setHeroBitmap(Bitmap bitmap, float[] focus) {
        if (!manualFocus) {
            focusX = focus == null ? 0.5f : focus[0];
            focusY = focus == null ? 0.4f : focus[1];
        }
        setImageBitmap(bitmap);
    }

    /** Keeps a user-selected crop position when the image loader refreshes the bitmap. */
    public void setManualFocus(float x, float y) {
        manualFocus = true;
        setFocusPoint(x, y);
    }

    public void clearManualFocus() {
        manualFocus = false;
        focusX = 0.5f;
        focusY = 0.4f;
        updateCropMatrix();
    }

    public void setFocusPoint(float x, float y) {
        focusX = clamp(x);
        focusY = clamp(y);
        updateCropMatrix();
    }

    public float getFocusX() { return focusX; }

    public float getFocusY() { return focusY; }

    private static float clamp(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        updateCropMatrix();
    }

    @Override
    public void setImageDrawable(Drawable drawable) {
        super.setImageDrawable(drawable);
        updateCropMatrix();
    }

    @Override
    public void setImageBitmap(Bitmap bitmap) {
        super.setImageBitmap(bitmap);
        updateCropMatrix();
    }

    private void updateCropMatrix() {
        // ImageView can call setImageDrawable before this subclass is initialized.
        if (cropMatrix == null) return;
        Drawable drawable = getDrawable();
        int width = getWidth() - getPaddingLeft() - getPaddingRight();
        int height = getHeight() - getPaddingTop() - getPaddingBottom();
        if (drawable == null || width <= 0 || height <= 0
                || drawable.getIntrinsicWidth() <= 0 || drawable.getIntrinsicHeight() <= 0) return;

        float imageWidth = drawable.getIntrinsicWidth();
        float imageHeight = drawable.getIntrinsicHeight();
        float scale = Math.max(width / imageWidth, height / imageHeight);
        float left = Math.max(width - imageWidth * scale,
                Math.min(0f, width / 2f - focusX * imageWidth * scale));
        float top = Math.max(height - imageHeight * scale,
                Math.min(0f, height / 2f - focusY * imageHeight * scale));
        cropMatrix.setScale(scale, scale);
        cropMatrix.postTranslate(left, top);
        setImageMatrix(cropMatrix);
    }
}
