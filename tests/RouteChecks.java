package dev.still.instafocus;

import java.util.Objects;

/** Run this as a Java main class alongside Routes.java. No device or account needed. */
public final class RouteChecks {
    private static int count;
    private static void check(String label, Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError(label + " expected " + expected + ", got " + actual);
        }
        count++;
    }

    public static void main(String[] args) {
        check("Following", "https://www.instagram.com/?variant=following", Routes.HOME);
        check("home path", "/", Routes.path(Routes.HOME));
        check("apex origin", "/", Routes.path("https://instagram.com"));
        check("explicit TLS port", "/example/", Routes.path("https://WWW.INSTAGRAM.COM:443/example/?tab=1#posts"));
        for (String url : new String[]{null, "", "/direct/inbox/", "http://instagram.com/",
                "https://instagram.com.example.org/", "https://www.instagram.com:8080/",
                "https://name@www.instagram.com/", "https://example.org/?url=https://instagram.com/",
                "mailto:info@example.org", "https://www.instagram.com/bad path"}) {
            check("origin " + url, null, Routes.path(url));
        }

        for (String input : new String[]{"@alpha.1", " beta_7 ", "A", "_2", "abcdefghijklmnopqrstuvwxyz1234"}) {
            check("lookup " + input, Routes.HOST + "/" + input.trim().replace("@", "") + "/", Routes.profile(input));
        }
        for (String input : new String[]{"", "@", "abc..xyz", "abc.", ".abc", "a b", "@@hello",
                "a/b", "https://example.org", "abcdefghijklmnopqrstuvwxyz12345", "@reels", "Explore",
                "DIRECT", "p", "Stories", "reel", "accounts", "tags", "shop", "share"}) {
            check("invalid lookup " + input, null, Routes.profile(input));
        }

        for (String path : new String[]{"/reel/Ab_9-x/", "/reels/Ab_9-x", "/a.name/reel/Ab_9-x/"}) {
            String route = Routes.path(Routes.HOST + path + "?ref=chat#fragment");
            check("single reel " + path, true, Routes.reelRoute(route));
            check("single ID " + path, "Ab_9-x", Routes.reelId(route));
        }
        for (String path : new String[]{"/reels", "/reels/", "/someone/reels/", "/a.b/reels/videos/extra/"}) {
            check("feed " + path, true, Routes.reelRoute(path));
            check("no single ID " + path, null, Routes.reelId(path));
        }
        for (String path : new String[]{null, "/", "/reels_editor/", "/p/abcdef/", "/stories/alex/123/", "/direct/t/123/"}) {
            check("ordinary " + path, false, Routes.reelRoute(path));
        }
        check("chat inbox", true, Routes.chat(Routes.path(Routes.DM)));
        check("chat thread", true, Routes.chat("/direct/t/123/"));
        check("ordinary profile", false, Routes.chat("/directors/"));
        check("login", true, Routes.auth(Routes.path(Routes.LOGIN)));
        check("challenge", true, Routes.auth("/challenge/302/"));
        check("checkpoint", true, Routes.auth("/checkpoint/"));
        check("profile", false, Routes.auth("/alice/"));
        for (String path : new String[]{"/person/tagged/","/a.b/reposts/","/someone/reels/","/abc/saved/","/someone/reels"})
            check("intact grid "+path,true,Routes.profileGrid(path));
        for (String path : new String[]{"/reels/","/direct/reels/","/foo/reel/ABC/","/explore/"})
            check("not a grid "+path,false,Routes.profileGrid(path));
        check("narrow phone",false,Routes.useRail(320,640));
        check("phone portrait",false,Routes.useRail(390,844));
        check("phone landscape",true,Routes.useRail(844,390));
        check("tablet portrait",false,Routes.useRail(600,960));
        check("tablet landscape",true,Routes.useRail(960,600));
        check("large tablet",true,Routes.useRail(800,1280));
        check("split screen",false,Routes.useRail(422,640));
        check("very short window",false,Routes.useRail(790,258));
        System.out.println("Passed " + count + " origin, profile, chat and route checks.");
    }
}
