// SPDX-License-Identifier: GPL-2.0-or-later
package dev.beason.playerdemo;

import android.app.Activity;
import android.content.Intent;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import androidx.media3.session.MediaController;
import com.google.common.util.concurrent.ListenableFuture;
import dev.beason.player.*;
import java.util.Arrays;
import java.util.Collections;

public final class DemoActivity extends Activity {
    private AudioPanel panel;
    private MediaController player;
    private ListenableFuture<MediaController> future;
    private Button demo, local, https;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        boolean dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
            == Configuration.UI_MODE_NIGHT_YES;
        getWindow().setStatusBarColor(dark ? 0xFF101923 : 0xFFF2F6FA);
        getWindow().setNavigationBarColor(dark ? 0xFF101923 : 0xFFF2F6FA);
        if (!dark) getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18),dp(28),dp(18),dp(20));
        root.setBackgroundColor(dark ? 0xFF101923 : 0xFFF2F6FA);
        TextView title = new TextView(this); title.setTextSize(26);
        title.setTextColor(dark ? 0xFFF5F8FC : 0xFF19232E); title.setText("通用音频播放器");
        root.addView(title);
        TextView caption = new TextView(this); caption.setText("独立源码原型 · 无需 Telegram 账号");
        caption.setTextColor(dark ? 0xFFA8B9CC : 0xFF536679);
        caption.setPadding(0,dp(6),0,dp(24)); root.addView(caption);
        demo = new Button(this); demo.setText("播放内置示例"); demo.setOnClickListener(v -> {
            AudioClient.play(player, Arrays.asList(sample(1,"晨光"),sample(2,"微风")),0);
        });
        local = new Button(this); local.setText("选择本地音频"); local.setOnClickListener(v -> {
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("audio/*").addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(pick, 21);
        });
        https = new Button(this); https.setText("播放 HTTPS 音频"); https.setOnClickListener(v -> askUrl());
        for (Button button : new Button[]{demo,local,https}) { button.setEnabled(false); root.addView(button); }
        panel = new AudioPanel(this);
        LinearLayout.LayoutParams row = new LinearLayout.LayoutParams(-1,-2); row.topMargin = dp(18);
        root.addView(panel,row);
        Button video = new Button(this); video.setText("打开视频播放器");
        video.setOnClickListener(v -> startActivity(new Intent(this,VideoDemoActivity.class)));
        LinearLayout.LayoutParams videoRow = new LinearLayout.LayoutParams(-1,-2);
        videoRow.topMargin = dp(12); root.addView(video,videoRow);
        scroll.addView(root); setContentView(scroll);
        if (b != null) panel.setExpanded(b.getBoolean("expanded"));
    }

    @Override protected void onStart() {
        super.onStart();
        final ListenableFuture<MediaController> attempt = AudioClient.connect(this);
        future = attempt;
        attempt.addListener(() -> {
            if (future != attempt) return;
            try {
                player = attempt.get(); panel.bind(player);
                for (Button button : new Button[]{demo,local,https}) button.setEnabled(true);
                if (pendingLocal != null) { Uri uri = pendingLocal; pendingLocal = null; playLocal(uri); }
            } catch (Exception e) { Toast.makeText(this,"无法连接播放器",Toast.LENGTH_LONG).show(); }
        }, this::runOnUiThread);
    }
    @Override protected void onStop() {
        panel.bind(null); player = null;
        for (Button button : new Button[]{demo,local,https}) button.setEnabled(false);
        if (future != null) MediaController.releaseFuture(future);
        future = null; super.onStop();
    }
    @Override protected void onSaveInstanceState(Bundle b) {
        b.putBoolean("expanded",panel.isExpanded()); super.onSaveInstanceState(b);
    }

    private Uri pendingLocal;
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (request == 21 && result == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            if (player == null) pendingLocal = uri; else playLocal(uri);
        }
    }
    private void playLocal(Uri uri) {
        String name = "本地音频";
        try (android.database.Cursor cursor = getContentResolver().query(uri,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)) {
            if (cursor != null && cursor.moveToFirst()) name = cursor.getString(0);
        } catch (RuntimeException ignored) { }
        AudioClient.play(player,Collections.singletonList(new Track("local",uri,name,"本地文件",null)),0);
    }
    private void askUrl() {
        EditText input = new EditText(this); input.setSingleLine();
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setHint("https://…");
        android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(this).setTitle("输入音频直链").setView(input)
            .setNegativeButton("取消",null).setPositiveButton("播放",null).create();
        dialog.setOnShowListener(d -> dialog.getButton(-1).setOnClickListener(v -> {
            Uri uri = Uri.parse(input.getText().toString().trim());
            if (!"https".equals(uri.getScheme()) || uri.getHost() == null) { input.setError("请输入有效的 HTTPS 地址"); return; }
            if (player == null) return;
            AudioClient.play(player,Collections.singletonList(new Track("https",uri,"在线音频",uri.getHost(),null)),0); dialog.dismiss();
        }));
        dialog.show();
    }
    private Track sample(int i,String title) {
        int id = i == 1 ? R.raw.sample_1 : R.raw.sample_2;
        return new Track("sample-" + i,Uri.parse("android.resource://"+getPackageName()+"/"+id),title,"内置合成音轨",null);
    }
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
}
