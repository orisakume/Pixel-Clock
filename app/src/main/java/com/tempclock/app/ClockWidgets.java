package com.tempclock.app;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;

public abstract class ClockWidgets extends AppWidgetProvider {
    public static final class Porcelain extends ClockWidgets {}
    public static final class Midnight extends ClockWidgets {}
    public static final class Prism extends ClockWidgets {}
    public static final class Hex extends ClockWidgets {}
    public static final class Orbit extends ClockWidgets {}
    public static final class Pebble extends ClockWidgets {}
    public static final class Ember extends ClockWidgets {}
    public static final class Stack extends ClockWidgets {}
    public static final class Mist extends ClockWidgets {}
    public static final class Serif extends ClockWidgets {}
    public static final class Dots extends ClockWidgets {}
    public static final class London extends ClockWidgets {}
    public static final class Matrix extends ClockWidgets {}
    public static final class Daybreak extends ClockWidgets {}
    public static final class Atlas extends ClockWidgets {}

    public static final class Flip extends ClockWidgets {}
    public static final class Meridian extends ClockWidgets {}
    public static final class Eclipse extends ClockWidgets {}

    private static final Class<?>[] TYPES={Porcelain.class,Midnight.class,Prism.class,Hex.class,Orbit.class,Pebble.class,Ember.class,Stack.class,Mist.class,Serif.class,Dots.class,London.class,Matrix.class,Daybreak.class,Atlas.class,Flip.class,Meridian.class,Eclipse.class};
    private static final int[] LAYOUTS={R.layout.widget_porcelain,R.layout.widget_midnight,R.layout.widget_prism,R.layout.widget_hex,R.layout.widget_orbit,R.layout.widget_pebble,R.layout.widget_ember,R.layout.widget_stack,R.layout.widget_mist,R.layout.widget_serif,R.layout.widget_dots,R.layout.widget_london,R.layout.widget_matrix,R.layout.widget_daybreak,R.layout.widget_atlas,R.layout.widget_flip,R.layout.widget_meridian,R.layout.widget_eclipse};
    private static final int[] NAMES={R.string.widget_porcelain,R.string.widget_midnight,R.string.widget_prism,R.string.widget_hex,R.string.widget_orbit,R.string.widget_pebble,R.string.widget_ember,R.string.widget_stack,R.string.widget_mist,R.string.widget_serif,R.string.widget_dots,R.string.widget_london,R.string.widget_matrix,R.string.widget_daybreak,R.string.widget_atlas,R.string.widget_flip,R.string.widget_meridian,R.string.widget_eclipse};

    private static final int ATLAS=14;
    private static final int[] SIZE_IDS={R.id.size_0,R.id.size_1,R.id.size_2,R.id.size_3};
    private static final int[][] SIZES={
        {},{},{},{},{},{},{36,36,12},{43,43},{12,34,11},{39,13},{41,41},{12,33},
        {47,13,12},{13,44,44},{},{42,42},{10,22,10,22},{17,22}
    };
    private static final int[] ROWS={R.id.city_row_0,R.id.city_row_1,R.id.city_row_2,R.id.city_row_3};
    private static final int[] LABELS={R.id.city_name_0,R.id.city_name_1,R.id.city_name_2,R.id.city_name_3};
    private static final int[] TIMES={R.id.city_time_0,R.id.city_time_1,R.id.city_time_2,R.id.city_time_3};
    private static final String NEXT="com.tempclock.app.ATLAS_NEXT";

