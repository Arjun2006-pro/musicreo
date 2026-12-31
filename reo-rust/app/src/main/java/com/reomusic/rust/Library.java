package com.reomusic.rust;

import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import java.util.List;
import org.json.*;

final class Library {
  private static String text(String value) {
    return value == null || "<unknown>".equals(value) ? "" : value.trim();
  }

  private static JSONObject song(Uri uri, String title, String artist, String album, long ms)
      throws JSONException {
    return new JSONObject()
        .put("uri", uri.toString())
        .put("title", text(title))
        .put("artist", text(artist))
        .put("album", text(album))
        .put("ms", Math.max(0, ms));
  }

  static JSONArray scan(ContentResolver resolver) throws JSONException {
    JSONArray songs = new JSONArray();
    Uri base = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
    String[] columns = {"_id", "title", "artist", "album", "duration", "_display_name"};
    try (Cursor c = resolver.query(base, columns, "is_music!=0", null, "date_added ASC")) {
      if (c != null)
        while (c.moveToNext()) {
          String title = text(c.getString(1));
          if (title.isEmpty()) title = text(c.getString(5));
          songs.put(
              song(
                  ContentUris.withAppendedId(base, c.getLong(0)),
                  title,
                  c.getString(2),
                  c.getString(3),
                  c.getLong(4)));
        }
    }
    return songs;
  }

  static JSONArray read(Context context, List<Uri> files) {
    ContentResolver resolver = context.getContentResolver();
    JSONArray songs = new JSONArray();
    for (Uri uri : files) {
      if (!"content".equals(uri.getScheme())) continue;
      try {
        resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
      } catch (SecurityException ignored) {
        /* Some document providers only grant this session. */
      }
      MediaMetadataRetriever r = new MediaMetadataRetriever();
      try {
        r.setDataSource(context, uri);
        String title = text(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE));
        if (title.isEmpty()) {
          try (Cursor c =
              resolver.query(uri, new String[] {OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) title = text(c.getString(0));
          }
        }
        if (title.isEmpty()) title = text(uri.getLastPathSegment());
        String duration = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
        songs.put(
            song(
                uri,
                title,
                r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST),
                r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM),
                duration == null ? 0 : Long.parseLong(duration)));
      } catch (Exception ignored) {
        /* Keep other readable selections. */
      } finally {
        try {
          r.release();
        } catch (Exception ignored) {
        }
      }
    }
    return songs;
  }

  static Bitmap art(Context context, String url) {
    MediaMetadataRetriever r = new MediaMetadataRetriever();
    try {
      r.setDataSource(context, Uri.parse(url));
      byte[] b = r.getEmbeddedPicture();
      if (b == null) return null;
      BitmapFactory.Options opts = new BitmapFactory.Options();
      opts.inJustDecodeBounds = true;
      BitmapFactory.decodeByteArray(b, 0, b.length, opts);
      opts.inJustDecodeBounds = false;
      opts.inSampleSize = 1;
      while (Math.max(opts.outWidth, opts.outHeight) / opts.inSampleSize > 1024)
        opts.inSampleSize *= 2;
      return BitmapFactory.decodeByteArray(b, 0, b.length, opts);
    } catch (Exception ignored) {
      return null;
    } finally {
      try {
        r.release();
      } catch (Exception ignored) {
      }
    }
  }
}
