package cn.wxllq.tv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** TV controls use a 960 by 540 reference canvas, including generous overscan margins. */
final class Skin {
    static final int MATCH = -1, WRAP = -2;
    static final int INK = 0xff0b2035, LIGHT = 0xfff5fbff, SOFT = 0xffbed0e1, MINT = 0xff70f0d5;
    static final int SEARCH = 1, STAR = 2, HISTORY = 3, KEYS = 4, GEAR = 5, HOME = 6, LEFT = 7,
            RIGHT = 8, REFRESH = 9, MENU = 10, CLOSE = 11, ARROW = 12, FULL = 13, POINTER = 14;
    private final Context context;
    float scale;
    Skin(Context c) { context = c; }
    int d(float n) { return Math.round(n * scale); }
    int size(int n) { return n < 0 ? n : d(n); }

    GradientDrawable shape(int fill, int radius, int stroke, float width) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(d(radius));
        if (width > 0) g.setStroke(Math.max(1, d(width)), stroke);
        return g;
    }
    StateListDrawable states(int normal, int active, int radius, int edge) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, shape(0xff26746e, radius, MINT, 2));
        s.addState(new int[]{android.R.attr.state_focused}, shape(active, radius, MINT, 2));
        s.addState(new int[]{android.R.attr.state_hovered}, shape(active, radius, 0x996ff4dc, 1));
        s.addState(new int[]{}, shape(normal, radius, edge, edge == 0 ? 0 : 1));
        return s;
    }
    TextView text(String str, int sp, int color) {
        TextView t = new TextView(context);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, d(sp));
        t.setTextColor(color);
        t.setText(str);
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }
    LinearLayout line(boolean vertical) {
        LinearLayout view = new LinearLayout(context);
        view.setOrientation(vertical ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        view.setGravity(Gravity.CENTER);
        view.setBaselineAligned(false);
        return view;
    }
    void action(View v, String name, Runnable click) {
        v.setFocusable(true);
        v.setContentDescription(name);
        v.setOnClickListener(ignored -> click.run());
    }
    TextView button(String label, int sp, Runnable click) {
        TextView t = text(label, sp, LIGHT);
        t.setBackgroundDrawable(states(0xff1b354d, 0xff155361, 11, 0));
        t.setPadding(d(6),0,d(6),0);
        action(t,label,click);
        return t;
    }
    Glyph icon(int id, int color) { return new Glyph(context, id, color); }
    Glyph tool(int id, String label, Runnable click) {
        Glyph v = icon(id, LIGHT);
        v.setBackgroundDrawable(states(0, 0xff17495a, 10, 0));
        action(v, label, click);
        return v;
    }
    void add(LinearLayout parent, View child, int w, int h, float weight, int margin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size(w), size(h), weight);
        lp.setMargins(d(margin),d(margin),d(margin),d(margin));
        parent.addView(child,lp);
    }
    void at(FrameLayout parent, View child, int w, int h, int gravity, int x, int y) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(size(w),size(h),gravity);
        if ((gravity & Gravity.HORIZONTAL_GRAVITY_MASK) == Gravity.RIGHT) lp.rightMargin = d(x);
        else lp.leftMargin = d(x);
        if ((gravity & Gravity.VERTICAL_GRAVITY_MASK) == Gravity.BOTTOM) lp.bottomMargin = d(y);
        else lp.topMargin = d(y);
        parent.addView(child,lp);
    }
    static final class Glyph extends View {
        int id, color;
        boolean filled;
        private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF rect = new RectF();
        Glyph(Context c, int id, int color) {
            super(c); this.id = id; this.color = color;
            pen.setStrokeWidth(1.85f);
            pen.setStrokeJoin(Paint.Join.ROUND);
            pen.setStrokeCap(Paint.Cap.ROUND);
        }
        void line(Canvas c, float a, float b, float x, float y) { c.drawLine(a,b,x,y,pen); }
        void poly(Canvas c, float... xy) {
            path.reset(); path.moveTo(xy[0],xy[1]);
            for(int i=2;i<xy.length;i+=2) path.lineTo(xy[i],xy[i+1]);
            c.drawPath(path, pen);
        }
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            float s = Math.min(getWidth(),getHeight()) / (isClickable() ? 46f : 26f);
            c.save(); c.translate(getWidth()/2f, getHeight()/2f); c.scale(s,s); c.translate(-12,-12);
            pen.setStyle(Paint.Style.STROKE); pen.setColor(color);
            switch(id) {
                case SEARCH: c.drawCircle(10,10,7,pen); line(c,15.3f,15.3f,21,21); break;
                case STAR:
                    path.reset();
                    for (int i=0;i<10;i++) {
                        double a=i*Math.PI/5; float r=(i%2==0?10.4f:5.6f);
                        float x=12+r*(float)Math.sin(a), y=12.6f-r*(float)Math.cos(a);
                        if(i==0)path.moveTo(x,y);else path.lineTo(x,y);
                    }
                    path.close(); if(filled)pen.setStyle(Paint.Style.FILL_AND_STROKE); c.drawPath(path,pen); break;
                case HISTORY:
                    rect.set(3,3,21,21); c.drawArc(rect,207,302,false,pen);
                    poly(c,2.5f,3.6f,2.5f,9,7.6f,9); poly(c,12,7,12,12,15.7f,14.3f);break;
                case KEYS:
                    rect.set(1,4,23,20);c.drawRoundRect(rect,3,3,pen);
                    for (int j=0;j<2;j++) for (int i=0;i<5;i++) c.drawPoint(5+i*3.5f,8.3f+j*3.6f,pen);
                    line(c,8,15.8f,16,15.8f);break;
                case GEAR:
                    path.reset();
                    for(int i=0;i<8;i++) for(int j=0;j<4;j++) {
                        double a=i*Math.PI/4+(j==0?-.25:j==1?-.15:j==2?.15:.25);
                        float r=(j==0||j==3)?8.15f:10.6f;
                        float x=12+r*(float)Math.sin(a),y=12-r*(float)Math.cos(a);
                        if(i+j==0)path.moveTo(x,y);else path.lineTo(x,y);
                    }
                    path.close(); c.drawPath(path,pen);c.drawCircle(12,12,3.5f,pen);break;
                case HOME: poly(c,2,11,12,2.5f,22,11);poly(c,4.5f,9,4.5f,21,10,21,10,15,14,15,14,21,19.5f,21,19.5f,9);break;
                case LEFT: poly(c,15,5,8,12,15,19); break;
                case RIGHT: poly(c,9,5,16,12,9,19); break;
                case REFRESH: rect.set(3,3,21,21); c.drawArc(rect,12,310,false,pen);
                    poly(c,20.5f,2.7f,20.5f,8,15,8);break;
                case MENU: pen.setStyle(Paint.Style.FILL);for(int i=0;i<3;i++)c.drawCircle(5+7*i,12,1.65f,pen);break;
                case CLOSE: line(c,5,5,19,19);line(c,5,19,19,5);break;
                case ARROW: line(c,3.5f,12,20,12);poly(c,13,5,20,12,13,19);break;
                case FULL: for(int i=0;i<4;i++){poly(c,3,9,3,3,9,3);c.rotate(90,12,12);}break;
                case POINTER: pen.setColor(0xdd071624);pen.setStrokeWidth(3); c.drawCircle(12,12,8,pen);
                    pen.setColor(color);pen.setStrokeWidth(1.85f);c.drawCircle(12,12,8,pen);
                    pen.setStyle(Paint.Style.FILL); c.drawCircle(12,12,2.4f,pen);break;
            }
            c.restore();
        }
    }
}
