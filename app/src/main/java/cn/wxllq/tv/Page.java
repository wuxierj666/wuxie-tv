package cn.wxllq.tv;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.http.SslError;
import android.os.Build;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.SslErrorHandler;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.ByteArrayInputStream;
import static cn.wxllq.tv.Skin.*;

/** One WebView at a time. No web process is needed to draw the start page. */
final class Page {
    final Browser a;
    final Skin u;
    volatile WebView web;
    private FrameLayout stage, failure;
    private LinearLayout layout, bar;
    private View progress, pointer, video;
    private TextView location;
    private Glyph star, next, refresh, expand;
    private WebChromeClient.CustomViewCallback videoCallback;
    private volatile String requested;
    private String failed;
    private boolean wide, synthetic, moving;
    private float x, y;
    private final Runnable hidePointer = () -> { if (pointer!=null) pointer.setVisibility(View.INVISIBLE); };
    Page(Browser a) { this.a = a; u = a.ui; }

    boolean navigate(String url) {
        if (web == null) {
            try { create(); }
            catch (RuntimeException | LinkageError e) {
                android.util.Log.w("WuXie", "WebView unavailable", e);
                destroy(); return false;
            }
        }
        exitVideo();
        showBar(true); failed = null; clearError();
        requested = url; location.setText(url);
        focusWeb();
        web.loadUrl(url);
        return true;
    }
    String url() {
        if (failed != null) return failed;
        String current = web == null ? null : web.getUrl();
        return Address.web(current) ? current : requested;
    }
    private void create() {
        web = new WebView(a);
        WebSettings s = web.getSettings();
        s.setAllowFileAccess(false); s.setAllowContentAccess(false);
        if (Build.VERSION.SDK_INT >= 16) Platform.Files.restrict(s);
        if (Build.VERSION.SDK_INT >= 21) Platform.Mixed.restrict(s);
        if (Build.VERSION.SDK_INT < 19) {
            web.removeJavascriptInterface("searchBoxJavaBridge_");
            web.removeJavascriptInterface("accessibility");
            web.removeJavascriptInterface("accessibilityTraversal");
            s.setSavePassword(false);
        }
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setSupportMultipleWindows(false);
        s.setGeolocationEnabled(false);
        s.setUseWideViewPort(true); s.setLoadWithOverviewMode(true);
        s.setTextZoom(a.prefs.getInt("zoom",100));
        s.setSupportZoom(true); s.setBuiltInZoomControls(true); s.setDisplayZoomControls(false);
        web.setFocusable(true); web.setFocusableInTouchMode(true);
        web.setWebViewClient(Build.VERSION.SDK_INT>=26 ? new Platform.Recover(this) :
                Build.VERSION.SDK_INT>=23 ? new Platform.Links(this) : new Client(this));
        web.setWebChromeClient(new Chrome());
        web.setDownloadListener((url,agent,disposition,mime,len) -> a.note("当前版本仅支持在线浏览"));
        layout = u.line(true);
        bar = u.line(false);
        bar.setPadding(u.d(19),0,u.d(19),0);
        bar.setBackgroundColor(0xff0a1c2e);
        addTool(HOME,"首页",a::showHome);
        addTool(LEFT,"后退",this::goBack);
        next = addTool(RIGHT,"前进",() -> { if(web.canGoForward()){ clearError(); web.goForward(); focusWeb(); } });
        refresh = addTool(REFRESH,"刷新",this::refresh);
        location = u.text("",16,0xfff3fbff);
        location.setGravity(Gravity.CENTER_VERTICAL|Gravity.LEFT);
        location.setPadding(u.d(15),0,u.d(12),0);
        location.setBackgroundDrawable(u.states(0xff1a354c,0xff124c57,18,0));
        u.action(location,"编辑网址",() -> a.panels.input(url(),false));
        u.add(bar,location,0,37,1,5);
        star = addTool(STAR,"收藏网页",this::favorite);
        expand = addTool(FULL,"全屏浏览",() -> { showBar(false); focusWeb(); a.note("按返回键退出全屏"); });
        addTool(MENU,"更多",a.panels::tools);
        u.add(layout,bar,MATCH,52,0,0);
        stage = new FrameLayout(a);
        stage.setBackgroundColor(0xff0a1c2e);
        stage.addView(web,MATCH,MATCH);
        progress = new View(a); progress.setBackgroundColor(MINT);
        u.at(stage,progress,1,3,Gravity.TOP|Gravity.LEFT,0,0);
        pointer = u.icon(POINTER,0xff7bffdf);
        u.at(stage,pointer,25,25,Gravity.LEFT|Gravity.TOP,0,0);
        pointer.setVisibility(View.INVISIBLE);
        u.add(layout,stage,MATCH,0,1,0);
        a.content.addView(layout,MATCH,MATCH);
        web.setOnTouchListener((v,event) -> { if (!synthetic) hidePointer.run(); return false; });
    }
    private Glyph addTool(int icon, String name, Runnable go) {
        Glyph g = u.tool(icon,name,go);
        u.add(bar,g,44,42,0,2);
        return g;
    }
    private void showBar(boolean visible) {
        wide = !visible;
        bar.setVisibility(visible ? View.VISIBLE : View.GONE);
    }
    private void sync(String url) {
        if (!Address.web(url)) return;
        requested = url;
        location.setText(url);
        location.setTextColor(url.startsWith("http://") ? 0xffffcb8e : LIGHT);
        star.filled = a.favorites.get(url)!=null;
        star.color = star.filled ? 0xffffdc84 : LIGHT;
        star.setContentDescription(star.filled ? "取消收藏" : "收藏网页");
        star.invalidate();
        next.setAlpha(web.canGoForward() ? 1f : .38f);
        next.setEnabled(web.canGoForward());
        next.setFocusable(web.canGoForward());
    }
    private void favorite() {
        String url = url();
        if (failed != null || !Address.web(url)) { a.note("当前网页不可收藏"); return; }
        Library.Entry saved = a.favorites.get(url);
        if (saved != null) { a.favorites.remove(saved); a.note("已取消收藏"); }
        else if (a.favorites.put(web.getTitle(),url,false)) a.note("已加入收藏");
        else a.note("收藏已满，请先删除一项");
        sync(url);
    }
    private void refresh() {
        if (failed != null) { String retry = failed; clearError(); web.loadUrl(retry); }
        else if (web.getProgress()<100) { web.stopLoading(); loading(100); }
        else web.reload();
        focusWeb();
    }
    private void loading(int pct) {
        if (web == null) return;
        refresh.id = pct < 100 ? CLOSE : REFRESH;
        refresh.setContentDescription(pct < 100 ? "停止" : "刷新"); refresh.invalidate();
        progress.setVisibility(pct < 100 && failed==null ? View.VISIBLE : View.GONE);
        ViewGroup.LayoutParams params = progress.getLayoutParams();
        params.width = Math.max(1, stage.getWidth()*pct/100); progress.setLayoutParams(params);
    }
    private void error(String url, String reason) {
        if (!Address.web(url)) return;
        a.runOnUiThread(() -> {
            if (web == null || stage == null || !Address.web(url)) return;
            clearError();
            failed = url; loading(100); sync(url); hidePointer.run();
            failure = new FrameLayout(a);
            failure.setBackgroundColor(0xff0b1d31);
            LinearLayout line = u.line(true);
            u.add(line,u.text("暂时无法打开网页",26,LIGHT),MATCH,55,0,0);
            u.add(line,u.text(reason,16,SOFT),MATCH,44,0,0);
            LinearLayout buttons = u.line(false);
            TextView retry = u.button("重新加载",17,this::refresh);
            u.add(buttons,retry,135,45,0,5);
            u.add(buttons,u.button("返回首页",17,a::showHome),135,45,0,5);
            u.add(line,buttons,MATCH,70,0,0);
            u.at(failure,line,740,WRAP,Gravity.CENTER,0,0);
            stage.addView(failure,MATCH,MATCH);
            web.setVisibility(View.INVISIBLE);
            if (!a.panels.open()) a.focus(retry);
        });
    }
    void networkError(WebView view,int code,String description,String url) {
        if (view!=web || !Address.web(url)) return;
        String current = view.getUrl();
        // Old WebView providers report failures for image, script and ad
        // subrequests through the same callback as the page itself.
        if (!url.equals(current) && !url.equals(requested)) return;
        String reason = code == WebViewClient.ERROR_FAILED_SSL_HANDSHAKE
                ? "安全连接失败，请检查系统时间和 WebView 版本。"
                : "请检查网络和网址。旧版 WebView 可能不支持此网站。";
        error(url,reason);
    }
    private void clearError() {
        failed = null;
        if (failure!=null) { stage.removeView(failure); failure=null; web.setVisibility(View.VISIBLE); }
    }
    void focusWeb() {
        if (web == null || failure != null || video != null) return;
        // Some system WebView providers decline focus until a document is ready.
        // The page frame can already receive pointer commands in that interval.
        if (!web.requestFocus() || !web.hasFocus()) {
            stage.setFocusableInTouchMode(true);
            stage.requestFocus();
        }
    }
    void menu() {
        if (video != null) {exitVideo(); return;}
        showBar(true);
        if (bar.hasFocus()) a.panels.tools(); else a.focus(location);
        hidePointer.run();
    }
    private void goBack() {
        if (web != null && web.canGoBack()) {
            clearError(); web.goBack(); focusWeb();
        } else a.showHome();
    }
    void back() {
        if (video != null) {exitVideo();return;}
        if (wide) {showBar(true);focusWeb();return;}
        if (bar.hasFocus() && failure==null) {focusWeb();return;}
        goBack();
    }
    private void exitVideo() {
        if (video == null) return;
        View old = video; video=null;
        WebChromeClient.CustomViewCallback cb = videoCallback; videoCallback=null;
        a.content.removeView(old);
        a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        layout.setVisibility(View.VISIBLE);
        if (cb!=null) cb.onCustomViewHidden();
        a.immersive(); focusWeb();
    }
    void destroy() {
        if (web == null) return;
        exitVideo();
        WebView old = web; web = null;
        a.root.removeCallbacks(hidePointer);
        if (layout != null) a.content.removeView(layout);
        if (old.getParent()!=null) ((ViewGroup)old.getParent()).removeView(old);
        old.destroy();
        pointer=null; progress=null; location=null; stage=null; failure=null; layout=null; bar=null;
        star=null; next=null; expand=null; refresh=null; failed=null; requested=null; moving=false; wide=false;
        x=y=0;
    }
    private void center() {
        if (x == 0 && y == 0) { x = stage.getWidth()/2f; y = stage.getHeight()/2f; }
    }
    private void drawPointer() {
        pointer.setTranslationX(x-u.d(12.5f)); pointer.setTranslationY(y-u.d(12.5f));
        pointer.setVisibility(View.VISIBLE);
        a.root.removeCallbacks(hidePointer); a.root.postDelayed(hidePointer,3600);
    }
    private void move(int key, int repeats) {
        center();
        int dx = key==KeyEvent.KEYCODE_DPAD_LEFT?-1:key==KeyEvent.KEYCODE_DPAD_RIGHT?1:0;
        int dy = key==KeyEvent.KEYCODE_DPAD_UP?-1:key==KeyEvent.KEYCODE_DPAD_DOWN?1:0;
        int step = Math.max(2,u.d(repeats>10 ? 24 : repeats>3 ? 15 : 7));
        int inset = Math.max(1,u.d(4));
        int maxX = stage.getWidth()-inset, maxY = stage.getHeight()-inset;
        if (dy<0 && y<=inset && web.getScrollY()<=0) {
            if (repeats==0) menu();
            return;
        }
        x+=dx*step; y+=dy*step;
        if (y > maxY || y < inset || x > maxX || x < inset) {
            web.scrollBy(dx*step*2,dy*step*2);
        }
        x=Math.max(inset,Math.min(maxX,x)); y=Math.max(inset,Math.min(maxY,y));
        drawPointer();
    }
    private void click() {
        center(); drawPointer();
        long now=SystemClock.uptimeMillis();
        MotionEvent start=MotionEvent.obtain(now,now,MotionEvent.ACTION_DOWN,x,y,0);
        MotionEvent end=MotionEvent.obtain(now,now+32,MotionEvent.ACTION_UP,x,y,0);
        synthetic=true;
        try {
            web.dispatchTouchEvent(start);
            if(web!=null)web.dispatchTouchEvent(end);
        } finally { synthetic=false; start.recycle();end.recycle(); }
    }
    boolean controlsFocused() { return bar!=null && (bar.hasFocus() || (failure!=null && failure.hasFocus())); }
    boolean key(KeyEvent e) {
        if (web==null || video!=null) return false;
        int key=e.getKeyCode(); boolean down=e.getAction()==KeyEvent.ACTION_DOWN;
        if (bar.hasFocus()) {
            if (key==KeyEvent.KEYCODE_DPAD_DOWN && failure==null) {
                if (down) { focusWeb(); center(); drawPointer(); }
                return true;
            }
            return false;
        }
        if (failure!=null) return false;
        if (key==KeyEvent.KEYCODE_PAGE_DOWN || key==KeyEvent.KEYCODE_CHANNEL_DOWN) {
            if (down) web.pageDown(false); return true;
        }
        if (key==KeyEvent.KEYCODE_PAGE_UP || key==KeyEvent.KEYCODE_CHANNEL_UP) {
            if (down) web.pageUp(false); return true;
        }
        if (key>=KeyEvent.KEYCODE_DPAD_UP && key<=KeyEvent.KEYCODE_DPAD_RIGHT) {
            if(down)move(key,e.getRepeatCount()); return true;
        }
        if(key==KeyEvent.KEYCODE_DPAD_CENTER || key==KeyEvent.KEYCODE_BUTTON_A || key==KeyEvent.KEYCODE_ENTER) {
            if (key==KeyEvent.KEYCODE_ENTER && web.onCheckIsTextEditor()) return false;
            if (down && e.getRepeatCount()==0) click();
            return true;
        }
        return false;
    }

