package com.modpack.linktablet.browser;

import org.jetbrains.annotations.Nullable;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Address rules for the Browser (1.15.0). Pure common code, so the client
 * address bar and the server's wall payload handlers apply the SAME rules
 * (never duplicate them): web pages only (http/https), at most
 * {@link #MAX_URL} characters, and anything that isn't an address becomes
 * a search.
 */
public final class BrowserUrls {

    public static final int MAX_URL = 2048;
    public static final String DEFAULT_HOME = "https://www.google.com/";
    public static final String SEARCH_PREFIX = "https://www.google.com/search?q=";

    private static final Pattern EXPLICIT_SCHEME = Pattern.compile("^([A-Za-z][A-Za-z0-9+.-]*)://(.*)$", Pattern.DOTALL);
    private static final String[] BARE_REFUSED = {
            "javascript:", "data:", "file:", "about:", "chrome:", "mod:", "view-source:", "blob:"};
    private static final Pattern LOCALHOST = Pattern.compile("^localhost(:\\d{1,5})?(/.*)?$", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern VIDEO_ID = Pattern.compile("^[A-Za-z0-9_-]{11}$");
    private static final Pattern DURATION = Pattern.compile("^(?:(\\d+)h)?(?:(\\d+)m)?(?:(\\d+)s?)?$");

    private BrowserUrls() {}

    /**
     * What typing {@code input} in an address bar loads, or null when it
     * is refused. Order: blank/too long → null; an explicit
     * {@code scheme://} must be http(s) with a host (kept as typed); bare
     * dangerous schemes → null; whitespace → search; {@code localhost}
     * → plain http; no dot → search; otherwise https. The cap applies to
     * the URL this BUILDS, not just what was typed: a search grows when
     * encoded (one CJK character becomes 9) and a bare host gains its
     * scheme, and a URL over {@link #MAX_URL} would break the payload and
     * component codecs that carry it.
     */
    @Nullable
    public static String normalize(@Nullable String input) {
        String url = build(input);
        return url != null && url.length() <= MAX_URL ? url : null;
    }

    @Nullable
    private static String build(@Nullable String input) {
        if (input == null) return null;
        String s = input.trim();
        if (s.isEmpty() || s.length() > MAX_URL) return null;
        Matcher m = EXPLICIT_SCHEME.matcher(s);
        if (m.matches()) {
            String scheme = m.group(1).toLowerCase(Locale.ROOT);
            if (!scheme.equals("http") && !scheme.equals("https")) return null;
            return host(m.group(2)).isEmpty() ? null : s;
        }
        String lower = s.toLowerCase(Locale.ROOT);
        for (String refused : BARE_REFUSED) {
            if (lower.startsWith(refused)) return null;
        }
        if (s.chars().anyMatch(Character::isWhitespace)) return search(s);
        if (LOCALHOST.matcher(s).matches()) return "http://" + s;
        if (s.indexOf('.') < 0) return search(s);
        return "https://" + s;
    }

    /** Which YouTube page a wall loads for a video link. */
    public enum YoutubeForm { EMBED, NOCOOKIE, WATCH }

    /**
     * Spike S3 (2026-12-30, MCEF 2.1.6 / Chromium 116): both embed forms
     * sat paused at 0:00 when loaded without a referrer, the normal watch
     * page played — so walls load the watch page (the page agent makes its
     * player fill the wall).
     */
    public static final YoutubeForm YOUTUBE_FORM = YoutubeForm.WATCH;

    /** What a wall's browser actually loads for its page: YouTube links in {@link #YOUTUBE_FORM}, everything else as is. */
    public static String wallTarget(String url) {
        String id = youtubeVideoId(url);
        if (id == null) return url;
        int start = youtubeStartSeconds(url);
        return switch (YOUTUBE_FORM) {
            case EMBED -> "https://www.youtube.com/embed/" + id + "?autoplay=1&mute=1&playsinline=1&rel=0"
                    + (start > 0 ? "&start=" + start : "");
            case NOCOOKIE -> "https://www.youtube-nocookie.com/embed/" + id + "?autoplay=1&mute=1&playsinline=1&rel=0"
                    + (start > 0 ? "&start=" + start : "");
            case WATCH -> "https://www.youtube.com/watch?v=" + id + (start > 0 ? "&t=" + start + "s" : "");
        };
    }

    /**
     * True when a YouTube wall's page now shows a DIFFERENT video than its
     * target — YouTube's autoplay can advance a watch page to the next
     * video, which would desync the wall from what its controller picked.
     * Redirects, consent pages and timestamps never count.
     */
    public static boolean leftTargetVideo(String target, String current) {
        String want = youtubeVideoId(target);
        if (want == null) return false;
        String now = youtubeVideoId(current);
        return now != null && !now.equals(want);
    }

    /** Console-channel prefix the handheld's page script uses to report a new-window target. */
    public static final String POPUP_PREFIX = "open:";

    /**
     * Where a handheld popup opens IN PLACE (1.15.0): JCEF cancels every
     * popup of an off-screen browser natively (spike S8), so the handheld's
     * page script reports {@code target=_blank} links and
     * {@code window.open} calls as {@code "open:<absolute url>"}. Only
     * absolute http(s) addresses that pass {@link #normalize} are honoured.
     */
    @Nullable
    public static String popupTarget(@Nullable String consoleBody) {
        if (consoleBody == null || !consoleBody.startsWith(POPUP_PREFIX)) return null;
        String url = consoleBody.substring(POPUP_PREFIX.length()).trim();
        String lower = url.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return null;
        return normalize(url);
    }

    private static String search(String words) {
        return SEARCH_PREFIX + URLEncoder.encode(words, StandardCharsets.UTF_8);
    }

    /** The host part of what follows {@code scheme://} (userinfo and port stripped). */
    private static String host(String rest) {
        int end = rest.length();
        for (int i = 0; i < rest.length(); i++) {
            char c = rest.charAt(i);
            if (c == '/' || c == '?' || c == '#') {
                end = i;
                break;
            }
        }
        String authority = rest.substring(0, end);
        int at = authority.lastIndexOf('@');
        if (at >= 0) authority = authority.substring(at + 1);
        if (authority.startsWith("[")) {
            int close = authority.indexOf(']');
            return close > 1 ? authority.substring(1, close) : "";
        }
        int colon = authority.indexOf(':');
        return colon >= 0 ? authority.substring(0, colon) : authority;
    }

    /** The 11-character video id of a YouTube watch/short/live/embed/youtu.be link, or null. */
    @Nullable
    public static String youtubeVideoId(@Nullable String url) {
        if (url == null) return null;
        Matcher m = EXPLICIT_SCHEME.matcher(url.trim());
        if (!m.matches()) return null;
        String rest = m.group(2);
        String host = host(rest).toLowerCase(Locale.ROOT);
        int slash = indexOfAny(rest, "/?#");
        String tail = slash < 0 ? "" : rest.substring(slash);
        int q = tail.indexOf('?');
        int hash = tail.indexOf('#');
        String path = tail.substring(0, q >= 0 ? q : hash >= 0 ? hash : tail.length());
        String query = q >= 0 ? tail.substring(q + 1, hash > q ? hash : tail.length()) : "";
        String id = null;
        if (host.equals("youtu.be") || host.equals("www.youtu.be")) {
            id = firstSegment(path);
        } else if (host.equals("youtube.com") || host.endsWith(".youtube.com")
                || host.equals("youtube-nocookie.com") || host.endsWith(".youtube-nocookie.com")) {
            if (path.equals("/watch")) {
                id = queryParam(query, "v");
            } else if (path.startsWith("/shorts/") || path.startsWith("/live/") || path.startsWith("/embed/")) {
                id = firstSegment(path.substring(path.indexOf('/', 1)));
            }
        }
        return id != null && VIDEO_ID.matcher(id).matches() ? id : null;
    }

    /** Start offset in seconds from a link's {@code t} or {@code start} parameter ("90", "90s", "1m30s", "1h2m3s"); 0 when absent or unreadable. */
    public static int youtubeStartSeconds(@Nullable String url) {
        if (url == null) return 0;
        int q = url.indexOf('?');
        if (q < 0) return 0;
        int hash = url.indexOf('#', q);
        String query = url.substring(q + 1, hash > q ? hash : url.length());
        String value = queryParam(query, "t");
        if (value == null) value = queryParam(query, "start");
        if (value == null || value.isEmpty()) return 0;
        Matcher d = DURATION.matcher(value);
        if (!d.matches()) return 0;
        long total = 0;
        if (d.group(1) != null) total += Long.parseLong(d.group(1)) * 3600;
        if (d.group(2) != null) total += Long.parseLong(d.group(2)) * 60;
        if (d.group(3) != null) total += Long.parseLong(d.group(3));
        return (int) Math.min(total, Integer.MAX_VALUE);
    }

    @Nullable
    private static String queryParam(String query, String name) {
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            String key = eq >= 0 ? pair.substring(0, eq) : pair;
            if (key.equals(name)) return eq >= 0 ? pair.substring(eq + 1) : "";
        }
        return null;
    }

    @Nullable
    private static String firstSegment(String path) {
        if (!path.startsWith("/")) return null;
        int next = path.indexOf('/', 1);
        String seg = next < 0 ? path.substring(1) : path.substring(1, next);
        return seg.isEmpty() ? null : seg;
    }

    private static int indexOfAny(String s, String chars) {
        for (int i = 0; i < s.length(); i++) {
            if (chars.indexOf(s.charAt(i)) >= 0) return i;
        }
        return -1;
    }
}
