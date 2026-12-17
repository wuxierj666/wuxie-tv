package cn.wxllq.tv;

import android.content.Context;
import android.os.Build;
import android.webkit.WebView;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URI;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Offline ad-network rules plus a small cosmetic filter for common ad placements. */
final class AdBlocker {
    private static volatile Set<String> hosts = Collections.emptySet();
    private static volatile String script;

    private AdBlocker() {}

    static void initialize(Context context) {
        if (script != null) return;
        synchronized (AdBlocker.class) {
            if (script != null) return;
            HashSet<String> rules = new HashSet<>();
            BufferedReader reader = null;
            try {
                reader = new BufferedReader(new InputStreamReader(context.getAssets().open("ad_hosts.txt"), "UTF-8"));
                String line;
                while ((line = reader.readLine()) != null) {
                    String host = line.trim().toLowerCase(Locale.US);
                    if (host.length() > 0 && host.charAt(0) != '#') rules.add(host);
                }
            } catch (IOException error) {
                android.util.Log.w("WuXie", "Built-in ad host rules could not be read", error);
            } finally {
                if (reader != null) try { reader.close(); } catch (IOException ignored) {}
            }
            hosts = Collections.unmodifiableSet(rules);
            ViaRules.initialize(context);
            StringBuilder source = new StringBuilder();
            reader = null;
            try {
                reader = new BufferedReader(new InputStreamReader(context.getAssets().open("adblock.js"), "UTF-8"));
                String line;
                while ((line = reader.readLine()) != null) source.append(line).append('\n');
                script = source.toString();
            } catch (IOException error) {
                android.util.Log.w("WuXie", "Built-in page ad filter could not be read", error);
                script = "";
            } finally {
                if (reader != null) try { reader.close(); } catch (IOException ignored) {}
            }
        }
    }

    static boolean blocks(String address, String pageAddress) {
        URI target = parse(address);
        if (target == null) return false;
        int via = ViaRules.match(address,pageAddress);
        if (via != ViaRules.NONE) return via == ViaRules.BLOCK;
        String host = cleanHost(target.getHost());
        if (host.length() == 0) return false;
        URI page = parse(pageAddress);
        String firstParty = page == null ? "" : cleanHost(page.getHost());
        if (firstParty.length() > 0 && registrableSite(host).equals(registrableSite(firstParty))) return false;

        String candidate = host;
        while (candidate.length() > 0) {
            if (hosts.contains(candidate)) return true;
            int dot = candidate.indexOf('.');
            if (dot < 0) break;
            candidate = candidate.substring(dot + 1);
        }

        // Ad-specific host labels catch common self-hosted ad servers without
        // suppressing ordinary words such as "address" or "loading".
        if (host.matches("^(?:ads|adserver|adservice|adnetwork|advertising|advertisement)(?:[0-9-]*\\.).+")) return true;

        String path = target.getPath();
        if (path == null) return false;
        path = path.toLowerCase(Locale.US);
        return path.contains("/pagead/") || path.contains("/adsystem/") ||
                path.contains("/adserver/") || path.contains("/adserv/") ||
                path.contains("/bannerad/") || path.contains("/bannerads/");
    }

    static void inject(WebView web,String pageAddress) {
        String current = script;
        if (current == null || current.length() == 0) return;
        String[] siteSelectors = ViaRules.cosmeticSelectors(pageAddress);
        if (siteSelectors.length > 0) {
            StringBuilder prefix = new StringBuilder("window.__wxllqViaSelectors=[");
            for (int i=0;i<siteSelectors.length;i++) {
                if (i>0) prefix.append(',');
                prefix.append(quoteJavaScript(siteSelectors[i]));
            }
            current = prefix.append("];\n").append(current).toString();
        }
        if (Build.VERSION.SDK_INT >= 19) Platform.Script.inject(web, current);
        else web.loadUrl("javascript:" + current);
    }

    private static String quoteJavaScript(String value) {
        StringBuilder out = new StringBuilder("\"");
        for (int i=0;i<value.length();i++) {
            char c=value.charAt(i);
            if (c=='\\' || c=='\"') out.append('\\').append(c);
            else if (c=='\n') out.append("\\n");
            else if (c=='\r') out.append("\\r");
            else if (c=='\t') out.append("\\t");
            else out.append(c);
        }
        return out.append('\"').toString();
    }

    private static URI parse(String value) {
        if (value == null) return null;
        try {
            URI result = new URI(value);
            String scheme = result.getScheme();
            if (scheme == null || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))) return null;
            return result;
        } catch (Exception ignored) { return null; }
    }

    private static String cleanHost(String value) {
        if (value == null) return "";
        String host = value.toLowerCase(Locale.US);
        while (host.endsWith(".") && host.length() > 1) host = host.substring(0, host.length() - 1);
        return host;
    }

    private static String registrableSite(String host) {
        String[] labels = host.split("\\.");
        if (labels.length <= 2) return host;
        String suffix = labels[labels.length - 2] + "." + labels[labels.length - 1];
        if ("co.uk org.uk me.uk ltd.uk plc.uk net.uk com.uk ac.uk gov.uk sch.uk com.au net.au org.au com.br com.cn net.cn org.cn com.hk com.sg co.jp ne.jp or.jp co.kr or.kr co.nz com.mx com.tr com.tw com.ar co.in firm.in net.in org.in co.za com.my com.vn com.ph com.pk".contains(suffix)) {
            return labels[labels.length - 3] + "." + suffix;
        }
        return suffix;
    }
}
