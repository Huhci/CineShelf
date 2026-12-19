package io.github.huhci.cineshelf;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
import android.widget.AbsListView;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Single-activity shell with three pages (library, lists, settings) switched by the floating
 * bottom navigation. The navigation bar tucks away while scrolling down and returns on scroll up.
 */
public class MainActivity extends BaseActivity {

    private static final int TAB_LIBRARY = 0;
    private static final int TAB_LISTS = 1;
    private static final int TAB_SETTINGS = 2;

    private static final int FILTER_ALL = 0;
    private static final int FILTER_MOVIES = 1;
    private static final int FILTER_SHOWS = 2;
    private static final int REQUEST_HERO_IMAGE = 701;

    private static final long SYNC_FRESH_MS = 10L * 60L * 1000L;

    private static final String STATE_TAB = "state_tab";
    private static final String STATE_FILTER = "state_filter";
    private static final String STATE_SORT = "state_sort";

    private static final int SORT_COUNT = 4;

    private Prefs prefs;
    private Repository repository;
    private ImageLoader imageLoader;
    private Palette palette;

    // ------------------------------------------------------------------ state
    private int currentTab = TAB_LIBRARY;
    private int filter = FILTER_ALL;
    private int sortMode = 0;
    private LibraryData library;
    private ListsData lists;
    private boolean librarySyncing;
    private boolean listsSyncing;
    private boolean listsCacheRequested;
    private boolean loggingOut;
    private boolean loggedOut;
    private boolean navVisible = true;
    private int lastGridFirst = 0;

    // ------------------------------------------------------------------ shell
    private View mainRoot;
    private View pageLibrary;
    private View pageLists;
    private View pageSettings;
    private View bottomNav;
    private View navLibrary;
    private View navLists;
    private View navSettings;
    private ImageView navLibraryIcon;
    private ImageView navListsIcon;
    private ImageView navSettingsIcon;
    private TextView navLibraryText;
    private TextView navListsText;
    private TextView navSettingsText;

    // ------------------------------------------------------------------ library
    private View libraryLogoBox;
    private TextView libraryUserName;
    private View headerStatusDot;
    private SmartCropImageView statsBackdrop;
    private View btnRefresh;
    private TextView subtitle;
    private View statsCard;
    private TextView statPlays;
    private TextView statMovies;
    private TextView statShows;
    private TextView statEpisodes;
    private TextView chipAll;
    private TextView chipMovies;
    private TextView chipShows;
    private TextView btnSort;
    private View statusRow;
    private ProgressBar syncProgress;
    private TextView statusText;
    private GridView grid;
    private PosterAdapter adapter;
    private View emptyView;
    private ProgressBar emptyProgress;
    private TextView emptyTitle;
    private TextView emptyHint;
    private TextView btnEmptyRetry;

    // ------------------------------------------------------------------ lists
    private View btnListsRefresh;
    private TextView listsSubtitle;
    private ScrollView listsScroll;
    private View listsStatusRow;
    private ProgressBar listsProgress;
    private TextView listsStatusText;
    private View favBar;
    private View watchBar;
    private View trendBar;
    private TextView favCount;
    private TextView watchCount;
    private TextView trendingCount;
    private TextView trendingSub;
    private LinearLayout favoritesRow;
    private LinearLayout watchlistRow;
    private LinearLayout trendingGrid;
    private TextView favoritesEmpty;
    private TextView watchlistEmpty;
    private TextView trendingEmpty;
    private String statsBackdropUrl = "";
    private ImageView libraryAvatarImage;
    private ImageView settingsAvatarImage;
    private SmartCropImageView accountBackdrop;
    private View accountBackdropScrim;
    private TextView syncChevron;
    private MediaItem heroItem;
    private TextView heroChoiceSummary;
    private TextView btnHeroChoose;
    private TextView btnHeroUpload;
    private boolean trendingLoading;
    private final List<Runnable> pendingListImages = new ArrayList<>();
    private final List<View> pendingListImageViews = new ArrayList<>();
    private final List<Runnable> heroPickerPendingImages = new ArrayList<>();
    private final List<View> heroPickerPendingViews = new ArrayList<>();
    private ScrollView heroPickerScrollView;

    // ------------------------------------------------------------------ settings
    private ScrollView settingsScroll;
    private View accountCard;
    private TextView settingsAvatar;
    private TextView settingsUsername;
    private TextView settingsAccountMeta;
    private TextView settingsPlanBadge;
    private TextView btnSyncNow;
    private TextView syncTime;
    private View syncActionRow;
    private View accountStatusDot;
    private TextView btnLogout;
    private View appearanceCard;
    private View aboutCard;
    private View rowDark;
    private TextView modeSystem;
    private TextView modeLight;
    private TextView modeDark;
    private LinearLayout themeRow;
    private View rowAutoHide;
    private Switch switchAutoHide;

    // ------------------------------------------------------------------ lifecycle
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        if (!prefs.hasSession()) {
            goToLogin(false);
            return;
        }
        repository = Repository.get(this);
        imageLoader = ImageLoader.get(this);
        palette = Palette.of(this);

