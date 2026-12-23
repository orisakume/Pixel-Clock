package com.tempclock.app;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.net.Uri;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.concurrent.*;

public final class WeatherJob extends JobService {
    private static final int JOB=8672;
    private static final int[] WIDGETS={18,19,23,24,25};
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("weather",MODE_PRIVATE);}
    static boolean enabled(Context c){return prefs(c).contains("place");}
    private static boolean placed(Context c){
        for(int i:WIDGETS)if(ClockWidgets.installed(c,i).length>0)return true;
        return false;
    }
    static void schedule(Context c){
        JobScheduler scheduler=c.getSystemService(JobScheduler.class);
        if(scheduler==null)return;
        if(!enabled(c)||!placed(c)){scheduler.cancel(JOB);return;}
        if(scheduler.getPendingJob(JOB)==null){
            scheduler.schedule(new JobInfo.Builder(JOB,new ComponentName(c,WeatherJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(3600000L).setPersisted(true).build());
        }
    }
    static String summary(Context c){
        if(!enabled(c))return "Weather";
        SharedPreferences p=prefs(c);
        if(System.currentTimeMillis()-p.getLong("updated",0)>10800000L)return "Refresh";
        return p.getString("detail","Refresh");
    }
    static void ask(Activity a,Runnable changed){
        SharedPreferences p=prefs(a);
        EditText city=new EditText(a);
        city.setSingleLine();
        city.setHint("City name");
        city.setText(p.getString("query",""));
        city.setSelectAllOnFocus(true);
        LinearLayout box=new LinearLayout(a);
        int edge=(int)(a.getResources().getDisplayMetrics().density*23);
        box.setPadding(edge,0,edge,0);
        box.addView(city,new LinearLayout.LayoutParams(-1,-2));
        String current=enabled(a)?p.getString("place","")+" · "+summary(a)+"\n\n":"";
        AlertDialog.Builder dialog=new AlertDialog.Builder(a).setTitle("Weather access")
                .setMessage(current+"Allow Pixel Clock to use the internet for weather? Open-Meteo receives the city you enter and its coordinates. Updates run about hourly while a weather widget is on your home screen. No GPS access.")
                .setView(box).setNegativeButton("Cancel",null)
                .setPositiveButton("Allow & search",(d,w)->{
                    String q=city.getText().toString().trim();
                    if(q.length()<2){toast(a,"Enter a city name");return;}
                    search(a,q,changed);
                });
        if(enabled(a))dialog.setNeutralButton("Turn off",(d,w)->{
            p.edit().clear().apply();
            schedule(a);
            ClockWidgets.refresh(a,WIDGETS);
            changed.run();
        });
        dialog.show();
    }
    private static void toast(Context c,String message){Toast.makeText(c,message,Toast.LENGTH_SHORT).show();}
    private static void search(Activity a,String query,Runnable changed){
        toast(a,"Finding cities…");
        IO.execute(()->{
            try{
                JSONArray hits=get("https://geocoding-api.open-meteo.com/v1/search?count=6&name="+Uri.encode(query)).optJSONArray("results");
                if(hits==null||hits.length()==0)throw new IllegalArgumentException();
                String[] labels=new String[hits.length()],coords=new String[hits.length()];
                for(int i=0;i<hits.length();i++){
                    JSONObject city=hits.getJSONObject(i);
                    labels[i]=city.getString("name")+", "+city.optString("admin1",city.optString("country"))+" · "+city.optString("country_code");
                    coords[i]="latitude="+city.getDouble("latitude")+"&longitude="+city.getDouble("longitude");
                }
                a.runOnUiThread(()->{
                    if(a.isDestroyed()||a.isFinishing())return;
                    new AlertDialog.Builder(a).setTitle("Select weather city").setItems(labels,(d,i)->{
                        prefs(a).edit().clear().putString("query",query).putString("place",labels[i])
                            .putString("coords",coords[i]).apply();
                        IO.execute(()->{
                            boolean ok=update(a.getApplicationContext());
                            a.runOnUiThread(()->{
                                schedule(a);
                                if(a.isDestroyed()||a.isFinishing())return;
                                changed.run();
                                toast(a,ok?labels[i]+" · "+summary(a):"Weather unavailable. Try Weather settings again.");
                            });
                        });
                    }).setNegativeButton("Cancel",null).show();
                });
            }catch(Exception e){
                a.runOnUiThread(()->toast(a,e instanceof IllegalArgumentException?"City not found":"Could not reach Open-Meteo"));
            }
        });
    }
    private static JSONObject get(String address)throws Exception{
        HttpURLConnection connection=(HttpURLConnection)new URL(address).openConnection();
        connection.setConnectTimeout(7000);
        connection.setReadTimeout(8000);
        connection.setInstanceFollowRedirects(false);
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(connection.getInputStream(),"UTF-8"))){
            StringBuilder json=new StringBuilder();
            for(String line;(line=reader.readLine())!=null;)json.append(line);
            return new JSONObject(json.toString());
        }finally{connection.disconnect();}
    }
    private static boolean update(Context c){
        SharedPreferences p=prefs(c);
        String coords=p.getString("coords",null);
        if(coords==null)return false;
        try{
            JSONObject now=get("https://api.open-meteo.com/v1/forecast?"+coords+"&current=temperature_2m,weather_code,is_day").getJSONObject("current");
            int code=now.getInt("weather_code");
            String glyph=code==0?(now.getInt("is_day")==1?"☀":"☾"):code<=2?"⛅":code<=48?"☁":code>=95?"⚡":(code>=71&&code<=77)||code==85||code==86?"❄":"☂";
            if(!coords.equals(p.getString("coords",null)))return false;
            p.edit().putLong("updated",System.currentTimeMillis()).putString("detail",glyph+" "+Math.round(now.getDouble("temperature_2m"))+"°C").apply();
            return true;
        }catch(Exception e){return false;}
        finally{ClockWidgets.refresh(c,WIDGETS);}
    }
    @Override public boolean onStartJob(JobParameters params){
        if(!enabled(this)||!placed(this)){schedule(this);return false;}
        IO.execute(()->{update(this);jobFinished(params,false);});
        return true;
    }
    @Override public boolean onStopJob(JobParameters params){return false;}
}
