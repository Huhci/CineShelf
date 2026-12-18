package io.github.huhci.cineshelf;

import android.app.Activity;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Bottom-sheet style detail dialog for a movie or show. */
public final class DetailSheet {

    private final Activity activity;
    private final Repository repository;
    private final ImageLoader imageLoader;
    private final MediaItem item;
    private final Palette palette;

    private Dialog dialog;
    private View heroArea;
    private PosterImageView poster;
    private TextView typePill;
    private TextView ratingPill;
    private TextView title;
    private TextView meta;
    private TextView watchValue1;
    private TextView watchValue2;
    private TextView watchValue3;
    private TextView watchLabel1;
    private TextView watchLabel2;
    private TextView watchLabel3;
    private TextView lastWatched;
    private TextView overview;
    private TextView overviewFull;
    private ScrollView scroll;
    private boolean overviewExpanded;

    private DetailSheet(Activity activity, Repository repository, MediaItem item) {
        this.activity = activity;
        this.repository = repository;
        this.imageLoader = ImageLoader.get(activity);
        this.item = item;
        this.palette = Palette.of(activity);
        repository.enrichWithWatchInfo(item);
    }

    public static void show(Activity activity, Repository repository, MediaItem item) {
        if (activity == null || activity.isFinishing() || item == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 17 && activity.isDestroyed()) {
            return;
        }
        new DetailSheet(activity, repository, item).open();
    }

    private void open() {
        dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_detail);
        dialog.setCanceledOnTouchOutside(true);
        dialog.setCancelable(true);

        poster = dialog.findViewById(R.id.detailPoster);
        typePill = dialog.findViewById(R.id.detailTypePill);
        ratingPill = dialog.findViewById(R.id.detailRatingPill);
        title = dialog.findViewById(R.id.detailTitle);
        meta = dialog.findViewById(R.id.detailMeta);
        watchValue1 = dialog.findViewById(R.id.watchValue1);
        watchValue2 = dialog.findViewById(R.id.watchValue2);
        watchValue3 = dialog.findViewById(R.id.watchValue3);
        watchLabel1 = dialog.findViewById(R.id.watchLabel1);
        watchLabel2 = dialog.findViewById(R.id.watchLabel2);
        watchLabel3 = dialog.findViewById(R.id.watchLabel3);
        lastWatched = dialog.findViewById(R.id.detailLastWatched);
        overview = dialog.findViewById(R.id.detailOverview);
        overviewFull = dialog.findViewById(R.id.detailOverviewFull);
        scroll = dialog.findViewById(R.id.detailScroll);
        heroArea = dialog.findViewById(R.id.detailHeroArea);

