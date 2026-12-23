package com.tempclock.app;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.hardware.*;
import android.view.View;
import java.time.LocalTime;

final class LiveMark extends View implements SensorEventListener {
    final AdaptiveIconDrawable icon;
    final LayerDrawable hands;
    final SensorManager sensors;
    final Paint gloss=new Paint(Paint.ANTI_ALIAS_FLAG);
    final Matrix offset=new Matrix();
    float tilt;
    final Runnable tick=new Runnable(){
        public void run(){
            LocalTime t=LocalTime.now();
            hands.getDrawable(1).setLevel(((t.getHour()+2)%12)*60+t.getMinute());
            hands.getDrawable(2).setLevel((t.getMinute()+50)%60);
            invalidate();
            postDelayed(this,60000-System.currentTimeMillis()%60000);
        }
    };
    LiveMark(Context context){
        super(context);
        icon=(AdaptiveIconDrawable)context.getDrawable(context.getApplicationInfo().icon).mutate();
        hands=(LayerDrawable)icon.getForeground();
        sensors=(SensorManager)context.getSystemService(Context.SENSOR_SERVICE);
        setOnClickListener(v->animate().rotationY(-24).scaleX(.92f).setDuration(130)
            .withEndAction(()->animate().rotationY(0).scaleX(1).setDuration(260).start()).start());
        setContentDescription("Pixel Clock · Tilt clock face");
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        icon.setBounds(0,0,w,h);
        gloss.setShader(new LinearGradient(0,0,w,h,new int[]{0,0x45ffffff,0},
                new float[]{.18f,.36f,.53f},Shader.TileMode.CLAMP));
    }
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();tick.run();}
    @Override protected void onDetachedFromWindow(){
        sensors.unregisterListener(this);
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }
    @Override public void onWindowFocusChanged(boolean focus){
        super.onWindowFocusChanged(focus);
        sensors.unregisterListener(this);
        if(focus&&android.animation.ValueAnimator.areAnimatorsEnabled()){
            Sensor sensor=sensors.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR);
            if(sensor!=null)sensors.registerListener(this,sensor,SensorManager.SENSOR_DELAY_UI);
        }
    }
    public void onSensorChanged(SensorEvent e){
        if(!getGlobalVisibleRect(bounds))return;
        float next=Math.max(-.5f,Math.min(.5f,e.values[1]*1.6f));
        if(Math.abs(next-tilt)<.009f)return;
        tilt=next;
        invalidate();
    }
    final Rect bounds=new Rect();
    public void onAccuracyChanged(Sensor s,int accuracy){}
    @Override protected void onDraw(Canvas c){
        icon.draw(c);
        offset.setTranslate(tilt*getWidth(),0);
        gloss.getShader().setLocalMatrix(offset);
        c.drawPath(icon.getIconMask(),gloss);
    }
}
