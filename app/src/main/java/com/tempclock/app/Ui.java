package com.tempclock.app;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.time.*;

final class Ui {
    final Context c; final int bg,panel,ink,muted,accent,light,shadow; final boolean dark;
    Ui(Context c,boolean dark){this.c=c;this.dark=dark;bg=color(dark?"#292638":"#EBEAF6");panel=color(dark?"#2D293D":"#F5F4FC");ink=color(dark?"#F2EBFB":"#302B49");muted=color(dark?"#B3A9CB":"#605977");accent=color(dark?"#B6A3F4":"#6246AF");light=color(dark?"#3A354D":"#FFFFFF");shadow=color(dark?"#1C1927":"#C6C2D6");}
    static int color(String s){return Color.parseColor(s);}
    int d(float n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
    LinearLayout col(){LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(c);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    TextView text(String s,float sp,int color,boolean bold){TextView t=new TextView(c);t.setText(s);t.setTextColor(color);t.setTextSize(sp);t.setFontFeatureSettings("tnum");t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));t.setIncludeFontPadding(false);return t;}
    TextView title(String s,float sp){return text(s,sp,ink,true);}
    TextView caption(String s){return text(s,13,muted,false);}
    void gap(LinearLayout l,int n){View v=new View(c);l.addView(v,new LinearLayout.LayoutParams(l.getOrientation()==LinearLayout.VERTICAL?1:d(n),l.getOrientation()==LinearLayout.VERTICAL?d(n):1));}
    void weight(LinearLayout l,View v){l.addView(v,new LinearLayout.LayoutParams(0,-2,1));}
    GradientDrawable shape(int fill,int radius){GradientDrawable g=new GradientDrawable();g.setColor(fill);g.setCornerRadius(d(radius));return g;}
    Drawable neumorphic(int r,boolean inset,boolean primary){return new SoftDrawable(d(r),inset,primary);}
    LinearLayout card(){LinearLayout l=col();l.setBackground(neumorphic(24,false,false));l.setLayerType(View.LAYER_TYPE_SOFTWARE,null);l.setPadding(d(19),d(19),d(19),d(19));return l;}
    TextView button(String s,boolean primary,Runnable action){TextView t=text(s,15,primary?Color.WHITE:ink,true);t.setGravity(Gravity.CENTER);t.setMinHeight(d(48));t.setPadding(d(16),d(9),d(13),d(9));t.setBackground(neumorphic(16,false,primary));t.setLayerType(View.LAYER_TYPE_SOFTWARE,null);t.setClickable(true);t.setFocusable(true);t.setOnClickListener(v->action.run());return t;}
    TextView chip(String s,boolean selected,Runnable action){TextView t=button(s,selected,action);t.setTextSize(13);t.setMinHeight(d(40));return t;}
    View icon(String name,int color,int size){return new Glyph(c,name,color,d(size));}
    static String formatTime(int h,int m,boolean twelve){return twelve?String.format(java.util.Locale.US,"%d:%02d %s",h%12==0?12:h%12,m,h>=12?"PM":"AM"):String.format(java.util.Locale.US,"%02d:%02d",h,m);}
    static String duration(long ms){return ClockMath.duration(ms);}
    static String stopwatch(long ms){return ClockMath.stopwatch(ms);}
    final class SoftDrawable extends Drawable{
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final int r;final boolean inset,primary;
        SoftDrawable(int radius,boolean inset,boolean primary){r=radius;this.inset=inset;this.primary=primary;}
        @Override public void draw(Canvas canvas){Rect b=getBounds();float margin=d(6);RectF q=new RectF(b.left+margin,b.top+margin,b.right-margin,b.bottom-margin);if(q.width()<=0||q.height()<=0)return;p.setShader(null);p.setStyle(Paint.Style.FILL);
            if(!inset){p.setColor(panel);p.setShadowLayer(d(5),-d(3),-d(3),light);canvas.drawRoundRect(q,r,r,p);p.setShadowLayer(d(5),d(4),d(4),shadow);canvas.drawRoundRect(q,r,r,p);p.clearShadowLayer();}
            p.setShader(new LinearGradient(q.left,q.top,q.right,q.bottom,primary?new int[]{color("#785ADF"),color("#493387")}:inset?new int[]{shadow,panel,light}:new int[]{light,panel,panel},null,Shader.TileMode.CLAMP));canvas.drawRoundRect(q,r,r,p);p.setShader(null);
            if(!primary){p.setColor(panel);RectF inner=new RectF(q);inner.inset(d(inset?3:1),d(inset?3:1));canvas.drawRoundRect(inner,Math.max(1,r-d(1)),Math.max(1,r-d(1)),p);}
        }
        @Override public void setAlpha(int a){p.setAlpha(a);}@Override public void setColorFilter(ColorFilter f){p.setColorFilter(f);}@Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
    static final class Glyph extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final String name;int color;final int size;
        int lastColor;
        Shader edge;
        final Matrix glint=new Matrix();
        final Path glass=new Path();
        float shift;
        void tilt(float next){
            if(Math.abs(shift-next)<.025f)return;
            shift=next;
            invalidate();
        }
        Glyph(Context c,String name,int color,int size){super(c);this.name=name;this.color=color;this.size=size;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onMeasure(int w,int h){setMeasuredDimension(resolveSize(size,w),resolveSize(size,h));}
        @Override protected void onDraw(Canvas c){super.onDraw(c);c.save();float side=Math.min(getWidth(),getHeight());c.translate((getWidth()-side)/2,(getHeight()-side)/2);c.scale(side/24f,side/24f);p.setColor(color);p.setStrokeWidth(1.8f);p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
            int shine=Color.red(color)>145?0xfffaf6ff:0xff886de1;
            if(lastColor!=color){
                lastColor=color;
                edge=new LinearGradient(5,1,18,22,new int[]{shine,color,color,shine},new float[]{0,.34f,.73f,1},Shader.TileMode.CLAMP);
            }
            glint.setTranslate(shift*16,0);
            edge.setLocalMatrix(glint);
            p.setShader(edge);
            p.setStyle(Paint.Style.FILL);
            p.setAlpha(54);
            if(name.equals("world"))c.drawCircle(12,12,9,p);
            if(name.equals("alarm"))c.drawCircle(12,13,8,p);
            if(name.equals("stopwatch"))c.drawArc(4,5.5f,20,21.5f,-90,48,true,p);
            if(name.equals("settings"))c.drawCircle(12,12,7,p);
            p.setAlpha(255);
            p.setStyle(Paint.Style.STROKE);
            switch(name){
                case "alarm":c.drawCircle(12,13,8,p);line(c,12,9,12,13);line(c,12,13,15,15);line(c,4,3,1,6);line(c,20,3,23,6);line(c,7,20,5,22);line(c,17,20,19,22);break;
                case "world":c.drawCircle(12,12,9,p);c.drawOval(8,3,16,21,p);line(c,3,12,21,12);break;
                case "timer":
                    line(c,5,3,19,3);line(c,5,21,19,21);
                    glass.reset();
                    glass.moveTo(7,3);glass.cubicTo(7,10,10,9,14,14);
                    glass.quadTo(17,16,17,21);glass.lineTo(7,21);
                    glass.cubicTo(7,14,10,15,14,10);glass.quadTo(17,8,17,3);
                    p.setStyle(Paint.Style.FILL);
                    p.setAlpha(70);
                    c.drawPath(glass,p);
                    p.setAlpha(255);
                    p.setStyle(Paint.Style.STROKE);
                    c.drawPath(glass,p);line(c,10,18,14,18);break;
                case "stopwatch":
                    c.drawCircle(12,13.5f,8,p);line(c,9,2,15,2);line(c,12,2,12,5);
                    line(c,18,6,20,4);line(c,12,13.5f,15,10);c.drawCircle(12,13.5f,.6f,p);break;
                case "settings":c.drawCircle(12,12,3,p);for(int i=0;i<8;i++){c.save();c.rotate(i*45,12,12);line(c,12,2,12,6);c.restore();}c.drawCircle(12,12,7,p);break;
                case "plus":line(c,12,5,12,19);line(c,5,12,19,12);break;
                default:c.drawCircle(12,12,9,p);line(c,12,5,12,12);line(c,12,12,17,15);
            }c.restore();}
        void line(Canvas c,float x,float y,float X,float Y){c.drawLine(x,y,X,Y,p);}
    }
    final class Dial extends View{
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);int h,m,s;boolean seconds;float progress=-1;final int size;
        Shader halo,rim;float lastRadius;
        Dial(int size){super(Ui.this.c);this.size=d(size);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        void time(int h,int m,int s,boolean seconds){this.h=h;this.m=m;this.s=s;this.seconds=seconds;invalidate();}
        void progress(float v){progress=v;invalidate();}
        @Override protected void onMeasure(int w,int h){setMeasuredDimension(resolveSize(size,w),resolveSize(size,h));}
        @Override protected void onDraw(Canvas c){float x=getWidth()/2f,y=getHeight()/2f,r=Math.min(x,y)-d(8);if(r<1)return;if(r!=lastRadius){
                lastRadius=r;
                float outer=r+d(8);
                halo=new RadialGradient(x,y,outer,new int[]{0,dark?0x999c88ff:0x87563aaa,0},
                    new float[]{0,r/outer,1},Shader.TileMode.CLAMP);
                rim=new LinearGradient(x-r,y-r,x+r,y+r,new int[]{0xffffffff,dark?0xff736398:0xffbdb0e1,dark?0xffbcb1ed:0xffffffff},null,Shader.TileMode.CLAMP);
            }
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.WHITE);
            p.setShader(halo);c.drawCircle(x,y,r+d(8),p);
            p.setShader(rim);c.drawCircle(x,y,r,p);
            p.setShader(null);p.setColor(panel);c.drawCircle(x,y,r-d(1.5f),p);
            p.setStyle(Paint.Style.STROKE);
            if(progress>=0){
                p.setStrokeCap(Paint.Cap.ROUND);
                for(int i=0;i<60;i++){
                    c.save();
                    c.rotate(6*i,x,y);
                    p.setColor(i%5==0?accent:shadow);
                    p.setStrokeWidth(d(i%5==0?2:1));
                    c.drawLine(x,y-r+d(14),x,y-r+d(i%5==0?20:17),p);
                    c.restore();
                }
                p.setColor(accent);p.setStrokeWidth(d(7));p.setStrokeCap(Paint.Cap.ROUND);c.drawArc(x-r+d(4),y-r+d(4),x+r-d(4),y+r-d(4),-90,360*progress,false,p);return;}
            p.setStrokeCap(Paint.Cap.ROUND);for(int i=0;i<60;i++){double a=i*Math.PI/30-Math.PI/2;float end=r-d(9),start=end-d(i%5==0?8:3);p.setStrokeWidth(d(i%5==0?2:1));p.setColor(i%5==0?muted:shadow);c.drawLine(x+(float)Math.cos(a)*start,y+(float)Math.sin(a)*start,x+(float)Math.cos(a)*end,y+(float)Math.sin(a)*end,p);}
            hand(c,x,y,r*.46f,(h%12+m/60f)*30,ink,d(5));hand(c,x,y,r*.67f,m*6+s*.1f,accent,d(3));if(seconds)hand(c,x,y,r*.72f,s*6,color("#D18DA8"),d(1.5f));p.setStyle(Paint.Style.FILL);p.setColor(accent);c.drawCircle(x,y,d(4),p);}
        void hand(Canvas c,float x,float y,float len,float deg,int col,int width){double a=Math.toRadians(deg-90);p.setColor(col);p.setStrokeWidth(width);c.drawLine(x,y,x+(float)Math.cos(a)*len,y+(float)Math.sin(a)*len,p);}
    }
}