    static class Client extends WebViewClient {
        final Page p;
        Client(Page p){this.p=p;}
        @Override public boolean shouldOverrideUrlLoading(WebView view,String url) { return !Address.web(url); }
        @Override public WebResourceResponse shouldInterceptRequest(WebView view,String url) {
            // WebView calls this on a worker thread. Never call getUrl() or
            // any other WebView method here; use the volatile page URL cache.
            if (view!=p.web || url==null) return null;
            String main = p.requested;
            if (main==null || url.equals(main) || !p.a.prefs.getBoolean("ad_block",true) ||
                    !AdBlocker.blocks(url,main)) return null;
            return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));
        }
        @Override public void onPageStarted(WebView v,String url,Bitmap favicon) {
            if(v!=p.web || !Address.web(url))return;
            p.clearError();p.sync(url);p.loading(3);
        }
        @Override public void doUpdateVisitedHistory(WebView v,String url,boolean reload) {
            if(v==p.web && p.failed==null) p.sync(url);
        }
        @Override public void onPageFinished(WebView v,String url) {
            if(v!=p.web || p.failed!=null || !Address.web(url) || !url.equals(v.getUrl()))return;
            p.loading(100);p.sync(url);
            if (p.a.prefs.getBoolean("ad_block",true)) AdBlocker.inject(v,url);
            if(p.a.prefs.getBoolean("history",true))p.a.history.put(v.getTitle(),url,true);
        }
        @Override public void onReceivedError(WebView v,int code,String description,String url) {
            p.networkError(v,code,description,url);
        }
        @Override public void onReceivedSslError(WebView v,SslErrorHandler handler,SslError error) {
            handler.cancel();
            if(v==p.web && error!=null && p.requested!=null && p.requested.equals(error.getUrl()))p.error(error.getUrl(),"无法验证网站证书，已停止访问。请检查系统时间。");
        }
    }
    private final class Chrome extends WebChromeClient {
        @Override public void onProgressChanged(WebView view,int pct) { if(view==web)loading(pct); }
        @Override public void onShowCustomView(View view,CustomViewCallback cb) {
            if(video!=null || web==null){cb.onCustomViewHidden();return;}
            video=view;videoCallback=cb;layout.setVisibility(View.GONE);
            a.content.addView(view,MATCH,MATCH);
            a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            a.immersive(); view.requestFocus();
        }
        @Override public void onShowCustomView(View view,int orientation,CustomViewCallback cb) { onShowCustomView(view,cb); }
        @Override public void onHideCustomView() { exitVideo(); }
    }
}
