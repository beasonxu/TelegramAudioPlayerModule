// SPDX-License-Identifier: GPL-2.0-or-later
package dev.beason.player;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.View;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.Editable;
import android.content.Intent;
import android.net.Uri;
import android.view.inputmethod.InputMethodManager;
import java.util.List;
import android.view.Gravity;
import android.widget.*;
import androidx.media3.common.C;
import androidx.media3.common.Player;
import java.util.Locale;

/** Add this View to a screen, then bind a MediaController from AudioClient. */
public final class AudioPanel extends LinearLayout {
    private final LinearLayout mini, sheet, queue;
    private final TextView miniTitle, time, total, status;
    private final TelegramControls.Speed speed;
    private final EditText search;
    private final TextView headerTitle;
    private final ImageView searchButton, options, repeat;
    private PopupWindow popup;
    private final ImageView play, miniPlay;
    private final ClippingTextViewSwitcher title, artist;
    private final ImageView prev, next;
    private final SeekBar position;
    private final int ink, secondary, surface, soft, accent;
    private Player player;
    private boolean expanded, dragging;
    private int queueSize = -1, activeTrack = -1;
    private final Player.Listener listener = new Player.Listener() {
        @Override public void onEvents(Player p, Player.Events events) {
            if (events.contains(Player.EVENT_TIMELINE_CHANGED)) queueSize = -1;
            render();
        }
    };
    private final Runnable tick = new Runnable() {
        @Override public void run() { renderPosition(); if (isAttachedToWindow()) postDelayed(this, 200); }
    };

    public AudioPanel(Context context) { this(context, 0); }

