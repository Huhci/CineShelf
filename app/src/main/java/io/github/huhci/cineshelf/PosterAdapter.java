package io.github.huhci.cineshelf;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Grid adapter for the poster wall. The cell binding is shared with the trending grid. */
public class PosterAdapter extends BaseAdapter {

    private final Context context;
    private final LayoutInflater inflater;
    private final ImageLoader imageLoader;
    private final Repository repository;
    private List<MediaItem> items = new ArrayList<>();

    public PosterAdapter(Context context, Repository repository) {
        this.context = context;
        this.inflater = LayoutInflater.from(context);
        this.repository = repository;
        this.imageLoader = ImageLoader.get(context);
    }

    public void setItems(List<MediaItem> newItems) {
        items = newItems == null ? new ArrayList<MediaItem>() : newItems;
        notifyDataSetChanged();
    }

    public List<MediaItem> getItems() {
        return items;
    }

    @Override
    public int getCount() {
        return items.size();
    }

    @Override
    public MediaItem getItem(int position) {
        return items.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public boolean hasStableIds() {
        return false;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        if (convertView == null) {
            convertView = inflater.inflate(R.layout.item_poster, parent, false);
        }
        bindCell(context, repository, imageLoader, convertView, items.get(position), false);
        return convertView;
    }

    /**
     * Binds one item_poster.xml cell. Safe to call on recycled or one-off views: the bound item
     * is stored as a tag so late detail callbacks never paint over a recycled cell.
     */
    public static void bindCell(final Context context, final Repository repository,
                                final ImageLoader imageLoader, final View cell,
                                final MediaItem item, final boolean trendingMode) {
        final Palette p = Palette.of(context);
        cell.setTag(R.id.tag_bound_item, item);

        final PosterImageView poster = cell.findViewById(R.id.poster);
        TextView title = cell.findViewById(R.id.title);
        TextView subtitle = cell.findViewById(R.id.itemSubtitle);
        TextView typeBadge = cell.findViewById(R.id.typeBadge);
        TextView countBadge = cell.findViewById(R.id.countBadge);
        TextView ratingBadge = cell.findViewById(R.id.ratingBadge);

        poster.setTag(R.id.tag_image_url, null);
        poster.setPlaceholder(item.title, item.isShow());
        title.setText(item.title);
        subtitle.setText(buildSubtitle(item, trendingMode));

        boolean show = item.isShow();
        typeBadge.setText(I18n.s(show ? R.string.show : R.string.movie));
        typeBadge.setBackground(Skin.pill(show ? p.showBlue : p.accent, 5f, context));
        typeBadge.setTextColor(show ? 0xFFFFFFFF : p.accentOn);
        ratingBadge.setTextColor(p.gold);

        if (item.rating > 0) {
            ratingBadge.setVisibility(View.VISIBLE);
            ratingBadge.setText(String.format(Locale.US, "★ %.1f", item.rating));
        } else {
            ratingBadge.setVisibility(View.GONE);
        }

        boolean hasCount = false;
        String countText = "";
        if (trendingMode && item.watchers > 0) {
            hasCount = true;
            countText = I18n.s(R.string.watcher_badge, Ui.formatWatchers(item.watchers));
        } else if (show) {
            if (item.episodesWatched > 0) {
                hasCount = true;
                countText = I18n.quantity(R.plurals.episode_count, item.episodesWatched);
            }
        } else if (item.plays > 1) {
            hasCount = true;
            countText = "×" + Ui.formatInt(item.plays);
        }
        if (hasCount) {
            countBadge.setVisibility(View.VISIBLE);
            countBadge.setText(countText);
            countBadge.setBackground(Skin.pill(p.textPrimary, 5f, context));
            countBadge.setTextColor(p.bg);
        } else {
            countBadge.setVisibility(View.GONE);
        }

        String url = item.getPosterUrl();
        if (url != null) {
            poster.setTag(R.id.tag_image_url, url);
            imageLoader.load(url, poster);
        } else if (!item.detailLoaded && !item.detailFailed && repository != null) {
            repository.ensureDetails(item, new Repository.DetailsCallback() {
                @Override
                public void onDetails(MediaItem it, boolean changed) {
                    if (changed && it.getPosterUrl() != null
                            && cell.getTag(R.id.tag_bound_item) == it) {
                        bindCell(context, repository, imageLoader, cell, it, trendingMode);
                    }
                }
            });
        }
        if (repository != null && !item.translationLoaded) {
            repository.ensureTranslation(item, new Repository.DetailsCallback() {
                @Override public void onDetails(MediaItem translated, boolean changed) {
                    if (changed && cell.getTag(R.id.tag_bound_item) == translated) {
                        title.setText(translated.title);
                        subtitle.setText(buildSubtitle(translated, trendingMode));
                    }
                }
            });
        }
    }

    private static String buildSubtitle(MediaItem item, boolean trendingMode) {
        StringBuilder sb = new StringBuilder();
        if (item.year > 0) {
            sb.append(item.year);
        }
        if (trendingMode) {
            if (item.isShow()) {
                if (!item.network.isEmpty()) {
                    append(sb, item.network);
                } else if (item.airedEpisodes > 0) {
                    append(sb, I18n.quantity(R.plurals.total_episodes, item.airedEpisodes));
                }
            } else if (item.runtime > 0) {
                append(sb, I18n.quantity(R.plurals.minute_count, item.runtime));
            }
        } else if (item.isShow()) {
            if (item.seasonsWatched > 0) {
                append(sb, I18n.quantity(R.plurals.season_count, item.seasonsWatched));
            } else if (item.airedEpisodes > 0) {
                append(sb, I18n.quantity(R.plurals.total_episodes, item.airedEpisodes));
            } else if (!item.network.isEmpty()) {
                append(sb, item.network);
            }
        } else if (item.runtime > 0) {
            append(sb, I18n.quantity(R.plurals.minute_count, item.runtime));
        }
        if (sb.length() == 0) {
            sb.append(I18n.s(item.isShow() ? R.string.show : R.string.movie));
        }
        return sb.toString();
    }

    private static void append(StringBuilder sb, String part) {
        if (part == null || part.isEmpty()) {
            return;
        }
        if (sb.length() > 0) {
            sb.append(" · ");
        }
        sb.append(part);
    }
}
