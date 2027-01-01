package com.dongwon.sleeptimeline;

import java.util.ArrayList;

import java.util.regex.Pattern;

/** One fresh matcher per Play window. Never persist or log its contents. */
final class BlockRules {
    static final String STORE = "com.android.vending";
    static final String GAME = "com.blizzard.wtcg.hearthstone";
    static final String EATS = "com.coupang.mobile.eats";

    private final BlockCatalog catalog;
    private final boolean allowEats;
    BlockRules(BlockCatalog catalog) { this(catalog,false); }
    BlockRules(BlockCatalog catalog, boolean allowEats) {
        this.catalog = catalog;
        this.allowEats = allowEats;
    }
    static boolean blocks(BlockCatalog catalog, String pkg, boolean allowEats) {
        return catalog.contains(pkg) && !(allowEats && EATS.equals(pkg));
    }

    // Match whole names, including the Korean/English Play listing subtitles.
    // For merged accessibility labels only the leading title can identify an app.
    private static final Pattern PART = Pattern.compile("[,\\n·]");
    private static final Pattern EATS_TITLE = Pattern.compile("(?:쿠팡이츠|coupangeats)(?:[-–—:](?:와우회원배달비0원|fooddelivery))?");
    private static final Pattern TITLE = Pattern.compile(
        "(?:치지직(?:-chzzk)?|chzzk)|(?:하스스톤|hearthstone)[®™]?");
    private static boolean install(String s) {
        return "설치".equals(s) || "install".equals(s) || "다시설치".equals(s) || "reinstall".equals(s);
    }

    private final ArrayList<Integer> titles = new ArrayList<>();
    private final ArrayList<Integer> buttons = new ArrayList<>();

    // Coordinates are relative to the top of the active Play window in dp.
    void add(CharSequence label, int y) {
        if (label == null || label.length() == 0 || label.length() > 420) return;
        String[] parts = PART.split(label.toString(), 16);
        boolean title = catalog.titleMatches(BlockCatalog.normalize(label.toString())), action = false;
        for (int i = 0; i < parts.length; i++) {
            String part = BlockCatalog.normalize(parts[i]);
            if (i == 0) {
                if (EATS_TITLE.matcher(part).matches()) title = !allowEats;
                else title |= TITLE.matcher(part).matches() || catalog.titleMatches(part);
            }
            if (install(part)) action = true;
        }
        if (title) titles.add(y);
        if (action) buttons.add(y);
    }

    boolean matches() {
        // A quick-install row, or the top listing with its button underneath.
        // Avoid pairing lower recommendations with the listing's Install button.
        for (int title : titles) for (int button : buttons) {
            int delta = button - title;
            if (Math.abs(delta) <= 38 || (title <= 245 && delta >= 0 && delta <= 310)) return true;
        }
        return false;
    }
}
