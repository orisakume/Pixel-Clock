package com.tempclock.app;

import android.animation.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import android.view.animation.LinearInterpolator;

final class Motion {
    // Keep the indicator in child-width units so layout changes do not move it.
    static final class Pages extends LinearLayout {
        final MainActivity activity;
        final int slop;
        float startX,startY;
        long downAt;
        boolean blocked,drag;
        Pages(MainActivity host){
            super(host);
            activity=host;
            slop=ViewConfiguration.get(host).getScaledTouchSlop();
            setOrientation(VERTICAL);
        }
        boolean onSwitch(View v,float x,float y){
            if(v.getVisibility()!=VISIBLE)return false;
            if(v instanceof SquashSwitch){
                Rect bounds=new Rect();
                return v.getGlobalVisibleRect(bounds)&&bounds.contains((int)x,(int)y);
            }
            if(v instanceof ViewGroup){
                ViewGroup group=(ViewGroup)v;
                for(int i=0;i<group.getChildCount();i++)
                    if(onSwitch(group.getChildAt(i),x,y))return true;
            }
            return false;
        }
        @Override public boolean onInterceptTouchEvent(MotionEvent e){
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN){
                drag=false;
                startX=e.getX();startY=e.getY();downAt=e.getEventTime();
                blocked=activity.choosing||onSwitch(this,e.getRawX(),e.getRawY());
            }
            if(blocked||e.getPointerCount()!=1)return false;
            if(e.getActionMasked()==MotionEvent.ACTION_MOVE){
                float dx=Math.abs(e.getX()-startX),dy=Math.abs(e.getY()-startY);
                if(dy>slop&&dy>=dx)blocked=true;
                else if(dx>slop&&dx>dy*1.25f){
                    drag=true;
                    activity.scroll.animate().cancel();
                    return true;
                }
            }
            return false;
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            if(!drag)return true;
            float dx=e.getX()-startX;
            int index=0;
            LinearLayout dock=activity.dock;
            for(int i=0;i<dock.getChildCount();i++)if(dock.getChildAt(i).isSelected())index=i;
            int direction=dx<0?1:-1;
            if(getLayoutDirection()==LAYOUT_DIRECTION_RTL)direction=-direction;
            int dest=index+direction;
            boolean valid=dest>=0&&dest<dock.getChildCount();
            if(e.getActionMasked()==MotionEvent.ACTION_MOVE&&e.getPointerCount()==1){
                activity.dragPage(dest,dx);
                return true;
            }
            boolean fast=e.getEventTime()-downAt<300&&Math.abs(dx)>activity.ui.d(38);
            drag=false;
            if(valid&&e.getActionMasked()==MotionEvent.ACTION_UP&&(fast||Math.abs(dx)>getWidth()*.16f)){
                dock.getChildAt(dest).performClick();
            }else activity.cancelDrag();
            return true;
        }
    }
    static final class Glass extends android.graphics.drawable.Drawable {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final boolean dark,active;
        final float r,dp;
        Glass(Ui ui,int radius,boolean active){
            r=ui.d(radius);dp=ui.c.getResources().getDisplayMetrics().density;
            dark=ui.dark;this.active=active;
        }
        @Override public void draw(Canvas c){
            RectF b=new RectF(getBounds());
            b.inset(dp*.7f,dp*.7f);
            if(b.isEmpty())return;
            int[] fill=active?(dark?new int[]{0xff7360ae,0xff58498c,0xff574886,0xff7363aa}:
                new int[]{0xffeeeaff,0xffd6cbff,0xffc8c3fc,0xffe1ddff}):
                (dark?new int[]{0xce524d6d,0xc9393552,0xce37344d,0xc7494767}:
                new int[]{0xecffffff,0xaffbfaff,0x86f0f1ff,0xc0ffffff});
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(b.left,b.top,b.right,b.bottom,fill,null,Shader.TileMode.CLAMP));
            c.drawRoundRect(b,r,r,p);
            if(active){
                p.setShader(new RadialGradient(b.left+b.width()*.3f,b.top,b.width()*.58f,
                    dark?0x49d8e3ff:0x93ffffff,0x00ffffff,Shader.TileMode.CLAMP));
                c.drawRoundRect(b,r,r,p);
                p.setShader(new RadialGradient(b.right,b.bottom,b.height()*.95f,
                    dark?0x5775cbff:0x6ab3eaff,0x00ffffff,Shader.TileMode.CLAMP));
                c.drawRoundRect(b,r,r,p);
            }
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp*1.15f);
            p.setShader(new LinearGradient(b.left,b.top,b.left+dp*15,b.bottom,
                    new int[]{dark?0x70ffffff:0xffffffff,dark?0x17ffffff:0x57ffffff,
                        dark?0x14ffffff:0x3b9290d9,dark?0x38c6c1ff:0xb3ffffff},
                    new float[]{0,.28f,.81f,1},Shader.TileMode.CLAMP));
            c.drawRoundRect(b,r,r,p);
            p.setShader(null);
        }
        @Override public void setAlpha(int a){p.setAlpha(a);}
        @Override public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
    static final class Pills extends LinearLayout {

        final Glass lens;
        float leftEdge,rightEdge;
        ValueAnimator animator;
        Pills(Ui ui,int selected){
            super(ui.c);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);

            lens=new Glass(ui,22,true);
            leftEdge=rightEdge=selected;
        }
        void glide(int target){
            if(animator!=null)animator.cancel();
            float a=leftEdge,b=rightEdge;
            boolean right=target>(a+b)/2;
            if(a==target && b==target)return;
            animator=ValueAnimator.ofFloat(0,1);
            animator.setInterpolator(new LinearInterpolator());
            animator.setDuration(300);
            animator.addUpdateListener(v->{
                float t=(float)v.getAnimatedValue();
                float front=ease(t/.81f),back=ease((t-.16f)/.84f);
                leftEdge=a+(target-a)*(right?back:front);
                rightEdge=b+(target-b)*(right?front:back);
                invalidate();
            });
            animator.start();
        }
        float ease(float t){
            t=Math.min(1,Math.max(0,t));
            return t*t*(3-2*t);
        }
        @Override protected void dispatchDraw(Canvas c){
            float space=(getWidth()-getPaddingLeft()-getPaddingRight())/(float)Math.max(1,getChildCount());
            float x=getPaddingLeft()+space*leftEdge;
            float end=getPaddingLeft()+space*(1+rightEdge);
            if(getLayoutDirection()==LAYOUT_DIRECTION_RTL){
                float tmp=x;x=getWidth()-end;end=getWidth()-tmp;
            }
            lens.setBounds(Math.round(x),getPaddingTop(),Math.round(end),getHeight()-getPaddingBottom());
            lens.draw(c);
            super.dispatchDraw(c);
        }
        @Override protected void onDetachedFromWindow(){
            if(animator!=null)animator.cancel();
            super.onDetachedFromWindow();
        }
    }

    // Both windows use the same screen-space origin and radius.
    static final class Wipe extends View {
        final Bitmap previous;
        final Path hole=new Path();
        final float x,y;
        float radius;
        Wipe(View old,int screenX,int screenY,Ui ui,boolean panel){
            super(old.getContext());
            int[] pos=new int[2];
            old.getLocationOnScreen(pos);
            x=screenX-pos[0]; y=screenY-pos[1];
            previous=Bitmap.createBitmap(old.getWidth(),old.getHeight(),Bitmap.Config.ARGB_8888);
            Canvas surface=new Canvas(previous);
            if(panel){
                Paint base=new Paint(Paint.ANTI_ALIAS_FLAG);
                base.setColor(ui.bg);
                surface.drawRoundRect(0,0,old.getWidth(),old.getHeight(),ui.d(28),ui.d(28),base);
            }
            old.draw(surface);
            layout(0,0,old.getWidth(),old.getHeight());
        }
        @Override protected void onDraw(Canvas c){
            int save=c.save();
            hole.reset();
            hole.addCircle(x,y,radius,Path.Direction.CW);
            c.clipOutPath(hole);
            c.drawBitmap(previous,0,0,null);
            c.restoreToCount(save);
        }
        void show(ViewGroup host,float reach){
            host.getOverlay().add(this);
            ValueAnimator reveal=ValueAnimator.ofFloat(0,reach);
            reveal.setDuration(530);
            reveal.setInterpolator(new android.view.animation.PathInterpolator(.33f,0,.25f,1));
            reveal.addUpdateListener(v->{radius=(float)v.getAnimatedValue();invalidate();});
            reveal.addListener(new AnimatorListenerAdapter(){
                @Override public void onAnimationEnd(Animator animation){host.getOverlay().remove(Wipe.this);}
            });
            reveal.start();
        }
    }
}
