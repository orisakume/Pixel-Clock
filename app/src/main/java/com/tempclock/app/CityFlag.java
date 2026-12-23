package com.tempclock.app;

import android.icu.util.TimeZone;
import java.util.HashMap;

final class CityFlag {
    private static final HashMap<String,String> flags=new HashMap<>();
    static String label(String name,String zone){
        return name+flags.computeIfAbsent(zone,CityFlag::suffix);
    }
    private static String suffix(String zone){
        try{
            String id=TimeZone.getCanonicalID(zone);
            String country=id==null?null:TimeZone.getRegion(id);
            if(country==null||country.length()!=2)return "";
            StringBuilder result=new StringBuilder("  ");
            for(char letter:country.toCharArray())result.appendCodePoint(0x1f1e6+letter-'A');
            return result.toString();
        }catch(IllegalArgumentException e){
            return "";
        }
    }
}