    public AudioPanel(Context context, int accentColor) {
        super(context);
        boolean dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
            == Configuration.UI_MODE_NIGHT_YES;
        ink = dark ? 0xFFF2F5F8 : 0xFF19232E;
        secondary = dark ? 0xFFACBAC8 : 0xFF536679;
        surface = dark ? 0xFF17212B : Color.WHITE;
        soft = dark ? 0xFF243549 : 0xFFEAF4FC;
        accent = accentColor != 0 ? accentColor : dark ? 0xFF77B9F7 : 0xFF1667A5;
        setOrientation(VERTICAL);

        mini = row(); mini.setBackgroundColor(soft);
        miniPlay = playButton(14); miniPlay.setOnClickListener(v -> toggle());
        mini.addView(miniPlay, new LayoutParams(dp(42),dp(40)));
        miniTitle = label("尚未播放", 15, ink, true); miniTitle.setGravity(Gravity.CENTER_VERTICAL);
        miniTitle.setPadding(dp(2),0,dp(4),0);
        miniTitle.setContentDescription("展开播放器");
        miniTitle.setOnClickListener(v -> setExpanded(true));
        mini.addView(miniTitle,new LayoutParams(0,dp(40),1));
        ImageView closeMini = icon(R.drawable.tg_miniplayer_close,"关闭迷你播放器",secondary);
        closeMini.setOnClickListener(v -> { if (player != null) {
            player.pause();
            if (player.isCommandAvailable(Player.COMMAND_CHANGE_MEDIA_ITEMS)) player.clearMediaItems();
        }});
        mini.addView(closeMini,new LayoutParams(dp(42),dp(40)));
        addView(mini, new LayoutParams(-1, -2));

        sheet = new LinearLayout(context); sheet.setOrientation(VERTICAL);
        sheet.setBackground(rounded(surface, 18)); sheet.setPadding(dp(20),dp(8),dp(20),dp(12));
        addView(sheet, new LayoutParams(-1,-2));
        LinearLayout header = row();
        ImageView collapse = icon(R.drawable.tg_ic_ab_back, "收起播放器", ink);
        header.addView(collapse, new LayoutParams(dp(48),dp(56)));
        headerTitle = label("音频播放器",18,ink,true);
        headerTitle.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(headerTitle,new LayoutParams(0,dp(56),1));
        search = new EditText(context);
        search.setSingleLine(); search.setTextSize(18); search.setHint("搜索播放列表");
        search.setTextColor(ink); search.setHintTextColor(secondary);
        search.setBackground(null); search.setPadding(0,0,0,0); search.setVisibility(GONE);
        header.addView(search, new LayoutParams(0,dp(56),1));
        collapse.setOnClickListener(v -> { if (search.getVisibility() == VISIBLE) closeSearch(); else setExpanded(false); });
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count) { queueSize=-1; render(); }
            @Override public void afterTextChanged(Editable e) {}
        });
        searchButton = icon(R.drawable.tg_ic_ab_search, "搜索播放列表", ink);
        searchButton.setOnClickListener(v -> {
            boolean open = search.getVisibility() != VISIBLE;
            if (!open) { closeSearch(); return; }
            headerTitle.setVisibility(GONE); search.setVisibility(VISIBLE); search.requestFocus();
            InputMethodManager keyboard = context.getSystemService(InputMethodManager.class);
            if (keyboard != null) keyboard.showSoftInput(search,InputMethodManager.SHOW_IMPLICIT);
        });
        header.addView(searchButton,new LayoutParams(dp(48),dp(56)));
        sheet.addView(header);

        LinearLayout coverRow = row();
        LinearLayout meta = new LinearLayout(context); meta.setOrientation(VERTICAL);
        title = switcher(17, ink, true); artist = switcher(13, secondary, false);
        meta.addView(title, new LayoutParams(-1, dp(25))); meta.addView(artist, new LayoutParams(-1, dp(20)));
        coverRow.addView(meta,new LayoutParams(0,-2,1));
        ImageView cover = icon(R.drawable.tg_files_music,null,accent);
        cover.setBackground(rounded(soft,4));
        cover.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        coverRow.addView(cover,new LayoutParams(dp(44),dp(44)));
        sheet.addView(coverRow,new LayoutParams(-1,dp(54)));

        position = new TelegramSeekBar(context,false,soft,accent & 0x56FFFFFF,accent);
        position.setContentDescription("播放进度");
        position.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar b) { dragging = true; }
            @Override public void onStopTrackingTouch(SeekBar b) { seek(b.getProgress()); dragging = false; renderPosition(); }
            @Override public void onProgressChanged(SeekBar b, int value, boolean user) {
                if (!user || player == null || player.getDuration() <= 0) return;
                if (dragging) time.setText(clock(Math.round(player.getDuration() * (value / 1000d))));
                else seek(value);
            }
        });
        sheet.addView(position,new LayoutParams(-1,dp(48)));
        LinearLayout times = row();
        time = label("0:00", 12, secondary, false); total = label("0:00", 12, secondary, false);
        times.addView(time, new LayoutParams(0,-2,1));
        speed = new TelegramControls.Speed(context,"播放倍速",secondary,soft);
        speed.setOnClickListener(v -> speedMenu());
        times.addView(speed,new LayoutParams(dp(44),dp(40)));
        times.addView(total); sheet.addView(times);

        LinearLayout controls = row();
        repeat = icon(R.drawable.tg_player_new_order,"播放顺序",ink);
        repeat.setOnClickListener(v -> repeatMenu());
        prev = icon(R.drawable.tg_player_prev,"上一首",ink);
        prev.setOnClickListener(v -> { if (player != null) player.seekToPrevious(); });
        play = playButton(28); play.setOnClickListener(v -> toggle());
        next = icon(R.drawable.tg_player_next,"下一首",ink);
        next.setOnClickListener(v -> { if (player != null) player.seekToNextMediaItem(); });
        options = icon(R.drawable.tg_ic_ab_other,"更多音频选项",ink);
        options.setOnClickListener(v -> showOptions());
        for (View t : new View[]{repeat, prev, play, next, options}) controls.addView(t,new LayoutParams(0,dp(48),1));
        sheet.addView(controls);
        status = label("", 13, secondary, false); sheet.addView(status);
        queue = new LinearLayout(context); queue.setOrientation(VERTICAL);
        ScrollView list = new ScrollView(context); list.setFillViewport(false); list.addView(queue);
        sheet.addView(list,new LayoutParams(-1,dp(130)));
        setExpanded(false);
    }

    public void bind(Player nextPlayer) {
        if (player == nextPlayer) return;
        if (player != null && isAttachedToWindow()) player.removeListener(listener);
        player = nextPlayer; queueSize = -1;
        if (player != null && isAttachedToWindow()) player.addListener(listener);
        render();
    }
    public boolean isExpanded() { return expanded; }
    public void setExpanded(boolean value) {
        if (!value && search.getVisibility() == VISIBLE) closeSearch();
        if (!value && popup != null) popup.dismiss();
        expanded = value; mini.setVisibility(value ? GONE : VISIBLE);
        sheet.setVisibility(value ? VISIBLE : GONE);
    }
    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow(); if (player != null) player.addListener(listener); render(); post(tick);
    }
    @Override protected void onDetachedFromWindow() {
        if (popup != null) popup.dismiss();
        removeCallbacks(tick); if (player != null) player.removeListener(listener); super.onDetachedFromWindow();
    }
    private void seek(int value) {
        if (player != null && player.isCurrentMediaItemSeekable() && player.getDuration() > 0)
            player.seekTo(Math.round(player.getDuration() * (value / 1000d)));
    }
    private void toggle() {
        if (player == null || player.getMediaItemCount() == 0) return;
        if (player.getPlayWhenReady() && player.getPlayerError() == null && player.getPlaybackState() != Player.STATE_ENDED) player.pause();
        else {
            if (player.getPlaybackState() == Player.STATE_IDLE) player.prepare();
            if (player.getPlaybackState() == Player.STATE_ENDED) player.seekToDefaultPosition();
            player.play();
        }
    }
    private ImageView icon(int resource,String description,int tint) {
        return TelegramControls.icon(getContext(),resource,description,tint,soft);
    }
    private void closeSearch() {
        InputMethodManager keyboard = getContext().getSystemService(InputMethodManager.class);
        if (keyboard != null) keyboard.hideSoftInputFromWindow(search.getWindowToken(),0);
        search.clearFocus(); search.setText(""); search.setVisibility(GONE);
        headerTitle.setVisibility(VISIBLE);
    }
    private void showMenu(View anchor,List<TelegramControls.Item> rows) {
        if (popup != null) popup.dismiss();
        popup = TelegramControls.show(anchor,ink,surface,accent,rows,() -> popup = null);
    }
    private void speedMenu() {
        if (player != null) showMenu(speed,TelegramControls.rates(player.getPlaybackParameters().speed,
            value -> { if (player != null) player.setPlaybackSpeed(value); }));
    }
    private void repeatMenu() {
        if (player == null) return;
        showMenu(repeat,java.util.Arrays.asList(
            new TelegramControls.Item(R.drawable.tg_player_new_repeatone,"单曲循环",player.getRepeatMode()==Player.REPEAT_MODE_ONE,() -> setOrder(Player.REPEAT_MODE_ONE,false)),
            new TelegramControls.Item(R.drawable.tg_player_new_repeatall,"列表循环",player.getRepeatMode()==Player.REPEAT_MODE_ALL,() -> setOrder(Player.REPEAT_MODE_ALL,false)),
            new TelegramControls.Item(R.drawable.tg_player_new_shuffle,"随机播放",player.getShuffleModeEnabled(),() -> setOrder(Player.REPEAT_MODE_OFF,true)),
            new TelegramControls.Item(R.drawable.tg_player_new_order,"顺序播放",!player.getShuffleModeEnabled() && player.getRepeatMode()==Player.REPEAT_MODE_OFF,() -> setOrder(Player.REPEAT_MODE_OFF,false))));
    }
    private void setOrder(int mode,boolean shuffle) {
        if (player != null) { player.setRepeatMode(mode); player.setShuffleModeEnabled(shuffle); }
    }
    private void showOptions() {
        if (player == null || player.getMediaItemCount() == 0) return;
        androidx.media3.common.MediaItem selected = player.getCurrentMediaItem();
        Uri uri = selected == null ? null : selected.requestMetadata.mediaUri;
        if (uri == null && selected != null && selected.localConfiguration != null) uri = selected.localConfiguration.uri;
        Uri share = uri;
        java.util.ArrayList<TelegramControls.Item> rows = new java.util.ArrayList<>();
        if (share != null && ("content".equals(share.getScheme()) || "https".equals(share.getScheme()) || "http".equals(share.getScheme()))) {
            rows.add(new TelegramControls.Item(R.drawable.tg_msg_shareout,"分享音频",false,() -> {
                Intent send = new Intent(Intent.ACTION_SEND);
                if ("content".equals(share.getScheme())) {
                    send.setType("audio/*"); send.putExtra(Intent.EXTRA_STREAM,share);
                    send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    send.setClipData(android.content.ClipData.newRawUri("audio",share));
                } else { send.setType("text/plain"); send.putExtra(Intent.EXTRA_TEXT,share.toString()); }
                try { getContext().startActivity(Intent.createChooser(send,null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
                catch (android.content.ActivityNotFoundException ignored) {}
            }));
        }
        rows.add(new TelegramControls.Item(R.drawable.tg_msg_speed,"播放倍速",false,() -> speedMenu()));
        showMenu(options,rows);
    }
    private void render() {
        boolean has = player != null && player.getMediaItemCount() > 0;
        CharSequence name = has ? player.getMediaMetadata().title : null;
        CharSequence who = has ? player.getMediaMetadata().artist : null;
        String shown = name == null ? "尚未播放" : name.toString();
        if (!TextUtils.equals(miniTitle.getText(), shown)) {
            miniTitle.setText(shown); miniTitle.setContentDescription("展开播放器：" + shown);
            title.setText(shown, expanded && getWindowVisibility() == VISIBLE);
        }
        CharSequence shownArtist = who == null ? "" : who;
        if (!TextUtils.equals(artist.getTextView().getText(), shownArtist)) artist.setText(shownArtist, expanded);
        boolean paused = !has || !player.getPlayWhenReady() || player.getPlayerError() != null || player.getPlaybackState() == Player.STATE_ENDED;
        for (ImageView b : new ImageView[]{miniPlay, play}) {
            b.setEnabled(has); ((PlayPauseDrawable)b.getDrawable()).setPause(!paused,b.isShown()); b.setContentDescription(paused ? "播放" : "暂停");
        }
        prev.setEnabled(has); next.setEnabled(has && player.hasNextMediaItem()); speed.setEnabled(has);
        speed.setValue(has ? player.getPlaybackParameters().speed : 1f);
        repeat.setEnabled(has); options.setEnabled(has); searchButton.setEnabled(has);
        repeat.setImageResource(!has ? R.drawable.tg_player_new_order :
            player.getShuffleModeEnabled() ? R.drawable.tg_player_new_shuffle :
            player.getRepeatMode()==Player.REPEAT_MODE_ONE ? R.drawable.tg_player_new_repeatone :
            player.getRepeatMode()==Player.REPEAT_MODE_ALL ? R.drawable.tg_player_new_repeatall : R.drawable.tg_player_new_order);
        status.setText(!has ? "" : player.getPlayerError() != null ? "无法播放，点播放重试" :
            player.getPlaybackState() == Player.STATE_BUFFERING ? "缓冲中…" : "");
        status.setVisibility(status.length() == 0 ? GONE : VISIBLE);
        int count = has ? player.getMediaItemCount() : 0;
        int current = has ? player.getCurrentMediaItemIndex() : -1;
        if (count != queueSize || current != activeTrack) {
            queueSize = count; activeTrack = current; queue.removeAllViews();
            for (int i=0;i<count;i++) {
                final int index = i; CharSequence v = player.getMediaItemAt(i).mediaMetadata.title;
                CharSequence a = player.getMediaItemAt(i).mediaMetadata.artist;
                String query = search.getText().toString().trim().toLowerCase(Locale.ROOT);
                if (!query.isEmpty() && !(String.valueOf(v)+" "+String.valueOf(a)).toLowerCase(Locale.ROOT).contains(query)) continue;
                TextView item = label((i == current ? "♪  " : "     ") + v, 15, i == current ? accent : ink, i == current);
                item.setGravity(Gravity.CENTER_VERTICAL); item.setBackground(clickable(soft));
                item.setOnClickListener(view -> { if (player != null && index < player.getMediaItemCount()) { player.seekToDefaultPosition(index); player.prepare(); player.play(); } });
                queue.addView(item, new LayoutParams(-1, dp(44)));
            }
        }
        renderPosition();
    }
    private void renderPosition() {
        long duration = player == null ? C.TIME_UNSET : player.getDuration();
        long elapsed = player == null ? 0 : player.getCurrentPosition();
        position.setEnabled(duration > 0 && player.isCurrentMediaItemSeekable());
        if (!dragging) {
            time.setText(clock(elapsed)); position.setProgress(fraction(elapsed,duration));
        }
        total.setText(clock(duration));
        position.setSecondaryProgress(fraction(player == null ? 0 : player.getBufferedPosition(), duration));
    }
    private static int fraction(long value, long duration) { return duration <= 0 ? 0 : (int) Math.max(0, Math.min(1000, Math.round(1000d*value/duration))); }
    private static String clock(long ms) {
        long sec = Math.max(ms,0)/1000;
        return sec >= 3600 ? String.format(Locale.ROOT,"%d:%02d:%02d",sec/3600,sec/60%60,sec%60) :
            String.format(Locale.ROOT,"%d:%02d",sec/60,sec%60);
    }
    private TextView label(String text, int size, int color, boolean bold) {
        TextView v = new TextView(getContext()); v.setText(text); v.setTextColor(color); v.setTextSize(size);
        v.setSingleLine(); v.setEllipsize(TextUtils.TruncateAt.END);
        if (bold) v.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return v;
    }
    private ClippingTextViewSwitcher switcher(int size, int color, boolean bold) {
        return new ClippingTextViewSwitcher(getContext()) {
            @Override protected TextView createTextView() {
                TextView view = label("",size,color,bold); view.setGravity(Gravity.CENTER_VERTICAL); return view;
            }
        };
    }
    private ImageView playButton(int size) {
        ImageView v = new ImageView(getContext()); v.setScaleType(ImageView.ScaleType.CENTER);
        PlayPauseDrawable drawable = new PlayPauseDrawable(getContext(),size);
        drawable.setColor(accent); v.setImageDrawable(drawable);
        v.setContentDescription("播放"); v.setBackground(clickable(soft)); return v;
    }
    private LinearLayout row() { LinearLayout v = new LinearLayout(getContext()); v.setGravity(Gravity.CENTER_VERTICAL); return v; }
    private GradientDrawable rounded(int color,int radius) {
        GradientDrawable d = new GradientDrawable(); d.setCornerRadius(dp(radius)); d.setColor(color); return d;
    }
    private RippleDrawable clickable(int color) { return new RippleDrawable(ColorStateList.valueOf(color), null, rounded(Color.WHITE,12)); }
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
}
