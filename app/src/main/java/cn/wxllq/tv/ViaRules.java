package cn.wxllq.tv;

import android.content.Context;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Small, offline parser for the ABP-style rules bundled by the supplied Via build. */
final class ViaRules {
    static final int NONE = 0, BLOCK = 1, ALLOW = -1;
    private static volatile Index index = Index.EMPTY;

    private ViaRules() {}

    static void initialize(Context context) {
        if (!index.loaded) reload(context);
    }

    /** Build an immutable combined index, then publish it in one step. */
    static void reload(Context context) {
        Context app=context.getApplicationContext();
        if (app==null) app=context;
        synchronized (ViaRules.class) {
            HashMap<String,List<Rule>> blockHosts = new HashMap<>();
            HashMap<String,List<Rule>> allowHosts = new HashMap<>();
            ArrayList<Rule> blockUrls = new ArrayList<>();
            ArrayList<Rule> allowUrls = new ArrayList<>();
            HashMap<String,List<String>> cosmeticRules = new HashMap<>();
            if (app.getSharedPreferences("breeze",Context.MODE_PRIVATE).getBoolean("via_builtin",true)) {
                BufferedReader reader=null;
                try {
                    reader=new BufferedReader(new InputStreamReader(app.getAssets().open("via_simple.txt"),"UTF-8"));
                    read(reader,blockHosts,allowHosts,blockUrls,allowUrls,cosmeticRules);
                } catch (IOException | RuntimeException error) {
                    android.util.Log.w("WuXie","Via-compatible built-in rules could not be read",error);
                } finally { if (reader!=null) try { reader.close(); } catch (IOException ignored) {} }
            }
            for (RuleSubscriptions.Entry subscription:RuleSubscriptions.list(app)) {
                if (!subscription.enabled) continue;
                File cache=RuleSubscriptions.cacheFile(app,subscription);
                if (!cache.isFile() || cache.length()==0 || cache.length()>4L*1024L*1024L) continue;
                BufferedReader reader=null;
                try {
                    reader=new BufferedReader(new InputStreamReader(new FileInputStream(cache),"UTF-8"));
                    read(reader,blockHosts,allowHosts,blockUrls,allowUrls,cosmeticRules);
                } catch (IOException | RuntimeException error) {
                    android.util.Log.w("WuXie","A saved rule subscription could not be read",error);
                } finally { if (reader!=null) try { reader.close(); } catch (IOException ignored) {} }
            }
            index = new Index(freeze(blockHosts),freeze(allowHosts),
                    Collections.unmodifiableList(blockUrls),Collections.unmodifiableList(allowUrls),
                    freeze(cosmeticRules),true);
        }
    }

    private static void read(BufferedReader reader,HashMap<String,List<Rule>> blockHosts,
                             HashMap<String,List<Rule>> allowHosts,ArrayList<Rule> blockUrls,
                             ArrayList<Rule> allowUrls,HashMap<String,List<String>> cosmeticRules)
            throws IOException {
        String raw;
        while ((raw=reader.readLine())!=null) {
            String line=raw.trim();
            if (line.length()==0) continue;
            if (line.charAt(0)=='\ufeff') line=line.substring(1);
            if (line.length()==0 || line.charAt(0)=='!') continue;
            int cosmetic=line.indexOf("##");
            if (cosmetic>=0) {
                String selector=line.substring(cosmetic+2).trim();
                String[] domains=line.substring(0,cosmetic).toLowerCase(Locale.US).split(",");
                if (selector.length()>0) for (String domain:domains) addCosmetic(cosmeticRules,domain.trim(),selector);
                continue;
            }
            if (line.charAt(0)=='#' || line.indexOf("#@#")>=0) continue;
            boolean exception=line.startsWith("@@");
            if (exception) line=line.substring(2);
            int dollar=line.indexOf('$');
            String pattern=(dollar<0?line:line.substring(0,dollar)).trim().toLowerCase(Locale.US);
            String options=dollar<0?"":line.substring(dollar+1);
            Rule rule=new Rule(pattern,options,exception);
            if (rule.host!=null) addRule(exception?allowHosts:blockHosts,rule.host,rule);
            else (exception?allowUrls:blockUrls).add(rule);
        }
    }