        // Tapping the transparent area around the poster closes the sheet; the poster itself
        // consumes taps so only the empty space dismisses it.
        if (heroArea != null) {
            heroArea.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { dismiss(); }
            });
        }
        View sheetRoot = dialog.findViewById(R.id.sheetRoot);
        if (sheetRoot != null) {
            sheetRoot.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { dismiss(); }
            });
        }
        if (heroArea != null) {
            heroArea.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override
                public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                           int oldLeft, int oldTop, int oldRight, int oldBottom) {
                    sizePoster();
                }
            });
        }
        poster.setClickable(true);
        poster.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // Consume poster taps; only transparent space closes the dialog.
            }
        });
        overviewFull.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                overviewExpanded = true;
                overview.setMaxLines(Integer.MAX_VALUE);
                overview.setEllipsize(null);
                overviewFull.setVisibility(View.GONE);
                ((MaxHeightScrollView) scroll).setScrollingEnabled(true);
                scroll.post(new Runnable() {
                    @Override public void run() { scroll.scrollTo(0, 0); }
                });
            }
        });
        View openTrakt = dialog.findViewById(R.id.btnOpenTrakt);
        View close = dialog.findViewById(R.id.btnClose);
        openTrakt.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openOnTrakt();
            }
        });
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });

        applyPalette(openTrakt, close);
        configureWindow(dialog);
        render();
        dialog.show();
        Window shown = dialog.getWindow();
        if (shown != null) {
            shown.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        }
        if (heroArea != null) {
            heroArea.post(new Runnable() {
                @Override public void run() { sizePoster(); }
            });
        }
        if (scroll != null) {
            ((MaxHeightScrollView) scroll).setMaxHeightFraction(1f);
            ((MaxHeightScrollView) scroll).setScrollingEnabled(false);
            scroll.setClickable(true);
            scroll.scrollTo(0, 0);
        }

        repository.ensureDetails(item, new Repository.DetailsCallback() {
            @Override
            public void onDetails(MediaItem updated, boolean changed) {
                if (dialog != null && dialog.isShowing() && updated == item) {
                    render();
                }
            }
        });
        repository.ensureTranslation(item, new Repository.DetailsCallback() {
            @Override
            public void onDetails(MediaItem updated, boolean changed) {
                if (dialog != null && dialog.isShowing() && updated == item && changed) render();
            }
        });
    }

    /** Keeps the poster smaller and leaves a side-margin-sized gap above the fixed info panel. */
    private void sizePoster() {
        if (poster == null) {
            return;
        }
        if (heroArea == null || heroArea.getWidth() <= 0 || heroArea.getHeight() <= 0) return;
        int availableWidth = heroArea.getWidth() - heroArea.getPaddingLeft() - heroArea.getPaddingRight();
        int availableHeight = heroArea.getHeight() - heroArea.getPaddingTop() - heroArea.getPaddingBottom();
        int posterWidth = Math.max(0, availableWidth);
        int posterHeight = Math.round(posterWidth * 1.5f);
        if (posterHeight > availableHeight) {
            posterHeight = Math.max(0, availableHeight);
            posterWidth = Math.round(posterHeight * 2f / 3f);
        }
        posterWidth = Math.round(posterWidth * 0.81f);
        posterHeight = Math.round(posterHeight * 0.81f);
        ViewGroup.LayoutParams lp = poster.getLayoutParams();
        if (lp instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams posterLp = (FrameLayout.LayoutParams) lp;
            int desiredBottomMargin = Math.max(0,
                    (heroArea.getWidth() - posterWidth) / 2 - heroArea.getPaddingBottom());
            boolean layoutChanged = posterLp.gravity != (Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL)
                    || posterLp.bottomMargin != desiredBottomMargin;
            posterLp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
            posterLp.bottomMargin = desiredBottomMargin;
            if (layoutChanged) {
                poster.setLayoutParams(posterLp);
            }
        }
        if (lp != null && (lp.width != posterWidth || lp.height != posterHeight)) {
            lp.width = posterWidth;
            lp.height = posterHeight;
            poster.setLayoutParams(lp);
        }
    }

    private void dismiss() {
        if (dialog != null) dialog.dismiss();
    }

    private void applyPalette(View openTrakt, View close) {
        overview.setTextColor(Palette.mix(palette.textPrimary, palette.textSecondary, 0.25f));
        lastWatched.setTextColor(palette.textSecondary);

        openTrakt.setBackground(Skin.primaryButton(palette, activity));
        ((TextView) openTrakt).setTextColor(palette.accentOn);
        close.setBackground(Skin.ghostButton(palette, activity));
        ((TextView) close).setTextColor(palette.textPrimary);
        overviewFull.setBackground(Skin.ghostButton(palette, activity));
        overviewFull.setTextColor(palette.accent);
        ratingPill.setTextColor(palette.gold);
    }

    private void configureWindow(final Dialog d) {
        Window w = d.getWindow();
        if (w == null) {
            return;
        }
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        if (Build.VERSION.SDK_INT >= 30) {
            w.setDecorFitsSystemWindows(false);
        } else {
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            w.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
            w.setStatusBarColor(Color.TRANSPARENT);
            w.setNavigationBarColor(Color.TRANSPARENT);
        }
        if (Build.VERSION.SDK_INT >= 29) {
            w.setNavigationBarContrastEnforced(false);
            w.setStatusBarContrastEnforced(false);
        }
        w.setNavigationBarColor(palette.card);
        w.setStatusBarColor(Color.TRANSPARENT);
        WindowManager.LayoutParams lp = w.getAttributes();
        lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
        lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
        lp.gravity = Gravity.BOTTOM;
        lp.dimAmount = 0.68f;
        lp.windowAnimations = R.style.SheetAnimation;
        w.setAttributes(lp);
        w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);

        final View root = d.findViewById(R.id.sheetRoot);
        if (root != null) {
            final int baseLeft = root.getPaddingLeft();
            final int baseTop = root.getPaddingTop();
            final int baseRight = root.getPaddingRight();
            final int baseBottom = root.getPaddingBottom();
            root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                @Override
                public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                    int bottom;
                    if (Build.VERSION.SDK_INT >= 30) {
                        android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                        bottom = bars.bottom;
                    } else {
                        bottom = insets.getSystemWindowInsetBottom();
                    }
                    v.setPadding(baseLeft, baseTop, baseRight, baseBottom + bottom);
                    return insets;
                }
            });
            root.requestApplyInsets();
        }
    }

    private void render() {
        if (dialog == null) {
            return;
        }
        MediaItem m = item;
        title.setText(m.title == null || m.title.isEmpty() ? I18n.s(R.string.untitled) : m.title);

        boolean show = m.isShow();
        typePill.setText(I18n.s(show ? R.string.show : R.string.movie));
        typePill.setBackground(Skin.pill(show ? palette.showBlue : palette.accent, 6f, activity));
        typePill.setTextColor(show ? 0xFFFFFFFF : palette.accentOn);

        if (m.rating > 0) {
            ratingPill.setVisibility(View.VISIBLE);
            ratingPill.setText(String.format(Locale.US, "★ %.1f", m.rating));
        } else {
            ratingPill.setVisibility(View.GONE);
        }

        String genresText = m.getGenresText();
        meta.setText(buildMeta(m) + (genresText.isEmpty() ? "" : " · " + genresText));

        if (m.isShow()) {
            watchLabel1.setText(I18n.s(R.string.episodes_watched_label));
            watchValue1.setText(I18n.quantity(R.plurals.watched_episodes, m.episodesWatched));
            watchLabel2.setText(I18n.s(R.string.seasons_watched_label));
            watchValue2.setText(I18n.quantity(R.plurals.season_count, m.seasonsWatched));
            watchLabel3.setText(I18n.s(R.string.plays_label));
            watchValue3.setText(I18n.quantity(R.plurals.play_count, m.plays));
        } else {
            watchLabel1.setText(I18n.s(R.string.plays_label));
            watchValue1.setText(I18n.quantity(R.plurals.play_count, m.plays));
            watchLabel2.setText(I18n.s(R.string.runtime_label));
            watchValue2.setText(m.runtime > 0 ? I18n.quantity(R.plurals.minute_count, m.runtime) : "—");
            watchLabel3.setText(I18n.s(R.string.release_year_label));
            watchValue3.setText(m.year > 0 ? String.valueOf(m.year) : "—");
        }

        String watchedAt = Ui.formatWatchedAt(m.lastWatchedAt);
        if (watchedAt.isEmpty()) {
            lastWatched.setVisibility(View.GONE);
        } else {
            lastWatched.setVisibility(View.VISIBLE);
            lastWatched.setText(I18n.s(R.string.last_watched, watchedAt));
        }
        if (m.watchers > 0 && m.lastWatchedAt.isEmpty()) {
            lastWatched.setVisibility(View.VISIBLE);
            lastWatched.setText(I18n.s(R.string.watcher_count, Ui.formatWatchers(m.watchers)));
        }

        boolean hasOverview = m.overview != null && !m.overview.trim().isEmpty();
        overview.setText(hasOverview ? I18n.s(R.string.overview_content, m.overview.trim())
                : I18n.s(R.string.no_overview));
        overview.setMaxLines(overviewExpanded ? Integer.MAX_VALUE : 2);
        overview.setEllipsize(overviewExpanded ? null : android.text.TextUtils.TruncateAt.END);
        overviewFull.setVisibility(hasOverview && !overviewExpanded ? View.VISIBLE : View.GONE);

        // Poster: reset to the generated placeholder, then fill from cache/network when available.
        poster.setTag(R.id.tag_image_url, null);
        poster.setPlaceholder(m.title, m.isShow());
        String url = m.getPosterUrl();
        if (url != null && !url.isEmpty()) {
            poster.setTag(R.id.tag_image_url, url);
            imageLoader.load(url, poster);
        }
    }

    private static String buildMeta(MediaItem m) {
        List<String> parts = new ArrayList<>();
        if (m.year > 0) {
            parts.add(String.valueOf(m.year));
        }
        if (m.isShow()) {
            if (!m.certification.isEmpty()) {
                parts.add(m.certification);
            }
            if (!m.network.isEmpty()) {
                parts.add(m.network);
            }
            if (m.seasonsWatched > 0) {
                parts.add(I18n.quantity(R.plurals.season_count, m.seasonsWatched));
            }
            if (m.episodesWatched > 0) {
                parts.add(I18n.quantity(R.plurals.watched_episodes, m.episodesWatched));
            }
            if (m.runtime > 0) {
                parts.add(I18n.quantity(R.plurals.episode_runtime, m.runtime));
            }
            String status = localizedStatus(m.status);
            if (!status.isEmpty()) {
                parts.add(status);
            }
        } else {
            if (m.runtime > 0) {
                parts.add(I18n.quantity(R.plurals.minute_count, m.runtime));
            }
            if (!m.certification.isEmpty()) {
                parts.add(m.certification);
            }
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) {
                sb.append(" · ");
            }
            sb.append(parts.get(i));
        }
        return sb.length() == 0 ? I18n.s(m.isShow() ? R.string.show : R.string.movie) : sb.toString();
    }

    private static String localizedStatus(String status) {
        if (status == null) {
            return "";
        }
        String s = status.trim().toLowerCase(Locale.US);
        if ("ended".equals(s)) {
            return I18n.s(R.string.status_ended);
        }
        if ("returning series".equals(s)) {
            return I18n.s(R.string.status_returning);
        }
        if ("canceled".equals(s)) {
            return I18n.s(R.string.status_canceled);
        }
        if ("in production".equals(s)) {
            return I18n.s(R.string.status_production);
        }
        if ("planned".equals(s)) {
            return I18n.s(R.string.status_planned);
        }
        if ("released".equals(s)) {
            return I18n.s(R.string.status_released);
        }
        return "";
    }

    private void openOnTrakt() {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(item.getTraktWebUrl()));
            activity.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(activity, I18n.s(R.string.browser_missing, item.getTraktWebUrl()), Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(activity, I18n.s(R.string.link_failed), Toast.LENGTH_SHORT).show();
        }
    }
}
