package com.liskovsoft.smartyoutubetv2.tv.ui.mobile;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.SeekBarSegment;

import java.util.List;

/**
 * Mobile build: the red progress line of the player, like the YouTube app.<br/>
 * Thin line at the bottom of the player, sponsor segments, a thumb while the controls are shown, drag to seek.<br/>
 * Videos with chapters: the line is cut in parts (a gap at each chapter), the part under the finger gets thicker,
 * and dragging near a chapter start stops on it (with a light tick), like the YouTube app.
 */
public class MobileTimeBar extends View {
    private static final int COLOR_TRACK = 0x4DFFFFFF;
    private static final int COLOR_BUFFERED = 0x80FFFFFF;
    private static final int COLOR_PLAYED = 0xFFFF0033;
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float mDensity;
    private long mDurationMs;
    private long mPositionMs;
    private long mBufferedMs;
    private long mScrubPositionMs = -1;
    private boolean mIsThumbShown;
    private List<SeekBarSegment> mSegments;
    private long[] mChapters; // start times (ms), sorted, without 0
    private long mSnappedChapter = -1;
    private Listener mListener;

    public interface Listener {
        void onScrubStart();
        void onScrubMove(long positionMs);
        void onScrubStop(long positionMs);
    }

    public MobileTimeBar(Context context) {
        this(context, null);
    }

    public MobileTimeBar(Context context, AttributeSet attrs) {
        super(context, attrs);
        mDensity = context.getResources().getDisplayMetrics().density;
    }

    public void setListener(Listener listener) {
        mListener = listener;
    }

    public void setProgress(long positionMs, long bufferedMs, long durationMs) {
        mPositionMs = positionMs;
        mBufferedMs = bufferedMs;
        mDurationMs = durationMs;
        invalidate();
    }

    public void setSegments(List<SeekBarSegment> segments) {
        mSegments = segments;
        invalidate();
    }

    /**
     * Chapter start times (ms); null or empty: one plain line
     */
    public void setChapters(List<Long> startTimesMs) {
        if (startTimesMs == null || startTimesMs.isEmpty()) {
            mChapters = null;
        } else {
            java.util.List<Long> starts = new java.util.ArrayList<>();
            for (Long start : startTimesMs) {
                if (start != null && start > 0) {
                    starts.add(start);
                }
            }
            java.util.Collections.sort(starts);
            mChapters = new long[starts.size()];
            for (int i = 0; i < starts.size(); i++) {
                mChapters[i] = starts.get(i);
            }
        }
        invalidate();
    }

    public void setThumbShown(boolean shown) {
        if (mIsThumbShown != shown) {
            mIsThumbShown = shown;
            invalidate();
        }
    }

    public boolean isScrubbing() {
        return mScrubPositionMs >= 0;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float width = getWidth();
        float lineHeight = (isScrubbing() ? 5 : 3) * mDensity;
        float bottom = getHeight() - (mIsThumbShown ? getHeight() / 2f - lineHeight / 2 : 0);
        float top = bottom - lineHeight;

        long position = isScrubbing() ? mScrubPositionMs : mPositionMs;
        float playedX = width * fraction(position);

        if (mDurationMs <= 0 || mChapters == null || mChapters.length == 0) {
            mPaint.setColor(COLOR_TRACK);
            canvas.drawRect(0, top, width, bottom, mPaint);
            if (mDurationMs <= 0) {
                return;
            }
            mPaint.setColor(COLOR_BUFFERED);
            canvas.drawRect(0, top, width * fraction(mBufferedMs), bottom, mPaint);
            mPaint.setColor(COLOR_PLAYED);
            canvas.drawRect(0, top, playedX, bottom, mPaint);
        } else {
            // One part per chapter, a small gap between them; the part being dragged is thicker
            float gap = 2 * mDensity;
            float bufferedX = width * fraction(mBufferedMs);
            for (int i = 0; i <= mChapters.length; i++) {
                float start = i == 0 ? 0 : width * fraction(mChapters[i - 1]) + gap / 2;
                float end = i == mChapters.length ? width : width * fraction(mChapters[i]) - gap / 2;
                if (end <= start) {
                    continue;
                }
                boolean active = isScrubbing() && playedX >= start - gap && playedX <= end + gap;
                float extra = active ? 2 * mDensity : 0;
                float partTop = top - extra;
                float partBottom = bottom + extra / 2;
                mPaint.setColor(COLOR_TRACK);
                canvas.drawRect(start, partTop, end, partBottom, mPaint);
                if (bufferedX > start) {
                    mPaint.setColor(COLOR_BUFFERED);
                    canvas.drawRect(start, partTop, Math.min(end, bufferedX), partBottom, mPaint);
                }
                if (playedX > start) {
                    mPaint.setColor(COLOR_PLAYED);
                    canvas.drawRect(start, partTop, Math.min(end, playedX), partBottom, mPaint);
                }
            }
        }

        if (mSegments != null) {
            for (SeekBarSegment segment : mSegments) {
                mPaint.setColor(segment.color);
                canvas.drawRect(width * segment.startProgress, top, width * segment.endProgress, bottom, mPaint);
            }
        }

        if (mIsThumbShown || isScrubbing()) {
            mPaint.setColor(COLOR_PLAYED);
            canvas.drawCircle(playedX, (top + bottom) / 2, (isScrubbing() ? 9 : 6) * mDensity, mPaint);
        }
    }

    /**
     * Near a chapter start (12dp): stop on it, with a tick the first time
     */
    private long snap(long position) {
        if (mChapters == null || mDurationMs <= 0 || getWidth() == 0) {
            return position;
        }
        long threshold = (long) (mDurationMs * (12 * mDensity / getWidth()));
        for (long start : mChapters) {
            if (Math.abs(position - start) <= threshold) {
                if (mSnappedChapter != start) {
                    mSnappedChapter = start;
                    performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                }
                return start;
            }
        }
        mSnappedChapter = -1;
        return position;
    }

    private float fraction(long ms) {
        return mDurationMs > 0 ? Math.max(0, Math.min(1, (float) ms / mDurationMs)) : 0;
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (mDurationMs <= 0 || !isEnabled()) {
            return false;
        }

        long position = snap((long) (mDurationMs * Math.max(0, Math.min(1, event.getX() / getWidth()))));

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                mScrubPositionMs = position;
                if (mListener != null) {
                    mListener.onScrubStart();
                    mListener.onScrubMove(position);
                }
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                mScrubPositionMs = position;
                if (mListener != null) {
                    mListener.onScrubMove(position);
                }
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                mScrubPositionMs = -1;
                mPositionMs = position;
                if (mListener != null) {
                    mListener.onScrubStop(position);
                }
                invalidate();
                return true;
        }

        return super.onTouchEvent(event);
    }
}