    @Override public void onUpdate(Context context,AppWidgetManager manager,int[] ids){
        for(int i=0;i<TYPES.length;i++)if(TYPES[i]==getClass()){
            for(int id:ids)resize(context,manager,id,i,manager.getAppWidgetOptions(id));
        }
    }
    @Override public void onAppWidgetOptionsChanged(Context c,AppWidgetManager m,int id,android.os.Bundle options){
        for(int i=0;i<TYPES.length;i++)if(TYPES[i]==getClass())resize(c,m,id,i,options);
    }
    private static void resize(Context c,AppWidgetManager m,int id,int index,android.os.Bundle options){
        if(android.os.Build.VERSION.SDK_INT>=31&&Modern.apply(c,m,id,index,options))return;
        int width=options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,index<12?130:245);
        int height=options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT,index==ATLAS||index<12?130:80);
        int landscapeWidth=options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH,width);
        int landscapeHeight=options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,height);
        m.updateAppWidget(id,new RemoteViews(
                build(c,id,index,landscapeWidth,landscapeHeight),build(c,id,index,width,height)));
    }
    private static final class Modern {
        static boolean apply(Context c,AppWidgetManager manager,int id,int index,android.os.Bundle options){
            java.util.ArrayList<android.util.SizeF> sizes=options.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES);
            if(sizes==null||sizes.isEmpty()||sizes.size()>16)return false;
            java.util.Map<android.util.SizeF,RemoteViews> layouts=new java.util.HashMap<>();
            for(android.util.SizeF size:sizes){
                layouts.put(size,build(c,id,index,(int)size.getWidth(),(int)size.getHeight()));
            }
            manager.updateAppWidget(id,new RemoteViews(layouts));
            return true;
        }
    }
    static void refreshAtlas(Context c){
        AppWidgetManager manager=AppWidgetManager.getInstance(c);
        if(manager==null)return;
        int[] ids=manager.getAppWidgetIds(new ComponentName(c,Atlas.class));
        new Atlas().onUpdate(c,manager,ids);
    }
    @Override public void onReceive(Context c,Intent intent){
        if(!NEXT.equals(intent.getAction())){super.onReceive(c,intent);return;}
        int id=intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,-1);
        if(id<0)return;
        android.content.SharedPreferences p=new Store(c).p;
        String key="atlasPage"+id;
        p.edit().putInt(key,p.getInt(key,0)+1).apply();
        onUpdate(c,AppWidgetManager.getInstance(c),new int[]{id});
    }
    @Override public void onDeleted(Context c,int[] ids){
        if(getClass()!=Atlas.class)return;
        android.content.SharedPreferences.Editor edit=new Store(c).p.edit();
        for(int id:ids)edit.remove("atlasPage"+id);
        edit.apply();
    }
    static RemoteViews build(Context c,int id,int index,int w,int h){
        RemoteViews views=new RemoteViews(c.getPackageName(),LAYOUTS[index]);
        if(id>=0){
            Intent launch=new Intent(c,MainActivity.class).setAction(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            views.setOnClickPendingIntent(R.id.widget_clock,PendingIntent.getActivity(c,0,launch,
                    PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
        }
        if(index==ATLAS){
            bindAtlas(c,id,views,w,h);
        }else{
            float scale=index<12?Math.min(w/120f,h/116f):Math.min(w/234f,h/82f);
            scale=Math.max(.38f,Math.min(scale,3.5f));
            for(int j=0;j<SIZES[index].length;j++){
                views.setTextViewTextSize(SIZE_IDS[j],android.util.TypedValue.COMPLEX_UNIT_DIP,SIZES[index][j]*scale);
            }
        }
        return views;
    }
    static void bindAtlas(Context c,int id,RemoteViews views,int w,int h){
        Store store=new Store(c);
        java.util.ArrayList<String> cities=store.savedCities();
        if(cities.isEmpty())cities.add("Local|"+java.time.ZoneId.systemDefault().getId());
        boolean map=w>=235;
        int perPage=Math.min(4,Math.max(1,(h-10)/24));
        boolean compactPages=!map&&cities.size()>perPage;
        if(compactPages)perPage=Math.min(4,Math.max(1,(h-40)/24));
        int pages=(cities.size()+perPage-1)/perPage;
        int page=Math.floorMod(store.p.getInt("atlasPage"+id,0),pages);
        views.setViewVisibility(R.id.compact_page,compactPages?View.VISIBLE:View.GONE);
        views.setViewVisibility(R.id.atlas_map,map?View.VISIBLE:View.GONE);
        float font=Math.max(10,Math.min(23,Math.min((h-(compactPages?40f:10f))/perPage*.55f,(map?w*.60f:w)/11.5f)));
        for(int r=0;r<4;r++){
            int pos=page*perPage+r;
            boolean show=r<perPage&&pos<cities.size();
            views.setViewVisibility(ROWS[r],show?View.VISIBLE:View.GONE);
            if(!show)continue;
            String key=cities.get(pos);
            int split=key.indexOf('|');
            String zone=key.substring(split+1);
            String city=split>=0?key.substring(0,split):key.substring(key.lastIndexOf('/')+1).replace('_',' ');
            views.setTextViewText(LABELS[r],city);
            views.setString(TIMES[r],"setTimeZone",zone);
            views.setTextViewTextSize(LABELS[r],android.util.TypedValue.COMPLEX_UNIT_DIP,font*.9f);
            views.setTextViewTextSize(TIMES[r],android.util.TypedValue.COMPLEX_UNIT_DIP,font);
        }
        views.setTextViewText(R.id.atlas_page,pages>1?(page+1)+" / "+pages+"  ›":"ATLAS");
        views.setTextViewText(R.id.compact_page,(page+1)+" / "+pages+"  ›");
        if(id>=0&&pages>1){
            Intent next=new Intent(c,Atlas.class).setAction(NEXT).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id);
            PendingIntent advance=PendingIntent.getBroadcast(c,id,next,
                    PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            views.setOnClickPendingIntent(R.id.atlas_map,advance);
            views.setOnClickPendingIntent(R.id.compact_page,advance);
        }else views.setOnClickPendingIntent(R.id.atlas_map,null);
    }

    static void gallery(MainActivity activity,LinearLayout body){
        Ui u=activity.ui;
        LinearLayout grid=u.col();
        activity.optionRow(body,"",new String[]{"Analog","Digital","Wide"},activity.widgetIndex/6,(i,v)->{
            activity.widgetIndex=i*6;
            populate(activity,grid);
        });
        body.addView(grid);
        populate(activity,grid);
        TextView add=u.button("Add to Home screen",true,()->{
            AppWidgetManager manager=AppWidgetManager.getInstance(activity);
            ComponentName provider=new ComponentName(activity,TYPES[activity.widgetIndex]);
            android.os.Bundle extras=new android.os.Bundle();
            if(activity.widgetIndex==ATLAS)extras.putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW,
                    build(activity,-1,ATLAS,280,140));
            if(!manager.isRequestPinAppWidgetSupported()||!manager.requestPinAppWidget(provider,extras,null)){
                new AlertDialog.Builder(activity).setTitle("Add "+activity.getString(NAMES[activity.widgetIndex]))
                    .setMessage("Touch and hold an empty area on the Home screen. Open Widgets, then find Dialora and drag the style onto the screen.")
                    .setPositiveButton("OK",null).show();
            }
        });
        u.gap(body,6);
        body.addView(add,new LinearLayout.LayoutParams(-1,u.d(60)));
    }

    private static void populate(MainActivity activity,LinearLayout grid){
        Ui u=activity.ui;
        grid.removeAllViews();
        int start=(activity.widgetIndex/6)*6;
        int end=Math.min(TYPES.length,start+6);
        int columns=start==12?1:2;
        LinearLayout[] tiles=new LinearLayout[TYPES.length];
        Runnable update=()->{
            for(int i=start;i<end;i++){
                boolean on=i==activity.widgetIndex;
                GradientDrawable fill=u.shape(on?(u.dark?0xff41375d:0xffe2dbfc):u.panel,22);
                fill.setStroke(u.d(on?2:1),on?u.accent:u.light);
                tiles[i].setBackground(fill);
                tiles[i].setSelected(on);
                String size=i<12?"":i==14?"  ·  4 × 2":"  ·  4 × 1";
                ((TextView)tiles[i].getChildAt(1)).setText((on?"✓  ":"")+activity.getString(NAMES[i])+size);
            }
        };
        for(int i=start;i<end;i+=columns){
            LinearLayout row=u.row();
            grid.addView(row);
            for(int j=i;j<i+columns;j++){
                if(j!=i)u.gap(row,10);
                int index=j;
                LinearLayout tile=tiles[j]=u.col();
                tile.setGravity(Gravity.CENTER);
                tile.setPadding(u.d(5),u.d(7),u.d(5),u.d(7));
                View preview=build(activity,-1,j,j<12?116:254,j<12?116:j==14?124:86).apply(activity,tile);
                preview.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
                FrameLayout sample=new FrameLayout(activity);
                boolean darkPaper=j==1||j==2||j==6;
                sample.setBackground(u.shape(darkPaper?0xff35344a:0xffedeaf6,18));
                sample.addView(preview,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
                int height=j<12?116:j==14?124:86;
                tile.addView(sample,new LinearLayout.LayoutParams(-1,u.d(height)));
                TextView label=u.title("",14);
                label.setGravity(Gravity.CENTER);
                label.setPadding(0,u.d(5),0,0);
                tile.addView(label);
                tile.setFocusable(true);
                tile.setContentDescription(activity.getString(NAMES[j])+(j<6?" analog clock":" digital clock"));
                tile.setOnClickListener(v->{activity.widgetIndex=index;update.run();});
                u.weight(row,tile);
            }
            u.gap(grid,8);
        }
        update.run();
    }
}
