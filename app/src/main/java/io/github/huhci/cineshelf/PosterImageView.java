package io.github.huhci.cineshelf;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

import java.util.Locale;

/**
 * Poster view with rounded corners. While the real poster is loading it draws a deterministic
 * gradient placeholder based on the title, so the wall still looks intentional offline.
 */
public class PosterImageView extends View {

    /** Draw the whole poster, scaled to cover the view. */
    public static final int CROP_FULL = 0;
    /** Show only the lower half of the poster (used for a cell peeking in from the top). */
    public static final int CROP_LOWER_HALF = 1;
    /** Show only the upper half of the poster (used for a cell peeking in from the bottom). */
    public static final int CROP_UPPER_HALF = 2;

    private Bitmap bitmap;
    private String title = "";
    private boolean isShow;
    private int cropMode = CROP_FULL;

    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint initialPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint scrimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clipPath = new Path();
    private final RectF rect = new RectF();
    private final RectF dst = new RectF();
    private final float[] cornerRadii = new float[8];
    private final float radius;
    private final float density;

    public PosterImageView(Context context) {
        this(context, null);
    }

    public PosterImageView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        radius = 12f * density;
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(Math.max(1f, density));
        Palette palette = Palette.of(context);
        borderPaint.setColor(Palette.alpha(palette.cardStroke, 0xFF));
        initialPaint.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        initialPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        labelPaint.setTextAlign(Paint.Align.CENTER);
    }

    /** Resets to the generated placeholder. */
    public void setPlaceholder(String title, boolean show) {
        this.title = title == null ? "" : title;
        this.isShow = show;
        this.bitmap = null;
        invalidate();
    }

    public void setPosterBitmap(Bitmap bmp) {
        this.bitmap = bmp;
        invalidate();
    }

    /** Selects full, lower-half or upper-half rendering. */
    public void setCropMode(int mode) {
        this.cropMode = mode == CROP_LOWER_HALF || mode == CROP_UPPER_HALF ? mode : CROP_FULL;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED || width <= 0) {
            width = Math.round(110f * density);
        }
        int height = Math.round(width * 1.5f);
        if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) {
            int exact = MeasureSpec.getSize(heightMeasureSpec);
            if (exact > 0) {
                height = exact;
            }
        }
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        boolean half = cropMode != CROP_FULL;
        float fullHeight = half ? h * 2f : h;

        rect.set(0, 0, w, h);
        clipPath.reset();
        if (cropMode == CROP_LOWER_HALF) {
            // Straight cut at the top, rounded poster bottom edge.
            cornerRadii[0] = 0; cornerRadii[1] = 0;
            cornerRadii[2] = 0; cornerRadii[3] = 0;
            cornerRadii[4] = radius; cornerRadii[5] = radius;
            cornerRadii[6] = radius; cornerRadii[7] = radius;
            clipPath.addRoundRect(rect, cornerRadii, Path.Direction.CW);
        } else if (cropMode == CROP_UPPER_HALF) {
            // Rounded poster top edge, straight cut at the bottom.
            cornerRadii[0] = radius; cornerRadii[1] = radius;
            cornerRadii[2] = radius; cornerRadii[3] = radius;
            cornerRadii[4] = 0; cornerRadii[5] = 0;
            cornerRadii[6] = 0; cornerRadii[7] = 0;
            clipPath.addRoundRect(rect, cornerRadii, Path.Direction.CW);
        } else {
            clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW);
        }
        int save = canvas.save();
        canvas.clipPath(clipPath);
        if (cropMode == CROP_LOWER_HALF) {
            canvas.translate(0, -h);
        }

        if (bitmap != null && !bitmap.isRecycled() && bitmap.getWidth() > 0 && bitmap.getHeight() > 0) {
            float scale = Math.max(w / bitmap.getWidth(), fullHeight / bitmap.getHeight());
            float dw = bitmap.getWidth() * scale;
            float dh = bitmap.getHeight() * scale;
            float left = (w - dw) / 2f;
            float top = (fullHeight - dh) / 2f;
            dst.set(left, top, left + dw, top + dh);
            canvas.drawBitmap(bitmap, null, dst, bitmapPaint);

            scrimPaint.setShader(new LinearGradient(0, fullHeight * 0.62f, 0, fullHeight,
                    0x00000000, 0x66000000, Shader.TileMode.CLAMP));
            canvas.drawRect(0, fullHeight * 0.62f, w, fullHeight, scrimPaint);
            scrimPaint.setShader(null);
        } else {
            drawPlaceholder(canvas, w, fullHeight);
        }

        canvas.restoreToCount(save);
        canvas.drawPath(clipPath, borderPaint);
    }

    private void drawPlaceholder(Canvas canvas, float w, float h) {
        int hash = title.hashCode();
        float hue = Math.floorMod(hash, 360);
        int c1 = Color.HSVToColor(new float[]{hue, 0.46f, 0.42f});
        int c2 = Color.HSVToColor(new float[]{(hue + 48f) % 360f, 0.62f, 0.15f});

        fillPaint.setShader(new LinearGradient(0, 0, w, h, c1, c2, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, fillPaint);
        fillPaint.setShader(null);

        fillPaint.setStyle(Paint.Style.STROKE);
        fillPaint.setStrokeWidth(w * 0.055f);
        fillPaint.setColor(0x1FFFFFFF);
        canvas.drawCircle(w * 0.88f, h * 0.18f, w * 0.42f, fillPaint);
        canvas.drawCircle(w * 0.05f, h * 0.90f, w * 0.32f, fillPaint);
        fillPaint.setStyle(Paint.Style.FILL);

        String initial = "?";
        if (!title.isEmpty()) {
            int end = title.offsetByCodePoints(0, 1);
            initial = title.substring(0, end).toUpperCase(Locale.ROOT);
        }
        initialPaint.setColor(0xF2FFFFFF);
        initialPaint.setTextSize(w * 0.40f);
        float cy = h * 0.5f - (initialPaint.descent() + initialPaint.ascent()) / 2f;
        canvas.drawText(initial, w / 2f, cy, initialPaint);

        labelPaint.setColor(0xCCFFFFFF);
        labelPaint.setTextSize(Math.max(10f * density, w * 0.095f));
        labelPaint.setLetterSpacing(0.14f);
        canvas.drawText(I18n.s(isShow ? R.string.show : R.string.movie), w / 2f, h * 0.74f, labelPaint);
        labelPaint.setLetterSpacing(0f);
    }
}
