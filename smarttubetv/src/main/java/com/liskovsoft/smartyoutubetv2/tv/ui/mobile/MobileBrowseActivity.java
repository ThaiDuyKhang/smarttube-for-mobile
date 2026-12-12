package com.liskovsoft.smartyoutubetv2.tv.ui.mobile;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.content.res.Resources;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.PagerSnapHelper;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.sharedutils.helpers.AppInfoHelpers;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.BrowseSection;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsGroup;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.common.app.models.errors.ErrorFragmentData;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.SearchPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.YTSignInPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.AccountSelectionPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.BrowseView;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.tv.R;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Mobile build: the main screen. Bottom tabs (Home, Shorts, Subscriptions, You), category chips, vertical feed and the
 * explore menu. All the data comes from {@link BrowsePresenter} (same as the TV screen).
 */
public class MobileBrowseActivity extends MobileActivity implements BrowseView, MobileFeedAdapter.Callback {
    private static final int TAB_HOME = 0;
    private static final int TAB_SHORTS = 1;
    private static final int TAB_SUBSCRIPTIONS = 2;
    private static final int TAB_YOU = 3;
    private static final int LOAD_MORE_THRESHOLD = 4;
    /**
     * Sections that have their own place (a tab or a top bar button) instead of a chip
     */
    private static final List<Integer> NON_CHIP_SECTIONS = Arrays.asList(
            MediaGroup.TYPE_SHORTS, MediaGroup.TYPE_SUBSCRIPTIONS, MediaGroup.TYPE_HISTORY, MediaGroup.TYPE_SETTINGS,
            MediaGroup.TYPE_NOTIFICATIONS, MediaGroup.TYPE_CHANNEL_UPLOADS, MediaGroup.TYPE_MY_VIDEOS,
            MediaGroup.TYPE_PLAYBACK_QUEUE, MediaGroup.TYPE_BLOCKED_CHANNELS, MediaGroup.TYPE_USER_PLAYLISTS);

    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final List<BrowseSection> mSections = new ArrayList<>();
    private final List<Block> mBlocks = new ArrayList<>();
    private final List<SettingsItem> mSettings = new ArrayList<>();
    private BrowsePresenter mPresenter;
    private BrowseSection mCurrentSection;
    private int mLastHomeSectionId = MediaGroup.TYPE_HOME;
    private int mCurrentTab = TAB_HOME;
    private boolean mIsFirstSectionSelected;
    private boolean mIsNewToYou;
    private boolean mIsHistoryPage;
    private final Object mLibraryHeaderOwner = new Object();
    private int mYouChip;
    private String mYouAccountKey;
    private final java.util.Map<Integer, List<Video>> mYouContent = new java.util.HashMap<>();
    private final List<Integer> mYouContentLoading = new ArrayList<>();
    private long mNewToYouSeed;
    private View mHeader;
    private View mSubsHeader;
    private LinearLayout mSubsChannels;
    private LinearLayout mSubsFilters;
    private int mSubsFilter = FILTER_ALL;
    private boolean mIsSubsChannelsLoaded;
    private static final int FILTER_ALL = 0;
    private static final int FILTER_TODAY = 1;
    private static final int FILTER_VIDEOS = 2;
    private static final int FILTER_SHORTS = 3;
    private static final int FILTER_LIVE = 4;
    private static final int FILTER_CONTINUE = 5;
    private static final int FILTER_UNWATCHED = 6;
    private final Object mHistoryHeaderOwner = new Object();
    private final java.util.Map<Integer, SettingsItem> mLibraryItems = new java.util.HashMap<>();
    private boolean mIsCreated;
    private Video mLastLoadMoreVideo;

    private RecyclerView mFeed;
    private GridLayoutManager mLayoutManager;
    private final PagerSnapHelper mSnapHelper = new PagerSnapHelper();
    private boolean mIsSnapAttached;
    private MobileFeedAdapter mAdapter;
    private View mTopBar;
    private View mChipsScroll;
    private LinearLayout mChips;
    private View mExploreButton;
    private View mSettingsButton;
    private View mNotificationsButton;
    private ProgressBar mProgress;
    private View mErrorView;
    private TextView mErrorMessage;
    private Button mErrorAction;
    private LinearLayout mBottomNav;
    private View mDrawer;
    private View mDrawerScrim;
    private LinearLayout mDrawerItems;
    private final List<View> mTabViews = new ArrayList<>();

    /**
     * Videos of one group (shelf) of the current section
     */
    private static class Block {
        final int id;
        final String title;
        final boolean isShorts;
        final List<Video> videos = new ArrayList<>();

        Block(VideoGroup group) {
            id = group.getId();
            title = group.getTitle();
            isShorts = group.isShorts();
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.mobile_activity_browse);

        initViews();
        initBottomNav();

        mPresenter = BrowsePresenter.instance(this);
        mPresenter.setView(this);
        mPresenter.onViewInitialized();
        mIsCreated = true;
    }

    @Override
    protected void onResume() {
        super.onResume();

        // A newer version on GitHub: a notice that opens the update page (checked at most every few hours)
        if (android.os.Build.VERSION.SDK_INT >= 21) { // the mobile build starts at Android 5 (the TV one doesn't use this screen)
            MobileUpdateActivity.notifyIfUpdateAvailable(this);
        }

        if (!mIsCreated) {
            mPresenter.onViewResumed();
        }

        mIsCreated = false;

        // Another account: the You page lists are loaded again
        Account account = getAccount();
        String accountKey = account != null ? account.getName() + "|" + account.getEmail() : null;
        if (!TextUtils.equals(accountKey, mYouAccountKey)) {
            mYouAccountKey = accountKey;
            mYouContent.clear();
            mYouContentLoading.clear();
        }
        updateTabs();
        if (mCurrentTab == TAB_YOU) {
            rebuildFeed(); // the account could be changed
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        MobileFeedEngine.flush(this);
        mPresenter.onViewPaused();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        mHandler.removeCallbacksAndMessages(null);
        mPresenter.onViewDestroyed();
    }

    @Override
    public void onBackPressed() {
        if (isDrawerOpen()) {
            closeDrawer();
            return;
        }

        // A page of a tab (settings, playlists, all subscriptions...) goes back to the tab
        if (isSubpage()) {
            onTabClicked(mCurrentTab);
            return;
        }

        // Back to the first page of the Home tab before exit
        if (mCurrentSection != null && mCurrentSection.getId() != MediaGroup.TYPE_HOME && findSection(MediaGroup.TYPE_HOME) != null) {
            openSection(findSection(MediaGroup.TYPE_HOME));
            return;
        }

        super.onBackPressed();
    }

    private void initViews() {
        mHeader = findViewById(R.id.mobile_header);
        mSubsHeader = findViewById(R.id.mobile_subs_header);
        mSubsChannels = findViewById(R.id.mobile_subs_channels);
        mSubsFilters = findViewById(R.id.mobile_subs_filters);
        findViewById(R.id.mobile_subs_all).setOnClickListener(v -> openSectionById(MediaGroup.TYPE_CHANNEL_UPLOADS));
        // The feed starts below the header
        mHeader.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (b - t != ob - ot) {
                mFeed.post(this::applyFeedPadding);
            }
        });
        mTopBar = findViewById(R.id.mobile_top_bar);
        mChipsScroll = findViewById(R.id.mobile_chips_scroll);
        mChips = findViewById(R.id.mobile_chips);
        mExploreButton = findViewById(R.id.mobile_explore);
        mSettingsButton = findViewById(R.id.mobile_settings);
        mNotificationsButton = findViewById(R.id.mobile_notifications);
        mProgress = findViewById(R.id.mobile_progress);
        mErrorView = findViewById(R.id.mobile_error);
        mErrorMessage = findViewById(R.id.mobile_error_message);
        mErrorAction = findViewById(R.id.mobile_error_action);
        mBottomNav = findViewById(R.id.mobile_bottom_nav);
        mDrawer = findViewById(R.id.mobile_drawer);
        mDrawerScrim = findViewById(R.id.mobile_drawer_scrim);
        mDrawerItems = findViewById(R.id.mobile_drawer_items);

