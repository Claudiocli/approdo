package it.approdo.tv;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.Locale;

/** Operazioni sui file. Java puro, così si può provare sul PC. */
public final class FileOps {
    private FileOps() {}

    /** Contenuto di una cartella: prima le cartelle, poi i file, per nome. Null se non leggibile. */
    public static File[] list(File dir) {
        File[] all = dir.listFiles();
        if (all == null) return null;
        Arrays.sort(all, (a, b) -> {
            if (a.isDirectory() != b.isDirectory()) return a.isDirectory() ? -1 : 1;
            return a.getName().toLowerCase(Locale.ROOT).compareTo(b.getName().toLowerCase(Locale.ROOT));
        });
        return all;
    }

    /** Vero se f è root o sta al suo interno. */
    public static boolean inside(File f, File root) throws IOException {
        String p = f.getCanonicalPath(), r = root.getCanonicalPath();
        return p.equals(r) || p.startsWith(r + File.separator);
    }

    private static boolean isLink(File f) throws IOException {
        File parent = f.getAbsoluteFile().getParentFile();
        File here = parent == null ? f.getAbsoluteFile() : new File(parent.getCanonicalFile(), f.getName());
        return !here.getCanonicalFile().equals(here.getAbsoluteFile());
    }

    /** Elimina file o cartelle. Di un collegamento toglie solo il collegamento. */
    public static void delete(File f) throws IOException {
        if (f.isDirectory() && !isLink(f)) {
            File[] children = f.listFiles();
            if (children == null) throw new IOException("cartella non leggibile: " + f.getName());
            for (File c : children) delete(c);
        }
        if (!f.delete()) throw new IOException("non riesco a eliminare " + f.getName());
    }

    /** Copia dentro la cartella di destinazione, senza sovrascrivere nulla. */
    public static File copy(File source, File intoDir) throws IOException {
        if (source.isDirectory() && inside(intoDir, source)) {
            throw new IOException("non si può copiare una cartella dentro se stessa");
        }
        File target = freeName(intoDir, source.getName());
        try {
            copyTree(source, target);
        } catch (IOException e) {
            if (target.exists()) delete(target); // niente copie a metà
            throw e;
        }
        return target;
    }

    public static File move(File source, File intoDir) throws IOException {
        if (source.getAbsoluteFile().getParentFile().getCanonicalFile().equals(intoDir.getCanonicalFile())) {
            return source;
        }
        if (source.isDirectory() && inside(intoDir, source)) {
            throw new IOException("non si può spostare una cartella dentro se stessa");
        }
        File target = freeName(intoDir, source.getName());
        if (source.renameTo(target)) return target;
        // memorie diverse (es. chiavetta USB): copia e poi elimina l'originale
        target = copy(source, intoDir);
        delete(source);
        return target;
    }

    public static File rename(File source, String name) throws IOException {
        File target = new File(source.getParentFile(), checkName(name));
        if (target.exists()) throw new IOException("esiste già un elemento con questo nome");
        if (!source.renameTo(target)) throw new IOException("non riesco a rinominare");
        return target;
    }

    public static File newFolder(File dir, String name) throws IOException {
        File target = new File(dir, checkName(name));
        if (target.exists()) throw new IOException("esiste già un elemento con questo nome");
        if (!target.mkdir()) throw new IOException("non riesco a creare la cartella");
        return target;
    }

    private static String checkName(String name) throws IOException {
        String n = name == null ? "" : name.trim();
        if (n.isEmpty() || n.equals(".") || n.equals("..") || n.indexOf('/') >= 0 || n.indexOf('\0') >= 0) {
            throw new IOException("nome non valido");
        }
        return n;
    }

    static File freeName(File dir, String name) {
        File f = new File(dir, name);
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";
        for (int i = 2; f.exists(); i++) f = new File(dir, base + " (" + i + ")" + ext);
        return f;
    }

    private static void copyTree(File from, File to) throws IOException {
        if (from.isDirectory()) {
            if (isLink(from)) return; // i collegamenti a cartelle non si seguono
            if (!to.mkdir()) throw new IOException("non riesco a creare " + to.getName());
            File[] children = from.listFiles();
            if (children == null) throw new IOException("cartella non leggibile: " + from.getName());
            for (File c : children) copyTree(c, new File(to, c.getName()));
            return;
        }
        try (InputStream in = new FileInputStream(from); OutputStream out = new FileOutputStream(to)) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        }
    }
}
