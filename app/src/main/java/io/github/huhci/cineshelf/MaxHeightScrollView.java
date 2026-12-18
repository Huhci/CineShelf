package io.github.huhci.cineshelf;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.widget.ScrollView;

/** ScrollView that never grows taller than a fraction of the screen (used by the detail sheet). */
public class MaxHeightScrollView extends ScrollView {

    private float maxHeightFraction = 0.72f;
    private boolean scrollingEnabled = true;

    public MaxHeightScrollView(Context context) {
        super(context);
    }

    public MaxHeightScrollView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public MaxHeightScrollView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    public void setMaxHeightFraction(float fraction) {
        maxHeightFraction = fraction;
        requestLayout();
    }

    public void setScrollingEnabled(boolean enabled) {
        scrollingEnabled = enabled;
        if (!enabled) {
            scrollTo(0, 0);
        }
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        return scrollingEnabled && super.onInterceptTouchEvent(event);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        return scrollingEnabled && super.onTouchEvent(event);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int limit = Math.round(getResources().getDisplayMetrics().heightPixels * maxHeightFraction);
        int mode = MeasureSpec.getMode(heightMeasureSpec);
        int size = MeasureSpec.getSize(heightMeasureSpec);
        if (mode == MeasureSpec.UNSPECIFIED || size > limit) {
            heightMeasureSpec = MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST);
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }
}
