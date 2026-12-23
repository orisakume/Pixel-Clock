package com.tempclock.app;

import android.app.*;
import android.content.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import java.util.*;

public final class RingService extends Service {
    static final int NOTIFICATION_ID=4071;
    static volatile RingData current;
    static final class RingData { String kind,id,label;Store.Alarm alarm;RingData(String kind,String id,String label,Store.Alarm alarm){this.kind=kind;this.id=id;this.label=label;this.alarm=alarm;} boolean timer(){return Scheduler.TIMER.equals(kind);}boolean demo(){return Scheduler.DEMO.equals(kind);}boolean canSnooze(){return !timer()&&!demo()&&alarm.snooze&&alarm.snoozeCount<alarm.snoozeLimit;}}
    final ArrayDeque<RingData> queue=new ArrayDeque<>();
    final Handler handler=new Handler(Looper.getMainLooper());
    final Runnable expire=()->complete(false);
    MediaPlayer player; Vibrator vibrator; PowerManager.WakeLock wakeLock;
    AudioManager audioManager; AudioFocusRequest focus;
    Runnable rampTask;
    static void channels(Context c){
        NotificationManager m=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
        NotificationChannel ring=new NotificationChannel("ring","Alarm and timer ringing",NotificationManager.IMPORTANCE_HIGH);ring.setDescription("Full-screen and lock-screen alarm controls");ring.setSound(null,null);ring.enableVibration(false);ring.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);m.createNotificationChannel(ring);
        NotificationChannel pre=new NotificationChannel("reminder","Upcoming alarms",NotificationManager.IMPORTANCE_DEFAULT);m.createNotificationChannel(pre);
    }
    @Override public void onCreate(){super.onCreate();channels(this);}
    @Override public IBinder onBind(Intent i){return null;}
    @Override public int onStartCommand(Intent i,int flags,int startId){
        if(i==null)return START_NOT_STICKY;String kind=i.getAction(),id=i.getStringExtra("id");if(kind==null)return START_NOT_STICKY;
        if(Scheduler.STOP.equals(kind)||Scheduler.SNOOZE.equals(kind)){if(current!=null&&current.id.equals(id))complete(Scheduler.SNOOZE.equals(kind));else if(current==null)stopSelf();return START_NOT_STICKY;}
        Store s=new Store(this);RingData data=null;
        if(Scheduler.TIMER.equals(kind)){Store.Timer t=s.timer(id);if(t!=null){Store.Alarm a=new Store.Alarm();a.gradual=false;a.snooze=false;a.duration=5;a.volume=s.defaultVolume();data=new RingData(kind,id,t.label,a);}}
        else if(Scheduler.DEMO.equals(kind)){Store.Alarm a=s.alarm(id);if(a==null)a=new Store.Alarm();a=a.copy();s.applyTone(a);a.gradual=s.gradual();a.ramp=s.ramp();a.volume=s.defaultVolume();a.duration=Math.min(a.duration,1);a.snoozeCount=0;data=new RingData(kind,"demo","Alarm preview",a);}
        else{Store.Alarm a=s.alarm(id);if(a!=null&&a.enabled)data=new RingData(kind,id,a.label,a);}
        if(data==null){if(current==null)stopSelf();return START_NOT_STICKY;}
        if(current!=null){if(!current.id.equals(data.id))queue.add(data);return START_NOT_STICKY;}
        begin(data);return START_NOT_STICKY;
    }
    void begin(RingData data){current=data;
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,RingActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b=new Notification.Builder(this,"ring").setSmallIcon(R.drawable.ic_notify).setContentTitle(data.timer()?"Timer complete":data.demo()?"Alarm preview":"Alarm ringing").setContentText(data.label).setCategory(Notification.CATEGORY_ALARM).setVisibility(Notification.VISIBILITY_PUBLIC).setOngoing(true).setPriority(Notification.PRIORITY_MAX).setContentIntent(open).setFullScreenIntent(open,true).addAction(new Notification.Action.Builder(null,"Stop",Scheduler.event(this,Scheduler.STOP,data.id,0)).build());
        if(data.canSnooze())b.addAction(new Notification.Action.Builder(null,"Snooze "+data.alarm.snoozeMin+" min",Scheduler.event(this,Scheduler.SNOOZE,data.id,0)).build());
        startForeground(NOTIFICATION_ID,b.build());
        try{PowerManager pm=(PowerManager)getSystemService(POWER_SERVICE);wakeLock=pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"tempclock:ring");wakeLock.acquire(data.alarm.duration*60000L+10000);}catch(Exception ignored){}
        startSound(data.alarm);if(data.alarm.vibrate)try{vibrator=(Vibrator)getSystemService(VIBRATOR_SERVICE);if(vibrator.hasVibrator())vibrator.vibrate(VibrationEffect.createWaveform(new long[]{0,500,300,500,700},0),new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());}catch(Exception ignored){}
        handler.postDelayed(expire,Math.max(1,data.alarm.duration)*60000L);
    }
    void startSound(Store.Alarm a){
        if(a.silent||a.volume==0)return;
        AudioAttributes attrs=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
        audioManager=(AudioManager)getSystemService(AUDIO_SERVICE);
        try{focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(attrs).setOnAudioFocusChangeListener(f->{}).build();audioManager.requestAudioFocus(focus);}catch(Exception ignored){}
        Uri uri=a.tone.isEmpty()?RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM):Uri.parse(a.tone);
        try{prepare(uri,attrs);}catch(Exception e){releasePlayer();try{prepare(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),attrs);}catch(Exception ignored){releasePlayer();}}
        if(player==null)return;float target=a.volume/100f;float initial=a.gradual?target*.04f:target;
        try{player.setVolume(initial,initial);player.start();}catch(Exception ignored){releasePlayer();return;}
        if(a.gradual){long start=SystemClock.elapsedRealtime();rampTask=new Runnable(){public void run(){if(player==null)return;float f=Math.min(1,(SystemClock.elapsedRealtime()-start)/Math.max(1000f,a.ramp*1000f));float v=initial+(target-initial)*f;try{player.setVolume(v,v);}catch(Exception ignored){}if(f<1)handler.postDelayed(this,200);}};handler.post(rampTask);}
    }
    void prepare(Uri uri,AudioAttributes attrs)throws Exception{player=new MediaPlayer();player.setAudioAttributes(attrs);player.setDataSource(this,uri);player.setLooping(true);player.prepare();}
    void releasePlayer(){if(player!=null){try{player.stop();}catch(Exception ignored){}player.release();player=null;}}
    void clearSound(){handler.removeCallbacks(expire);if(rampTask!=null)handler.removeCallbacks(rampTask);releasePlayer();if(vibrator!=null)vibrator.cancel();if(audioManager!=null&&focus!=null)audioManager.abandonAudioFocusRequest(focus);if(wakeLock!=null&&wakeLock.isHeld())wakeLock.release();}
    void complete(boolean snooze){RingData data=current;if(data==null)return;clearSound();current=null;if(!data.timer()&&!data.demo())Scheduler.finishAlarm(this,new Store(this).alarm(data.id),snooze);if(!queue.isEmpty())begin(queue.remove());else{stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();} }
    @Override public void onDestroy(){clearSound();current=null;super.onDestroy();}
}
