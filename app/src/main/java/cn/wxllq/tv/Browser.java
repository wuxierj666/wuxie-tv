package cn.wxllq.tv;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import static cn.wxllq.tv.Skin.*;

public final class Browser extends Activity {
    FrameLayout root, content, home;
    SharedPreferences prefs;
    Library favorites, history;
    Skin ui;
    Panels panels;
    Page page;
    View search;
    TextView clock, date, hint;
    private Bitmap background;
    private long lastBack;
    private boolean active;
    private Toast lastToast;
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (!active || home == null) return;
            Date now = new Date();
            clock.setText(new SimpleDateFormat("HH:mm", Locale.US).format(now));
            date.setText(new SimpleDateFormat("M月d日    EEEE", Locale.CHINA).format(now));
            root.postDelayed(this, 60100 - System.currentTimeMillis() % 60000);
        }
    };
    private final Runnable resetHint = () -> { if (hint != null) hint.setText("方向键选择     ·     确定键打开"); };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("breeze", MODE_PRIVATE);
        AdBlocker.initialize(this);
        RuleSubscriptions.updateDue(this);
        favorites = new Library(prefs, "stars", 100);
        history = new Library(prefs, "recent", 80);
        ui = new Skin(this);
        root = new FrameLayout(this);
        root.setBackgroundColor(0xff09182b);
        content = new FrameLayout(this);
        root.addView(content, MATCH, MATCH);
        setContentView(root);
        metrics();
        panels = new Panels(this);
        page = new Page(this);
        if (Build.VERSION.SDK_INT >= 33) Platform.Back.install(this);
        String url = state == null ? external(getIntent()) : state.getString("page");
        if (Address.web(url)) open(url); else showHome();
    }

    private void metrics() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        ui.scale = Math.min(dm.widthPixels / 960f, dm.heightPixels / 540f);
    }
    @Override public void onConfigurationChanged(Configuration next) {
        super.onConfigurationChanged(next);
        float previous = ui.scale;
        metrics();
        if (Math.abs(previous - ui.scale) > .02f && home != null && !panels.open()) showHome();
    }
    private String external(Intent i) {
        if (i == null || !Intent.ACTION_VIEW.equals(i.getAction())) return null;
        String url = i.getDataString();
        return Address.web(url) ? url : null;
    }
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        String url = external(intent);
        if (url != null) open(url);
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        if (home == null && page != null && Address.web(page.url())) out.putString("page", page.url());
        super.onSaveInstanceState(out);
    }
    void immersive() {
        if (Build.VERSION.SDK_INT >= 19) {
            getWindow().getDecorView().setSystemUiVisibility(0x1000 | 0x400 | 0x200 | 0x100 | 4 | 2);
        } else if (Build.VERSION.SDK_INT >= 16) getWindow().getDecorView().setSystemUiVisibility(4 | 1);
    }
    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && panels != null && !panels.open()) {
            immersive();
            if (home != null && !home.hasFocus()) focus(search);
        }
    }
    @Override protected void onResume() {
        super.onResume();
        active = true;
        if (page != null && page.web != null) page.web.onResume();
        if (root != null) { root.removeCallbacks(ticker); ticker.run(); }
        immersive();
    }
    @Override protected void onPause() {
        active = false;
        if (root != null) root.removeCallbacks(ticker);
        if (page != null && page.web != null) page.web.onPause();
        super.onPause();
    }
    @Override protected void onDestroy() {
        if (page != null) page.destroy();
        if (root != null) { root.removeCallbacks(ticker); root.removeCallbacks(resetHint); }
        if (lastToast != null) lastToast.cancel();
        background = null;
        super.onDestroy();
    }
    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (home == null && level >= 10) background = null;
    }
    void note(String message) {
        if (lastToast != null) lastToast.cancel();
        lastToast = Toast.makeText(this, message, Toast.LENGTH_SHORT); lastToast.show();
    }
    void hideKeyboard() {
        ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(root.getWindowToken(), 0);
    }
    void focus(View v) {
        if (v == null) return;
        if (v.isInTouchMode()) v.requestFocusFromTouch(); else v.requestFocus();
    }
    void showHome() {
        panels.close();
        page.destroy();
        hideKeyboard();
        content.removeAllViews();
        lastBack = 0;
        home = new FrameLayout(this);
        content.addView(home, MATCH, MATCH);
        ImageView scene = new ImageView(this);
        scene.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if (background == null) {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = (ui.d(960) <= 1000 || Build.VERSION.SDK_INT < 19) ? 2 : 1;
            if (Build.VERSION.SDK_INT < 19) opts.inPreferredConfig = Bitmap.Config.RGB_565;
            background = BitmapFactory.decodeResource(getResources(), R.drawable.dusk, opts);
        }
        scene.setImageBitmap(background);
        home.addView(scene,MATCH,MATCH);
        LinearLayout brand = ui.line(false);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.mark);
        ui.add(brand,logo,32,32,0,0);
        TextView name = ui.text(getString(R.string.app_name),16,LIGHT);
        name.setPadding(ui.d(8),0,0,0);
        ui.add(brand,name,WRAP,34,0,0);
        ui.at(home,brand,WRAP,36,Gravity.LEFT|Gravity.TOP,42,25);

        LinearLayout center = ui.line(true);
        clock = ui.text("",78,LIGHT);
        clock.setTypeface(Typeface.create(Build.VERSION.SDK_INT>=21 ? "sans-serif-thin" : "sans-serif-light", Typeface.NORMAL));
        clock.setShadowLayer(ui.d(10),0,ui.d(2),0x33244357);
        ui.add(center,clock,MATCH,88,0,0);
        date = ui.text("",16,0xffe4f5ff);
        ui.add(center,date,MATCH,28,0,0);
        ui.add(center,new View(this),1,29,0,0);
        LinearLayout searchBar = ui.line(false);
        search = searchBar;
        search.setFocusableInTouchMode(true);
        searchBar.setBackgroundDrawable(ui.states(0xeef4faff,0xffffffff,31,0x99ffffff));
        searchBar.setPadding(ui.d(20),0,ui.d(9),0);
        ui.add(searchBar,ui.icon(SEARCH,0xff244258),27,27,0,0);
        TextView placeholder = ui.text("搜索或输入网址",19,0xff496379);
        placeholder.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);
        placeholder.setPadding(ui.d(13),0,0,0);
        ui.add(searchBar,placeholder,0,MATCH,1,0);
        Glyph arrow = ui.icon(ARROW,0xffffffff);
        arrow.setBackgroundDrawable(ui.shape(0xff147b78,23,0,0));
        arrow.setPadding(0,0,0,0);
        ui.add(searchBar,arrow,39,39,0,0);
        ui.action(search, "搜索或输入网址", () -> panels.input("",false));
        ui.add(center, search, 556,59,0,0);
        ui.add(center,new View(this),1,19,0,0);
        LinearLayout actions = ui.line(false);
        shortcut(actions,STAR,"收藏",() -> panels.library(true));
        shortcut(actions,HISTORY,"历史",() -> panels.library(false));
        shortcut(actions,KEYS,"键盘",() -> panels.input("",true));
        shortcut(actions,GEAR,"设置",() -> panels.settings());
        ui.add(center,actions,MATCH,64,0,0);
        ui.add(center,new View(this),1,42,0,0);
        ui.at(home,center,610,WRAP,Gravity.CENTER,0,0);
        hint = ui.text("",14,0xffd3e7ef);
        hint.setShadowLayer(ui.d(3),0,ui.d(1),0xbb031728);
        ui.at(home,hint,MATCH,30,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL,0,25);
        resetHint.run();
        root.removeCallbacks(ticker);
        root.post(ticker);
        focus(search);
        immersive();
    }
    private void shortcut(LinearLayout row, int icon, String label, Runnable go) {
        LinearLayout pill = ui.line(false);
        pill.setBackgroundDrawable(ui.states(0xc3092039,0xf2164d5e,24,0x55d2eaff));
        ui.add(pill,ui.icon(icon,0xff8bf1de),22,22,0,0);
        TextView caption = ui.text(label,16,LIGHT);
        caption.setPadding(ui.d(8),0,0,0);
        ui.add(pill,caption,WRAP,36,0,0);
        ui.action(pill,label,go);
        ui.add(row,pill,114,45,0,7);
    }
    void open(String url) {
        if (!Address.web(url)) { note("请检查网址"); return; }
        panels.close();
        hideKeyboard();
        root.removeCallbacks(ticker); root.removeCallbacks(resetHint);
        if (home != null) {
            content.removeView(home);
            home = null; search = null; clock = null; date = null; hint = null;
            if (Build.VERSION.SDK_INT < 21) background = null;
        }
        if (!page.navigate(url)) {
            showHome();
            panels.message("无法启动网页内核", "请在系统中启用或更新 Android System WebView，再打开网页。");
        }
    }
    @Override public void onBackPressed() { back(); }
    void back() {
        if (panels.open()) { panels.close(); return; }
        if (home == null) { page.back(); return; }
        long now = SystemClock.uptimeMillis();
        if (lastBack != 0 && now-lastBack < 2000) { finish(); return; }
        lastBack = now;
        hint.setText("再按一次返回键退出");
        root.removeCallbacks(resetHint); root.postDelayed(resetHint,2000);
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE || k == KeyEvent.KEYCODE_BUTTON_B) {
            if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) back();
            return true;
        }
        View selected = root == null ? null : root.findFocus();
        boolean panelOpen = panels != null && panels.open();
        boolean nativeUi = panelOpen || home != null || (page != null && page.controlsFocused());
        if (nativeUi && selected != null && !(selected instanceof android.widget.EditText)) {
            if ((k==KeyEvent.KEYCODE_DPAD_CENTER || k==KeyEvent.KEYCODE_ENTER || k==KeyEvent.KEYCODE_BUTTON_A)
                    && selected.isClickable() && selected.isEnabled()) {
                selected.setPressed(down);
                if (e.getAction()==KeyEvent.ACTION_UP && !e.isCanceled()) selected.performClick();
                return true;
            }
            int direction = k==KeyEvent.KEYCODE_DPAD_DOWN ? View.FOCUS_DOWN :
                    k==KeyEvent.KEYCODE_DPAD_UP ? View.FOCUS_UP : k==KeyEvent.KEYCODE_DPAD_LEFT ? View.FOCUS_LEFT :
                    k==KeyEvent.KEYCODE_DPAD_RIGHT ? View.FOCUS_RIGHT : 0;
            if (direction!=0 && (panelOpen || home!=null || k!=KeyEvent.KEYCODE_DPAD_DOWN)) {
                if (down) {
                    View target = selected.focusSearch(direction);
                    if (target!=null && target.isShown()) focus(target);
                }
                return true;
            }
        }
        if (panelOpen) return super.dispatchKeyEvent(e);
        if (k == KeyEvent.KEYCODE_MENU || k == KeyEvent.KEYCODE_SETTINGS) {
            if (down && e.getRepeatCount()==0) {
                if (home != null) panels.settings(); else page.menu();
            }
            return true;
        }
        if (k == KeyEvent.KEYCODE_SEARCH || (k == KeyEvent.KEYCODE_L && e.isCtrlPressed())) {
            if (down && e.getRepeatCount()==0) panels.input(home == null ? page.url() : "",false);
            return true;
        }
        if (home == null && page != null && page.key(e)) return true;
        if (home != null && down && !e.isCtrlPressed() && !e.isAltPressed() && e.isPrintingKey() && e.getUnicodeChar() > 32) {
            panels.input(Character.toString((char)e.getUnicodeChar()), false);
            return true;
        }
        return super.dispatchKeyEvent(e);
    }
}
