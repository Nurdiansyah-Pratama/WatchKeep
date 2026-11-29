package com.watchkeep.app;

import android.content.Context;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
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
    public static final int MAX_BODY_CHARS = 3500;

    public static final String[] COLORS = new String[]{
            "#FBBF24", // Amber (Keep classic)
            "#34D399", // Emerald
            "#38BDF8", // Sky Blue
            "#A78BFA", // Purple
            "#FB7185", // Rose
            "#94A3B8"  // Slate
    };

    public static final class NoteItem {
        public String id;
        public String title;
        public String body;
        public String color;
        public boolean checklist;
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

    public static NoteItem addNote(String title, String body, String color, boolean checklist, boolean pinned) {
        String cleanBody = body == null ? "" : body.trim();
        if (cleanBody.length() > MAX_BODY_CHARS) cleanBody = cleanBody.substring(0, MAX_BODY_CHARS);
        String cleanTitle = title == null ? "" : title.trim();
        if (cleanTitle.isEmpty()) {
            // Auto-derive title from first line of body if left empty
            String firstLine = cleanBody.split("\\r?\\n")[0].trim();
            cleanTitle = firstLine.isEmpty() ? "Catatan Baru" : firstLine;
        }
        if (cleanTitle.length() > 36) cleanTitle = cleanTitle.substring(0, 36);

        NoteItem n = new NoteItem();
        n.id = "k" + Long.toString(System.currentTimeMillis(), 36);
        n.title = cleanTitle;
        n.body = cleanBody;
        n.color = (color == null || color.isEmpty()) ? COLORS[0] : color;
        n.checklist = checklist;
        n.pinned = pinned;
        n.updatedAt = System.currentTimeMillis();

        synchronized (LOCK) {
            notes.add(0, n);
            sortPinnedLocked();
            while (notes.size() > MAX_NOTES) {
                notes.remove(notes.size() - 1);
            }
            manifestRev++;
            saveToDiskLocked();
        }
        notifyUi();
        syncToCloudAsync();
        return n;
    }

    public static void updateNote(String id, String title, String body, String color, boolean checklist, boolean pinned) {
        String cleanBody = body == null ? "" : body.trim();
        if (cleanBody.length() > MAX_BODY_CHARS) cleanBody = cleanBody.substring(0, MAX_BODY_CHARS);
        String cleanTitle = title == null ? "" : title.trim();
        if (cleanTitle.isEmpty()) {
            String firstLine = cleanBody.split("\\r?\\n")[0].trim();
            cleanTitle = firstLine.isEmpty() ? "Catatan" : firstLine;
        }
        if (cleanTitle.length() > 36) cleanTitle = cleanTitle.substring(0, 36);

        synchronized (LOCK) {
            for (NoteItem n : notes) {
                if (n.id.equals(id)) {
                    n.title = cleanTitle;
                    n.body = cleanBody;
                    n.color = (color == null || color.isEmpty()) ? n.color : color;
                    n.checklist = checklist;
                    n.pinned = pinned;
                    n.updatedAt = System.currentTimeMillis();
                    break;
                }
            }
            sortPinnedLocked();
            manifestRev++;
            saveToDiskLocked();
        }
        notifyUi();
        syncToCloudAsync();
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

    public static void syncToCloudAsync() {
        netExec.execute(new Runnable() {
            @Override
            public void run() {
                HttpURLConnection conn = null;
                try {
                    String json = buildPayloadJson();
                    conn = (HttpURLConnection) new URL(KeepConfig.RELAY_URL).openConnection();
                    conn.setRequestMethod("POST");
                    conn.setConnectTimeout(8000);
                    conn.setReadTimeout(8000);
                    conn.setDoOutput(true);
                    conn.setRequestProperty("Content-Type", "text/plain");
                    conn.setRequestProperty("User-Agent", "WatchKeep/1.0");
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
        });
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
}
