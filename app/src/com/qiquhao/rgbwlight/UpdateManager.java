package com.qiquhao.rgbwlight;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * 更新检测：主源 = 分发站 /api/update，备用源 = GitHub Releases。
 */
public class UpdateManager {

    public static class Info {
        public String version;
        public String changelog;
        public String download;
        public String sha256;
        public String source;
        public long size;
    }

    public interface Callback {
        void onResult(Info info, boolean checked);
    }

    public static final String PRIMARY_API = "https://4992ae.thevibehosting.com/api/update?app=rgbwlight&ver=";
    public static final String BACKUP_API = "https://api.github.com/repos/qiquhao/rgbw-light-Releases/releases/latest";

    public static void check(final Context ctx, final String currentVersion, final Callback cb) {
        new Thread(new Runnable() {
            @Override public void run() {
                Info info = null;
                boolean checked = false;
                try {
                    String body = get(PRIMARY_API + currentVersion, null, 6000, 9000);
                    JSONObject o = new JSONObject(body);
                    checked = true;
                    if (o.optBoolean("has_update", false)) {
                        Info i = new Info();
                        i.version = o.optString("latest", "");
                        i.changelog = o.optString("changelog", "");
                        i.download = o.optString("download", "");
                        i.sha256 = o.optString("sha256", "");
                        i.size = o.optLong("size", 0);
                        i.source = "分发站";
                        if (compare(i.version, currentVersion) > 0 && i.download.length() > 0) info = i;
                    }
                } catch (Exception ignored) {
                }
                if (info == null && !checked) {
                    try {
                        String body = get(BACKUP_API, "application/vnd.github+json", 6000, 9000);
                        JSONObject o = new JSONObject(body);
                        checked = true;
                        String tag = o.optString("tag_name", "");
                        if (tag.startsWith("v") || tag.startsWith("V")) tag = tag.substring(1);
                        if (compare(tag, currentVersion) > 0) {
                            Info i = new Info();
                            i.version = tag;
                            i.changelog = o.optString("body", "");
                            JSONArray assets = o.optJSONArray("assets");
                            if (assets != null) {
                                for (int k = 0; k < assets.length(); k++) {
                                    JSONObject a = assets.optJSONObject(k);
                                    if (a == null) continue;
                                    String name = a.optString("name", "");
                                    if (name.toLowerCase().endsWith(".apk")) {
                                        i.download = a.optString("browser_download_url", "");
                                        i.size = a.optLong("size", 0);
                                        String digest = a.optString("digest", "");
                                        if (digest.startsWith("sha256:")) i.sha256 = digest.substring(7);
                                        break;
                                    }
                                }
                            }
                            i.source = "GitHub";
                            if (i.download.length() > 0) info = i;
                        }
                    } catch (Exception ignored) {
                    }
                }
                if (cb != null) cb.onResult(info, checked);
            }
        }).start();
    }

    private static String get(String urlStr, String accept, int connectTimeout, int readTimeout) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(connectTimeout);
        conn.setReadTimeout(readTimeout);
        conn.setRequestMethod("GET");
        conn.setRequestProperty("User-Agent", "rgbw-light-android");
        if (accept != null) conn.setRequestProperty("Accept", accept);
        int code = conn.getResponseCode();
        InputStream in = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
        if (in == null) throw new Exception("http " + code);
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
        in.close();
        conn.disconnect();
        if (code < 200 || code >= 300) throw new Exception("http " + code);
        return bos.toString("UTF-8");
    }

    public static int compare(String a, String b) {
        if (a == null) a = "";
        if (b == null) b = "";
        if (a.startsWith("v") || a.startsWith("V")) a = a.substring(1);
        if (b.startsWith("v") || b.startsWith("V")) b = b.substring(1);
        String[] pa = a.split("[^0-9]+");
        String[] pb = b.split("[^0-9]+");
        int n = Math.max(pa.length, pb.length);
        for (int i = 0; i < n; i++) {
            int x = 0, y = 0;
            try { if (i < pa.length && pa[i].length() > 0) x = Integer.parseInt(pa[i]); } catch (Exception ignored) {}
            try { if (i < pb.length && pb[i].length() > 0) y = Integer.parseInt(pb[i]); } catch (Exception ignored) {}
            if (x != y) return x > y ? 1 : -1;
        }
        return 0;
    }
}