    /** Return ALLOW, BLOCK, or NONE; explicit Via exceptions take priority. */
    static int match(String address, String pageAddress) {
        Index rules = index;
        if (!rules.loaded) return NONE;
        if (address == null || !(address.regionMatches(true,0,"http://",0,7) ||
                address.regionMatches(true,0,"https://",0,8))) return NONE;
        URI request = parse(address);
        String host = request == null ? "" : clean(request.getHost());
        URI page = parse(pageAddress);
        String pageHost = page == null ? "" : clean(page.getHost());
        boolean thirdParty = host.length() > 0 && pageHost.length() > 0 && !sameSite(host, pageHost);
        String url = address.toLowerCase(Locale.US);
        String path = request == null ? "" : request.getRawPath();
        if (path == null) path = "";
        path = path.toLowerCase(Locale.US);
        String query = request == null ? null : request.getRawQuery();
        String pathAndQuery = query == null ? path : path + "?" + query.toLowerCase(Locale.US);

        if (urlRulesMatch(rules.allowUrls,url,pathAndQuery,pageHost,thirdParty) ||
                host.length()>0 && hostRulesMatch(rules.allowHosts,host,url,pathAndQuery,pageHost,thirdParty)) return ALLOW;
        if (urlRulesMatch(rules.blockUrls,url,pathAndQuery,pageHost,thirdParty) ||
                host.length()>0 && hostRulesMatch(rules.blockHosts,host,url,pathAndQuery,pageHost,thirdParty)) return BLOCK;
        return NONE;
    }

    static String[] cosmeticSelectors(String pageAddress) {
        Index rules = index;
        URI page = parse(pageAddress);
        if (!rules.loaded || page == null) return new String[0];
        String host = clean(page.getHost());
        ArrayList<String> found = new ArrayList<>();
        String candidate = host;
        while (candidate.length() > 0) {
            List<String> values = rules.cosmetics.get(candidate);
            if (values != null) found.addAll(values);
            int dot = candidate.indexOf('.');
            if (dot < 0) break;
            candidate = candidate.substring(dot + 1);
        }
        return found.toArray(new String[found.size()]);
    }

    private static boolean hostRulesMatch(Map<String,List<Rule>> rules, String host, String url,
                                          String path, String page, boolean thirdParty) {
        String candidate = host;
        while (candidate.length() > 0) {
            List<Rule> entries = rules.get(candidate);
            if (entries != null) for (Rule rule : entries)
                if (rule.matches(url,path,page,thirdParty)) return true;
            int dot = candidate.indexOf('.');
            if (dot < 0) break;
            candidate = candidate.substring(dot + 1);
        }
        return false;
    }

    private static boolean urlRulesMatch(List<Rule> rules, String url, String path,
                                         String page, boolean thirdParty) {
        for (Rule rule : rules) if (rule.matches(url,path,page,thirdParty)) return true;
        return false;
    }

    private static void addRule(Map<String,List<Rule>> map,String key,Rule value) {
        List<Rule> values = map.get(key);
        if (values == null) { values = new ArrayList<>(); map.put(key,values); }
        values.add(value);
    }
    private static void addCosmetic(Map<String,List<String>> map,String key,String value) {
        List<String> values = map.get(key);
        if (values == null) { values = new ArrayList<>(); map.put(key,values); }
        values.add(value);
    }
    private static <T> Map<String,List<T>> freeze(Map<String,List<T>> source) {
        HashMap<String,List<T>> result = new HashMap<>();
        for (Map.Entry<String,List<T>> entry : source.entrySet())
            result.put(entry.getKey(),Collections.unmodifiableList(entry.getValue()));
        return Collections.unmodifiableMap(result);
    }

