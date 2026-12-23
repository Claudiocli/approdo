package it.approdo.tv;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Logica su indirizzi e nomi di file, senza dipendenze Android (testabile sul PC). */
public final class Urls {
    private static final Pattern HOST = Pattern.compile(
            "^(localhost|(\\d{1,3}\\.){3}\\d{1,3}|([\\p{L}\\p{N}-]+\\.)+\\p{L}{2,})(:\\d+)?([/?#].*)?$");

    private Urls() {}

    /** Trasforma ciò che l'utente scrive in un indirizzo, oppure in una ricerca. */
    public static String normalize(String input, String searchPrefix) {
        String s = input == null ? "" : input.trim();
        if (s.isEmpty()) return "";
        String low = s.toLowerCase(Locale.ROOT);
        if (low.startsWith("http://") || low.startsWith("https://")) return s;
        if (!s.contains(" ") && HOST.matcher(s).matches()) {
            // gli indirizzi IP e localhost di solito non hanno https
            return (s.matches("^(localhost|[\\d.]+)([:/].*)?$") ? "http://" : "https://") + s;
        }
        return searchPrefix + encode(s);
    }

    /** Nome file sicuro: da Content-Disposition se c'è, altrimenti dall'URL. */
    public static String fileName(String url, String disposition, String mime) {
        String name = null;
        if (disposition != null) {
            Matcher m = Pattern.compile("filename\\*\\s*=\\s*[\\w-]+''([^;]+)", Pattern.CASE_INSENSITIVE)
                    .matcher(disposition);
            if (m.find()) name = decode(m.group(1).trim());
            if (name == null) {
                m = Pattern.compile("filename\\s*=\\s*(\"([^\"]*)\"|[^;]+)", Pattern.CASE_INSENSITIVE)
                        .matcher(disposition);
                if (m.find()) name = m.group(2) != null ? m.group(2) : m.group(1).trim();
            }
        }
        if (name == null || name.isEmpty()) {
            String path = url.split("[?#]", 2)[0];
            int scheme = path.indexOf("://");
            if (scheme >= 0) path = path.substring(scheme + 3);
            int slash = path.lastIndexOf('/');
            name = slash >= 0 ? decode(path.substring(slash + 1)) : "";
        }
        // niente percorsi: un server non deve poter scrivere fuori dalla cartella
        name = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1);
        name = name.replaceAll("[\\x00-\\x1f:*?\"<>|]", "_").replaceAll("^\\.+", "");
        if (name.isEmpty()) name = "download";
        if (name.length() > 120) name = name.substring(name.length() - 120);
        if ("application/vnd.android.package-archive".equals(mime) && !name.toLowerCase(Locale.ROOT).endsWith(".apk")) {
            name = name + ".apk";
        }
        return name;
    }

    private static String encode(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new AssertionError(e);
        }
    }

    private static String decode(String s) {
        try {
            return URLDecoder.decode(s.replace("+", "%2B"), "UTF-8");
        } catch (UnsupportedEncodingException | IllegalArgumentException e) {
            return s;
        }
    }
}
