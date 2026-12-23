package com.tempclock.app;
import android.app.*;
import android.content.*;
import android.os.Build;

public final class AlarmReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent i){
        String type=i.getAction(),id=i.getStringExtra("id");if(type==null||id==null)return;
        Store s=new Store(c);long at=i.getLongExtra("at",0);
        if(Scheduler.STOP.equals(type)||Scheduler.SNOOZE.equals(type)){Intent command=new Intent(c,RingService.class).setAction(type).putExtra("id",id);try{c.startService(command);}catch(Exception ignored){}return;}
        if(Scheduler.SKIP.equals(type)){Store.Alarm a=s.alarm(id);if(a!=null&&a.enabled&&a.scheduled==at){if(a.days==0)a.enabled=false;else a.skip=true;Scheduler.alarm(c,a);}((NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(id.hashCode());return;}
        if(Scheduler.ALARM.equals(type)||Scheduler.PRE.equals(type)){
            Store.Alarm a=s.alarm(id);if(a==null||!a.enabled||a.scheduled!=at)return;
            if(Scheduler.PRE.equals(type)){if(!a.skip)remind(c,a);return;}
            if(a.skip){a.skip=false;a.snoozedUntil=0;a.snoozeCount=0;if(a.days==0)a.enabled=false;Scheduler.alarm(c,a);return;}
            ((NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(id.hashCode());
        }else if(Scheduler.TIMER.equals(type)){
            Store.Timer t=s.timer(id);if(t==null||t.end<=0||t.end!=at)return;Scheduler.cancelTimer(c,id);t.remaining=0;t.end=0;s.put(t);
        }else return;
        Intent ring=new Intent(c,RingService.class).setAction(type).putExtra("id",id);
        try{c.startForegroundService(ring);}catch(Exception e){RingService.channels(c);Notification n=new Notification.Builder(c,"ring").setSmallIcon(R.drawable.ic_notify).setContentTitle("Pixel Clock").setContentText("Alarm or timer is due. Open Pixel Clock.").setContentIntent(Scheduler.open(c)).setAutoCancel(true).build();try{((NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE)).notify(RingService.NOTIFICATION_ID,n);}catch(Exception ignored){}}
    }
    private void remind(Context c,Store.Alarm a){
        RingService.channels(c);Notification n=new Notification.Builder(c,"reminder").setSmallIcon(R.drawable.ic_notify).setContentTitle("Upcoming alarm").setContentText(a.label+" · "+Math.max(1,(a.scheduled-System.currentTimeMillis()+59999)/60000)+" min remaining").setContentIntent(Scheduler.open(c)).addAction(new Notification.Action.Builder(null,a.days==0?"Turn off":"Skip next",Scheduler.event(c,Scheduler.SKIP,a.id,a.scheduled)).build()).setAutoCancel(true).build();
        try{((NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE)).notify(a.id.hashCode(),n);}catch(SecurityException ignored){}
    }
}
