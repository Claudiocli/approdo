package it.approdo.tv;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Gestore file: esplora, apri, installa, rinomina, copia, sposta, elimina. */
final class Explorer {
    interface Screen {
        void refresh();
        void open(File f);
    }

    private interface Op {
        void run() throws IOException;
    }

    private final Activity a;
    private final Screen screen;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private File dir;
    private File clipboard;
    private boolean moving;
    private String busy;
    private View first;

    Explorer(Activity a, Screen screen) {
        this.a = a;
        this.screen = screen;
        this.dir = Downloads.dir(a);
    }

    /** Permesso di leggere e scrivere nella memoria condivisa. */
    boolean hasAccess() {
        if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
        if (Build.VERSION.SDK_INT >= 23) {
            return a.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    private void askAccess() {
        if (Build.VERSION.SDK_INT < 30) {
            if (Build.VERSION.SDK_INT >= 23) {
                a.requestPermissions(new String[] {Manifest.permission.WRITE_EXTERNAL_STORAGE}, 1);
            }
            return;
        }
        try {
            a.startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:" + a.getPackageName())));
        } catch (ActivityNotFoundException first) {
            try {
                a.startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
            } catch (ActivityNotFoundException e) {
                // alcune Fire TV non hanno la schermata: resta il comando da computer
                new AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert)
                        .setMessage("Questa TV non mostra la schermata del permesso. Da un computer collegato con ADB:\n\n"
                                + "adb shell appops set --uid " + a.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow")
                        .setPositiveButton("OK", null)
                        .show();
            }
        }
    }

    /** Memorie disponibili: interna ed eventuali chiavette USB. */
    private List<File> volumes() {
        List<File> out = new ArrayList<>();
        for (File f : a.getExternalFilesDirs(null)) {
            if (f == null) continue;
            String p = f.getAbsolutePath();
            int i = p.indexOf("/Android/");
            if (i > 0) out.add(new File(p.substring(0, i)));
        }
        return out;
    }

    /** La cartella più alta in cui si può risalire da quella corrente. */
    private File root() {
        try {
            if (hasAccess()) {
                for (File v : volumes()) if (FileOps.inside(dir, v)) return v;
            }
        } catch (IOException ignored) {
            // cartella sparita: si resta nei download
        }
        return Downloads.dir(a);
    }

    /** Tasto Indietro: sale di una cartella. Falso se siamo già in cima. */
    boolean up() {
        File parent = dir.getParentFile();
        if (parent == null || dir.equals(root())) return false;
        dir = parent;
        screen.refresh();
        return true;
    }

    void focusFirst() {
        final View v = first;
        if (v != null) v.post(v::requestFocus);
    }

    void show(LinearLayout col) {
        if (!dir.isDirectory()) dir = Downloads.dir(a);
        LinearLayout places = Ui.row(a);
        places.setClipChildren(false);
        place(places, "Download", Downloads.dir(a));
        if (hasAccess()) {
            List<File> v = volumes();
            for (int i = 0; i < v.size(); i++) {
                place(places, i == 0 ? "Memoria interna" : "USB " + v.get(i).getName(), v.get(i));
            }
        } else {
            places.addView(Ui.button(a, "Autorizza l'accesso a tutti i file", x -> askAccess()),
                    Ui.lp(-2, -2, 0, 0, dp(10), 0));
        }
        first = places.getChildAt(0);
        col.addView(places, Ui.lp(-1, -2, 0, 0, 0, dp(12)));
        col.addView(oneLine(Ui.text(a, dir.getAbsolutePath(), 12, Ui.MUTED), TextUtils.TruncateAt.START),
                Ui.lp(-1, -2, 0, 0, 0, dp(8)));

        LinearLayout tools = Ui.row(a);
        tools.setClipChildren(false);
        if (!dir.equals(root())) {
            tools.addView(Ui.button(a, "↑  Su", x -> up()), Ui.lp(-2, -2, 0, 0, dp(10), 0));
        }
        tools.addView(Ui.button(a, "+  Nuova cartella", x -> ask("Nome della cartella", "", name ->
                run("Creo la cartella…", () -> FileOps.newFolder(dir, name)))), Ui.lp(-2, -2, 0, 0, dp(10), 0));
        if (clipboard != null) {
            tools.addView(Ui.button(a, (moving ? "Sposta qui: " : "Copia qui: ") + clipboard.getName(), x -> paste()),
                    Ui.lp(-2, -2, 0, 0, dp(10), 0));
            tools.addView(Ui.button(a, "Annulla", x -> {
                clipboard = null;
                screen.refresh();
            }));
        }
        col.addView(tools, Ui.lp(-1, -2, 0, 0, 0, dp(14)));

        if (busy != null) col.addView(Ui.text(a, busy, 15, Ui.ACCENT2), Ui.lp(-1, -2, 0, 0, 0, dp(10)));

        File[] files = FileOps.list(dir);
        if (files == null) {
            col.addView(Ui.text(a, "Android non permette di leggere questa cartella.", 15, Ui.MUTED));
            return;
        }
        if (files.length == 0) col.addView(Ui.text(a, "Cartella vuota.", 15, Ui.MUTED));
        boolean focused = false;
        SimpleDateFormat date = new SimpleDateFormat("d MMM yyyy", Locale.ITALY);
        for (final File f : files) {
            if (f.getName().endsWith(".part")) continue;
            boolean folder = f.isDirectory();
            LinearLayout row = Ui.row(a);
            row.setClipChildren(false);
            LinearLayout entry = Ui.column(a);
            entry.setPadding(dp(16), dp(9), dp(16), dp(9));
            Ui.focusable(entry, Ui.PANEL, 14, 1.02f);
            entry.addView(oneLine(Ui.title(a, (folder ? "▣  " : "") + f.getName(), 15), TextUtils.TruncateAt.MIDDLE));
            entry.addView(Ui.text(a, (folder ? "Cartella" : size(f.length())) + "  ·  "
                    + date.format(new Date(f.lastModified())), 11, Color.parseColor("#B9C0D4")));
            entry.setOnClickListener(x -> {
                if (folder) {
                    dir = f;
                    screen.refresh();
                } else {
                    screen.open(f);
                }
            });
            entry.setOnLongClickListener(x -> {
                actions(f);
                return true;
            });
            entry.setOnKeyListener((x, key, e) -> {
                if (key != KeyEvent.KEYCODE_MENU || e.getAction() != KeyEvent.ACTION_UP) return false;
                actions(f);
                return true;
            });
            if (!focused) {
                first = entry;
                focused = true;
            }
            row.addView(entry, new LinearLayout.LayoutParams(0, -2, 1));
            TextView more = Ui.button(a, "⋮", x -> actions(f));
            row.addView(more, Ui.lp(-2, -2, dp(10), 0, 0, 0));
            col.addView(row, Ui.lp(-1, -2, 0, 0, 0, dp(8)));
        }
    }

    private void place(LinearLayout row, String label, File target) {
        TextView t = Ui.button(a, label, x -> {
            dir = target;
            screen.refresh();
        });
        t.setGravity(Gravity.CENTER);
        row.addView(t, Ui.lp(-2, -2, 0, 0, dp(10), 0));
    }

    private void actions(final File f) {
        final String[] items = {f.isDirectory() ? "Apri cartella" : "Apri / installa",
                "Rinomina", "Copia", "Sposta", "Elimina"};
        new AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(f.getName())
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        if (f.isDirectory()) {
                            dir = f;
                            screen.refresh();
                        } else {
                            screen.open(f);
                        }
                    } else if (which == 1) {
                        ask("Nuovo nome", f.getName(), name -> run("Rinomino…", () -> FileOps.rename(f, name)));
                    } else if (which == 2 || which == 3) {
                        clipboard = f;
                        moving = which == 3;
                        toast("Ora vai nella cartella di destinazione");
                        screen.refresh();
                    } else {
                        confirmDelete(f);
                    }
                })
                .show();
    }

    private void confirmDelete(final File f) {
        String question = f.isDirectory()
                ? "Eliminare la cartella " + f.getName() + " con tutto il contenuto?"
                : "Eliminare " + f.getName() + "?";
        new AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert)
                .setMessage(question)
                .setPositiveButton("Elimina", (d, w) -> run("Elimino…", () -> FileOps.delete(f)))
                .setNegativeButton("No", null)
                .show();
    }

    private void paste() {
        final File source = clipboard, into = dir;
        final boolean move = moving;
        clipboard = null;
        run(move ? "Sposto…" : "Copio…", () -> {
            if (move) FileOps.move(source, into);
            else FileOps.copy(source, into);
        });
    }

    /** Un'operazione alla volta, fuori dal thread dell'interfaccia. */
    private void run(String label, Op op) {
        if (busy != null) {
            toast("Aspetta che finisca l'operazione in corso");
            return;
        }
        busy = label;
        screen.refresh();
        worker.execute(() -> {
            String error = null;
            try {
                op.run();
            } catch (IOException | RuntimeException e) {
                error = e.getMessage();
            }
            final String failed = error;
            ui.post(() -> {
                busy = null;
                if (failed != null) toast("Non riuscito: " + failed);
                screen.refresh();
            });
        });
    }

    private interface Text {
        void accept(String s);
    }

    private void ask(String title, String start, Text done) {
        final EditText input = new EditText(a);
        input.setSingleLine(true);
        input.setText(start);
        input.selectAll();
        new AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(title)
                .setView(input)
                .setPositiveButton("OK", (d, w) -> done.accept(input.getText().toString()))
                .setNegativeButton("Annulla", null)
                .show();
    }

    private static TextView oneLine(TextView t, TextUtils.TruncateAt where) {
        t.setSingleLine(true);
        t.setEllipsize(where);
        return t;
    }

    static String size(long b) {
        if (b < 1024 * 1024) return (b / 1024) + " KB";
        return String.format(Locale.ITALY, "%.1f MB", b / 1048576.0);
    }

    private int dp(int v) { return Ui.dp(a, v); }

    private void toast(String s) { Toast.makeText(a, s, Toast.LENGTH_LONG).show(); }
}
