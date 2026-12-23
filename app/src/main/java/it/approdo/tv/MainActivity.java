package it.approdo.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int HOME = 0, BROWSER = 1, FILES = 2, FAVORITES = 3, SETTINGS = 4;
    private static final String[] TABS = {"⌂  Home", "◍  Web", "↓  File", "★  Preferiti", "⚙  Opzioni"};

    private Store store;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final TextView[] tabs = new TextView[TABS.length];
    private FrameLayout content;
    private int screen = HOME;

    private LinearLayout browserScreen;
    private BrowserView browser;
    private EditText address;
    private ProgressBar loading;

    /** Aggiorna le barre di avanzamento mentre la schermata File è aperta. */
    private final List<Runnable> live = new ArrayList<>();
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            for (Runnable r : new ArrayList<>(live)) r.run();
            ui.postDelayed(this, 500);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = new Store(this);

        LinearLayout root = Ui.row(this);
        root.setBackgroundColor(Ui.BG);

        LinearLayout rail = Ui.column(this);
        rail.setBackgroundColor(Ui.PANEL);
        rail.setPadding(dp(14), dp(24), dp(14), dp(14));
        rail.setClipToPadding(false); // il pulsante a fuoco si ingrandisce
        rail.setClipChildren(false);
        root.setClipChildren(false);
        TextView brand = Ui.title(this, "Approdo", 22);
        brand.setTextColor(Ui.ACCENT2);
        rail.addView(brand, Ui.lp(-1, -2, dp(8), 0, 0, dp(22)));
        for (int i = 0; i < TABS.length; i++) {
            final int index = i;
            tabs[i] = Ui.button(this, TABS[i], v -> show(index));
            tabs[i].setGravity(Gravity.CENTER_VERTICAL);
            rail.addView(tabs[i], Ui.lp(-1, -2, 0, 0, 0, dp(8)));
        }
        root.addView(rail, new LinearLayout.LayoutParams(dp(180), -1));

        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(0, -1, 1));
        setContentView(root);

        buildBrowser();
        show(HOME);
        tabs[HOME].requestFocus();
    }

    @Override protected void onResume() {
        super.onResume();
        browser.web.onResume();
        ui.post(tick);
    }

    @Override protected void onPause() {
        ui.removeCallbacks(tick);
        browser.web.onPause();
        super.onPause();
    }

    @Override protected void onDestroy() {
        browser.web.destroy();
        super.onDestroy();
    }

    private int dp(int v) { return Ui.dp(this, v); }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    // ---- navigazione -------------------------------------------------------

    private void show(int which) {
        screen = which;
        live.clear();
        content.removeAllViews();
        for (int i = 0; i < tabs.length; i++) tabs[i].setSelected(i == which);
        // nel browser la barra laterale sparisce per lasciare spazio alla pagina
        ((View) tabs[0].getParent()).setVisibility(which == BROWSER ? View.GONE : View.VISIBLE);
        if (which == BROWSER) {
            content.addView(browserScreen);
            if (browser.web.getUrl() == null) address.requestFocus();
            else browser.takeControl();
        } else if (which == HOME) showHome();
        else if (which == FILES) showFiles();
        else if (which == FAVORITES) showFavorites();
        else showSettings();
    }

    private void open(String input) {
        String url = Urls.normalize(input, store.searchPrefix());
        if (url.isEmpty()) return;
        hideKeyboard();
        show(BROWSER);
        address.setText(url);
        browser.web.loadUrl(url);
        browser.takeControl();
    }

    private void hideKeyboard() {
        View f = getCurrentFocus();
        if (f != null) {
            ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(f.getWindowToken(), 0);
        }
    }

    @Override
    public void onBackPressed() {
        if (screen == BROWSER) {
            if (browser.hideFullscreen()) return;
            if (browser.web.canGoBack()) {
                browser.web.goBack();
                browser.takeControl();
                return;
            }
            show(HOME);
            tabs[HOME].requestFocus();
        } else if (screen != HOME) {
            show(HOME);
            tabs[HOME].requestFocus();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    public boolean onKeyDown(int key, KeyEvent e) {
        if (screen == BROWSER && key == KeyEvent.KEYCODE_MENU) {
            if (address.hasFocus()) browser.takeControl();
            else address.requestFocus();
            return true;
        }
        return super.onKeyDown(key, e);
    }

    // ---- schermate ---------------------------------------------------------

    private LinearLayout page(String heading, String sub) {
        ScrollView scroll = new ScrollView(this);
        LinearLayout col = Ui.column(this);
        col.setPadding(dp(36), dp(30), dp(36), dp(36));
        col.setClipToPadding(false);
        col.setClipChildren(false);
        col.addView(Ui.title(this, heading, 28));
        col.addView(Ui.text(this, sub, 14, Ui.MUTED), Ui.lp(-1, -2, 0, dp(4), 0, dp(22)));
        scroll.addView(col);
        content.addView(scroll);
        return col;
    }

    private EditText field(String hint) {
        EditText f = new EditText(this);
        f.setHint(hint);
        f.setHintTextColor(Ui.MUTED);
        f.setTextColor(Ui.TEXT);
        f.setTextSize(18);
        f.setSingleLine(true);
        f.setSelectAllOnFocus(true);
        f.setImeOptions(EditorInfo.IME_ACTION_GO);
        f.setPadding(dp(18), dp(12), dp(18), dp(12));
        f.setBackground(Ui.box(this, Ui.CARD, 16));
        f.setOnFocusChangeListener((v, has) -> {
            android.graphics.drawable.GradientDrawable g = Ui.box(this, Ui.CARD, 16);
            if (has) g.setStroke(dp(2), Ui.ACCENT2);
            v.setBackground(g);
        });
        f.setOnEditorActionListener((v, action, event) -> {
            if (event == null || event.getAction() == KeyEvent.ACTION_DOWN) open(v.getText().toString());
            return true;
        });
        return f;
    }

    private void showHome() {
        LinearLayout col = page("Dove vuoi andare?", "Scrivi un indirizzo oppure qualche parola da cercare.");
        LinearLayout bar = Ui.row(this);
        final EditText input = field("esempio.com  •  cerca…");
        bar.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(Ui.button(this, "Vai  →", v -> open(input.getText().toString())),
                Ui.lp(-2, -2, dp(12), 0, 0, 0));
        bar.addView(Ui.button(this, "Scarica  ↓", v -> {
            String url = Urls.normalize(input.getText().toString(), "");
            if (!url.startsWith("http")) toast("Scrivi l'indirizzo completo del file");
            else download(url, browser.web.getSettings().getUserAgentString(), null);
        }), Ui.lp(-2, -2, dp(12), 0, 0, 0));
        col.addView(bar, Ui.lp(-1, -2, 0, 0, 0, dp(28)));

        cards(col, "Preferiti", store.list("fav"), 8);
        cards(col, "Visitati di recente", store.list("history"), 8);
    }

    private void cards(LinearLayout col, String heading, List<Store.Link> links, int max) {
        if (links.isEmpty()) return;
        col.addView(Ui.title(this, heading, 17), Ui.lp(-1, -2, 0, 0, 0, dp(10)));
        LinearLayout row = null;
        for (int i = 0; i < Math.min(max, links.size()); i++) {
            if (i % 4 == 0) {
                row = Ui.row(this);
                row.setClipChildren(false);
                col.addView(row, Ui.lp(-1, -2, 0, 0, 0, dp(12)));
            }
            final Store.Link link = links.get(i);
            LinearLayout card = Ui.column(this);
            card.setPadding(dp(14), dp(14), dp(14), dp(14));
            Ui.focusable(card, Ui.CARD, 18, 1.06f);
            card.addView(oneLine(Ui.title(this, link.title, 15)));
            card.addView(oneLine(Ui.text(this, Uri.parse(link.url).getHost(), 12, Ui.MUTED)));
            card.setOnClickListener(v -> open(link.url));
            row.addView(card, new LinearLayout.LayoutParams(0, -2, 1));
            ((LinearLayout.LayoutParams) card.getLayoutParams()).rightMargin = dp(12);
        }
        // le schede dell'ultima riga restano larghe come le altre
        for (int i = row.getChildCount(); i < 4; i++) {
            row.addView(new View(this), Ui.lp(0, 1, 0, 0, dp(12), 0));
            ((LinearLayout.LayoutParams) row.getChildAt(i).getLayoutParams()).weight = 1;
        }
    }

    private static TextView oneLine(TextView t) {
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    private void showFavorites() {
        LinearLayout col = page("Preferiti", "Premi OK per aprire, tieni premuto per rimuovere.");
        List<Store.Link> links = store.list("fav");
        if (links.isEmpty()) col.addView(Ui.text(this, "Ancora nessuno: nel browser premi ★.", 16, Ui.MUTED));
        for (final Store.Link link : links) {
            TextView t = oneLine(Ui.button(this, link.title + "   ·   " + link.url, v -> open(link.url)));
            t.setGravity(Gravity.CENTER_VERTICAL);
            t.setOnLongClickListener(v -> {
                confirm("Rimuovere dai preferiti?", () -> {
                    store.remove("fav", link.url);
                    show(FAVORITES);
                });
                return true;
            });
            col.addView(t, Ui.lp(-1, -2, 0, 0, 0, dp(10)));
        }
    }

    private void showSettings() {
        LinearLayout col = page("Opzioni", "Approdo 1.0.0");
        col.addView(option("Motore di ricerca: " + Store.ENGINES[store.engine()], () -> {
            store.nextEngine();
            show(SETTINGS);
        }));
        col.addView(option("Siti in versione desktop: " + (store.desktop() ? "sì" : "no"), () -> {
            store.toggleDesktop();
            browser.setDesktop(store.desktop());
            show(SETTINGS);
        }));
        col.addView(option("Cancella cronologia, cookie e cache", () ->
                confirm("Cancellare i dati di navigazione?", () -> {
                    store.clear("history");
                    CookieManager.getInstance().removeAllCookies(null);
                    WebStorage.getInstance().deleteAllData();
                    browser.web.clearCache(true);
                    browser.web.clearHistory();
                    toast("Dati cancellati");
                })));
        col.addView(Ui.text(this, "Nel browser: frecce = puntatore, OK = clic, ◀◀ ▶▶ = scorri la pagina,\n"
                + "☰ = barra degli indirizzi, Indietro = pagina precedente.\n\n"
                + "Installa soltanto app di cui conosci la provenienza.", 14, Ui.MUTED),
                Ui.lp(-1, -2, 0, dp(16), 0, 0));
    }

    private View option(String label, Runnable action) {
        TextView t = Ui.button(this, label, v -> action.run());
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setLayoutParams(Ui.lp(dp(420), -2, 0, 0, 0, dp(10)));
        return t;
    }

    private void confirm(String question, Runnable yes) {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setMessage(question)
                .setPositiveButton("Sì", (d, w) -> yes.run())
                .setNegativeButton("No", null)
                .show();
    }

    // ---- browser -----------------------------------------------------------

    private void buildBrowser() {
        browserScreen = Ui.column(this);
        LinearLayout bar = Ui.row(this);
        bar.setBackgroundColor(Ui.PANEL);
        bar.setPadding(dp(12), dp(8), dp(12), dp(8));
        address = field("Indirizzo o ricerca");
        address.setTextSize(15);
        address.setPadding(dp(14), dp(8), dp(14), dp(8));
        bar.addView(tool("⌂", () -> { show(HOME); tabs[HOME].requestFocus(); }));
        bar.addView(tool("←", () -> { if (browser.web.canGoBack()) browser.web.goBack(); }));
        bar.addView(tool("→", () -> { if (browser.web.canGoForward()) browser.web.goForward(); }));
        bar.addView(tool("⟳", () -> browser.web.reload()));
        bar.addView(address, new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(tool("★", () -> {
            String url = browser.web.getUrl();
            if (url == null) return;
            store.add("fav", browser.web.getTitle(), url, 100);
            toast("Aggiunto ai preferiti");
        }));
        bar.addView(tool("↓", () -> show(FILES)));
        browserScreen.addView(bar);

        loading = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        loading.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT2));
        browserScreen.addView(loading, new LinearLayout.LayoutParams(-1, dp(3)));

        browser = new BrowserView(this);
        browser.setDesktop(store.desktop());
        browserScreen.addView(browser, new LinearLayout.LayoutParams(-1, 0, 1));

        browser.web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String s = r.getUrl().getScheme();
                // solo pagine web: niente intent:// o altri schemi che aprono app
                return !("http".equals(s) || "https".equals(s));
            }

            @Override public void onPageStarted(WebView v, String url, Bitmap icon) {
                if (!address.hasFocus()) address.setText(url);
            }

            @Override public void onPageFinished(WebView v, String url) {
                if (url.startsWith("http")) store.add("history", v.getTitle(), url, 40);
            }
        });
        browser.web.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView v, int p) {
                loading.setProgress(p);
                loading.setVisibility(p >= 100 ? View.INVISIBLE : View.VISIBLE);
            }

            @Override public void onShowCustomView(View view, CustomViewCallback done) {
                browser.showFullscreen(view, done);
            }

            @Override public void onHideCustomView() {
                browser.hideFullscreen();
            }
        });
        browser.web.setDownloadListener((url, agent, disposition, mime, size) -> {
            if (!url.startsWith("http")) {
                toast("Questo tipo di download non è supportato");
                return;
            }
            String name = Urls.fileName(url, disposition, mime);
            String cookie = CookieManager.getInstance().getCookie(url);
            confirm("Scaricare " + name + " da " + Uri.parse(url).getHost() + "?",
                    () -> download(url, agent, cookie));
        });
    }

    private View tool(String symbol, Runnable action) {
        TextView t = Ui.button(this, symbol, v -> action.run());
        t.setPadding(dp(12), dp(7), dp(12), dp(7));
        t.setLayoutParams(Ui.lp(-2, -2, dp(3), 0, dp(3), 0));
        return t;
    }

    // ---- download e file ---------------------------------------------------

    private void download(String url, String agent, String cookie) {
        hideKeyboard();
        Downloads.start(this, url, agent, cookie);
        show(FILES);
        tabs[FILES].requestFocus();
    }

    private void showFiles() {
        LinearLayout col = page("File", "Download in corso e file salvati.");
        if (screen == FILES) tabs[FILES].requestFocus();
        final List<File> done = new ArrayList<>();
        File[] found = Downloads.dir(this).listFiles((d, n) -> !n.endsWith(".part"));
        if (found != null) done.addAll(Arrays.asList(found));
        java.util.Collections.sort(done, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));

        for (final Transfer t : Downloads.ALL) {
            if (t.state == Transfer.State.DONE || t.state == Transfer.State.CANCELLED) continue;
            LinearLayout card = Ui.column(this);
            card.setPadding(dp(16), dp(12), dp(16), dp(12));
            card.setBackground(Ui.box(this, Ui.CARD, 18));
            final TextView name = oneLine(Ui.title(this, t.name, 16));
            final TextView info = Ui.text(this, "", 13, Ui.MUTED);
            final ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            bar.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT2));
            final TextView action = Ui.button(this, "", v -> {
                if (t.state == Transfer.State.RUNNING) t.cancel();
                Downloads.ALL.remove(t);
                show(FILES);
            });
            card.addView(name);
            card.addView(bar, Ui.lp(-1, dp(12), 0, dp(6), 0, dp(4)));
            card.addView(info);
            card.addView(action, Ui.lp(-2, -2, 0, dp(8), 0, 0));
            col.addView(card, Ui.lp(-1, -2, 0, 0, 0, dp(12)));
            final Transfer.State[] shown = {t.state};
            Runnable update = () -> {
                if (t.state != shown[0]) {
                    boolean finished = t.state == Transfer.State.DONE;
                    show(FILES);
                    if (finished) openFile(t.file);
                    return;
                }
                name.setText(t.name);
                bar.setIndeterminate(t.state == Transfer.State.RUNNING && t.total <= 0);
                bar.setProgress(t.percent());
                boolean failed = t.state == Transfer.State.FAILED;
                info.setTextColor(failed ? Color.parseColor("#FF7A85") : Ui.MUTED);
                info.setText(failed ? "Non riuscito: " + t.error
                        : size(t.received) + (t.total > 0 ? " di " + size(t.total) + "  ·  " + t.percent() + "%" : ""));
                action.setText(failed ? "Chiudi" : "Annulla");
            };
            update.run();
            live.add(update);
        }

        for (final File f : done) {
            LinearLayout row = Ui.row(this);
            row.setPadding(dp(16), dp(10), dp(10), dp(10));
            row.setBackground(Ui.box(this, Ui.PANEL, 18));
            LinearLayout names = Ui.column(this);
            names.addView(oneLine(Ui.title(this, f.getName(), 16)));
            names.addView(Ui.text(this, size(f.length()), 12, Ui.MUTED));
            row.addView(names, new LinearLayout.LayoutParams(0, -2, 1));
            boolean apk = f.getName().toLowerCase(Locale.ROOT).endsWith(".apk");
            row.addView(Ui.button(this, apk ? "Installa" : "Apri", v -> openFile(f)));
            row.addView(Ui.button(this, "Elimina", v -> confirm("Eliminare " + f.getName() + "?", () -> {
                if (!f.delete()) toast("Non riesco a eliminare il file");
                show(FILES);
            })), Ui.lp(-2, -2, dp(10), 0, 0, 0));
            col.addView(row, Ui.lp(-1, -2, 0, 0, 0, dp(10)));
        }
        if (col.getChildCount() == 2) col.addView(Ui.text(this, "Nessun file, per ora.", 16, Ui.MUTED));
    }

    private void openFile(File f) {
        if (f == null || !f.exists()) return;
        String mime = ApkProvider.mimeFor(f.getName());
        boolean apk = ApkProvider.APK.equals(mime);
        if (apk && Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            confirm("Per installare app devi autorizzare Approdo. Aprire le impostazioni?", () -> {
                try {
                    startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + getPackageName())));
                } catch (ActivityNotFoundException e) {
                    toast("Attivalo da Impostazioni › La mia Fire TV › Opzioni sviluppatore");
                }
            });
            return;
        }
        Intent i = new Intent(Intent.ACTION_VIEW);
        // prima di Android 7 l'installer accetta solo percorsi file://
        i.setDataAndType(Build.VERSION.SDK_INT >= 24 ? ApkProvider.uriFor(f) : Uri.fromFile(f), mime);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            toast("Nessuna app sa aprire questo file");
        }
    }

    private static String size(long b) {
        if (b < 1024 * 1024) return (b / 1024) + " KB";
        return String.format(Locale.ITALY, "%.1f MB", b / 1048576.0);
    }
}
