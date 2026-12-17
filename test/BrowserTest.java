package cn.wxllq.tv;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Build;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import java.io.FileOutputStream;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.android.controller.ActivityController;
import static org.robolectric.Shadows.shadowOf;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={25,37}, qualifiers="zh-rCN-w960dp-h540dp-land-xhdpi")
public class BrowserTest {
    private Browser a;
    private void settle() {
        shadowOf(Looper.getMainLooper()).idleFor(140,TimeUnit.MILLISECONDS);
        int w=1920,h=1080;
        a.root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        a.root.layout(0,0,w,h);
    }
    private View find(View root, String label) {
        if (label.contentEquals(root.getContentDescription()==null ? "" : root.getContentDescription())) return root;
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup)root;
            for (int i=0; i<g.getChildCount(); i++) {
                View found=find(g.getChildAt(i),label);
                if (found!=null) return found;
            }
        }
        return null;
    }
    private View by(String label) {
        View target=find(a.root,label);
        assertNotNull("Missing control: "+label,target);return target;
    }
    private void report(View v) {
        System.out.println(v+" shown="+v.isShown()+" rootWindow="+v.hasWindowFocus()+" focused="+v.hasFocus()+" focusable="+v.isFocusable()+" requestInTouch="+v.isFocusableInTouchMode());
        if (v instanceof ViewGroup) {
            ViewGroup group=(ViewGroup)v;
            for (int i=0; i<group.getChildCount(); i++) report(group.getChildAt(i));
        }
    }
    private void key(int k) {
        a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,k));
        a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,k));
        settle();
    }
    private void capture(String name) throws Exception {
        if (Build.VERSION.SDK_INT!=37) return;
        Bitmap bmp=Bitmap.createBitmap(1920,1080,Bitmap.Config.ARGB_8888);
        a.root.draw(new Canvas(bmp));
        try (FileOutputStream out=new FileOutputStream("build/"+name+".png")) {
            assertTrue(bmp.compress(Bitmap.CompressFormat.PNG,100,out));
        }
        assertNotEquals(bmp.getPixel(400,50),bmp.getPixel(400,980));
        bmp.recycle();
    }
    @Test @Config(sdk=25, qualifiers="zh-rCN-w854dp-h480dp-land-mdpi")
    public void smallScreenAndBasicRemote() {
        ActivityController<Browser> c=Robolectric.buildActivity(Browser.class).setup().windowFocusChanged(true);
        a=c.get();
        shadowOf(Looper.getMainLooper()).idleFor(200,TimeUnit.MILLISECONDS);
        assertEquals(854,a.getResources().getDisplayMetrics().widthPixels);
        assertTrue(a.search.getWidth()<854 && a.search.getWidth()>430);
        by("键盘").performClick();
        shadowOf(Looper.getMainLooper()).idleFor(200,TimeUnit.MILLISECONDS);
        int[] position = new int[2];
        by("前往").getLocationOnScreen(position);
        assertTrue(position[0]>0 && position[0]+by("前往").getWidth()<=854);
        assertTrue(position[1]>0 && position[1]+by("前往").getHeight()<=480);
        a.panels.close();a.open("https://example.com");
        shadowOf(Looper.getMainLooper()).idleFor(200,TimeUnit.MILLISECONDS);
        for(int i=0; i<90 && !a.page.controlsFocused(); i++) {
            a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_UP));
            a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_DPAD_UP));
        }
        assertTrue("Up reaches browser controls without MENU",by("编辑网址").hasFocus());
        a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_DOWN));
        a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_DPAD_DOWN));
        ViewGroup stage=(ViewGroup)a.page.web.getParent();
        assertTrue("Page must receive focus",stage.hasFocus());
        assertFalse(a.page.controlsFocused());
        View pointer=stage.getChildAt(stage.getChildCount()-1);
        float oldX=pointer.getTranslationX();
        a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_RIGHT));
        a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_DPAD_RIGHT));
        assertTrue("Pointer must move after leaving the toolbar",pointer.getTranslationX()>oldX);
        c.pause().stop().destroy();
    }
    @Test public void homeAndRemote() throws Exception {
        ActivityController<Browser> c=Robolectric.buildActivity(Browser.class).setup().windowFocusChanged(true);
        a=c.get();settle();
        System.out.println("API "+Build.VERSION.SDK_INT+" scale "+a.ui.scale+" controls "+a.search.getWidth()+" x "+a.search.getHeight());
        assertNotNull(a.home); assertNull(a.page.web); assertTrue(a.search.hasFocus());
        assertTrue(a.search.getWidth()>=930); assertTrue(a.clock.length()>=4);
        capture("Home");
        key(KeyEvent.KEYCODE_DPAD_CENTER);
        assertTrue("Input panel must open. Current focus: "+a.root.findFocus(),a.panels.open());
        if (a.root.findFocus()==null) report(a.root.getChildAt(1));
        assertTrue("Editor needs focus. Current focus: "+a.root.findFocus(),a.root.findFocus() instanceof EditText);
        key(KeyEvent.KEYCODE_BACK); assertFalse(a.panels.open());assertTrue(a.search.hasFocus());
        key(KeyEvent.KEYCODE_DPAD_DOWN); assertFalse("Focus must move to shortcuts",a.search.hasFocus());
        by("键盘").performClick(); settle(); assertTrue(by("q").hasFocus());
        key(KeyEvent.KEYCODE_DPAD_RIGHT);assertTrue(by("w").hasFocus());
        key(KeyEvent.KEYCODE_DPAD_CENTER); by("退格").performClick();
        for(String s:new String[]{"e","x","a","m","p","l","e",".com"}) by(s).performClick();
        capture("Keyboard");
        by("前往").performClick();settle();
        assertNotNull(a.page.web);assertNull(a.home);
        assertEquals("https://example.com",shadowOf(a.page.web).getLastLoadedUrl());
        key(KeyEvent.KEYCODE_DPAD_RIGHT);
        key(KeyEvent.KEYCODE_MENU);assertTrue(by("编辑网址").hasFocus());
        by("收藏网页").performClick();assertEquals(1,a.favorites.list.size());
        assertEquals(1,new Library(a.prefs,"stars",100).list.size());
        by("全屏浏览").performClick();settle();assertFalse(by("首页").isShown());
        key(KeyEvent.KEYCODE_BACK);assertTrue(by("首页").isShown());
        by("首页").performClick();settle();assertNotNull(a.home);assertNull(a.page.web);
        by("收藏").performClick();settle();by("删除收藏").performClick();assertTrue(a.favorites.list.isEmpty());
        key(KeyEvent.KEYCODE_BACK); key(KeyEvent.KEYCODE_MENU); assertTrue(a.panels.open());
        key(KeyEvent.KEYCODE_BACK); key(KeyEvent.KEYCODE_BACK); assertFalse(a.isFinishing());
        key(KeyEvent.KEYCODE_BACK);assertTrue(a.isFinishing());
        c.pause().stop().destroy();
    }
}
