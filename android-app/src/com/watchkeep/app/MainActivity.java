package com.watchkeep.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

public class MainActivity extends Activity {
    private TextView tvStatus;
    private TextView tvSubStatus;
    private LinearLayout listContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        KeepStore.init(getApplicationContext());
        startKeepService();
        requestNotifPermIfNeeded();
        buildUi();

        KeepStore.onStateChanged = new Runnable() {
            @Override
            public void run() {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        refreshUi();
                    }
                });
            }
        };

        handleIncomingShare(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIncomingShare(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        startKeepService();
        refreshUi();
    }

    @Override
    protected void onDestroy() {
        KeepStore.onStateChanged = null;
        super.onDestroy();
    }

    private void startKeepService() {
        try {
            Intent svc = new Intent(this, KeepHttpService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(svc);
            } else {
                startService(svc);
            }
        } catch (Throwable ignored) {}
    }

    private void requestNotifPermIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 202);
            }
        }
    }

    private void handleIncomingShare(Intent intent) {
        if (intent == null) return;
        if (Intent.ACTION_SEND.equals(intent.getAction()) && "text/plain".equals(intent.getType())) {
            String sharedText = intent.getStringExtra(Intent.EXTRA_TEXT);
            String sharedTitle = intent.getStringExtra(Intent.EXTRA_SUBJECT);
            if (sharedText != null && !sharedText.trim().isEmpty()) {
                showNoteEditor(null, sharedTitle != null ? sharedTitle : "", sharedText.trim());
            }
        }
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#0D1017"));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(42), dp(18), dp(30));

        TextView title = new TextView(this);
        title.setText("WatchKeep");
        title.setTextColor(Color.parseColor("#FBBF24"));
        title.setTextSize(27);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Simpan Catatan & Checklist Offline di Xiaomi Watch S4");
        subtitle.setTextColor(Color.parseColor("#94A3B8"));
        subtitle.setTextSize(13.5f);
        subtitle.setPadding(0, dp(3), 0, dp(16));
        root.addView(subtitle);

        // Status Card
        LinearLayout statusCard = makeCard("#151A24", "#263042");
        tvStatus = new TextView(this);
        tvStatus.setTextColor(Color.parseColor("#34D399"));
        tvStatus.setTextSize(14);
        tvStatus.setTypeface(Typeface.DEFAULT_BOLD);
        statusCard.addView(tvStatus);

        tvSubStatus = new TextView(this);
        tvSubStatus.setTextColor(Color.parseColor("#CBD5E1"));
        tvSubStatus.setTextSize(12.5f);
        tvSubStatus.setPadding(0, dp(5), 0, 0);
        statusCard.addView(tvSubStatus);
        root.addView(statusCard);

        // Action Row
        LinearLayout actionRow = new LinearLayout(this);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams arLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        arLp.topMargin = dp(14);
        actionRow.setLayoutParams(arLp);

        Button btnAdd = makeButton("+ CATATAN BARU", "#F59E0B", Color.parseColor("#1C1302"));
        LinearLayout.LayoutParams b1Lp = new LinearLayout.LayoutParams(0, dp(48), 1.55f);
        b1Lp.rightMargin = dp(8);
        btnAdd.setLayoutParams(b1Lp);
        btnAdd.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showNoteEditor(null, "", "");
            }
        });
        actionRow.addView(btnAdd);

        Button btnSync = makeButton("SYNC CLOUD", "#1E293B", Color.parseColor("#FBBF24"));
        LinearLayout.LayoutParams b2Lp = new LinearLayout.LayoutParams(0, dp(48), 1.0f);
        btnSync.setLayoutParams(b2Lp);
        btnSync.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                KeepStore.syncToCloudAsync();
                Toast.makeText(MainActivity.this, "Sinkronisasi diperbarui — tap SYNC di WatchKeep jam!", Toast.LENGTH_SHORT).show();
            }
        });
        actionRow.addView(btnSync);
        root.addView(actionRow);

        TextView secLabel = new TextView(this);
        secLabel.setText("DAFTAR CATATAN DI JAM (TAP KARTU UNTUK EDIT)");
        secLabel.setTextColor(Color.parseColor("#64748B"));
        secLabel.setTextSize(11.5f);
        secLabel.setTypeface(Typeface.DEFAULT_BOLD);
        secLabel.setPadding(dp(2), dp(20), 0, dp(8));
        root.addView(secLabel);

        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(listContainer);

        // Help Tip Card
        LinearLayout tipCard = makeCard("#121721", "#202A3A");
        LinearLayout.LayoutParams tipLp = (LinearLayout.LayoutParams) tipCard.getLayoutParams();
        tipLp.topMargin = dp(16);
        TextView tip = new TextView(this);
        tip.setText("Cara pakai:\n"
                + "1. Tekan + CATATAN BARU (atau Share teks dari WhatsApp / Google Keep / Browser ke WatchKeep).\n"
                + "2. Aktifkan Mode Checklist jika ingin daftar bisa dicentang langsung di layar jam.\n"
                + "3. Buka WatchKeep di Xiaomi Watch S4 lalu tap SYNC — semua catatan tersimpan OFFLINE di jam!\n"
                + "4. Di jam tersedia tombol A-/A+ untuk ubah ukuran huruf saat membaca.");
        tip.setTextColor(Color.parseColor("#94A3B8"));
        tip.setTextSize(12);
        tip.setLineSpacing(dp(3), 1f);
        tipCard.addView(tip);
        root.addView(tipCard);

        scroll.addView(root);
        setContentView(scroll);
        refreshUi();
    }

    private void refreshUi() {
        List<KeepStore.NoteItem> list = KeepStore.getNotesSnapshot();
        List<String> ips = KeepStore.getLocalIpv4s();
        String ipStr = ips.isEmpty() ? "-" : ips.get(0);

        tvStatus.setText("● " + KeepStore.cloudStatus + "  ·  " + list.size() + " catatan");
        String lastSync = "Belum pernah sinkron dari jam";
        if (KeepStore.lastWatchSyncMs > 0) {
            long sec = Math.max(0, (System.currentTimeMillis() - KeepStore.lastWatchSyncMs) / 1000);
            if (sec < 60) lastSync = "Jam terakhir sinkron: " + sec + " dtk lalu";
            else lastSync = "Jam terakhir sinkron: " + (sec / 60) + " mnt lalu";
        }
        tvSubStatus.setText("IP Lokal HP: " + ipStr + ":" + KeepConfig.PORT + "  ·  " + lastSync);

        listContainer.removeAllViews();
        if (list.isEmpty()) {
            LinearLayout empty = makeCard("#131823", "#232D3F");
            TextView tv = new TextView(this);
            tv.setText("Belum ada catatan.\nTekan + CATATAN BARU untuk membuat catatan teks atau checklist yang bisa dibaca offline di jam.");
            tv.setTextColor(Color.parseColor("#94A3B8"));
            tv.setTextSize(13.5f);
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(dp(8), dp(18), dp(8), dp(18));
            empty.addView(tv);
            listContainer.addView(empty);
            return;
        }

        for (int i = 0; i < list.size(); i++) {
            final KeepStore.NoteItem note = list.get(i);
            final int index = i;
            final int total = list.size();

            int accentColor;
            try { accentColor = Color.parseColor(note.color); } catch (Throwable t) { accentColor = Color.parseColor("#FBBF24"); }

            LinearLayout card = makeCard("#161C28", "#273247");
            LinearLayout.LayoutParams clp = (LinearLayout.LayoutParams) card.getLayoutParams();
            clp.bottomMargin = dp(10);

            LinearLayout topRow = new LinearLayout(this);
            topRow.setOrientation(LinearLayout.HORIZONTAL);
            topRow.setGravity(Gravity.CENTER_VERTICAL);

            // Color bar accent on left
            View bar = new View(this);
            GradientDrawable barBg = new GradientDrawable();
            barBg.setColor(accentColor);
            barBg.setCornerRadius(dp(4));
            bar.setBackground(barBg);
            LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(dp(6), dp(54));
            barLp.rightMargin = dp(12);
            bar.setLayoutParams(barLp);
            topRow.addView(bar);

            LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            info.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            info.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showNoteEditor(note, note.title, note.body);
                }
            });

            String tag = "#" + (index + 1)
                    + (note.pinned ? "  ·  PIN" : "")
                    + (note.checklist ? "  ·  CHECKLIST" : "  ·  TEKS");
            TextView tvTag = new TextView(this);
            tvTag.setText(tag);
            tvTag.setTextColor(accentColor);
            tvTag.setTextSize(11);
            tvTag.setTypeface(Typeface.DEFAULT_BOLD);
            info.addView(tvTag);

            TextView tvTitle = new TextView(this);
            tvTitle.setText(note.title);
            tvTitle.setTextColor(Color.WHITE);
            tvTitle.setTextSize(16.5f);
            tvTitle.setTypeface(Typeface.DEFAULT_BOLD);
            tvTitle.setPadding(0, dp(2), 0, dp(3));
            info.addView(tvTitle);

            String snippet = note.body.replace("\r", "").replace("\n", " · ");
            if (snippet.length() > 90) snippet = snippet.substring(0, 90) + "...";
            TextView tvSnippet = new TextView(this);
            tvSnippet.setText(snippet.isEmpty() ? "(Kosong)" : snippet);
            tvSnippet.setTextColor(Color.parseColor("#94A3B8"));
            tvSnippet.setTextSize(12.5f);
            tvSnippet.setMaxLines(2);
            info.addView(tvSnippet);

            topRow.addView(info);
            card.addView(topRow);

            // Control Row
            LinearLayout ctrlRow = new LinearLayout(this);
            ctrlRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams crLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            crLp.topMargin = dp(10);
            ctrlRow.setLayoutParams(crLp);

            Button bUp = makeSmallBtn("▲ Naik", index > 0 ? "#1E293B" : "#111827", index > 0 ? Color.WHITE : Color.parseColor("#475569"));
            bUp.setEnabled(index > 0);
            bUp.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { KeepStore.moveNote(note.id, -1); }
            });
            ctrlRow.addView(bUp);

            Button bDown = makeSmallBtn("▼ Turun", index < total - 1 ? "#1E293B" : "#111827", index < total - 1 ? Color.WHITE : Color.parseColor("#475569"));
            bDown.setEnabled(index < total - 1);
            bDown.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { KeepStore.moveNote(note.id, 1); }
            });
            ctrlRow.addView(bDown);

            Button bEdit = makeSmallBtn("Edit", "#2C2310", Color.parseColor("#FBBF24"));
            bEdit.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { showNoteEditor(note, note.title, note.body); }
            });
            ctrlRow.addView(bEdit);

            Button bDel = makeSmallBtn("Hapus", "#3B131A", Color.parseColor("#FB7185"));
            bDel.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { confirmDelete(note); }
            });
            ctrlRow.addView(bDel);

            card.addView(ctrlRow);
            listContainer.addView(card);
        }
    }

    private void showNoteEditor(final KeepStore.NoteItem existing, String initTitle, String initBody) {
        final boolean isEdit = (existing != null);
        final String[] chosenColor = new String[]{isEdit ? existing.color : KeepStore.COLORS[0]};

        ScrollView sv = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(14), dp(18), dp(10));
        box.setBackgroundColor(Color.parseColor("#111622"));

        TextView lTitle = new TextView(this);
        lTitle.setText("Judul Catatan:");
        lTitle.setTextColor(Color.parseColor("#94A3B8"));
        lTitle.setTextSize(12);
        box.addView(lTitle);

        final EditText etTitle = new EditText(this);
        etTitle.setText(initTitle != null ? initTitle : "");
        etTitle.setHint("Contoh: Belanja, Jadwal, Rumus, Password");
        etTitle.setHintTextColor(Color.parseColor("#64748B"));
        etTitle.setTextColor(Color.WHITE);
        etTitle.setSingleLine(true);
        etTitle.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable etBg1 = new GradientDrawable();
        etBg1.setColor(Color.parseColor("#1E293B"));
        etBg1.setCornerRadius(dp(10));
        etTitle.setBackground(etBg1);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tLp.topMargin = dp(4);
        tLp.bottomMargin = dp(12);
        etTitle.setLayoutParams(tLp);
        box.addView(etTitle);

        TextView lBody = new TextView(this);
        lBody.setText("Isi Catatan (untuk Checklist, pisahkan per baris):");
        lBody.setTextColor(Color.parseColor("#94A3B8"));
        lBody.setTextSize(12);
        box.addView(lBody);

        final EditText etBody = new EditText(this);
        etBody.setText(initBody != null ? initBody : "");
        etBody.setHint("Ketik atau tempel catatan di sini...");
        etBody.setHintTextColor(Color.parseColor("#64748B"));
        etBody.setTextColor(Color.WHITE);
        etBody.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        etBody.setMinLines(5);
        etBody.setMaxLines(12);
        etBody.setGravity(Gravity.TOP | Gravity.START);
        etBody.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable etBg2 = new GradientDrawable();
        etBg2.setColor(Color.parseColor("#1E293B"));
        etBg2.setCornerRadius(dp(10));
        etBody.setBackground(etBg2);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bLp.topMargin = dp(4);
        bLp.bottomMargin = dp(12);
        etBody.setLayoutParams(bLp);
        box.addView(etBody);

        // Color picker row
        TextView lCol = new TextView(this);
        lCol.setText("Warna Kartu:");
        lCol.setTextColor(Color.parseColor("#94A3B8"));
        lCol.setTextSize(12);
        box.addView(lCol);

        LinearLayout colRow = new LinearLayout(this);
        colRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        colLp.topMargin = dp(6);
        colLp.bottomMargin = dp(10);
        colRow.setLayoutParams(colLp);

        final View[] dots = new View[KeepStore.COLORS.length];
        final Runnable styleDots = new Runnable() {
            @Override
            public void run() {
                for (int i = 0; i < KeepStore.COLORS.length; i++) {
                    boolean active = KeepStore.COLORS[i].equalsIgnoreCase(chosenColor[0]);
                    GradientDrawable gd = new GradientDrawable();
                    gd.setShape(GradientDrawable.OVAL);
                    gd.setColor(Color.parseColor(KeepStore.COLORS[i]));
                    gd.setStroke(active ? dp(3) : dp(1), active ? Color.WHITE : Color.parseColor("#334155"));
                    dots[i].setBackground(gd);
                }
            }
        };
        for (int i = 0; i < KeepStore.COLORS.length; i++) {
            final int ci = i;
            View dot = new View(this);
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(dp(34), dp(34));
            dLp.rightMargin = dp(10);
            dot.setLayoutParams(dLp);
            dot.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    chosenColor[0] = KeepStore.COLORS[ci];
                    styleDots.run();
                }
            });
            dots[i] = dot;
            colRow.addView(dot);
        }
        styleDots.run();
        box.addView(colRow);

        final CheckBox cbChecklist = new CheckBox(this);
        cbChecklist.setText("Mode Checklist (tiap baris bisa dicentang di jam)");
        cbChecklist.setTextColor(Color.WHITE);
        cbChecklist.setTextSize(13);
        cbChecklist.setChecked(isEdit && existing.checklist);
        box.addView(cbChecklist);

        final CheckBox cbPin = new CheckBox(this);
        cbPin.setText("Pin ke paling atas (tampil pertama di jam)");
        cbPin.setTextColor(Color.WHITE);
        cbPin.setTextSize(13);
        cbPin.setChecked(isEdit && existing.pinned);
        box.addView(cbPin);

        sv.addView(box);

        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(isEdit ? "Edit Catatan" : "Catatan Baru ke WatchKeep")
                .setView(sv)
                .setPositiveButton(isEdit ? "SIMPAN" : "SIMPAN & UPLOAD", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String t = etTitle.getText().toString().trim();
                        String b = etBody.getText().toString().trim();
                        if (t.isEmpty() && b.isEmpty()) {
                            Toast.makeText(MainActivity.this, "Catatan tidak boleh kosong!", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (isEdit) {
                            KeepStore.updateNote(existing.id, t, b, chosenColor[0], cbChecklist.isChecked(), cbPin.isChecked());
                            Toast.makeText(MainActivity.this, "Catatan diperbarui! Tap SYNC di Watch S4.", Toast.LENGTH_SHORT).show();
                        } else {
                            KeepStore.addNote(t, b, chosenColor[0], cbChecklist.isChecked(), cbPin.isChecked());
                            Toast.makeText(MainActivity.this, "Tersimpan! Buka WatchKeep di jam lalu tap SYNC.", Toast.LENGTH_SHORT).show();
                        }
                        refreshUi();
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void confirmDelete(final KeepStore.NoteItem note) {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Hapus \"" + note.title + "\"?")
                .setMessage("Catatan ini akan dihapus dari HP dan otomatis terhapus dari Watch S4 saat kamu tekan SYNC di jam.")
                .setPositiveButton("Hapus", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        KeepStore.deleteNote(note.id);
                        refreshUi();
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private LinearLayout makeCard(String bgHex, String strokeHex) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(14), dp(14), dp(14));
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.parseColor(bgHex));
        gd.setCornerRadius(dp(16));
        gd.setStroke(dp(1), Color.parseColor(strokeHex));
        card.setBackground(gd);
        card.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return card;
    }

    private Button makeButton(String text, String bgHex, int textColor) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(textColor);
        b.setTextSize(13);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setAllCaps(false);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.parseColor(bgHex));
        gd.setCornerRadius(dp(14));
        b.setBackground(gd);
        return b;
    }

    private Button makeSmallBtn(String text, String bgHex, int textColor) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(textColor);
        b.setTextSize(11.5f);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setAllCaps(false);
        b.setPadding(0, 0, 0, 0);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.parseColor(bgHex));
        gd.setCornerRadius(dp(10));
        b.setBackground(gd);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(34), 1f);
        lp.leftMargin = dp(3);
        lp.rightMargin = dp(3);
        b.setLayoutParams(lp);
        return b;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
