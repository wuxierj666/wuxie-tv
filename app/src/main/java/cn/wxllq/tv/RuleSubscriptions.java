package cn.wxllq.tv;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.IDN;
import java.net.URI;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Persists user rule lists and refreshes them away from the UI thread. */
final class RuleSubscriptions {
    private static final String KEY = "rule_subscriptions";
    private static final int MAX_SUBSCRIPTIONS = 12;
    private static final int MAX_BYTES = 4 * 1024 * 1024;
    private static final int[] PERIODS = {1,3,7,15};
    private static final Object LOCK = new Object();
    private static final HashSet<String> RUNNING = new HashSet<>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r,"wxllq-rule-subscriptions");
        thread.setDaemon(true);
        return thread;
    });

    interface Listener {
        void onStarted(String id);
        void onFinished(String id, boolean success, String message);
    }

    static final class Entry {
        final String id, url, title, error;
        final boolean enabled;
        final int days;
        final long updatedAt;

        Entry(String url,String title,boolean enabled,int days,long updatedAt,String error) {
            this.url=url;this.id=idFor(url);this.title=title;this.enabled=enabled;
            this.days=validPeriod(days);this.updatedAt=updatedAt;this.error=error==null?"":error;
        }
        Entry enabled(boolean value) { return new Entry(url,title,value,days,updatedAt,error); }
        Entry period(int value) { return new Entry(url,title,enabled,value,updatedAt,error); }
        Entry updated(long time) { return new Entry(url,title,enabled,days,time,""); }
        Entry failed(String message) { return new Entry(url,title,enabled,days,updatedAt,message); }
    }

    private RuleSubscriptions() {}

    static List<Entry> list(Context context) {
        String raw = context.getSharedPreferences("breeze",Context.MODE_PRIVATE).getString(KEY,"[]");
        ArrayList<Entry> result = new ArrayList<>();
        try {
            JSONArray values = new JSONArray(raw);
            HashSet<String> seen = new HashSet<>();
            for (int i=0;i<values.length() && result.size()<MAX_SUBSCRIPTIONS;i++) {
                JSONObject value=values.optJSONObject(i);
                if (value==null) continue;
                String url;
                try { url=canonicalUrl(value.optString("url","")); }
                catch (IllegalArgumentException invalid) { continue; }
                String id=idFor(url);
                if (!seen.add(id)) continue;
                String title=value.optString("title",titleFor(url));
                result.add(new Entry(url,title,value.optBoolean("enabled",true),
                        value.optInt("days",7),value.optLong("updatedAt",0),
                        value.optString("error","")));
            }
        } catch (JSONException invalid) {
            android.util.Log.w("WuXie","Could not read saved rule subscriptions",invalid);
        }
        return result;
    }

    static boolean save(Context context,List<Entry> entries) {
        if (entries.size()>MAX_SUBSCRIPTIONS) return false;
        JSONArray values=new JSONArray();
        HashSet<String> seen=new HashSet<>();
        try {
            for (Entry entry:entries) {
                if (!seen.add(entry.id)) return false;
                JSONObject value=new JSONObject();
                value.put("url",entry.url);value.put("title",entry.title);
                value.put("enabled",entry.enabled);value.put("days",entry.days);
                value.put("updatedAt",entry.updatedAt);value.put("error",entry.error);
                values.put(value);
            }
        } catch (JSONException invalid) { return false; }
        return context.getSharedPreferences("breeze",Context.MODE_PRIVATE)
                .edit().putString(KEY,values.toString()).commit();
    }

    static Entry create(String url,int days) {
        String canonical=canonicalUrl(url);
        return new Entry(canonical,titleFor(canonical),true,days,0,"");
    }

    static File cacheFile(Context context,Entry entry) {
        return new File(new File(context.getFilesDir(),"rule-subscriptions"),entry.id+".txt");
    }

    static void deleteCache(Context context,Entry entry) {
        File cache=cacheFile(context,entry);
        if (cache.exists() && !cache.delete()) android.util.Log.w("WuXie","Could not remove a rule cache");
        File backup=new File(cache.getParentFile(),entry.id+".old");
        if (backup.exists()) backup.delete();
    }

    static boolean isUpdating(String id) {
        synchronized (RUNNING) { return RUNNING.contains(id); }
    }

    static int maxSubscriptions() { return MAX_SUBSCRIPTIONS; }
    static int nextPeriod(int value) {
        for (int i=0;i<PERIODS.length;i++) if (PERIODS[i]==value) return PERIODS[(i+1)%PERIODS.length];
        return PERIODS[0];
    }
    static String periodText(int value) {
        switch(validPeriod(value)) {
            case 1:return "每天";
            case 3:return "每 3 天";
            case 15:return "每 15 天";
            default:return "每周";
        }
    }

    static String canonicalUrl(String value) {
        try {
            URI source=new URI(value==null?"":value.trim());
            String scheme=source.getScheme();
            if (scheme==null) throw new IllegalArgumentException();
            scheme=scheme.toLowerCase(Locale.US);
            if (!("http".equals(scheme)||"https".equals(scheme)) || source.getRawUserInfo()!=null)
                throw new IllegalArgumentException();
            String host=source.getHost();
            if (host==null) {
                String authority=source.getRawAuthority();
                if (authority==null || authority.length()==0 || authority.indexOf('@')>=0)
                    throw new IllegalArgumentException();
                int colon=authority.lastIndexOf(':');
                if (colon>0 && authority.substring(colon+1).matches("[0-9]{1,5}")) authority=authority.substring(0,colon);
                host=authority;
            }
            host=IDN.toASCII(host).toLowerCase(Locale.US);
            int port=source.getPort();
            if (("http".equals(scheme)&&port==80) || ("https".equals(scheme)&&port==443)) port=-1;
            URI clean=new URI(scheme,null,host,port,source.getPath(),source.getQuery(),null).normalize();
            if (clean.getHost()==null || clean.getHost().length()==0) throw new IllegalArgumentException();
            return clean.toASCIIString();
        } catch (Exception invalid) {
            throw new IllegalArgumentException("请输入有效的 HTTP 或 HTTPS 订阅地址");
        }
    }

    static void rebuild(Context context,Runnable done) {
        Context app=context.getApplicationContext();
        WORKER.execute(() -> {
            ViaRules.reload(app);
            if (done!=null) MAIN.post(done);
        });
    }

    static void updateDue(Context context) {
        long now=System.currentTimeMillis();
        for (Entry entry:list(context)) {
            if (entry.updatedAt==0 || now-entry.updatedAt >= entry.days*24L*60L*60L*1000L) update(context,entry.id,null);
        }
    }

    static void update(Context context,String id,Listener listener) {
        Context app=context.getApplicationContext();
        Entry target=find(list(app),id);
        if (target==null) {
            if (listener!=null) MAIN.post(() -> listener.onFinished(id,false,"订阅已不存在"));
            return;
        }
        synchronized (RUNNING) {
            if (!RUNNING.add(id)) {
                if (listener!=null) MAIN.post(() -> listener.onFinished(id,false,"正在更新"));
                return;
            }
        }
        if (listener!=null) MAIN.post(() -> listener.onStarted(id));
        WORKER.execute(() -> {
            boolean success=false;
            String message="更新失败，请检查链接和网络";
            try {
                Entry current=find(list(app),id);
                if (current==null || !current.url.equals(target.url)) throw new IOException("订阅已删除");
                String rules=download(current.url);
                String first=rules.trim();
                if (first.length()==0 || first.startsWith("<!") || first.regionMatches(true,0,"<html",0,5))
                    throw new IOException("服务器没有返回规则文本");
                writeCache(app,current,rules);
                ArrayList<Entry> entries=new ArrayList<>(list(app));
                boolean replaced=false;
                for (int i=0;i<entries.size();i++) if (entries.get(i).id.equals(id)) {
                    entries.set(i,current.updated(System.currentTimeMillis()));replaced=true;break;
                }
                if (!replaced || !save(app,entries)) {
                    deleteCache(app,current);
                    throw new IOException("订阅已删除");
                }
                ViaRules.reload(app);
                success=true;message="规则订阅更新完成";
            } catch (Exception error) {
                android.util.Log.w("WuXie","Rule subscription update failed",error);
                Entry latest=find(list(app),id);
                if (latest!=null) {
                    ArrayList<Entry> entries=new ArrayList<>(list(app));
                    for (int i=0;i<entries.size();i++) if (entries.get(i).id.equals(id)) {
                        entries.set(i,latest.failed("更新失败"));break;
                    }
                    save(app,entries);
                }
            } finally {
                synchronized (RUNNING) { RUNNING.remove(id); }
            }
            final boolean result=success;
            final String status=message;
            if (listener!=null) MAIN.post(() -> listener.onFinished(id,result,status));
        });
    }

    static void updateAll(Context context,Listener listener) {
        for (Entry entry:list(context)) update(context,entry.id,listener);
    }

    private static Entry find(List<Entry> entries,String id) {
        for (Entry entry:entries) if (entry.id.equals(id)) return entry;
        return null;
    }

    private static String download(String address) throws IOException {
        URL next=new URL(canonicalUrl(address));
        for (int redirect=0;redirect<=5;redirect++) {
            HttpURLConnection connection=(HttpURLConnection)next.openConnection();
            connection.setConnectTimeout(12000);connection.setReadTimeout(18000);
            connection.setInstanceFollowRedirects(false);connection.setUseCaches(false);
            connection.setRequestProperty("User-Agent","WuXie-TV/1.0.7");
            connection.setRequestProperty("Accept","text/plain, application/octet-stream, */*;q=0.1");
            try {
                int code=connection.getResponseCode();
                if (code>=300 && code<400) {
                    String location=connection.getHeaderField("Location");
                    if (location==null || redirect==5) throw new IOException("重定向无效或次数过多");
                    try { next=new URL(next,location);next=new URL(canonicalUrl(next.toString())); }
                    catch (Exception invalid) { throw new IOException("订阅重定向地址无效"); }
                    continue;
                }
                if (code<200 || code>=300) throw new IOException("HTTP "+code);
                long length=connection.getContentLength();
                if (length>MAX_BYTES) throw new IOException("订阅文件超过 4 MB");
                InputStream input=connection.getInputStream();
                ByteArrayOutputStream output=new ByteArrayOutputStream(length>0?(int)length:8192);
                byte[] buffer=new byte[8192];int count,total=0;
                while ((count=input.read(buffer))!=-1) {
                    total+=count;
                    if (total>MAX_BYTES) throw new IOException("订阅文件超过 4 MB");
                    output.write(buffer,0,count);
                }
                input.close();
                String text=new String(output.toByteArray(),"UTF-8");
                if (text.length()>0 && text.charAt(0)=='\ufeff') text=text.substring(1);
                String type=connection.getContentType();
                if (type!=null && type.toLowerCase(Locale.US).startsWith("text/html"))
                    throw new IOException("服务器返回了网页而不是规则文件");
                return text;
            } finally { connection.disconnect(); }
        }
        throw new IOException("重定向无效");
    }

    private static void writeCache(Context context,Entry entry,String text) throws IOException {
        File directory=new File(context.getFilesDir(),"rule-subscriptions");
        if (!directory.exists() && !directory.mkdirs()) throw new IOException("无法创建规则缓存目录");
        File target=cacheFile(context,entry);
        File temp=new File(directory,entry.id+".tmp");
        File backup=new File(directory,entry.id+".old");
        byte[] bytes=text.getBytes("UTF-8");
        if (bytes.length>MAX_BYTES) throw new IOException("订阅文件超过 4 MB");
        FileOutputStream output=new FileOutputStream(temp);
        try { output.write(bytes);output.getFD().sync(); }
        finally { output.close(); }
        if (backup.exists()) backup.delete();
        boolean hadTarget=target.exists();
        if (hadTarget && !target.renameTo(backup)) { temp.delete();throw new IOException("无法替换规则缓存"); }
        if (!temp.renameTo(target)) {
            if (hadTarget) backup.renameTo(target);
            temp.delete();throw new IOException("无法保存规则缓存");
        }
        if (backup.exists()) backup.delete();
    }

    private static int validPeriod(int days) {
        for (int period:PERIODS) if (period==days) return days;
        return 7;
    }

    static String titleFor(String value) {
        try {
            URI uri=new URI(value);
            String host=uri.getHost();
            return host==null?value:host;
        } catch (Exception ignored) { return value; }
    }

    private static String idFor(String value) {
        try {
            byte[] hash=MessageDigest.getInstance("SHA-256").digest(value.getBytes("UTF-8"));
            StringBuilder id=new StringBuilder(24);
            for (int i=0;i<12;i++) id.append(String.format(Locale.US,"%02x",hash[i]&255));
            return id.toString();
        } catch (Exception impossible) { return Integer.toHexString(value.hashCode()); }
    }
}
