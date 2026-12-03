// SPDX-License-Identifier: GPL-2.0-or-later
package dev.beason.playerdemo;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import dev.beason.player.VideoPanel;
import dev.beason.player.VideoSource;

public final class VideoDemoActivity extends Activity implements VideoPanel.Host {
    private VideoPanel panel;
    private Uri uri;
    private String title;
    private boolean resume;
    private boolean started;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);
        LinearLayout sources = new LinearLayout(this);
        panel = new VideoPanel(this,this);
        root.addView(panel,new LinearLayout.LayoutParams(-1,0,1));
        root.addView(sources,new LinearLayout.LayoutParams(-1,-2));
        addSource(sources,"示例", v -> sample(true));
        addSource(sources,"本地视频", v -> {
            if (panel.wantsPlayback()) { panel.pause(); resume = false; }
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("video/*"),41);
        });
        addSource(sources,"HTTPS", v -> askUrl());
        setContentView(root);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v,w) -> {
                android.graphics.Insets overlays=w.getInsets(WindowInsets.Type.statusBars()|WindowInsets.Type.displayCutout());
                android.graphics.Insets nav=w.getInsets(WindowInsets.Type.navigationBars());
                panel.setWindowInsets(Math.max(overlays.left,nav.left),overlays.top,
                    Math.max(overlays.right,nav.right),panel.isFullscreen() ? nav.bottom : 0);
                sources.setPadding(nav.left,0,nav.right,nav.bottom);
                return w;
            });
        } else {
            root.setFitsSystemWindows(true);
        }
        sources.setTag("sources");
        if (state != null && state.getString("uri") != null) {
            open(Uri.parse(state.getString("uri")),state.getString("title"),state.getLong("position"),false);
            resume = state.getBoolean("resume");
            panel.restoreSpeed(state.getFloat("speed",1f));
            if (state.getBoolean("fullscreen")) panel.setFullscreen(true);
        } else sample(false);
    }
    private void addSource(LinearLayout row,String title,View.OnClickListener action) {
        Button button=new Button(this); button.setAllCaps(false); button.setText(title);
        row.addView(button,new LinearLayout.LayoutParams(0,-2,1));
        button.setOnClickListener(action);
    }
    private void sample(boolean play) {
        open(Uri.parse("android.resource://"+getPackageName()+"/"+R.raw.video_demo),"内置视频 · 动态画面",0,play);
    }
    private void open(Uri video,String name,long position,boolean playNow) {
        VideoSource source = new VideoSource(video,name);
        uri = video; title = source.title(); resume = false;
        panel.load(source,position,playNow);
    }
    private void askUrl() {
        EditText input=new EditText(this); input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        input.setHint("https://…");
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("输入视频直链").setView(input)
            .setNegativeButton("取消",null).setPositiveButton("播放",null).create();
        dialog.setOnShowListener(v -> dialog.getButton(-1).setOnClickListener(button -> {
            Uri value=Uri.parse(input.getText().toString().trim());
            try {
                if (!"https".equals(value.getScheme())) throw new IllegalArgumentException();
                open(value,"在线视频",0,true); dialog.dismiss();
            } catch (IllegalArgumentException e) { input.setError("请输入有效的 HTTPS 地址"); }
        }));
        dialog.show();
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (request==41 && result==RESULT_OK && data!=null && data.getData()!=null) {
            Uri value=data.getData(); String name="本地视频";
            try (android.database.Cursor c=getContentResolver().query(value,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)) {
                if (c!=null && c.moveToFirst()) name=c.getString(0);
            } catch (RuntimeException ignored) {}
            open(value,name,0,true);
        }
    }
    @Override protected void onStart() {
        super.onStart();
        started=true;
        if (resume) { resume=false; panel.play(); }
    }
    @Override protected void onStop() {
        if (started) { resume=panel.wantsPlayback(); panel.pause(); started=false; }
        super.onStop();
    }
    @Override protected void onDestroy() { panel.release(); super.onDestroy(); }
    @Override protected void onSaveInstanceState(Bundle out) {
        out.putString("uri",uri==null ? null : uri.toString()); out.putString("title",title);
        out.putLong("position",panel.positionMs()); out.putFloat("speed",panel.playbackSpeed());
        out.putBoolean("fullscreen",panel.isFullscreen()); out.putBoolean("resume",resume||panel.wantsPlayback());
        super.onSaveInstanceState(out);
    }
    @Override public void close() { finish(); }
    @Override public void setFullscreen(boolean fullscreen) {
        View root = (View)panel.getParent();
        View sources = root.findViewWithTag("sources");
        if (sources!=null) sources.setVisibility(fullscreen ? View.GONE : View.VISIBLE);
        if (Build.VERSION.SDK_INT>=30) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c!=null) {
                if (fullscreen) {
                    c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    c.hide(WindowInsets.Type.systemBars());
                } else c.show(WindowInsets.Type.systemBars());
            }
            root.requestApplyInsets();
        } else {
            getWindow().getDecorView().setSystemUiVisibility(fullscreen ?
                View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY : 0);
        }
        // Landscape is optional on large displays; immersive controls themselves do not require rotation.
        if (getResources().getConfiguration().smallestScreenWidthDp < 600)
            setRequestedOrientation(fullscreen ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE : ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
    }
    @Override public void onBackPressed() {
        if (panel.isFullscreen()) panel.setFullscreen(false); else super.onBackPressed();
    }
}
