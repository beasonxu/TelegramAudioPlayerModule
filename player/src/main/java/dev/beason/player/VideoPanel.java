// SPDX-License-Identifier: GPL-2.0-or-later
package dev.beason.player;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.os.Bundle;
import android.widget.*;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import java.util.Locale;

/** Standalone PhotoViewer-style video surface. Use release() when the owning lifecycle ends. */
public final class VideoPanel extends FrameLayout {
    public interface Host {
        void close();
        void setFullscreen(boolean fullscreen);
    }
    private final ExoPlayer player;
    private final SurfaceView surface;
    private final View touch, forwardLayer;
    private final VideoForwardDrawable forward;
    private final FrameLayout overlays;
    private final LinearLayout top, bar;
    private final TelegramSeekBar seek;
    private final TextView title, clock, overlayHint;
    private final TelegramControls.Speed speed;
    private final ImageView fullscreenButton, settings, more;
    private PopupWindow menu;
    private final ImageView play;
    private final ProgressBar buffering;
    private final TextView errorButton;
    private final Host host;
    private static final int ACTION_BACK_10 = 0x01012001, ACTION_FORWARD_10 = 0x01012002;
    private boolean hidden, dragging, fullscreen, holding, released, muted;
    private float savedSpeed = 1f, aspect = 16f/9f;
    private final Runnable hide = () -> { if (!dragging && !holding && playerPlaying()) controls(false); };
    private final Runnable pulse = new Runnable() {
        @Override public void run() { renderTime(); if (!released && isAttachedToWindow()) postDelayed(this, 220); }
    };

    public VideoPanel(Context context, Host host) {
        super(context);
        this.host = host;
        setBackgroundColor(Color.BLACK);
        player = new ExoPlayer.Builder(context.getApplicationContext()).build();
        player.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true);
        player.setHandleAudioBecomingNoisy(true);
        surface = new SurfaceView(context);
        surface.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(surface,new LayoutParams(-1,-1,Gravity.CENTER));
        player.setVideoSurfaceView(surface);

