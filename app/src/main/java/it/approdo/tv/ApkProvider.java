package it.approdo.tv;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.Locale;

/** Passa un file scaricato al programma che lo deve aprire (sola lettura). */
public class ApkProvider extends ContentProvider {
    static final String APK = "application/vnd.android.package-archive";

    static Uri uriFor(File f) {
        return new Uri.Builder().scheme("content").authority("it.approdo.tv.files")
                .appendPath(f.getAbsolutePath()).build();
    }

    static String mimeFor(String name) {
        String ext = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        if (ext.equals("apk")) return APK;
        String m = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        return m != null ? m : "application/octet-stream";
    }

    /** Solo file della memoria: mai quelli privati dell'app (cookie, impostazioni). */
    private File file(Uri uri) throws FileNotFoundException {
        String path = uri.getLastPathSegment();
        if (path == null || !path.startsWith("/")) throw new FileNotFoundException();
        File f = new File(path);
        try {
            if (!f.isFile() || FileOps.inside(f, new File(getContext().getApplicationInfo().dataDir))
                    || f.getCanonicalPath().startsWith("/proc/")) {
                throw new FileNotFoundException(path);
            }
        } catch (IOException e) {
            throw new FileNotFoundException(path);
        }
        return f;
    }

    @Override public boolean onCreate() { return true; }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        return ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public Cursor query(Uri uri, String[] projection, String s, String[] a, String o) {
        if (projection == null) projection = new String[] {OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor c = new MatrixCursor(projection);
        try {
            File f = file(uri);
            MatrixCursor.RowBuilder row = c.newRow();
            for (String col : projection) {
                if (OpenableColumns.DISPLAY_NAME.equals(col)) row.add(f.getName());
                else if (OpenableColumns.SIZE.equals(col)) row.add(f.length());
                else row.add(null);
            }
        } catch (FileNotFoundException ignored) {
            // elenco vuoto
        }
        return c;
    }

    @Override public String getType(Uri uri) {
        String n = uri.getLastPathSegment();
        return n == null ? null : mimeFor(n);
    }

    @Override public Uri insert(Uri uri, ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String s, String[] a) { return 0; }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { return 0; }
}
