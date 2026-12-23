package com.tempclock.app;
import java.time.*;
public final class ClockMathTest {
    static final ZoneId Z=ZoneId.of("Asia/Kolkata");
    static long at(int day,int hour,int min){return LocalDateTime.of(2026,12,day,hour,min).atZone(Z).toInstant().toEpochMilli();}
    static void same(long actual,long expected,String label){if(actual!=expected)throw new AssertionError(label+": "+actual+" != "+expected);}
    static void same(String actual,String expected,String label){if(!actual.equals(expected))throw new AssertionError(label+": "+actual+" != "+expected);}
    public static void main(String[] args){
        // Tue 22 Dec 2026. Repeat bit mask 62 represents Mon-Fri.
        same(ClockMath.nextAlarm(at(22,6,0),Z,7,0,62,true,0),at(22,7,0),"same day");
        same(ClockMath.nextAlarm(at(22,8,0),Z,7,0,62,true,0),at(23,7,0),"already passed");
        same(ClockMath.nextAlarm(at(25,8,0),Z,7,0,62,true,0),at(28,7,0),"skip weekend");
        same(ClockMath.nextAlarm(at(22,8,0),Z,7,0,65,true,0),at(26,7,0),"weekend only");
        same(ClockMath.nextAlarm(at(22,6,0),Z,7,0,0,false,0),0,"disabled");
        same(ClockMath.nextAlarm(at(22,6,0),Z,7,0,0,true,at(22,6,5)),at(22,6,5),"snooze");
        same(ClockMath.remaining(5000,10000,6000),0,"expired timer");
        same(ClockMath.remaining(5000,10000,4000),1000,"active timer");
        same(ClockMath.remaining(0,12345,4000),12345,"paused timer");
        same(ClockMath.duration(61001),"00:01:02","countdown ceil");
        same(ClockMath.stopwatch(3661234),"01:01:01.23","centiseconds");
        System.out.println("11 clock scheduling and time-format checks passed.");
    }
}