        overlays = new FrameLayout(context);
        addView(overlays, new LayoutParams(-1,-1));
        touch = new View(context);
        touch.setContentDescription("显示或隐藏视频控件");
        touch.setOnClickListener(v -> controls(hidden));
        touch.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View v, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(v,info);
                if (player.isCurrentMediaItemSeekable()) {
                    info.addAction(new AccessibilityNodeInfo.AccessibilityAction(ACTION_BACK_10,"后退 10 秒"));
                    info.addAction(new AccessibilityNodeInfo.AccessibilityAction(ACTION_FORWARD_10,"快进 10 秒"));
                }
            }
            @Override public boolean performAccessibilityAction(View v,int action,Bundle args) {
                if (action == ACTION_BACK_10 || action == ACTION_FORWARD_10) {
                    if (!player.isCurrentMediaItemSeekable()) return false;
                    jump(action == ACTION_BACK_10 ? -10_000 : 10_000);
                    return true;
                }
                return super.performAccessibilityAction(v,action,args);
            }
        });
        overlays.addView(touch,new LayoutParams(-1,-1));
        GestureDetector gestures = new GestureDetector(context,new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }
            @Override public boolean onSingleTapConfirmed(MotionEvent e) { return touch.performClick(); }
            @Override public boolean onDoubleTap(MotionEvent e) {
                float relative = e.getX() / Math.max(1, getWidth());
                if (relative >= 1f/3f && relative < 2f/3f) controls(hidden);
                else jump(relative < 1f/3f ? -10_000 : 10_000);
                return true;
            }
            @Override public void onLongPress(MotionEvent e) {
                if (playerPlaying() && !holding) {
                    holding = true; savedSpeed = player.getPlaybackParameters().speed;
                    player.setPlaybackSpeed(2f); overlayHint.setText("2×"); overlayHint.setVisibility(VISIBLE);
                    removeCallbacks(hide);
                }
            }
        });
        touch.setOnTouchListener((view,e) -> {
            gestures.onTouchEvent(e);
            if (holding && (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL)) endHold();
            return true;
        });

        forwardLayer = new View(context);
        forwardLayer.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        forwardLayer.setVisibility(INVISIBLE);
        forward = new VideoForwardDrawable(context,false);
        forward.setOneShootAnimation(true);
        forward.setDelegate(new VideoForwardDrawable.VideoForwardDrawableDelegate() {
            @Override public void onAnimationEnd() { forwardLayer.setVisibility(INVISIBLE); }
            @Override public void invalidate() { forwardLayer.postInvalidateOnAnimation(); }
        });
        forwardLayer.setBackground(forward); overlays.addView(forwardLayer,new LayoutParams(-1,-1,Gravity.CENTER));

        // PhotoViewer's legacy action bar: ic_ab_back, video_settings, media_more.
        top = row();
        top.setBackgroundColor(0x7F000000);
        ImageView back = headerIcon(R.drawable.tg_ic_ab_back,"关闭视频");
        back.setOnClickListener(v -> host.close());
        top.addView(back,new LinearLayout.LayoutParams(dp(54),-1));
        title = text("",18);
        title.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        title.setSingleLine(true); title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        top.addView(title,new LinearLayout.LayoutParams(0,-1,1));
        settings = headerIcon(R.drawable.tg_video_settings,"视频设置");
        settings.setOnClickListener(v -> settingsMenu());
        top.addView(settings,new LinearLayout.LayoutParams(dp(48),-1));
        more = headerIcon(R.drawable.tg_media_more,"更多视频选项");
        more.setOnClickListener(v -> moreMenu());
        top.addView(more,new LinearLayout.LayoutParams(dp(48),-1));
        overlays.addView(top,new LayoutParams(-1,dp(56),Gravity.TOP));

        play = new ImageView(context);
        play.setScaleType(ImageView.ScaleType.CENTER);
        PlayPauseDrawable playIcon = new PlayPauseDrawable(context,28);
        playIcon.setDuration(200);
        play.setImageDrawable(playIcon);
        play.setContentDescription("播放视频"); play.setBackground(controlBackground());
        play.setOnClickListener(v -> toggle());
        overlays.addView(play,new LayoutParams(dp(60),dp(60),Gravity.CENTER));

        overlayHint = text("2×",16);
        overlayHint.setVisibility(INVISIBLE);
        overlayHint.setPadding(dp(10),0,dp(10),0);
        GradientDrawable pill = new GradientDrawable(); pill.setColor(0xBB000000); pill.setCornerRadius(dp(18));
        overlayHint.setBackground(pill);
        LayoutParams hint = new LayoutParams(-2,dp(34),Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        hint.topMargin=dp(68); overlays.addView(overlayHint,hint);
        buffering = new ProgressBar(context); buffering.setIndeterminateTintList(ColorStateList.valueOf(Color.WHITE));
        buffering.setContentDescription("缓冲中");
        LayoutParams buffer = new LayoutParams(dp(30),dp(30),Gravity.CENTER);
        buffer.topMargin=dp(102); overlays.addView(buffering,buffer);

        FrameLayout bottom = new FrameLayout(context);
        bottom.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,new int[]{0xCC000000,0}));
        overlays.addView(bottom,new LayoutParams(-1,dp(48),Gravity.BOTTOM));
        bar = row();
        bottom.addView(bar,new LayoutParams(-1,-1));
        seek = new TelegramSeekBar(context,true,0x33FFFFFF,0x55FFFFFF,Color.WHITE);
        seek.setContentDescription("视频进度");
        bar.addView(seek,new LinearLayout.LayoutParams(0,dp(48),1));
        clock = text("0:00 / 0:00",14);
        clock.setSingleLine();
        clock.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        bar.addView(clock,new LinearLayout.LayoutParams(-2,dp(48)));
        speed = new TelegramControls.Speed(context,"视频倍速",Color.WHITE,0x22FFFFFF); speed.setOnClickListener(v -> speedMenu(speed));
        bar.addView(speed,new LinearLayout.LayoutParams(dp(44),dp(48)));
        fullscreenButton = headerIcon(R.drawable.tg_msg_maxvideo,"全屏");
        fullscreenButton.setOnClickListener(v -> setFullscreen(!fullscreen));
        bar.addView(fullscreenButton,new LinearLayout.LayoutParams(dp(48),dp(48)));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar b) { dragging = true; removeCallbacks(hide); }
            @Override public void onStopTrackingTouch(SeekBar b) { seek(b.getProgress()); dragging = false; armHide(); }
            @Override public void onProgressChanged(SeekBar b,int value,boolean fromUser) {
                if (!fromUser || player.getDuration() <= 0) return;
                if (dragging) updateClock(Math.round(player.getDuration() * (value/1000d)),player.getDuration());
                else seek(value);
            }
        });
        errorButton = control("播放失败，点此重试","重试视频",15);
        errorButton.setOnClickListener(v -> { player.prepare(); player.play(); });
        errorButton.setVisibility(GONE);
        LayoutParams ep = new LayoutParams(-2,dp(48),Gravity.CENTER); ep.topMargin=dp(120);
        overlays.addView(errorButton,ep);
        player.addListener(new Player.Listener() {
            @Override public void onEvents(Player p, Player.Events e) {
                render();
                if (e.contains(Player.EVENT_IS_PLAYING_CHANGED)) {
                    if (p.isPlaying()) armHide(); else controls(true);
                }
            }
            @Override public void onVideoSizeChanged(VideoSize size) {
                if (size.width <= 0 || size.height <= 0) return;
                aspect = size.width * size.pixelWidthHeightRatio / size.height;
                requestLayout();
            }
        });
        render();
    }

    public void load(VideoSource source,long positionMs,boolean playNow) {
        title.setText(source.title());
        player.setMediaItem(source.item(),Math.max(positionMs,0));
        player.setPlayWhenReady(playNow);
        player.prepare();
        controls(true);
    }
    public void setFullscreen(boolean value) {
        fullscreen = value;
        adjustTopHeight();
        fullscreenButton.setImageResource(value ? R.drawable.tg_msg_minvideo : R.drawable.tg_msg_maxvideo);
        fullscreenButton.setContentDescription(value ? "退出全屏" : "全屏");
        host.setFullscreen(value);
        armHide();
    }
    public void setWindowInsets(int left,int top,int right,int bottom) {
        overlays.setPadding(left,top,right,bottom);
        adjustTopHeight();
    }
    public boolean isFullscreen() { return fullscreen; }
    public long positionMs() { return player.getCurrentPosition(); }
    public boolean wantsPlayback() { return player.getPlayWhenReady(); }
    public float playbackSpeed() { return holding ? savedSpeed : player.getPlaybackParameters().speed; }
    public void restoreSpeed(float value) { if (value >= .5f && value <= 2f) player.setPlaybackSpeed(value); }
    public void play() { player.play(); }
    public void pause() { endHold(); player.pause(); removeCallbacks(hide); }
    public void release() {
        if (released) return;
        if (menu != null) menu.dismiss();
        released = true;
        removeCallbacks(pulse); removeCallbacks(hide);
        player.clearVideoSurfaceView(surface);
        player.release();
    }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); post(pulse); }
    @Override protected void onDetachedFromWindow() { if (menu != null) menu.dismiss(); removeCallbacks(pulse); removeCallbacks(hide); super.onDetachedFromWindow(); }
    @Override protected void onMeasure(int widthSpec,int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec), h = MeasureSpec.getSize(heightSpec);
        if (w > 0 && h > 0 && !Float.isNaN(aspect) && !Float.isInfinite(aspect) && aspect > 0) {
            if ((float)w/h > aspect) w = Math.max(1,Math.round(h*aspect));
            else h = Math.max(1,Math.round(w/aspect));
            // Apply dimensions before children measure, including the second measure of a weighted host.
            LayoutParams video = (LayoutParams)surface.getLayoutParams();
            video.width=w; video.height=h;
            LayoutParams mark = (LayoutParams)forwardLayer.getLayoutParams();
            mark.width=w; mark.height=h;
        }
        super.onMeasure(widthSpec,heightSpec);
    }
    private boolean playerPlaying() { return player != null && player.isPlaying(); }
    private void controls(boolean show) {
        hidden = !show;
        top.setVisibility(show ? VISIBLE : INVISIBLE);
        play.setVisibility(show ? VISIBLE : INVISIBLE);
        for (View v : new View[]{clock,speed,fullscreenButton}) v.setVisibility(show ? VISIBLE : GONE);
        seek.setCollapsed(!show);
        if (show) armHide(); else removeCallbacks(hide);
    }
    private void armHide() {
        removeCallbacks(hide);
        if (!hidden && playerPlaying() && !dragging && !holding) postDelayed(hide,3200);
    }
    private void endHold() {
        if (!holding) return;
        holding=false; player.setPlaybackSpeed(savedSpeed); overlayHint.setVisibility(INVISIBLE); armHide();
    }
    private void jump(long delta) {
        if (!player.isCurrentMediaItemSeekable() || player.getDuration() <= 0) return;
        long old = player.getCurrentPosition();
        long destination = Math.max(0,Math.min(player.getDuration(),old+delta));
        if (destination == old) return;
        player.seekTo(destination);
        forwardLayer.setVisibility(VISIBLE);
        forward.setLeftSide(delta < 0);
        forward.startAnimation();
        forward.addTime(Math.abs(destination - old));
        renderTime(); armHide();
    }
    private void seek(int progress) {
        if (player.isCurrentMediaItemSeekable() && player.getDuration() > 0) {
            player.seekTo(Math.round(player.getDuration() * (progress / 1000d)));
            if (!dragging) renderTime();
        }
    }
    private void toggle() {
        if (player.getPlayerError() != null) { player.prepare(); player.play(); return; }
        if (player.getPlayWhenReady() && player.getPlaybackState() != Player.STATE_ENDED) player.pause();
        else {
            if (player.getPlaybackState() == Player.STATE_ENDED) player.seekToDefaultPosition();
            player.play();
        }
        controls(true);
    }
    private ImageView headerIcon(int icon,String description) {
        return TelegramControls.icon(getContext(),icon,description,Color.WHITE,0x26FFFFFF);
    }
    private void adjustTopHeight() {
        LayoutParams params = (LayoutParams) top.getLayoutParams();
        android.content.res.Configuration config = getResources().getConfiguration();
        int height = dp(config.smallestScreenWidthDp >= 600 ? 58 :
            fullscreen || config.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE ? 48 : 56);
        if (params.height != height) { params.height=height; top.setLayoutParams(params); }
    }
    private void showMenu(View anchor,java.util.List<TelegramControls.Item> items) {
        if (menu != null) menu.dismiss();
        removeCallbacks(hide);
        menu = TelegramControls.show(anchor,0xFFFAFAFA,0xFF262626,0xFF86C5FF,items,() -> { menu=null; armHide(); });
    }
    private void speedMenu(View anchor) {
        showMenu(anchor,TelegramControls.rates(player.getPlaybackParameters().speed,value -> player.setPlaybackSpeed(value)));
    }
    private void settingsMenu() {
        showMenu(settings,java.util.Arrays.asList(
            new TelegramControls.Item(R.drawable.tg_msg_speed,"视频倍速",false,() -> speedMenu(settings)),
            new TelegramControls.Item(R.drawable.tg_menu_video_loop,"循环播放",player.getRepeatMode()==Player.REPEAT_MODE_ONE,() ->
                player.setRepeatMode(player.getRepeatMode()==Player.REPEAT_MODE_ONE ? Player.REPEAT_MODE_OFF : Player.REPEAT_MODE_ONE))));
    }
    private void moreMenu() {
        showMenu(more,java.util.Arrays.asList(
            new TelegramControls.Item(muted ? R.drawable.tg_msg_unmute : R.drawable.tg_msg_mute,
                muted ? "恢复声音" : "静音",false,() -> {
                    muted=!muted; player.setVolume(muted ? 0f : 1f); render();
                }),
            new TelegramControls.Item(fullscreen ? R.drawable.tg_msg_minvideo : R.drawable.tg_msg_maxvideo,
                fullscreen ? "退出全屏" : "全屏",false,() -> setFullscreen(!fullscreen))));
    }
    private void render() {
        boolean playing = player.getPlayWhenReady() && player.getPlaybackState() != Player.STATE_ENDED && player.getPlayerError() == null;
        ((PlayPauseDrawable)play.getDrawable()).setPause(playing,play.isShown());
        play.setContentDescription(playing ? "暂停视频" : "播放视频");
        speed.setValue(player.getPlaybackParameters().speed);
        buffering.setVisibility(player.getPlaybackState() == Player.STATE_BUFFERING ? VISIBLE : GONE);
        errorButton.setVisibility(player.getPlayerError() == null ? GONE : VISIBLE);
        renderTime();
    }
    private void renderTime() {
        long duration = player.getDuration(), position = player.getCurrentPosition();
        seek.setEnabled(duration > 0 && player.isCurrentMediaItemSeekable());
        if (!dragging) { seek.setProgress(fraction(position,duration)); updateClock(position,duration); }
        seek.setSecondaryProgress(fraction(player.getBufferedPosition(),duration));
    }
    private void updateClock(long current,long duration) {
        String next = timestamp(current) + " / " + timestamp(duration);
        if (!next.contentEquals(clock.getText())) clock.setText(next);
    }
    private static int fraction(long value,long duration) {
        return duration <= 0 ? 0 : (int)Math.max(0,Math.min(1000,Math.round(1000d*value/duration)));
    }
    private static String timestamp(long ms) {
        long s = Math.max(0,ms)/1000;
        return s >= 3600 ? String.format(Locale.ROOT,"%d:%02d:%02d",s/3600,s/60%60,s%60) :
            String.format(Locale.ROOT,"%d:%02d",s/60,s%60);
    }
    private TextView control(String str,String description,int size) {
        TextView v=text(str,size); v.setContentDescription(description);
        v.setBackground(controlBackground());
        return v;
    }
    private RippleDrawable controlBackground() {
        GradientDrawable round = new GradientDrawable();
        round.setColor(0x88000000); round.setCornerRadius(dp(30));
        return new RippleDrawable(ColorStateList.valueOf(0x66FFFFFF),round,null);
    }
    private TextView text(String str,int size) {
        TextView v=new TextView(getContext()); v.setText(str); v.setTextColor(Color.WHITE);
        v.setTextSize(size); v.setGravity(Gravity.CENTER); return v;
    }
    private LinearLayout row() { LinearLayout v = new LinearLayout(getContext()); v.setGravity(Gravity.CENTER_VERTICAL); return v; }
    private int dp(int n) { return (int)Math.ceil(n*getResources().getDisplayMetrics().density); }
}
