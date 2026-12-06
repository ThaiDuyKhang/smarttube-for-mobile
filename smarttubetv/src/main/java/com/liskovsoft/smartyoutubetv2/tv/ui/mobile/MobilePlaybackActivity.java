package com.liskovsoft.smartyoutubetv2.tv.ui.mobile;

import android.annotation.SuppressLint;
import android.annotation.TargetApi;
import android.app.PictureInPictureParams;
import android.content.pm.ActivityInfo;
import android.content.res.Resources;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.support.v4.media.MediaMetadataCompat;
import android.support.v4.media.session.MediaSessionCompat;
import android.support.v4.media.session.PlaybackStateCompat;
import android.text.TextUtils;
import android.util.SparseIntArray;
import android.view.GestureDetector;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.request.RequestOptions;
import com.google.android.exoplayer2.ControlDispatcher;
import com.google.android.exoplayer2.DefaultControlDispatcher;
import com.google.android.exoplayer2.DefaultRenderersFactory;
import com.google.android.exoplayer2.Player;
import com.google.android.exoplayer2.SimpleExoPlayer;
import com.google.android.exoplayer2.ext.mediasession.MediaSessionConnector;
import com.google.android.exoplayer2.trackselection.AdaptiveTrackSelection;
import com.google.android.exoplayer2.trackselection.DefaultTrackSelector;
import com.google.android.exoplayer2.ui.AspectRatioFrameLayout;
import com.google.android.exoplayer2.ui.PlayerView;
import com.google.android.exoplayer2.util.Util;
import com.google.android.exoplayer2.video.VideoListener;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerEngine;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerUI;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.ChatReceiver;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.SeekBarSegment;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.menu.VideoMenuPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.controller.ExoPlayerController;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.other.ExoPlayerInitializer;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.other.SubtitleManager;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.FormatItem;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.versions.renderer.CustomOverridesRenderersFactory;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.versions.selector.RestoreTrackSelector;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.other.BackboneQueueNavigator;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Mobile build: watch page like the YouTube app.<br/>
 * Player on top with touch controls, then the details (title, channel, like, share, save...) and the related videos.<br/>
 * Full screen in landscape, Shorts as a full screen vertical player (swipe for the next one).<br/>
 * Same player engine and presenters as the TV player ({@link ExoPlayerController}, {@link PlaybackPresenter}).
 */
public class MobilePlaybackActivity extends MobileActivity implements PlaybackView, MobileFeedAdapter.Callback {
    private static final String TAG = MobilePlaybackActivity.class.getSimpleName();
    private static final String SELECTED_VIDEO_ID = "SelectedVideoId";
    private static final int CONTROLS_HIDE_MS = 3_000;
    private static final int SEEK_STEP_MS = 10_000;
    private static final int PROGRESS_UPDATE_MS = 250;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final SparseIntArray mButtonStates = new SparseIntArray();
    private PlaybackPresenter mPresenter;
    private ExoPlayerController mExoPlayerController;
    private ExoPlayerInitializer mPlayerInitializer;
    private SimpleExoPlayer mPlayer;
    private MediaSessionCompat mMediaSession;
    private MediaSessionConnector mMediaSessionConnector;
    private SubtitleManager mSubtitleManager;
    private boolean mIsEngineBlocked;
    private String mSelectedVideoId;

    private View mRoot;
    private View mPlayerContainer;
    private PlayerView mPlayerView;
    private ImageView mThumb;
    private View mBuffering;
    private View mControls;
    private TextView mControlsTitle;
    private ImageButton mPlayPause;
    private TextView mTime;
    private ImageButton mFullscreenButton;
    private View mFullscreenActionsScroll;
    private LinearLayout mFullscreenActions;
    private View mControlsBottom;
    private MobileTimeBar mTimeBar;
    private TextView mSeekHint;
    private View mShortsOverlay;
    private RecyclerView mList;
    private MobileFeedAdapter mAdapter;
    private MobileFeed mFeed;
    private View mDetails;

    private boolean mIsFullscreen;
    private boolean mIsShorts;
    private boolean mIsControlsShown;
    private int mResizeMode = PlayerEngine.RESIZE_MODE_DEFAULT;
    private int mLastWidth;
    private int mLastHeight;
    private boolean mIsDescriptionShown;
    private boolean mIsAutoplayPending;
    private long mPipExitTimeMs;
    private boolean mIsScreenLocked;
    private View mLockOverlay;
    private TextView mUnlockButton;
    private boolean mIsStopped;
    private boolean mIsPausedByUser;

    private final Runnable mHideControls = () -> setControlsShown(false);
    private final Runnable mUpdateProgress = new Runnable() {
        @Override
        public void run() {
            updateProgress();
            mHandler.postDelayed(this, PROGRESS_UPDATE_MS);
        }
    };
    private final Runnable mHideSeekHint = () -> mSeekHint.setVisibility(View.GONE);

