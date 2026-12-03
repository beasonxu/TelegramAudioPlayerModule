// SPDX-License-Identifier: GPL-2.0-or-later
package dev.beason.player;

import android.net.Uri;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import java.util.Objects;

/** Independent audio source; never contains a Telegram message or account. */
public record Track(String id, Uri uri, String title, String artist, Uri artwork) {
    public Track {
        Objects.requireNonNull(id);
        Objects.requireNonNull(uri);
        if (id.trim().isEmpty()) throw new IllegalArgumentException("Empty track ID");
        String scheme = uri.getScheme();
        if (!"https".equals(scheme) && !"content".equals(scheme) &&
            !"file".equals(scheme) && !"android.resource".equals(scheme))
            throw new IllegalArgumentException("Use HTTPS or a local URI");
        title = title == null || title.trim().isEmpty() ? "未命名音轨" : title;
    }
    MediaItem item() {
        return new MediaItem.Builder().setMediaId(id).setUri(uri).setMediaMetadata(
            new MediaMetadata.Builder().setTitle(title).setArtist(artist)
                .setArtworkUri(artwork).setIsPlayable(true).setIsBrowsable(false).build()).build();
    }
}
