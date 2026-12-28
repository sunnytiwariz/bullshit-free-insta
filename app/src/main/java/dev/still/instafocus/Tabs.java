package dev.still.instafocus;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Geometry and label checks shared by the service and the offline fixture tests. */
final class Tabs {
    static final String LITE = "com.instagram.lite";
    enum Kind { NONE, HOME, OTHER, SEARCH, EXPLORE, REELS }
    private static final Pattern PREFIX = Pattern.compile("^(?:selected|चुना गया)[, ]+");
    private static final Pattern SUFFIX = Pattern.compile(
        "(?:[, ]+(?:selected|button|tab|टैब|बटन|चुना गया|[0-9]+ of [0-9]+|[0-9]+/[0-9]+))+$");

    static Kind identify(String resource, CharSequence label) {
        String id = resource == null ? "" : resource.substring(resource.lastIndexOf('/') + 1);
        switch (id) {
            case "clips_tab": case "reels_tab": case "tab_reels": return Kind.REELS;
            case "explore_tab": case "tab_explore": return Kind.EXPLORE;
            case "search_tab": case "tab_search": return Kind.SEARCH;
            case "feed_tab": case "home_tab": case "tab_home": return Kind.HOME;
            case "profile_tab": case "creation_tab": case "direct_tab":
            case "news_tab": case "notification_tab": return Kind.OTHER;
        }
        if (label == null || label.length() > 72) return Kind.NONE;
        String name = PREFIX.matcher(label.toString().toLowerCase(Locale.ROOT).trim()).replaceFirst("");
        name = SUFFIX.matcher(name).replaceFirst("").trim();
        switch (name) {
            case "home": case "feed": case "होम": return Kind.HOME;
            case "reels": case "रील्स": case "रील": return Kind.REELS;
            case "search": case "खोजें": case "सर्च": return Kind.SEARCH;
            case "explore": case "search and explore": case "search & explore":
            case "explore and search": case "एक्सप्लोर": case "एक्सप्लोर करें":
            case "खोजें और एक्सप्लोर करें": return Kind.EXPLORE;
            case "profile": case "your profile": case "create": case "new post":
            case "messages": case "direct": case "activity": case "notifications":
            case "प्रोफ़ाइल": case "प्रोफाइल": case "बनाएँ": case "मैसेज": return Kind.OTHER;
            default: return Kind.NONE;
        }
    }

    static final class Box {
        final int l, t, r, b;
        Box(int left, int top, int right, int bottom) {l=left; t=top; r=right; b=bottom;}
        int x() {return l + (r-l)/2;}
        int y() {return t + (b-t)/2;}
        int width() {return r-l;}
        int height() {return b-t;}
        boolean inside(Box a) {return l>=a.l && r<=a.r && t>=a.t && b<=a.b;}
        boolean overlaps(Box a) {return l<a.r && r>a.l && t<a.b && b>a.t;}
    }
    static final class Item {
        final Kind kind;
        final Box box;
        Item(Kind kind, Box box) {this.kind=kind; this.box=box;}
    }

    private final float density;
    private final Box window;
    private final List<Item> nodes = new ArrayList<>();
    Tabs(Box window, float density) {this.window = window; this.density = density;}
    private int dp(int v) {return Math.round(density*v);}
    boolean edge(Box box) {
        return box.b > window.b - dp(125)
            || (window.width() >= dp(540) && (box.l < window.l+dp(94) || box.r > window.r-dp(94)));
    }
    boolean plausible(Box box) {
        return box.inside(window) && edge(box) && box.width() >= dp(14) && box.height() >= dp(14)
            && box.width() <= Math.min(dp(300),window.width()/3) && box.height() <= dp(100);
    }
    void add(Kind kind, Box box) {
        if (kind == Kind.NONE || !plausible(box)) return;
        for (Item n : nodes)
            if (n.kind == kind && Math.abs(n.box.x()-box.x()) <= dp(6)
                    && Math.abs(n.box.y()-box.y()) <= dp(6)) return;
        nodes.add(new Item(kind,box));
    }
    private boolean onLine(Box a, Box b, boolean rail) {
        return rail ? Math.abs(a.x()-b.x()) <= dp(14) : Math.abs(a.y()-b.y()) <= dp(14);
    }
    /** Require a real Home control and at least two other distinct aligned controls.
     * Never guess using screen fractions alone. Leave ambiguous layouts untouched. */
    List<Item> matches() {
        for (Item home : nodes) {
            if (home.kind != Kind.HOME) continue;
            for (int axis=0; axis<2; axis++) {
                boolean rail = axis==1;
                if (rail ? window.width()<dp(540) ||
                        Math.min(home.box.x()-window.l,window.r-home.box.x())>dp(88)
                        : window.b-home.box.y()>dp(114)) continue;
                List<Item> line = new ArrayList<>();
                boolean explicitExplore=false;
                for (Item n : nodes) {
                    if (!onLine(home.box,n.box,rail)) continue;
                    if (n!=home && n.kind==Kind.HOME) continue;
                    boolean duplicate=false;
                    for (Item old:line) if (old.box.overlaps(n.box)) {duplicate=true;break;}
                    if (duplicate) continue;
                    line.add(n);
                    explicitExplore |= n.kind==Kind.EXPLORE;
                }
                if (line.size()<3 || line.size()>8 || !line.contains(home)) continue;
                List<Item> result = new ArrayList<>();
                boolean reels=false, explore=false, ambiguous=false;
                for (Item item : line) {
                    if (item.kind==Kind.REELS) {
                        if (reels) ambiguous=true;
                        reels=true;
                    } else if (item.kind==Kind.EXPLORE ||
                            (item.kind==Kind.SEARCH && !explicitExplore)) {
                        if (explore) ambiguous=true;
                        explore=true;
                    } else continue;
                    result.add(item);
                }
                if (!ambiguous && !result.isEmpty()) return result;
            }
        }
        return new ArrayList<>();
    }
}