        setContentView(R.layout.activity_main);
        Ui.edgeToEdge(this, findViewById(R.id.mainRoot), !palette.dark);
        // Android 13+ routes back through OnBackInvokedCallback, and Android 15+ (targetSdk 35+)
        // enables predictive back by default, which no longer calls onBackPressed().
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    new OnBackInvokedCallback() {
                        @Override
                        public void onBackInvoked() {
                            handleBack();
                        }
                    });
        }

        if (savedInstanceState != null) {
            currentTab = savedInstanceState.getInt(STATE_TAB, TAB_LIBRARY);
            filter = savedInstanceState.getInt(STATE_FILTER, FILTER_ALL);
            sortMode = savedInstanceState.getInt(STATE_SORT, 0);
            if (currentTab < 0 || currentTab > TAB_SETTINGS) {
                currentTab = TAB_LIBRARY;
            }
            if (filter < 0 || filter > FILTER_SHOWS) {
                filter = FILTER_ALL;
            }
            if (sortMode < 0 || sortMode >= SORT_COUNT) {
                sortMode = 0;
            }
        }

        bindViews();
        applyChrome();
        setupNav();
        setupLibraryPage();
        setupListsPage();
        setupSettingsPage();
        buildThemeRow();
        switchTabImmediate(currentTab);

        repository.loadCachedLibrary(new Repository.CacheCallback() {
            @Override
            public void onCache(LibraryData data) {
                if (!isAlive()) {
                    return;
                }
                if (data != null && library == null) {
                    renderLibrary(data);
                }
            }
        });

        boolean demo = prefs.isDemo();
        if (demo) {
            renderLists(DemoData.createLists());
            if (library == null && !librarySyncing) {
                syncLibrary(false);
            }
        } else {
            repository.loadCachedLists(new Repository.ListsCacheCallback() {
                @Override
                public void onCache(ListsData data) {
                    if (isAlive() && data != null) renderLists(data);
                }
            });
            if (!repository.librarySyncedWithin(SYNC_FRESH_MS) && !librarySyncing) {
                syncLibrary(false);
            }
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_TAB, currentTab);
        outState.putInt(STATE_FILTER, filter);
        outState.putInt(STATE_SORT, sortMode);
    }

    @Override
    public void onBackPressed() {
        handleBack();
    }

    /** Back from lists/settings returns to the library tab first; back on library exits. */
    private void handleBack() {
        if (currentTab != TAB_LIBRARY) {
            switchTab(TAB_LIBRARY);
            return;
        }
        finish();
    }

    private boolean isAlive() {
        return !isFinishing() && !isDestroyed();
    }

    // ------------------------------------------------------------------ binding
    private void bindViews() {
        mainRoot = findViewById(R.id.mainRoot);
        pageLibrary = findViewById(R.id.libraryPage);
        pageLists = findViewById(R.id.listsPage);
        pageSettings = findViewById(R.id.settingsPage);

        bottomNav = findViewById(R.id.bottomNav);
        navLibrary = findViewById(R.id.navLibrary);
        navLists = findViewById(R.id.navLists);
        navSettings = findViewById(R.id.navSettings);
        navLibraryIcon = findViewById(R.id.navLibraryIcon);
        navListsIcon = findViewById(R.id.navListsIcon);
        navSettingsIcon = findViewById(R.id.navSettingsIcon);
        navLibraryText = findViewById(R.id.navLibraryText);
        navListsText = findViewById(R.id.navListsText);
        navSettingsText = findViewById(R.id.navSettingsText);

        libraryLogoBox = findViewById(R.id.libraryLogoBox);
        libraryUserName = findViewById(R.id.libraryUserName);
        headerStatusDot = findViewById(R.id.headerStatusDot);
        statsBackdrop = findViewById(R.id.statsBackdrop);
        libraryAvatarImage = findViewById(R.id.libraryAvatarImage);
        settingsAvatarImage = findViewById(R.id.settingsAvatarImage);
        accountBackdrop = findViewById(R.id.accountBackdrop);
        accountBackdropScrim = findViewById(R.id.accountBackdropScrim);
        syncChevron = findViewById(R.id.syncChevron);
        heroChoiceSummary = findViewById(R.id.heroChoiceSummary);
        btnHeroChoose = findViewById(R.id.btnHeroChoose);
        btnHeroUpload = findViewById(R.id.btnHeroUpload);
        btnRefresh = findViewById(R.id.btnRefresh);
        subtitle = findViewById(R.id.subtitle);
        statsCard = findViewById(R.id.statsCard);
        statPlays = findViewById(R.id.statPlays);
        statMovies = findViewById(R.id.statMovies);
        statShows = findViewById(R.id.statShows);
        statEpisodes = findViewById(R.id.statEpisodes);
        chipAll = findViewById(R.id.chipAll);
        chipMovies = findViewById(R.id.chipMovies);
        chipShows = findViewById(R.id.chipShows);
        btnSort = findViewById(R.id.btnSort);
        statusRow = findViewById(R.id.statusRow);
        syncProgress = findViewById(R.id.syncProgress);
        statusText = findViewById(R.id.statusText);
        grid = findViewById(R.id.grid);
        emptyView = findViewById(R.id.emptyView);
        emptyProgress = findViewById(R.id.emptyProgress);
        emptyTitle = findViewById(R.id.emptyTitle);
        emptyHint = findViewById(R.id.emptyHint);
        btnEmptyRetry = findViewById(R.id.btnEmptyRetry);

        btnListsRefresh = findViewById(R.id.btnListsRefresh);
        listsSubtitle = findViewById(R.id.listsSubtitle);
        listsScroll = findViewById(R.id.listsScroll);
        listsStatusRow = findViewById(R.id.listsStatusRow);
        listsProgress = findViewById(R.id.listsProgress);
        listsStatusText = findViewById(R.id.listsStatusText);
        favBar = findViewById(R.id.favBar);
        watchBar = findViewById(R.id.watchBar);
        trendBar = findViewById(R.id.trendBar);
        favCount = findViewById(R.id.favCount);
        watchCount = findViewById(R.id.watchCount);
        trendingCount = findViewById(R.id.trendingCount);
        trendingSub = findViewById(R.id.trendingSub);
        favoritesRow = findViewById(R.id.favoritesRow);
        watchlistRow = findViewById(R.id.watchlistRow);
        trendingGrid = findViewById(R.id.trendingGrid);
        favoritesEmpty = findViewById(R.id.favoritesEmpty);
        watchlistEmpty = findViewById(R.id.watchlistEmpty);
        trendingEmpty = findViewById(R.id.trendingEmpty);

        settingsScroll = findViewById(R.id.settingsScroll);
        accountCard = findViewById(R.id.accountCard);
        settingsAvatar = findViewById(R.id.settingsAvatar);
        settingsUsername = findViewById(R.id.settingsUsername);
        settingsAccountMeta = findViewById(R.id.settingsAccountMeta);
        settingsPlanBadge = findViewById(R.id.settingsPlanBadge);
        btnSyncNow = findViewById(R.id.btnSyncNow);
        syncTime = findViewById(R.id.syncTime);
        syncActionRow = findViewById(R.id.syncActionRow);
        accountStatusDot = findViewById(R.id.accountStatusDot);
        btnLogout = findViewById(R.id.btnLogout);
        appearanceCard = findViewById(R.id.appearanceCard);
        aboutCard = findViewById(R.id.aboutCard);
        rowDark = findViewById(R.id.rowDark);
        modeSystem = findViewById(R.id.modeSystem);
        modeLight = findViewById(R.id.modeLight);
        modeDark = findViewById(R.id.modeDark);
        themeRow = findViewById(R.id.themeRow);
        rowAutoHide = findViewById(R.id.rowAutoHide);
        switchAutoHide = findViewById(R.id.switchAutoHide);
    }

    private int accentTextColor() {
        return palette.dark ? palette.accentLight : Palette.mix(palette.accent, 0xFF000000, 0.28f);
    }

    private void applyChrome() {
        mainRoot.setBackground(Skin.screenBg(palette, this));
        bottomNav.setBackground(Skin.navBar(palette, this));

        libraryLogoBox.setBackground(Skin.avatar(palette, this));
        statsCard.setBackground(Skin.card(palette, this));
        syncProgress.setIndeterminateTintList(ColorStateList.valueOf(palette.accent));
        listsProgress.setIndeterminateTintList(ColorStateList.valueOf(palette.accent));

        btnRefresh.setBackground(Skin.iconButton(palette, this));
        ((ImageView) btnRefresh).setColorFilter(palette.textPrimary);
        btnListsRefresh.setBackground(Skin.iconButton(palette, this));
        ((ImageView) btnListsRefresh).setColorFilter(palette.textPrimary);

        btnEmptyRetry.setBackground(Skin.primaryButton(palette, this));
        btnEmptyRetry.setTextColor(palette.accentOn);
        emptyProgress.setIndeterminateTintList(ColorStateList.valueOf(palette.accent));
        statusText.setTextColor(palette.textSecondary);

        listsStatusRow.setBackground(Skin.card(palette, this));
        listsStatusText.setTextColor(palette.textSecondary);
        favBar.setBackground(Skin.pill(palette.accent, 2f, this));
        watchBar.setBackground(Skin.pill(palette.showBlue, 2f, this));
        trendBar.setBackground(Skin.pill(palette.gold, 2f, this));

        accountCard.setBackground(Skin.card(palette, this));
        // The account hero shares the library card's theme-aware scrim, so it follows
        // light/dark mode instead of staying permanently dark.
        if (accountBackdropScrim != null) {
            accountBackdropScrim.setBackgroundColor(getColor(R.color.stats_overlay));
        }
        appearanceCard.setBackground(Skin.card(palette, this));
        aboutCard.setBackground(Skin.card(palette, this));
        settingsAvatar.setBackground(Skin.avatar(palette, this));
        settingsAvatar.setTextColor(accentTextColor());
        settingsPlanBadge.setBackground(Skin.softBadge(palette, this));
        if (palette.dark) {
            settingsUsername.setTextColor(Color.WHITE);
            settingsAccountMeta.setTextColor(0xE6FFFFFF);
            settingsPlanBadge.setTextColor(Color.WHITE);
            btnSyncNow.setTextColor(Color.WHITE);
            syncTime.setTextColor(0xE6FFFFFF);
            if (syncChevron != null) syncChevron.setTextColor(0xCCFFFFFF);
        } else {
            settingsUsername.setTextColor(palette.textPrimary);
            settingsAccountMeta.setTextColor(palette.textSecondary);
            settingsPlanBadge.setTextColor(accentTextColor());
            btnSyncNow.setTextColor(palette.textPrimary);
            syncTime.setTextColor(palette.textSecondary);
            if (syncChevron != null) syncChevron.setTextColor(palette.textMuted);
        }
        btnLogout.setBackground(Skin.ghostButton(palette, this));
        btnLogout.setTextColor(palette.error);
        syncActionRow.setBackgroundColor(Color.TRANSPARENT);
        findViewById(R.id.heroSettingsCard).setBackground(Skin.card(palette, this));
        btnHeroChoose.setTextColor(palette.textPrimary);
        btnHeroChoose.setBackground(Skin.ghostButton(palette, this));
        btnHeroUpload.setTextColor(palette.textPrimary);
        btnHeroUpload.setBackground(Skin.ghostButton(palette, this));

        tintSwitch(switchAutoHide);
    }

    private void tintSwitch(Switch sw) {
        int[][] states = new int[][]{
                new int[]{android.R.attr.state_checked},
                new int[]{}
        };
        sw.setThumbTintList(new ColorStateList(states, new int[]{palette.accent, palette.textMuted}));
        sw.setTrackTintList(new ColorStateList(states, new int[]{
                Palette.alpha(palette.accent, 0x88), Palette.alpha(palette.textMuted, 0x44)
        }));
    }

    // ------------------------------------------------------------------ navigation
    private void setupNav() {
        navLibrary.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchTab(TAB_LIBRARY);
            }
        });
        navLists.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchTab(TAB_LISTS);
            }
        });
        navSettings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchTab(TAB_SETTINGS);
            }
        });
    }

    private void updateNavSelection() {
        styleNavItem(navLibrary, navLibraryIcon, navLibraryText, currentTab == TAB_LIBRARY);
        styleNavItem(navLists, navListsIcon, navListsText, currentTab == TAB_LISTS);
        styleNavItem(navSettings, navSettingsIcon, navSettingsText, currentTab == TAB_SETTINGS);
    }

    private void styleNavItem(View item, ImageView icon, TextView label, boolean selected) {
        item.setBackground(selected ? Skin.navItemSelected(palette, this) : null);
        int color = selected ? accentTextColor() : palette.navText;
        icon.setColorFilter(color);
        label.setTextColor(color);
        label.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        item.setSelected(selected);
    }

    private void switchTab(int tab) {
        if (tab == currentTab) {
            showNav();
            return;
        }
        currentTab = tab;
        pageLibrary.setVisibility(tab == TAB_LIBRARY ? View.VISIBLE : View.GONE);
        pageLists.setVisibility(tab == TAB_LISTS ? View.VISIBLE : View.GONE);
        pageSettings.setVisibility(tab == TAB_SETTINGS ? View.VISIBLE : View.GONE);
        View target = tab == TAB_LIBRARY ? pageLibrary : tab == TAB_LISTS ? pageLists : pageSettings;
        target.setAlpha(0f);
        target.animate().alpha(1f).setDuration(180L).start();
        showNav();
        updateNavSelection();
        if (tab == TAB_LISTS) {
            onListsTabShown();
        }
        if (tab == TAB_SETTINGS) {
            renderSettings();
        }
    }

    private void switchTabImmediate(int tab) {
        currentTab = tab;
        pageLibrary.setVisibility(tab == TAB_LIBRARY ? View.VISIBLE : View.GONE);
        pageLists.setVisibility(tab == TAB_LISTS ? View.VISIBLE : View.GONE);
        pageSettings.setVisibility(tab == TAB_SETTINGS ? View.VISIBLE : View.GONE);
        pageLibrary.setAlpha(1f);
        pageLists.setAlpha(1f);
        pageSettings.setAlpha(1f);
        updateNavSelection();
        if (tab == TAB_LISTS) {
            onListsTabShown();
        }
        if (tab == TAB_SETTINGS) {
            renderSettings();
        }
    }

    private void hideNav() {
        if (!navVisible) {
            return;
        }
        navVisible = false;
        bottomNav.animate().cancel();
        float distance = (bottomNav.getHeight() > 0 ? bottomNav.getHeight() : Ui.dp(this, 64))
                + Ui.dp(this, 28);
        bottomNav.animate()
                .translationY(distance)
                .alpha(0f)
                .setDuration(180L)
                .setInterpolator(new DecelerateInterpolator())
                .start();
    }

    private void showNav() {
        if (navVisible) {
            return;
        }
        navVisible = true;
        bottomNav.animate().cancel();
        bottomNav.animate()
                .translationY(0f)
                .alpha(1f)
                .setDuration(200L)
                .setInterpolator(new DecelerateInterpolator())
                .start();
    }

    private void handleScrollDelta(int dy, int scrollY) {
        if (!prefs.isNavAutoHide()) {
            return;
        }
        if (scrollY <= 12) {
            showNav();
        } else if (dy > 6) {
            hideNav();
        } else if (dy < -6) {
            showNav();
        }
    }

    // ------------------------------------------------------------------ library page
    private void setupLibraryPage() {
        adapter = new PosterAdapter(this, repository);
        grid.setAdapter(adapter);
        grid.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < adapter.getCount()) {
                    DetailSheet.show(MainActivity.this, repository, adapter.getItem(position));
                }
            }
        });
        grid.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(AbsListView view, int scrollState) {
            }

            @Override
            public void onScroll(AbsListView view, int firstVisibleItem, int visibleItemCount, int totalItemCount) {
                if (!prefs.isNavAutoHide()) {
                    lastGridFirst = firstVisibleItem;
                    return;
                }
                if (totalItemCount <= visibleItemCount) {
                    lastGridFirst = firstVisibleItem;
                    return;
                }
                int diff = firstVisibleItem - lastGridFirst;
                if (firstVisibleItem <= 1) {
                    showNav();
                } else if (diff > 0) {
                    hideNav();
                } else if (diff < 0) {
                    showNav();
                }
                lastGridFirst = firstVisibleItem;
            }
        });

        btnRefresh.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (librarySyncing) {
                    return;
                }
                Toast.makeText(MainActivity.this, I18n.s(R.string.syncing_history), Toast.LENGTH_SHORT).show();
                syncLibrary(true);
            }
        });
        chipAll.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setFilter(FILTER_ALL);
            }
        });
        chipMovies.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setFilter(FILTER_MOVIES);
            }
        });
        chipShows.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setFilter(FILTER_SHOWS);
            }
        });
        btnSort.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sortMode = (sortMode + 1) % SORT_COUNT;
                applyFilterAndSort(true);
            }
        });
        btnEmptyRetry.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!librarySyncing) {
                    syncLibrary(true);
                }
            }
        });

        updateStats();
        updateChips();
        updateSortLabel();
        showLibraryEmpty(I18n.s(R.string.opening_library), I18n.s(R.string.reading_history), false, false, true);
    }

    private void setFilter(int newFilter) {
        if (filter == newFilter) {
            return;
        }
        filter = newFilter;
        applyFilterAndSort(true);
    }

    private void updateStats() {
        LibraryData d = library;
        statPlays.setText(Ui.formatInt(d == null ? 0 : d.playCount()));
        statMovies.setText(Ui.formatInt(d == null ? 0 : d.movieCount()));
        statShows.setText(Ui.formatInt(d == null ? 0 : d.showCount()));
        statEpisodes.setText(Ui.formatInt(d == null ? 0 : d.episodeCount()));

        if (d == null) {
            libraryUserName.setText(prefs.isDemo() ? I18n.s(R.string.demo_guest) : I18n.s(R.string.cineshelf_user));
            ((TextView) libraryLogoBox).setText(initialOf(libraryUserName.getText().toString()));
            subtitle.setText(prefs.isDemo() ? I18n.s(R.string.demo_data) : I18n.s(R.string.waiting_sync));
            headerStatusDot.setVisibility(View.GONE);
            bindLibraryAvatar();
            return;
        }
        String user = d.username == null || d.username.trim().isEmpty() ? prefs.getUsername() : d.username;
        if (d.demo) user = I18n.s(R.string.demo_guest);
        if (user == null || user.trim().isEmpty()) user = I18n.s(R.string.trakt_user);
        libraryUserName.setText(user);
        ((TextView) libraryLogoBox).setText(initialOf(user));
        headerStatusDot.setVisibility(d.demo ? View.GONE : View.VISIBLE);
        if (d.demo) {
            subtitle.setText(I18n.s(R.string.demo_offline));
        } else {
            String time = d.savedAt > 0 ? I18n.s(R.string.synced_at, Ui.formatSyncTime(d.savedAt))
                    : I18n.s(R.string.trakt_connected);
            subtitle.setText(time);
        }
        bindLibraryAvatar();
        updateStatsBackground();
    }

    private void bindLibraryAvatar() {
        String url = prefs.isDemo() ? "" : prefs.getAvatarUrl();
        if (url == null || url.isEmpty()) {
            libraryAvatarImage.setImageDrawable(null);
            libraryAvatarImage.setVisibility(View.GONE);
        } else {
            libraryAvatarImage.setVisibility(View.VISIBLE);
            imageLoader.loadImageInto(url, libraryAvatarImage);
        }
    }

    private void updateChips() {
        int movies = library == null ? 0 : library.movieCount();
        int shows = library == null ? 0 : library.showCount();
        chipAll.setText(I18n.s(R.string.filter_all, movies + shows));
        chipMovies.setText(I18n.s(R.string.filter_movies, movies));
        chipShows.setText(I18n.s(R.string.filter_shows, shows));
        styleChip(chipAll, filter == FILTER_ALL);
        styleChip(chipMovies, filter == FILTER_MOVIES);
        styleChip(chipShows, filter == FILTER_SHOWS);
    }

    private void styleChip(TextView chip, boolean selected) {
        chip.setBackground(Skin.chip(palette, selected, this));
        chip.setTextColor(selected ? palette.accentOn : palette.chipText);
        chip.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
    }

    private void updateSortLabel() {
        btnSort.setText(getResources().getStringArray(R.array.sort_labels)[sortMode]);
        btnSort.setBackground(Skin.chip(palette, false, this));
        btnSort.setTextColor(palette.chipText);
    }

    private void applyFilterAndSort(boolean resetScroll) {
        if (library == null) {
            adapter.setItems(new ArrayList<MediaItem>());
            updateChips();
            updateSortLabel();
            return;
        }
        List<MediaItem> src;
        if (filter == FILTER_MOVIES) {
            src = new ArrayList<>(library.movies);
        } else if (filter == FILTER_SHOWS) {
            src = new ArrayList<>(library.shows);
        } else {
            src = new ArrayList<>(library.movies.size() + library.shows.size());
            src.addAll(library.movies);
            src.addAll(library.shows);
        }
        Collections.sort(src, buildComparator(sortMode));
        adapter.setItems(src);
        updateChips();
        updateSortLabel();
        if (resetScroll) {
            grid.setSelection(0);
            lastGridFirst = 0;
            showNav();
        } else {
            lastGridFirst = grid.getFirstVisiblePosition();
        }
        if (src.isEmpty()) {
            boolean noLibrary = library.movies.isEmpty() && library.shows.isEmpty();
            if (noLibrary) {
                showLibraryEmpty(I18n.s(R.string.empty_library_title),
                        I18n.s(R.string.empty_library_hint), true, false, false);
            } else {
                showLibraryEmpty(I18n.s(R.string.empty_filter_title),
                        I18n.s(R.string.empty_filter_hint), false, false, false);
            }
        } else {
            emptyView.setVisibility(View.GONE);
        }
    }

    private static Comparator<MediaItem> buildComparator(int mode) {
        if (mode == 1) {
            return new Comparator<MediaItem>() {
                @Override
                public int compare(MediaItem a, MediaItem b) {
                    int c = Double.compare(b.rating, a.rating);
                    if (c != 0) {
                        return c;
                    }
                    return safeTitle(a).compareToIgnoreCase(safeTitle(b));
                }
            };
        }
        if (mode == 2) {
            return new Comparator<MediaItem>() {
                @Override
                public int compare(MediaItem a, MediaItem b) {
                    int c = Integer.compare(b.year, a.year);
                    if (c != 0) {
                        return c;
                    }
                    return Double.compare(b.rating, a.rating);
                }
            };
        }
        if (mode == 3) {
            final Collator collator = Collator.getInstance(Locale.CHINA);
            return new Comparator<MediaItem>() {
                @Override
                public int compare(MediaItem a, MediaItem b) {
                    return collator.compare(safeTitle(a), safeTitle(b));
                }
            };
        }
        return new Comparator<MediaItem>() {
            @Override
            public int compare(MediaItem a, MediaItem b) {
                String ta = a.lastWatchedAt == null ? "" : a.lastWatchedAt;
                String tb = b.lastWatchedAt == null ? "" : b.lastWatchedAt;
                int c = tb.compareTo(ta);
                if (c != 0) {
                    return c;
                }
                return Double.compare(b.rating, a.rating);
            }
        };
    }

    private static String safeTitle(MediaItem m) {
        return m.title == null ? "" : m.title;
    }

    private void showLibraryEmpty(String title, String hint, boolean retry, boolean error, boolean loading) {
        emptyView.setVisibility(View.VISIBLE);
        emptyProgress.setVisibility(loading ? View.VISIBLE : View.GONE);
        emptyTitle.setText(title);
        emptyHint.setText(hint);
        emptyHint.setTextColor(error ? palette.error : palette.textSecondary);
        btnEmptyRetry.setVisibility(retry ? View.VISIBLE : View.GONE);
    }

    private void showLibStatus(boolean progress, String message) {
        statusRow.setVisibility(View.VISIBLE);
        syncProgress.setVisibility(progress ? View.VISIBLE : View.GONE);
        statusText.setTextColor(palette.textSecondary);
        statusText.setText(message);
    }

    private void showLibError(String message) {
        statusRow.setVisibility(View.VISIBLE);
        syncProgress.setVisibility(View.GONE);
        statusText.setTextColor(palette.error);
        statusText.setText(I18n.s(R.string.sync_failed_message, message));
    }

    private void hideLibStatus() {
        statusRow.setVisibility(View.GONE);
    }

    private void setRefreshBusy(View button, boolean busy) {
        if (button == null) {
            return;
        }
        button.setEnabled(!busy);
        button.setAlpha(busy ? 0.45f : 1f);
    }

    private void renderLibrary(LibraryData data) {
        library = data;
        updateStats();
        applyFilterAndSort(false);
    }

    private void syncLibrary(final boolean manual) {
        if (librarySyncing) {
            return;
        }
        librarySyncing = true;
        if (manual) {
            setRefreshBusy(btnRefresh, true);
        }
        if (library == null) {
            showLibraryEmpty(I18n.s(R.string.syncing_history),
                    prefs.isDemo() ? I18n.s(R.string.preparing_demo) : I18n.s(R.string.first_sync), false, false, true);
        }
        showLibStatus(true, manual ? I18n.s(R.string.syncing) : I18n.s(R.string.syncing_history));
        if (currentTab == TAB_SETTINGS) {
            renderSettings();
        }

        repository.syncLibrary(new Repository.ProgressCallback() {
            @Override
            public void onProgress(String message) {
                if (!isAlive() || !librarySyncing) {
                    return;
                }
                if (statusRow.getVisibility() == View.VISIBLE && syncProgress.getVisibility() == View.VISIBLE) {
                    statusText.setTextColor(palette.textSecondary);
                    statusText.setText(message);
                }
                if (library == null && emptyView.getVisibility() == View.VISIBLE) {
                    emptyHint.setText(message);
                }
            }
        }, new Repository.LibraryCallback() {
            @Override
            public void onSuccess(LibraryData data) {
                if (!isAlive()) {
                    return;
                }
                librarySyncing = false;
                if (manual) {
                    setRefreshBusy(btnRefresh, false);
                }
                if (statusRow.getVisibility() == View.VISIBLE && syncProgress.getVisibility() == View.VISIBLE) {
                    hideLibStatus();
                }
                renderLibrary(data);
                if (currentTab == TAB_SETTINGS) {
                    renderSettings();
                }
                if (manual) {
                    Toast.makeText(MainActivity.this,
                            prefs.isDemo() ? I18n.s(R.string.demo_refreshed) : I18n.s(R.string.history_updated),
                            Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onError(Exception e, LibraryData cached) {
                if (!isAlive()) {
                    return;
                }
                librarySyncing = false;
                if (manual) {
                    setRefreshBusy(btnRefresh, false);
                }
                if (isSessionExpired(e)) {
                    handleSessionExpired();
                    return;
                }
                String msg = friendlyMessage(e);
                if (library == null && cached != null) {
                    renderLibrary(cached);
                }
                if (library != null) {
                    showLibError(msg);
                } else {
                    hideLibStatus();
                    showLibraryEmpty(I18n.s(R.string.sync_failed), I18n.s(R.string.sync_retry_hint, msg), true, true, false);
                }
                if (currentTab == TAB_SETTINGS) {
                    renderSettings();
                }
                if (manual) {
                    Toast.makeText(MainActivity.this, I18n.s(R.string.sync_failed_message, msg), Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    // ------------------------------------------------------------------ lists page
    private void setupListsPage() {
        btnListsRefresh.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listsSyncing) {
                    return;
                }
                Toast.makeText(MainActivity.this, I18n.s(R.string.syncing_lists), Toast.LENGTH_SHORT).show();
                syncLists(true);
            }
        });
        listsScroll.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            @Override
            public void onScrollChange(View v, int scrollX, int scrollY, int oldScrollX, int oldScrollY) {
                handleScrollDelta(scrollY - oldScrollY, scrollY);
                loadVisibleListImages();
                if (scrollY > oldScrollY) maybeLoadMoreTrending();
            }
        });
    }

    private void onListsTabShown() {
        listsScroll.post(new Runnable() {
            @Override public void run() { loadVisibleListImages(); }
        });
        if (lists == null && !listsCacheRequested) {
            listsCacheRequested = true;
            repository.loadCachedLists(new Repository.ListsCacheCallback() {
                @Override
                public void onCache(ListsData data) {
                    if (!isAlive()) {
                        return;
                    }
                    if (data != null && lists == null) {
                        renderLists(data);
                        if (currentTab == TAB_LISTS && !listsSyncing) {
                            hideListsStatus();
                        }
                    }
                }
            });
        }
        if (prefs.isDemo()) {
            if (lists == null && !listsSyncing) {
                syncLists(false);
            }
        } else if (!repository.listsSyncedWithin(SYNC_FRESH_MS) && !listsSyncing) {
            syncLists(false);
        } else if (listsSyncing) {
            showListsStatus(true, I18n.s(R.string.syncing_lists));
        }
    }

    private void showListsStatus(boolean progress, String message) {
        listsStatusRow.setVisibility(View.VISIBLE);
        listsStatusRow.setBackground(Skin.card(palette, this));
        listsProgress.setVisibility(progress ? View.VISIBLE : View.GONE);
        listsStatusText.setTextColor(palette.textSecondary);
        listsStatusText.setText(message);
    }

    private void showListsError(String message) {
        listsStatusRow.setVisibility(View.VISIBLE);
        listsStatusRow.setBackground(Skin.card(palette, this));
        listsProgress.setVisibility(View.GONE);
        listsStatusText.setTextColor(palette.error);
        listsStatusText.setText(lists != null
                ? I18n.s(R.string.lists_cached_error, message)
                : I18n.s(R.string.lists_retry_error, message));
    }

    private void hideListsStatus() {
        listsStatusRow.setVisibility(View.GONE);
    }

    private void showListsPlaceholders() {
        favCount.setText(I18n.s(R.string.zero_titles));
        watchCount.setText(I18n.s(R.string.zero_titles));
        trendingCount.setText(I18n.s(R.string.none_yet));
        favoritesEmpty.setVisibility(View.VISIBLE);
        watchlistEmpty.setVisibility(View.VISIBLE);
        trendingEmpty.setVisibility(View.VISIBLE);
    }

    private void renderLists(ListsData data) {
        if (data == null) {
            return;
        }
        lists = data;
        pendingListImages.clear();
        pendingListImageViews.clear();
        trendingGrid.removeAllViews();
        updateStatsBackground();
        boolean demo = data.demo || prefs.isDemo();
        listsSubtitle.setText(demo
                ? I18n.s(R.string.demo_lists_subtitle)
                : I18n.s(R.string.lists_subtitle));

        favCount.setText(I18n.quantity(R.plurals.title_count, data.favorites.size()));
        buildListPosterGrid(favoritesRow, data.favorites);
        favoritesEmpty.setVisibility(data.favorites.isEmpty() ? View.VISIBLE : View.GONE);

        watchCount.setText(I18n.quantity(R.plurals.title_count, data.watchlist.size()));
        buildListPosterGrid(watchlistRow, data.watchlist);
        watchlistEmpty.setVisibility(data.watchlist.isEmpty() ? View.VISIBLE : View.GONE);

        trendingCount.setText(data.trending.isEmpty() ? I18n.s(R.string.none_yet)
                : I18n.quantity(R.plurals.title_count, data.trending.size()));
        buildTrendingGrid(data.trending);
        trendingEmpty.setVisibility(data.trending.isEmpty() ? View.VISIBLE : View.GONE);
        listsScroll.post(new Runnable() {
            @Override public void run() { loadVisibleListImages(); }
        });
    }

    private void updateStatsBackground() {
        if (statsBackdrop == null) return;
        statsBackdrop.setManualFocus(prefs.getHeroFocusX(), prefs.getHeroFocusY());
        accountBackdrop.setManualFocus(prefs.getHeroFocusX(), prefs.getHeroFocusY());

        String localPath = prefs.getHeroImagePath();
        if (localPath != null && !localPath.isEmpty()) {
            if (new File(localPath).exists()) {
                heroItem = null;
                heroChoiceSummary.setText(I18n.s(R.string.hero_upload_summary));
                String sourceKey = "file:" + localPath;
                if (sourceKey.equals(statsBackdropUrl)) return;
                statsBackdropUrl = sourceKey;
                imageLoader.loadLocalImageInto(localPath, statsBackdrop);
                imageLoader.loadLocalImageInto(localPath, accountBackdrop);
                return;
            }
            prefs.setHeroImagePath("");
        }

        String selection = prefs.getHeroItemKey();
        if ("random".equals(selection)) {
            prefs.setHeroItemKey("");
            selection = "";
        }
        if (selection.isEmpty()) {
            heroItem = null;
        } else if (heroItem == null || !selection.equals(heroKey(heroItem))) {
            heroItem = findHero(selection);
        }
        if (heroItem == null) {
            heroChoiceSummary.setText(I18n.s(R.string.hero_hint));
            clearStatsBackground();
            return;
        }
        final MediaItem chosen = heroItem;
        String url;
        String summary;
        if (chosen.isShow()) {
            int seasonNumber = prefs.getHeroSeasonNumber();
            url = prefs.getHeroPosterUrl();
            if (url == null || url.isEmpty()) {
                url = chosen.getPosterUrl();
                if ((url == null || url.isEmpty()) && !chosen.detailLoaded && !chosen.detailFailed) {
                    requestHeroDetails(chosen);
                    url = chosen.getPosterUrl();
                }
            }
            if (seasonNumber >= 0) {
                summary = I18n.s(R.string.hero_selected_season, chosen.title, seasonLabel(seasonNumber));
            } else {
                summary = I18n.s(R.string.hero_selected, chosen.title);
            }
        } else {
            url = chosen.getPosterUrl();
            if (url == null || url.isEmpty()) {
                if (!chosen.detailLoaded && !chosen.detailFailed) {
                    requestHeroDetails(chosen);
                }
                url = chosen.getPosterUrl();
                if (url == null || url.isEmpty()) {
                    url = prefs.getHeroPosterUrl();
                }
            }
            summary = I18n.s(R.string.hero_selected, chosen.title);
        }
        heroChoiceSummary.setText(summary);
        if (url == null || url.isEmpty()) {
            clearStatsBackground();
            return;
        }
        if (url.equals(statsBackdropUrl)) return;
        statsBackdropUrl = url;
        imageLoader.loadImageInto(url, statsBackdrop);
        imageLoader.loadImageInto(url, accountBackdrop);
    }

    private void requestHeroDetails(final MediaItem item) {
        repository.ensureDetails(item, new Repository.DetailsCallback() {
            @Override
            public void onDetails(MediaItem updated, boolean changed) {
                if (isAlive()) {
                    updateStatsBackground();
                }
            }
        });
    }

    private String seasonLabel(int number) {
        return number == 0 ? I18n.s(R.string.specials) : I18n.s(R.string.season_number, number);
    }

    private void clearStatsBackground() {
        statsBackdrop.setTag(R.id.tag_image_url, null);
        accountBackdrop.setTag(R.id.tag_image_url, null);
        statsBackdrop.setImageDrawable(null);
        accountBackdrop.setImageDrawable(null);
        statsBackdropUrl = "";
    }

    private static String heroKey(MediaItem item) {
        return (item.isShow() ? "s:" : "m:") + (item.traktId > 0 ? item.traktId : item.slug);
    }

    private MediaItem findHero(String key) {
        for (MediaItem item : heroCandidates()) if (key.equals(heroKey(item))) return item;
        try {
            String saved = getPreferences(MODE_PRIVATE).getString("fixed_hero", "");
            if (!saved.isEmpty()) {
                MediaItem item = MediaItem.fromJson(new org.json.JSONObject(saved));
                if (key.equals(heroKey(item))) return item;
            }
        } catch (Exception ignored) { }
        return null;
    }

    private static boolean isPlaceholderDemoItem(MediaItem item) {
        return item != null && item.slug != null && item.slug.startsWith("demo-");
    }

    private List<MediaItem> heroCandidates() {
        java.util.LinkedHashMap<String, MediaItem> unique = new java.util.LinkedHashMap<>();
        if (lists != null) {
            for (MediaItem item : lists.favorites) if (!isPlaceholderDemoItem(item)) unique.put(heroKey(item), item);
            for (MediaItem item : lists.watchlist) if (!isPlaceholderDemoItem(item)) unique.put(heroKey(item), item);
            for (MediaItem item : lists.trending) if (!isPlaceholderDemoItem(item)) unique.put(heroKey(item), item);
        }
        if (library != null) {
            for (MediaItem item : library.allItems()) {
                if (!isPlaceholderDemoItem(item)) unique.put(heroKey(item), item);
            }
        }
        return new ArrayList<>(unique.values());
    }

    private void setHero(MediaItem item, int seasonNumber, String posterUrl, float focusX, float focusY) {
        heroItem = item;
        statsBackdropUrl = "";
        prefs.setHeroImagePath("");
        prefs.setHeroFocus(focusX, focusY);
        prefs.setHeroItemKey(heroKey(item));
        prefs.setHeroSeasonNumber(item.isShow() ? seasonNumber : -1);
        prefs.setHeroPosterUrl(posterUrl == null ? "" : posterUrl);
        getPreferences(MODE_PRIVATE).edit().putString("fixed_hero", item.toJson().toString()).apply();
        updateStatsBackground();
    }

    private void setUploadedHero(String path, float focusX, float focusY) {
        heroItem = null;
        statsBackdropUrl = "";
        prefs.setHeroFocus(focusX, focusY);
        prefs.setHeroItemKey("");
        prefs.setHeroSeasonNumber(-1);
        prefs.setHeroPosterUrl("");
        prefs.setHeroImagePath(path);
        updateStatsBackground();
    }

    private void chooseHero() {
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_hero_picker);
        dialog.setCanceledOnTouchOutside(true);
        dialog.setCancelable(true);

        final View card = dialog.findViewById(R.id.heroPickerCard);
        final TextView title = dialog.findViewById(R.id.heroPickerTitle);
        final ImageView close = dialog.findViewById(R.id.heroPickerClose);
        final ImageView searchIcon = dialog.findViewById(R.id.heroPickerSearchIcon);
        final View searchBox = dialog.findViewById(R.id.heroPickerSearchBox);
        final EditText search = dialog.findViewById(R.id.heroPickerSearch);
        final ScrollView scroll = dialog.findViewById(R.id.heroPickerScroll);
        final LinearLayout sections = dialog.findViewById(R.id.heroPickerSections);

        card.setBackground(Skin.card(palette, this));
        card.setElevation(Ui.dp(this, 10));
        title.setTextColor(palette.textPrimary);
        close.setBackground(Skin.ghostButton(palette, this));
        close.setColorFilter(palette.textSecondary);
        searchBox.setBackground(Skin.ghostButton(palette, this));
        searchIcon.setColorFilter(palette.textMuted);
        search.setTextColor(palette.textPrimary);
        search.setHintTextColor(palette.textMuted);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        });

        final int screenWidth = getResources().getDisplayMetrics().widthPixels;
        final int screenHeight = getResources().getDisplayMetrics().heightPixels;
        final int dialogWidth = Math.min(screenWidth - Ui.dp(this, 24), Ui.dp(this, 560));
        final int contentWidth = dialogWidth - Ui.dp(this, 28) - Ui.dp(this, 32);
        final int gap = Ui.dp(this, 10);
        final int cellWidth = Math.max(Ui.dp(this, 74), (contentWidth - gap * 2) / 3);
        final int posterHeight = cellWidth * 3 / 2;

        heroPickerScrollView = scroll;
        scroll.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            @Override
            public void onScrollChange(View v, int scrollX, int scrollY, int oldScrollX, int oldScrollY) {
                loadVisibleHeroPickerImages();
            }
        });
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface d) {
                heroPickerPendingImages.clear();
                heroPickerPendingViews.clear();
                heroPickerScrollView = null;
            }
        });
        renderHeroPicker(sections, dialog, cellWidth, posterHeight, gap, "");
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }

            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }

            @Override public void afterTextChanged(Editable s) {
                renderHeroPicker(sections, dialog, cellWidth, posterHeight, gap, s.toString());
                scroll.scrollTo(0, 0);
                scroll.post(new Runnable() {
                    @Override public void run() { loadVisibleHeroPickerImages(); }
                });
            }
        });

        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.width = dialogWidth;
            lp.height = Math.round(screenHeight * 0.82f);
            lp.gravity = Gravity.CENTER;
            lp.dimAmount = 0.58f;
            w.setAttributes(lp);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
                    | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        dialog.show();
        scroll.post(new Runnable() {
            @Override public void run() { loadVisibleHeroPickerImages(); }
        });
    }

    private void renderHeroPicker(final LinearLayout sections, final Dialog dialog,
                                  final int cellWidth, final int posterHeight, final int gap,
                                  final String rawQuery) {
        heroPickerPendingImages.clear();
        heroPickerPendingViews.clear();
        sections.removeAllViews();
        String query = rawQuery == null ? "" : rawQuery.trim().toLowerCase(I18n.locale());
        if (query.isEmpty()) {
            addHeroPickerSection(sections, dialog, I18n.s(R.string.favorites),
                    pickerItems(lists == null ? null : lists.favorites), cellWidth, posterHeight, gap);
            addHeroPickerSection(sections, dialog, I18n.s(R.string.watchlist),
                    pickerItems(lists == null ? null : lists.watchlist), cellWidth, posterHeight, gap);
            addHeroPickerSection(sections, dialog, I18n.s(R.string.watch_history),
                    pickerItems(library == null ? null : library.allItems()), cellWidth, posterHeight, gap);
            if (sections.getChildCount() == 0) {
                addHeroPickerEmpty(sections, I18n.s(R.string.hero_sync_first));
            }
            return;
        }

        java.util.LinkedHashMap<String, MediaItem> merged = new java.util.LinkedHashMap<>();
        addPickerItems(merged, lists == null ? null : lists.favorites);
        addPickerItems(merged, lists == null ? null : lists.watchlist);
        addPickerItems(merged, library == null ? null : library.allItems());
        List<MediaItem> results = new ArrayList<>();
        for (MediaItem item : merged.values()) {
            if (safeTitle(item).toLowerCase(I18n.locale()).contains(query)) {
                results.add(item);
            }
        }
        sortPickerItems(results);
        if (results.isEmpty()) {
            addHeroPickerEmpty(sections, I18n.s(R.string.hero_picker_no_results));
        } else {
            addHeroPickerSection(sections, dialog, I18n.s(R.string.hero_picker_results),
                    results, cellWidth, posterHeight, gap);
        }
    }

    private void addPickerItems(java.util.LinkedHashMap<String, MediaItem> unique, List<MediaItem> source) {
        if (source == null) return;
        for (MediaItem item : source) {
            if (item == null || isPlaceholderDemoItem(item)) continue;
            unique.put(heroKey(item), item);
        }
    }

    private List<MediaItem> pickerItems(List<MediaItem> source) {
        java.util.LinkedHashMap<String, MediaItem> unique = new java.util.LinkedHashMap<>();
        addPickerItems(unique, source);
        List<MediaItem> items = new ArrayList<>(unique.values());
        sortPickerItems(items);
        return items;
    }

    private void sortPickerItems(List<MediaItem> items) {
        final Collator collator = Collator.getInstance(I18n.locale());
        Collections.sort(items, new Comparator<MediaItem>() {
            @Override
            public int compare(MediaItem a, MediaItem b) {
                int c = collator.compare(safeTitle(a), safeTitle(b));
                if (c != 0) return c;
                return slugOf(a).compareToIgnoreCase(slugOf(b));
            }
        });
    }

    private static String slugOf(MediaItem item) {
        return item.slug == null ? "" : item.slug;
    }

    private void addHeroPickerSection(LinearLayout sections, final Dialog dialog, String name,
                                      List<MediaItem> items, int cellWidth, int posterHeight, int gap) {
        if (items == null || items.isEmpty()) return;

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams headerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        headerLp.topMargin = Ui.dp(this, 14);

        View bar = new View(this);
        bar.setBackground(Skin.pill(palette.accent, 2f, this));
        header.addView(bar, new LinearLayout.LayoutParams(Ui.dp(this, 4), Ui.dp(this, 16)));

        TextView label = new TextView(this);
        label.setText(name + " · " + I18n.quantity(R.plurals.title_count, items.size()));
        label.setTextColor(palette.textPrimary);
        label.setTextSize(15f);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setIncludeFontPadding(false);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labelLp.leftMargin = Ui.dp(this, 8);
        header.addView(label, labelLp);
        sections.addView(header, headerLp);

        int rowGap = Ui.dp(this, 14);
        for (int i = 0; i < items.size(); i += 3) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setBaselineAligned(false);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.topMargin = i == 0 ? Ui.dp(this, 10) : rowGap;
            for (int c = 0; c < 3; c++) {
                int index = i + c;
                View cell;
                if (index < items.size()) {
                    cell = addHeroPickerCard(items.get(index), dialog, posterHeight);
                } else {
                    cell = new View(this);
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (c > 0) lp.leftMargin = gap;
                row.addView(cell, lp);
            }
            sections.addView(row, rowLp);
        }
    }

    private void addHeroPickerEmpty(LinearLayout sections, String message) {
        TextView empty = new TextView(this);
        empty.setText(message);
        empty.setTextColor(palette.textSecondary);
        empty.setTextSize(13.5f);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(Ui.dp(this, 12), Ui.dp(this, 48), Ui.dp(this, 12), Ui.dp(this, 48));
        sections.addView(empty, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private View addHeroPickerCard(final MediaItem item, final Dialog dialog, int posterHeight) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setClickable(true);
        card.setFocusable(true);

        FrameLayout box = new FrameLayout(this);
        card.addView(box, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, posterHeight));

        final PosterImageView poster = new PosterImageView(this);
        poster.setPlaceholder(item.title, item.isShow());
        box.addView(poster, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final TextView titleView = new TextView(this);
        titleView.setText(item.title);
        titleView.setTextColor(palette.textPrimary);
        titleView.setTextSize(12.5f);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.topMargin = Ui.dp(this, 6);
        card.addView(titleView, titleLp);

        if (item.year > 0) {
            TextView year = new TextView(this);
            year.setText(String.valueOf(item.year));
            year.setTextColor(palette.textSecondary);
            year.setTextSize(10.5f);
            year.setSingleLine(true);
            LinearLayout.LayoutParams yearLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            yearLp.topMargin = Ui.dp(this, 1);
            card.addView(year, yearLp);
        }

        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                if (item.isShow()) {
                    loadShowSeasons(item);
                } else {
                    openMovieHero(item);
                }
            }
        });

        // Poster/detail/translation work is deferred until the card scrolls near the
        // viewport; building a long history section must not fire hundreds of requests.
        heroPickerPendingViews.add(card);
        heroPickerPendingImages.add(new Runnable() {
            @Override public void run() {
                String url = item.getPosterUrl();
                if (url != null && !url.isEmpty()) {
                    imageLoader.load(url, poster);
                } else if (!item.detailLoaded && !item.detailFailed) {
                    repository.ensureDetails(item, new Repository.DetailsCallback() {
                        @Override public void onDetails(MediaItem updated, boolean changed) {
                            String loaded = updated.getPosterUrl();
                            if (loaded != null && !loaded.isEmpty() && poster.isAttachedToWindow()) {
                                imageLoader.load(loaded, poster);
                            }
                        }
                    });
                }
                repository.ensureTranslation(item, new Repository.DetailsCallback() {
                    @Override public void onDetails(MediaItem updated, boolean changed) {
                        if (changed && titleView.isAttachedToWindow()) titleView.setText(updated.title);
                    }
                });
            }
        });
        return card;
    }

    private void loadVisibleHeroPickerImages() {
        ScrollView scroll = heroPickerScrollView;
        if (scroll == null) return;
        android.graphics.Rect viewport = new android.graphics.Rect();
        if (!scroll.getGlobalVisibleRect(viewport)) return;
        viewport.inset(0, -Ui.dp(this, 200));
        int[] location = new int[2];
        for (int i = heroPickerPendingImages.size() - 1; i >= 0; i--) {
            View view = heroPickerPendingViews.get(i);
            if (!view.isAttachedToWindow() || view.getHeight() == 0) continue;
            view.getLocationOnScreen(location);
            if (location[1] + view.getHeight() >= viewport.top && location[1] <= viewport.bottom) {
                Runnable load = heroPickerPendingImages.remove(i);
                heroPickerPendingViews.remove(i);
                load.run();
            }
        }
    }

    private void openMovieHero(final MediaItem item) {
        String url = item.getPosterUrl();
        if (url != null && !url.isEmpty()) {
            showHeroCropDialog(item, -1, url, null);
            return;
        }
        if (item.detailFailed) {
            Toast.makeText(MainActivity.this, I18n.s(R.string.poster_not_loaded), Toast.LENGTH_SHORT).show();
            return;
        }
        repository.ensureDetails(item, new Repository.DetailsCallback() {
            @Override
            public void onDetails(MediaItem updated, boolean changed) {
                if (!isAlive()) return;
                String poster = updated.getPosterUrl();
                if (poster != null && !poster.isEmpty()) {
                    showHeroCropDialog(updated, -1, poster, null);
                } else {
                    Toast.makeText(MainActivity.this, I18n.s(R.string.poster_not_loaded), Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    private void loadShowSeasons(final MediaItem show) {
        Toast.makeText(this, I18n.s(R.string.seasons_loading), Toast.LENGTH_SHORT).show();
        repository.fetchShowSeasons(show, new Repository.SeasonsCallback() {
            @Override
            public void onLoaded(List<TraktClient.SeasonPoster> seasons, Exception error) {
                if (!isAlive()) return;
                if (error != null) {
                    Toast.makeText(MainActivity.this, I18n.s(R.string.seasons_load_failed), Toast.LENGTH_SHORT).show();
                    return;
                }
                if (seasons == null || seasons.isEmpty()) {
                    Toast.makeText(MainActivity.this, I18n.s(R.string.seasons_empty), Toast.LENGTH_SHORT).show();
                    return;
                }
                showSeasonPicker(show, seasons);
            }
        });
    }

    private void showSeasonPicker(final MediaItem show, final List<TraktClient.SeasonPoster> seasons) {
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_season_picker);
        dialog.setCanceledOnTouchOutside(true);
        dialog.setCancelable(true);

        final View card = dialog.findViewById(R.id.seasonPickerCard);
        final TextView title = dialog.findViewById(R.id.seasonPickerTitle);
        final ImageView close = dialog.findViewById(R.id.seasonPickerClose);
        final LinearLayout list = dialog.findViewById(R.id.seasonPickerList);

        card.setBackground(Skin.card(palette, this));
        card.setElevation(Ui.dp(this, 10));
        title.setText(I18n.s(R.string.choose_season_title, show.title));
        title.setTextColor(palette.textPrimary);
        close.setBackground(Skin.ghostButton(palette, this));
        close.setColorFilter(palette.textSecondary);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        });

        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        int screenHeight = getResources().getDisplayMetrics().heightPixels;
        int dialogWidth = Math.min(screenWidth - Ui.dp(this, 24), Ui.dp(this, 520));
        int contentWidth = dialogWidth - Ui.dp(this, 28) - Ui.dp(this, 32);
        int gap = Ui.dp(this, 10);
        int cellWidth = Math.max(Ui.dp(this, 74), (contentWidth - gap * 2) / 3);
        int posterHeight = cellWidth * 3 / 2;

        for (int i = 0; i < seasons.size(); i += 3) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setBaselineAligned(false);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.topMargin = i == 0 ? Ui.dp(this, 10) : Ui.dp(this, 14);
            for (int c = 0; c < 3; c++) {
                int index = i + c;
                View cell;
                if (index < seasons.size()) {
                    final TraktClient.SeasonPoster season = seasons.get(index);
                    final String label = seasonLabel(season.number);

                    LinearLayout cardCell = new LinearLayout(this);
                    cardCell.setOrientation(LinearLayout.VERTICAL);
                    cardCell.setClickable(true);
                    cardCell.setFocusable(true);
                    cardCell.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            dialog.dismiss();
                            showHeroCropDialog(show, season.number, season.posterUrl, null);
                        }
                    });

                    PosterImageView poster = new PosterImageView(this);
                    poster.setPlaceholder(label, true);
                    cardCell.addView(poster, new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, posterHeight));
                    if (season.posterUrl != null && !season.posterUrl.isEmpty()) {
                        imageLoader.load(season.posterUrl, poster);
                    }

                    TextView labelView = new TextView(this);
                    labelView.setText(label);
                    labelView.setTextColor(palette.textPrimary);
                    labelView.setTextSize(13f);
                    labelView.setTypeface(Typeface.DEFAULT_BOLD);
                    labelView.setIncludeFontPadding(false);
                    labelView.setGravity(Gravity.CENTER);
                    labelView.setSingleLine(true);
                    labelView.setEllipsize(TextUtils.TruncateAt.END);
                    LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    labelLp.topMargin = Ui.dp(this, 6);
                    cardCell.addView(labelView, labelLp);

                    StringBuilder sub = new StringBuilder();
                    if (season.episodeCount > 0) {
                        sub.append(I18n.quantity(R.plurals.episode_count, season.episodeCount));
                    }
                    String seasonTitle = season.title == null ? "" : season.title.trim();
                    String lowerTitle = seasonTitle.toLowerCase(java.util.Locale.ROOT);
                    boolean redundantTitle = lowerTitle.contains("season") || lowerTitle.contains("special")
                            || seasonTitle.equals(label);
                    if (!seasonTitle.isEmpty() && !redundantTitle) {
                        if (sub.length() > 0) sub.append(" · ");
                        sub.append(seasonTitle);
                    }
                    if (sub.length() > 0) {
                        TextView subView = new TextView(this);
                        subView.setText(sub.toString());
                        subView.setTextColor(palette.textSecondary);
                        subView.setTextSize(11f);
                        subView.setIncludeFontPadding(false);
                        subView.setGravity(Gravity.CENTER);
                        subView.setSingleLine(true);
                        subView.setEllipsize(TextUtils.TruncateAt.END);
                        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                        subLp.topMargin = Ui.dp(this, 1);
                        cardCell.addView(subView, subLp);
                    }
                    cell = cardCell;
                } else {
                    cell = new View(this);
                }
                LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (c > 0) cellLp.leftMargin = gap;
                row.addView(cell, cellLp);
            }
            list.addView(row, rowLp);
        }

        int rowCount = (seasons.size() + 2) / 3;
        int desiredHeight = Ui.dp(this, 70) + rowCount * (posterHeight + Ui.dp(this, 56));
        int dialogHeight = Math.min(desiredHeight, Math.round(screenHeight * 0.82f));
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.width = dialogWidth;
            lp.height = dialogHeight;
            lp.gravity = Gravity.CENTER;
            lp.dimAmount = 0.58f;
            w.setAttributes(lp);
        }
        dialog.show();
    }

    private void chooseHeroImage() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("image/*");
            startActivityForResult(intent, REQUEST_HERO_IMAGE);
        } catch (Exception e) {
            Toast.makeText(this, I18n.s(R.string.image_picker_failed), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_HERO_IMAGE || resultCode != RESULT_OK || data == null
                || data.getData() == null) {
            return;
        }
        importHeroImage(data.getData());
    }

    private void importHeroImage(final Uri uri) {
        final File target = new File(getFilesDir(), "hero_background.img");
        final File staging = new File(getFilesDir(), "hero_background.tmp");
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean copied = false;
                try {
                    InputStream input = getContentResolver().openInputStream(uri);
                    if (input == null) throw new IllegalStateException("empty stream");
                    FileOutputStream output = new FileOutputStream(staging);
                    try {
                        byte[] buffer = new byte[8192];
                        int read;
                        long total = 0;
                        while ((read = input.read(buffer)) != -1) {
                            total += read;
                            if (total > 16L * 1024L * 1024L) {
                                throw new IllegalStateException("image too large");
                            }
                            output.write(buffer, 0, read);
                        }
                        copied = total > 0;
                    } finally {
                        input.close();
                        output.close();
                    }
                    if (copied) {
                        if (target.exists() && !target.delete()) {
                            throw new IllegalStateException("cannot replace image");
                        }
                        if (!staging.renameTo(target)) {
                            throw new IllegalStateException("cannot save image");
                        }
                    }
                } catch (Exception ignored) {
                    copied = false;
                } finally {
                    if (!copied && staging.exists()) staging.delete();
                }
                final boolean success = copied;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (!isAlive()) return;
                        if (!success) {
                            Toast.makeText(MainActivity.this, I18n.s(R.string.image_import_failed), Toast.LENGTH_SHORT).show();
                            return;
                        }
                        showHeroCropDialog(null, -1, null, target.getAbsolutePath());
                    }
                });
            }
        }, "hero-image-import").start();
    }

    private void showHeroCropDialog(final MediaItem item, final int seasonNumber,
                                    final String imageUrl, final String localPath) {
        final View content = LayoutInflater.from(this).inflate(R.layout.dialog_hero_crop, null);
        final SmartCropImageView preview = content.findViewById(R.id.heroCropPreview);
        preview.setManualFocus(prefs.getHeroFocusX(), prefs.getHeroFocusY());
        if (localPath != null) {
            imageLoader.loadLocalImageInto(localPath, preview);
        } else {
            imageLoader.loadImageInto(imageUrl, preview);
        }

        preview.setOnTouchListener(new View.OnTouchListener() {
            private float downX;
            private float downY;
            private float startX;
            private float startY;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = event.getX();
                        downY = event.getY();
                        startX = preview.getFocusX();
                        startY = preview.getFocusY();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = (downX - event.getX()) / Math.max(1f, preview.getWidth());
                        float dy = (downY - event.getY()) / Math.max(1f, preview.getHeight());
                        preview.setFocusPoint(startX + dx, startY + dy);
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        preview.performClick();
                        return true;
                    default:
                        return true;
                }
            }
        });

        final AlertDialog cropDialog = new AlertDialog.Builder(this, dialogTheme())
                .setTitle(I18n.s(R.string.crop_title))
                .setView(content)
                .setNegativeButton(I18n.s(R.string.cancel), null)
                .setPositiveButton(I18n.s(R.string.save), null)
                .create();
        cropDialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface dialog) {
                cropDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (preview.getDrawable() == null) {
                            Toast.makeText(MainActivity.this, I18n.s(R.string.image_loading), Toast.LENGTH_SHORT).show();
                            return;
                        }
                        prefs.setHeroFocus(preview.getFocusX(), preview.getFocusY());
                        if (item != null) {
                            setHero(item, seasonNumber, imageUrl, preview.getFocusX(), preview.getFocusY());
                        } else {
                            setUploadedHero(localPath, preview.getFocusX(), preview.getFocusY());
                        }
                        cropDialog.dismiss();
                    }
                });
            }
        });
        cropDialog.show();
    }

    private void loadVisibleListImages() {
        if (currentTab != TAB_LISTS || listsScroll == null) return;
        android.graphics.Rect viewport = new android.graphics.Rect();
        if (!listsScroll.getGlobalVisibleRect(viewport)) return;
        viewport.inset(0, -Ui.dp(this, 200));
        int[] location = new int[2];
        for (int i = pendingListImages.size() - 1; i >= 0; i--) {
            View view = pendingListImageViews.get(i);
            if (!view.isAttachedToWindow() || view.getHeight() == 0) continue;
            view.getLocationOnScreen(location);
            if (location[1] + view.getHeight() >= viewport.top && location[1] <= viewport.bottom) {
                Runnable load = pendingListImages.remove(i);
                pendingListImageViews.remove(i);
                load.run();
            }
        }
    }

    private void maybeLoadMoreTrending() {
        if (lists == null || !lists.hasMoreTrending || trendingLoading || listsSyncing) return;
        int rowIndex = Math.max(0, (lists.trending.size() - 6) / 3 - 1);
        if (rowIndex >= trendingGrid.getChildCount()) return;
        View row = trendingGrid.getChildAt(rowIndex);
        int[] location = new int[2];
        row.getLocationOnScreen(location);
        int[] scrollLocation = new int[2];
        listsScroll.getLocationOnScreen(scrollLocation);
        if (location[1] > scrollLocation[1] + listsScroll.getHeight()) return;
        trendingLoading = true;
        trendingSub.setText(I18n.s(R.string.trending_loading));
        final ListsData loadingData = lists;
        repository.loadMoreTrending(loadingData, new Repository.TrendingCallback() {
            @Override public void onLoaded(boolean changed, Exception error) {
                if (!isAlive()) return;
                trendingLoading = false;
                if (lists != loadingData) return;
                trendingSub.setText(error == null ? I18n.s(R.string.trending_more) : I18n.s(R.string.trending_retry));
                if (changed) {
                    buildTrendingGrid(lists.trending);
                    trendingCount.setText(I18n.quantity(R.plurals.title_count, lists.trending.size()));
                    listsScroll.post(new Runnable() {
                        @Override public void run() { loadVisibleListImages(); }
                    });
                }
            }
        });
    }

    private static String appendPart(StringBuilder sb, String part) {
        if (part == null || part.isEmpty()) {
            return sb.toString();
        }
        if (sb.length() > 0) {
            sb.append(" · ");
        }
        sb.append(part);
        return sb.toString();
    }

    private void buildListPosterGrid(LinearLayout container, List<MediaItem> items) {
        container.removeAllViews();
        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        int sidePadding = Ui.dp(this, 32);
        int gap = Ui.dp(this, 10);
        int cellWidth = Math.max(Ui.dp(this, 80), (screenWidth - sidePadding - gap * 2) / 3);
        int posterHeight = cellWidth * 3 / 2;
        LayoutInflater inflater = LayoutInflater.from(this);
        for (int i = 0; i < items.size(); i += 3) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setBaselineAligned(false);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) rowLp.topMargin = Ui.dp(this, 16);
            container.addView(row, rowLp);
            for (int c = 0; c < 3; c++) {
                int index = i + c;
                View cell;
                if (index < items.size()) {
                    cell = addListCard(items.get(index), cellWidth, posterHeight);
                } else {
                    cell = new View(this);
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (c > 0) lp.leftMargin = gap;
                row.addView(cell, lp);
            }
        }
    }

    private View addListCard(final MediaItem item, int cellWidth, int posterHeight) {
        final int cardW = cellWidth;
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout box = new FrameLayout(this);
        card.addView(box, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, posterHeight));

        final PosterImageView poster = new PosterImageView(this);
        box.addView(poster, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        poster.setPlaceholder(item.title, item.isShow());

        TextView type = new TextView(this);
            type.setText(I18n.s(item.isShow() ? R.string.show : R.string.movie));
        type.setTextSize(9f);
        type.setTypeface(Typeface.DEFAULT_BOLD);
        type.setIncludeFontPadding(false);
        type.setPadding(Ui.dp(this, 5), Ui.dp(this, 2), Ui.dp(this, 5), Ui.dp(this, 2));
        type.setBackground(Skin.pill(item.isShow() ? palette.showBlue : palette.accent, 5f, this));
        type.setTextColor(item.isShow() ? 0xFFFFFFFF : palette.accentOn);
        FrameLayout.LayoutParams typeLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        typeLp.gravity = Gravity.TOP | Gravity.LEFT;
        typeLp.leftMargin = Ui.dp(this, 6);
        typeLp.topMargin = Ui.dp(this, 6);
        box.addView(type, typeLp);

        if (item.rating > 0) {
            TextView rate = new TextView(this);
            rate.setText(String.format(Locale.US, "★ %.1f", item.rating));
            rate.setTextSize(9f);
            rate.setTypeface(Typeface.DEFAULT_BOLD);
            rate.setIncludeFontPadding(false);
            rate.setPadding(Ui.dp(this, 5), Ui.dp(this, 2), Ui.dp(this, 5), Ui.dp(this, 2));
            rate.setBackgroundResource(R.drawable.bg_badge_rating);
            rate.setTextColor(palette.gold);
            FrameLayout.LayoutParams rateLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rateLp.gravity = Gravity.TOP | Gravity.RIGHT;
            rateLp.rightMargin = Ui.dp(this, 6);
            rateLp.topMargin = Ui.dp(this, 6);
            box.addView(rate, rateLp);
        }

        final TextView title = new TextView(this);
        title.setText(item.title);
        title.setTextColor(palette.textPrimary);
        title.setTextSize(12.5f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.topMargin = Ui.dp(this, 6);
        card.addView(title, titleLp);

        TextView sub = new TextView(this);
        sub.setText(buildListSubtitle(item));
        sub.setTextColor(palette.textSecondary);
        sub.setTextSize(10.5f);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = Ui.dp(this, 1);
        card.addView(sub, subLp);

        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                DetailSheet.show(MainActivity.this, repository, item);
            }
        });
        pendingListImageViews.add(card);
        pendingListImages.add(new Runnable() {
            @Override public void run() {
                String url = item.getPosterUrl();
                if (url != null) imageLoader.load(url, poster);
                else if (!item.detailLoaded && !item.detailFailed) {
                    repository.ensureDetails(item, new Repository.DetailsCallback() {
                        @Override public void onDetails(MediaItem updated, boolean changed) {
                            if (updated.getPosterUrl() != null && poster.isAttachedToWindow()) {
                                imageLoader.load(updated.getPosterUrl(), poster);
                            }
                        }
                    });
                }
                repository.ensureTranslation(item, new Repository.DetailsCallback() {
                    @Override public void onDetails(MediaItem updated, boolean changed) {
                        if (changed && title.isAttachedToWindow()) title.setText(updated.title);
                    }
                });
            }
        });
        return card;
    }

    private static String buildListSubtitle(MediaItem item) {
        StringBuilder sb = new StringBuilder();
        if (item.year > 0) {
            sb.append(item.year);
        }
        if (item.isShow()) {
            if (item.airedEpisodes > 0) {
                appendPart(sb, I18n.quantity(R.plurals.total_episodes, item.airedEpisodes));
            } else if (!item.network.isEmpty()) {
                appendPart(sb, item.network);
            } else {
                appendPart(sb, I18n.s(R.string.show));
            }
        } else {
            if (item.runtime > 0) {
                appendPart(sb, I18n.quantity(R.plurals.minute_count, item.runtime));
            } else {
                appendPart(sb, I18n.s(R.string.movie));
            }
        }
        if (sb.length() == 0) {
            sb.append(I18n.s(item.isShow() ? R.string.show : R.string.movie));
        }
        return sb.toString();
    }

    private void buildTrendingGrid(List<MediaItem> items) {
        LayoutInflater inflater = LayoutInflater.from(this);
        int n = items.size();
        int start = trendingGrid.getChildCount() * 3;
        int cellWidth = (getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 52)) / 3;
        for (int i = start; i < n; i += 3) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setBaselineAligned(false);
            row.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            for (int c = 0; c < 3; c++) {
                int index = i + c;
                View cell;
                if (index < n) {
                    final MediaItem item = items.get(index);
                    cell = addListCard(item, cellWidth, cellWidth * 3 / 2);
                    cell.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            DetailSheet.show(MainActivity.this, repository, item);
                        }
                    });
                } else {
                    cell = new View(this);
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (c > 0) {
                    lp.leftMargin = Ui.dp(this, 10);
                }
                row.addView(cell, lp);
            }
            LinearLayout.LayoutParams rowLp = (LinearLayout.LayoutParams) row.getLayoutParams();
            if (i > 0) {
                rowLp.topMargin = Ui.dp(this, 16);
            }
            trendingGrid.addView(row);
        }
    }

    private void syncLists(final boolean manual) {
        if (listsSyncing) {
            return;
        }
        listsSyncing = true;
        if (manual) {
            setRefreshBusy(btnListsRefresh, true);
        }
        if (currentTab == TAB_LISTS) {
            showListsStatus(true, manual ? I18n.s(R.string.syncing_lists) : I18n.s(R.string.syncing_all_lists));
        }
        if (currentTab == TAB_SETTINGS) {
            renderSettings();
        }

        repository.syncLists(new Repository.ProgressCallback() {
            @Override
            public void onProgress(String message) {
                if (!isAlive() || !listsSyncing) {
                    return;
                }
                if (currentTab == TAB_LISTS && listsStatusRow.getVisibility() == View.VISIBLE
                        && listsProgress.getVisibility() == View.VISIBLE) {
                    listsStatusText.setTextColor(palette.textSecondary);
                    listsStatusText.setText(message);
                }
            }
        }, new Repository.ListsCallback() {
            @Override
            public void onSuccess(ListsData data) {
                if (!isAlive()) {
                    return;
                }
                listsSyncing = false;
                if (manual) {
                    setRefreshBusy(btnListsRefresh, false);
                }
                renderLists(data);
                if (currentTab == TAB_LISTS) {
                    hideListsStatus();
                }
                if (currentTab == TAB_SETTINGS) {
                    renderSettings();
                }
                if (manual) {
                    Toast.makeText(MainActivity.this, I18n.s(R.string.lists_updated), Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onError(Exception e, ListsData cached) {
                if (!isAlive()) {
                    return;
                }
                listsSyncing = false;
                if (manual) {
                    setRefreshBusy(btnListsRefresh, false);
                }
                if (isSessionExpired(e)) {
                    handleSessionExpired();
                    return;
                }
                String msg = friendlyMessage(e);
                if (lists == null && cached != null) {
                    renderLists(cached);
                }
                if (lists == null) {
                    showListsPlaceholders();
                }
                if (currentTab == TAB_LISTS) {
                    showListsError(msg);
                }
                if (currentTab == TAB_SETTINGS) {
                    renderSettings();
                }
                if (manual) {
                    Toast.makeText(MainActivity.this, I18n.s(R.string.sync_failed_message, msg), Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    // ------------------------------------------------------------------ settings page
    private void setupSettingsPage() {
        btnHeroChoose.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { chooseHero(); }
        });
        btnHeroUpload.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { chooseHeroImage(); }
        });
        syncActionRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (librarySyncing || listsSyncing) {
                    return;
                }
                Toast.makeText(MainActivity.this, I18n.s(R.string.sync_starting), Toast.LENGTH_SHORT).show();
                syncLibrary(true);
                syncLists(true);
            }
        });
        btnLogout.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmLogout();
            }
        });
        modeSystem.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { setThemeMode(Prefs.THEME_SYSTEM); }
        });
        modeLight.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { setThemeMode(Prefs.THEME_LIGHT); }
        });
        modeDark.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { setThemeMode(Prefs.THEME_DARK); }
        });
        rowAutoHide.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchAutoHide.toggle();
            }
        });
        switchAutoHide.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (isChecked == prefs.isNavAutoHide()) {
                    return;
                }
                prefs.setNavAutoHide(isChecked);
                if (!isChecked) {
                    showNav();
                }
            }
        });
        settingsScroll.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            @Override
            public void onScrollChange(View v, int scrollX, int scrollY, int oldScrollX, int oldScrollY) {
                handleScrollDelta(scrollY - oldScrollY, scrollY);
            }
        });
    }

    private void setThemeMode(int mode) {
        if (prefs.getThemeMode() == mode) return;
        prefs.setThemeMode(mode);
        recreate();
    }

    private void buildThemeRow() {
        themeRow.removeAllViews();
        final String[] accentNames = getResources().getStringArray(R.array.accent_names);
        for (int i = 0; i < accentNames.length; i++) {
            final int index = i;
            final boolean selected = index == palette.accentIndex;

            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setClickable(true);
            item.setFocusable(true);
            item.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            FrameLayout holder = new FrameLayout(this);
            View dot = new View(this);
            dot.setBackground(Skin.swatch(palette, this, Palette.accentColor(index), selected));
            FrameLayout.LayoutParams dotLp = new FrameLayout.LayoutParams(Ui.dp(this, 32), Ui.dp(this, 32));
            dotLp.gravity = Gravity.CENTER;
            holder.addView(dot, dotLp);
            item.addView(holder, new LinearLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46)));

            TextView label = new TextView(this);
            label.setText(accentNames[index]);
            label.setTextSize(11.5f);
            label.setGravity(Gravity.CENTER);
            label.setSingleLine(true);
            label.setTextColor(selected ? accentTextColor() : palette.textSecondary);
            label.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            labelLp.topMargin = Ui.dp(this, 2);
            item.addView(label, labelLp);

            item.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (index == prefs.getAccentIndex()) {
                        return;
                    }
                    prefs.setAccentIndex(index);
                    recreate();
                }
            });
            themeRow.addView(item);
        }
    }

    private String initialOf(String name) {
        String t = name == null ? "" : name.trim();
        if (t.isEmpty()) {
            return "C";
        }
        int end = t.offsetByCodePoints(0, 1);
        return t.substring(0, end).toUpperCase(Locale.ROOT);
    }

    private void renderSettings() {
        boolean demo = prefs.isDemo();
        boolean syncing = librarySyncing || listsSyncing;

        String uname;
        if (demo) {
            uname = I18n.s(R.string.demo_guest);
        } else {
            uname = library != null && !library.username.isEmpty() ? library.username : prefs.getUsername();
            if (uname == null || uname.trim().isEmpty()) {
                uname = I18n.s(R.string.trakt_user);
            }
        }
        settingsUsername.setText(uname);
        settingsAvatar.setText(initialOf(uname));
        String avatarUrl = prefs.getAvatarUrl();
        if (!demo && avatarUrl != null && !avatarUrl.isEmpty()) {
            settingsAvatarImage.setVisibility(View.VISIBLE);
            settingsAvatarImage.setTag(R.id.tag_image_url, avatarUrl);
            imageLoader.loadImageInto(avatarUrl, settingsAvatarImage);
        } else {
            settingsAvatarImage.setImageDrawable(null);
            settingsAvatarImage.setVisibility(View.GONE);
        }

        StringBuilder meta = new StringBuilder();
        if (demo) {
            meta.append(I18n.s(R.string.demo_account));
        } else {
            boolean vip = library != null ? library.vip : prefs.isVip();
            String slug = prefs.getUserSlug();
            if (slug == null || slug.isEmpty()) slug = uname;
            meta.append(I18n.s(R.string.connected_account, slug));
        }
        settingsAccountMeta.setText(meta.toString());

        boolean vip = library != null ? library.vip : prefs.isVip();
        String plan = demo ? I18n.s(R.string.demo_mode)
                : (vip ? I18n.s(R.string.vip) : I18n.s(R.string.standard_account));
        settingsPlanBadge.setText(plan);
        accountStatusDot.setVisibility(demo ? View.GONE : View.VISIBLE);

        long savedAt = 0L;
        if (library != null) savedAt = Math.max(savedAt, library.savedAt);
        if (lists != null) savedAt = Math.max(savedAt, lists.savedAt);
        syncTime.setText(syncing ? I18n.s(R.string.syncing) : savedAt > 0
                ? Ui.formatSyncTime(savedAt) : I18n.s(R.string.not_synced));

        btnSyncNow.setText(syncing ? I18n.s(R.string.syncing) : I18n.s(R.string.sync_now));
        syncActionRow.setEnabled(!syncing);
        syncActionRow.setAlpha(syncing ? 0.6f : 1f);
        btnLogout.setEnabled(!loggingOut);
        btnLogout.setAlpha(loggingOut ? 0.5f : 1f);

        int themeMode = prefs.getThemeMode();
        styleThemeMode(modeSystem, themeMode == Prefs.THEME_SYSTEM);
        styleThemeMode(modeLight, themeMode == Prefs.THEME_LIGHT);
        styleThemeMode(modeDark, themeMode == Prefs.THEME_DARK);
        switchAutoHide.setChecked(prefs.isNavAutoHide());
        btnHeroChoose.setAlpha(1f);
        btnHeroUpload.setAlpha(1f);

    }

    private int dialogTheme() {
        return ThemeManager.isDark(this)
                ? android.R.style.Theme_Material_Dialog_Alert
                : android.R.style.Theme_Material_Light_Dialog_Alert;
    }

    private void styleThemeMode(TextView view, boolean selected) {
        view.setBackground(Skin.chip(palette, selected, this));
        view.setTextColor(selected ? palette.accentOn : palette.textSecondary);
        view.setTypeface(selected ? Typeface.create("sans-serif-medium", Typeface.NORMAL) : Typeface.DEFAULT);
    }

    private void confirmLogout() {
        if (loggingOut) {
            return;
        }
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(R.layout.dialog_confirm);
        d.setCanceledOnTouchOutside(true);
        d.setCancelable(true);

        View card = d.findViewById(R.id.confirmCard);
        TextView title = d.findViewById(R.id.confirmTitle);
        TextView message = d.findViewById(R.id.confirmMessage);
        View cancel = d.findViewById(R.id.btnConfirmCancel);
        View confirm = d.findViewById(R.id.btnConfirmLogout);

        card.setBackground(Skin.card(palette, this));
        title.setTextColor(palette.textPrimary);
        message.setTextColor(palette.textSecondary);
        cancel.setBackground(Skin.ghostButton(palette, this));
        ((TextView) cancel).setTextColor(palette.textPrimary);
        confirm.setBackground(Skin.primaryButton(palette, this));
        ((TextView) confirm).setTextColor(palette.accentOn);

        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            lp.gravity = Gravity.CENTER;
            lp.dimAmount = 0.62f;
            w.setAttributes(lp);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }

        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                d.dismiss();
            }
        });
        confirm.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                d.dismiss();
                doLogout();
            }
        });
        d.show();
        if (w != null) {
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void doLogout() {
        if (loggingOut) {
            return;
        }
        loggingOut = true;
        renderSettings();
        repository.logout(new Repository.DoneCallback() {
            @Override
            public void onDone() {
                if (!isAlive()) {
                    return;
                }
                Toast.makeText(MainActivity.this, I18n.s(R.string.signed_out), Toast.LENGTH_SHORT).show();
                goToLogin(false);
            }
        });
    }

    // ------------------------------------------------------------------ session helpers
    private static boolean isSessionExpired(Exception e) {
        return e instanceof TraktApi.ApiException && ((TraktApi.ApiException) e).isSessionExpired();
    }

    private static String friendlyMessage(Exception e) {
        String msg = e == null ? null : e.getMessage();
        return msg == null || msg.trim().isEmpty() ? I18n.s(R.string.try_again) : msg;
    }

    private void handleSessionExpired() {
        if (loggedOut) {
            return;
        }
        loggedOut = true;
        repository.expireSessionLocal();
        goToLogin(true);
    }

    private void goToLogin(boolean expired) {
        Intent intent = new Intent(this, LoginActivity.class);
        if (expired) {
            intent.putExtra(LoginActivity.EXTRA_EXPIRED, true);
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
