// SPDX-License-Identifier: GPL-2.0-or-later
package dev.beason.player;

import android.content.ComponentName;
import android.content.Context;
import androidx.media3.common.MediaItem;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionToken;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import com.google.common.util.concurrent.ListenableFuture;

public final class AudioClient {
    private AudioClient() {}
    public static ListenableFuture<MediaController> connect(Context context) {
        Context app = context.getApplicationContext();
        return new MediaController.Builder(app, new SessionToken(app,
            new ComponentName(app, AudioPlaybackService.class))).buildAsync();
    }
    public static void play(MediaController player, List<Track> tracks, int index) {
        if (index < 0 || index >= tracks.size()) throw new IllegalArgumentException("Invalid track index");
        ArrayList<MediaItem> queue = new ArrayList<>();
        HashSet<String> ids = new HashSet<>();
        for (Track track : tracks) {
            if (!ids.add(track.id())) throw new IllegalArgumentException("Duplicate track ID");
            queue.add(track.item());
        }
        player.setMediaItems(queue, index, 0L);
        player.prepare();
        player.play();
    }
}
