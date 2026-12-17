package cn.wxllq.tv;

import java.io.UnsupportedEncodingException;
import java.net.IDN;
import java.net.URLEncoder;
import java.util.Locale;
import java.util.regex.Pattern;

/** Resolution is shared by the keyboard, text input, bookmarks and external links. */
final class Address {
    static final String[] ENGINES = {"百度", "必应", "搜狗", "Google"};
    private static final String[] SEARCH = {"https://www.baidu.com/s?wd=", "https://cn.bing.com/search?q=",
            "https://www.sogou.com/web?query=", "https://www.google.com/search?q="};
    private static final Pattern PROTOCOL = Pattern.compile("^[a-zA-Z][a-zA-Z0-9+.\\-]*:.*");
    private static final Pattern HOST_PORT = Pattern.compile("^[^/: ]+:[0-9]{1,5}([/?#].*)?$");
    private static final Pattern SPACE = Pattern.compile("[\\p{Z}\\s]");

    static boolean web(String value) {
        if (value == null || value.length() > 16384 || value.indexOf('\\') >= 0) return false;
        int start = value.regionMatches(true, 0, "https://", 0, 8) ? 8 :
                value.regionMatches(true, 0, "http://", 0, 7) ? 7 : -1;
        if (start < 0) return false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c <= 32 || c == 127 || (c >= 0x202a && c <= 0x202e) || (c >= 0x2066 && c <= 0x2069)) return false;
        }
        return validHost(authority(value.substring(start)), false);
    }

    private static String authority(String s) {
        int i = 0;
        while (i < s.length() && "/?#".indexOf(s.charAt(i)) < 0) i++;
        return s.substring(0, i);
    }

    private static boolean validHost(String authority, boolean implicit) {
        if (authority.length() == 0 || authority.indexOf('@') >= 0 || SPACE.matcher(authority).find()) return false;
        int colon = authority.lastIndexOf(':');
        boolean port = colon >= 0 && colon > authority.lastIndexOf(']');
        if (port) {
            String n = authority.substring(colon + 1);
            if (!n.matches("[0-9]{1,5}") || Integer.parseInt(n) > 65535 || Integer.parseInt(n) == 0) return false;
            authority = authority.substring(0, colon);
        }
        if (authority.startsWith("[") && authority.endsWith("]")) {
            return authority.matches("\\[[a-fA-F0-9:.]+\\]") && authority.contains(":");
        }
        String host;
        try { host = IDN.toASCII(authority, IDN.USE_STD3_ASCII_RULES); }
        catch (IllegalArgumentException e) { return false; }
        if (host.length() == 0 || host.length() > 253 || host.startsWith(".") || host.contains("..")) return false;
        if (host.matches("[0-9.]+")) {
            String[] parts = host.split("\\.", -1);
            if (parts.length != 4) return false;
            for (String p : parts) if (p.length() == 0 || p.length() > 3 || Integer.parseInt(p) > 255) return false;
            return true;
        }
        if (!implicit || port || "localhost".equalsIgnoreCase(host)) return true;
        int dot = host.lastIndexOf('.');
        return dot > 0 && host.length() - dot > 2;
    }

    static String resolve(String raw, int engine) {
        String s = raw == null ? "" : raw.trim();
        if (s.length() == 0 || s.length() > 8192) return null;
        String lower = s.toLowerCase(Locale.US);
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            int end = s.indexOf(':');
            String url = lower.substring(0, end) + s.substring(end).replace(" ", "%20");
            return web(url) ? url : null;
        }
        if (PROTOCOL.matcher(s).matches() && !HOST_PORT.matcher(s).matches()) return null;
        if (!SPACE.matcher(s).find() && validHost(authority(s), true)) {
            String url = "https://" + s;
            return web(url) ? url : null;
        }
        try { return SEARCH[engine >= 0 && engine < SEARCH.length ? engine : 0] + URLEncoder.encode(s, "UTF-8"); }
        catch (UnsupportedEncodingException impossible) { throw new AssertionError(impossible); }
    }
}
