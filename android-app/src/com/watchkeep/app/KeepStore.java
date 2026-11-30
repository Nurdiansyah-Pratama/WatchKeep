package com.watchkeep.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class KeepStore {
    private static final String TAG = "WatchKeepStore";
    public static final int MAX_NOTES = 30;
    public static final int MAX_BODY_CHARS = 4000;
    public static final int MATH_WIDTH = 368;
    public static final int MATH_SLICE_MAX_H = 360;
    public static final int MATH_MAX_SLICES = 6;

    public static final String[] COLORS = new String[]{
            "#FBBF24", // Amber (Keep classic)
            "#34D399", // Emerald
            "#38BDF8", // Sky Blue
            "#A78BFA", // Purple
            "#FB7185", // Rose
            "#94A3B8"  // Slate
    };

    public static final class MathPage {
        public int index;
        public int w;
        public int h;
        public String cloudUrl;

        public MathPage(int idx, int w, int h, String url) {
            this.index = idx;
            this.w = w;
            this.h = h;
            this.cloudUrl = url != null ? url : "";
        }

        public JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("i", index);
                o.put("w", w);
                o.put("h", h);
                o.put("u", cloudUrl != null ? cloudUrl : "");
            } catch (Throwable ignored) {}
            return o;
        }

        public static MathPage fromJson(JSONObject o) {
            return new MathPage(
                    o.optInt("i", 0),
                    o.optInt("w", MATH_WIDTH),
                    o.optInt("h", 240),
                    o.optString("u", "")
            );
        }
    }

    public static final class NoteItem {
        public String id;
        public String title;
        public String body;
        public String color;
        public boolean checklist;
        public boolean mathMode;
        public int mathRev;
        public List<MathPage> pages = new ArrayList<>();
        public boolean pinned;
        public long updatedAt;

        public JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("id", id);
                o.put("title", title);
                o.put("body", body);
                o.put("color", color);
                o.put("checklist", checklist);
                o.put("math", mathMode);
                o.put("mathRev", mathRev);
                JSONArray pArr = new JSONArray();
                if (pages != null) {
                    for (MathPage mp : pages) pArr.put(mp.toJson());
                }
                o.put("pages", pArr);
                o.put("pinned", pinned);
                o.put("updatedAt", updatedAt);
            } catch (Throwable ignored) {}
            return o;
        }

        public static NoteItem fromJson(JSONObject o) {
            NoteItem n = new NoteItem();
            n.id = o.optString("id", "");
            n.title = o.optString("title", "Catatan");
            n.body = o.optString("body", "");
            n.color = o.optString("color", COLORS[0]);
            n.checklist = o.optBoolean("checklist", false);
            n.mathMode = o.optBoolean("math", false);
            n.mathRev = o.optInt("mathRev", 0);
            n.pages = new ArrayList<>();
            JSONArray pArr = o.optJSONArray("pages");
            if (pArr != null) {
                for (int i = 0; i < pArr.length(); i++) {
                    JSONObject po = pArr.optJSONObject(i);
                    if (po != null) n.pages.add(MathPage.fromJson(po));
                }
            }
            n.pinned = o.optBoolean("pinned", false);
            n.updatedAt = o.optLong("updatedAt", System.currentTimeMillis());
            return n;
        }
    }

    private static final Object LOCK = new Object();
    private static File keepDir;
    private static File notesFile;
    private static final List<NoteItem> notes = new ArrayList<>();
    private static int manifestRev = 1;
    private static boolean initialized = false;

    public static volatile boolean serverRunning = false;
    public static volatile boolean cloudOk = false;
    public static volatile String cloudStatus = "Menyiapkan sinkronisasi...";
    public static volatile long lastWatchSyncMs = 0L;
    public static volatile Runnable onStateChanged = null;

    private static final ExecutorService netExec = Executors.newSingleThreadExecutor();

    public static void init(Context ctx) {
        synchronized (LOCK) {
            if (initialized) return;
            keepDir = new File(ctx.getFilesDir(), "keep");
            if (!keepDir.exists()) keepDir.mkdirs();
            notesFile = new File(keepDir, "notes.json");
            loadFromDiskLocked();
            initialized = true;
        }
        syncToCloudAsync();
    }

    public static boolean looksLikeLatex(String text) {
        if (text == null || text.isEmpty()) return false;
        return text.contains("$$")
                || text.contains("\\[")
                || text.contains("\\(")
                || text.contains("\\frac")
                || text.contains("\\sqrt")
                || text.contains("\\int")
                || text.contains("\\sum")
                || text.contains("\\lim")
                || text.contains("\\begin{")
                || (text.indexOf('$') >= 0 && text.indexOf('$') != text.lastIndexOf('$'));
    }

    public static File getMathSliceFile(String noteId, int pageIdx) {
        return new File(keepDir, "math_" + noteId + "_" + pageIdx + ".jpg");
    }

    public static byte[] getMathImageBytes(String key) {
        if (key == null || key.contains("..") || key.contains("/")) return null;
        File f = new File(keepDir, "math_" + key + ".jpg");
        if (!f.exists()) return null;
        return readFileBytes(f);
    }

    private static void deleteMathFilesLocked(String noteId) {
        for (int i = 0; i < 12; i++) {
            File f = getMathSliceFile(noteId, i);
            if (f.exists()) f.delete();
        }
    }

    private static void loadFromDiskLocked() {
        notes.clear();
        if (!notesFile.exists()) return;
        try {
            byte[] data = readFileBytes(notesFile);
            if (data == null || data.length == 0) return;
            JSONObject root = new JSONObject(new String(data, StandardCharsets.UTF_8));
            manifestRev = root.optInt("rev", 1);
            JSONArray arr = root.optJSONArray("notes");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    NoteItem n = NoteItem.fromJson(arr.getJSONObject(i));
                    if (n.id != null && !n.id.isEmpty()) notes.add(n);
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "loadFromDisk failed: " + t.getMessage());
        }
    }

    private static void saveToDiskLocked() {
        try {
            JSONObject root = new JSONObject();
            root.put("rev", manifestRev);
            JSONArray arr = new JSONArray();
            for (NoteItem n : notes) arr.put(n.toJson());
            root.put("notes", arr);
            FileOutputStream fos = new FileOutputStream(notesFile);
            fos.write(root.toString().getBytes(StandardCharsets.UTF_8));
            fos.flush();
            fos.close();
        } catch (Throwable t) {
            Log.e(TAG, "saveToDisk failed: " + t.getMessage());
        }
    }

    private static void sortPinnedLocked() {
        List<NoteItem> pinnedList = new ArrayList<>();
        List<NoteItem> normalList = new ArrayList<>();
        for (NoteItem n : notes) {
            if (n.pinned) pinnedList.add(n);
            else normalList.add(n);
        }
        notes.clear();
        notes.addAll(pinnedList);
        notes.addAll(normalList);
    }

    // Slice a tall rendered KaTeX bitmap (width = 368px) into clean vertical Watch S4 slices!
    public static List<Bitmap> sliceMathBitmap(Bitmap fullBmp) {
        List<Bitmap> slices = new ArrayList<>();
        if (fullBmp == null || fullBmp.getWidth() <= 0 || fullBmp.getHeight() <= 0) return slices;

        Bitmap scaled = fullBmp;
        if (fullBmp.getWidth() != MATH_WIDTH) {
            int newH = Math.max(80, Math.round(fullBmp.getHeight() * ((float) MATH_WIDTH / fullBmp.getWidth())));
            scaled = Bitmap.createScaledBitmap(fullBmp, MATH_WIDTH, newH, true);
        }

        int totalH = scaled.getHeight();
        int y = 0;
        while (y < totalH && slices.size() < MATH_MAX_SLICES) {
            int h = Math.min(MATH_SLICE_MAX_H, totalH - y);
            if (h < 20 && !slices.isEmpty()) break;
            Bitmap piece = Bitmap.createBitmap(scaled, 0, y, MATH_WIDTH, h);
            slices.add(piece);
            y += h;
        }
        return slices;
    }

    public static NoteItem addNote(
            String title,
            String body,
            String color,
            boolean checklist,
            boolean mathMode,
            boolean pinned,
            List<Bitmap> mathSlices) {
        String cleanBody = body == null ? "" : body.trim();
        if (cleanBody.length() > MAX_BODY_CHARS) cleanBody = cleanBody.substring(0, MAX_BODY_CHARS);
        String cleanTitle = title == null ? "" : title.trim();
        if (cleanTitle.isEmpty()) {
            String firstLine = cleanBody.split("\\r?\\n")[0].replace("$", "").replace("#", "").trim();
            cleanTitle = firstLine.isEmpty() ? (mathMode ? "Rumus LaTeX" : "Catatan Baru") : firstLine;
        }
        if (cleanTitle.length() > 36) cleanTitle = cleanTitle.substring(0, 36);

        NoteItem n = new NoteItem();
        n.id = "k" + Long.toString(System.currentTimeMillis(), 36);
        n.title = cleanTitle;
        n.body = cleanBody;
        n.color = (color == null || color.isEmpty()) ? COLORS[0] : color;
        n.checklist = !mathMode && checklist;
        n.mathMode = mathMode && mathSlices != null && !mathSlices.isEmpty();
        n.mathRev = n.mathMode ? 1 : 0;
        n.pinned = pinned;
        n.updatedAt = System.currentTimeMillis();

        final List<byte[]> jpegList = new ArrayList<>();
        synchronized (LOCK) {
            if (n.mathMode) {
                for (int i = 0; i < mathSlices.size(); i++) {
                    Bitmap bmp = mathSlices.get(i);
                    byte[] jpg = compressJpeg(bmp, 90);
                    writeFileBytes(getMathSliceFile(n.id, i), jpg);
                    jpegList.add(jpg);
                    n.pages.add(new MathPage(i, bmp.getWidth(), bmp.getHeight(), ""));
                }
            }
            notes.add(0, n);
            sortPinnedLocked();
            while (notes.size() > MAX_NOTES) {
                NoteItem dropped = notes.remove(notes.size() - 1);
                deleteMathFilesLocked(dropped.id);
            }
            manifestRev++;
            saveToDiskLocked();
        }
        notifyUi();
        if (n.mathMode && !jpegList.isEmpty()) {
            uploadMathSlicesAndSyncAsync(n.id, n.mathRev, jpegList);
        } else {
            syncToCloudAsync();
        }
        return n;
    }

    public static void updateNote(
            String id,
            String title,
            String body,
            String color,
            boolean checklist,
            boolean mathMode,
            boolean pinned,
            List<Bitmap> mathSlices) {
        String cleanBody = body == null ? "" : body.trim();
        if (cleanBody.length() > MAX_BODY_CHARS) cleanBody = cleanBody.substring(0, MAX_BODY_CHARS);
        String cleanTitle = title == null ? "" : title.trim();
        if (cleanTitle.isEmpty()) {
            String firstLine = cleanBody.split("\\r?\\n")[0].replace("$", "").replace("#", "").trim();
            cleanTitle = firstLine.isEmpty() ? "Catatan" : firstLine;
        }
        if (cleanTitle.length() > 36) cleanTitle = cleanTitle.substring(0, 36);

        final List<byte[]> jpegList = new ArrayList<>();
        int newMathRev = 0;
        boolean uploadSlices = false;

        synchronized (LOCK) {
            for (NoteItem n : notes) {
                if (n.id.equals(id)) {
                    n.title = cleanTitle;
                    n.body = cleanBody;
                    n.color = (color == null || color.isEmpty()) ? n.color : color;
                    n.checklist = !mathMode && checklist;
                    n.pinned = pinned;
                    n.updatedAt = System.currentTimeMillis();

                    if (mathMode && mathSlices != null && !mathSlices.isEmpty()) {
                        deleteMathFilesLocked(n.id);
                        n.mathMode = true;
                        n.mathRev = Math.max(1, n.mathRev + 1);
                        newMathRev = n.mathRev;
                        n.pages.clear();
                        for (int i = 0; i < mathSlices.size(); i++) {
                            Bitmap bmp = mathSlices.get(i);
                            byte[] jpg = compressJpeg(bmp, 90);
                            writeFileBytes(getMathSliceFile(n.id, i), jpg);
                            jpegList.add(jpg);
                            n.pages.add(new MathPage(i, bmp.getWidth(), bmp.getHeight(), ""));
                        }
                        uploadSlices = true;
                    } else if (!mathMode) {
                        deleteMathFilesLocked(n.id);
                        n.mathMode = false;
                        n.pages.clear();
                    }
                    break;
                }
            }
            sortPinnedLocked();
            manifestRev++;
            saveToDiskLocked();
        }
        notifyUi();
        if (uploadSlices) {
            uploadMathSlicesAndSyncAsync(id, newMathRev, jpegList);
        } else {
            syncToCloudAsync();
        }
    }

    public static void moveNote(String id, int delta) {
        synchronized (LOCK) {
            int idx = -1;
            for (int i = 0; i < notes.size(); i++) {
                if (notes.get(i).id.equals(id)) { idx = i; break; }
            }
            if (idx < 0) return;
            int dst = idx + delta;
            if (dst < 0 || dst >= notes.size()) return;
            NoteItem cur = notes.remove(idx);
            notes.add(dst, cur);
            manifestRev++;
            saveToDiskLocked();
        }
        notifyUi();
        syncToCloudAsync();
    }

    public static void deleteNote(String id) {
        synchronized (LOCK) {
            for (int i = 0; i < notes.size(); i++) {
                if (notes.get(i).id.equals(id)) {
                    notes.remove(i);
                    break;
                }
            }
            deleteMathFilesLocked(id);
            manifestRev++;
            saveToDiskLocked();
        }
        notifyUi();
        syncToCloudAsync();
    }

    public static List<NoteItem> getNotesSnapshot() {
        synchronized (LOCK) {
            return new ArrayList<>(notes);
        }
    }

    public static String buildPayloadJson() {
        JSONObject root = new JSONObject();
        try {
            synchronized (LOCK) {
                root.put("rev", manifestRev);
                root.put("port", KeepConfig.PORT);
                JSONArray ipsArr = new JSONArray();
                for (String ip : getLocalIpv4s()) ipsArr.put(ip);
                root.put("ips", ipsArr);
                JSONArray arr = new JSONArray();
                for (NoteItem n : notes) arr.put(n.toJson());
                root.put("notes", arr);
            }
        } catch (Throwable ignored) {}
        return root.toString();
    }

    private static void uploadMathSlicesAndSyncAsync(final String noteId, final int expectedRev, final List<byte[]> jpegs) {
        netExec.execute(new Runnable() {
            @Override
            public void run() {
                cloudStatus = "Mengunggah gambar rumus (" + jpegs.size() + " hal)...";
                notifyUi();
                for (int i = 0; i < jpegs.size(); i++) {
                    String url = uploadImageToUguu(jpegs.get(i), "math_" + noteId + "_" + i + ".jpg");
                    if (url != null && url.startsWith("https://")) {
                        synchronized (LOCK) {
                            for (NoteItem n : notes) {
                                if (n.id.equals(noteId) && n.mathRev == expectedRev && i < n.pages.size()) {
                                    n.pages.get(i).cloudUrl = url;
                                    break;
                                }
                            }
                            saveToDiskLocked();
                        }
                    }
                }
                pushManifestNow();
            }
        });
    }

    public static void syncToCloudAsync() {
        netExec.execute(new Runnable() {
            @Override
            public void run() {
                // Ensure any math page missing cloudUrl gets uploaded cleanly
                List<NoteItem> snap = getNotesSnapshot();
                for (NoteItem n : snap) {
                    if (n.mathMode && n.pages != null) {
                        for (int i = 0; i < n.pages.size(); i++) {
                            MathPage mp = n.pages.get(i);
                            if (mp.cloudUrl == null || mp.cloudUrl.isEmpty()) {
                                byte[] bytes = readFileBytes(getMathSliceFile(n.id, i));
                                if (bytes != null && bytes.length > 0) {
                                    String url = uploadImageToUguu(bytes, "math_" + n.id + "_" + i + ".jpg");
                                    if (url != null && url.startsWith("https://")) {
                                        synchronized (LOCK) {
                                            for (NoteItem cur : notes) {
                                                if (cur.id.equals(n.id) && i < cur.pages.size()) {
                                                    cur.pages.get(i).cloudUrl = url;
                                                    break;
                                                }
                                            }
                                            saveToDiskLocked();
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                pushManifestNow();
            }
        });
    }

    private static void pushManifestNow() {
        HttpURLConnection conn = null;
        try {
            String json = buildPayloadJson();
            conn = (HttpURLConnection) new URL(KeepConfig.RELAY_URL).openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "text/plain");
            conn.setRequestProperty("User-Agent", "WatchKeep/1.1");
            byte[] payload = json.getBytes(StandardCharsets.UTF_8);
            conn.setFixedLengthStreamingMode(payload.length);
            OutputStream os = conn.getOutputStream();
            os.write(payload);
            os.flush();
            os.close();
            int code = conn.getResponseCode();
            cloudOk = (code >= 200 && code < 300);
            cloudStatus = cloudOk ? "Siap Sync (Direct + Cloud OK)" : "Direct HP OK · Cloud HTTP " + code;
            Log.i(TAG, "Keep push -> HTTP " + code);
        } catch (Throwable t) {
            cloudOk = false;
            cloudStatus = "Direct HP OK · Cloud offline";
            Log.w(TAG, "Keep push failed: " + t.getMessage());
        } finally {
            if (conn != null) conn.disconnect();
            notifyUi();
        }
    }

    private static String uploadImageToUguu(byte[] imgBytes, String filename) {
        HttpURLConnection conn = null;
        try {
            String boundary = "----WatchKeepMath" + System.currentTimeMillis();
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            String head = "--" + boundary + "\r\n"
                    + "Content-Disposition: form-data; name=\"files[]\"; filename=\"" + filename + "\"\r\n"
                    + "Content-Type: image/jpeg\r\n\r\n";
            String tail = "\r\n--" + boundary + "--\r\n";
            body.write(head.getBytes(StandardCharsets.UTF_8));
            body.write(imgBytes);
            body.write(tail.getBytes(StandardCharsets.UTF_8));
            byte[] payload = body.toByteArray();

            conn = (HttpURLConnection) new URL(KeepConfig.CLOUD_UPLOAD_URL).openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(12000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
            conn.setRequestProperty("User-Agent", "WatchKeep/1.1");
            conn.setFixedLengthStreamingMode(payload.length);
            OutputStream os = conn.getOutputStream();
            os.write(payload);
            os.flush();
            os.close();
            int code = conn.getResponseCode();
            if (code >= 200 && code < 300) {
                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                br.close();
                String resp = sb.toString().trim();
                if (resp.startsWith("https://")) {
                    Log.i(TAG, "Math slice uploaded: " + resp);
                    return resp;
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "Math slice upload err: " + t.getMessage());
        } finally {
            if (conn != null) conn.disconnect();
        }
        return "";
    }

    public static List<String> getLocalIpv4s() {
        List<String> wifi = new ArrayList<>();
        List<String> other = new ArrayList<>();
        try {
            Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
            while (ifaces != null && ifaces.hasMoreElements()) {
                NetworkInterface nif = ifaces.nextElement();
                if (!nif.isUp() || nif.isLoopback()) continue;
                String name = nif.getName() != null ? nif.getName().toLowerCase() : "";
                if (name.startsWith("dummy") || name.startsWith("ap")) continue;
                Enumeration<InetAddress> addrs = nif.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress addr = addrs.nextElement();
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress()) {
                        String ip = addr.getHostAddress();
                        if (ip != null && !ip.isEmpty()) {
                            if (name.startsWith("wlan")) wifi.add(ip);
                            else other.add(ip);
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
        wifi.addAll(other);
        return wifi;
    }

    public static void markWatchSynced() {
        lastWatchSyncMs = System.currentTimeMillis();
        notifyUi();
    }

    private static void notifyUi() {
        Runnable cb = onStateChanged;
        if (cb != null) cb.run();
    }

    private static byte[] compressJpeg(Bitmap bmp, int quality) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        bmp.compress(Bitmap.CompressFormat.JPEG, quality, baos);
        return baos.toByteArray();
    }

    private static byte[] readFileBytes(File f) {
        try {
            FileInputStream fis = new FileInputStream(f);
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = fis.read(buf)) > 0) baos.write(buf, 0, n);
            fis.close();
            return baos.toByteArray();
        } catch (Throwable t) {
            return null;
        }
    }

    private static void writeFileBytes(File f, byte[] data) {
        try {
            FileOutputStream fos = new FileOutputStream(f);
            fos.write(data);
            fos.flush();
            fos.close();
        } catch (Throwable t) {
            Log.e(TAG, "writeFileBytes failed: " + t.getMessage());
        }
    }
}
