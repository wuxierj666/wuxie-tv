package cn.wxllq.tv;

import android.content.Context;
import android.graphics.Typeface;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import static cn.wxllq.tv.Skin.*;

/** A single focus layer prevents a remote key from leaking into the web page underneath. */
final class Panels {
    final Browser a;
    final Skin u;
    private FrameLayout shade;
    private LinearLayout box;
    private View previous;
    private int oldFocus;
    private String panelTitle="";
    private interface TextCallback { void submit(String text); }
    Panels(Browser activity) { a = activity; u = a.ui; }
    boolean open() { return shade != null; }
    void close() {
        if (shade == null) return;
        a.hideKeyboard();
        a.root.removeView(shade); shade = null; box = null;
        panelTitle="";
        a.content.setDescendantFocusability(oldFocus);
        if (previous != null && previous.isShown()) a.focus(previous);
        else if (a.home != null) a.focus(a.search);
        else if (a.page.web != null) a.page.focusWeb();
        previous = null;
        a.immersive();
    }
    private void start(String title, int width, boolean top) {
        panelTitle=title;
        if (shade == null) {
            previous = a.root.findFocus();
            oldFocus = a.content.getDescendantFocusability();
            a.content.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            shade = new FrameLayout(a);
            shade.setBackgroundColor(0xa0030d1c);
            shade.setOnClickListener(v -> close());
            shade.setFocusable(false);
            a.root.addView(shade, MATCH, MATCH);
        } else { a.hideKeyboard(); shade.removeAllViews(); }
        box = u.line(true);
        box.setClickable(true);
        box.setPadding(u.d(18),u.d(10),u.d(18),u.d(16));
        box.setBackgroundDrawable(u.shape(0xff0d2136,22,0xff395366,1));
        u.at(shade,box,width,WRAP,top ? Gravity.TOP|Gravity.CENTER_HORIZONTAL : Gravity.CENTER,0,top ? 19 : 0);
        LinearLayout row = u.line(false);
        TextView caption = u.text(title,20,LIGHT);
        caption.setPadding(u.d(7),0,0,0);
        caption.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);
        u.add(row,caption,0,46,1,0);
        u.add(row,u.tool(CLOSE,"关闭",this::close),43,43,0,0);
        u.add(box,row,MATCH,51,0,0);
    }
    private TextView item(String label, Runnable onClick) {
        TextView t = u.button(label,17,onClick);
        u.add(box,t,MATCH,46,0,3);
        return t;
    }
    private void info(String value) { u.add(box,u.text(value,15,SOFT),MATCH,44,0,0); }
    void message(String title, String value) {
        start(title,622,false); info(value); a.focus(item("知道了",this::close));
    }
    private void confirm(String title, String value, Runnable yes) {
        confirm(title,value,"确认清空",yes);
    }
    private void confirm(String title,String value,String action,Runnable yes) {
        start(title,540,false); info(value);
        LinearLayout row = u.line(false);
        TextView no = u.button("取消",17,this::close);
        u.add(row,no,0,46,1,4);
        u.add(row,u.button(action,17,() -> { close(); yes.run(); }),0,46,1,4);
        u.add(box,row,MATCH,58,0,0); a.focus(no);
    }
    void input(String value, boolean remote) {
        final String initial = value == null ? "" : value;
        if (remote) { keyboard(initial,false,this::submit); return; }
        start("搜索或输入网址",700,true);
        LinearLayout row = u.line(false);
        EditText edit = new EditText(a);
        edit.setSingleLine(true);
        edit.setTextColor(INK);edit.setHintTextColor(0xff58728a);
        edit.setHint("输入网址或搜索词");
        edit.setTextSize(TypedValue.COMPLEX_UNIT_PX,u.d(19));
        edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        edit.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        edit.setFilters(new InputFilter[] { new InputFilter.LengthFilter(8192) });
        edit.setBackgroundDrawable(u.states(0xffe0eef6,0xffffffff,12,0));
        edit.setPadding(u.d(14),0,u.d(14),0);
        edit.setText(initial); edit.setSelectAllOnFocus(Address.web(initial));
        if (!Address.web(initial)) edit.setSelection(edit.length());
        Runnable submit = () -> submit(edit.getText().toString());
        edit.setOnEditorActionListener((v, action, e) -> {
            if (e == null || e.getAction()==KeyEvent.ACTION_DOWN) submit.run();
            return true;
        });
        u.add(row,edit,0,50,1,3);
        u.add(row,u.button("前往",18,submit),82,50,0,3);
        u.add(box,row,MATCH,58,0,0);
        LinearLayout foot = u.line(false);
        final TextView swap = u.button("遥控键盘",16,() -> input(edit.getText().toString(),true));
        u.add(foot,swap,0,42,1,3);
        u.add(foot,u.button("清空输入",16,() -> {edit.setText(""); edit.requestFocus();}),0,42,1,3);
        u.add(box,foot,MATCH,52,0,0);
        edit.setFocusableInTouchMode(true);
        edit.requestFocus();
        edit.post(() -> {
            if (edit.getParent() == null || shade == null || !edit.isShown()) return;
            if (!edit.hasFocus()) edit.requestFocus();
            if (edit.hasFocus()) ((InputMethodManager)a.getSystemService(Context.INPUT_METHOD_SERVICE))
                    .showSoftInput(edit, InputMethodManager.SHOW_IMPLICIT);
        });
    }
    private void submit(String text) {
        String url = Address.resolve(text, engine());
        if (url == null) { a.note("请输入关键词或有效的 HTTP / HTTPS 网址"); return; }
        a.open(url);
    }
    private void keyboard(String initial, boolean upper,TextCallback callback) {
        start("遥控键盘",716,false);
        final StringBuilder value = new StringBuilder(initial);
        TextView field = u.text(initial,19,LIGHT);
        field.setGravity(Gravity.CENTER_VERTICAL|Gravity.LEFT);
        field.setHint("输入网址或搜索词");field.setHintTextColor(SOFT);
        field.setEllipsize(TextUtils.TruncateAt.START);
        field.setBackgroundDrawable(u.shape(0xff071729,10,0xff415f75,1));
        field.setPadding(u.d(14),0,u.d(14),0);
        u.add(box,field,MATCH,49,0,4);
        String[] grid = {"1234567890", "qwertyuiop", "asdfghjkl-", "zxcvbnm./:", "_?=&%@#+~!"};
        View first = null;
        for (String letters : grid) {
            LinearLayout row = u.line(false);
            for (int j=0;j<letters.length();j++) {
                String key = letters.substring(j,j+1);
                final String s = upper ? key.toUpperCase(Locale.US) : key;
                TextView t = u.button(s,20,() -> { if (value.length()<8192) field.setText(value.append(s).toString()); });
                if ("q".equals(key)) first = t;
                u.add(row,t,0,41,1,3);
            }
            u.add(box,row,MATCH,47,0,0);
        }
        LinearLayout bottom = u.line(false);
        for (String action : new String[]{upper ? "小写" : "大写",".com","空格","退格","清空","输入法","前往"}) {
            TextView t = u.button(action,16,() -> {
                if ("前往".equals(action)) { callback.submit(value.toString()); return; }
                if ("输入法".equals(action)) { textInput(value.toString(),callback); return; }
                if ("大写".equals(action) || "小写".equals(action)) { keyboard(value.toString(),!upper,callback);return; }
                if ("清空".equals(action)) value.setLength(0);
                else if ("退格".equals(action)) {
                    if (value.length() > 0) value.delete(value.offsetByCodePoints(value.length(),-1),value.length());
                } else if (value.length()<8189) value.append("空格".equals(action) ? " " : action);
                field.setText(value.toString());
            });
            if ("前往".equals(action)) t.setTextColor(MINT);
            u.add(bottom,t,0,45,1,3);
        }
        u.add(box,bottom,MATCH,54,0,0);
        a.focus(first);
    }
    private void textInput(String initial,TextCallback callback) {
        start("输入文本",700,true);
        LinearLayout row=u.line(false);
        EditText edit=new EditText(a);
        edit.setSingleLine(true);edit.setTextColor(INK);edit.setHintTextColor(0xff58728a);
        edit.setHint("输入内容");edit.setTextSize(TypedValue.COMPLEX_UNIT_PX,u.d(19));
        edit.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        edit.setImeOptions(EditorInfo.IME_ACTION_GO|EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        edit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(8192)});
        edit.setBackgroundDrawable(u.states(0xffe0eef6,0xffffffff,12,0));
        edit.setPadding(u.d(14),0,u.d(14),0);edit.setText(initial);
        Runnable done=() -> callback.submit(edit.getText().toString());
        edit.setOnEditorActionListener((v,action,e) -> {
            if(e==null||e.getAction()==KeyEvent.ACTION_DOWN)done.run();
            return true;
        });
        u.add(row,edit,0,50,1,3);u.add(row,u.button("完成",17,done),76,50,0,3);
        u.add(box,row,MATCH,58,0,0);
        LinearLayout actions=u.line(false);
        u.add(actions,u.button("遥控键盘",16,() -> keyboard(edit.getText().toString(),false,callback)),0,42,1,3);
        u.add(actions,u.button("提交",16,done),0,42,1,3);
        u.add(box,actions,MATCH,50,0,0);
        edit.setFocusableInTouchMode(true);edit.requestFocus();
        edit.post(() -> {
            if(edit.getParent()==null||shade==null||!edit.isShown())return;
            if(!edit.hasFocus())edit.requestFocus();
            if(edit.hasFocus())((InputMethodManager)a.getSystemService(Context.INPUT_METHOD_SERVICE))
                    .showSoftInput(edit,InputMethodManager.SHOW_IMPLICIT);
        });
    }
    void library(boolean stars) {
        Library lib = stars ? a.favorites : a.history;
        start(stars ? "我的收藏" : "浏览历史",664,false);
        if (lib.list.isEmpty()) {
            info(stars ? "在网页工具栏按星标，就能把它放在这里" : "这里还没有浏览记录");
            a.focus(item("返回",this::close)); return;
        }
        ScrollView scroller = new ScrollView(a); scroller.setFillViewport(false); scroller.setFocusable(false);
        LinearLayout list = u.line(true); scroller.addView(list,MATCH,WRAP);
        View first = null;
        for (Library.Entry e : lib.list) {
            LinearLayout row = u.line(false);
            LinearLayout label = u.line(true);
            label.setPadding(u.d(14),0,u.d(14),0);
            label.setBackgroundDrawable(u.states(0xff182f47,0xff144e5e,12,0));
            TextView title = u.text(e.title,17,LIGHT), subtitle = u.text(e.url,13,SOFT);
            title.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL); subtitle.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);
            u.add(label,title,MATCH,26,0,0);u.add(label,subtitle,MATCH,21,0,0);
            u.action(label,e.title,() -> a.open(e.url));
            u.add(row,label,0,59,1,3);
            u.add(row,u.tool(CLOSE,stars ? "删除收藏" : "删除记录",() -> { lib.remove(e); library(stars); }),45,45,0,3);
            u.add(list,row,MATCH,65,0,0);
            if (first == null) first = label;
        }
        u.add(box,scroller,MATCH,Math.min(325,lib.list.size()*65),0,0);
        if (!stars) item("清空浏览历史",() -> confirm("清空浏览历史", "将删除本机的浏览记录，收藏会保留。", () -> {
            lib.clear(); if (a.page.web != null) a.page.web.clearHistory(); a.note("浏览历史已清空");
        }));
        a.focus(first);
    }
    int engine() { int i=a.prefs.getInt("engine",0); return i>=0 && i<Address.ENGINES.length ? i : 0; }
    private void chooseEngine() {
        start("搜索引擎",450,false); View selection = null;
        for (int i=0;i<Address.ENGINES.length;i++) {
            final int n = i;
            TextView b = item(Address.ENGINES[i]+(i==engine() ? "   ·   当前" : ""), () -> {
                a.prefs.edit().putInt("engine",n).apply(); settings();
            });
            if (i==engine()) { b.setTextColor(MINT); selection = b; }
        }
        a.focus(selection);
    }
    private String label(String name, String result) { return name + "       " + result; }
    void settings() {
        start("设置",504,false);
        boolean blockAds = a.prefs.getBoolean("ad_block",true);
        TextView ads = item(label("网页广告拦截",blockAds ? "已开启" : "已关闭"),() -> {});
        ads.setContentDescription("网页广告拦截");
        ads.setOnClickListener(v -> {
            boolean enabled = !a.prefs.getBoolean("ad_block",true);
            a.prefs.edit().putBoolean("ad_block",enabled).apply();
            ads.setText(label("网页广告拦截",enabled ? "已开启" : "已关闭"));
            if (a.page.web!=null && Address.web(a.page.url())) a.page.web.reload();
            a.note(enabled ? "已开启网页广告拦截" : "已关闭网页广告拦截");
        });
        item(label("规则订阅",RuleSubscriptions.list(a).size()+" 条"),this::ruleSubscriptions);
        TextView engine = item(label("搜索引擎",Address.ENGINES[engine()]), this::chooseEngine);
        final boolean save = a.prefs.getBoolean("history",true);
        TextView storage = item(label("记录浏览历史",save ? "开" : "关"), () -> {});
        storage.setOnClickListener(v -> {
            boolean current = !a.prefs.getBoolean("history",true);
            a.prefs.edit().putBoolean("history",current).apply();
            storage.setText(label("记录浏览历史",current ? "开" : "关"));
        });
        TextView zoom = item(label("网页文字",a.prefs.getInt("zoom",100)+"%"),() -> {});
        zoom.setOnClickListener(v -> {
            int z = a.prefs.getInt("zoom",100); z = z==100?125:z==125?150:z==150?175:100;
            a.prefs.edit().putInt("zoom",z).apply();
            if(a.page.web!=null) a.page.web.getSettings().setTextZoom(z);
            zoom.setText(label("网页文字", z+"%"));
        });
        item("清空浏览历史",() -> confirm("清空浏览历史","将删除本机的浏览记录，收藏会保留。",() -> {
            a.history.clear(); if(a.page.web!=null) a.page.web.clearHistory(); a.note("浏览历史已清空");
        }));
        item("遥控器使用说明",this::help);
        info(a.getString(R.string.app_name) + "     1.0.7    ·    系统 WebView");
        a.focus(engine);
    }

    private void ruleSubscriptions() {
        start("规则订阅",720,false);
        boolean builtin=a.prefs.getBoolean("via_builtin",true);
        item(label("启用内建 Via 规则",builtin?"已开启":"已关闭"),() -> {
            boolean enabled=!a.prefs.getBoolean("via_builtin",true);
            a.prefs.edit().putBoolean("via_builtin",enabled).apply();
            ruleSubscriptions();
            a.note(enabled?"已启用内建 Via 规则":"已停用内建 Via 规则");
            reloadRuleIndex();
        });
        info("订阅规则保存在本机；到期后会自动检查更新。");
        List<RuleSubscriptions.Entry> entries=RuleSubscriptions.list(a);
        if(entries.isEmpty()) info("还没有规则订阅。可添加 Adblock Plus 兼容列表。");
        else {
            ScrollView scroller=new ScrollView(a);scroller.setFillViewport(false);scroller.setFocusable(false);
            LinearLayout list=u.line(true);scroller.addView(list,MATCH,WRAP);
            View first=null;
            for(RuleSubscriptions.Entry entry:entries) {
                LinearLayout card=u.line(true);card.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);
                card.setPadding(u.d(8),u.d(3),u.d(8),u.d(3));
                card.setBackgroundDrawable(u.shape(0xff132b42,10,0xff29465d,1));
                LinearLayout heading=u.line(false);
                TextView name=u.text(entry.title,15,LIGHT);
                name.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);
                TextView toggle=u.button(entry.enabled?"已启用":"已停用",14,() -> {
                    ArrayList<RuleSubscriptions.Entry> updated=new ArrayList<>(RuleSubscriptions.list(a));
                    for(int i=0;i<updated.size();i++) if(updated.get(i).id.equals(entry.id)) {
                        updated.set(i,entry.enabled(!entry.enabled));break;
                    }
                    if(RuleSubscriptions.save(a,updated)) {
                        ruleSubscriptions();reloadRuleIndex();
                    } else a.note("无法保存订阅设置");
                });
                toggle.setTextColor(entry.enabled?MINT:SOFT);
                u.add(heading,name,0,28,1,1);u.add(heading,toggle,82,34,0,1);
                u.add(card,heading,MATCH,34,0,0);
                TextView address=u.text(entry.url,12,SOFT);address.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);
                u.add(card,address,MATCH,22,0,0);
                TextView state=u.text(subscriptionStatus(entry),12,entry.error.length()>0?0xffffbd91:SOFT);
                state.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);u.add(card,state,MATCH,21,0,0);
                LinearLayout actions=u.line(false);
                TextView refresh=u.button(RuleSubscriptions.isUpdating(entry.id)?"更新中":"更新",14,
                        () -> RuleSubscriptions.update(a,entry.id,subscriptionListener()));
                TextView edit=u.button("编辑",14,() -> subscriptionEditor(entry,entry.url,entry.days));
                TextView remove=u.button("删除",14,() -> confirm("删除规则订阅","将删除订阅设置和本机缓存规则。", "确认删除",() -> {
                    ArrayList<RuleSubscriptions.Entry> updated=new ArrayList<>(RuleSubscriptions.list(a));
                    RuleSubscriptions.Entry removed=null;
                    for(int i=0;i<updated.size();i++) if(updated.get(i).id.equals(entry.id)) {
                        removed=updated.remove(i);break;
                    }
                    if(removed!=null)RuleSubscriptions.deleteCache(a,removed);
                    if(RuleSubscriptions.save(a,updated)) { ruleSubscriptions();reloadRuleIndex(); }
                    else a.note("无法保存订阅设置");
                }));
                u.add(actions,refresh,0,34,1,2);u.add(actions,edit,0,34,1,2);u.add(actions,remove,0,34,1,2);
                u.add(card,actions,MATCH,36,0,0);
                u.add(list,card,MATCH,120,0,3);
                if(first==null) first=toggle;
            }
            u.add(box,scroller,MATCH,Math.min(210,entries.size()*126),0,0);
            if(first!=null) a.focus(first);
        }
        item("添加规则订阅",() -> subscriptionEditor(null,"",7));
        LinearLayout bottom=u.line(false);
        u.add(bottom,u.button("立即更新全部",16,() -> RuleSubscriptions.updateAll(a,subscriptionListener())),0,44,1,3);
        u.add(bottom,u.button("返回",16,this::close),0,44,1,3);
        u.add(box,bottom,MATCH,51,0,0);
        if(entries.isEmpty())a.focus(box.getChildAt(box.getChildCount()-2));
    }

    private String subscriptionStatus(RuleSubscriptions.Entry entry) {
        if(RuleSubscriptions.isUpdating(entry.id))return "正在下载并更新规则";
        if(entry.error.length()>0)return "上次更新失败，请检查链接或网络";
        if(entry.updatedAt==0)return "尚未更新";
        return "最近更新："+new SimpleDateFormat("yyyy-MM-dd",Locale.US).format(new Date(entry.updatedAt))+
                "   ·   "+RuleSubscriptions.periodText(entry.days);
    }

    private RuleSubscriptions.Listener subscriptionListener() {
        return new RuleSubscriptions.Listener() {
            @Override public void onStarted(String id) {}
            @Override public void onFinished(String id,boolean success,String message) {
                if(!"正在更新".equals(message))a.note(message);
                if(success && a.page.web!=null && a.prefs.getBoolean("ad_block",true))a.page.web.reload();
                if("规则订阅".equals(panelTitle))ruleSubscriptions();
            }
        };
    }

    private void reloadRuleIndex() {
        RuleSubscriptions.rebuild(a,() -> {
            if(a.page.web!=null && a.prefs.getBoolean("ad_block",true))a.page.web.reload();
            if("规则订阅".equals(panelTitle))ruleSubscriptions();
        });
    }

    private void subscriptionEditor(RuleSubscriptions.Entry existing,String address,int days) {
        address=address==null?"":address;
        final String value=address;
        start(existing==null?"添加规则订阅":"编辑规则订阅",650,false);
        info("仅支持 HTTP / HTTPS 规则列表网址。");
        item(value.length()==0?"输入订阅地址":"订阅地址："+value,
                () -> keyboard(value,false,text -> subscriptionEditor(existing,text,days)));
        item("更新频率："+RuleSubscriptions.periodText(days),
                () -> subscriptionEditor(existing,value,RuleSubscriptions.nextPeriod(days)));
        item("遥控键盘输入",() -> keyboard(value,false,text -> subscriptionEditor(existing,text,days)));
        item("系统输入法输入",() -> textInput(value,text -> subscriptionEditor(existing,text,days)));
        item(existing==null?"添加订阅":"保存订阅",() -> saveSubscription(existing,value,days));
        item("取消",this::ruleSubscriptions);
        a.focus(box.getChildAt(2));
    }

    private void saveSubscription(RuleSubscriptions.Entry existing,String address,int days) {
        final String canonical;
        try { canonical=RuleSubscriptions.canonicalUrl(address); }
        catch (IllegalArgumentException invalid) { a.note(invalid.getMessage());return; }
        ArrayList<RuleSubscriptions.Entry> entries=new ArrayList<>(RuleSubscriptions.list(a));
        for(RuleSubscriptions.Entry entry:entries) if(!entry.id.equals(existing==null?"":existing.id) && entry.url.equals(canonical)) {
            a.note("此规则订阅已存在");return;
        }
        if(existing==null && entries.size()>=RuleSubscriptions.maxSubscriptions()) {
            a.note("订阅数量已达上限");return;
        }
        boolean changed=existing==null || !existing.url.equals(canonical);
        RuleSubscriptions.Entry replacement;
        if(existing==null) replacement=RuleSubscriptions.create(canonical,days);
        else if(changed) replacement=new RuleSubscriptions.Entry(canonical,RuleSubscriptions.titleFor(canonical),existing.enabled,days,0,"");
        else replacement=new RuleSubscriptions.Entry(canonical,existing.title,existing.enabled,days,existing.updatedAt,existing.error);
        if(existing==null) entries.add(replacement);
        else {
            boolean found=false;
            for(int i=0;i<entries.size();i++)if(entries.get(i).id.equals(existing.id)) {
                entries.set(i,replacement);found=true;break;
            }
            if(!found) { a.note("此规则订阅已不存在");return; }
        }
        if(!RuleSubscriptions.save(a,entries)) { a.note("无法保存订阅设置");return; }
        if(changed && existing!=null)RuleSubscriptions.deleteCache(a,existing);
        ruleSubscriptions();
        if(changed) {
            reloadRuleIndex();
            RuleSubscriptions.update(a,replacement.id,subscriptionListener());
        }
        a.note(existing==null?"已添加规则订阅":"已保存规则订阅");
    }
    void help() {
        start("遥控器使用说明",640,false);
        info("首页按确定输入，或选「键盘」直接用方向键打字。");
        info("网页中用方向键移动光标，按确定点击，移到边缘滚动。");
        info("光标到顶部再按上，或按菜单键，打开工具栏。");
        info("返回键依次退出全屏、回到上一页或首页。首页按两次退出。");
        info("设置中可开关内置的网页广告过滤。");
        info("旧版系统可打开的网站取决于 WebView 和系统证书。");
        a.focus(item("知道了",this::close));
    }
    void tools() {
        start("网页菜单",506,false);
        TextView focus = item("遥控键盘",() -> input("",true));
        item("我的收藏",() -> library(true));
        item("浏览历史",() -> library(false));
        item("设置",this::settings);
        item("遥控器使用说明",this::help);
        item("回到首页",a::showHome);
        a.focus(focus);
    }
}
