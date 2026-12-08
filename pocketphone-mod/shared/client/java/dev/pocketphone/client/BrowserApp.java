package dev.pocketphone.client;

import net.minecraft.util.Util;

import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Browser: paste a link (or search words). Films and full websites open on your computer in your normal browser;
 * "Read here" shows the page's text and links right on the phone.
 */
public final class BrowserApp extends MiniApp {
    private static final HttpClient HTTP = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(10)).build();
    private static final int MAX_BYTES = 3_000_000;
    private static final List<String> VIDEO_HOSTS = List.of("youtube.com", "youtu.be", "twitch.tv", "vimeo.com", "netflix.com",
            "disneyplus.com", "primevideo.com", "dailymotion.com", "kick.com", "tiktok.com");

    /** One piece of a page in the reader: text, a heading or a link. */
    record Block(String kind, String text, String href) {}

    private String url, title, error;
    private List<Block> page;
    private boolean loading;
    private final List<String> back = new ArrayList<>();

    @Override
    public void opened(PhoneScreen.Ui ui) {
        if (url == null) ui.setValue("url", "");
    }

    /** Turns what was typed into a web address (words become a search). */
    static String toUrl(String typed) {
        String s = typed.strip();
        if (s.isEmpty()) return null;
        if (s.matches("(?i)https?://.*")) return s;
        if (!s.contains(" ") && s.matches(".+\\.[a-zA-Z]{2,}(/.*)?")) return "https://" + s;
        return "https://duckduckgo.com/html/?q=" + URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    static boolean isVideo(String u) {
        try {
            String host = URI.create(u).getHost();
            if (host == null) return false;
            host = host.toLowerCase(Locale.ROOT);
            for (String v : VIDEO_HOSTS) if (host.equals(v) || host.endsWith("." + v)) return true;
        } catch (Exception ignored) {}
        return u.matches("(?i).*\\.(mp4|webm|mkv|mov|m3u8)(\\?.*)?$");
    }

    /** Opens the link in the computer's own browser. */
    static void openOnComputer(String u) {
        try {
            URI uri = URI.create(u);
            if (!"http".equals(uri.getScheme()) && !"https".equals(uri.getScheme())) return;
            Util.getOperatingSystem().open(uri);
            Settings st = Settings.get();
            addHistory(st, u);
            ClientPhone.toast("system", "Browser", "Opened on your computer");
        } catch (Exception e) {
            ClientPhone.toast("error", "Browser", "Couldn't open that link");
        }
    }

    static void addHistory(Settings st, String u) {
        st.browserHistory.remove(u);
        st.browserHistory.add(0, u);
        while (st.browserHistory.size() > 20) st.browserHistory.remove(st.browserHistory.size() - 1);
        st.save();
    }

    @Override
    public boolean submit(PhoneScreen.Ui ui, String name, String text) {
        if (!name.equals("url")) return false;
        String u = toUrl(text);
        if (u == null) return false;
        if (isVideo(u)) openOnComputer(u); else read(ui, u, true);
        return false;
    }

    private void read(PhoneScreen.Ui ui, String u, boolean remember) {
        if (remember && url != null) back.add(url);
        url = u;
        title = null;
        error = null;
        page = null;
        loading = true;
        ui.setValue("url", u);
        ui.resetScroll();
        addHistory(Settings.get(), u);
        String target = u;
        CompletableFuture.supplyAsync(() -> fetch(target)).thenAccept(r -> net.minecraft.client.MinecraftClient.getInstance().execute(() -> {
            if (!target.equals(url)) return;
            loading = false;
            if (r == null) { error = "Couldn't load this page"; return; }
            page = r;
        }));
    }

    private List<Block> fetch(String u) {
        try {
            URI uri = URI.create(u);
            if (!"http".equals(uri.getScheme()) && !"https".equals(uri.getScheme())) return null;
            HttpRequest req = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(20))
                    .header("User-Agent", "Mozilla/5.0 (PocketPhone reader)").GET().build();
            HttpResponse<InputStream> res = HTTP.send(req, HttpResponse.BodyHandlers.ofInputStream());
            String type = res.headers().firstValue("content-type").orElse("");
            if (res.statusCode() / 100 != 2) return List.of(new Block("p", "The site answered " + res.statusCode() + ".", null));
            if (!type.contains("html") && !type.contains("text")) {
                return List.of(new Block("p", "This is a file (" + type + "), not a page. Open it on your computer.", null));
            }
            byte[] data;
            try (InputStream in = res.body()) { data = in.readNBytes(MAX_BYTES); }
            return parse(new String(data, StandardCharsets.UTF_8), res.uri());
        } catch (Exception e) {
            return null;
        }
    }

    private static final Pattern TITLE = Pattern.compile("(?is)<title[^>]*>(.*?)</title>");
    private static final Pattern TAG = Pattern.compile("(?is)<(/?)([a-z0-9]+)([^>]*)>");
    private static final Pattern HREF = Pattern.compile("(?is)href\\s*=\\s*[\"']([^\"']+)[\"']");

    /** A very small HTML reader: keeps headings, paragraphs and links. */
    List<Block> parse(String html, URI base) {
        Matcher tm = TITLE.matcher(html);
        String t = tm.find() ? clean(tm.group(1)) : base.getHost();
        title = t;
        html = html.replaceAll("(?is)<(script|style|noscript|svg|head|nav|footer|form)[^>]*>.*?</\\1>", " ")
                .replaceAll("(?s)<!--.*?-->", " ");
        List<Block> out = new ArrayList<>();
        StringBuilder text = new StringBuilder();
        String kind = "p";
        String linkHref = null;
        StringBuilder linkText = new StringBuilder();
        Matcher m = TAG.matcher(html);
        int last = 0;
        while (m.find() && out.size() < 600) {
            String between = html.substring(last, m.start());
            last = m.end();
            if (linkHref != null) linkText.append(between); else text.append(between);
            boolean close = !m.group(1).isEmpty();
            String tag = m.group(2).toLowerCase(Locale.ROOT);
            switch (tag) {
                case "a" -> {
                    if (!close) {
                        Matcher h = HREF.matcher(m.group(3));
                        if (h.find()) {
                            flush(out, text, kind);
                            try { linkHref = base.resolve(h.group(1).replace("&amp;", "&").strip()).toString(); } catch (Exception e) { linkHref = null; }
                            linkText.setLength(0);
                        }
                    } else if (linkHref != null) {
                        String lt = clean(linkText.toString());
                        if (!lt.isEmpty() && linkHref.startsWith("http")) out.add(new Block("a", lt, linkHref));
                        linkHref = null;
                    }
                }
                case "h1", "h2", "h3" -> { flush(out, text, kind); kind = close ? "p" : "h"; }
                case "p", "div", "br", "li", "tr", "section", "article", "ul", "ol", "table", "h4", "h5", "h6" -> flush(out, text, kind);
                default -> {}
            }
        }
        text.append(html.substring(last));
        flush(out, text, kind);
        return out;
    }

    private static void flush(List<Block> out, StringBuilder text, String kind) {
        String s = clean(text.toString());
        text.setLength(0);
        if (s.length() > 1) out.add(new Block(kind, s, null));
    }

    static String clean(String s) {
        s = s.replaceAll("<[^>]*>", " ").replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'").replace('§', ' ');
        s = s.replaceAll("&#(\\d+);", " ").replaceAll("&[a-z]+;", " ");
        return s.replaceAll("\\s+", " ").strip();
    }

    @Override
    public void draw(PhoneScreen.Ui ui) {
        Settings st = Settings.get();
        ui.header("Browser", () -> {
            if (!back.isEmpty()) read(ui, back.remove(back.size() - 1), false);
            else if (url != null) { url = null; page = null; error = null; loading = false; ui.setValue("url", ""); ui.resetScroll(); }
            else ui.home();
        });
        int x0 = ui.x + 4, w = ui.w - 8;
        int y = ui.top + 15;
        ui.input("url", x0, y, w - 18, "Paste a link or search");
        ui.pill(x0 + w - 16, y, 16, "→", 0xFF0A84FF, () -> submit(ui, "url", ui.value("url")));
        y += 18;
        String current = url != null ? url : toUrl(ui.value("url"));
        if (current != null) {
            int bw = (w - 4) / 2;
            ui.pill(x0, y, bw, "🖥 Open on PC", 0xFF34C759, () -> openOnComputer(current));
            boolean saved = st.browserBookmarks.contains(current);
            ui.pill(x0 + bw + 4, y, bw, saved ? "★ Saved" : "☆ Bookmark", saved ? 0xFFFFB300 : 0xFF8E8E93, () -> {
                if (!st.browserBookmarks.remove(current)) st.browserBookmarks.add(0, current);
                st.save();
            });
            y += 19;
        }
        int listTop = y;
        ui.clip(ui.x, listTop, ui.x + ui.w, ui.bottom);
        int ry = listTop - ui.scroll(), start = ry;
        int tw = (int) ((w - 6) / 0.7f);
        if (url == null) {
            ry = list(ui, "BOOKMARKS", st.browserBookmarks, ry, "No bookmarks yet");
            ry = list(ui, "RECENT", st.browserHistory, ry, "Nothing yet");
            ui.text("Films and videos (YouTube, Twitch…) open on", x0 + 2, ry + 4, ui.sub(), 0.55f);
            ui.text("your computer's browser. Other pages can be", x0 + 2, ry + 11, ui.sub(), 0.55f);
            ui.text("read right here on the phone.", x0 + 2, ry + 18, ui.sub(), 0.55f);
            ry += 26;
        } else if (loading) {
            ui.center("Loading…", ui.x + ui.w / 2, ry + 30, ui.sub(), 0.8f);
        } else if (error != null) {
            ui.center(error, ui.x + ui.w / 2, ry + 30, 0xFFFF3B30, 0.75f);
            ui.center("Try opening it on your computer", ui.x + ui.w / 2, ry + 42, ui.sub(), 0.6f);
        } else if (page != null) {
            if (title != null) {
                for (String line : GroupsApp.wrap(ui, title, (int) ((w - 6) / 0.9f))) { ui.text(line, x0 + 2, ry + 2, ui.text(), 0.9f); ry += 10; }
                ry += 4;
            }
            if (isVideo(url)) { ui.text("▶ This is a video: press Open on PC to watch.", x0 + 2, ry, 0xFFFF3B30, 0.6f); ry += 10; }
            for (Block b : page) {
                if (ry > ui.bottom + 400) { ry += 10; continue; } // far below: just count
                switch (b.kind()) {
                    case "h" -> {
                        ry += 3;
                        for (String line : GroupsApp.wrap(ui, b.text(), (int) ((w - 6) / 0.8f))) { ui.text(line, x0 + 2, ry, ui.text(), 0.8f); ry += 9; }
                        ry += 2;
                    }
                    case "a" -> {
                        String label = ui.trim("› " + b.text(), tw);
                        ui.text(label, x0 + 2, ry, 0xFF0A84FF, 0.7f);
                        String href = b.href();
                        if (ry + 8 > listTop && ry < ui.bottom) ui.button(x0, ry - 1, w, 9, () -> { if (isVideo(href)) openOnComputer(href); else read(ui, href, true); });
                        ry += 9;
                    }
                    default -> {
                        for (String line : GroupsApp.wrap(ui, b.text(), tw)) { ui.text(line, x0 + 2, ry, ui.text(), 0.7f); ry += 8; }
                        ry += 4;
                    }
                }
            }
            ry += 10;
        }
        ui.unclip();
        ui.maxScroll(ry - start - (ui.bottom - listTop));
    }

    private int list(PhoneScreen.Ui ui, String head, List<String> items, int y, String empty) {
        y = ui.section(head, y);
        if (items.isEmpty()) { ui.text(empty, ui.x + 8, y + 2, ui.sub(), 0.6f); return y + 12; }
        for (String u : new ArrayList<>(items)) {
            ui.round(ui.x + 4, y, ui.x + ui.w - 4, y + 13, 4, ui.card());
            String shown = u.replaceFirst("^https?://(www\\.)?", "");
            ui.text(ui.trim((isVideo(u) ? "▶ " : "") + shown, (int) ((ui.w - 16) / 0.62f)), ui.x + 8, y + 4, ui.text(), 0.62f);
            ui.button(ui.x + 4, y, ui.w - 8, 13, () -> { if (isVideo(u)) openOnComputer(u); else read(ui, u, true); });
            y += 15;
        }
        return y + 2;
    }
}
