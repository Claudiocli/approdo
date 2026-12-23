import com.sun.net.httpserver.HttpServer;
import it.approdo.tv.FileOps;
import it.approdo.tv.Transfer;
import it.approdo.tv.Urls;

import java.io.File;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.concurrent.Callable;

/** Prove di indirizzi e download. Esecuzione: tests/run.sh */
public class CoreTest {
    static int failures;

    static void eq(Object want, Object got) {
        if (!want.equals(got)) {
            failures++;
            System.out.println("FAIL atteso " + want + ", ottenuto " + got);
        }
    }

    static void fails(Callable<?> c) {
        try {
            c.call();
            failures++;
            System.out.println("FAIL: doveva dare errore");
        } catch (Exception expected) {
            // bene
        }
    }

    static void files() throws Exception {
        File root = Files.createTempDirectory("ops").toFile();
        File a = FileOps.newFolder(root, "a"), b = FileOps.newFolder(root, "b");
        Files.write(new File(a, "x.txt").toPath(), new byte[] {1, 2, 3});
        fails(() -> FileOps.newFolder(root, "../fuori"));
        fails(() -> FileOps.copy(a, a));
        fails(() -> FileOps.move(a, a));
        eq("a", FileOps.copy(a, b).getName());
        eq("a (2)", FileOps.copy(a, b).getName());
        eq(3L, new File(b, "a/x.txt").length());
        File moved = FileOps.move(new File(a, "x.txt"), b);
        eq(true, moved.isFile() && !new File(a, "x.txt").exists());
        fails(() -> FileOps.rename(moved, "a"));
        eq("y.txt", FileOps.rename(moved, "y.txt").getName());
        eq("a", FileOps.list(b)[0].getName());
        // un collegamento si elimina senza toccare ciò a cui punta
        File keep = FileOps.newFolder(root, "tieni");
        Files.write(new File(keep, "z").toPath(), new byte[] {1});
        Files.createSymbolicLink(new File(b, "link").toPath(), keep.toPath());
        FileOps.delete(b);
        eq(false, b.exists());
        eq(true, new File(keep, "z").isFile());
        FileOps.delete(root);
        eq(false, root.exists());
    }

    public static void main(String[] args) throws Exception {
        String q = "https://s/?q=";
        eq("https://example.com", Urls.normalize(" example.com ", q));
        eq("http://192.168.1.5:8080/a.apk", Urls.normalize("192.168.1.5:8080/a.apk", q));
        eq("HTTP://x.it/a", Urls.normalize("HTTP://x.it/a", q));
        eq(q + "meteo+roma", Urls.normalize("meteo roma", q));
        eq(q + "javascript%3Aalert%281%29", Urls.normalize("javascript:alert(1)", q));
        eq("", Urls.normalize("  ", q));
        eq("a b.apk", Urls.fileName("https://h/a%20b.apk?x=1", null, null));
        eq("passwd", Urls.fileName("https://h/x", "attachment; filename=\"../../etc/passwd\"", null));
        eq("è.zip", Urls.fileName("https://h/x", "attachment; filename*=UTF-8''%C3%A8.zip", null));
        eq("download", Urls.fileName("https://h/", null, null));
        eq("get.apk", Urls.fileName("https://h/get", null, "application/vnd.android.package-archive"));

        byte[] data = new byte[500_000];
        Arrays.fill(data, (byte) 7);
        HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        s.createContext("/start", x -> {
            x.getResponseHeaders().add("Location", "/file");
            x.sendResponseHeaders(302, -1);
            x.close();
        });
        s.createContext("/file", x -> {
            x.getResponseHeaders().add("Content-Disposition", "attachment; filename=prova.bin");
            x.sendResponseHeaders(200, data.length);
            try (OutputStream o = x.getResponseBody()) { o.write(data); }
        });
        s.start();
        String base = "http://127.0.0.1:" + s.getAddress().getPort();
        File dir = Files.createTempDirectory("approdo").toFile();

        Transfer a = new Transfer(base + "/start", dir, "test", null);
        a.run();
        eq(Transfer.State.DONE, a.state);
        eq("prova.bin", a.name);
        eq((long) data.length, a.file.length());
        eq(100, a.percent());

        Transfer b = new Transfer(base + "/start", dir, "test", null);
        b.run();
        eq("prova (2).bin", b.name);

        Transfer c = new Transfer(base + "/manca", dir, "test", null);
        c.run();
        eq(Transfer.State.FAILED, c.state);

        Transfer d = new Transfer(base + "/file", dir, "test", null);
        d.cancel();
        d.run();
        eq(Transfer.State.CANCELLED, d.state);
        eq(2, dir.list().length); // nessun .part rimasto

        s.stop(0);
        files();
        System.out.println(failures == 0 ? "OK" : failures + " errori");
        System.exit(failures == 0 ? 0 : 1);
    }
}
