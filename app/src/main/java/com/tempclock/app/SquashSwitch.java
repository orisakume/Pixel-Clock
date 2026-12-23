package com.tempclock.app;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Color;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.animation.LinearInterpolator;
import android.widget.CompoundButton;

/** Switch with independently moving thumb edges and a 48dp touch target. */
final class SquashSwitch extends CompoundButton {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Ui ui;
    private float left,right,down,origin;
    private boolean drag;
    private ValueAnimator slide;
    SquashSwitch(Ui ui,boolean checked,String label){
        super(ui.c);
        this.ui=ui;
        setButtonDrawable(null);
        setBackground(null);
        setPadding(0,0,0,0);
        setFocusable(true);
        setClickable(true);
        setContentDescription(label);
        super.setChecked(checked);
        left=right=checked?1:0;
    }
    @Override public CharSequence getAccessibilityClassName(){return "android.widget.Switch";}
    @Override protected void onMeasure(int w,int h){
        setMeasuredDimension(resolveSize(ui.d(56),w),resolveSize(ui.d(48),h));
    }
    private static float clamp(float t){return Math.max(0,Math.min(1,t));}
    private static float curve(float t){t=clamp(t);return t*t*(3-2*t);}
    @Override public void setChecked(boolean checked){
        boolean changed=checked!=isChecked();
        super.setChecked(checked);
        if(ui!=null&&changed)settle();
    }
    float[] position(){return new float[]{left,right};}
    void animateFrom(float[] previous){
        left=previous[0];right=previous[1];
        settle();
    }
    private void settle(){
        if(slide!=null)slide.cancel();
        float goal=isChecked()?1:0;
        float l=left,r=right;
        boolean forward=goal==1;
        slide=ValueAnimator.ofFloat(0,1);
        slide.setDuration(315);
        slide.setInterpolator(new LinearInterpolator());
        slide.addUpdateListener(anim->{
            float t=(float)anim.getAnimatedValue();
            float lead=curve(t/.74f),trail=curve((t-.23f)/.77f);
            left=l+(goal-l)*(forward?trail:lead);
            right=r+(goal-r)*(forward?lead:trail);
            invalidate();
        });
        slide.start();
    }
    @Override protected void onDraw(Canvas canvas){
        float unit=ui.c.getResources().getDisplayMetrics().density;
        float width=52*unit,height=30*unit,x=(getWidth()-width)/2,y=(getHeight()-height)/2;
        float phase=(left+right)/2;
        float stretch=right-left;
        canvas.save();
        if(getLayoutDirection()==LAYOUT_DIRECTION_RTL)canvas.scale(-1,1,getWidth()/2f,getHeight()/2f);
        paint.setColor(blend(ui.dark?0xff625f78:0xffaaa8c1,ui.dark?0xff9876f4:0xff7050cb,phase));
        canvas.drawRoundRect(x,y,x+width,y+height,height/2,height/2,paint);
        float margin=3*unit,travel=width-height;
        float squash=stretch*unit*2.7f;
        float l=x+margin+travel*left,r=x+height-margin+travel*right;
        float top=y+margin+squash,bottom=y+height-margin-squash;
        float radius=(bottom-top)/2;
        paint.setColor(0x260f0c35);
        canvas.drawRoundRect(l,top+unit,r,bottom+unit,radius,radius,paint);
        paint.setColor(Color.WHITE);
        canvas.drawRoundRect(l,top,r,bottom,radius,radius,paint);
        canvas.restore();
    }
    private int blend(int a,int b,float t){
        return Color.rgb(Math.round(Color.red(a)*(1-t)+Color.red(b)*t),
            Math.round(Color.green(a)*(1-t)+Color.green(b)*t),
            Math.round(Color.blue(a)*(1-t)+Color.blue(b)*t));
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        float dx=e.getX()-down;
        if(getLayoutDirection()==LAYOUT_DIRECTION_RTL)dx=-dx;
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                down=e.getX();origin=(left+right)/2;drag=false;break;
            case MotionEvent.ACTION_MOVE:
                if(!drag&&Math.abs(dx)>ViewConfiguration.get(getContext()).getScaledTouchSlop()){
                    drag=true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    if(slide!=null)slide.cancel();
                }
                if(drag){
                    float pos=clamp(origin+dx/ui.d(26));
                    float stretch=pos*(1-pos)*.55f;
                    left=pos-stretch;right=pos+stretch;invalidate();return true;
                }
                break;
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_UP:
                if(drag){
                    drag=false;setPressed(false);
                    if(e.getActionMasked()==MotionEvent.ACTION_UP&&((left+right)>1)!=isChecked())performClick();
                    else settle();
                    return true;
                }
        }
        return super.onTouchEvent(e);
    }
    @Override protected void onDetachedFromWindow(){
        if(slide!=null)slide.cancel();
        left=right=isChecked()?1:0;
        super.onDetachedFromWindow();
    }
}
