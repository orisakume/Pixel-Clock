package com.tempclock.app;
import android.app.Activity;
import android.os.*;
import android.content.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.time.format.DateTimeFormatter;

public final class RingActivity extends Activity {
    Ui ui; TextView time; Ui.Dial dial; String showing=""; Handler h=new Handler(Looper.getMainLooper());
    final Runnable tick=new Runnable(){public void run(){RingService.RingData data=RingService.current;if(data==null){if(!showing.isEmpty())finish();else h.postDelayed(this,200);return;}if(!showing.equals(data.id))show(data);LocalTime t=LocalTime.now();dial.time(t.getHour(),t.getMinute(),t.getSecond(),true);if(!data.timer())time.setText(Ui.formatTime(t.getHour(),t.getMinute(),new Store(RingActivity.this).twelve()));h.postDelayed(this,200);}};
    @Override public void onCreate(Bundle b){super.onCreate(b);if(Build.VERSION.SDK_INT>=27){setShowWhenLocked(true);setTurnScreenOn(true);}else getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED|WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);ui=new Ui(this,new Store(this).dark());getWindow().setStatusBarColor(ui.bg);getWindow().setNavigationBarColor(ui.bg);getWindow().getDecorView().setSystemUiVisibility(ui.dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);LinearLayout blank=ui.col();blank.setGravity(Gravity.CENTER);blank.setBackgroundColor(ui.bg);blank.addView(ui.title("Pixel Clock",24));setContentView(blank);h.post(tick);h.postDelayed(()->{if(RingService.current==null)finish();},3000);}
    void show(RingService.RingData d){showing=d.id;LinearLayout l=ui.col();l.setPadding(ui.d(26),ui.d(24),ui.d(26),ui.d(24));l.setGravity(Gravity.CENTER);l.setBackgroundColor(ui.bg);TextView status=ui.caption(d.timer()?"TIMER COMPLETE":d.demo()?"ALARM PREVIEW":"ALARM RINGING");status.setTextColor(ui.accent);status.setLetterSpacing(.12f);status.setGravity(Gravity.CENTER);l.addView(status);ui.gap(l,24);dial=ui.new Dial(205);l.addView(dial,new LinearLayout.LayoutParams(ui.d(205),ui.d(205)));ui.gap(l,25);time=ui.title(d.timer()?"00:00":"--:--",52);time.setGravity(Gravity.CENTER);l.addView(time);ui.gap(l,10);TextView caption=ui.title(d.label,22);caption.setGravity(Gravity.CENTER);l.addView(caption);ui.gap(l,9);TextView date=ui.caption(LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, MMMM d")));date.setGravity(Gravity.CENTER);l.addView(date);ui.gap(l,28);if(d.canSnooze()){l.addView(ui.button("Snooze · "+d.alarm.snoozeMin+" min",false,()->command(Scheduler.SNOOZE)),new LinearLayout.LayoutParams(-1,ui.d(65)));ui.gap(l,10);}l.addView(d.timer()?ui.button("Dismiss",true,()->command(Scheduler.STOP)):stopControl(ui,new Store(this).swipe(),()->command(Scheduler.STOP)),new LinearLayout.LayoutParams(-1,ui.d(65)));setContentView(l);}
    static View stopControl(Ui ui,boolean swipe,Runnable stop){
        if(!swipe)return ui.button("Stop alarm",true,stop);
        FrameLayout rail=new FrameLayout(ui.c);
        rail.setBackground(ui.shape(ui.dark?0xff443960:0xffded6ff,34));
        TextView hint=ui.text("Swipe to stop",17,ui.ink,true);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(ui.d(34),0,0,0);
        rail.addView(hint,new FrameLayout.LayoutParams(-1,-1));
        TextView knob=ui.text("→",28,android.graphics.Color.WHITE,true);
        knob.setBackground(ui.shape(0xff6449b6,30));
        knob.setGravity(Gravity.CENTER);
        knob.setContentDescription("Swipe right to stop alarm");
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(ui.d(55),ui.d(55),Gravity.LEFT|Gravity.CENTER_VERTICAL);
        lp.leftMargin=ui.d(5);
        rail.addView(knob,lp);
        knob.setFocusable(true);
        knob.setOnClickListener(v->stop.run());
        knob.setOnTouchListener(new View.OnTouchListener(){
            float start;
            public boolean onTouch(View v,MotionEvent e){
                int action=e.getActionMasked();
                if(action==MotionEvent.ACTION_DOWN){
                    v.getParent().requestDisallowInterceptTouchEvent(true);
                    v.animate().cancel();
                    start=e.getRawX()-v.getTranslationX();
                    return true;
                }
                float max=Math.max(1,rail.getWidth()-v.getWidth()-ui.d(10));
                float x=Math.min(max,Math.max(0,e.getRawX()-start));
                if(action==MotionEvent.ACTION_MOVE){
                    v.setTranslationX(x);
                    hint.setAlpha(Math.max(0,1-x/max*2));
                }else if(action==MotionEvent.ACTION_UP&&x>=max*.78f){
                    v.setTranslationX(max);
                    v.performClick();
                }else{
                    v.animate().translationX(0).setDuration(170).start();
                    hint.setAlpha(1);
                }
                return true;
            }
        });
        return rail;
    }
    void command(String action){RingService.RingData d=RingService.current;if(d==null){finish();return;}startService(new Intent(this,RingService.class).setAction(action).putExtra("id",d.id));}
    @Override public void onBackPressed(){super.onBackPressed();}
    @Override protected void onDestroy(){h.removeCallbacksAndMessages(null);super.onDestroy();}
}
