package it.approdo.tv;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Un singolo download HTTP(S). Java puro, così si può provare sul PC. */
public class Transfer implements Runnable {
    public enum State { RUNNING, DONE, FAILED, CANCELLED }

    public final String url;
    private final File dir;
    private final String userAgent;
    private final String cookie;

    public volatile State state = State.RUNNING;
    public volatile String name;
    public volatile long received;
    public volatile long total = -1;
    public volatile File file;
    public volatile String error;
    private volatile boolean cancel;

    public Transfer(String url, File dir, String userAgent, String cookie) {
        this.url = url;
        this.dir = dir;
        this.userAgent = userAgent;
        this.cookie = cookie;
        this.name = Urls.fileName(url, null, null);
    }

    public void cancel() {
        cancel = true;
    }

    public int percent() {
        return total > 0 ? (int) (received * 100 / total) : 0;
    }

    @Override
    public void run() {
        File part = null;
        HttpURLConnection c = null;
        try {
            String current = url;
            // redirect seguiti a mano: HttpURLConnection non passa da http a https
            for (int hop = 0; ; hop++) {
                if (hop > 10) throw new IOException("troppi reindirizzamenti");
                c = (HttpURLConnection) new URL(current).openConnection();
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(20000);
                c.setReadTimeout(30000);
                c.setRequestProperty("Accept-Encoding", "identity");
                if (userAgent != null) c.setRequestProperty("User-Agent", userAgent);
                // il cookie vale solo per il sito di partenza
                if (cookie != null && new URL(current).getHost().equals(new URL(url).getHost())) {
                    c.setRequestProperty("Cookie", cookie);
                }
                int code = c.getResponseCode();
                if (code >= 300 && code < 400 && c.getHeaderField("Location") != null) {
                    current = new URL(new URL(current), c.getHeaderField("Location")).toString();
                    c.disconnect();
                    continue;
                }
                if (code != 200) throw new IOException("il server risponde " + code);
                break;
            }
            name = Urls.fileName(current, c.getHeaderField("Content-Disposition"), c.getContentType());
            try {
                total = Long.parseLong(c.getHeaderField("Content-Length"));
            } catch (NumberFormatException e) {
                total = -1;
            }
            if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("cartella non disponibile");
            part = File.createTempFile("dl-", ".part", dir);
            try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(part)) {
                byte[] buf = new byte[64 * 1024];
                int n;
                while (!cancel && (n = in.read(buf)) != -1) {
                    out.write(buf, 0, n);
                    received += n;
                }
            }
            if (cancel) {
                state = State.CANCELLED;
                return;
            }
            if (total > 0 && received != total) throw new IOException("download incompleto");
            File target = freeName(dir, name);
            if (!part.renameTo(target)) throw new IOException("impossibile salvare il file");
            name = target.getName();
            file = target;
            state = State.DONE;
        } catch (IOException | RuntimeException e) {
            error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            state = cancel ? State.CANCELLED : State.FAILED;
        } finally {
            if (part != null && part.exists()) part.delete();
            if (c != null) c.disconnect();
        }
    }

    private static synchronized File freeName(File dir, String name) {
        File f = new File(dir, name);
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";
        for (int i = 2; f.exists(); i++) f = new File(dir, base + " (" + i + ")" + ext);
        return f;
    }
}
