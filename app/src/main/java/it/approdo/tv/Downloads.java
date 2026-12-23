package it.approdo.tv;

import android.content.Context;
import android.os.Environment;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Elenco dei download della sessione. */
final class Downloads {
    private static final ExecutorService POOL = Executors.newFixedThreadPool(3);
    static final List<Transfer> ALL = new ArrayList<>(); // usato solo dal thread UI

    private Downloads() {}

    static File dir(Context c) {
        File d = c.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        return d != null ? d : new File(c.getFilesDir(), "downloads");
    }

    static Transfer start(Context c, String url, String userAgent, String cookie) {
        Transfer t = new Transfer(url, dir(c), userAgent, cookie);
        ALL.add(0, t);
        POOL.execute(t);
        return t;
    }
}
