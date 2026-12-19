package io.github.huhci.cineshelf;

import android.content.Context;
import android.graphics.Canvas;
import android.util.AttributeSet;
import android.view.ViewGroup;

/**
 * Poster wall for the entry screen: three columns laid out 4 / (0.5 + 3 + 0.5) / 4 so every
 * column shares the same top and bottom edge. The outer columns hold four full posters each;
 * the middle column holds a half poster peeking in from the top, three full posters whose
 * centres sit on the gaps between the outer rows, and a half poster peeking in from the bottom.
 * Thirteen different titles appear (eleven full + two half). Real posters come from TMDB; until
 * they arrive (or when offline) the poster views draw their generated gradient placeholders.
 */
public final class LoginPosterCollageView extends ViewGroup {

    private static final String IMAGE_BASE = "https://image.tmdb.org/t/p/w500/";

    /** Thirteen different titles: eleven full posters plus two half posters. */
    private static final PosterSpec[] POSTERS = {
            new PosterSpec("Interstellar", "星际穿越", "gEU2QniE6E77NI6lCU6MxlNBvIx.jpg", false),
            new PosterSpec("The Shawshank Redemption", "肖申克的救赎", "9cqNxx0GxF0bflZmeSMuL5tnGzr.jpg", false),
            new PosterSpec("Dark", "暗黑", "apbrbWs8M9lyOpJYU5WXrpFbk1Z.jpg", true),
            new PosterSpec("Inception", "盗梦空间", "oYuLEt3zVCKq57qu2F8dT7NIa6f.jpg", false),
            new PosterSpec("Breaking Bad", "绝命毒师", "ggFHVNu6YYI5L9pCfOacjizRGt.jpg", true),
            new PosterSpec("Oppenheimer", "奥本海默", "8Gxv8gSFCU0XGDykEGv7zR1n2ua.jpg", false),
            new PosterSpec("Spirited Away", "千与千寻", "39wmItIWsg5sZMyRUHLkWBcuVCM.jpg", false),
            new PosterSpec("Dune: Part Two", "沙丘2", "1pdfLvkbY9ohJlCjQH2CZjjYVvJ.jpg", false),
            new PosterSpec("Stranger Things", "怪奇物语", "49WJfeN0moxb9IPfGn8AIqMGskD.jpg", true),
            new PosterSpec("The Last of Us", "最后生还者", "uKvVjHNqB5VmOrdxqAt2F7J78ED.jpg", true),
            new PosterSpec("Game of Thrones", "权力的游戏", "1XS1oqL89opfnbLl8WnZY1O1uJx.jpg", true),
            new PosterSpec("Zootopia", "疯狂动物城", "hlK0e0wAQ3VLuJcsfIYPvb4JVud.jpg", false),
            new PosterSpec("The Matrix", "黑客帝国", "f89U3ADr1oiB1s9GkdPOEpXUk5H.jpg", false)
    };

    /**
     * Cell order: column 1 (4 full), column 2 (top half, 3 full, bottom half), column 3
     * (4 full). Values index into POSTERS.
     */
    private static final int[] CELL_POSTER = {
            0, 1, 2, 3,
            11, 4, 5, 6, 12,
            7, 8, 9, 10
    };

    private static final int[] CELL_CROP = {
            PosterImageView.CROP_FULL, PosterImageView.CROP_FULL,
            PosterImageView.CROP_FULL, PosterImageView.CROP_FULL,
            PosterImageView.CROP_LOWER_HALF,
            PosterImageView.CROP_FULL, PosterImageView.CROP_FULL, PosterImageView.CROP_FULL,
            PosterImageView.CROP_UPPER_HALF,
            PosterImageView.CROP_FULL, PosterImageView.CROP_FULL,
            PosterImageView.CROP_FULL, PosterImageView.CROP_FULL
    };

    private static final int CELL_COUNT = CELL_POSTER.length;

    private final PosterImageView[] posterViews = new PosterImageView[CELL_COUNT];
    private final int[][] cellRects = new int[CELL_COUNT][4];
    private final float density;

    public LoginPosterCollageView(Context context) {
        this(context, null);
    }