    private static URI parse(String value) {
        if (value == null) return null;
        try {
            URI uri = new URI(value);
            String scheme = uri.getScheme();
            if (scheme == null || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))) return null;
            return uri;
        } catch (Exception ignored) { return null; }
    }
    private static String clean(String host) {
        if (host == null) return "";
        String value = host.toLowerCase(Locale.US);
        while (value.endsWith(".") && value.length() > 1) value = value.substring(0,value.length()-1);
        return value;
    }
    private static boolean domainMatches(String host,String domain) {
        return host.equals(domain) || host.endsWith("." + domain);
    }
    private static boolean sameSite(String a,String b) {
        if (isIp(a) || isIp(b)) return a.equals(b);
        return registrable(a).equals(registrable(b));
    }
    private static boolean isIp(String host) {
        if (host.indexOf(':') >= 0) return true;
        if (host.length() == 0) return false;
        for (int i=0;i<host.length();i++) {
            char c=host.charAt(i);
            if (!(c>='0'&&c<='9') && c!='.') return false;
        }
        return true;
    }
    private static String registrable(String host) {
        String[] labels = host.split("\\.");
        if (labels.length <= 2) return host;
        String suffix = labels[labels.length-2] + "." + labels[labels.length-1];
        if ("co.uk org.uk me.uk ltd.uk plc.uk net.uk com.uk ac.uk gov.uk sch.uk com.au net.au org.au com.br com.cn net.cn org.cn com.hk com.sg co.jp ne.jp or.jp co.kr or.kr co.nz com.mx com.tr com.tw com.ar co.in firm.in net.in org.in co.za com.my com.vn com.ph com.pk".contains(suffix))
            return labels[labels.length-3] + "." + suffix;
        return suffix;
    }
    private static Pattern wildcard(String value,boolean substring) {
        StringBuilder expression = new StringBuilder(substring ? ".*" : "^");
        for (int i=0;i<value.length();i++) {
            char c = value.charAt(i);
            expression.append(c=='*' ? ".*" : Pattern.quote(Character.toString(c)));
        }
        if (substring) expression.append(".*");
        return Pattern.compile(expression.toString());
    }

    private static final class Rule {
        final String host, path, pattern;
        final boolean thirdParty;
        final String[] includeDomains, excludeDomains;
        final Pattern wildcard;
        final boolean pathBoundary;

        Rule(String source,String options,boolean exception) {
            boolean third = false;
            ArrayList<String> include = new ArrayList<>(), exclude = new ArrayList<>();
            for (String option : options.split(",")) {
                String value = option.trim().toLowerCase(Locale.US);
                if ("third-party".equals(value) || "3p".equals(value)) third = true;
                else if (value.startsWith("domain=")) {
                    for (String domain : value.substring(7).split("\\|")) {
                        if (domain.length() == 0) continue;
                        if (domain.charAt(0) == '~') exclude.add(domain.substring(1));
                        else include.add(domain);
                    }
                }
            }
            thirdParty = third;
            includeDomains = include.toArray(new String[include.size()]);
            excludeDomains = exclude.toArray(new String[exclude.size()]);

            String ruleHost = null, rulePath = "";
            boolean boundary = false;
            if (source.startsWith("||")) {
                String tail = source.substring(2);
                int end = delimiter(tail);
                String possibleHost = tail.substring(0,end);
                if (validHostPattern(possibleHost)) {
                    ruleHost = possibleHost;
                    rulePath = tail.substring(end);
                    if (rulePath.startsWith("^")) rulePath = rulePath.substring(1);
                    boundary = rulePath.endsWith("^");
                    if (boundary) rulePath = rulePath.substring(0,rulePath.length()-1);
                }
            }
            host = ruleHost;
            path = rulePath;
            pathBoundary = boundary;
            pattern = source;
            String check = host == null ? source : path;
            wildcard = check.indexOf('*') >= 0 ? wildcard(check,host==null) : null;
        }

        boolean matches(String url,String pathAndQuery,String page,boolean isThirdParty) {
            if (thirdParty && !isThirdParty) return false;
            if (!matchesPage(page)) return false;
            if (host != null) {
                if (path.length() == 0) return true;
                if (wildcard == null) {
                    if (!pathAndQuery.startsWith(path)) return false;
                    return !pathBoundary || boundaryAt(pathAndQuery,path.length());
                }
                java.util.regex.Matcher match = wildcard.matcher(pathAndQuery);
                if (!match.find()) return false;
                return !pathBoundary || boundaryAt(pathAndQuery,match.end());
            }
            return pattern.length() == 0 || contains(url,pattern,wildcard);
        }

        private boolean matchesPage(String page) {
            boolean hasInclude = includeDomains.length > 0, included = false;
            for (String domain : includeDomains) if (domainMatches(page,domain)) { included=true; break; }
            if (hasInclude && !included) return false;
            for (String domain : excludeDomains) if (domainMatches(page,domain)) return false;
            return true;
        }
        private static boolean contains(String text,String value,Pattern wildcard) {
            return wildcard == null ? text.contains(value) : wildcard.matcher(text).find();
        }
        private static boolean boundaryAt(String text,int index) {
            if (index>=text.length()) return true;
            char c=text.charAt(index);
            return !(c>='a'&&c<='z') && !(c>='0'&&c<='9') && c!='_' && c!='-' && c!='.' && c!='%';
        }
        private static int delimiter(String value) {
            for (int i=0;i<value.length();i++) if ("/^*?|".indexOf(value.charAt(i))>=0) return i;
            return value.length();
        }
        private static boolean validHostPattern(String value) {
            if (value.length()==0 || value.startsWith("-") || value.endsWith("-") || value.contains("..")) return false;
            for (int i=0;i<value.length();i++) {
                char c=value.charAt(i);
                if (!(c>='a'&&c<='z') && !(c>='0'&&c<='9') && c!='.' && c!='-') return false;
            }
            return true;
        }
    }

    private static final class Index {
        static final Index EMPTY = new Index(Collections.<String,List<Rule>>emptyMap(),
                Collections.<String,List<Rule>>emptyMap(),Collections.<Rule>emptyList(),
                Collections.<Rule>emptyList(),Collections.<String,List<String>>emptyMap(),false);
        final Map<String,List<Rule>> blockHosts,allowHosts;
        final List<Rule> blockUrls,allowUrls;
        final Map<String,List<String>> cosmetics;
        final boolean loaded;
        Index(Map<String,List<Rule>> blockHosts,Map<String,List<Rule>> allowHosts,
              List<Rule> blockUrls,List<Rule> allowUrls,Map<String,List<String>> cosmetics,boolean loaded) {
            this.blockHosts=blockHosts;this.allowHosts=allowHosts;
            this.blockUrls=blockUrls;this.allowUrls=allowUrls;this.cosmetics=cosmetics;
            this.loaded=loaded;
        }
    }
}