    // ------------------------------- Lifecycle -------------------------------

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.mobile_activity_playback);

        mSelectedVideoId = savedInstanceState != null ? savedInstanceState.getString(SELECTED_VIDEO_ID, null) : null;

        initViews();

        mPlayerInitializer = new ExoPlayerInitializer(this);
        mPresenter = PlaybackPresenter.instance(this);
        mPresenter.setView(this);
        mExoPlayerController = new ExoPlayerController(this, mPresenter);

        // Fix open previous video
        if (mPresenter.getVideo() != null) {
            mSelectedVideoId = null;
        }

        applyBackgroundPlayDefault();
        applyBufferDefault();
        mPresenter.onViewInitialized();

        if (mSelectedVideoId != null) {
            mPresenter.openVideo(mSelectedVideoId);
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);

        // Store position in case activity is crashed
        outState.putString(SELECTED_VIDEO_ID, getVideo() != null ? getVideo().videoId : null);
    }

    // NOTE: depending of SDK version Start/Stop may be called with delay (SDK_INT > 23) or not called at all (PIP/Dialogs)!

    @Override
    protected void onStart() {
        super.onStart();
        mIsStopped = false;

        if (Util.SDK_INT > 23) {
            initializePlayer();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();

        if (Util.SDK_INT <= 23 || mPlayer == null) {
            initializePlayer();
        }

        // NOTE: don't move this into another place! Multiple components rely on it.
        mPresenter.onViewResumed();

        blockEngine(false); // reset bg mode
        mPipExitTimeMs = 0; // expanded from the small window (not closed)
        updatePlaybackService(); // back on the screen: no service needed unless background play is on
        mHandler.post(mUpdateProgress);
        applyLayout();
    }

    @Override
    protected void onPause() {
        boolean hasDialogBug = AppDialogPresenter.instance(this).isDialogShown() && Build.VERSION.SDK_INT <= 23;
        boolean isScreenOff = getPlayerData().getBackgroundMode() != PlayerData.BACKGROUND_MODE_DEFAULT && Utils.isHardScreenOff(this);

        if (hasDialogBug || isScreenOff) {
            blockEngine(true);
        }

        // Switching apps with a gesture (no onUserLeaveHint): keep playing in the background like Home does
        if (!isFinishing() && !isInPipMode() && isBackgroundPlayEnabled() && mPlayer != null && getPlayWhenReady() && containsMedia()) {
            blockEngine(true);
        }

        super.onPause();

        // NOTE: don't move this into another place! Multiple components rely on it.
        mPresenter.onViewPaused();

        if (Util.SDK_INT <= 23) {
            maybeReleasePlayer();
        }

        mHandler.removeCallbacks(mUpdateProgress);
    }

    @Override
    protected void onStop() {
        super.onStop();

        mIsStopped = true;

        // The PIP window has just been closed: the video stops (it isn't brought back to the screen)
        if (android.os.SystemClock.uptimeMillis() - mPipExitTimeMs < 2_000 && !isInPipMode() && !isFinishing()) {
            closePipPlayback();
        }

        if (Util.SDK_INT > 23) {
            maybeReleasePlayer();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();

        mHandler.removeCallbacksAndMessages(null);

        // Fix situations when engine didn't properly destroyed. E.g. after closing dialogs.
        releasePlayer();

        if (mPresenter.getView() == this) {
            mPresenter.onViewDestroyed();
        }
    }

    // ------------------------------- Back, PIP, background playback (like the TV player) -------------------------------

    @Override
    public void onBackPressed() {
        // Full screen on a phone: back to the portrait page first
        if (mIsFullscreen && !mIsShorts) {
            exitFullscreen();
            return;
        }

        super.onBackPressed();
    }

    /**
     * BACK pressed, minimize button pressed
     */
    @Override
    public void finish() {
        Log.d(TAG, "Finishing activity...");

        // Back on a video (not a short): it goes on in a small window (PIP), like the YouTube app
        if (canAutoPip()) {
            enterPip();
            getViewManager().startParentView(this);
            return;
        }

        // Back on a short (or no PIP on this device), minimize, swipe down: the video stops.
        // Background play is only for the screen off and other apps (see onPause, onUserLeaveHint).
        // The picture-in-picture button (engine blocked) and the PIP background mode keep the old behavior.
        boolean isPipRequested = isEngineBlocked() || isInPipMode() || getPlayerData().getBackgroundMode() == PlayerData.BACKGROUND_MODE_PIP;
        if (!isPipRequested) {
            if (mPlayer != null && getPlayWhenReady()) {
                setPlayWhenReady(false);
                mPresenter.onPauseClicked();
            }
            MobilePlaybackService.stop(this);

            if (getPlayerTweaksData().isKeepFinishedActivityEnabled()) {
                getViewManager().startParentView(this);
                maybeReleasePlayer();
            } else {
                super.finish();
            }
            return;
        }

        if (!skipPip()) {
            enterPipMode(); // NOTE: without this call app will hangs when pressing on PIP button
        }

        if (doNotDestroy() && !skipPip()) {
            blockEngine(true);
            getViewManager().blockTop(this);
            getViewManager().startParentView(this);
        } else {
            if (getPlayerTweaksData().isKeepFinishedActivityEnabled()) {
                getViewManager().startParentView(this);

                maybeReleasePlayer();
            } else {
                super.finish();
            }
        }
    }

    @Override
    public void finishReally() {
        super.finishReally();
        MobilePlaybackService.stop(this);

        if (Util.SDK_INT > 23) {
            maybeReleasePlayer();
        }

        mPresenter.onFinish();
    }

    /**
     * HOME or BACK pressed
     */
    @Override
    public void onUserLeaveHint() {
        if (isBackPressed() || isFinishing() || getViewManager().isNewViewPending()) {
            return;
        }

        // Home, recent apps: a video goes on in a small window
        if (canAutoPip()) {
            enterPip();
            return;
        }

        if (getGeneralData().getBackgroundPlaybackShortcut() == GeneralData.BACKGROUND_PLAYBACK_SHORTCUT_BACK) {
            return;
        }

        switch (getPlayerData().getBackgroundMode()) {
            case PlayerData.BACKGROUND_MODE_PIP:
                enterPipMode();
                if (doNotDestroy()) {
                    blockEngine(true);
                    getViewManager().blockTop(this);
                }
                break;
            case PlayerData.BACKGROUND_MODE_SOUND:
            case PlayerData.BACKGROUND_MODE_PLAY_BEHIND:
                if (doNotDestroy()) {
                    blockEngine(true);
                    getViewManager().blockTop(this);
                }
                break;
        }
    }

    @Override
    public void onPictureInPictureModeChanged(boolean isInPictureInPictureMode) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode);

        updatePlaybackService(); // the small window keeps playing with the screen off

        if (!isInPictureInPictureMode) {
            if (mIsStopped) {
                // Android 10+: X pressed on the small window (onStop came first)
                closePipPlayback();
            } else {
                // Closed (X, swiped away) or expanded: onStop tells which one
                mPipExitTimeMs = android.os.SystemClock.uptimeMillis();
            }
        }

        // PIP window: the video only
        showControls(false);
        applyLayout();
    }

    @TargetApi(24)
    private void enterPipMode() {
        if (Helpers.isPictureInPictureSupported(this) && wannaEnterToPip()) {
            Log.d(TAG, "Entering PIP mode...");

            try {
                if (Build.VERSION.SDK_INT >= 26) {
                    enterPictureInPictureMode(new PictureInPictureParams.Builder().build());
                } else {
                    enterPictureInPictureMode();
                }
            } catch (Exception e) {
                Log.e(TAG, e.getMessage());
            }
        }
    }

    public boolean isInPipMode() {
        return Build.VERSION.SDK_INT >= 24 && isInPictureInPictureMode();
    }

    /**
     * A video (not a short) is playing and the device can show it in a small window
     */
    private boolean canAutoPip() {
        return !mIsShorts && !isInPipMode() && Helpers.isPictureInPictureSupported(this)
                && mPlayer != null && containsMedia() && getPlayWhenReady();
    }

    private void enterPip() {
        blockEngine(true); // keep the engine for the small window
        getViewManager().blockTop(this);
        updatePlaybackService();

        try {
            if (Build.VERSION.SDK_INT >= 26) {
                enterPictureInPictureMode(createPipParams(false));
            } else if (Build.VERSION.SDK_INT >= 24) {
                enterPictureInPictureMode();
            }
        } catch (Exception e) {
            Log.e(TAG, "Can't enter PIP: %s", e.getMessage());
        }
    }

    /**
     * Android 12+: goes to the small window by itself with the home gesture while a video plays
     */
    private void updateAutoPip() {
        if (Build.VERSION.SDK_INT >= 31 && Helpers.isPictureInPictureSupported(this)) {
            try {
                setPictureInPictureParams(createPipParams(canAutoPip()));
            } catch (Exception e) {
                Log.e(TAG, "Can't set PIP params: %s", e.getMessage());
            }
        }
    }

    @TargetApi(26)
    private PictureInPictureParams createPipParams(boolean autoEnter) {
        PictureInPictureParams.Builder builder = new PictureInPictureParams.Builder();
        com.google.android.exoplayer2.Format format = mPlayer != null ? mPlayer.getVideoFormat() : null;
        if (format != null && format.width > 0 && format.height > 0) {
            // Android accepts 1:2.39 .. 2.39:1
            float ratio = Math.max(0.42f, Math.min(2.39f, (float) format.width / format.height));
            builder.setAspectRatio(new android.util.Rational(Math.round(ratio * 1000), 1000));
        }
        if (Build.VERSION.SDK_INT >= 31) {
            builder.setAutoEnterEnabled(autoEnter);
            builder.setSeamlessResizeEnabled(true);
        }
        return builder.build();
    }

    /**
     * The small window was closed: stop the sound and free the player, like the YouTube app
     */
    private void closePipPlayback() {
        mPipExitTimeMs = 0;
        Log.d(TAG, "PIP window closed: stopping the playback");

        if (mPlayer != null && getPlayWhenReady()) {
            setPlayWhenReady(false);
            mPresenter.onPauseClicked();
        }

        blockEngine(false);
        getViewManager().blockTop(null);
        MobilePlaybackService.stop(this);
        updateKeepScreenOn(false);
        releasePlayer();
    }

    private boolean skipPip() {
        return isBackPressed() && getGeneralData().getBackgroundPlaybackShortcut() == GeneralData.BACKGROUND_PLAYBACK_SHORTCUT_HOME;
    }

    @TargetApi(24)
    private boolean wannaEnterToPip() {
        boolean isPip = getPlayerData().getBackgroundMode() == PlayerData.BACKGROUND_MODE_PIP || isEngineBlocked();
        return isPip && !isInPictureInPictureMode();
    }

    private boolean doNotDestroy() {
        sIsInPipMode = isInPipMode();
        boolean isBackground = getPlayerData().getBackgroundMode() == PlayerEngine.BACKGROUND_MODE_SOUND || isEngineBlocked();
        return sIsInPipMode || isBackground;
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        // Hardware keys, remote controls, keyboards
        switch (keyCode) {
            case KeyEvent.KEYCODE_SPACE:
                togglePlayback();
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
                seekBy(-SEEK_STEP_MS);
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                seekBy(SEEK_STEP_MS);
                return true;
        }

        return super.onKeyDown(keyCode, event);
    }

    // ------------------------------- Views -------------------------------

    @SuppressLint("ClickableViewAccessibility")
    private void initViews() {
        mRoot = findViewById(R.id.mobile_watch_root);
        mPlayerContainer = findViewById(R.id.mobile_player);
        mPlayerView = findViewById(R.id.mobile_video);
        mThumb = findViewById(R.id.mobile_player_thumb);
        mBuffering = findViewById(R.id.mobile_player_buffering);
        mControls = findViewById(R.id.mobile_controls);
        mControlsTitle = findViewById(R.id.mobile_controls_title);
        mPlayPause = findViewById(R.id.mobile_play_pause);
        mTime = findViewById(R.id.mobile_time);
        mChapterLabel = findViewById(R.id.mobile_chapter);
        mChapterLabel.setOnClickListener(v -> showChaptersSheet());
        mFullscreenButton = findViewById(R.id.mobile_fullscreen);
        mFullscreenActionsScroll = findViewById(R.id.mobile_fullscreen_actions_scroll);
        mFullscreenActions = findViewById(R.id.mobile_fullscreen_actions);
        mControlsBottom = findViewById(R.id.mobile_controls_bottom);
        mTimeBar = findViewById(R.id.mobile_time_bar);
        mSeekHint = findViewById(R.id.mobile_seek_hint);
        mShortsOverlay = findViewById(R.id.mobile_shorts_overlay);
        mList = findViewById(R.id.mobile_watch_list);

        mPlayerView.setKeepContentOnPlayerReset(false);

        // Player gestures: tap - controls, double tap - seek, swipe - next short / exit full screen
        GestureDetector gestures = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                return true;
            }

            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                if (mIsShorts) {
                    boolean isLoading = mPlayer != null && mPlayer.getPlaybackState() != Player.STATE_READY && mPlayer.getPlaybackState() != Player.STATE_ENDED;
                    if (isLoading) {
                        setPlayWhenReady(true); // still loading: keep it playing
                    } else {
                        togglePlayback();
                        showSeekHint(getString(getPlayWhenReady() ? R.string.mobile_play : R.string.mobile_pause), true);
                    }
                } else {
                    showControls(!mIsControlsShown);
                }
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                if (mIsShorts) {
                    return false;
                }
                boolean forward = e.getX() > mPlayerContainer.getWidth() / 2f;
                seekBy(forward ? SEEK_STEP_MS : -SEEK_STEP_MS);
                showSeekHint(getString(forward ? R.string.mobile_seek_forward : R.string.mobile_seek_back), !forward);
                return true;
            }

            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float velocityX, float velocityY) {
                if (e1 == null || e2 == null) {
                    return false;
                }
                float dy = e2.getY() - e1.getY();
                float dx = e2.getX() - e1.getX();
                if (Math.abs(dy) < Math.abs(dx) * 1.5f || Math.abs(dy) < dp(48)) {
                    return false;
                }

                if (mIsShorts) {
                    if (dy < 0) {
                        mPresenter.onNextClicked();
                    } else {
                        mPresenter.onPreviousClicked();
                    }
                    return true;
                }

                if (dy > 0) {
                    // Swipe down: leave full screen, or minimize the page
                    if (mIsFullscreen) {
                        exitFullscreen();
                    } else {
                        onBackPressed();
                    }
                } else if (!mIsFullscreen) {
                    enterFullscreen();
                }
                return true;
            }
        });
        mPlayerContainer.setOnTouchListener((v, event) -> gestures.onTouchEvent(event));

        findViewById(R.id.mobile_minimize).setOnClickListener(v -> onBackPressed());
        findViewById(R.id.mobile_subtitles).setOnClickListener(v -> clickButton(R.id.lb_control_closed_captioning));
        findViewById(R.id.mobile_subtitles).setOnLongClickListener(v -> longClickButton(R.id.lb_control_closed_captioning));
        findViewById(R.id.mobile_player_settings).setOnClickListener(v -> showQuickSettings());
        findViewById(R.id.mobile_previous).setOnClickListener(v -> {
            mPresenter.onPreviousClicked();
            scheduleHideControls();
        });
        findViewById(R.id.mobile_next).setOnClickListener(v -> {
            mPresenter.onNextClicked();
            scheduleHideControls();
        });
        mPlayPause.setOnClickListener(v -> {
            togglePlayback();
            scheduleHideControls();
        });
        mFullscreenButton.setOnClickListener(v -> {
            if (mIsFullscreen) {
                exitFullscreen();
            } else {
                enterFullscreen();
            }
        });

        mTimeBar.setListener(new MobileTimeBar.Listener() {
            @Override
            public void onScrubStart() {
                mHandler.removeCallbacks(mHideControls);
                if (!mIsShorts) {
                    showControls(true);
                }
            }

            @Override
            public void onScrubMove(long positionMs) {
                mTime.setText(String.format("%s / %s", formatTime(positionMs), formatTime(getDurationMs())));
                updateChapterLabel(positionMs);
            }

            @Override
            public void onScrubStop(long positionMs) {
                setPositionMs(positionMs);
                mPresenter.onSeekPositionChanged(positionMs);
                scheduleHideControls();
            }
        });

        // Shorts overlay
        findViewById(R.id.mobile_shorts_like).setOnClickListener(v -> clickButton(R.id.action_thumbs_up));
        findViewById(R.id.mobile_shorts_dislike).setOnClickListener(v -> clickButton(R.id.action_thumbs_down));
        findViewById(R.id.mobile_shorts_comments).setOnClickListener(v -> clickButton(R.id.action_chat));
        findViewById(R.id.mobile_shorts_share).setOnClickListener(v -> clickButton(R.id.action_share));
        findViewById(R.id.mobile_shorts_more).setOnClickListener(v -> showVideoMenu());
        findViewById(R.id.mobile_shorts_channel).setOnClickListener(v -> clickButton(R.id.action_channel));

        // Details and related videos
        mDetails = getLayoutInflater().inflate(R.layout.mobile_watch_details, (ViewGroup) mRoot, false); // the list has no layout manager yet
        mDetails.findViewById(R.id.mobile_watch_info).setOnClickListener(v -> {
            mIsDescriptionShown = !mIsDescriptionShown;
            bindDetails();
        });
        mDetails.findViewById(R.id.mobile_watch_channel).setOnClickListener(v -> clickButton(R.id.action_channel));
        mDetails.findViewById(R.id.mobile_watch_subscribe).setOnClickListener(v -> clickButton(R.id.action_subscribe));
        mDetails.findViewById(R.id.mobile_watch_subscribe).setOnLongClickListener(v -> longClickButton(R.id.action_subscribe));
        mDetails.findViewById(R.id.mobile_watch_like).setOnClickListener(v -> clickButton(R.id.action_thumbs_up));
        mDetails.findViewById(R.id.mobile_watch_dislike).setOnClickListener(v -> clickButton(R.id.action_thumbs_down));
        mDetails.findViewById(R.id.mobile_watch_share).setOnClickListener(v -> clickButton(R.id.action_share));
        mDetails.findViewById(R.id.mobile_watch_save).setOnClickListener(v -> MobileSaveSheet.show(this, getVideo(), isLandscape()));
        mDetails.findViewById(R.id.mobile_watch_speed).setOnClickListener(v -> showSpeedDialog());
        mDetails.findViewById(R.id.mobile_watch_quality).setOnClickListener(v -> clickButton(R.id.lb_control_high_quality));
        mDetails.findViewById(R.id.mobile_watch_repeat).setOnClickListener(v -> clickButton(R.id.action_repeat));
        mDetails.findViewById(R.id.mobile_watch_repeat).setOnLongClickListener(v -> longClickButton(R.id.action_repeat));
        mDetails.findViewById(R.id.mobile_watch_pip).setOnClickListener(v -> clickButton(R.id.action_pip));
        mDetails.findViewById(R.id.mobile_watch_pip).setVisibility(Helpers.isPictureInPictureSupported(this) ? View.VISIBLE : View.GONE);
        mDetails.findViewById(R.id.mobile_watch_background).setOnClickListener(v -> toggleBackgroundPlay());
        mDetails.findViewById(R.id.mobile_watch_comments).setOnClickListener(v -> clickButton(R.id.action_chat));

        mAdapter = new MobileFeedAdapter(this);
        mAdapter.setCustomView(mDetails);
        mFeed = new MobileFeed(mList, mAdapter, new MobileFeed.LoadMoreListener() {
            @Override
            public boolean isLoading() {
                return false; // MobileFeed asks once per last video
            }

            @Override
            public void onLoadMore(Video lastVideo) {
                mPresenter.onScrollEnd(lastVideo);
            }
        });

        initFullscreenActions();
        initScreenLock();

        // Rotation, split screen, PIP: choose the layout from the real size
        mRoot.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != mLastWidth || b - t != mLastHeight) {
                mLastWidth = r - l;
                mLastHeight = b - t;
                v.post(this::applyLayout);
            }
        });

        rebuildList();
    }

    /**
     * Full screen: icons only in one translucent bar (like, dislike, comments, save, share, more), like the YouTube app
     */
    private void initFullscreenActions() {
        mFullscreenActions.setBackgroundResource(R.drawable.mobile_pill_translucent_bg);
        mFullscreenActions.setPadding(dp(4), 0, dp(4), 0);
        addFullscreenAction(R.drawable.mobile_ic_v_like, R.string.mobile_like, () -> clickButton(R.id.action_thumbs_up));
        addFullscreenAction(R.drawable.mobile_ic_v_dislike, R.string.mobile_dislike, () -> clickButton(R.id.action_thumbs_down));
        addFullscreenAction(R.drawable.mobile_ic_v_comment, R.string.mobile_comments, () -> clickButton(R.id.action_chat));
        addFullscreenAction(R.drawable.mobile_ic_v_save, R.string.mobile_save, () -> MobileSaveSheet.show(this, getVideo(), isLandscape()));
        addFullscreenAction(R.drawable.mobile_ic_v_share, R.string.mobile_share, () -> clickButton(R.id.action_share));
        addFullscreenAction(R.drawable.mobile_ic_v_m_more, R.string.mobile_more_options, this::showVideoMenu);
    }

    private void addFullscreenAction(int iconResId, int descriptionResId, Runnable action) {
        ImageButton button = new ImageButton(this);
        button.setImageResource(iconResId);
        button.setContentDescription(getString(descriptionResId));
        button.setBackgroundResource(R.drawable.mobile_ripple_borderless);
        button.setOnClickListener(v -> {
            action.run();
            scheduleHideControls();
        });
        mFullscreenActions.addView(button, new LinearLayout.LayoutParams(dp(48), ViewGroup.LayoutParams.MATCH_PARENT));
    }

    // ------------------------------- Quick settings and screen lock -------------------------------

    /**
     * The gear: quality, speed, subtitles, screen lock, more options (like the YouTube app). Opens in the player itself,
     * so it keeps the orientation of the video.
     */
    private void showQuickSettings() {
        android.app.Dialog dialog = new android.app.Dialog(this, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
        LinearLayout list = newSheetList(null);

        FormatItem videoFormat = mPlayer != null ? getVideoFormat() : null;
        String quality = videoFormat != null && videoFormat.getHeight() > 0 ? videoFormat.getHeight() + "p" : getString(R.string.mobile_auto);
        String speed = Helpers.formatFloat(mPlayer != null ? getSpeed() : 1.0f) + "x";

        addQuickRow(list, dialog, R.drawable.mobile_ic_m_quality, getString(R.string.mobile_quality), quality, true, this::showQualityDialog);
        addQuickRow(list, dialog, R.drawable.mobile_ic_m_gauge, getString(R.string.mobile_playback_speed), speed, true, this::showSpeedDialog);
        addQuickRow(list, dialog, R.drawable.mobile_ic_m_captions, getString(R.string.mobile_subtitles), null, false, () -> clickButton(R.id.lb_control_closed_captioning));
        addQuickRow(list, dialog, R.drawable.mobile_ic_m_lock, getString(R.string.mobile_lock_screen), null, false, () -> setScreenLocked(true));
        addQuickRow(list, dialog, R.drawable.mobile_ic_m_settings, getString(R.string.mobile_more_options_player), null, true, () -> clickButton(R.id.lb_control_high_quality));

        showSheet(dialog, list);
    }

    /**
     * Vertical content of a player sheet: the handle bar, then an optional title
     */
    private LinearLayout newSheetList(String title) {
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, dp(12), 0, dp(8));

        View handle = new View(this);
        android.graphics.drawable.GradientDrawable handleShape = new android.graphics.drawable.GradientDrawable();
        handleShape.setCornerRadius(dp(2));
        handleShape.setColor(ContextCompat.getColor(this, R.color.mobile_text_secondary));
        handle.setBackground(handleShape);
        LinearLayout.LayoutParams handleLp = new LinearLayout.LayoutParams(dp(36), dp(4));
        handleLp.gravity = android.view.Gravity.CENTER_HORIZONTAL;
        handleLp.bottomMargin = dp(8);
        list.addView(handle, handleLp);

        if (title != null) {
            TextView titleView = new TextView(this);
            titleView.setText(title);
            titleView.setTextColor(ContextCompat.getColor(this, R.color.mobile_text));
            titleView.setTextSize(18);
            titleView.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            titleView.setPadding(dp(20), dp(4), dp(20), dp(8));
            list.addView(titleView);
        }

        return list;
    }

    /**
     * Shows the content as a sheet of the player itself (a dialog of this activity), so it keeps the orientation of the
     * video: a sheet at the bottom in portrait, a floating panel in landscape. Opaque background of the app theme.
     */
    private void showSheet(android.app.Dialog dialog, View content) {
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.addView(content);
        android.graphics.drawable.GradientDrawable background = new android.graphics.drawable.GradientDrawable();
        float radius = dp(16);
        boolean isLandscape = isLandscape();
        background.setCornerRadii(isLandscape ? new float[] {radius, radius, radius, radius, radius, radius, radius, radius} :
                new float[] {radius, radius, radius, radius, 0, 0, 0, 0});
        background.setColor(ContextCompat.getColor(this, R.color.mobile_surface));
        scroll.setBackground(background);
        if (Build.VERSION.SDK_INT >= 21) {
            scroll.setClipToOutline(true);
        }
        dialog.setContentView(scroll);

        android.view.Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
            window.setWindowAnimations(R.style.MobileDialogWindowAnimation); // slides up and down
            int screenWidth = mRoot.getWidth();
            window.setLayout(isLandscape ? Math.max(dp(360), (int) (screenWidth * 0.46f)) : ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            window.setGravity(android.view.Gravity.BOTTOM | android.view.Gravity.CENTER_HORIZONTAL);
            android.view.WindowManager.LayoutParams params = window.getAttributes();
            params.y = isLandscape ? dp(8) : 0;
            params.dimAmount = 0.5f;
            window.setAttributes(params);
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            if (mIsFullscreen) {
                // Don't bring the system bars back over the full screen video
                window.addFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
            }
        }

        mHandler.removeCallbacks(mHideControls);
        dialog.setOnDismissListener(d -> scheduleHideControls());
        dialog.show();
        if (window != null && mIsFullscreen) {
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        }
    }

    private void addQuickRow(LinearLayout list, android.app.Dialog dialog, int iconResId, String title, String value, boolean hasChevron, Runnable action) {
        View row = getLayoutInflater().inflate(R.layout.mobile_quick_sheet_row, list, false);
        ((ImageView) row.findViewById(R.id.mobile_row_icon)).setImageResource(iconResId);
        ((TextView) row.findViewById(R.id.mobile_row_title)).setText(title);
        TextView valueView = row.findViewById(R.id.mobile_row_value);
        valueView.setText(value);
        valueView.setVisibility(value != null ? View.VISIBLE : View.GONE);
        row.findViewById(R.id.mobile_row_chevron).setVisibility(hasChevron ? View.VISIBLE : View.GONE);
        row.setOnClickListener(v -> {
            dialog.dismiss();
            action.run();
        });
        list.addView(row);
    }

    /**
     * The video qualities of this video (radio list); the choice is kept for the next videos
     */
    private void showQualityDialog() {
        List<FormatItem> formats = mPlayer != null ? getVideoFormats() : null;

        if (formats == null || formats.isEmpty()) {
            clickButton(R.id.lb_control_high_quality);
            return;
        }

        FormatItem current = getVideoFormat();
        android.app.Dialog dialog = new android.app.Dialog(this, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
        LinearLayout list = newSheetList(getString(R.string.mobile_quality));

        for (FormatItem format : formats) {
            CharSequence title = format.getTitle();
            // The "no video" entry of the list has no title
            String text = title != null && !"null".contentEquals(title) ? title.toString() : getString(R.string.mobile_auto);
            addRadioRow(list, text, format.equals(current), () -> {
                dialog.dismiss();
                setFormat(format);
                PlayerData.instance(this).setFormat(format);
                bindDetails();
            });
        }

        showSheet(dialog, list);
    }

    private void addRadioRow(LinearLayout list, String title, boolean checked, Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding(dp(20), 0, dp(20), 0);
        row.setMinimumHeight(dp(44));
        row.setBackgroundResource(R.drawable.mobile_ripple);

        android.widget.RadioButton radio = new android.widget.RadioButton(this);
        radio.setChecked(checked);
        radio.setClickable(false);
        radio.setFocusable(false);
        if (Build.VERSION.SDK_INT >= 21) {
            radio.setButtonTintList(new android.content.res.ColorStateList(
                    new int[][] {{android.R.attr.state_checked}, {}},
                    new int[] {ContextCompat.getColor(this, R.color.mobile_accent), ContextCompat.getColor(this, R.color.mobile_text_secondary)}));
        }
        row.addView(radio, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView text = new TextView(this);
        text.setText(title);
        text.setTextColor(ContextCompat.getColor(this, R.color.mobile_text));
        text.setTextSize(16);
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        textLp.leftMargin = dp(16);
        row.addView(text, textLp);

        row.setOnClickListener(v -> action.run());
        list.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private static final float SPEED_MIN = 0.25f;
    private static final float SPEED_MAX = 3.0f;
    private static final float SPEED_STEP = 0.05f;
    private static final float[] SPEED_PRESETS = {1.0f, 1.25f, 1.5f, 2.0f, 3.0f};

    /**
     * Playback speed like the YouTube app: the value, a slider with - and + (0.05 steps) and the usual speeds
     */
    private void showSpeedDialog() {
        android.app.Dialog dialog = new android.app.Dialog(this, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
        LinearLayout list = newSheetList(null);
        int text = ContextCompat.getColor(this, R.color.mobile_text);
        int steps = Math.round((SPEED_MAX - SPEED_MIN) / SPEED_STEP);

        TextView value = new TextView(this);
        value.setTextColor(text);
        value.setTextSize(18);
        value.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        value.setGravity(android.view.Gravity.CENTER);
        value.setPadding(0, dp(8), 0, dp(4));
        list.addView(value);

        LinearLayout sliderRow = new LinearLayout(this);
        sliderRow.setOrientation(LinearLayout.HORIZONTAL);
        sliderRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        sliderRow.setPadding(dp(12), 0, dp(12), 0);
        android.widget.SeekBar slider = new android.widget.SeekBar(this);
        slider.setMax(steps);
        slider.setProgressDrawable(ContextCompat.getDrawable(this, R.drawable.mobile_speed_seek));
        slider.setThumb(ContextCompat.getDrawable(this, R.drawable.mobile_speed_thumb));
        slider.setMinimumHeight(dp(24));
        if (Build.VERSION.SDK_INT >= 21) {
            slider.setSplitTrack(false);
        }
        LinearLayout presets = new LinearLayout(this);
        presets.setOrientation(LinearLayout.HORIZONTAL);
        presets.setPadding(dp(12), dp(12), dp(12), dp(6));

        float[] current = {mPlayer != null ? getSpeed() : 1.0f};
        Runnable[] refresh = new Runnable[1];
        FloatAction apply = speed -> {
            float rounded = Math.round(Math.max(SPEED_MIN, Math.min(SPEED_MAX, speed)) / SPEED_STEP) * SPEED_STEP;
            rounded = Math.round(rounded * 100) / 100f;
            current[0] = rounded;
            setSpeed(rounded);
            refresh[0].run();
        };

        TextView minus = newRoundButton("−", () -> apply.run(current[0] - SPEED_STEP));
        TextView plus = newRoundButton("+", () -> apply.run(current[0] + SPEED_STEP));
        sliderRow.addView(minus, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout.LayoutParams sliderLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        sliderLp.leftMargin = dp(4);
        sliderLp.rightMargin = dp(4);
        sliderRow.addView(slider, sliderLp);
        sliderRow.addView(plus, new LinearLayout.LayoutParams(dp(44), dp(44)));
        list.addView(sliderRow);

        List<TextView> presetViews = new java.util.ArrayList<>();
        for (int i = 0; i < SPEED_PRESETS.length; i++) {
            float preset = SPEED_PRESETS[i];
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            TextView pill = new TextView(this);
            pill.setText(String.format(java.util.Locale.getDefault(), preset * 10 % 1 == 0 ? "%.1f" : "%.2f", preset));
            pill.setGravity(android.view.Gravity.CENTER);
            pill.setTextSize(14);
            pill.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            pill.setOnClickListener(v -> apply.run(preset));
            cell.addView(pill, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(36)));
            LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            cellLp.leftMargin = dp(4);
            cellLp.rightMargin = dp(4);
            presets.addView(cell, cellLp);
            presetViews.add(pill);
        }
        list.addView(presets);

        TextView normal = new TextView(this);
        normal.setText(R.string.mobile_speed_normal);
        normal.setTextColor(ContextCompat.getColor(this, R.color.mobile_text_secondary));
        normal.setTextSize(12);
        normal.setPadding(dp(20), 0, dp(20), dp(8));
        list.addView(normal);

        refresh[0] = () -> {
            value.setText(String.format(java.util.Locale.US, "%.2fx", current[0]));
            slider.setProgress(Math.round((current[0] - SPEED_MIN) / SPEED_STEP));
            for (int i = 0; i < presetViews.size(); i++) {
                boolean selected = Math.abs(SPEED_PRESETS[i] - current[0]) < 0.001f;
                TextView pill = presetViews.get(i);
                pill.setBackgroundResource(selected ? R.drawable.mobile_speed_pill_selected : R.drawable.mobile_speed_pill);
                pill.setTextColor(ContextCompat.getColor(this, selected ? R.color.mobile_text_on_light : R.color.mobile_text));
            }
            minus.setEnabled(current[0] > SPEED_MIN + 0.001f);
            minus.setAlpha(minus.isEnabled() ? 1f : 0.4f);
            plus.setEnabled(current[0] < SPEED_MAX - 0.001f);
            plus.setAlpha(plus.isEnabled() ? 1f : 0.4f);
        };
        refresh[0].run();

        slider.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(android.widget.SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    // Show the value while dragging, apply it when released
                    current[0] = Math.round((SPEED_MIN + progress * SPEED_STEP) * 100) / 100f;
                    value.setText(String.format(java.util.Locale.US, "%.2fx", current[0]));
                }
            }

            @Override
            public void onStartTrackingTouch(android.widget.SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(android.widget.SeekBar seekBar) {
                apply.run(current[0]);
            }
        });

        showSheet(dialog, list);
    }

    private interface FloatAction {
        void run(float value);
    }

    private TextView newRoundButton(String text, Runnable action) {
        TextView button = new TextView(this);
        button.setText(text);
        button.setGravity(android.view.Gravity.CENTER);
        button.setTextSize(22);
        button.setTextColor(ContextCompat.getColor(this, R.color.mobile_text));
        button.setBackgroundResource(R.drawable.mobile_round_button_bg);
        button.setOnClickListener(v -> action.run());
        return button;
    }

    /**
     * Screen lock: touches don't control the video until it is unlocked (the lock button)
     */
    private void setScreenLocked(boolean locked) {
        mIsScreenLocked = locked;
        showControls(false);
        mLockOverlay.setVisibility(locked ? View.VISIBLE : View.GONE);
        mUnlockButton.setVisibility(locked ? View.VISIBLE : View.GONE);
        if (locked) {
            mHandler.postDelayed(mHideUnlockButton, 2_500);
        }
    }

    private final Runnable mHideUnlockButton = () -> {
        if (mUnlockButton != null) {
            mUnlockButton.setVisibility(View.GONE);
        }
    };

    private void initScreenLock() {
        FrameLayout container = (FrameLayout) mPlayerContainer;
        mLockOverlay = new View(this);
        mLockOverlay.setClickable(true);
        mLockOverlay.setVisibility(View.GONE);
        mLockOverlay.setOnClickListener(v -> {
            // A tap shows the unlock button for a moment
            mUnlockButton.setVisibility(View.VISIBLE);
            mHandler.removeCallbacks(mHideUnlockButton);
            mHandler.postDelayed(mHideUnlockButton, 2_500);
        });
        container.addView(mLockOverlay, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        mUnlockButton = new TextView(this);
        mUnlockButton.setText(R.string.mobile_unlock);
        mUnlockButton.setTextColor(0xFFFFFFFF);
        mUnlockButton.setTextSize(14);
        mUnlockButton.setGravity(android.view.Gravity.CENTER_VERTICAL);
        mUnlockButton.setCompoundDrawablesWithIntrinsicBounds(R.drawable.mobile_ic_v_m_lock_open, 0, 0, 0);
        mUnlockButton.setCompoundDrawablePadding(dp(8));
        mUnlockButton.setPadding(dp(16), 0, dp(18), 0);
        mUnlockButton.setBackgroundResource(R.drawable.mobile_pill_translucent_bg);
        mUnlockButton.setVisibility(View.GONE);
        mUnlockButton.setOnClickListener(v -> setScreenLocked(false));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
        lp.gravity = android.view.Gravity.CENTER;
        container.addView(mUnlockButton, lp);
    }

    // ------------------------------- Layout: portrait page, full screen, shorts -------------------------------

    private void enterFullscreen() {
        mIsFullscreen = true;
        // A vertical video (9:16...) fills the screen in portrait, like the YouTube app; the others turn to landscape
        mIsVerticalFullscreen = isVerticalVideo();
        if (isPhone()) {
            setRequestedOrientation(mIsVerticalFullscreen ? ActivityInfo.SCREEN_ORIENTATION_PORTRAIT : ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        }
        applyLayout();
    }

    private void exitFullscreen() {
        mIsFullscreen = false;
        mIsVerticalFullscreen = false;
        if (isPhone()) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        }
        applyLayout();
    }

    // ------------------------------- Vertical videos -------------------------------

    private float mVideoRatio; // width / height of the video playing, 0 when unknown
    private boolean mIsVerticalFullscreen;

    private boolean isVerticalVideo() {
        return mVideoRatio > 0 && mVideoRatio < 0.9f;
    }

    private void setVideoRatio(float ratio) {
        if (Math.abs(ratio - mVideoRatio) < 0.01f) {
            return;
        }
        boolean wasVertical = isVerticalVideo();
        mVideoRatio = ratio;
        if (mIsVerticalFullscreen && !isVerticalVideo()) {
            enterFullscreen(); // the next video is a landscape one: full screen in landscape
            return;
        }
        if (wasVertical != isVerticalVideo() || !mIsFullscreen) {
            applyLayout();
        }
    }

    /**
     * Watch page height of the player: 16:9, or taller for a vertical video (the whole width, up to 70% of the page,
     * like the YouTube app)
     */
    private int getPagePlayerHeight(int width) {
        int rootHeight = mRoot.getHeight();
        if (isVerticalVideo() && rootHeight > 0) {
            return Math.min(Math.round(width / mVideoRatio), (int) (rootHeight * 0.7f));
        }
        return rootHeight > 0 ? Math.min(width * 9 / 16, (int) (rootHeight * 0.6f)) : width * 9 / 16;
    }

    private boolean isPhone() {
        android.util.DisplayMetrics metrics = Resources.getSystem().getDisplayMetrics();
        return Math.min(metrics.widthPixels, metrics.heightPixels) / metrics.density < 600;
    }

    /**
     * The player is shown in landscape right now (the menus opened from it must keep this orientation)
     */
    public boolean isShownInLandscape() {
        return mRoot != null && (mIsFullscreen || isLandscape());
    }

    private boolean isLandscape() {
        int width = mRoot.getWidth() > 0 ? mRoot.getWidth() : Resources.getSystem().getDisplayMetrics().widthPixels;
        int height = mRoot.getHeight() > 0 ? mRoot.getHeight() : Resources.getSystem().getDisplayMetrics().heightPixels;
        return width > height;
    }

    private void applyLayout() {
        if (mRoot == null) {
            return;
        }

        boolean isPip = isInPipMode();

        // Phone in landscape: always full screen. Tablet: only on request.
        if (isLandscape() && isPhone()) {
            mIsFullscreen = true;
        } else if (!isLandscape() && isPhone() && getRequestedOrientation() != ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                && !mIsVerticalFullscreen) {
            mIsFullscreen = false;
        }

        boolean playerOnly = mIsFullscreen || mIsShorts || isPip;

        ViewGroup.LayoutParams lp = mPlayerContainer.getLayoutParams();
        int width = mRoot.getWidth() > 0 ? mRoot.getWidth() : Resources.getSystem().getDisplayMetrics().widthPixels;
        int height = playerOnly ? ViewGroup.LayoutParams.MATCH_PARENT : getPagePlayerHeight(width);
        if (height == 0) {
            height = width * 9 / 16;
        }
        if (lp.height != height) {
            lp.height = height;
            mPlayerContainer.setLayoutParams(lp);
        }

        mList.setVisibility(playerOnly ? View.GONE : View.VISIBLE);
        mShortsOverlay.setVisibility(mIsShorts && !isPip ? View.VISIBLE : View.GONE);
        mControlsTitle.setVisibility(mIsFullscreen ? View.VISIBLE : View.INVISIBLE);
        mFullscreenActionsScroll.setVisibility(mIsFullscreen && !mIsShorts ? View.VISIBLE : View.GONE);
        mFullscreenButton.setImageResource(mIsFullscreen ? R.drawable.mobile_ic_v_fullscreen_exit : R.drawable.mobile_ic_v_fullscreen);
        mFullscreenButton.setContentDescription(getString(mIsFullscreen ? R.string.mobile_exit_fullscreen : R.string.mobile_fullscreen));
        mTimeBar.setVisibility(isPip ? View.GONE : View.VISIBLE);
        // Shorts fill the screen like the YouTube app (vertical video on a tall screen)
        // A vertical video on the watch page: the whole width (a little cropped when the page caps its height)
        boolean verticalOnPage = isVerticalVideo() && !playerOnly;
        setPlayerResizeMode(mIsShorts || verticalOnPage ? AspectRatioFrameLayout.RESIZE_MODE_ZOOM : mResizeMode);
        mThumb.setScaleType(mIsShorts ? ImageView.ScaleType.CENTER_CROP : ImageView.ScaleType.FIT_CENTER);

        // Time bar. Full screen with the controls: between the time row and the quick actions, with side margins.
        // Otherwise: the thin line at the bottom of the video.
        ViewGroup.MarginLayoutParams barLp = (ViewGroup.MarginLayoutParams) mTimeBar.getLayoutParams();
        boolean isFullscreenBar = mIsFullscreen && !mIsShorts && mIsControlsShown;
        int barMargin = isFullscreenBar ? getFullscreenBarMargin() : 0;
        int sideMargin = isFullscreenBar ? dp(16) : 0;
        if (barLp.bottomMargin != barMargin || barLp.leftMargin != sideMargin) {
            barLp.bottomMargin = barMargin;
            barLp.leftMargin = sideMargin;
            barLp.rightMargin = sideMargin;
            mTimeBar.setLayoutParams(barLp);
        }
        if (isFullscreenBar && mControlsBottom.getHeight() == 0) {
            mControlsBottom.post(this::applyLayout); // not measured yet
        }
        // Full screen: the bar is hidden with the controls, like the YouTube app
        mTimeBar.setAlpha(mIsFullscreen && !mIsShorts && !mIsControlsShown ? 0 : 1);

        applySystemBars(playerOnly || isPip);
        updatePlaylistBarVisibility();
    }

    /**
     * Bottom margin that puts the middle of the time bar in the gap between the time row and the quick actions
     */
    private int getFullscreenBarMargin() {
        View timeRow = (View) mTime.getParent();
        int bottomHeight = mControlsBottom.getHeight();

        if (bottomHeight == 0 || timeRow == null) {
            return dp(56);
        }

        // In the bottom controls: the gap is between the time row bottom and the actions top
        int gapCenterFromTop = (timeRow.getBottom() + mFullscreenActionsScroll.getTop()) / 2;
        int bottomMarginOfControls = ((ViewGroup.MarginLayoutParams) mControlsBottom.getLayoutParams()).bottomMargin;
        int centerFromBottom = bottomHeight - gapCenterFromTop + bottomMarginOfControls;

        return Math.max(0, centerFromBottom - mTimeBar.getHeight() / 2);
    }

    @SuppressLint("WrongConstant") // the modes of PlayerConstants are the AspectRatioFrameLayout ones
    private void setPlayerResizeMode(int mode) {
        mPlayerView.setResizeMode(mode);
    }

    @SuppressWarnings("deprecation")
    private void applySystemBars(boolean hide) {
        int flags = hide ? View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY : 0;

        // Shorts: keep the status bar like the YouTube app
        if (hide && mIsShorts && !mIsFullscreen) {
            flags = 0;
        }

        if (getWindow().getDecorView().getSystemUiVisibility() != flags) {
            getWindow().getDecorView().setSystemUiVisibility(flags);
        }
    }

    // ------------------------------- Background play (screen off, other apps) -------------------------------

    /**
     * Phones: play the sound with the screen off by default (once, the user can turn it off on the watch page)
     */
    /**
     * Phones: a bigger video buffer by default (50 s ahead and the last seconds kept), once: mobile networks come and
     * go, a bigger buffer rides over the gaps instead of stopping to load. The setting stays the user's to change.
     */
    private void applyBufferDefault() {
        android.content.SharedPreferences prefs = getSharedPreferences("mobile_ui", MODE_PRIVATE);

        if (!prefs.getBoolean("buffer_default", false)) {
            prefs.edit().putBoolean("buffer_default", true).apply();
            if (getPlayerData().getVideoBufferType() == PlayerData.BUFFER_MEDIUM) {
                getPlayerData().setVideoBufferType(PlayerData.BUFFER_HIGH);
            }
        }
    }

    private void applyBackgroundPlayDefault() {
        android.content.SharedPreferences prefs = getSharedPreferences("mobile_ui", MODE_PRIVATE);

        if (!prefs.getBoolean("background_play_default", false)) {
            if (getPlayerData().getBackgroundMode() == PlayerData.BACKGROUND_MODE_DEFAULT) {
                getPlayerData().setBackgroundMode(PlayerData.BACKGROUND_MODE_SOUND);
            }
            prefs.edit().putBoolean("background_play_default", true).apply();
        }

        requestNotificationPermission();
    }

    /**
     * Android 13+: the lock screen controls of the background play need the notifications permission
     */
    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 && isBackgroundPlayEnabled()
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            android.content.SharedPreferences prefs = getSharedPreferences("mobile_ui", MODE_PRIVATE);
            if (!prefs.getBoolean("notification_permission_asked", false)) {
                prefs.edit().putBoolean("notification_permission_asked", true).apply();
                requestPermissions(new String[] {"android.permission.POST_NOTIFICATIONS"}, 1002);
            }
        }
    }

    private boolean isBackgroundPlayEnabled() {
        return getPlayerData().getBackgroundMode() != PlayerData.BACKGROUND_MODE_DEFAULT;
    }

    private void toggleBackgroundPlay() {
        boolean enable = !isBackgroundPlayEnabled();
        getPlayerData().setBackgroundMode(enable ? PlayerData.BACKGROUND_MODE_SOUND : PlayerData.BACKGROUND_MODE_DEFAULT);
        android.widget.Toast.makeText(this, enable ? R.string.mobile_background_play_enabled : R.string.mobile_background_play_disabled,
                android.widget.Toast.LENGTH_SHORT).show();
        bindDetails();
        updatePlaybackService();
    }

    /**
     * Lock screen and notification controls while a video plays with background play on, or in the small window (PIP).
     * The foreground service also keeps the CPU and Wi-Fi awake and the network allowed while the screen is off:
     * without it the system cuts the network of the app and the video stops loading until the screen is on again.
     */
    private void updatePlaybackService() {
        boolean keepAlive = isBackgroundPlayEnabled() || isInPipMode() || isEngineBlocked();
        if (mPlayer == null || !keepAlive || !containsMedia()) {
            MobilePlaybackService.stop(this);
            return;
        }

        Video video = getVideo();

        if (!getPlayWhenReady() && !isEngineBlocked() && !isFinishing()) {
            // Paused while on the screen: no need to keep the app alive
            MobilePlaybackService.stop(this);
            return;
        }

        MobilePlaybackService.update(this, mServiceControls, mMediaSession != null ? mMediaSession.getSessionToken() : null,
                video != null ? video.getTitleFull() : null, video != null ? video.getAuthor() : null, getPlayWhenReady());
    }

    private final MobilePlaybackService.Controls mServiceControls = new MobilePlaybackService.Controls() {
        @Override
        public void onPlayPause() {
            togglePlayback();
            updatePlaybackService();
        }

        @Override
        public void onNext() {
            mPresenter.onNextClicked();
        }

        @Override
        public void onPrevious() {
            mPresenter.onPreviousClicked();
        }

        @Override
        public void onStop() {
            if (mPlayer != null && getPlayWhenReady()) {
                setPlayWhenReady(false);
                mPresenter.onPauseClicked();
            }
            MobilePlaybackService.stop(MobilePlaybackActivity.this);
        }
    };

    /**
     * The screen stays on while a video plays (paused or ended: the device timeout again)
     */
    private void updateKeepScreenOn(boolean playing) {
        if (playing) {
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    // ------------------------------- Controls -------------------------------

    private void setControlsShown(boolean show) {
        mHandler.removeCallbacks(mHideControls);

        if (mIsShorts || isInPipMode()) {
            show = false;
        }

        boolean changed = mIsControlsShown != show;
        mIsControlsShown = show;
        mControls.setVisibility(show ? View.VISIBLE : View.GONE);
        mTimeBar.setThumbShown(show);

        if (show) {
            updatePlayPause();
            updateProgress();
            scheduleHideControls();
        }

        if (changed) {
            applyLayout();
            mPresenter.onControlsShown(show);
        }
    }

    private void scheduleHideControls() {
        mHandler.removeCallbacks(mHideControls);

        if (mIsControlsShown && isPlaying()) {
            mHandler.postDelayed(mHideControls, CONTROLS_HIDE_MS);
        }
    }

    private void togglePlayback() {
        if (mPlayer == null) {
            return;
        }

        if (getPlayWhenReady()) {
            mIsPausedByUser = true;
            setPlayWhenReady(false);
            mPresenter.onPauseClicked();
        } else {
            if (mPlayer.getPlaybackState() == Player.STATE_ENDED) {
                setPositionMs(0);
            }
            setPlayWhenReady(true);
            mPresenter.onPlayClicked();
        }

        updatePlayPause();
    }

    private void seekBy(long deltaMs) {
        if (mPlayer == null) {
            return;
        }

        long duration = getDurationMs();
        long position = Math.max(0, getPositionMs() + deltaMs);
        if (duration > 0) {
            position = Math.min(position, duration);
        }
        setPositionMs(position);
        mPresenter.onSeekPositionChanged(position);
        updateProgress();
    }

    private void showSeekHint(String text, boolean atStart) {
        mSeekHint.setText(text);
        android.widget.FrameLayout.LayoutParams lp = (android.widget.FrameLayout.LayoutParams) mSeekHint.getLayoutParams();
        lp.gravity = android.view.Gravity.CENTER_VERTICAL | (mIsShorts ? android.view.Gravity.CENTER_HORIZONTAL : (atStart ? android.view.Gravity.START : android.view.Gravity.END));
        lp.setMarginStart(dp(48));
        lp.setMarginEnd(dp(48));
        mSeekHint.setLayoutParams(lp);
        mSeekHint.setVisibility(View.VISIBLE);
        mHandler.removeCallbacks(mHideSeekHint);
        mHandler.postDelayed(mHideSeekHint, 700);
    }

    private void updatePlayPause() {
        boolean ended = mPlayer != null && mPlayer.getPlaybackState() == Player.STATE_ENDED;
        boolean playing = getPlayWhenReady() && !ended;
        mPlayPause.setImageResource(ended ? R.drawable.mobile_ic_replay_big : playing ? R.drawable.mobile_ic_pause_big : R.drawable.mobile_ic_play_arrow_big);
        mPlayPause.setContentDescription(getString(playing ? R.string.mobile_pause : R.string.mobile_play));
    }

    private void updateProgress() {
        if (mPlayer == null) {
            mTimeBar.setProgress(0, 0, 0);
            return;
        }

        long duration = Math.max(0, getDurationMs());
        long position = Math.max(0, getPositionMs());
        long buffered = mPlayer.getBufferedPosition();

        if (!mTimeBar.isScrubbing()) {
            mTimeBar.setProgress(position, buffered, duration);

            if (mIsControlsShown) {
                Video video = getVideo();
                boolean isLive = video != null && video.isLive;
                mTime.setText(isLive ? getString(R.string.mobile_live_badge) : String.format("%s / %s", formatTime(position), formatTime(duration)));
                if (!mTimeBar.isScrubbing()) {
                    updateChapterLabel(position);
                }
            }
        }
    }

    private static String formatTime(long ms) {
        long totalSec = Math.max(0, ms / 1000);
        long hours = totalSec / 3600;
        long minutes = (totalSec % 3600) / 60;
        long seconds = totalSec % 60;
        return hours > 0 ? String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds) : String.format(Locale.US, "%d:%02d", minutes, seconds);
    }

    private void clickButton(int buttonId) {
        // These need an account: explain it and offer to sign in (instead of "nothing here")
        boolean needsAccount = buttonId == R.id.action_thumbs_up || buttonId == R.id.action_thumbs_down
                || buttonId == R.id.action_playlist_add || buttonId == R.id.action_subscribe;

        if (needsAccount && !MobileUi.isSignedIn()) {
            MobileUi.requireSignIn(this, () -> { });
            return;
        }

        mPresenter.onButtonClicked(buttonId, getButtonState(buttonId));
        scheduleHideControls();
    }

    private boolean longClickButton(int buttonId) {
        mPresenter.onButtonLongClicked(buttonId, getButtonState(buttonId));
        return true;
    }

    private void showVideoMenu() {
        if (getVideo() != null) {
            VideoMenuPresenter.instance(this).showMenu(getVideo());
        }
    }

    // ------------------------------- Details and related videos -------------------------------

    private void bindDetails() {
        Video video = getVideo();

        if (mDetails == null) {
            return;
        }

        TextView title = mDetails.findViewById(R.id.mobile_watch_title);
        TextView meta = mDetails.findViewById(R.id.mobile_watch_meta);
        TextView description = mDetails.findViewById(R.id.mobile_watch_description);
        TextView author = mDetails.findViewById(R.id.mobile_watch_author);
        TextView subscribers = mDetails.findViewById(R.id.mobile_watch_subscribers);
        TextView subscribe = mDetails.findViewById(R.id.mobile_watch_subscribe);
        TextView like = mDetails.findViewById(R.id.mobile_watch_like);
        ImageButton dislike = mDetails.findViewById(R.id.mobile_watch_dislike);

        String titleText = video != null ? video.getTitleFull() : null;
        title.setText(titleText);
        title.setMaxLines(mIsDescriptionShown ? 10 : 2);
        mControlsTitle.setText(titleText);
        ((TextView) findViewById(R.id.mobile_shorts_title)).setText(titleText);

        CharSequence second = video != null ? video.getSecondTitleFull() : null;
        String moreText = getString(mIsDescriptionShown ? R.string.mobile_less : R.string.mobile_more);
        meta.setText(TextUtils.isEmpty(second) ? moreText : TextUtils.concat(second, "  ", moreText));

        boolean hasDescription = video != null && !TextUtils.isEmpty(video.description);
        description.setText(hasDescription ? video.description : null);
        description.setVisibility(mIsDescriptionShown && hasDescription ? View.VISIBLE : View.GONE);

        String authorText = video != null ? video.getAuthor() : null;
        author.setText(authorText);
        ((TextView) findViewById(R.id.mobile_shorts_channel)).setText(authorText != null ? "@" + authorText.replace(" ", "") : null);
        subscribers.setText(video != null ? video.subscriberCount : null);

        int subscribeState = getButtonState(R.id.action_subscribe);
        boolean isSubscribed = subscribeState == PlayerUI.BUTTON_ON;
        subscribe.setVisibility(subscribeState == PlayerUI.BUTTON_DISABLED ? View.GONE : View.VISIBLE);
        subscribe.setText(isSubscribed ? R.string.mobile_subscribed : R.string.mobile_subscribe);
        subscribe.setBackgroundResource(isSubscribed ? R.drawable.mobile_pill_bg : R.drawable.mobile_round_button_light);
        subscribe.setTextColor(ContextCompat.getColor(this, isSubscribed ? R.color.mobile_text : R.color.mobile_text_on_light));

        boolean isLiked = getButtonState(R.id.action_thumbs_up) == PlayerUI.BUTTON_ON;
        boolean isDisliked = getButtonState(R.id.action_thumbs_down) == PlayerUI.BUTTON_ON;
        String likeCount = video != null && !TextUtils.isEmpty(video.likeCount) ? video.likeCount : getString(R.string.mobile_like);
        like.setText(likeCount);
        like.setCompoundDrawablesWithIntrinsicBounds(isLiked ? R.drawable.mobile_ic_like_filled : R.drawable.mobile_ic_like, 0, 0, 0);
        dislike.setImageResource(isDisliked ? R.drawable.mobile_ic_dislike_filled : R.drawable.mobile_ic_dislike);

        TextView shortsLike = findViewById(R.id.mobile_shorts_like);
        shortsLike.setText(likeCount);
        shortsLike.setCompoundDrawablesWithIntrinsicBounds(0, isLiked ? R.drawable.mobile_ic_v_like_filled : R.drawable.mobile_ic_v_like, 0, 0);
        ((TextView) findViewById(R.id.mobile_shorts_dislike)).setCompoundDrawablesWithIntrinsicBounds(0,
                isDisliked ? R.drawable.mobile_ic_v_dislike_filled : R.drawable.mobile_ic_v_dislike, 0, 0);

        TextView speed = mDetails.findViewById(R.id.mobile_watch_speed);
        float speedValue = mPlayer != null ? getSpeed() : 1.0f;
        speed.setText(String.format("%s %sx", getString(R.string.mobile_speed), Helpers.formatFloat(speedValue)));

        TextView background = mDetails.findViewById(R.id.mobile_watch_background);
        background.setText(isBackgroundPlayEnabled() ? R.string.mobile_background_play_on : R.string.mobile_background_play_off);

        TextView repeat = mDetails.findViewById(R.id.mobile_watch_repeat);
        repeat.setSelected(getButtonState(R.id.action_repeat) == PlayerUI.BUTTON_ON);

        FormatItem videoFormat = mPlayer != null ? getVideoFormat() : null;
        TextView quality = mDetails.findViewById(R.id.mobile_watch_quality);
        String qualityLabel = videoFormat != null && videoFormat.getHeight() > 0 ? videoFormat.getHeight() + "p" : null;
        quality.setText(qualityLabel != null ? String.format("%s %s", getString(R.string.mobile_quality), qualityLabel) : getString(R.string.mobile_quality));
    }

    private void rebuildList() {
        List<MobileFeedAdapter.Item> items = new ArrayList<>();
        items.add(MobileFeedAdapter.Item.view());
        // The mix or playlist being played goes in its own bar and sheet, not in the related videos
        MobileFeed.Block playlist = findPlaylistBlock();
        bindPlaylistBar(playlist);
        mFeed.addItems(items, mFeed.getBlocks().size() > 1, playlist);
        mFeed.setItems(items);
    }

    /**
     * The shelf of the mix or playlist being played (most of its videos share the playlist of the current video)
     */
    private MobileFeed.Block findPlaylistBlock() {
        Video current = getVideo();

        if (current == null || !current.hasPlaylist()) {
            return null;
        }

        String playlistId = current.getPlaylistId();

        for (MobileFeed.Block block : mFeed.getBlocks()) {
            if (block.isShorts || block.videos.size() < 2) {
                continue;
            }
            int same = 0;
            for (Video video : block.videos) {
                if (playlistId.equals(video.getPlaylistId())) {
                    same++;
                }
            }
            if (same * 2 >= block.videos.size()) {
                return block;
            }
        }

        return null;
    }

    private boolean mHasPlaylistBar;

    private void bindPlaylistBar(MobileFeed.Block playlist) {
        View bar = findViewById(R.id.mobile_watch_playlist);
        mHasPlaylistBar = playlist != null && !mIsShorts;
        updatePlaylistBarVisibility();

        if (!mHasPlaylistBar) {
            return;
        }

        Video current = getVideo();
        List<Video> queue = playlistOrder(playlist.videos);
        int index = indexOf(queue, current);
        boolean mix = current != null && current.getPlaylistId() != null && current.getPlaylistId().startsWith("RD");
        CharSequence title = !TextUtils.isEmpty(playlist.title) ? playlist.title : getString(mix ? R.string.mobile_mix : R.string.mobile_playlist);

        ((ImageView) bar.findViewById(R.id.mobile_watch_playlist_icon)).setImageResource(mix ? R.drawable.mobile_ic_sec_live : R.drawable.mobile_ic_sec_playlists);
        Video next = index >= 0 && index + 1 < queue.size() ? queue.get(index + 1) : null;
        String position = index >= 0 ? (index + 1) + "/" + queue.size() : String.valueOf(queue.size());
        // "Up next: <title>" (bold label), then the mix and the position
        TextView nextView = bar.findViewById(R.id.mobile_watch_playlist_next);
        if (next != null) {
            String label = getString(R.string.mobile_up_next_label);
            android.text.SpannableStringBuilder text = new android.text.SpannableStringBuilder(label).append(' ').append(next.getTitle());
            text.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 0, label.length(), 0);
            nextView.setText(text);
        } else {
            nextView.setText(title);
        }
        ((TextView) bar.findViewById(R.id.mobile_watch_playlist_title)).setText(next != null ? title + " • " + position : position);

        bar.setOnClickListener(v -> MobilePlaylistSheet.show(this, title,
                mix ? getString(R.string.mobile_mix_subtitle, queue.size()) : getString(R.string.mobile_playlist_subtitle, queue.size()),
                new ArrayList<>(queue), current, isLandscape(), new MobilePlaylistSheet.Listener() {
                    @Override
                    public void onVideoPicked(Video video) {
                        mPresenter.onSuggestionItemClicked(video);
                    }

                    @Override
                    public void onRepeatClicked() {
                        clickButton(R.id.action_repeat);
                    }

                    @Override
                    public boolean isRepeatOn() {
                        return getButtonState(R.id.action_repeat) == PlayerUI.BUTTON_ON;
                    }

                    @Override
                    public boolean canReorder() {
                        return true;
                    }

                    @Override
                    public void onReordered(List<Video> videos) {
                        applyQueueOrder(playlist, videos);
                    }
                }));
    }

    /**
     * Fixed at the bottom of the watch page (not on full screen, shorts, small window); the related videos end above it
     */
    private void updatePlaylistBarVisibility() {
        View bar = findViewById(R.id.mobile_watch_playlist);
        if (bar == null) {
            return;
        }
        boolean show = mHasPlaylistBar && !mIsFullscreen && !mIsShorts && !isInPipMode();
        bar.setVisibility(show ? View.VISIBLE : View.GONE);
        int bottom = show ? dp(80) : dp(8);
        if (mList.getPaddingBottom() != bottom) {
            mList.setPadding(mList.getPaddingLeft(), mList.getPaddingTop(), mList.getPaddingRight(), bottom);
        }
    }

    // ------------------------------- Queue order (drag and drop in the playlist sheet) -------------------------------

    private String mQueuePlaylistId;
    private List<String> mQueueOrder;

    /**
     * The videos of the playlist in the order chosen by the user (drag and drop), or as they come
     */
    private List<Video> playlistOrder(List<Video> videos) {
        Video current = getVideo();
        if (mQueueOrder == null || current == null || !TextUtils.equals(mQueuePlaylistId, current.getPlaylistId())) {
            return videos;
        }
        List<Video> ordered = new ArrayList<>();
        java.util.Map<String, Video> byId = new java.util.HashMap<>();
        for (Video video : videos) {
            byId.put(video.videoId, video);
        }
        for (String id : mQueueOrder) {
            Video video = byId.remove(id);
            if (video != null) {
                ordered.add(video);
            }
        }
        for (Video video : videos) {
            if (byId.containsKey(video.videoId)) {
                ordered.add(video); // new ones at the end
            }
        }
        return ordered;
    }

    /**
     * The new order plays: the videos after the current one go to the play queue (it comes first for "next")
     */
    private void applyQueueOrder(MobileFeed.Block playlist, List<Video> videos) {
        Video current = getVideo();
        if (current == null) {
            return;
        }
        mQueuePlaylistId = current.getPlaylistId();
        mQueueOrder = new ArrayList<>();
        for (Video video : videos) {
            mQueueOrder.add(video.videoId);
        }

        com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist queue =
                com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist.instance();
        queue.clear();
        queue.addAll(videos);
        for (Video video : videos) {
            if (video.videoId != null && video.videoId.equals(current.videoId)) {
                queue.setCurrent(video);
                break;
            }
        }
        bindPlaylistBar(playlist);
    }

    private static int indexOf(List<Video> videos, Video video) {
        if (video == null) {
            return -1;
        }
        for (int i = 0; i < videos.size(); i++) {
            Video item = videos.get(i);
            if (item.videoId != null && item.videoId.equals(video.videoId)) {
                return i;
            }
        }
        return -1;
    }

    private void setShorts(boolean isShorts) {
        if (mIsShorts != isShorts) {
            mIsShorts = isShorts;
            showControls(false);
            applyLayout();
        }
    }

    // ------------------------------- Player engine (as in the TV player) -------------------------------

    private void initializePlayer() {
        if (mPlayer != null) {
            Log.d(TAG, "Skip player initialization.");
            return;
        }

        createPlayer();
        createMediaSession();
        createSubtitleManager();

        mPresenter.setView(this); // replaced by the embed player?
        mPresenter.onEngineInitialized();
    }

    private void createPlayer() {
        DefaultTrackSelector trackSelector = new RestoreTrackSelector(new AdaptiveTrackSelection.Factory());
        mExoPlayerController.setTrackSelector(trackSelector);

        DefaultRenderersFactory renderersFactory = new CustomOverridesRenderersFactory(this);
        mPlayer = mPlayerInitializer.createPlayer(this, renderersFactory, trackSelector);

        mExoPlayerController.setPlayer(mPlayer);
        mExoPlayerController.setPlayerView(new com.liskovsoft.smartyoutubetv2.common.exoplayer.controller.PlayerView() {
            @Override
            public void setQualityInfo(String info) {
                bindDetails();
            }

            @Override
            public void setVideo(Video video) {
                bindDetails();
            }
        });

        mPlayerView.setPlayer(mPlayer);
        mPlayer.addListener(new Player.EventListener() {
            @Override
            public void onPlayerStateChanged(boolean playWhenReady, int playbackState) {
                mBuffering.setVisibility(playbackState == Player.STATE_BUFFERING ? View.VISIBLE : View.GONE);

                // A video opened from the app starts right away, like the YouTube app (unless paused by the user)
                if (playbackState == Player.STATE_READY && mIsAutoplayPending) {
                    mIsAutoplayPending = false;
                    if (!playWhenReady && !mIsPausedByUser && !isEngineBlocked()) {
                        setPlayWhenReady(true);
                        playWhenReady = true;
                    }
                }

                if (playbackState == Player.STATE_READY && playWhenReady) {
                    mThumb.setVisibility(View.GONE); // the first frame callback isn't reliable on every device
                }

                updatePlayPause();
                updatePlaybackService();
                updateAutoPip();
                updateKeepScreenOn(playWhenReady && playbackState != Player.STATE_ENDED && playbackState != Player.STATE_IDLE);

                if (playbackState == Player.STATE_ENDED) {
                    showControls(true);
                } else if (playWhenReady) {
                    scheduleHideControls();
                } else if (mIsControlsShown) {
                    mHandler.removeCallbacks(mHideControls);
                }
            }
        });
        mPlayer.addVideoListener(new VideoListener() {
            @Override
            public void onRenderedFirstFrame() {
                mThumb.setVisibility(View.GONE);
            }

            @Override
            public void onVideoSizeChanged(int width, int height, int unappliedRotationDegrees, float pixelWidthHeightRatio) {
                if (width <= 0 || height <= 0) {
                    return;
                }
                boolean rotated = unappliedRotationDegrees == 90 || unappliedRotationDegrees == 270;
                float ratio = rotated ? (float) height / (width * pixelWidthHeightRatio) : width * pixelWidthHeightRatio / height;
                setVideoRatio(ratio);
            }
        });
    }

    private void createMediaSession() {
        if (Build.VERSION.SDK_INT <= 19) {
            // Fix Android 4.4 bug: java.lang.IllegalArgumentException: MediaButtonReceiver component may not be null
            return;
        }

        // NOTE: No way to disable only a notifications. We need to disable the media session instead.
        boolean disableNotifications = getPlayerTweaksData().isPlaybackNotificationsDisabled();
        mMediaSession = new MediaSessionCompat(getApplicationContext(), getPackageName());
        mMediaSession.setActive(!disableNotifications);
        mMediaSessionConnector = new MediaSessionConnector(mMediaSession);

        try {
            mMediaSessionConnector.setPlayer(mPlayer);
        } catch (NoSuchMethodError e) {
            // Android 9, Sony
            return;
        }

        mMediaSessionConnector.setMediaMetadataProvider(player -> {
            Video video = getVideo();

            if (video == null) {
                return null;
            }

            MediaMetadataCompat.Builder metadataBuilder = new MediaMetadataCompat.Builder();

            metadataBuilder.putString(MediaMetadataCompat.METADATA_KEY_MEDIA_ID, video.videoId);
            metadataBuilder.putString(MediaMetadataCompat.METADATA_KEY_TITLE, video.getTitleFull());
            metadataBuilder.putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_TITLE, video.getTitleFull());
            metadataBuilder.putString(MediaMetadataCompat.METADATA_KEY_ARTIST, video.getAuthor());
            metadataBuilder.putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_SUBTITLE, Helpers.toString(video.getSecondTitleFull()));
            metadataBuilder.putString(MediaMetadataCompat.METADATA_KEY_ALBUM_ART_URI, video.getCardImageUrl());
            metadataBuilder.putLong(MediaMetadataCompat.METADATA_KEY_DURATION, getDurationMs());

            return metadataBuilder.build();
        });

        mMediaSessionConnector.setQueueNavigator(new BackboneQueueNavigator() {
            @Override
            public long getSupportedQueueNavigatorActions(Player player) {
                return PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS | PlaybackStateCompat.ACTION_SKIP_TO_NEXT;
            }

            @Override
            public void onSkipToPrevious(Player player, ControlDispatcher controlDispatcher) {
                mPresenter.onPreviousClicked();
            }

            @Override
            public void onSkipToNext(Player player, ControlDispatcher controlDispatcher) {
                mPresenter.onNextClicked();
            }
        });

        // Fix exoplayer pause when switching AFR
        mMediaSessionConnector.setControlDispatcher(new DefaultControlDispatcher() {
            @Override
            public boolean dispatchSetPlayWhenReady(Player player, boolean playWhenReady) {
                if (System.currentTimeMillis() - getPlayerData().getAfrSwitchTimeMs() < 5_000) {
                    return false;
                }

                return super.dispatchSetPlayWhenReady(player, playWhenReady);
            }
        });
    }

    private void createSubtitleManager() {
        if (mSubtitleManager == null && mPlayerView.getSubtitleView() != null) {
            mSubtitleManager = new SubtitleManager(mPlayerView.getSubtitleView());
        }

        if (mSubtitleManager != null && mPlayer != null && mPlayer.getTextComponent() != null) {
            mPlayer.getTextComponent().addTextOutput(mSubtitleManager);
        }
    }

    /**
     * Release the engine unless it plays in the background
     */
    private void maybeReleasePlayer() {
        if (isEngineBlocked()) {
            Log.d(TAG, "releasePlayer: Playback activity is blocked. Exiting...");
            return;
        }

        releasePlayer();
    }

    private void releasePlayer() {
        if (mPlayer == null) {
            return;
        }

        updateKeepScreenOn(false);

        MobilePlaybackService.stop(this);

        Log.d(TAG, "releasePlayer: Start releasing player engine...");
        mPresenter.onEngineReleased();

        if (mMediaSessionConnector != null) {
            mMediaSessionConnector.setPlayer(null);
            mMediaSessionConnector.setControlDispatcher(null);
            mMediaSessionConnector.setMediaMetadataProvider(null);
            mMediaSessionConnector.setQueueNavigator(null);
            mMediaSessionConnector = null;
        }
        if (mMediaSession != null) {
            mMediaSession.setActive(false);
            mMediaSession.release();
            mMediaSession = null;
        }
        if (mSubtitleManager != null && mPlayer.getTextComponent() != null) {
            mPlayer.getTextComponent().removeTextOutput(mSubtitleManager);
        }

        mPlayerView.setPlayer(null);
        mPlayerInitializer.release();
        // Fix access calls when player isn't initialized
        mExoPlayerController.release();
        mPlayer = null;
    }

    // ------------------------------- PlayerEngine -------------------------------

    @Override
    public void openSabr(MediaItemFormatInfo formatInfo) {
        mExoPlayerController.openSabr(formatInfo);
    }

    @Override
    public void openDash(MediaItemFormatInfo formatInfo) {
        mExoPlayerController.openDash(formatInfo);
    }

    @Override
    public void openDash(InputStream dashManifest) {
        mExoPlayerController.openDash(dashManifest);
    }

    @Override
    public void openDashUrl(String dashManifestUrl) {
        mExoPlayerController.openDashUrl(dashManifestUrl);
    }

    @Override
    public void openHlsUrl(String hlsPlaylistUrl) {
        mExoPlayerController.openHlsUrl(hlsPlaylistUrl);
    }

    @Override
    public void openUrlList(List<String> urlList) {
        mExoPlayerController.openUrlList(urlList);
    }

    @Override
    public void openMerged(MediaItemFormatInfo formatInfo, String hlsPlaylistUrl) {
        mExoPlayerController.openMerged(formatInfo, hlsPlaylistUrl);
    }

    @Override
    public void openMerged(InputStream dashManifest, String hlsPlaylistUrl) {
        mExoPlayerController.openMerged(dashManifest, hlsPlaylistUrl);
    }

    @Override
    public long getPositionMs() {
        return mExoPlayerController.getPositionMs();
    }

    @Override
    public void setPositionMs(long positionMs) {
        mExoPlayerController.setPositionMs(positionMs);
    }

    @Override
    public long getDurationMs() {
        return mExoPlayerController.getDurationMs();
    }

    @Override
    public void setPlayWhenReady(boolean play) {
        mExoPlayerController.setPlayWhenReady(play);
        updatePlayPause();
    }

    @Override
    public boolean getPlayWhenReady() {
        return mExoPlayerController.getPlayWhenReady();
    }

    @Override
    public boolean isPlaying() {
        return mExoPlayerController.isPlaying();
    }

    @Override
    public boolean isLoading() {
        return mExoPlayerController.isLoading();
    }

    @Override
    public List<FormatItem> getVideoFormats() {
        return mExoPlayerController.getVideoFormats();
    }

    @Override
    public List<FormatItem> getAudioFormats() {
        return mExoPlayerController.getAudioFormats();
    }

    @Override
    public List<FormatItem> getSubtitleFormats() {
        return mExoPlayerController.getSubtitleFormats();
    }

    @Override
    public void setFormat(FormatItem option) {
        mExoPlayerController.selectFormat(option);
    }

    @Override
    public FormatItem getVideoFormat() {
        return mExoPlayerController.getVideoFormat();
    }

    @Override
    public FormatItem getAudioFormat() {
        return mExoPlayerController.getAudioFormat();
    }

    @Override
    public FormatItem getSubtitleFormat() {
        return mExoPlayerController.getSubtitleFormat();
    }

    @Override
    public boolean isEngineInitialized() {
        return mPlayer != null;
    }

    @Override
    public void restartEngine() {
        if (isDestroyed()) {
            Log.e(TAG, "Can't restart engine. Seems that player activity is being destroyed.");
            return;
        }

        releasePlayer();
        initializePlayer();
    }

    @Override
    public void reloadPlayback() {
        if (mPlayer != null) {
            mPresenter.onEngineReleased();
            mPresenter.onEngineInitialized();
        }
    }

    @Override
    public void blockEngine(boolean block) {
        mIsEngineBlocked = block;
    }

    @Override
    public boolean isEngineBlocked() {
        return mIsEngineBlocked;
    }

    @Override
    public boolean isInPIPMode() {
        return isInPipMode();
    }

    @Override
    public boolean containsMedia() {
        return mExoPlayerController.containsMedia();
    }

    @Override
    public void setSpeed(float speed) {
        mExoPlayerController.setSpeed(speed);
        // NOTE: Real speed isn't changed immediately, so use supplied speed data
        setButtonState(R.id.action_video_speed, speed != 1.0f ? PlayerUI.BUTTON_ON : PlayerUI.BUTTON_OFF);
        TextView speedView = mDetails.findViewById(R.id.mobile_watch_speed);
        speedView.setText(String.format("%s %sx", getString(R.string.mobile_speed), Helpers.formatFloat(speed)));
    }

    @Override
    public float getSpeed() {
        return mExoPlayerController.getSpeed();
    }

    @Override
    public void setPitch(float pitch) {
        mExoPlayerController.setPitch(pitch);
    }

    @Override
    public float getPitch() {
        return mExoPlayerController.getPitch();
    }

    @Override
    public void setVolume(float volume) {
        mExoPlayerController.setVolume(volume);
    }

    @Override
    public float getVolume() {
        return mExoPlayerController.getVolume();
    }

    @Override
    public void setResizeMode(int mode) {
        mResizeMode = mode;
        applyLayout();
    }

    @Override
    public int getResizeMode() {
        return mResizeMode;
    }

    @Override
    public void setZoomPercents(int percents) {
        // Pinch the video: not supported on the phone player yet
    }

    @Override
    public void setAspectRatio(float ratio) {
        // The video keeps its own aspect ratio on the phone player
    }

    @Override
    public void setRotationAngle(int angle) {
        mPlayerView.setRotation(angle);
    }

    @Override
    public void setVideoFlipEnabled(boolean enabled) {
        mPlayerView.setScaleX(enabled ? -1 : 1);
    }

    @Override
    public void setVideoGravity(int gravity) {
        // Centered on the phone player
    }

    @Override
    public Throwable getUnthrownError() {
        return mExoPlayerController.getUnthrownError();
    }

    // ------------------------------- PlayerUI -------------------------------

    @Override
    public void updateSuggestions(VideoGroup group) {
        if (group == null || (group.isEmpty() && group.getAction() != VideoGroup.ACTION_REPLACE)) {
            return;
        }

        // Chapters: on the time bar and in their own sheet, not as a list under the video
        if (!group.isEmpty() && group.getVideos().get(0).isChapter) {
            setChapters(group.getVideos());
            return;
        }

        mFeed.apply(group);
        rebuildList();
    }

    @Override
    public void removeSuggestions(VideoGroup group) {
        if (group == null) {
            return;
        }

        MobileFeed.Block block = mFeed.findBlock(group.getId());

        if (block != null) {
            block.videos.removeAll(group.getVideos());

            if (block.videos.isEmpty()) {
                mFeed.removeBlock(group.getId());
            }

            rebuildList();
        }
    }

    @Override
    public int getSuggestionsIndex(VideoGroup group) {
        List<MobileFeed.Block> blocks = mFeed.getBlocks();

        for (int i = 0; i < blocks.size(); i++) {
            if (blocks.get(i).id == group.getId()) {
                return i;
            }
        }

        return -1;
    }

    @Override
    public VideoGroup getSuggestionsByIndex(int index) {
        if (getVideo() == null || !getVideo().hasVideo()) {
            return null;
        }

        List<MobileFeed.Block> blocks = mFeed.getBlocks();

        return index >= 0 && index < blocks.size() ? VideoGroup.from(new ArrayList<>(blocks.get(index).videos)) : null;
    }

    @Override
    public void focusSuggestedItem(int index) {
        // Touch UI: nothing to focus
    }

    @Override
    public void focusSuggestedItem(Video video) {
        // Touch UI: nothing to focus
    }

    @Override
    public void resetSuggestedPosition() {
        mList.scrollToPosition(0);
    }

    @Override
    public boolean isSuggestionsEmpty() {
        return mFeed.isEmpty();
    }

    @Override
    public void clearSuggestions() {
        setChapters(null);
        mFeed.clear();
        rebuildList();
    }

    @Override
    public void showOverlay(boolean show) {
        showControls(show);
    }

    @Override
    public boolean isOverlayShown() {
        return mIsControlsShown;
    }

    @Override
    public void showSuggestions(boolean show) {
        // The related videos are always below the player
        showControls(show);
    }

    @Override
    public boolean isSuggestionsShown() {
        return false;
    }

    @Override
    public void showControls(boolean show) {
        setControlsShown(show);
    }

    @Override
    public boolean isControlsShown() {
        return mIsControlsShown;
    }

    @Override
    public int getButtonState(int buttonId) {
        return mButtonStates.get(buttonId, PlayerUI.BUTTON_OFF);
    }

    @Override
    public void setButtonState(int buttonId, int buttonState) {
        mButtonStates.put(buttonId, buttonState);
        bindDetails();
    }

    @Override
    public void setChannelIcon(String iconUrl) {
        ImageView avatar = mDetails.findViewById(R.id.mobile_watch_avatar);
        Video video = getVideo();
        if (video != null) {
            MobileUi.putChannelIcon(video.channelId, iconUrl);
        }

        if (TextUtils.isEmpty(iconUrl)) {
            avatar.setImageDrawable(null);
            return;
        }

        Glide.with(this)
                .load(iconUrl)
                .apply(RequestOptions.circleCropTransform())
                .into(avatar);
    }

    @Override
    public void setSeekPreviewTitle(String title) {
        // No seek preview on the phone player
    }

    @Override
    public void setNextTitle(Video nextVideo) {
        // The next video is the first related video
    }

    @Override
    public void showDebugInfo(boolean show) {
        // Not available on the phone player
    }

    @Override
    public void showSubtitles(boolean show) {
        createSubtitleManager();

        if (mSubtitleManager != null) {
            mSubtitleManager.show(show);
        }
    }

    @Override
    public void loadStoryboard() {
        // No seek preview on the phone player
    }

    @Override
    public void setTitle(String title) {
        ((TextView) mDetails.findViewById(R.id.mobile_watch_title)).setText(title);
        mControlsTitle.setText(title);
    }

    @Override
    public void showProgressBar(boolean show) {
        // Fix interrupted progress (by suggestions, etc). The video player can handle these states correctly.
        if (mExoPlayerController.isLoading() || mExoPlayerController.isBuffering()) {
            return;
        }

        mBuffering.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    @Override
    public void setSeekBarSegments(List<SeekBarSegment> segments) {
        // The chapter marks (thin black lines) are drawn as gaps by the time bar itself
        List<SeekBarSegment> result = null;
        if (segments != null) {
            result = new ArrayList<>();
            for (SeekBarSegment segment : segments) {
                boolean chapterMark = segment.color == 0xFF000000 && segment.endProgress - segment.startProgress < 0.002f;
                if (!chapterMark) {
                    result.add(segment);
                }
            }
        }
        mTimeBar.setSegments(result);
    }

    // ------------------------------- Chapters -------------------------------

    private TextView mChapterLabel;
    private List<Video> mChapters;

    private void setChapters(List<Video> chapters) {
        mChapters = chapters != null && !chapters.isEmpty() ? new ArrayList<>(chapters) : null;
        List<Long> starts = new ArrayList<>();
        if (mChapters != null) {
            for (Video chapter : mChapters) {
                starts.add(chapter.startTimeMs);
            }
        }
        mTimeBar.setChapters(starts);
        updateChapterLabel(mPlayer != null ? getPositionMs() : 0);
    }

    private Video getChapterAt(long positionMs) {
        Video result = null;
        if (mChapters != null) {
            for (Video chapter : mChapters) {
                if (chapter.startTimeMs <= positionMs) {
                    result = chapter;
                }
            }
        }
        return result;
    }

    private void updateChapterLabel(long positionMs) {
        if (mChapterLabel == null) {
            return;
        }
        Video chapter = getChapterAt(positionMs);
        if (chapter == null || chapter.getTitle() == null) {
            mChapterLabel.setVisibility(View.INVISIBLE);
            return;
        }
        mChapterLabel.setVisibility(View.VISIBLE);
        if (!TextUtils.equals(mChapterLabel.getText(), chapter.getTitle())) {
            mChapterLabel.setText(chapter.getTitle());
        }
    }

    /**
     * The chapters of the video ("In this video"): tap one to go to it
     */
    private void showChaptersSheet() {
        if (mChapters == null) {
            return;
        }
        Video current = getChapterAt(getPositionMs());
        MobilePlaylistSheet.show(this, getString(R.string.mobile_chapters), getVideo() != null ? getVideo().getTitle() : null,
                new ArrayList<>(mChapters), current, isLandscape(), new MobilePlaylistSheet.Listener() {
                    @Override
                    public void onVideoPicked(Video video) {
                        setPositionMs(video.startTimeMs);
                        updateChapterLabel(video.startTimeMs);
                    }

                    @Override
                    public void onRepeatClicked() {
                    }

                    @Override
                    public boolean isRepeatOn() {
                        return false;
                    }

                    @Override
                    public boolean hasRepeat() {
                        return false;
                    }
                });
    }

    @Override
    public void updateEndingTime() {
        // Not shown on the phone player
    }

    @Override
    public void setChatReceiver(ChatReceiver chatReceiver) {
        // Live chat isn't shown on the phone player yet
    }

    // ------------------------------- PlayerManager -------------------------------

    @Override
    public void setVideo(Video video) {
        Video previous = getVideo();
        if (video != null && (previous == null || !TextUtils.equals(previous.videoId, video.videoId))) {
            mIsAutoplayPending = true;
            mIsPausedByUser = false;
        }

        mExoPlayerController.setVideo(video);

        if (video != null) {
            setShorts(video.isShorts);
        }

        mIsDescriptionShown = false;
        bindDetails();
        mList.scrollToPosition(0);
    }

    @Override
    public Video getVideo() {
        return mExoPlayerController != null ? mExoPlayerController.getVideo() : null;
    }

    @Override
    public void showBackground(String url) {
        if (TextUtils.isEmpty(url)) {
            return;
        }

        mThumb.setVisibility(View.VISIBLE);
        Glide.with(this).load(url).into(mThumb);
    }

    @Override
    public void showBackgroundColor(int colorResId) {
        mThumb.setVisibility(View.VISIBLE);
        mThumb.setImageDrawable(null);
        mThumb.setBackgroundColor(ContextCompat.getColor(this, colorResId));
    }

    @Override
    public void resetPlayerState() {
        mExoPlayerController.resetPlayerState();
        // Hide last frame of the previous video
        Video video = getVideo();
        showBackgroundColor(R.color.player_background);
        if (video != null) {
            showBackground(video.getCardImageUrl());
        }
        setSeekBarSegments(null);
        mTimeBar.setProgress(0, 0, 0);
    }

    @Override
    public boolean isEmbed() {
        return false;
    }

    // ------------------------------- Related videos callbacks -------------------------------

    @Override
    public void onVideoClicked(Video video) {
        mPresenter.onSuggestionItemClicked(video);
    }

    @Override
    public void onVideoLongClicked(Video video) {
        mPresenter.onSuggestionItemLongClicked(video);
    }

    @Override
    public void onSettingClicked(SettingsItem item) {
        if (item.onClick != null) {
            item.onClick.run();
        }
    }

    @Override
    public void onSwitchAccountClicked() {
    }

    @Override
    public void onSettingsClicked() {
    }

    @Override
    public Account getAccount() {
        return null;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
