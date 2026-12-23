package com.tempclock.app;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

final class Scheduler {
    static final String ALARM="alarm", PRE="pre", TIMER="timer", STOP="stop", SNOOZE="snooze", SKIP="skip", DEMO="demo";
    static AlarmManager manager(Context c){return (AlarmManager)c.getSystemService(Context.ALARM_SERVICE);}
    static boolean exact(Context c){return Build.VERSION.SDK_INT<31||manager(c).canScheduleExactAlarms();}
    static PendingIntent event(Context c,String type,String id,long at){
        Intent i=new Intent(c,AlarmReceiver.class).setAction(type).setData(Uri.parse("tempclock://event/"+type+"/"+id)).putExtra("id",id).putExtra("at",at);
        return PendingIntent.getBroadcast(c,0,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    static PendingIntent open(Context c){return PendingIntent.getActivity(c,0,new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
    static void cancelAlarm(Context c,String id){c.getSystemService(NotificationManager.class).cancel(id.hashCode());manager(c).cancel(event(c,ALARM,id,0));manager(c).cancel(event(c,PRE,id,0));}
    static void cancelTimer(Context c,String id){manager(c).cancel(event(c,TIMER,id,0));}
    static boolean alarm(Context c,Store.Alarm a){cancelAlarm(c,a.id);a.scheduled=a.next(System.currentTimeMillis());new Store(c).put(a);if(!a.enabled||a.scheduled<=0)return true;if(!exact(c))return false;try{
        manager(c).setAlarmClock(new AlarmManager.AlarmClockInfo(a.scheduled,open(c)),event(c,ALARM,a.id,a.scheduled));
        long preAt=a.scheduled-a.pre*60000L;
        if(a.pre>0&&a.snoozedUntil==0&&!a.skip&&a.scheduled>System.currentTimeMillis()+1500)manager(c).setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,Math.max(preAt,System.currentTimeMillis()+100),event(c,PRE,a.id,a.scheduled));
        return true;
    }catch(SecurityException e){return false;}}
    static boolean timer(Context c,Store.Timer t){cancelTimer(c,t.id);new Store(c).put(t);if(t.end<=0)return true;if(!exact(c))return false;try{manager(c).setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,Math.max(System.currentTimeMillis()+100,t.end),event(c,TIMER,t.id,t.end));return true;}catch(SecurityException e){return false;}}
    static void restore(Context c){Store s=new Store(c);for(Store.Alarm a:s.alarms())if(a.enabled&&(RingService.current==null||!a.id.equals(RingService.current.id)))alarm(c,a);for(Store.Timer t:s.timers())if(t.end>0)timer(c,t);}
    static void requestExact(Activity a){if(Build.VERSION.SDK_INT>=31&&!exact(a))try{a.startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+a.getPackageName())));}catch(Exception ignored){}}
    static void finishAlarm(Context c,Store.Alarm a,boolean snooze){if(a==null)return;
        if(snooze&&a.snooze&&a.snoozeCount<a.snoozeLimit){a.enabled=true;a.snoozedUntil=System.currentTimeMillis()+a.snoozeMin*60000L;a.snoozeCount++;}
        else{a.snoozedUntil=0;a.snoozeCount=0;if(a.days==0)a.enabled=false;}
        alarm(c,a);
    }
}