    public LoginPosterCollageView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        setClipChildren(true);
        for (int i = 0; i < CELL_COUNT; i++) {
            PosterSpec spec = POSTERS[CELL_POSTER[i]];
            PosterImageView poster = new PosterImageView(context);
            poster.setPlaceholder(I18n.chinese() ? spec.chineseTitle : spec.englishTitle, spec.show);
            poster.setCropMode(CELL_CROP[i]);
            poster.setContentDescription(null);
            posterViews[i] = poster;
            addView(poster);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        ImageLoader loader = ImageLoader.get(getContext());
        for (int i = 0; i < posterViews.length; i++) {
            loader.load(IMAGE_BASE + POSTERS[CELL_POSTER[i]].image, posterViews[i]);
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        if (MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.EXACTLY || width <= 0) {
            width = Math.round(360f * density);
        }

        int gap = cellGap();
        int height;
        if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) {
            height = MeasureSpec.getSize(heightMeasureSpec);
        } else {
            // Four rows of 2:3 posters across three columns: H = 2W - gap.
            int designHeight = Math.max(1, width * 2 - gap);
            if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.AT_MOST) {
                height = Math.min(designHeight, MeasureSpec.getSize(heightMeasureSpec));
            } else {
                height = designHeight;
            }
        }
        setMeasuredDimension(width, height);
        computeCellRects(width, height, gap);
        for (int i = 0; i < CELL_COUNT; i++) {
            int[] r = cellRects[i];
            posterViews[i].measure(
                    MeasureSpec.makeMeasureSpec(Math.max(1, r[2] - r[0]), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(Math.max(1, r[3] - r[1]), MeasureSpec.EXACTLY));
        }
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        for (int i = 0; i < CELL_COUNT; i++) {
            int[] r = cellRects[i];
            posterViews[i].layout(r[0], r[1], r[2], r[3]);
        }
    }

    private int cellGap() {
        return Math.max(2, Math.round(3f * density));
    }

    /**
     * Fills the whole view with three equal columns. Column 1 and 3 share the same four row
     * edges. Column 2 uses (0.5h, g/2) offsets above and below its three full posters so its
     * top/bottom edges match the outer columns exactly and its poster centres land on the
     * centres of the gaps between the outer rows.
     */
    private void computeCellRects(int width, int height, int gap) {
        float colWidth = (width - gap * 2f) / 3f;
        float posterHeight = (height - gap * 3f) / 4f;

        int col1Left = 0;
        int col1Right = Math.round(colWidth);
        int col2Left = Math.round(colWidth + gap);
        int col2Right = Math.round(colWidth * 2f + gap);
        int col3Left = Math.round(colWidth * 2f + gap * 2f);
        int col3Right = width;

        // Outer columns: four full posters with shared row edges.
        for (int row = 0; row < 4; row++) {
            float topF = row * (posterHeight + gap);
            int rowTop = Math.round(topF);
            int rowBottom = Math.round(topF + posterHeight);
            setRect(row, col1Left, rowTop, col1Right, rowBottom);
            setRect(9 + row, col3Left, rowTop, col3Right, rowBottom);
        }

        // Middle column: top half poster.
        setRect(4, col2Left, 0, col2Right, Math.round(posterHeight * 0.5f));

        // Middle column: three full posters, shifted down half a row.
        float startOffset = posterHeight * 0.5f + gap * 0.5f;
        for (int row = 0; row < 3; row++) {
            float topF = startOffset + row * (posterHeight + gap);
            int rowTop = Math.round(topF);
            int rowBottom = Math.round(topF + posterHeight);
            setRect(5 + row, col2Left, rowTop, col2Right, rowBottom);
        }

        // Middle column: bottom half poster, flush with the shared bottom edge.
        setRect(8, col2Left, Math.round(height - posterHeight * 0.5f), col2Right, height);
    }

    private void setRect(int cell, int l, int t, int r, int b) {
        int[] rect = cellRects[cell];
        rect[0] = l;
        rect[1] = t;
        rect[2] = r;
        rect[3] = b;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        // Transparent: the screen background (white or black) shows through the gaps.
    }

    private static final class PosterSpec {
        final String englishTitle;
        final String chineseTitle;
        final String image;
        final boolean show;

        PosterSpec(String englishTitle, String chineseTitle, String image, boolean show) {
            this.englishTitle = englishTitle;
            this.chineseTitle = chineseTitle;
            this.image = image;
            this.show = show;
        }
    }
}
