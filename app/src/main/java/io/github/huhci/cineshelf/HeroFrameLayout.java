package io.github.huhci.cineshelf;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.FrameLayout;

/**
 * Landscape frame shared by the hero backdrop cards and the crop preview so that
 * what you crop is exactly what the card displays (WYSIWYG).
 */
public final class HeroFrameLayout extends FrameLayout {

    /** Width / height used for both the crop preview and the backdrop display (10% shorter than 1.85:1). */
    public static final float ASPECT = 2.05f;

    public HeroFrameLayout(Context context) {
        this(context, null);
    }

    public HeroFrameLayout(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public HeroFrameLayout(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        if (MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED && width > 0) {
            int height = Math.round(width / ASPECT);
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
        } else {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        }
    }
}
