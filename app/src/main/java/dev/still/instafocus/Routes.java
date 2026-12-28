package dev.still.instafocus;

import java.net.URI;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Routing is independent of Android so the actual origin checks run in unit tests. */
final class Routes {
    static final String HOST = "https://www.instagram.com";
    static final String HOME = HOST + "/?variant=following";
    static final String DM = HOST + "/direct/inbox/";
    static final String LOGIN = HOST + "/accounts/login/";
    private static final Pattern REEL = Pattern.compile("^/(?:[A-Za-z0-9._]+/)?reels?/([A-Za-z0-9_-]+)/?$",
            Pattern.CASE_INSENSITIVE);

    static String path(String url) {
        if (url == null || url.indexOf('\\') >= 0) return null;
        try {
            URI u = URI.create(url);
            String host = u.getHost();
            if (!"https".equalsIgnoreCase(u.getScheme()) || u.getRawUserInfo() != null
                    || !("www.instagram.com".equalsIgnoreCase(host) || "instagram.com".equalsIgnoreCase(host))
                    || !(u.getPort() == -1 || u.getPort() == 443)) return null;
            String p = u.normalize().getPath();
            if (p == null || p.contains("\\") || p.contains("//") || p.contains("/../") || p.contains("/./")) return null;
            return p.isEmpty() ? "/" : p;
        } catch (IllegalArgumentException badUrl) { return null; }
    }

    static String reelId(String path) {
        if (path == null) return null;
        Matcher m = REEL.matcher(path);
        return m.matches() ? m.group(1) : null;
    }

    static boolean reelRoute(String path) {
        return path != null && path.toLowerCase(Locale.ROOT).matches("^/(?:[a-z0-9._]+/)?reels?(?:/.*)?$");
    }

    // A profile's Reels grid stays visible like its Posts and Reposts grids.
    // This is distinct from the standalone continuous /reels/ player.
    static boolean profileGrid(String path) {
        return path != null && path.matches("^/[A-Za-z0-9._]+/(?:tagged|reposts|saved|reels)/?$")
                && profile(path.split("/")[1]) != null;
    }

    static boolean chat(String path) {
        return path != null && path.startsWith("/direct/");
    }

    static boolean auth(String path) {
        return path != null && (path.startsWith("/accounts/") || path.startsWith("/challenge/")
                || path.startsWith("/auth/") || path.startsWith("/consent/") || path.startsWith("/checkpoint/"));
    }

    static String profile(String input) {
        String user = input.trim().replaceFirst("^@", "");
        if (!user.matches("[A-Za-z0-9_](?:[A-Za-z0-9._]{0,28}[A-Za-z0-9_])?") || user.contains("..")) return null;
        if (user.toLowerCase(Locale.ROOT).matches("explore|reels?|tv|stories|direct|accounts|p|about|shop|api|share|challenge|auth|oauth|web|legal|developer|profile|tags|live")) return null;
        return HOST + "/" + user + "/";
    }

    static boolean useRail(float widthDp,float heightDp) {
        return heightDp >= 268 && (widthDp >= 740 || (widthDp >= 580 && widthDp > heightDp));
    }
    private Routes() {}
}
