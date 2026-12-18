package io.github.huhci.cineshelf;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/** Decorative film-strip divider with sprocket perforations. */
public class FilmStripView extends View {

    private final Paint stripPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint holePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    public FilmStripView(Context context) {
        this(context, null);
    }

    public FilmStripView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setLayerType(LAYER_TYPE_SOFTWARE, null);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        Palette p = Palette.of(getContext());
        float d = getResources().getDisplayMetrics().density;
        float radius = 3f * d;
        stripPaint.setColor(p.cardStroke);
        rect.set(0, 0, w, h);
        canvas.drawRoundRect(rect, radius, radius, stripPaint);

        holePaint.setColor(p.bg);
        float holeW = 9f * d;
        float holeH = Math.max(2f * d, h * 0.2f);
        float gap = 16f * d;
        float top = h * 0.16f;
        float bottom = h - top - holeH;
        float holeRadius = 1.2f * d;
        for (float x = 8f * d; x + holeW <= w - 4f * d; x += holeW + gap) {
            rect.set(x, top, x + holeW, top + holeH);
            canvas.drawRoundRect(rect, holeRadius, holeRadius, holePaint);
            rect.set(x, bottom, x + holeW, bottom + holeH);
            canvas.drawRoundRect(rect, holeRadius, holeRadius, holePaint);
        }
    }
}
