// SPDX-License-Identifier: GPL-2.0-or-later
package dev.beason.player;

import android.net.Uri;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import java.util.Objects;

/** File/content/resource URI or an HTTPS video URL, with independent display metadata. */
public record VideoSource(Uri uri, String title) {
    public VideoSource {
        Objects.requireNonNull(uri);
        String s = uri.getScheme();
        if (!"content".equals(s) && !"file".equals(s) && !"android.resource".equals(s)
                && !("https".equals(s) && uri.getHost() != null && uri.getUserInfo() == null))
            throw new IllegalArgumentException("Video requires a local URI or HTTPS URL");
        if (title == null || title.trim().isEmpty()) title = "视频";
    }
    MediaItem item() {
        return new MediaItem.Builder().setUri(uri)
            .setMediaMetadata(new MediaMetadata.Builder().setTitle(title).build()).build();
    }
}
