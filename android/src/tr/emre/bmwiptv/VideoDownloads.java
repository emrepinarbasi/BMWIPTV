package tr.emre.bmwiptv;

import android.app.DownloadManager;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import org.json.JSONObject;

import java.util.Locale;
import java.util.UUID;

final class VideoDownloads {
    private final DownloadManager manager;
    private final SharedPreferences records;

    VideoDownloads(Context context) {
        manager = context.getSystemService(DownloadManager.class);
        records = context.getSharedPreferences("video-downloads", Context.MODE_PRIVATE);
    }

    private long id(String key) {
        return records.getLong(key, -1);
    }

    Uri completedUri(String key) {
        long id = id(key);
        return id < 0 ? null : manager.getUriForDownloadedFile(id);
    }

    synchronized String status(String key) {
        long id = id(key);
        if (id < 0) return "{\"state\":\"none\"}";
        try (Cursor row = manager.query(new DownloadManager.Query().setFilterById(id))) {
            if (row != null && row.moveToFirst()) {
                int status = row.getInt(row.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                if (status == DownloadManager.STATUS_SUCCESSFUL) {
                    // The file may have been moved or removed from the Files app.
                    try (var file = manager.openDownloadedFile(id)) {
                        return "{\"state\":\"ready\"}";
                    } catch (Exception missing) {
                        return "{\"state\":\"none\"}";
                    }
                }
                if (status == DownloadManager.STATUS_FAILED) return "{\"state\":\"failed\"}";
                long total = row.getLong(row.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                long downloaded = row.getLong(row.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                return new JSONObject().put("state", status == DownloadManager.STATUS_PAUSED ? "paused" : "active")
                    .put("percent", total > 0 ? Math.min(100, Math.round(downloaded * 100.0 / total)) : -1).toString();
            }
        } catch (Exception ignored) {
            return "{\"state\":\"failed\"}";
        }
        return "{\"state\":\"none\"}";
    }

    synchronized String enqueue(String key, String title, String address) {
        String status = status(key);
        if (status.contains("\"ready\"") || status.contains("\"active\"") || status.contains("\"paused\"")) return "";
        Uri uri = Uri.parse(address);
        String path = uri.getLastPathSegment();
        String ext = path == null || !path.contains(".") ? "" : path.substring(path.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        if (!ext.matches("mp4|mkv|webm|mov|avi|m4v|mpg|mpeg|ts|wmv|flv|3gp|ogv|m2ts"))
            return "Sağlayıcı bu içerik için indirilebilir bir video dosyası sunmuyor.";
        String name = title.replaceAll("[\\p{Cntrl}/\\\\:*?\"<>|]", " ").trim();
        if (name.isEmpty()) name = "Kare Video";
        if (name.length() > 60) name = name.substring(0, 60);
        try {
            remove(key);
            DownloadManager.Request request = new DownloadManager.Request(uri)
                .setTitle(name)
                .addRequestHeader("User-Agent", "BMW-IPTV/1.0")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,
                    "Kare/" + name + " - " + UUID.randomUUID().toString().substring(0, 8) + "." + ext);
            long downloadId = manager.enqueue(request);
            if (!records.edit().putLong(key, downloadId).commit()) {
                manager.remove(downloadId);
                return "İndirme kaydedilemedi.";
            }
            return "";
        } catch (RuntimeException error) {
            return "İndirme başlatılamadı. Depolama alanını ve bağlantını kontrol et.";
        }
    }

    synchronized void remove(String key) {
        long id = id(key);
        if (id >= 0) manager.remove(id);
        records.edit().remove(key).apply();
    }

    Intent share(String key) {
        Uri uri = completedUri(key);
        if (uri == null) return null;
        String mime = manager.getMimeTypeForDownloadedFile(id(key));
        Intent intent = new Intent(Intent.ACTION_SEND)
            .setType(mime != null && mime.startsWith("video/") ? mime : "video/*")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.setClipData(ClipData.newRawUri("Kare video", uri));
        return intent;
    }
}
