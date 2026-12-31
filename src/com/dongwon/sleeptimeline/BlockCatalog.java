package com.dongwon.sleeptimeline;

import java.net.URI;
import java.net.URLDecoder;
import java.util.*;
import java.util.regex.*;

/** Trusted defaults plus locally confirmed additions, indexed by Android package. */
final class BlockCatalog {
    static final String CHZZK = "com.navercorp.game.android.community";
    private static final Pattern ID = Pattern.compile("[a-zA-Z][a-zA-Z0-9_]*(?:\\.[a-zA-Z][a-zA-Z0-9_]*)+");
    private static final Pattern LINK = Pattern.compile("(?i)(?<![\\w./?=&])https://play\\.google\\.com/store/apps/details\\?[^\\s<>\"']+");
    private static final Pattern RESERVED = Pattern.compile(
        "(?:^|\\.)(?:launcher\\d*|systemui|settings|permissioncontroller|packageinstaller|incallui|dialer|emergency|emergencydialer|inputmethod|setupwizard|keyguard|telecom|telephony)(?:\\.|$)");
    private static final Pattern SPACE = Pattern.compile("[\\s\\p{Z}\\u200B\\u200E\\u200F]+");
    private final LinkedHashMap<String,String> apps = new LinkedHashMap<>();
    private final HashSet<String> names = new HashSet<>();

    BlockCatalog(Map<String,?> saved) {
        apps.put(BlockRules.GAME, "하스스톤");
        apps.put(BlockRules.EATS, "쿠팡이츠");
        apps.put(CHZZK, "치지직");
        for (String pkg : new TreeSet<String>(saved.keySet())) {
            Object raw = saved.get(pkg);
            if (raw instanceof String && !apps.containsKey(pkg) && allowed(pkg) && validTitle((String)raw)) {
                apps.put(pkg, ((String)raw).trim());
            }
        }
        for (String title : apps.values()) names.add(normalize(title));
    }

    static boolean allowed(String pkg) {
        if (pkg == null || pkg.length() > 220 || !ID.matcher(pkg).matches()) return false;
        if (pkg.startsWith("android.") || RESERVED.matcher(pkg).find()) return false;
        switch (pkg) {
            case "com.dongwon.sleeptimeline": case BlockRules.STORE: case "com.android.phone":
            case "com.google.android.gms": case "com.google.android.gsf": case "com.android.shell":
            case "com.sec.android.app.launcher": case "com.samsung.android.honeyboard":
            case "com.samsung.android.app.telephonyui": case "com.samsung.android.app.contacts":
            case "com.android.contacts": case "com.google.android.contacts": case "com.android.server.telecom":
            case "com.samsung.android.lool": case "com.android.providers.settings": return false;
            default: return true;
        }
    }

    static boolean validTitle(String name) {
        if (name == null || name.length() > 140 || name.matches("(?s).*[\\p{Cc}\\u202A-\\u202E\\u2066-\\u2069].*")) return false;
        String n = normalize(name);
        return !n.isEmpty() && !Arrays.asList("설치","install","다시설치","reinstall","googleplay","play스토어").contains(n);
    }

    static String normalize(String s) {
        return SPACE.matcher(s).replaceAll("").toLowerCase(Locale.ROOT).replace('–','-').replace('—','-');
    }

    boolean contains(String pkg) { return apps.containsKey(pkg); }
    boolean titleMatches(String normalized) {
        if (names.contains(normalized)) return true;
        // Many launchers omit the marketing subtitle following a spaced dash.
        int dash = normalized.indexOf('-');
        return dash >= 3 && names.contains(normalized.substring(0,dash))
                && !normalized.startsWith("쿠팡이츠-") && !normalized.startsWith("coupangeats-");
    }
    Map<String,String> entries() { return Collections.unmodifiableMap(apps); }

    String[] packages() {
        ArrayList<String> result = new ArrayList<>(apps.keySet());
        result.add(BlockRules.STORE);
        return result.toArray(new String[0]);
    }

    static String fromPlay(String text) {
        if (text == null || text.length() > 8192) return null;
        Matcher m = LINK.matcher(text);
        if (!m.find()) return null;
        String url = m.group();
        if (m.find()) return null;
        try {
            URI u = new URI(url);
            if (!"play.google.com".equalsIgnoreCase(u.getHost()) || !"/store/apps/details".equals(u.getPath())) return null;
            String id = null;
            for (String p : u.getRawQuery().split("&")) {
                if (!p.startsWith("id=")) continue;
                if (id != null) return null;
                id = URLDecoder.decode(p.substring(3), "UTF-8");
            }
            return id != null && id.length() <= 220 && ID.matcher(id).matches() ? id : null;
        } catch (Exception invalid) { return null; }
    }
}