        mFeed = findViewById(R.id.mobile_feed);
        initPullToRefresh();
        // Phones in portrait: one card per row. Landscape and tablets: a grid, like the YouTube app.
        mLayoutManager = new GridLayoutManager(this, getSpanCount());
        mLayoutManager.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
            @Override
            public int getSpanSize(int position) {
                return mAdapter.getItemViewType(position) == MobileFeedAdapter.TYPE_VIDEO ? 1 : mLayoutManager.getSpanCount();
            }
        });
        mFeed.setLayoutManager(mLayoutManager);
        mFeed.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol) {
                updateSpanCount();
            }
        });
        // Gutters between grid cards (none on a single column)
        mFeed.addItemDecoration(new RecyclerView.ItemDecoration() {
            @Override
            public void getItemOffsets(@NonNull android.graphics.Rect outRect, @NonNull View view, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
                int position = parent.getChildAdapterPosition(view);
                if (mLayoutManager.getSpanCount() > 1 && position != RecyclerView.NO_POSITION
                        && mAdapter.getItemViewType(position) == MobileFeedAdapter.TYPE_VIDEO) {
                    outRect.left = dp(8);
                    outRect.right = dp(8);
                }
            }
        });
        mAdapter = new MobileFeedAdapter(this);
        mFeed.setAdapter(mAdapter);
        initRowDrag();
        mFeed.setHasFixedSize(true);
        mFeed.setItemViewCacheSize(8); // scrolling back up doesn't rebind the last cards
        if (mFeed.getItemAnimator() instanceof androidx.recyclerview.widget.SimpleItemAnimator) {
            // Updated cards don't blink
            ((androidx.recyclerview.widget.SimpleItemAnimator) mFeed.getItemAnimator()).setSupportsChangeAnimations(false);
        }
        mFeed.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
                if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                    snapHeader();
                }
            }

            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                checkLoadMore();
                moveHeader(dy);
            }
        });

        mExploreButton.setOnClickListener(v -> openDrawer());
        mDrawerScrim.setOnClickListener(v -> closeDrawer());
        findViewById(R.id.mobile_search).setOnClickListener(v -> SearchPresenter.instance(this).startSearch(null));
        mNotificationsButton.setOnClickListener(v -> openSectionById(MediaGroup.TYPE_NOTIFICATIONS));
        mSettingsButton.setOnClickListener(v -> {
            if (mCurrentSection != null && mCurrentSection.getId() == MediaGroup.TYPE_SETTINGS) {
                openSectionById(MediaGroup.TYPE_HISTORY); // close the settings: back to the You page
            } else {
                onSettingsClicked();
            }
        });
        findViewById(R.id.mobile_back).setOnClickListener(v -> onBackPressed());
        findViewById(R.id.mobile_account_pill).setOnClickListener(v -> onSwitchAccountClicked());

        ((TextView) findViewById(R.id.mobile_drawer_footer)).setText(
                String.format("%s %s", getString(R.string.app_name), AppInfoHelpers.getAppVersionName(this)));
    }

    // ------------------------------- Bottom navigation -------------------------------

    private void initBottomNav() {
        addTab(TAB_HOME, R.drawable.mobile_ic_home, R.drawable.mobile_ic_home_filled, getString(R.string.header_home));
        addTab(TAB_SHORTS, R.drawable.mobile_ic_shorts, R.drawable.mobile_ic_shorts_filled, getString(R.string.header_shorts));
        addTab(TAB_SUBSCRIPTIONS, R.drawable.mobile_ic_subscriptions, R.drawable.mobile_ic_subscriptions_filled,
                getString(R.string.header_subscriptions));
        addTab(TAB_YOU, R.drawable.mobile_ic_account, R.drawable.mobile_ic_account, getString(R.string.mobile_tab_you));
        updateTabs();
    }

    private void addTab(int tab, int iconResId, int selectedIconResId, String title) {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        view.setGravity(Gravity.CENTER);
        view.setBackgroundResource(getSelectableBackground());
        view.setContentDescription(title);

        ImageView icon = new ImageView(this);
        icon.setTag(new int[] {iconResId, selectedIconResId});
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        int iconSize = dp(24);
        view.addView(icon, new LinearLayout.LayoutParams(iconSize, iconSize));

        TextView label = new TextView(this);
        label.setText(title);
        label.setTextSize(10);
        label.setTextColor(ContextCompat.getColor(this, R.color.mobile_text));
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labelParams.topMargin = dp(2);
        view.addView(label, labelParams);

        view.setOnClickListener(v -> onTabClicked(tab));
        mBottomNav.addView(view, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        mTabViews.add(view);
    }

    private void updateTabs() {
        for (int i = 0; i < mTabViews.size(); i++) {
            ViewGroup tab = (ViewGroup) mTabViews.get(i);
            ImageView icon = (ImageView) tab.getChildAt(0);
            int[] icons = (int[]) icon.getTag();
            boolean selected = i == mCurrentTab;
            tab.setSelected(selected);

            // Signed in: the You tab shows the account avatar (a ring when selected), like the YouTube app
            if (i == TAB_YOU) {
                Account account = getAccount();
                String avatarUrl = account != null && !account.isEmpty() ? account.getAvatarImageUrl() : null;
                if (!TextUtils.isEmpty(avatarUrl)) {
                    icon.setBackgroundResource(selected ? R.drawable.mobile_avatar_ring : 0);
                    int padding = selected ? dp(2) : 0;
                    icon.setPadding(padding, padding, padding, padding);
                    if (!avatarUrl.equals(icon.getTag(R.id.mobile_tab_avatar))) {
                        icon.setTag(R.id.mobile_tab_avatar, avatarUrl);
                        Glide.with(this).load(avatarUrl).apply(com.bumptech.glide.request.RequestOptions.circleCropTransform()).into(icon);
                    }
                    continue;
                }
                icon.setTag(R.id.mobile_tab_avatar, null);
                icon.setBackgroundResource(0);
                icon.setPadding(0, 0, 0, 0);
                Glide.with(this).clear(icon);
            }

            icon.setImageResource(selected ? icons[1] : icons[0]);
        }

        boolean isShorts = mCurrentTab == TAB_SHORTS;
        boolean isYou = mCurrentTab == TAB_YOU;
        // Shorts: full screen pages. You: account header instead of the chips.
        mTopBar.setVisibility(isShorts ? View.GONE : View.VISIBLE);
        mChipsScroll.setVisibility(mCurrentTab == TAB_HOME ? View.VISIBLE : View.GONE);
        mSettingsButton.setVisibility(isYou ? View.VISIBLE : View.GONE);
        // Pages of the You tab (settings, playlists, channels...): back arrow and the page name, X closes the settings
        boolean isSubpage = isSubpage();
        boolean isYouRoot = isYouRoot();
        boolean isSettings = mCurrentSection != null && mCurrentSection.getId() == MediaGroup.TYPE_SETTINGS;
        findViewById(R.id.mobile_back).setVisibility(isSubpage ? View.VISIBLE : View.GONE);
        findViewById(R.id.mobile_logo).setVisibility(isSubpage || isYouRoot ? View.GONE : View.VISIBLE);
        findViewById(R.id.mobile_title).setVisibility(isYouRoot ? View.GONE : View.VISIBLE);
        // The You page: account switcher instead of the logo (like the YouTube app)
        findViewById(R.id.mobile_account_pill).setVisibility(isYouRoot ? View.VISIBLE : View.GONE);
        findViewById(R.id.mobile_account_pill_space).setVisibility(isYouRoot ? View.VISIBLE : View.GONE);
        ((TextView) findViewById(R.id.mobile_title)).setText(isSubpage ? getSubpageTitle() : getString(R.string.mobile_app_title));
        ((ImageButton) mSettingsButton).setImageResource(isSettings ? R.drawable.mobile_ic_close : R.drawable.mobile_ic_settings);
        mSettingsButton.setContentDescription(getString(isSettings ? R.string.mobile_close_player : R.string.mobile_settings));
        mNotificationsButton.setVisibility(findSection(MediaGroup.TYPE_NOTIFICATIONS) != null ? View.VISIBLE : View.GONE);
        // Shorts pages fill the feed exactly, so no bottom padding there
        boolean isSubsRoot = mCurrentTab == TAB_SUBSCRIPTIONS && !isSubpage;
        mSubsHeader.setVisibility(isSubsRoot && MobileUi.isSignedIn() ? View.VISIBLE : View.GONE);
        if (isSubsRoot) {
            updateSubsHeader();
        }
        showHeader();
        applyFeedPadding();
        setSnapEnabled(isShorts);
    }

    private void onTabClicked(int tab) {
        if (tab == mCurrentTab && tab != TAB_HOME && !isSubpage()) {
            mFeed.scrollToPosition(0);
            return;
        }

        switch (tab) {
            case TAB_HOME:
                if (mCurrentTab == TAB_HOME && mCurrentSection != null && mCurrentSection.getId() == mLastHomeSectionId) {
                    mFeed.scrollToPosition(0);
                    return;
                }
                BrowseSection home = findSection(mLastHomeSectionId);
                openSection(home != null ? home : getFirstChipSection());
                break;
            case TAB_SHORTS:
                openSectionById(MediaGroup.TYPE_SHORTS);
                break;
            case TAB_SUBSCRIPTIONS:
                openSectionById(MediaGroup.TYPE_SUBSCRIPTIONS);
                break;
            case TAB_YOU:
                openSectionById(MediaGroup.TYPE_HISTORY);
                break;
        }
    }

    private void setSnapEnabled(boolean enabled) {
        if (enabled == mIsSnapAttached) {
            return;
        }

        mSnapHelper.attachToRecyclerView(enabled ? mFeed : null);
        mIsSnapAttached = enabled;
    }

    // ------------------------------- Sections -------------------------------

    private void openSectionById(int sectionId) {
        BrowseSection section = findSection(sectionId);

        // Shorts and Subscriptions are fixed tabs: turned off in the section menu? Turn them on again.
        if (section == null && (sectionId == MediaGroup.TYPE_SHORTS || sectionId == MediaGroup.TYPE_SUBSCRIPTIONS)) {
            mPresenter.enableSection(sectionId, true);
            section = findSection(sectionId);
        }

        if (section != null) {
            openSection(section);
        } else if (sectionId == MediaGroup.TYPE_HISTORY) {
            // The section could be disabled. Show the account anyway.
            mCurrentSection = null;
            mCurrentTab = TAB_YOU;
            resetContent();
            updateTabs();
            updateChips();
            rebuildFeed();
        }
    }

    private void openSection(BrowseSection section) {
        if (section == null) {
            return;
        }

        mCurrentSection = section;
        mCurrentTab = getTab(section);
        mIsNewToYou = false;
        mIsHistoryPage = false;

        if (mCurrentTab == TAB_HOME) {
            mLastHomeSectionId = section.getId();
        }

        resetContent();
        updateTabs();
        updateChips();
        rebuildFeed();

        mPresenter.onSectionFocused(section.getId());
    }

    private void resetContent() {
        if (mHeader != null) {
            showHeader();
        }
        mBlocks.clear();
        mSettings.clear();
        mLastLoadMoreVideo = null;
        mEmptyPages = 0;
        mLastVideoCount = 0;
        hideError();
        mFeed.scrollToPosition(0);
    }

    private static int getTab(BrowseSection section) {
        if (section == null) {
            return TAB_YOU;
        }

        switch (section.getId()) {
            case MediaGroup.TYPE_SHORTS:
                return TAB_SHORTS;
            case MediaGroup.TYPE_SUBSCRIPTIONS:
            case MediaGroup.TYPE_CHANNEL_UPLOADS: // "All subscriptions"
                return TAB_SUBSCRIPTIONS;
            default:
                // Chips stay on Home. History, playlists, channels, etc. are pages of the You tab.
                return isChipSection(section) ? TAB_HOME : TAB_YOU;
        }
    }

    private BrowseSection findSection(int sectionId) {
        for (BrowseSection section : mSections) {
            if (section.getId() == sectionId) {
                return section;
            }
        }

        return null;
    }

    private int indexOf(int sectionId) {
        for (int i = 0; i < mSections.size(); i++) {
            if (mSections.get(i).getId() == sectionId) {
                return i;
            }
        }

        return -1;
    }

    private static boolean isChipSection(BrowseSection section) {
        return !NON_CHIP_SECTIONS.contains(section.getId());
    }

    private BrowseSection getFirstChipSection() {
        for (BrowseSection section : mSections) {
            if (isChipSection(section)) {
                return section;
            }
        }

        return mSections.isEmpty() ? null : mSections.get(0);
    }

    // ------------------------------- Chips -------------------------------

    private void updateChips() {
        // Keep the explore button (first child)
        mChips.removeViews(1, mChips.getChildCount() - 1);

        // Chips: the sections, then "New to you" (recent videos you haven't watched, from the Home recommendations)
        List<Object> chips = new ArrayList<>(getChipSections());
        BrowseSection home = findSection(MediaGroup.TYPE_HOME);
        if (home != null) {
            chips.add(NEW_TO_YOU);
        }
        MobileOrder.sort(this, ORDER_CHIPS, chips, this::chipKey);

        for (Object item : chips) {
            boolean isNewToYou = item == NEW_TO_YOU;
            BrowseSection section = isNewToYou ? home : (BrowseSection) item;
            boolean selected = mCurrentTab == TAB_HOME && (isNewToYou ? mIsNewToYou :
                    !mIsNewToYou && mCurrentSection != null && mCurrentSection.getId() == section.getId());
            TextView chip = createChip(isNewToYou ? getString(R.string.mobile_new_to_you) :
                    section.getId() == MediaGroup.TYPE_HOME ? getString(R.string.mobile_all) : section.getTitle(), selected);
            chip.setOnClickListener(v -> {
                if (isNewToYou) {
                    openNewToYou(home);
                } else {
                    openSection(section);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(32));
            lp.setMarginStart(dp(8));
            mChips.addView(chip, lp);
            // Long press and drag: a new place for the chip
            MobileDragReorder.attach(chip, chipKey(item), mChips, 1, keys -> MobileOrder.save(this, ORDER_CHIPS, keys), null);
        }
    }

    private static final Object NEW_TO_YOU = new Object();
    private static final String ORDER_CHIPS = "chips";
    private static final String ORDER_DRAWER = "drawer";
    private static final String ORDER_SUBS_FILTERS = "subs_filters";
    private static final String ORDER_SETTINGS = "settings";
    private static final String ORDER_LIBRARY = "library";

    private String chipKey(Object item) {
        return item == NEW_TO_YOU ? "new_to_you" : String.valueOf(((BrowseSection) item).getId());
    }

    private TextView createChip(CharSequence text, boolean selected) {
        TextView chip = new TextView(this);
        chip.setText(text);
        chip.setTextSize(14);
        chip.setGravity(Gravity.CENTER);
        chip.setSingleLine(true);
        chip.setPadding(dp(12), 0, dp(12), 0);
        chip.setBackgroundResource(selected ? R.drawable.mobile_chip_selected_bg : R.drawable.mobile_chip_bg);
        chip.setTextColor(ContextCompat.getColor(this, selected ? R.color.mobile_text_on_light : R.color.mobile_text));
        chip.setSelected(selected);
        return chip;
    }

    /**
     * Chip order: Music takes the place of Kids (Kids moves to Music's place)
     */
    private List<BrowseSection> getChipSections() {
        List<BrowseSection> chips = new ArrayList<>();
        for (BrowseSection section : mSections) {
            if (isChipSection(section)) {
                chips.add(section);
            }
        }

        int kids = -1;
        int music = -1;
        for (int i = 0; i < chips.size(); i++) {
            if (chips.get(i).getId() == MediaGroup.TYPE_KIDS_HOME) kids = i;
            if (chips.get(i).getId() == MediaGroup.TYPE_MUSIC) music = i;
        }
        if (kids != -1 && music != -1 && music > kids) {
            java.util.Collections.swap(chips, kids, music);
        }

        return chips;
    }

    private void openNewToYou(BrowseSection home) {
        mNewToYouSeed = new java.util.Random().nextLong(); // a new order every time
        openSection(home);
        mIsNewToYou = true;
        updateChips();
        rebuildFeed();
    }

    /**
     * Recent (about a month) and not watched yet
     */
    private static boolean isNewToYou(Video video) {
        if (video.percentWatched > 0 || video.isUpcoming) {
            return false;
        }

        if (video.isLive) {
            return true;
        }

        CharSequence second = video.getSecondTitle();
        String text = second != null ? second.toString().toLowerCase() : "";
        return text.contains("giây trước") || text.contains("phút trước") || text.contains("giờ trước") || text.contains("ngày trước")
                || text.contains("tuần trước") || text.contains("1 tháng trước")
                || text.matches(".*\\b(second|seconds|minute|minutes|hour|hours|day|days|week|weeks) ago.*")
                || text.matches(".*\\b1 month ago.*");
    }

    /**
     * Shuffles each page on its own: the videos already shown don't move when the next page comes
     */
    private List<Video> shuffleNewToYou(List<Video> videos) {
        List<Video> result = new ArrayList<>();
        for (Video video : videos) {
            if (isNewToYou(video)) {
                result.add(video);
            }
        }
        java.util.Collections.shuffle(result, new java.util.Random(mNewToYouSeed ^ (videos.isEmpty() ? 0 : String.valueOf(videos.get(0).videoId).hashCode())));
        return result;
    }

    // ------------------------------- Explore menu (drawer) -------------------------------

    private boolean isDrawerOpen() {
        return mDrawer.getVisibility() == View.VISIBLE;
    }

    private void openDrawer() {
        mDrawerItems.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);

        List<BrowseSection> sections = new ArrayList<>(mSections);
        MobileOrder.sort(this, ORDER_DRAWER, sections, section -> String.valueOf(section.getId()));

        for (BrowseSection section : sections) {
            View row = inflater.inflate(R.layout.mobile_item_setting, mDrawerItems, false);
            row.getLayoutParams().height = dp(44); // denser than the settings list, like the YouTube menu
            ImageView icon = row.findViewById(R.id.mobile_row_icon);
            if (getSectionIcon(section) > 0) {
                icon.setImageResource(getSectionIcon(section));
            } else if (!TextUtils.isEmpty(section.getIconUrl())) {
                Glide.with(this).load(section.getIconUrl()).into(icon);
            }
            ((TextView) row.findViewById(R.id.mobile_row_title)).setText(section.getTitle());
            row.setSelected(mCurrentSection != null && mCurrentSection.getId() == section.getId());
            row.setOnClickListener(v -> {
                closeDrawer();
                openSection(section);
            });
            mDrawerItems.addView(row);
            // Long press and drag: a new place in the menu. Long press without moving: the section menu.
            MobileDragReorder.attach(row, String.valueOf(section.getId()), (LinearLayout) mDrawerItems, 0,
                    keys -> MobileOrder.save(this, ORDER_DRAWER, keys), () -> {
                        closeDrawer();
                        mPresenter.onSectionLongPressed(section.getId());
                    });
        }

        mDrawerScrim.setAlpha(0);
        mDrawerScrim.setVisibility(View.VISIBLE);
        mDrawerScrim.animate().alpha(1).setDuration(260).start();
        mDrawer.setVisibility(View.VISIBLE);
        mDrawer.setTranslationX(-dp(304));
        mDrawer.animate().translationX(0).setDuration(260)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(2f)).start(); // slides in smoothly
    }

    private void closeDrawer() {
        mDrawerScrim.animate().alpha(0).setDuration(200).withEndAction(() -> mDrawerScrim.setVisibility(View.GONE)).start();
        mDrawer.animate().translationX(-dp(304)).setDuration(220)
                .setInterpolator(new android.view.animation.AccelerateInterpolator(1.5f)).withEndAction(() -> mDrawer.setVisibility(View.GONE)).start();
    }

    // ------------------------------- Feed -------------------------------

    // ------------------------------- Collapsing header -------------------------------

    private void applyFeedPadding() {
        boolean isShorts = mCurrentTab == TAB_SHORTS;
        int top = isShorts ? 0 : mHeader.getHeight();
        if (mFeed.getPaddingTop() != top || mFeed.getPaddingBottom() != (isShorts ? 0 : dp(8))) {
            mFeed.setPadding(0, top, 0, isShorts ? 0 : dp(8));
        }
    }

    /**
     * Scrolling down hides the header, scrolling up shows it again (like the YouTube app)
     */
    private void moveHeader(int dy) {
        int height = mHeader.getHeight();

        if (height == 0 || mCurrentTab == TAB_SHORTS) {
            return;
        }

        mHeader.animate().cancel();
        float translation = mHeader.getTranslationY() - dy;
        // At the top of the list the header is always shown
        if (!mFeed.canScrollVertically(-1)) {
            translation = 0;
        }
        mHeader.setTranslationY(Math.max(-height, Math.min(0, translation)));
    }

    /**
     * A half hidden header goes fully up or down when the list stops
     */
    private void snapHeader() {
        int height = mHeader.getHeight();
        float translation = mHeader.getTranslationY();

        if (height == 0 || translation == 0 || translation == -height) {
            return;
        }

        boolean show = translation > -height / 2f || !mFeed.canScrollVertically(-1);
        mHeader.animate().translationY(show ? 0 : -height).setDuration(150).start();
    }

    private void showHeader() {
        mHeader.animate().cancel();
        mHeader.setTranslationY(0);
    }

    // ------------------------------- Subscriptions header -------------------------------

    private void updateSubsHeader() {
        updateSubsFilters();

        if (!mIsSubsChannelsLoaded && MobileUi.isSignedIn()) {
            mIsSubsChannelsLoaded = true;
            loadSubsChannels();
        }

        findViewById(R.id.mobile_subs_channels_row).setVisibility(mSubsChannels.getChildCount() > 0 ? View.VISIBLE : View.GONE);
    }

    private void loadSubsChannels() {
        com.liskovsoft.sharedutils.rx.RxHelper.execute(
                com.liskovsoft.youtubeapi.service.YouTubeServiceManager.instance().getContentService().getSubscribedChannelsByLastViewedObserve(),
                group -> runOnUiThread(() -> showSubsChannels(group != null ? VideoGroup.from(group).getVideos() : null)),
                error -> runOnUiThread(() -> mIsSubsChannelsLoaded = false));
    }

    private void showSubsChannels(List<Video> channels) {
        mSubsChannels.removeAllViews();

        if (channels != null) {
            LayoutInflater inflater = LayoutInflater.from(this);
            int count = 0;
            for (Video channel : channels) {
                if (count++ >= 15) {
                    break; // the most watched ones, like the YouTube app
                }
                View item = inflater.inflate(R.layout.mobile_item_channel_avatar, mSubsChannels, false);
                ImageView avatar = item.findViewById(R.id.mobile_channel_item_avatar);
                Glide.with(this).load(channel.getCardImageUrl()).apply(com.bumptech.glide.request.RequestOptions.circleCropTransform()).into(avatar);
                ((TextView) item.findViewById(R.id.mobile_channel_item_name)).setText(channel.getTitle());
                item.findViewById(R.id.mobile_channel_item_dot).setVisibility(channel.hasNewContent ? View.VISIBLE : View.GONE);
                item.setOnClickListener(v -> com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs
.VideoActionPresenter.instance(this).apply(channel));
                mSubsChannels.addView(item);
            }
        }

        findViewById(R.id.mobile_subs_channels_row).setVisibility(mSubsChannels.getChildCount() > 0 ? View.VISIBLE : View.GONE);
    }

    private void updateSubsFilters() {
        mSubsFilters.removeAllViews();
        List<int[]> filters = new ArrayList<>(Arrays.asList(new int[][] {
                {FILTER_ALL, R.string.mobile_all}, {FILTER_TODAY, R.string.mobile_filter_today}, {FILTER_VIDEOS, R.string.mobile_filter_videos},
                {FILTER_SHORTS, R.string.mobile_filter_shorts}, {FILTER_LIVE, R.string.mobile_filter_live},
                {FILTER_CONTINUE, R.string.mobile_filter_continue}, {FILTER_UNWATCHED, R.string.mobile_filter_unwatched}}));
        MobileOrder.sort(this, ORDER_SUBS_FILTERS, filters, filter -> String.valueOf(filter[0]));

        for (int[] filter : filters) {
            TextView chip = createChip(getString(filter[1]), filter[0] == mSubsFilter);
            chip.setOnClickListener(v -> {
                mSubsFilter = filter[0];
                updateSubsFilters();
                rebuildFeed();
                mFeed.scrollToPosition(0);
                showHeader();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(32));
            lp.setMarginStart(dp(8));
            mSubsFilters.addView(chip, lp);
            MobileDragReorder.attach(chip, String.valueOf(filter[0]), mSubsFilters, 0,
                    keys -> MobileOrder.save(this, ORDER_SUBS_FILTERS, keys), null);
        }
    }

    private boolean matchesSubsFilter(Video video, boolean inShortsBlock) {
        if (mCurrentTab != TAB_SUBSCRIPTIONS) {
            return true;
        }

        boolean isShorts = inShortsBlock || video.isShorts;

        switch (mSubsFilter) {
            case FILTER_TODAY:
                return isToday(video);
            case FILTER_VIDEOS:
                return !isShorts && !video.isLive;
            case FILTER_SHORTS:
                return isShorts;
            case FILTER_LIVE:
                return video.isLive || video.isUpcoming;
            case FILTER_CONTINUE:
                return video.percentWatched > 0 && video.percentWatched < 95;
            case FILTER_UNWATCHED:
                return video.percentWatched <= 0;
            default:
                return true;
        }
    }

    private static boolean isToday(Video video) {
        if (video.isLive) {
            return true;
        }

        CharSequence second = video.getSecondTitle();
        String text = second != null ? second.toString().toLowerCase() : "";
        // "3 giờ trước", "20 phút trước", "3 hours ago", "20 minutes ago"...
        return text.contains("giờ trước") || text.contains("phút trước") || text.contains("giây trước")
                || text.matches(".*\\b(hour|hours|minute|minutes|second|seconds) ago.*");
    }

    private void rebuildFeed() {
        List<MobileFeedAdapter.Item> items = new ArrayList<>();

        if (isYouRoot()) {
            buildYouPage(items);
            mAdapter.setItems(items);
            return;
        }

        // All subscriptions: sort, then one row per channel
        if (mCurrentSection != null && mCurrentSection.getId() == MediaGroup.TYPE_CHANNEL_UPLOADS) {
            items.add(MobileFeedAdapter.Item.pill(getChannelSortTitle(), this::showChannelSortDialog));
            for (Block block : mBlocks) {
                for (Video channel : block.videos) {
                    items.add(MobileFeedAdapter.Item.channel(channel));
                }
            }
            mAdapter.setItems(items);
            mHandler.post(this::checkLoadMore);
            return;
        }

        if (!mSettings.isEmpty() && mCurrentSection != null && mCurrentSection.getId() == MediaGroup.TYPE_SETTINGS) {
            addSettingGroups(items);
        } else {
            for (SettingsItem setting : mSettings) {
                items.add(MobileFeedAdapter.Item.setting(setting));
            }
        }

        if (mCurrentTab == TAB_HOME && mSettings.isEmpty() && mCurrentSection != null) {
            // Chip pages: their own mix of videos and rows
            buildChipPage(items);
            items = dedupe(items);
        } else {
            boolean showTitles = mCurrentSection != null && mCurrentSection.getType() == BrowseSection.TYPE_ROW;

            for (Block block : mBlocks) {
                if (block.videos.isEmpty()) {
                    continue;
                }

                if (mCurrentTab == TAB_SHORTS) {
                    for (Video video : block.videos) {
                        items.add(MobileFeedAdapter.Item.shortPage(video));
                    }
                    continue;
                }

                List<Video> videos = block.videos;
                if (mCurrentTab == TAB_SUBSCRIPTIONS && mSubsFilter != FILTER_ALL) {
                    videos = new ArrayList<>();
                    for (Video video : block.videos) {
                        if (matchesSubsFilter(video, block.isShorts)) {
                            videos.add(video);
                        }
                    }
                    if (videos.isEmpty()) {
                        continue;
                    }
                }

                // Shelf titles (not on "New to you": one mixed list)
                if ((showTitles || block.isShorts) && !TextUtils.isEmpty(block.title)) {
                    items.add(MobileFeedAdapter.Item.header(block.title, block));
                }

                if (block.isShorts) {
                    items.add(MobileFeedAdapter.Item.shortsRow(videos, block));
                } else {
                    for (Video video : videos) {
                        items.add(MobileFeedAdapter.Item.video(video));
                    }
                }
            }

            if (mCurrentTab != TAB_SHORTS) {
                items = dedupe(items);
            }
        }

        // A page of only repeated videos adds nothing: ask the next one (a few times at most)
        int videoCount = countVideos(items);
        if (mPageArrived) {
            mPageArrived = false;
            if (videoCount == mLastVideoCount && mLastLoadMoreVideo != null) {
                mEmptyPages++;
            } else {
                mEmptyPages = 0;
            }
        }
        mLastVideoCount = videoCount;

        mAdapter.setItems(items);
        mHandler.post(this::checkLoadMore); // the page could be shorter than the screen
    }

    // ------------------------------- Chip pages: All, New to you, each topic -------------------------------
    //
    // All          the videos of every other chip (music, sports, gaming, news, live, trending...), the new videos of the
    //              subscriptions, a Shorts row, listen again and mixes. Not the recommendations (that's "New to you").
    // New to you   videos of channels you don't follow: the related videos of your subscriptions' new videos and the
    //              recommendations, ranked by views per day and recency.
    // A topic      the section, plus the new videos of your subscriptions on that topic and your history on it
    //              (music: listen again and mixes for you).
    // Every page   videos never shown on the screen come first; pull to refresh changes the order and brings up the videos
    //              left deep in the list.

    private final java.util.Map<String, MobileFeedEngine.Mixer> mMixers = new java.util.HashMap<>();
    private List<Video> mSubs;
    private final java.util.Set<String> mSubChannels = new java.util.HashSet<>();
    private List<Video> mHistory;
    private List<Video> mShorts;
    private List<Video> mListenAgain;
    private boolean mExtrasRequested;
    private int mLastVideoCount;
    private boolean mPageArrived;
    private int mEmptyPages;

    // All
    private final List<Video> mAllVideos = new ArrayList<>();
    private final List<com.liskovsoft.mediaserviceinterfaces.data.MediaGroup> mAllNext = new ArrayList<>();
    private int mAllPending;
    private boolean mAllRequested;

    // New to you
    private final List<Video> mRelated = new ArrayList<>();
    private final java.util.Map<String, Integer> mRelatedChannelHits = new java.util.HashMap<>();
    private int mRelatedFrom;
    private int mRelatedPending;

    private String pageKey() {
        if (mIsNewToYou) {
            return "new";
        }
        return mCurrentSection != null && mCurrentSection.getId() == MediaGroup.TYPE_HOME ? "all" : "s" + (mCurrentSection != null ? mCurrentSection.getId() : -1);
    }

    private MobileFeedEngine.Mixer mixer() {
        String key = pageKey();
        MobileFeedEngine.Mixer mixer = mMixers.get(key);
        if (mixer == null) {
            mixer = new MobileFeedEngine.Mixer();
            mMixers.put(key, mixer);
        }
        return mixer;
    }

    private static String keyOf(Video video) {
        return MobileFeedEngine.keyOf(video);
    }

    private boolean isAllPage() {
        return mCurrentTab == TAB_HOME && !mIsNewToYou && mCurrentSection != null && mCurrentSection.getId() == MediaGroup.TYPE_HOME;
    }

    private void buildChipPage(List<MobileFeedAdapter.Item> items) {
        loadExtras();

        if (mIsNewToYou) {
            buildNewToYouPage(items);
        } else if (isAllPage()) {
            buildAllPage(items);
        } else {
            buildTopicPage(items);
        }
    }

    private void buildAllPage(List<MobileFeedAdapter.Item> items) {
        loadAllSources();

        List<Video> pool = new ArrayList<>(mAllVideos);
        if (mSubs != null) {
            pool.addAll(mSubs);
        }
        List<Video> videos = mixer().arrange(this, pool);

        int musicId = MediaGroup.TYPE_MUSIC;
        List<Video> mixes = makeMixes(musicId);
        addWithRows(items, videos, rows -> {
            rows.put(3, () -> addShortsRow(items));
            rows.put(8, () -> addRow(items, getString(R.string.mobile_listen_again), mListenAgain, "row_listen"));
            rows.put(14, () -> addRow(items, getString(R.string.mobile_mixes_for_you), mixes, "row_mixes"));
            rows.put(22, () -> addRow(items, getString(R.string.mobile_watch_again), mHistory, "row_history"));
        });

        boolean loading = mAllPending > 0 && videos.isEmpty();
        mProgress.setVisibility(loading ? View.VISIBLE : View.GONE);
    }

    private void buildNewToYouPage(List<MobileFeedAdapter.Item> items) {
        loadRelated();

        List<Video> candidates = new ArrayList<>(mRelated);
        for (Block block : mBlocks) {
            if (!block.isShorts) {
                candidates.addAll(block.videos);
            }
        }
        candidates.addAll(mAllVideos); // other chips when already loaded

        List<Video> fresh = new ArrayList<>();
        for (Video video : candidates) {
            if (video.percentWatched > 0 || video.isUpcoming || video.isShorts || isSubscribed(video) || MobileCollections.isCollection(video)) {
                continue;
            }
            fresh.add(video);
        }

        // Ranked: popular for its age, recent, channels related to several of your subscriptions
        java.util.Random random = new java.util.Random(mixer().getSeed());
        java.util.Map<String, Double> scores = new java.util.HashMap<>();
        for (Video video : fresh) {
            double score = MobileFeedEngine.discoveryScore(video, random);
            Integer hits = mRelatedChannelHits.get(channelKey(video));
            if (hits != null) {
                score += Math.log(1 + hits) * 0.6;
            }
            scores.put(keyOf(video), score);
        }
        java.util.Collections.sort(fresh, (a, b) -> Double.compare(scores.get(keyOf(b)), scores.get(keyOf(a))));

        List<Video> videos = mixer().arrangeRanked(this, fresh);
        addWithRows(items, videos, rows -> { });
    }

    private void buildTopicPage(List<MobileFeedAdapter.Item> items) {
        int sectionId = mCurrentSection.getId();
        List<Video> pool = new ArrayList<>();
        List<Video> shorts = new ArrayList<>();
        java.util.Set<String> channels = new java.util.HashSet<>();
        for (Block block : mBlocks) {
            if (block.isShorts) {
                shorts.addAll(block.videos);
            } else {
                for (Video video : block.videos) {
                    pool.add(video);
                    channels.add(channelKey(video));
                }
            }
        }

        // The new videos of your subscriptions on this topic
        if (mSubs != null && MobileFeedEngine.hasTopic(sectionId)) {
            for (Video video : mSubs) {
                if (MobileFeedEngine.matchesSection(sectionId, video) || channels.contains(channelKey(video))) {
                    pool.add(video);
                }
            }
        }

        List<Video> videos = mixer().arrange(this, pool);
        List<Video> history = filterTopic(sectionId, mHistory);
        boolean music = sectionId == MediaGroup.TYPE_MUSIC;
        List<Video> listen = music ? (mListenAgain != null && !mListenAgain.isEmpty() ? mListenAgain : history) : null;
        List<Video> mixes = music ? makeMixes(sectionId) : null;

        addWithRows(items, videos, rows -> {
            rows.put(3, () -> {
                if (!shorts.isEmpty()) {
                    items.add(MobileFeedAdapter.Item.header(getString(R.string.mobile_filter_shorts), "topic_shorts"));
                    items.add(MobileFeedAdapter.Item.shortsRow(shorts, "topic_shorts"));
                }
            });
            if (music) {
                rows.put(5, () -> addRow(items, getString(R.string.mobile_listen_again), listen, "row_listen"));
                rows.put(11, () -> addRow(items, getString(R.string.mobile_mixes_for_you), mixes, "row_mixes"));
            } else {
                rows.put(7, () -> addRow(items, getString(R.string.mobile_watch_again), history, "row_history"));
            }
        });
    }

    private interface RowPlan {
        void plan(java.util.Map<Integer, Runnable> rows);
    }

    /**
     * The videos, with rows placed after the n-th video (or at the end when the page is shorter)
     */
    private void addWithRows(List<MobileFeedAdapter.Item> items, List<Video> videos, RowPlan plan) {
        java.util.TreeMap<Integer, Runnable> rows = new java.util.TreeMap<>();
        plan.plan(rows);
        int count = 0;
        for (Video video : videos) {
            items.add(MobileFeedAdapter.Item.video(video));
            count++;
            Runnable row = rows.remove(count);
            if (row != null) {
                row.run();
            }
        }
        if (videos.size() > 0 && videos.size() < 6) {
            for (Runnable row : rows.values()) {
                row.run();
            }
        }
    }

    private void addRow(List<MobileFeedAdapter.Item> items, String title, List<Video> videos, String key) {
        if (videos == null || videos.size() < 2) {
            return;
        }
        items.add(MobileFeedAdapter.Item.header(title, key));
        items.add(MobileFeedAdapter.Item.videoRow(videos, key));
    }

    private void addShortsRow(List<MobileFeedAdapter.Item> items) {
        if (mShorts != null && mShorts.size() >= 2) {
            items.add(MobileFeedAdapter.Item.header(getString(R.string.mobile_filter_shorts), "all_shorts"));
            items.add(MobileFeedAdapter.Item.shortsRow(mShorts, "all_shorts"));
        }
    }

    private static List<Video> filterTopic(int sectionId, List<Video> videos) {
        List<Video> result = new ArrayList<>();
        if (videos != null) {
            for (Video video : videos) {
                if (MobileFeedEngine.matchesSection(sectionId, video)) {
                    result.add(video);
                }
            }
        }
        return result;
    }

    /**
     * Mixes for you: from the music you listened to, then the music of the page
     */
    private List<Video> makeMixes(int musicId) {
        List<Video> sources = new ArrayList<>();
        if (mListenAgain != null) {
            sources.addAll(mListenAgain);
        }
        sources.addAll(filterTopic(musicId, mHistory));
        for (Block block : mBlocks) {
            if (!block.isShorts && mCurrentSection != null && mCurrentSection.getId() == musicId) {
                sources.addAll(block.videos);
            }
        }
        sources.addAll(filterTopic(musicId, mAllVideos));

        List<Video> mixes = new ArrayList<>();
        java.util.Set<String> authors = new java.util.HashSet<>();
        for (Video video : sources) {
            if (mixes.size() >= 10) {
                break;
            }
            // One mix per artist
            if (video.videoId == null || video.isLive || MobileCollections.isCollection(video) || !authors.add(String.valueOf(video.getAuthor()))) {
                continue;
            }
            Video mix = MobileFeedEngine.mixOf(this, video);
            if (mix != null) {
                mixes.add(mix);
            }
        }
        return mixes;
    }

    private static String channelKey(Video video) {
        return video.channelId != null ? video.channelId : String.valueOf(video.getAuthor());
    }

    private boolean isSubscribed(Video video) {
        return mSubChannels.contains(channelKey(video)) || (video.getAuthor() != null && mSubChannels.contains("a:" + video.getAuthor()));
    }

    /**
     * Subscriptions, history, Shorts, listen again: once per refresh
     */
    private void loadExtras() {
        if (mExtrasRequested) {
            return;
        }
        mExtrasRequested = true;

        com.liskovsoft.mediaserviceinterfaces.ContentService service =
                com.liskovsoft.youtubeapi.service.YouTubeServiceManager.instance().getContentService();

        com.liskovsoft.sharedutils.rx.RxHelper.execute(service.getShortsObserve(),
                group -> runOnUiThread(() -> {
                    mShorts = toVideos(group, 12);
                    rebuildIfChipPage();
                }), error -> { });

        if (!MobileUi.isSignedIn()) {
            return;
        }

        com.liskovsoft.sharedutils.rx.RxHelper.execute(service.getSubscriptionsObserve(),
                group -> runOnUiThread(() -> {
                    mSubs = toVideos(group, 60);
                    for (Video video : mSubs) {
                        mSubChannels.add(channelKey(video));
                        if (video.getAuthor() != null) {
                            mSubChannels.add("a:" + video.getAuthor());
                        }
                    }
                    rebuildIfChipPage();
                }), error -> { });

        com.liskovsoft.sharedutils.rx.RxHelper.execute(service.getSubscribedChannelsObserve(),
                group -> runOnUiThread(() -> {
                    for (Video channel : toAll(group)) {
                        if (channel.channelId != null) {
                            mSubChannels.add(channel.channelId);
                        }
                        if (channel.getTitle() != null) {
                            mSubChannels.add("a:" + channel.getTitle());
                        }
                    }
                    rebuildIfChipPage();
                }), error -> { });

        com.liskovsoft.sharedutils.rx.RxHelper.execute(service.getHistoryObserve(),
                group -> runOnUiThread(() -> {
                    mHistory = toVideos(group, 40);
                    if (mListenAgain == null || mListenAgain.isEmpty()) {
                        List<Video> music = filterTopic(MediaGroup.TYPE_MUSIC, mHistory);
                        if (music.size() >= 2) {
                            mListenAgain = music;
                        }
                    }
                    rebuildIfChipPage();
                }), error -> { });

        // The music section of the account can have its own "listen again" shelf
        com.liskovsoft.sharedutils.rx.RxHelper.execute(service.getMusicObserve(),
                groups -> runOnUiThread(() -> {
                    if (groups != null) {
                        for (com.liskovsoft.mediaserviceinterfaces.data.MediaGroup group : groups) {
                            String title = group != null && group.getTitle() != null ? group.getTitle().toLowerCase() : "";
                            if (title.contains("nghe lại") || title.contains("listen again")) {
                                List<Video> listen = toVideos(group, 20);
                                if (listen.size() >= 2) {
                                    mListenAgain = listen;
                                    rebuildIfChipPage();
                                }
                                break;
                            }
                        }
                    }
                }), error -> { });
    }

    /**
     * All: the sections of the other chips (not Home), first pages; more pages when scrolling
     */
    private void loadAllSources() {
        if (mAllRequested) {
            return;
        }
        mAllRequested = true;

        com.liskovsoft.mediaserviceinterfaces.ContentService service =
                com.liskovsoft.youtubeapi.service.YouTubeServiceManager.instance().getContentService();

        for (BrowseSection section : getChipSections()) {
            io.reactivex.Observable<List<com.liskovsoft.mediaserviceinterfaces.data.MediaGroup>> rows = null;
            io.reactivex.Observable<com.liskovsoft.mediaserviceinterfaces.data.MediaGroup> grid = null;
            switch (section.getId()) {
                case MediaGroup.TYPE_MUSIC: rows = service.getMusicObserve(); break;
                case MediaGroup.TYPE_GAMING: rows = service.getGamingObserve(); break;
                case MediaGroup.TYPE_NEWS: rows = service.getNewsObserve(); break;
                case MediaGroup.TYPE_SPORTS: rows = service.getSportsObserve(); break;
                case MediaGroup.TYPE_LIVE: rows = service.getLiveObserve(); break;
                case MediaGroup.TYPE_TRENDING: rows = service.getTrendingObserve(); break;
                default: break;
            }
            if (rows != null) {
                final int sectionId = section.getId();
                mAllPending++;
                com.liskovsoft.sharedutils.rx.RxHelper.execute(rows,
                        groups -> runOnUiThread(() -> {
                            if (groups != null) {
                                for (com.liskovsoft.mediaserviceinterfaces.data.MediaGroup group : groups) {
                                    addAllGroup(group, sectionId);
                                }
                            }
                        }),
                        error -> runOnUiThread(this::allSourceDone),
                        () -> runOnUiThread(this::allSourceDone));
            }
        }

        if (mAllPending == 0) {
            // No other chips (e.g. turned off): the recommendations then
            for (Block block : mBlocks) {
                if (!block.isShorts) {
                    mAllVideos.addAll(block.videos);
                }
            }
        }
    }

    private void allSourceDone() {
        mAllPending = Math.max(0, mAllPending - 1);
        rebuildIfChipPage();
    }

    private final java.util.Map<com.liskovsoft.mediaserviceinterfaces.data.MediaGroup, Integer> mAllNextSection = new java.util.HashMap<>();

    /**
     * Each topic gives a few videos per page (live: fewer, the live section is long), so "All" stays a mix of topics
     */
    private void addAllGroup(com.liskovsoft.mediaserviceinterfaces.data.MediaGroup group, int sectionId) {
        if (group == null) {
            return;
        }
        int max = sectionId == MediaGroup.TYPE_LIVE ? 4 : 12;
        VideoGroup videoGroup = VideoGroup.from(group);
        if (videoGroup.isShorts()) {
            if (mShorts == null || mShorts.isEmpty()) {
                mShorts = toVideos(group, 12);
            }
            return;
        }
        int added = 0;
        for (Video video : toVideos(group, 100)) {
            // Streams to come can't be watched yet: not on "All"
            if (added < max && !video.isShorts && !video.isUpcoming) {
                mAllVideos.add(video);
                added++;
            }
        }
        if (group.getNextPageKey() != null) {
            mAllNext.add(group);
            mAllNextSection.put(group, sectionId);
        }
    }

    /**
     * All: the next pages of a few sources (round robin, so the page keeps mixing topics)
     */
    private void loadMoreAll() {
        if (mAllPending > 0 || mAllNext.isEmpty()) {
            return;
        }

        com.liskovsoft.mediaserviceinterfaces.ContentService service =
                com.liskovsoft.youtubeapi.service.YouTubeServiceManager.instance().getContentService();
        int count = Math.min(3, mAllNext.size());
        for (int i = 0; i < count; i++) {
            com.liskovsoft.mediaserviceinterfaces.data.MediaGroup group = mAllNext.remove(0);
            Integer source = mAllNextSection.remove(group);
            int sectionId = source != null ? source : -1;
            mAllPending++;
            com.liskovsoft.sharedutils.rx.RxHelper.execute(service.continueGroupObserve(group),
                    next -> runOnUiThread(() -> addAllGroup(next, sectionId)),
                    error -> runOnUiThread(this::allSourceDone),
                    () -> runOnUiThread(this::allSourceDone));
        }
    }

    /**
     * New to you: the related videos of a few new videos of your subscriptions (other channels than yours)
     */
    private void loadRelated() {
        if (mRelatedPending > 0 || mSubs == null || mRelatedFrom >= mSubs.size() || mRelatedFrom >= 30) {
            return;
        }

        com.liskovsoft.mediaserviceinterfaces.MediaItemService service =
                com.liskovsoft.youtubeapi.service.YouTubeServiceManager.instance().getMediaItemService();
        int end = Math.min(mSubs.size(), mRelatedFrom + 5);
        for (int i = mRelatedFrom; i < end; i++) {
            Video source = mSubs.get(i);
            if (source.videoId == null) {
                continue;
            }
            mRelatedPending++;
            com.liskovsoft.sharedutils.rx.RxHelper.execute(service.getMetadataObserve(source.videoId),
                    metadata -> runOnUiThread(() -> {
                        if (metadata != null && metadata.getSuggestions() != null) {
                            java.util.Set<String> counted = new java.util.HashSet<>();
                            for (com.liskovsoft.mediaserviceinterfaces.data.MediaGroup group : metadata.getSuggestions()) {
                                for (Video video : toVideos(group, 30)) {
                                    if (video.videoId == null || isSubscribed(video)) {
                                        continue;
                                    }
                                    mRelated.add(video);
                                    String channel = channelKey(video);
                                    if (counted.add(channel)) {
                                        Integer hits = mRelatedChannelHits.get(channel);
                                        mRelatedChannelHits.put(channel, hits == null ? 1 : hits + 1);
                                    }
                                }
                            }
                        }
                    }),
                    error -> runOnUiThread(this::relatedDone),
                    () -> runOnUiThread(this::relatedDone));
        }
        mRelatedFrom = end;
    }

    private void relatedDone() {
        mRelatedPending = Math.max(0, mRelatedPending - 1);
        if (mRelatedPending == 0) {
            rebuildIfChipPage();
        }
    }

    /**
     * Several sources arrive at about the same time (subscriptions, history, Shorts, topics...): one rebuild for them
     * instead of one each, so the list doesn't stutter while scrolling
     */
    private void rebuildIfChipPage() {
        mHandler.removeCallbacks(mChipRebuild);
        mHandler.postDelayed(mChipRebuild, 120);
    }

    private final Runnable mChipRebuild = () -> {
        if (mCurrentTab == TAB_HOME && mSettings.isEmpty()) {
            rebuildFeed();
        }
    };

    private static List<Video> toVideos(com.liskovsoft.mediaserviceinterfaces.data.MediaGroup group, int max) {
        List<Video> result = new ArrayList<>();
        for (Video video : toAll(group)) {
            if (result.size() >= max) {
                break;
            }
            if (!video.isChannel()) {
                result.add(video);
            }
        }
        return result;
    }

    private static List<Video> toAll(com.liskovsoft.mediaserviceinterfaces.data.MediaGroup group) {
        if (group == null) {
            return new ArrayList<>();
        }
        VideoGroup videoGroup = VideoGroup.from(group);
        return videoGroup.getVideos() != null ? new ArrayList<>(videoGroup.getVideos()) : new ArrayList<>();
    }

    /**
     * Pull to refresh on a chip page: new data, a new order, the videos never reached come first
     */
    private void resetChipPages(boolean keepCarry) {
        MobileFeedEngine.Mixer mixer = mMixers.get(pageKey());
        if (mixer != null) {
            if (keepCarry) {
                mixer.reshuffle(this);
            } else {
                mixer.clear();
            }
        }
        mSubs = null;
        mHistory = null;
        mShorts = null;
        mListenAgain = null;
        mExtrasRequested = false;
        mAllVideos.clear();
        mAllNext.clear();
        mAllNextSection.clear();
        mAllPending = 0;
        mAllRequested = false;
        mRelated.clear();
        mRelatedChannelHits.clear();
        mRelatedFrom = 0;
        mRelatedPending = 0;
        mEmptyPages = 0;
        mLastVideoCount = 0;
    }

    /**
     * The same video can come in several shelves and pages of the TV home: show it once
     */
    private static List<MobileFeedAdapter.Item> dedupe(List<MobileFeedAdapter.Item> items) {
        java.util.Set<String> seen = new java.util.HashSet<>();
        List<MobileFeedAdapter.Item> result = new ArrayList<>(items.size());

        for (MobileFeedAdapter.Item item : items) {
            if (item.type == MobileFeedAdapter.TYPE_VIDEO) {
                String key = keyOf(item.video);
                if (key != null && !seen.add(key)) {
                    continue;
                }
            }
            result.add(item);
        }

        // Headers left without videos (their shelf was all repeats)
        List<MobileFeedAdapter.Item> clean = new ArrayList<>(result.size());
        for (int i = 0; i < result.size(); i++) {
            MobileFeedAdapter.Item item = result.get(i);
            boolean header = item.type == MobileFeedAdapter.TYPE_HEADER;
            boolean nextIsHeaderOrEnd = i + 1 >= result.size() || result.get(i + 1).type == MobileFeedAdapter.TYPE_HEADER;
            if (header && nextIsHeaderOrEnd) {
                continue;
            }
            clean.add(item);
        }

        return clean;
    }

    private static int countVideos(List<MobileFeedAdapter.Item> items) {
        int count = 0;
        for (MobileFeedAdapter.Item item : items) {
            if (item.type == MobileFeedAdapter.TYPE_VIDEO) {
                count++;
            }
        }
        return count;
    }

    private int getSpanCount() {
        // The feed width follows rotation and split screen (the activity configuration doesn't, see MotherActivity)
        int width = mFeed != null && mFeed.getWidth() > 0 ? mFeed.getWidth() : Resources.getSystem().getDisplayMetrics().widthPixels;
        return Math.max(1, Math.min(4, width / dp(340)));
    }

    private void updateSpanCount() {
        int spanCount = getSpanCount();

        if (mLayoutManager != null && mLayoutManager.getSpanCount() != spanCount) {
            mLayoutManager.setSpanCount(spanCount);
            mFeed.post(() -> mAdapter.notifyDataSetChanged()); // card sizes depend on the width
        }
    }

    /**
     * Lucide icons for the known sections, the TV icon for the others (e.g. pinned channels)
     */
    private static int getSectionIcon(BrowseSection section) {
        switch (section.getId()) {
            case MediaGroup.TYPE_HOME: return R.drawable.mobile_ic_home;
            case MediaGroup.TYPE_SHORTS: return R.drawable.mobile_ic_shorts;
            case MediaGroup.TYPE_SUBSCRIPTIONS: return R.drawable.mobile_ic_subscriptions;
            case MediaGroup.TYPE_HISTORY: return R.drawable.mobile_ic_history;
            case MediaGroup.TYPE_SETTINGS: return R.drawable.mobile_ic_settings;
            case MediaGroup.TYPE_NOTIFICATIONS: return R.drawable.mobile_ic_bell;
            case MediaGroup.TYPE_CHANNEL_UPLOADS: return R.drawable.mobile_ic_sec_channels;
            case MediaGroup.TYPE_USER_PLAYLISTS: return R.drawable.mobile_ic_sec_playlists;
            case MediaGroup.TYPE_MY_VIDEOS: return R.drawable.mobile_ic_sec_my_videos;
            case MediaGroup.TYPE_KIDS_HOME: return R.drawable.mobile_ic_sec_kids;
            case MediaGroup.TYPE_MUSIC: return R.drawable.mobile_ic_sec_music;
            case MediaGroup.TYPE_GAMING: return R.drawable.mobile_ic_sec_gaming;
            case MediaGroup.TYPE_NEWS: return R.drawable.mobile_ic_sec_news;
            case MediaGroup.TYPE_LIVE: return R.drawable.mobile_ic_sec_live;
            case MediaGroup.TYPE_SPORTS: return R.drawable.mobile_ic_sec_sports;
            case MediaGroup.TYPE_TRENDING: return R.drawable.mobile_ic_sec_trending;
            case MediaGroup.TYPE_PLAYBACK_QUEUE: return R.drawable.mobile_ic_sec_queue;
            case MediaGroup.TYPE_BLOCKED_CHANNELS: return R.drawable.mobile_ic_sec_blocked;
            default: return section.getResId();
        }
    }

    /**
     * The You page like the YouTube app: account, watched videos (a row), library chips, playlists
     */
    private void buildYouPage(List<MobileFeedAdapter.Item> items) {
        items.add(MobileFeedAdapter.Item.youHeader());

        List<Video> history = new ArrayList<>();
        for (Block block : mBlocks) {
            for (Video video : block.videos) {
                if (history.size() < 20) {
                    history.add(video);
                }
            }
        }
        if (!history.isEmpty()) {
            items.add(MobileFeedAdapter.Item.headerLink(getString(R.string.mobile_watched_videos), mHistoryHeaderOwner, this::openHistoryPage));
            items.add(MobileFeedAdapter.Item.videoRow(history, mHistoryHeaderOwner));
        }

        items.add(MobileFeedAdapter.Item.header(getString(R.string.mobile_library), mLibraryHeaderOwner));
        items.add(MobileFeedAdapter.Item.chips(mLibraryHeaderOwner, String.valueOf(getYouChip())));

        // The chosen library chip: its list right here (like the YouTube app)
        if (MobileUi.isSignedIn()) {
            int chip = getYouChip();
            List<Video> content = chip == YOU_CHIP_RECENT ? getHistoryVideos() : mYouContent.get(chip);
            if (content == null) {
                loadYouContent(chip);
            } else {
                for (Video video : content) {
                    items.add(chip == MediaGroup.TYPE_CHANNEL_UPLOADS ? MobileFeedAdapter.Item.channel(video) : MobileFeedAdapter.Item.compact(video));
                }
            }
        }
    }

    /**
     * Library chips of the You page (playlists, channels, your videos...): tap to open, long press and drag to move
     */
    @Override
    public void bindChips(LinearLayout chips) {
        chips.removeAllViews();

        List<BrowseSection> library = new ArrayList<>();
        for (BrowseSection section : mSections) {
            boolean isLibrary = getTab(section) == TAB_YOU || section.getId() == MediaGroup.TYPE_CHANNEL_UPLOADS;
            if (isLibrary && section.getId() != MediaGroup.TYPE_HISTORY && section.getId() != MediaGroup.TYPE_SETTINGS) {
                library.add(section);
            }
        }
        MobileOrder.sort(this, ORDER_LIBRARY, library, section -> "section_" + section.getId());

        int selectedChip = getYouChip();

        // "Recent": your last watched videos, first like the YouTube app
        TextView recent = createChip(getString(R.string.mobile_recent), selectedChip == YOU_CHIP_RECENT);
        recent.setOnClickListener(v -> {
            mYouChip = YOU_CHIP_RECENT;
            rebuildFeed();
        });
        LinearLayout.LayoutParams recentLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(32));
        recentLp.setMarginStart(dp(8));
        chips.addView(recent, recentLp);

        for (BrowseSection section : library) {
            boolean isInline = isInlineYouChip(section.getId());
            TextView chip = createChip(section.getId() == MediaGroup.TYPE_CHANNEL_UPLOADS ?
                    getString(R.string.mobile_all_subscriptions) : section.getTitle(), isInline && section.getId() == selectedChip);
            chip.setOnClickListener(v -> {
                if (isInline) {
                    // Shows its list below, without leaving the page
                    mYouChip = section.getId();
                    rebuildFeed();
                } else {
                    openSection(section);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(32));
            lp.setMarginStart(dp(8));
            chips.addView(chip, lp);
            MobileDragReorder.attach(chip, "section_" + section.getId(), chips, 1, keys -> MobileOrder.save(this, ORDER_LIBRARY, keys), null);
        }
    }

    private static final int YOU_CHIP_RECENT = -100;

    private List<Video> getHistoryVideos() {
        List<Video> videos = new ArrayList<>();
        for (Block block : mBlocks) {
            videos.addAll(block.videos);
        }
        return videos;
    }

    private static boolean isInlineYouChip(int sectionId) {
        return sectionId == MediaGroup.TYPE_USER_PLAYLISTS || sectionId == MediaGroup.TYPE_CHANNEL_UPLOADS || sectionId == MediaGroup.TYPE_MY_VIDEOS;
    }

    /**
     * The chosen library chip of the You page (playlists by default, like the YouTube app)
     */
    private int getYouChip() {
        if (mYouChip == YOU_CHIP_RECENT) {
            return mYouChip;
        }
        if (mYouChip == 0 || findSection(mYouChip) == null) {
            mYouChip = findSection(MediaGroup.TYPE_USER_PLAYLISTS) != null ? MediaGroup.TYPE_USER_PLAYLISTS : MediaGroup.TYPE_CHANNEL_UPLOADS;
        }
        return mYouChip;
    }

    private void loadYouContent(int sectionId) {
        if (mYouContentLoading.contains(sectionId)) {
            return;
        }

        com.liskovsoft.mediaserviceinterfaces.ContentService service =
                com.liskovsoft.youtubeapi.service.YouTubeServiceManager.instance().getContentService();
        io.reactivex.Observable<com.liskovsoft.mediaserviceinterfaces.data.MediaGroup> observable;
        switch (sectionId) {
            case MediaGroup.TYPE_USER_PLAYLISTS:
                observable = service.getPlaylistsObserve();
                break;
            case MediaGroup.TYPE_CHANNEL_UPLOADS:
                observable = service.getSubscribedChannelsByLastViewedObserve();
                break;
            case MediaGroup.TYPE_MY_VIDEOS:
                observable = service.getMyVideosObserve();
                break;
            default:
                return;
        }

        mYouContentLoading.add(sectionId);
        com.liskovsoft.sharedutils.rx.RxHelper.execute(observable,
                group -> runOnUiThread(() -> {
                    List<Video> videos = group != null ? VideoGroup.from(group).getVideos() : null;
                    mYouContent.put(sectionId, videos != null ? new ArrayList<>(videos) : new ArrayList<>());
                    mYouContentLoading.remove((Integer) sectionId);
                    if (isYouRoot()) {
                        rebuildFeed();
                    }
                }),
                error -> runOnUiThread(() -> {
                    mYouContent.put(sectionId, new ArrayList<>());
                    mYouContentLoading.remove((Integer) sectionId);
                }));
    }

    private String getChannelSortTitle() {
        switch (getMainUIData().getChannelCategorySorting()) {
            case com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData.CHANNEL_SORTING_NAME:
            case com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData.CHANNEL_SORTING_NAME2:
                return getString(R.string.mobile_sort_az);
            case com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData.CHANNEL_SORTING_NEW_CONTENT:
                return getString(R.string.mobile_sort_new_activity);
            default:
                return getString(R.string.mobile_sort_relevant);
        }
    }

    private void showChannelSortDialog() {
        int[][] options = {
                {com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData.CHANNEL_SORTING_LAST_VIEWED, R.string.mobile_sort_relevant},
                {com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData.CHANNEL_SORTING_NEW_CONTENT, R.string.mobile_sort_new_activity},
                {com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData.CHANNEL_SORTING_NAME, R.string.mobile_sort_az}};
        String[] titles = new String[options.length];
        int checked = 0;
        String current = getChannelSortTitle();
        for (int i = 0; i < options.length; i++) {
            titles[i] = getString(options[i][1]);
            if (titles[i].equals(current)) {
                checked = i;
            }
        }

        new android.app.AlertDialog.Builder(this, com.liskovsoft.smartyoutubetv2.common.utils.MobileThemeHelper.isLight(this) ?
                android.R.style.Theme_DeviceDefault_Light_Dialog_Alert : android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setSingleChoiceItems(titles, checked, (dialog, which) -> {
                    dialog.dismiss();
                    getMainUIData().setChannelCategorySorting(options[which][0]);
                    mPresenter.updateChannelSorting();
                    BrowseSection section = findSection(MediaGroup.TYPE_CHANNEL_UPLOADS);
                    if (section != null) {
                        openSection(section); // reload in the new order
                    }
                })
                .show();
    }

    @Override
    public void onChannelBellClicked(Video channel) {
        if (channel.notificationStates == null || channel.notificationStates.isEmpty()) {
            com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.menu.VideoMenuPresenter.instance(this).showMenu(channel);
            return;
        }

        com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter dialog =
                com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter.instance(this);
        List<com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionItem> options = new ArrayList<>();
        for (com.liskovsoft.mediaserviceinterfaces.data.NotificationState state : channel.notificationStates) {
            options.add(com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem.from(state.getTitle(), option -> {
                if (option.isSelected()) {
                    com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.instance().setNotificationState(state,
                            error -> com.liskovsoft.sharedutils.helpers.MessageHelpers.showMessage(this, error.getLocalizedMessage()));
                }
            }, state.isSelected()));
        }
        dialog.appendRadioCategory(getString(R.string.mobile_notifications), options);
        dialog.showDialog(channel.getTitle());
    }

    /**
     * Your channel (from your videos), or your videos when it isn't known
     */
    @Override
    public void onViewChannelClicked() {
        com.liskovsoft.sharedutils.rx.RxHelper.execute(
                com.liskovsoft.youtubeapi.service.YouTubeServiceManager.instance().getContentService().getMyVideosObserve(),
                group -> runOnUiThread(() -> {
                    List<Video> videos = group != null ? VideoGroup.from(group).getVideos() : null;
                    String channelId = videos != null && !videos.isEmpty() ? videos.get(0).channelId : null;
                    if (channelId != null) {
                        com.liskovsoft.smartyoutubetv2.common.app.presenters.ChannelPresenter.instance(this).openChannel(channelId);
                    } else {
                        openSectionById(MediaGroup.TYPE_MY_VIDEOS);
                    }
                }),
                error -> runOnUiThread(() -> openSectionById(MediaGroup.TYPE_MY_VIDEOS)));
    }

    private boolean isYouRoot() {
        return mCurrentTab == TAB_YOU && (mCurrentSection == null || mCurrentSection.getId() == MediaGroup.TYPE_HISTORY && !mIsHistoryPage);
    }

    /**
     * A page inside a tab (back arrow, page title): settings, playlists, the full history, all subscriptions...
     */
    private boolean isSubpage() {
        if (mCurrentSection == null) {
            return false;
        }

        switch (mCurrentTab) {
            case TAB_YOU:
                return !isYouRoot();
            case TAB_SUBSCRIPTIONS:
                return mCurrentSection.getId() != MediaGroup.TYPE_SUBSCRIPTIONS;
            default:
                return false;
        }
    }

    private String getSubpageTitle() {
        if (mCurrentSection.getId() == MediaGroup.TYPE_CHANNEL_UPLOADS) {
            return getString(R.string.mobile_all_subscriptions);
        }
        if (mIsHistoryPage) {
            return getString(R.string.mobile_watched_videos);
        }
        return mCurrentSection.getTitle();
    }

    private void openHistoryPage() {
        openSectionById(MediaGroup.TYPE_HISTORY);
        mIsHistoryPage = true;
        updateTabs();
        rebuildFeed();
    }

    private boolean hasVideos() {
        for (Block block : mBlocks) {
            if (!block.videos.isEmpty()) {
                return true;
            }
        }

        return false;
    }

    // Settings like the YouTube app: groups in this order (resource names of the row icons), the rest goes to "other"
    private static final String[][] SETTING_GROUPS = {
            {"account", "settings_app", "settings_account", "settings_theme", "settings_language"},
            {"preferences", "settings_main_ui", "settings_player", "settings_afr", "settings_subtitles", "settings_cast"},
            {"other", "settings_search", "settings_block", "settings_dearrow", "settings_backup", "settings_update"},
            {"help", "settings_version", "settings_source", "settings_donate"}};
    private final java.util.Map<String, SettingsItem> mRenamedSettings = new java.util.HashMap<>();

    private void addSettingGroups(List<MobileFeedAdapter.Item> items) {
        java.util.Map<String, List<SettingsItem>> groups = new java.util.LinkedHashMap<>();
        for (String[] group : SETTING_GROUPS) {
            groups.put(group[0], new ArrayList<>());
        }

        for (SettingsItem setting : mSettings) {
            String key = settingKey(setting);
            String groupName = "other";
            for (String[] group : SETTING_GROUPS) {
                if (Arrays.asList(group).subList(1, group.length).contains(key)) {
                    groupName = group[0];
                }
            }
            groups.get(groupName).add(renameSetting(setting, key));
        }

        boolean isFirst = true;
        for (String[] group : SETTING_GROUPS) {
            List<SettingsItem> rows = groups.get(group[0]);
            if (rows.isEmpty()) {
                continue;
            }
            // Default order of the group, then the order the user gave by dragging
            List<String> defaults = Arrays.asList(group).subList(1, group.length);
            java.util.Collections.sort(rows, (a, b) -> Integer.compare(rank(defaults, settingKey(a)), rank(defaults, settingKey(b))));
            MobileOrder.sort(this, ORDER_SETTINGS + "_" + group[0], rows, this::settingKey);

            items.add(MobileFeedAdapter.Item.section(getString(getGroupTitle(group[0])), group[0], isFirst));
            isFirst = false;
            for (SettingsItem row : rows) {
                items.add(MobileFeedAdapter.Item.setting(row));
            }
        }
    }

    private static int rank(List<String> order, String key) {
        int index = order.indexOf(key);
        return index >= 0 ? index : order.size();
    }

    private static int getGroupTitle(String group) {
        switch (group) {
            case "account":
                return R.string.mobile_group_account;
            case "preferences":
                return R.string.mobile_group_preferences;
            case "help":
                return R.string.mobile_group_help;
            default:
                return R.string.mobile_group_other;
        }
    }

    /**
     * Phone names of some rows ("Accounts" -> "Switch or manage accounts", "Language/Country" -> "Language")
     */
    private SettingsItem renameSetting(SettingsItem setting, String key) {
        int titleResId = "settings_account".equals(key) ? R.string.mobile_manage_accounts :
                "settings_language".equals(key) ? R.string.mobile_language : 0;

        if (titleResId == 0) {
            return setting;
        }

        SettingsItem renamed = mRenamedSettings.get(key);
        if (renamed == null || renamed.onClick != setting.onClick) {
            renamed = new SettingsItem(getString(titleResId), setting.onClick, setting.imageResId);
            mRenamedSettings.put(key, renamed);
        }
        return renamed;
    }

    /**
     * Stable key of a settings row (the language can change the titles): the section of a library row, the icon of a setting
     */
    private String settingKey(SettingsItem item) {
        for (java.util.Map.Entry<Integer, SettingsItem> entry : mLibraryItems.entrySet()) {
            if (entry.getValue() == item) {
                return "section_" + entry.getKey();
            }
        }

        if (item.imageResId > 0) {
            try {
                return getResources().getResourceEntryName(item.imageResId);
            } catch (android.content.res.Resources.NotFoundException e) {
                // Use the title
            }
        }

        return String.valueOf(item.title);
    }

    /**
     * Settings and library rows: long press and drag to give them a new place
     */
    private void initRowDrag() {
        new androidx.recyclerview.widget.ItemTouchHelper(new androidx.recyclerview.widget.ItemTouchHelper.Callback() {
            private boolean mIsMoved;

            @Override
            public int getMovementFlags(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder holder) {
                boolean canDrag = holder.getItemViewType() == MobileFeedAdapter.TYPE_SETTING && getRowOrderName() != null;
                return makeMovementFlags(canDrag ? androidx.recyclerview.widget.ItemTouchHelper.UP | androidx.recyclerview.widget.ItemTouchHelper.DOWN : 0, 0);
            }

            @Override
            public boolean onMove(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder from, @NonNull RecyclerView.ViewHolder to) {
                if (to.getItemViewType() != MobileFeedAdapter.TYPE_SETTING
                        || findGroup(from.getAdapterPosition()) != findGroup(to.getAdapterPosition())) {
                    return false; // only among the rows of the same group
                }
                mAdapter.moveItem(from.getAdapterPosition(), to.getAdapterPosition());
                mIsMoved = true;
                return true;
            }

            @Override
            public void onSelectedChanged(RecyclerView.ViewHolder holder, int actionState) {
                super.onSelectedChanged(holder, actionState);
                if (actionState == androidx.recyclerview.widget.ItemTouchHelper.ACTION_STATE_DRAG && holder != null) {
                    holder.itemView.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                    holder.itemView.setAlpha(0.85f);
                }
            }

            @Override
            public void clearView(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder holder) {
                super.clearView(recyclerView, holder);
                holder.itemView.setAlpha(1);
                String orderName = getRowOrderName();
                if (mIsMoved && orderName != null) {
                    mIsMoved = false;
                    // Every group keeps its own order
                    java.util.Map<Object, List<String>> keys = new java.util.LinkedHashMap<>();
                    Object group = null;
                    for (MobileFeedAdapter.Item item : mAdapter.getItems()) {
                        if (item.getTag() != null) {
                            group = item.getTag();
                        } else if (item.getSetting() != null) {
                            if (!keys.containsKey(group)) {
                                keys.put(group, new ArrayList<>());
                            }
                            keys.get(group).add(settingKey(item.getSetting()));
                        }
                    }
                    for (java.util.Map.Entry<Object, List<String>> entry : keys.entrySet()) {
                        MobileOrder.save(MobileBrowseActivity.this, entry.getKey() != null ? orderName + "_" + entry.getKey() : orderName, entry.getValue());
                    }
                }
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder holder, int direction) {
                // No swipe
            }
        }).attachToRecyclerView(mFeed);
    }

    /**
     * The group (section title) above a row of the list
     */
    private Object findGroup(int position) {
        List<MobileFeedAdapter.Item> items = mAdapter.getItems();
        for (int i = Math.min(position, items.size() - 1); i >= 0; i--) {
            if (items.get(i).getTag() != null) {
                return items.get(i).getTag();
            }
        }
        return null;
    }

    private String getRowOrderName() {
        if (mCurrentSection != null && mCurrentSection.getId() == MediaGroup.TYPE_SETTINGS) {
            return ORDER_SETTINGS;
        }
        return null;
    }

    private SettingsItem getLibraryItem(BrowseSection section) {
        SettingsItem item = mLibraryItems.get(section.getId());

        if (item == null || !TextUtils.equals(item.title, section.getTitle())) {
            item = new SettingsItem(section.getTitle(), () -> openSection(section), getSectionIcon(section));
            mLibraryItems.put(section.getId(), item);
        }

        return item;
    }

    private void checkLoadMore() {
        int count = mAdapter.getItemCount();

        if (count == 0 || mCurrentSection == null || !mSettings.isEmpty() || isYouRoot()) {
            return; // the You page shows a few watched videos only
        }

        if (mLayoutManager.findLastVisibleItemPosition() < count - LOAD_MORE_THRESHOLD) {
            return;
        }

        Video last = null;
        // The last video of the section's own shelves (the home extras aren't part of its pages)
        for (int i = mBlocks.size() - 1; i >= 0 && last == null; i--) {
            List<Video> videos = mBlocks.get(i).videos;
            if (!mBlocks.get(i).isShorts && !videos.isEmpty()) {
                last = videos.get(videos.size() - 1);
            }
        }
        for (int i = count - 1; i >= 0 && last == null; i--) {
            last = mAdapter.getItems().get(i).getLastVideo();
        }

        if (mEmptyPages > 3) {
            return; // the section keeps sending the same videos
        }

        if (isAllPage()) {
            loadMoreAll();
            return;
        }

        if (mIsNewToYou && mCurrentTab == TAB_HOME) {
            loadRelated();
        }

        if (last != null && last != mLastLoadMoreVideo && !mPresenter.hasPendingActions()) {
            mLastLoadMoreVideo = last;
            mPresenter.onScrollEnd(last);
        }
    }

    private Block findBlock(int id) {
        for (Block block : mBlocks) {
            if (block.id == id) {
                return block;
            }
        }

        return null;
    }

    private void applyGroup(VideoGroup group) {
        int action = group.getAction();

        if (action == VideoGroup.ACTION_REPLACE) {
            if (group.getPosition() == -1) {
                mBlocks.clear();
                mLastLoadMoreVideo = null;
            } else {
                Block block = findBlock(group.getId());
                if (block != null) {
                    mBlocks.remove(block);
                }
            }
        } else if (action == VideoGroup.ACTION_REMOVE) {
            for (Block block : mBlocks) {
                block.videos.removeAll(group.getVideos());
            }
            return;
        } else if (action == VideoGroup.ACTION_REMOVE_AUTHOR) {
            if (!group.isEmpty()) {
                String author = group.getVideos().get(0).getAuthor();
                for (Block block : mBlocks) {
                    List<Video> toRemove = new ArrayList<>();
                    for (Video video : block.videos) {
                        if (TextUtils.equals(author, video.getAuthor())) {
                            toRemove.add(video);
                        }
                    }
                    block.videos.removeAll(toRemove);
                }
            }
            return;
        } else if (action == VideoGroup.ACTION_SYNC) {
            for (Video video : group.getVideos()) {
                for (Block block : mBlocks) {
                    for (Video origin : block.videos) {
                        if (origin.equals(video)) {
                            origin.sync(video);
                        }
                    }
                }
            }
            return;
        }

        if (group.isEmpty()) {
            return;
        }

        Block block = findBlock(group.getId());

        if (block == null) {
            block = new Block(group);
            int position = group.getPosition();
            if (position >= 0 && position <= mBlocks.size()) {
                mBlocks.add(position, block);
            } else {
                mBlocks.add(block);
            }
        }

        List<Video> videos = new ArrayList<>(group.getVideos());

        if (action == VideoGroup.ACTION_PREPEND) {
            block.videos.addAll(0, videos);
        } else {
            block.videos.addAll(videos);
        }
    }

    private boolean belongsToCurrentSection(VideoGroup group) {
        BrowseSection section = group.getSection();
        // A late answer from the previous section
        return section == null || mCurrentSection == null || section.getId() == mCurrentSection.getId();
    }

    // ------------------------------- BrowseView -------------------------------

    @Override
    public void addSection(int index, BrowseSection section) {
        if (section == null) {
            return;
        }

        int existing = indexOf(section.getId());

        if (existing != -1 && (index == -1 || existing == index)) {
            return;
        }

        if (existing != -1) {
            mSections.remove(existing);
        }

        if (index < 0 || index > mSections.size()) {
            mSections.add(section);
        } else {
            mSections.add(index, section);
        }

        updateChips();
        updateTabs();
    }

    @Override
    public void removeSection(BrowseSection section) {
        if (section == null) {
            return;
        }

        int index = indexOf(section.getId());

        if (index != -1) {
            mSections.remove(index);
            updateChips();
            updateTabs();
        }
    }

    @Override
    public void removeAllSections() {
        mSections.clear();
        updateChips();
    }

    @Override
    public void selectSection(int index, boolean focusOnContent) {
        if (index < 0 || mSections.isEmpty()) {
            return;
        }

        BrowseSection section = mSections.get(Math.min(index, mSections.size() - 1));

        // The app always starts on Home, whatever section was open last time
        if (!mIsFirstSectionSelected) {
            mIsFirstSectionSelected = true;
            BrowseSection home = findSection(MediaGroup.TYPE_HOME);
            if (home != null) {
                section = home;
            }
        }

        openSection(section);
    }

    @Override
    public void updateSection(VideoGroup group) {
        if (group == null || !belongsToCurrentSection(group)) {
            return;
        }

        hideError();
        applyGroup(group);
        mPageArrived = true;
        rebuildFeed();
        mStopRefreshing.run();
    }

    @Override
    public void updateSection(SettingsGroup group) {
        if (group == null) {
            return;
        }

        hideError();
        mBlocks.clear();
        mSettings.clear();
        mSettings.addAll(group.getItems());
        rebuildFeed();
    }

    @Override
    public void clearSection(BrowseSection section) {
        mBlocks.clear();
        mSettings.clear();
        rebuildFeed();
    }

    @Override
    public void selectSectionItem(int index) {
        // NOP: the feed keeps its position
    }

    @Override
    public void selectSectionItem(Video item) {
        if (item == null) {
            return;
        }

        List<MobileFeedAdapter.Item> items = mAdapter.getItems();
        for (int i = 0; i < items.size(); i++) {
            if (item.equals(items.get(i).video)) {
                mLayoutManager.scrollToPositionWithOffset(i, 0);
                return;
            }
        }
    }

    @Override
    public void showError(ErrorFragmentData data) {
        mStopRefreshing.run();
        mBlocks.clear();
        mSettings.clear();
        rebuildFeed();

        // The You page already has its own sign in button
        if (data == null || isYouRoot()) {
            return;
        }

        mErrorView.setVisibility(View.VISIBLE);
        String message = MobileUi.toReadableError(this, data.getMessage());
        mErrorMessage.setText(message);
        String actionText = data.getActionText();

        if (!MobileUi.isOnline(this)) {
            actionText = null; // no network: "retry" instead of "sign in"
        }

        if (TextUtils.isEmpty(actionText)) {
            // Network and other errors: offer to load the section again
            BrowseSection section = mCurrentSection;
            boolean canRetry = section != null && !TextUtils.equals(message, data.getMessage());
            mErrorAction.setVisibility(canRetry ? View.VISIBLE : View.GONE);
            mErrorAction.setText(R.string.mobile_retry);
            mErrorAction.setOnClickListener(v -> {
                hideError();
                mPresenter.onSectionFocused(section.getId());
            });
        } else {
            mErrorAction.setVisibility(View.VISIBLE);
            mErrorAction.setText(actionText);
            mErrorAction.setOnClickListener(v -> data.onAction());
        }
    }

    private void hideError() {
        mErrorView.setVisibility(View.GONE);
    }

    // ------------------------------- Pull down to reload -------------------------------

    private androidx.swiperefreshlayout.widget.SwipeRefreshLayout mRefresh;

    private void initPullToRefresh() {
        mRefresh = findViewById(R.id.mobile_refresh);
        mRefresh.setColorSchemeColors(androidx.core.content.ContextCompat.getColor(this, R.color.mobile_accent));
        mRefresh.setProgressBackgroundColorSchemeColor(androidx.core.content.ContextCompat.getColor(this, R.color.mobile_surface));
        // The spinner comes down below the top bar and the chips
        mHeader.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (b - t != ob - ot) {
                mRefresh.setProgressViewOffset(false, b - t - dp(24), b - t + dp(40));
            }
        });
        mRefresh.setOnRefreshListener(this::reloadFeed);
    }

    private void reloadFeed() {
        if (isYouRoot()) {
            // The You page: the account's lists again
            mYouContent.clear();
            rebuildFeed();
            mRefresh.setRefreshing(false);
            return;
        }

        if (mCurrentSection == null || !mSettings.isEmpty()) {
            mRefresh.setRefreshing(false);
            return;
        }

        if (mCurrentTab == TAB_HOME) {
            resetChipPages(true);
        }
        mLastLoadMoreVideo = null;
        mPresenter.refresh(false);
        // Stops when the new videos arrive (or after a while: no news is good news too)
        mHandler.removeCallbacks(mStopRefreshing);
        mHandler.postDelayed(mStopRefreshing, 15_000);
    }

    private final Runnable mStopRefreshing = () -> {
        if (mRefresh != null) {
            mRefresh.setRefreshing(false);
        }
    };

    @Override
    public void showProgressBar(boolean show) {
        mHandler.post(() -> mProgress.setVisibility(show ? View.VISIBLE : View.GONE));
    }

    @Override
    public boolean isProgressBarShowing() {
        return mProgress.getVisibility() == View.VISIBLE;
    }

    @Override
    public void focusOnContent() {
        // NOP: touch screen
    }

    @Override
    public boolean isEmpty() {
        return mBlocks.isEmpty() && mSettings.isEmpty();
    }

    @Override
    public void updateBadge() {
        // NOP: no badge in the top bar
    }

    // ------------------------------- Feed callbacks -------------------------------

    @Override
    public void onVideoClicked(Video video) {
        mPresenter.onVideoItemSelected(video);
        mPresenter.onVideoItemClicked(video);
    }

    @Override
    public void onVideoLongClicked(Video video) {
        mPresenter.onVideoItemSelected(video);
        mPresenter.onVideoItemLongClicked(video);
    }

    @Override
    public void onSettingClicked(SettingsItem item) {
        item.onClick.run();
    }

    @Override
    public void onSwitchAccountClicked() {
        if (getAccount() == null) {
            // Not signed in: straight to the sign in screen (the account list would be empty)
            YTSignInPresenter.instance(this).start();
        } else {
            AccountSelectionPresenter.instance(this).show(true);
        }
    }

    @Override
    public void onSettingsClicked() {
        openSectionById(MediaGroup.TYPE_SETTINGS);
    }

    @Override
    public Account getAccount() {
        return MediaServiceManager.instance().getSelectedAccount();
    }

    // ------------------------------- Utils -------------------------------

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private int getSelectableBackground() {
        android.util.TypedValue value = new android.util.TypedValue();
        getTheme().resolveAttribute(android.os.Build.VERSION.SDK_INT >= 21 ?
                android.R.attr.selectableItemBackgroundBorderless : android.R.attr.selectableItemBackground, value, true);
        return value.resourceId;
    }
}
