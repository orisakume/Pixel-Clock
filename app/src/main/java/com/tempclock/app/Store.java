package com.tempclock.app;

import android.content.*;
import org.json.*;
import java.time.*;
import java.util.*;

final class Store {
    final SharedPreferences p;
    private final Context context;
    Store(Context c){context=c.getApplicationContext();p=c.getSharedPreferences("tempclock",Context.MODE_PRIVATE);}
    static final class Alarm {
        String id=UUID.randomUUID().toString(), label="Alarm", tone="", toneName="Default alarm";
        int hour=7, minute=0, days=0, volume=75, ramp=30, duration=5, snoozeMin=5, snoozeLimit=3, pre=10, snoozeCount=0;
        boolean enabled=true, gradual=true, vibrate=true, snooze=true, skip=false, silent=false;
        boolean useTone=true,useRise=true,useReminder=true;
        long snoozedUntil=0, scheduled=0;
        JSONObject json(){JSONObject o=new JSONObject();try{o.put("id",id).put("label",label).put("tone",tone).put("toneName",toneName).put("hour",hour).put("minute",minute).put("days",days).put("volume",volume).put("ramp",ramp).put("duration",duration).put("snoozeMin",snoozeMin).put("snoozeLimit",snoozeLimit).put("pre",pre).put("snoozeCount",snoozeCount).put("enabled",enabled).put("gradual",gradual).put("vibrate",vibrate).put("snooze",snooze).put("skip",skip).put("silent",silent).put("snoozedUntil",snoozedUntil).put("scheduled",scheduled).put("useTone",useTone).put("useRise",useRise).put("useReminder",useReminder);}catch(JSONException ignored){} return o;}
        static Alarm from(JSONObject o){Alarm a=new Alarm();a.id=o.optString("id",a.id);a.label=o.optString("label","Alarm");a.tone=o.optString("tone","");a.toneName=o.optString("toneName","Default alarm");a.hour=o.optInt("hour",7);a.minute=o.optInt("minute");a.days=o.optInt("days");a.volume=o.optInt("volume",75);a.ramp=o.optInt("ramp",30);a.duration=o.optInt("duration",5);a.snoozeMin=o.optInt("snoozeMin",5);a.snoozeLimit=o.optInt("snoozeLimit",3);a.pre=o.optInt("pre",10);a.snoozeCount=o.optInt("snoozeCount");a.enabled=o.optBoolean("enabled",true);a.gradual=o.optBoolean("gradual",true);a.vibrate=o.optBoolean("vibrate",true);a.snooze=o.optBoolean("snooze",true);a.skip=o.optBoolean("skip");a.silent=o.optBoolean("silent");a.snoozedUntil=o.optLong("snoozedUntil");a.scheduled=o.optLong("scheduled");
            a.useTone=o.optBoolean("useTone",a.tone.isEmpty()&&!a.silent);
            a.useRise=o.optBoolean("useRise",a.gradual&&a.ramp==30);
            a.useReminder=o.optBoolean("useReminder",a.pre==10);
            return a;}
        Alarm copy(){return from(json());}
        boolean dayMatches(LocalDate d){return days==0||(days&(1<<(d.getDayOfWeek().getValue()%7)))!=0;}
        long next(long now){return ClockMath.nextAlarm(now,ZoneId.systemDefault(),hour,minute,days,enabled,snoozedUntil);}
        String repeat(){if(days==0)return "Once";if(days==127)return "Every day";if(days==62)return "Weekdays";if(days==65)return "Weekends";String[] d={"Sun","Mon","Tue","Wed","Thu","Fri","Sat"};StringJoiner j=new StringJoiner(" · ");for(int i=1;i<=7;i++){int k=i%7;if((days&(1<<k))!=0)j.add(d[k]);}return j.toString();}
    }
    static final class Timer {
        String id=UUID.randomUUID().toString(),label="Timer";
        long total=60000,remaining=60000,end=0;
        long remaining(long now){return ClockMath.remaining(end,remaining,now);}
        JSONObject json(){JSONObject o=new JSONObject();try{o.put("id",id).put("label",label).put("total",total).put("remaining",remaining).put("end",end);}catch(JSONException ignored){}return o;}
        static Timer from(JSONObject o){Timer t=new Timer();t.id=o.optString("id",t.id);t.label=o.optString("label","Timer");t.total=o.optLong("total",60000);t.remaining=o.optLong("remaining",t.total);t.end=o.optLong("end");return t;}
    }
    ArrayList<Alarm> alarms(){ArrayList<Alarm> result=new ArrayList<>();try{JSONArray a=new JSONArray(p.getString("alarms","[]"));for(int i=0;i<a.length();i++){Alarm item=Alarm.from(a.getJSONObject(i));defaults(item);result.add(item);}}catch(Exception ignored){}return result;}
    void put(Alarm a){ArrayList<Alarm> list=alarms();list.removeIf(x->x.id.equals(a.id));list.add(a);writeAlarms(list);}
    void removeAlarm(String id){ArrayList<Alarm> list=alarms();list.removeIf(x->x.id.equals(id));writeAlarms(list);}
    void writeAlarms(List<Alarm> list){JSONArray j=new JSONArray();for(Alarm a:list)j.put(a.json());p.edit().putString("alarms",j.toString()).commit();ClockWidgets.refresh(context,27);}
    Alarm alarm(String id){for(Alarm a:alarms())if(a.id.equals(id))return a;return null;}
    ArrayList<Timer> timers(){ArrayList<Timer> result=new ArrayList<>();try{JSONArray a=new JSONArray(p.getString("timers","[]"));for(int i=0;i<a.length();i++)result.add(Timer.from(a.getJSONObject(i)));}catch(Exception ignored){}return result;}
    void put(Timer t){ArrayList<Timer> list=timers();list.removeIf(x->x.id.equals(t.id));list.add(t);writeTimers(list);}
    void removeTimer(String id){ArrayList<Timer> list=timers();list.removeIf(x->x.id.equals(id));writeTimers(list);}
    void writeTimers(List<Timer> list){JSONArray j=new JSONArray();for(Timer t:list)j.put(t.json());p.edit().putString("timers",j.toString()).commit();}
    Timer timer(String id){for(Timer t:timers())if(t.id.equals(id))return t;return null;}
    int duration(){return p.getInt("duration",5);}
    int reminder(){return p.getInt("reminder",10);}
    int ramp(){return p.getInt("riseSeconds",30);}
    boolean gradual(){return p.getBoolean("gradual",true);}
    boolean swipe(){return p.getBoolean("swipe",false);}
    void applyTone(Alarm a){
        a.tone=p.getString("alarmUri","");
        a.toneName=p.getString("alarmTitle","System alarm");
        a.silent=p.getBoolean("alarmSilent",false);
        a.useTone=true;
    }
    void defaults(Alarm a){
        a.duration=duration();
        if(a.useTone)applyTone(a);
        if(a.useRise){a.gradual=gradual();a.ramp=ramp();}
        if(a.useReminder)a.pre=reminder();
    }
    boolean dark(){return p.getBoolean("dark",false);}
    boolean twelve(){return p.getBoolean("twelve",true);}
    int defaultVolume(){return p.getInt("defaultVolume",75);}
    boolean analog(){return p.getBoolean("analog",true);}
    ArrayList<String> strings(String key,String def){ArrayList<String> r=new ArrayList<>();try{JSONArray a=new JSONArray(p.getString(key,def));for(int i=0;i<a.length();i++)r.add(a.getString(i));}catch(Exception ignored){}return r;}
    ArrayList<String> savedCities(){
        return strings("cities","[\"Europe/London\",\"America/New_York\",\"Asia/Tokyo\",\"Australia/Sydney\"]");
    }
    void strings(String key,List<String> list){
        p.edit().putString(key,new JSONArray(list).toString()).apply();
        if(key.equals("cities"))ClockWidgets.refreshAtlas(context);
    }
    void init(){if(p.getBoolean("initialized",false))return;Alarm a=new Alarm();a.label="Wake up";a.days=62;a.enabled=false;Alarm b=new Alarm();b.label="Weekend";b.hour=8;b.minute=30;b.days=65;b.enabled=false;writeAlarms(Arrays.asList(a,b));p.edit().putBoolean("initialized",true).apply();}
}
