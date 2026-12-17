package cn.wxllq.tv;

import android.os.Build;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceError;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.window.OnBackInvokedDispatcher;

/** Keep classes that refer to modern APIs out of the verifier on old Dalvik builds. */
final class Platform {
    static final class Back {
        static void install(Browser app) {
            app.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT,app::back);
        }
    }
    static final class Files {
        static void restrict(WebSettings settings) {
            settings.setAllowFileAccessFromFileURLs(false);
            settings.setAllowUniversalAccessFromFileURLs(false);
        }
    }
    static final class Mixed {
        static void restrict(WebSettings settings) {
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        }
    }
    /** Keep the API 19 JavaScript bridge off the API 14 verifier path. */
    static final class Script {
        static void inject(WebView view,String source) { view.evaluateJavascript(source,null); }
    }
    static class Links extends Page.Client {
        Links(Page page) { super(page); }
        @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            return !Address.web(request.getUrl().toString());
        }
        @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest request) {
            if (request.isForMainFrame()) return null;
            return super.shouldInterceptRequest(view,request.getUrl().toString());
        }
        @Override public void onReceivedError(WebView view,WebResourceRequest request,WebResourceError error) {
            if (request.isForMainFrame() && error!=null)
                p.networkError(view,error.getErrorCode(),String.valueOf(error.getDescription()),request.getUrl().toString());
        }
    }
    static final class Recover extends Links {
        Recover(Page page) { super(page); }
        @Override public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
            if (p.web == view) {
                p.a.showHome();
                p.a.note("网页进程已结束，请重新打开");
            }
            return true;
        }
    }
}
