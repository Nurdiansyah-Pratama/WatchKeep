package com.watchkeep.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.util.List;

public class MainActivity extends Activity {
    private TextView tvStatus;
    private TextView tvSubStatus;
    private LinearLayout listContainer;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());

    private static final String SAMPLE_LATEX =
            "## Rumus Kuadrat (ABC)\n"
            + "$$x = \\frac{-b \\pm \\sqrt{b^2 - 4ac}}{2a}$$\n"
            + "## Integral Gaussian\n"
            + "$$\\int_0^\\infty e^{-x^2}\\,dx = \\frac{\\sqrt{\\pi}}{2}$$\n"
            + "## Deret & Matriks\n"
            + "$$\\sum_{i=1}^{n} i = \\frac{n(n+1)}{2}$$\n"
            + "Determinan: $\\det\\begin{pmatrix} a & b \\\\ c & d \\end{pmatrix} = ad - bc$";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // Must be called BEFORE creating any WebView so tall LaTeX notes capture cleanly!
        try { WebView.enableSlowWholeDocumentDraw(); } catch (Throwable ignored) {}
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
        title.setText("WatchKeep v1.1");
        title.setTextColor(Color.parseColor("#FBBF24"));
        title.setTextSize(26);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Catatan, Checklist & Rumus LaTeX (KaTeX) Offline untuk Watch S4");
        subtitle.setTextColor(Color.parseColor("#94A3B8"));
        subtitle.setTextSize(13);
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

        Button btnAdd = makeButton("+ CATATAN / RUMUS", "#F59E0B", Color.parseColor("#1C1302"));
        LinearLayout.LayoutParams b1Lp = new LinearLayout.LayoutParams(0, dp(48), 1.6f);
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
        secLabel.setText("DAFTAR CATATAN & RUMUS DI JAM (TAP KARTU UNTUK EDIT)");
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
        tip.setText("Cara pakai Rumus LaTeX:\n"
                + "1. Copy-paste langsung jawaban rumus dari Gemini / ChatGPT (format $$...$$, $...$, \\[...\\], \\(...\\)) ke WatchKeep.\n"
                + "2. Centang Mode Rumus LaTeX — preview rumus KaTeX langsung muncul persis seperti di Gemini/GPT!\n"
                + "3. Simpan lalu tekan SYNC DARI HP di WatchKeep jam — rumus tampil tajam 100% OFFLINE di Xiaomi Watch S4!");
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
            tv.setText("Belum ada catatan atau rumus.\nTekan + CATATAN / RUMUS di atas (atau paste rumus LaTeX dari Gemini/GPT).");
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

            String typeTag;
            if (note.mathMode) {
                int pCnt = note.pages != null ? note.pages.size() : 0;
                typeTag = "  ·  RUMUS LaTeX (" + pCnt + " hal)";
            } else if (note.checklist) {
                typeTag = "  ·  CHECKLIST";
            } else {
                typeTag = "  ·  TEKS";
            }
            String tag = "#" + (index + 1) + (note.pinned ? "  ·  PIN" : "") + typeTag;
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

    @SuppressLint("SetJavaScriptEnabled")
    private void showNoteEditor(final KeepStore.NoteItem existing, String initTitle, String initBody) {
        final boolean isEdit = (existing != null);
        final String[] chosenColor = new String[]{isEdit ? existing.color : KeepStore.COLORS[0]};
        final boolean initMath = isEdit ? existing.mathMode : KeepStore.looksLikeLatex(initBody);
        final int[] renderedCssH = new int[]{220};
        final boolean[] pageReady = new boolean[]{false};

        ScrollView sv = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(12), dp(16), dp(10));
        box.setBackgroundColor(Color.parseColor("#111622"));

        TextView lTitle = new TextView(this);
        lTitle.setText("Judul Catatan / Rumus:");
        lTitle.setTextColor(Color.parseColor("#94A3B8"));
        lTitle.setTextSize(12);
        box.addView(lTitle);

        final EditText etTitle = new EditText(this);
        etTitle.setText(initTitle != null ? initTitle : "");
        etTitle.setHint("Contoh: Rumus Kalkulus, Fisika, Belanja");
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
        tLp.bottomMargin = dp(10);
        etTitle.setLayoutParams(tLp);
        box.addView(etTitle);

        TextView lBody = new TextView(this);
        lBody.setText("Isi Catatan / LaTeX (paste langsung dari Gemini / GPT):");
        lBody.setTextColor(Color.parseColor("#94A3B8"));
        lBody.setTextSize(12);
        box.addView(lBody);

        final EditText etBody = new EditText(this);
        etBody.setText(initBody != null ? initBody : "");
        etBody.setHint("Contoh: $$x = \\frac{-b \\pm \\sqrt{b^2-4ac}}{2a}$$");
        etBody.setHintTextColor(Color.parseColor("#64748B"));
        etBody.setTextColor(Color.WHITE);
        etBody.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        etBody.setMinLines(4);
        etBody.setMaxLines(9);
        etBody.setGravity(Gravity.TOP | Gravity.START);
        etBody.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable etBg2 = new GradientDrawable();
        etBg2.setColor(Color.parseColor("#1E293B"));
        etBg2.setCornerRadius(dp(10));
        etBody.setBackground(etBg2);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bLp.topMargin = dp(4);
        bLp.bottomMargin = dp(8);
        etBody.setLayoutParams(bLp);
        box.addView(etBody);

        // Quick-Insert LaTeX Chips Row
        final HorizontalScrollView chipScroll = new HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        final String[][] chips = new String[][]{
                {"$$...$$", "$$  $$"},
                {"Pecahan", "\\frac{a}{b}"},
                {"Akar", "\\sqrt{x}"},
                {"Integral", "\\int_{a}^{b} f(x)\\,dx"},
                {"Sigma", "\\sum_{i=1}^{n} "},
                {"Pangkat", "x^{2}"},
                {"Contoh Rumus", "__SAMPLE__"}
        };
        for (final String[] ch : chips) {
            Button cb = new Button(this);
            cb.setText(ch[0]);
            cb.setTextSize(11);
            cb.setAllCaps(false);
            cb.setTextColor(Color.parseColor("#FDE68A"));
            cb.setPadding(dp(10), 0, dp(10), 0);
            GradientDrawable cbg = new GradientDrawable();
            cbg.setColor(Color.parseColor("#242014"));
            cbg.setStroke(dp(1), Color.parseColor("#785616"));
            cbg.setCornerRadius(dp(14));
            cb.setBackground(cbg);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(32));
            clp.rightMargin = dp(6);
            cb.setLayoutParams(clp);
            cb.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if ("__SAMPLE__".equals(ch[1])) {
                        if (etTitle.getText().toString().trim().isEmpty()) {
                            etTitle.setText("Rumus Matematika");
                        }
                        etBody.setText(SAMPLE_LATEX);
                    } else {
                        int pos = Math.max(0, etBody.getSelectionStart());
                        etBody.getText().insert(pos, ch[1]);
                    }
                }
            });
            chipRow.addView(cb);
        }
        chipScroll.addView(chipRow);
        LinearLayout.LayoutParams csLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        csLp.bottomMargin = dp(8);
        chipScroll.setLayoutParams(csLp);
        box.addView(chipScroll);

        // Mode Checkboxes
        final CheckBox cbMath = new CheckBox(this);
        cbMath.setText("Mode Rumus LaTeX (Render KaTeX seperti Gemini/GPT)");
        cbMath.setTextColor(Color.parseColor("#34D399"));
        cbMath.setTextSize(13);
        cbMath.setChecked(initMath);
        box.addView(cbMath);

        final CheckBox cbChecklist = new CheckBox(this);
        cbChecklist.setText("Mode Checklist (tiap baris bisa dicentang di jam)");
        cbChecklist.setTextColor(Color.WHITE);
        cbChecklist.setTextSize(12.5f);
        cbChecklist.setChecked(isEdit && existing.checklist && !initMath);
        box.addView(cbChecklist);

        final CheckBox cbPin = new CheckBox(this);
        cbPin.setText("Pin ke paling atas (tampil pertama di jam)");
        cbPin.setTextColor(Color.WHITE);
        cbPin.setTextSize(12.5f);
        cbPin.setChecked(isEdit && existing.pinned);
        box.addView(cbPin);

        // Live KaTeX Preview Box (Exact 368px Watch S4 proportion!)
        final TextView tvPrevLbl = new TextView(this);
        tvPrevLbl.setText("LIVE PREVIEW RUMUS DI WATCH S4:");
        tvPrevLbl.setTextColor(Color.parseColor("#38BDF8"));
        tvPrevLbl.setTextSize(11);
        tvPrevLbl.setTypeface(Typeface.DEFAULT_BOLD);
        tvPrevLbl.setPadding(0, dp(8), 0, dp(4));
        box.addView(tvPrevLbl);

        final WebView webPreview = new WebView(this);
        webPreview.setBackgroundColor(Color.parseColor("#0D121D"));
        WebSettings ws = webPreview.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setAllowFileAccess(true);
        ws.setDomStorageEnabled(false);
        ws.setUseWideViewPort(true);
        ws.setLoadWithOverviewMode(true);
        webPreview.addJavascriptInterface(new Object() {
            @JavascriptInterface
            public void onRendered(int h) {
                renderedCssH[0] = Math.max(120, h);
            }
        }, "AndroidBridge");

        LinearLayout.LayoutParams wvLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(190));
        wvLp.bottomMargin = dp(10);
        webPreview.setLayoutParams(wvLp);
        box.addView(webPreview);

        final Runnable triggerRender = new Runnable() {
            @Override
            public void run() {
                if (!pageReady[0] || !cbMath.isChecked()) return;
                String js = "window.renderNote("
                        + JSONObject.quote(etBody.getText().toString())
                        + "," + JSONObject.quote(chosenColor[0]) + ");";
                webPreview.evaluateJavascript(js, null);
            }
        };

        final Runnable debouncedRender = new Runnable() {
            @Override
            public void run() {
                uiHandler.removeCallbacks(triggerRender);
                uiHandler.postDelayed(triggerRender, 320);
            }
        };

        webPreview.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                pageReady[0] = true;
                triggerRender.run();
            }
        });
        webPreview.loadUrl("file:///android_asset/katex/render.html");

        final Runnable updateMathVisibility = new Runnable() {
            @Override
            public void run() {
                boolean m = cbMath.isChecked();
                tvPrevLbl.setVisibility(m ? View.VISIBLE : View.GONE);
                webPreview.setVisibility(m ? View.VISIBLE : View.GONE);
                chipScroll.setVisibility(m ? View.VISIBLE : View.GONE);
                if (m) {
                    cbChecklist.setChecked(false);
                    cbChecklist.setEnabled(false);
                    debouncedRender.run();
                } else {
                    cbChecklist.setEnabled(true);
                }
            }
        };

        cbMath.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                updateMathVisibility.run();
            }
        });
        updateMathVisibility.run();

        etBody.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                if (!cbMath.isChecked() && KeepStore.looksLikeLatex(s.toString())) {
                    cbMath.setChecked(true);
                } else if (cbMath.isChecked()) {
                    debouncedRender.run();
                }
            }
        });

        // Color picker row
        TextView lCol = new TextView(this);
        lCol.setText("Warna Kartu & Aksen Rumus:");
        lCol.setTextColor(Color.parseColor("#94A3B8"));
        lCol.setTextSize(12);
        box.addView(lCol);

        LinearLayout colRow = new LinearLayout(this);
        colRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        colLp.topMargin = dp(6);
        colLp.bottomMargin = dp(6);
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
                if (cbMath.isChecked()) triggerRender.run();
            }
        };
        for (int i = 0; i < KeepStore.COLORS.length; i++) {
            final int ci = i;
            View dot = new View(this);
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(dp(32), dp(32));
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

        sv.addView(box);

        AlertDialog dialog = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(isEdit ? "Edit Catatan / Rumus" : "Catatan / Rumus Baru")
                .setView(sv)
                .setPositiveButton(isEdit ? "SIMPAN" : "SIMPAN & UPLOAD", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        String t = etTitle.getText().toString().trim();
                        String b = etBody.getText().toString().trim();
                        if (t.isEmpty() && b.isEmpty()) {
                            Toast.makeText(MainActivity.this, "Catatan tidak boleh kosong!", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        boolean useMath = cbMath.isChecked();
                        List<Bitmap> slices = null;
                        if (useMath) {
                            Bitmap captured = captureWebViewBitmap(webPreview, renderedCssH[0]);
                            slices = KeepStore.sliceMathBitmap(captured);
                        }
                        if (isEdit) {
                            KeepStore.updateNote(existing.id, t, b, chosenColor[0], cbChecklist.isChecked(), useMath, cbPin.isChecked(), slices);
                            Toast.makeText(MainActivity.this, "Diperbarui! Tap SYNC di WatchKeep jam.", Toast.LENGTH_SHORT).show();
                        } else {
                            KeepStore.addNote(t, b, chosenColor[0], cbChecklist.isChecked(), useMath, cbPin.isChecked(), slices);
                            Toast.makeText(MainActivity.this,
                                    useMath ? "Rumus LaTeX dirender! Tap SYNC di WatchKeep jam." : "Tersimpan! Tap SYNC di WatchKeep jam.",
                                    Toast.LENGTH_SHORT).show();
                        }
                        refreshUi();
                    }
                })
                .setNegativeButton("Batal", null)
                .create();
        dialog.show();
    }

    // Captures the full rendered KaTeX document from WebView cleanly at 368px Watch S4 width!
    private Bitmap captureWebViewBitmap(WebView wv, int cssHeight) {
        try {
            int viewW = wv.getWidth();
            if (viewW <= 0) viewW = KeepStore.MATH_WIDTH;
            @SuppressWarnings("deprecation")
            float wvScale = wv.getScale();
            if (wvScale <= 0.1f) wvScale = getResources().getDisplayMetrics().density;
            int webContentPx = Math.round(wv.getContentHeight() * wvScale);
            int jsContentPx = Math.round((cssHeight + 16) * wvScale);
            int contentH = Math.max(wv.getHeight(), Math.max(webContentPx, jsContentPx));
            float outRatio = (float) viewW / (float) KeepStore.MATH_WIDTH;
            int maxPx = Math.round(KeepStore.MATH_SLICE_MAX_H * KeepStore.MATH_MAX_SLICES * outRatio);
            contentH = Math.min(contentH, Math.max(viewW, maxPx));

            // Temporarily expand layout height to full document so draw() captures everything!
            int oldScrollY = wv.getScrollY();
            wv.scrollTo(0, 0);
            int wSpec = View.MeasureSpec.makeMeasureSpec(viewW, View.MeasureSpec.EXACTLY);
            int hSpec = View.MeasureSpec.makeMeasureSpec(contentH, View.MeasureSpec.EXACTLY);
            wv.measure(wSpec, hSpec);
            wv.layout(0, 0, viewW, contentH);

            Bitmap bmp = Bitmap.createBitmap(viewW, contentH, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            c.drawColor(Color.parseColor("#0D121D"));
            wv.draw(c);
            wv.scrollTo(0, oldScrollY);
            return bmp;
        } catch (Throwable t) {
            return null;
        }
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
