package com.tempclock.app;
import java.time.*;
import java.util.Locale;

final class ClockMath {
    private ClockMath() {}
    static long nextAlarm(long now, ZoneId zone, int hour, int minute, int days, boolean enabled, long snoozedUntil) {
        if(!enabled) return 0;
        if(snoozedUntil>now) return snoozedUntil;
        if(snoozedUntil>0) return now+1000;
        LocalDate today=Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
        for(int i=0;i<=7;i++){
            LocalDate day=today.plusDays(i);
            if(days!=0&&(days&(1<<(day.getDayOfWeek().getValue()%7)))==0)continue;
            long at=day.atTime(hour,minute).atZone(zone).toInstant().toEpochMilli();
            if(at>now)return at;
        }
        return 0;
    }
    static long remaining(long end,long paused,long now){return end>0?Math.max(0,end-now):Math.max(0,paused);}
    static String duration(long ms){long sec=Math.max(0,(ms+999)/1000);return String.format(Locale.US,"%02d:%02d:%02d",sec/3600,(sec/60)%60,sec%60);}
    static String stopwatch(long ms){long sec=ms/1000;return String.format(Locale.US,"%02d:%02d:%02d.%02d",sec/3600,(sec/60)%60,sec%60,ms%1000/10);}
}
