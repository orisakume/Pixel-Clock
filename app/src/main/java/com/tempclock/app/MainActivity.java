package com.tempclock.app;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.provider.*;
import android.graphics.Color;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

public final class MainActivity extends Activity {
    Store store; Ui ui; LinearLayout root,content,dock; ScrollView scroll; String tab="Alarm",selectedTimer=null; Store.Alarm draft; TextView toneLabel; MediaPlayer sample;
    final Handler handler=new Handler(Looper.getMainLooper());final ArrayList<Runnable> live=new ArrayList<>();
    private String displayedAlarms;
    private final Handler timerHandler = new Handler(Looper.getMainLooper());
    // Keep the OS alarm for background delivery. Both paths validate the stored
    // deadline in AlarmReceiver on the main thread, so only one can ring.
    private void watchTimers(){
        timerHandler.removeCallbacksAndMessages(null);
        for(Store.Timer timer:store.timers()){
            if(timer.end<=0) continue;
            timerHandler.postDelayed(()->{
                Store.Timer current=store.timer(timer.id);
                if(current==null || current.end!=timer.end) return;
                if(System.currentTimeMillis()<timer.end){
                    watchTimers();
                    return;
                }
                sendBroadcast(new Intent(this,AlarmReceiver.class)
                    .setAction(Scheduler.TIMER).putExtra("id",timer.id).putExtra("at",timer.end));
            },Math.max(0,timer.end-System.currentTimeMillis()));
        }
    }
    final Runnable pulse=new Runnable(){public void run(){if(!Objects.equals(displayedAlarms,store.p.getString("alarms","[]")))render();if(RingService.current!=null&&hasWindowFocus()){startActivity(new Intent(MainActivity.this,RingActivity.class));}for(Runnable r:new ArrayList<>(live))try{r.run();}catch(Exception ignored){}handler.postDelayed(this,settingsScroll==null&&tab.equals("Stopwatch")?50:500);}};
    final int FILE=201,TONE=202,NOTIFY=203;
    boolean hadExact=false; long swStart=0,swElapsed=0; ArrayList<Long> laps=new ArrayList<>();
    @Override public void onCreate(Bundle b){super.onCreate(b);store=new Store(this);store.init();RingService.channels(this);loadStopwatch();if(b!=null){tab=b.getString("tab","Alarm");selectedTimer=b.getString("selectedTimer");
        widgetIndex=b.getInt("widgetIndex");
        if(b.containsKey("settingsY")){
            ui=new Ui(this,store.dark());
            settings();
            int y=b.getInt("settingsY");
            settingsScroll.post(()->settingsScroll.scrollTo(0,y));
        }}}
    final android.hardware.SensorEventListener dockTilt=new android.hardware.SensorEventListener(){
        public void onAccuracyChanged(android.hardware.Sensor sensor,int accuracy){}
        public void onSensorChanged(android.hardware.SensorEvent event){
            if(dock==null||!hasWindowFocus())return;
            float tilt=Math.max(-.5f,Math.min(.5f,event.values[1]*1.6f));
            for(int i=0;i<dock.getChildCount();i++){
                LinearLayout item=(LinearLayout)dock.getChildAt(i);
                ((Ui.Glyph)item.getChildAt(0)).tilt(tilt);
            }
        }
    };
    android.hardware.SensorManager motionSensors;
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);
        setIntent(intent);
        handleWeather(intent);
    }
    private void handleWeather(Intent intent){
        if(intent!=null&&intent.getBooleanExtra("weather",false)){
            intent.removeExtra("weather");
            handler.post(()->{if(!isFinishing()&&!isDestroyed())WeatherJob.ask(this,()->{});});
        }
    }
    @Override protected void onResume(){
        super.onResume();
        handleWeather(getIntent());
        motionSensors=getSystemService(android.hardware.SensorManager.class);
        if(motionSensors!=null&&android.animation.ValueAnimator.areAnimatorsEnabled()){
            android.hardware.Sensor sensor=motionSensors.getDefaultSensor(android.hardware.Sensor.TYPE_GAME_ROTATION_VECTOR);
            if(sensor!=null)motionSensors.registerListener(dockTilt,sensor,android.hardware.SensorManager.SENSOR_DELAY_UI);
        }
        handler.post(pulse);if(store!=null){boolean now=Scheduler.exact(this);if(now&&!hadExact)Scheduler.restore(this);hadExact=now;render();refreshAccess();}}
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putString("tab",tab);b.putString("selectedTimer",selectedTimer);
        b.putInt("widgetIndex",widgetIndex);
        if(settingsScroll!=null)b.putInt("settingsY",settingsScroll.getScrollY());}
    @Override protected void onPause(){if(motionSensors!=null)motionSensors.unregisterListener(dockTilt);timerHandler.removeCallbacksAndMessages(null);handler.removeCallbacks(pulse);super.onPause();}
    @Override protected void onDestroy(){handler.removeCallbacksAndMessages(null);stopSample();super.onDestroy();}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    View settingsButton;
    boolean choosing;
    final LinkedHashSet<String> chosen=new LinkedHashSet<>();
    final LinkedHashMap<String,TextView> markers=new LinkedHashMap<>();
    TextView countLabel,deleteSelected,allButton;

    void beginSelection(String key){
        choosing=true;
        chosen.clear();
        if(key!=null)chosen.add(key);
        render();
    }
    void finishSelection(){
        choosing=false;
        chosen.clear();
        render();
    }
    @Override public void onBackPressed(){
        if(settingsScroll!=null)closeSettings();else if(choosing)finishSelection();else super.onBackPressed();
    }
    void selectionHeader(){
        LinearLayout bar=ui.col();
        countLabel=ui.title("",22);
        countLabel.setPadding(ui.d(10),ui.d(9),0,ui.d(6));
        bar.addView(countLabel);
        LinearLayout actions=ui.row();
        allButton=action(actions,"Select all",false,()->{
            if(chosen.size()==markers.size())chosen.clear();else chosen.addAll(markers.keySet());
            refreshSelection();
        });
        action(actions,"Cancel",false,this::finishSelection);
        deleteSelected=action(actions,"Delete",true,this::confirmSelection);
        deleteSelected.setBackground(new android.graphics.drawable.InsetDrawable(ui.shape(0xffb33150,16),ui.d(6)));
        bar.addView(actions);
        root.addView(bar,0);
    }
    void selectRow(LinearLayout host,LinearLayout row,String key,String label){
        TextView mark=ui.title("",18);
        mark.setGravity(Gravity.CENTER);
        markers.put(key,mark);
        row.addView(mark,new LinearLayout.LayoutParams(ui.d(31),ui.d(31)));
        host.setContentDescription(label);
        host.setFocusable(true);
        host.setOnLongClickListener(null);
        host.setOnClickListener(v->{
            if(!chosen.remove(key))chosen.add(key);
            refreshSelection();
            mark.setScaleX(.76f);mark.setScaleY(.76f);
            mark.animate().scaleX(1).scaleY(1).setDuration(160).start();
        });
    }
    void refreshSelection(){
        chosen.retainAll(markers.keySet());
        countLabel.setText(chosen.size()+" selected");
        allButton.setText(chosen.size()==markers.size()?"Clear all":"Select all");
        deleteSelected.setEnabled(!chosen.isEmpty());
        deleteSelected.setAlpha(chosen.isEmpty()?.45f:1f);
        markers.forEach((key,mark)->{
            boolean on=chosen.contains(key);
            mark.setText(on?"✓":"");
            mark.setTextColor(ui.dark?ui.bg:Color.WHITE);
            android.graphics.drawable.GradientDrawable shape=ui.shape(on?ui.accent:Color.TRANSPARENT,16);
            shape.setStroke(ui.d(2),on?ui.accent:ui.muted);
            mark.setBackground(shape);
            ((View)mark.getParent()).setSelected(on);
        });
    }
    ArrayList<String> savedCities(){
        return store.savedCities();
    }
    void confirmSelection(){
        if(chosen.isEmpty())return;
        boolean alarms=tab.equals("Alarm");
        Set<String> ids=new LinkedHashSet<>(chosen);
        String noun=alarms?"alarm":"world clock";
        LinearLayout f=form(),bar=ui.row();
        if(alarms){
            for(Store.Alarm a:store.alarms())if(ids.contains(a.id))
                f.addView(ui.title(Ui.formatTime(a.hour,a.minute,store.twelve())+"   "+a.label,16));
        }else for(String key:ids)f.addView(ui.title(displayZone(key),16));
        Dialog d=sheet("Delete "+ids.size()+" "+noun+(ids.size()==1?"?":"s?"),f,bar);
        action(bar,"Cancel",false,d::dismiss);
        TextView remove=action(bar,"Delete",true,()->{
            if(alarms){
                ArrayList<Store.Alarm> rest=store.alarms();
                rest.removeIf(a->ids.contains(a.id));
                store.writeAlarms(rest);
                for(String id:ids)Scheduler.cancelAlarm(this,id);
            }else{
                ArrayList<String> rest=savedCities();
                rest.removeAll(ids);
                store.strings("cities",rest);
            }
            d.dismiss();
            finishSelection();
        });
        remove.setBackground(new android.graphics.drawable.InsetDrawable(ui.shape(0xffb33150,16),ui.d(6)));
    }
    void listTitle(LinearLayout parent,String title,boolean available){
        LinearLayout row=ui.row();
        ui.weight(row,ui.title(title,19));
        if(available){
            TextView select=ui.text("Select",15,ui.accent,true);
            select.setGravity(Gravity.CENTER);
            select.setOnClickListener(v->beginSelection(null));
            select.setFocusable(true);
            row.addView(select,new LinearLayout.LayoutParams(ui.d(70),ui.d(46)));
        }
        parent.addView(row);
        ui.gap(parent,5);
    }
    static final String[] TABS={"Alarm","World clock","Timer","Stopwatch"};
    FrameLayout viewport;
    final ScrollView[] screens=new ScrollView[4];
    final List<List<Runnable>> ticks=new ArrayList<>();
    int active,preview=-1;
    TextView addButton;
    boolean worldScrolling;
    final Runnable showAdd=()->{
        worldScrolling=false;
        if(addButton==null||active>1||choosing||preview>=0)return;
        addButton.setVisibility(View.VISIBLE);
        addButton.setEnabled(true);
        addButton.animate().alpha(1).translationY(0).setDuration(145)
            .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
    };
    void hideAdd(){
        handler.removeCallbacks(showAdd);
        if(addButton==null||!addButton.isEnabled())return;
        TextView b=addButton;
        b.setEnabled(false);
        b.animate().alpha(0).translationY(ui.d(15)).setDuration(90)
            .withEndAction(()->{if(!b.isEnabled())b.setVisibility(View.INVISIBLE);}).start();
    }
    void setupAdd(boolean animate){
        worldScrolling=false;
        handler.removeCallbacks(showAdd);
        if(addButton!=null&&addButton.getParent()==viewport)viewport.removeView(addButton);
        addButton=null;
        if(watchControls!=null){viewport.removeView(watchControls);watchControls=null;}
        if(active==3)attachWatchControls(animate);
        if(active>1||choosing)return;
        boolean alarm=active==0;
        addButton=ui.button(alarm?"+  Add alarm":"+  Add city",true,()->{
            if(alarm)editAlarm(null);else cityPicker();
        });
        addButton.setBackground(new android.graphics.drawable.InsetDrawable(ui.neumorphic(28,false,true),0));
        addButton.setPadding(ui.d(30),0,ui.d(30),0);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-2,ui.d(64),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin=ui.d(2);
        viewport.addView(addButton,lp);
        if(animate){
            addButton.setTranslationY(ui.d(12));
            addButton.setAlpha(0);
            handler.postDelayed(showAdd,65);
        }
    }
    void buildPage(int i){
        if(screens[i]!=null)return;
        String saved=tab;
        tab=TABS[i];
        live.clear();
                LinearLayout setting=ui.row();setting.setGravity(Gravity.CENTER);setting.setContentDescription("Settings");setting.setBackground(new Motion.Glass(ui,19,false));setting.setLayerType(View.LAYER_TYPE_SOFTWARE,null);setting.addView(ui.icon("settings",ui.accent,23));setting.setOnClickListener(v->settings());setting.setFocusable(true);settingsButton=setting;
        scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.setVerticalScrollBarEnabled(false);scroll.setVerticalFadingEdgeEnabled(i!=1);scroll.setFadingEdgeLength(ui.d(10));content=ui.col();content.setPadding(ui.d(1),ui.d(4),ui.d(1),ui.d(10));scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
        screens[i]=scroll;
        scroll.setVisibility(i==active?View.VISIBLE:View.INVISIBLE);
        viewport.addView(scroll,0,new FrameLayout.LayoutParams(-1,-1));
        if(i<2&&!choosing){
            content.setPadding(ui.d(1),ui.d(4),ui.d(1),ui.d(76));
            scroll.setOnScrollChangeListener((v,x,y,oldX,oldY)->{
                if(v!=scroll||y==oldY)return;
                worldScrolling=i==1;
                hideAdd();
                handler.postDelayed(showAdd,140);
            });
        }
        if(i==0)alarmsPage();else if(i==1)worldPage();else if(i==2)timerPage();else stopwatchPage();
        ticks.set(i,new ArrayList<>(live));
        for(Runnable update:ticks.get(i))update.run();
        tab=saved;
        scroll=screens[active];
        live.clear();
        live.addAll(ticks.get(active));
    }
    void warmPages(FrameLayout host,int i){
        if(i>=4)return;
        host.postOnAnimation(()->{
            if(viewport!=host||choosing||isDestroyed())return;
            buildPage(i);
            warmPages(host,i+1);
        });
    }
    void expose(int index,float x){
        buildPage(index);
        ScrollView page=screens[index];
        if(preview!=index){
            if(preview>=0&&preview!=active)screens[preview].setVisibility(View.INVISIBLE);
            preview=index;
            page.animate().cancel();
            page.setVisibility(View.VISIBLE);
            for(Runnable update:ticks.get(index))update.run();
        }
        page.setTranslationX(x);
    }
    void dragPage(int dest,float distance){
        hideAdd();
        int width=viewport.getWidth();
        if(width<=0)return;
        float offset=Math.max(-width,Math.min(width,distance));
        if(dest>=0&&dest<4){
            expose(dest,offset+(offset<0?width:-width));
            scroll.setTranslationX(offset);
        }else{
            if(preview>=0)screens[preview].setVisibility(View.INVISIBLE);
            preview=-1;
            scroll.setTranslationX(offset*.08f);
        }
    }
    void settle(View page,float x,long duration,boolean hide){
        page.animate().translationX(x).setDuration(duration)
            .setInterpolator(new android.view.animation.PathInterpolator(.2f,.72f,.25f,1))
            .withEndAction(()->{if(hide&&page!=scroll)page.setVisibility(View.INVISIBLE);}).start();
    }
    void cancelDrag(){
        handler.postDelayed(showAdd,95);
        settle(scroll,0,160,false);
        if(preview>=0){
            ScrollView other=screens[preview];
            settle(other,Math.copySign(viewport.getWidth(),other.getTranslationX()),160,true);
        }
        preview=-1;
    }
    void animateIcon(int index){
        View icon=((LinearLayout)dock.getChildAt(index)).getChildAt(0);
        android.animation.PropertyValuesHolder bounce=android.animation.PropertyValuesHolder.ofFloat(
            View.SCALE_X,1f,.84f,1.19f,1);
        android.animation.PropertyValuesHolder height=android.animation.PropertyValuesHolder.ofFloat(
            View.SCALE_Y,1f,.84f,1.19f,1);
        android.animation.PropertyValuesHolder motion;
        if(index==0)motion=android.animation.PropertyValuesHolder.ofFloat(View.ROTATION,0,-19,17,-12,8,0);
        else if(index==1)motion=android.animation.PropertyValuesHolder.ofFloat(View.ROTATION_Y,0,180,360);
        else if(index==2)motion=android.animation.PropertyValuesHolder.ofFloat(View.ROTATION,0,-24,9,0);
        else motion=android.animation.PropertyValuesHolder.ofFloat(View.TRANSLATION_Y,0,ui.d(2),-ui.d(4),0);
        android.animation.ObjectAnimator anim=android.animation.ObjectAnimator.ofPropertyValuesHolder(icon,bounce,height,motion,
                android.animation.PropertyValuesHolder.ofFloat(View.ROTATION_X,0,-31,8,0));
        anim.setDuration(370);
        anim.start();
    }
    void navigate(int to){
        if(choosing){choosing=false;chosen.clear();tab=TABS[to];render();animateIcon(to);return;}
        animateIcon(to);
        if(active==to){scroll.smoothScrollTo(0,0);return;}
        int width=viewport.getWidth();
        int dir=(to>active?1:-1)*(root.getLayoutDirection()==View.LAYOUT_DIRECTION_RTL?-1:1);
        ScrollView old=scroll;
        old.animate().cancel();
        float offset=old.getTranslationX();
        if(preview!=to)offset=0;
        for(int i=0;i<4;i++){
            if(i!=active&&i!=to&&screens[i]!=null){
                screens[i].animate().cancel();
                screens[i].setVisibility(View.INVISIBLE);
            }
            LinearLayout item=(LinearLayout)dock.getChildAt(i);
            item.setSelected(i==to);
            Ui.Glyph glyph=(Ui.Glyph)item.getChildAt(0);
            glyph.color=i==to?ui.accent:ui.muted;
            glyph.invalidate();
            ((TextView)item.getChildAt(2)).setTextColor(glyph.color);
        }
        expose(to,offset+dir*width);
        preview=-1;
        active=to;
        tab=TABS[to];
        scroll=screens[to];
        setupAdd(true);
        live.clear();
        live.addAll(ticks.get(to));
        ((Motion.Pills)dock).glide(to);
        long duration=Math.max(85,Math.round(205*(1-Math.abs(offset)/Math.max(1,width))));
        settle(old,-dir*width,duration,true);
        settle(scroll,0,duration,false);
        handler.removeCallbacks(pulse);
        handler.post(pulse);
    }
    void render(){
        markers.clear();
        displayedAlarms=store.p.getString("alarms","[]");
        watchTimers();
        if(settingsScroll!=null){refreshAccess();return;}
        ui=new Ui(this,store.dark());live.clear();getWindow().setStatusBarColor(ui.bg);getWindow().setNavigationBarColor(ui.bg);getWindow().getDecorView().setSystemUiVisibility(ui.dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        root=new Motion.Pages(this);root.setBackground(new android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TL_BR,ui.dark?
            new int[]{0xff292638,0xff322c49,0xff24253e}:new int[]{0xffebeaf6,0xffe3def9,0xffd8e5fa}));root.setPadding(ui.d(12),ui.d(10),ui.d(12),ui.d(8));
        viewport=new FrameLayout(this);
        root.addView(viewport,new LinearLayout.LayoutParams(-1,0,1));
        Arrays.fill(screens,null);
        ticks.clear();
        for(int i=0;i<4;i++)ticks.add(new ArrayList<>());
        preview=-1;
        String[] tabs={"Alarm","World clock","Timer","Stopwatch"},glyph={"alarm","world","timer","stopwatch"};
        int selectedTab=Arrays.asList(tabs).indexOf(tab);
        active=selectedTab;Motion.Pills track=new Motion.Pills(ui,active);
        dock=track;
        dock.setPadding(ui.d(6),ui.d(6),ui.d(6),ui.d(6));
        dock.setBackground(new Motion.Glass(ui,28,false));
        for(int i=0;i<tabs.length;i++){String t=tabs[i];boolean on=tab.equals(t);LinearLayout n=ui.col();n.setGravity(Gravity.CENTER);n.setPadding(0,ui.d(10),0,ui.d(10));n.addView(ui.icon(glyph[i],on?ui.accent:ui.muted,23));ui.gap(n,5);TextView l=ui.text(t,11,on?ui.accent:ui.muted,true);l.setGravity(Gravity.CENTER);n.addView(fit(l,11),new LinearLayout.LayoutParams(-1,ui.d(17)));n.setContentDescription(t);n.setSelected(on);n.setFocusable(true);n.setOnClickListener(v->navigate(Arrays.asList(TABS).indexOf(t)));dock.addView(n,new LinearLayout.LayoutParams(0,-2,1));}
        ui.gap(root,5);root.addView(dock,new LinearLayout.LayoutParams(-1,-2));setContentView(root);
        if(choosing)selectionHeader();
        buildPage(active);
        setupAdd(false);if(!choosing)warmPages(viewport,0);
        if(choosing)refreshSelection();
    }
    TextView fit(TextView label,int maxSize){
        label.setMaxLines(1);
        label.setAutoSizeTextTypeUniformWithConfiguration(8,maxSize,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        return label;
    }
    void heading(String title,String sub,String action,Runnable r){LinearLayout head=ui.row();head.setPadding(ui.d(12),ui.d(4),ui.d(1),ui.d(7));LinearLayout labels=ui.col();labels.addView(fit(ui.title(title,28),28),new LinearLayout.LayoutParams(-1,ui.d(38)));ui.gap(labels,5);labels.addView(ui.caption(sub));head.addView(labels,new LinearLayout.LayoutParams(0,-2,1));if(action!=null)head.addView(ui.button(action,true,r),new LinearLayout.LayoutParams(-2,ui.d(58)));head.addView(settingsButton,new LinearLayout.LayoutParams(ui.d(54),ui.d(54)));content.addView(head);}
    void addCard(LinearLayout card){content.addView(card,new LinearLayout.LayoutParams(-1,-2));ui.gap(content,4);}
    void cardTitle(LinearLayout card,String title,String subtitle){LinearLayout r=ui.row();r.addView(ui.title(title,19),new LinearLayout.LayoutParams(0,-2,1));if(subtitle!=null)r.addView(ui.caption(subtitle));card.addView(r);ui.gap(card,13);}
    String slidingAlarm;
    float[] priorPosition;
    SquashSwitch makeSwitch(boolean checked,String description){
        return new SquashSwitch(ui,checked,description);
    }

    void permissionBanner(){if(Scheduler.exact(this)&&notificationsEnabled())return;LinearLayout c=ui.card();c.setOrientation(LinearLayout.HORIZONTAL);c.setGravity(Gravity.CENTER_VERTICAL);ui.weight(c,ui.caption("Allow alarms and notifications for reliable alerts."));c.addView(ui.button("Set up",true,this::permissions));addCard(c);}
    boolean notificationsEnabled(){
        return getSystemService(NotificationManager.class).areNotificationsEnabled();
    }
    void notificationSetup(){
        if(Build.VERSION.SDK_INT>=33&&!notificationsEnabled()&&
                (!store.p.getBoolean("askedNotifications",false)||
                 shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))){
            store.p.edit().putBoolean("askedNotifications",true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},NOTIFY);
            return;
        }
        try{
            startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));
        }catch(ActivityNotFoundException e){
            toast("Open Android Settings to manage Pixel Clock notifications");
        }
    }
    void permissions(){
        if(!notificationsEnabled())notificationSetup();
        else if(!Scheduler.exact(this))Scheduler.requestExact(this);
        else toast("Alarm permissions enabled");
    }
    @Override public void onRequestPermissionsResult(int req,String[] p,int[] result){
        super.onRequestPermissionsResult(req,p,result);
        if(req==NOTIFY){
            if(notificationsEnabled()&&!Scheduler.exact(this))Scheduler.requestExact(this);
            else render();
        }
    }
    String relative(long at){
        long minutes=Math.max(0,(at-System.currentTimeMillis()+59999)/60000);
        if(minutes==0)return "Due now";
        long days=minutes/1440, hours=minutes/60%24;
        return "Rings in "+(days>0?days+"d ":"")+(hours>0?hours+"h ":"")+(minutes%60)+"m";
    }
    void alarmsPage(){ArrayList<Store.Alarm> alarms=store.alarms();alarms.sort(Comparator.comparingInt(a->a.hour*60+a.minute));long count=alarms.stream().filter(a->a.enabled).count();if(!choosing){heading("Alarm",count+" active · "+alarms.size()+" alarms",null,null);permissionBanner();}
        Store.Alarm next=null;long nextAt=Long.MAX_VALUE;for(Store.Alarm a:alarms){long at=a.next(System.currentTimeMillis());if(a.skip&&at>0)at=a.days==0?0:ClockMath.nextAlarm(at+1000,ZoneId.systemDefault(),a.hour,a.minute,a.days,true,0);if(at>0&&at<nextAt){nextAt=at;next=a;}}
        if(!choosing)clockBanner(next,nextAt);
        LinearLayout list=ui.card();if(!choosing)listTitle(list,"Your alarms",!alarms.isEmpty());if(alarms.isEmpty())list.addView(ui.caption("No alarms yet. Tap Add."));
        for(Store.Alarm a:alarms){LinearLayout row=ui.row();row.setPadding(ui.d(16),ui.d(14),ui.d(12),ui.d(14));row.setBackground(ui.shape(ui.dark?0xff373248:0xfff3f1fb,18));row.setLayerType(View.LAYER_TYPE_SOFTWARE,null);LinearLayout left=ui.col();TextView tm=ui.text(Ui.formatTime(a.hour,a.minute,store.twelve()),30,a.enabled?ui.accent:ui.ink,true);left.addView(tm);ui.gap(left,3);left.addView(ui.title(a.label,15));ui.gap(left,3);left.addView(ui.caption((a.snoozedUntil>0?"Snoozed · ":"")+(a.skip?"Skip next · ":"")+a.repeat()));if(!choosing&&a.snoozedUntil>0){TextView cancel=ui.text("Cancel snooze",13,ui.accent,true);cancel.setPadding(0,ui.d(8),0,0);cancel.setOnClickListener(v->{Scheduler.finishAlarm(this,store.alarm(a.id),false);render();});left.addView(cancel);}row.setOnClickListener(v->editAlarm(a.id));
            row.setOnLongClickListener(v->{alarmOptions(a);return true;});
            row.setFocusable(true);
            row.addView(left,new LinearLayout.LayoutParams(0,-2,1));SquashSwitch sw=makeSwitch(a.enabled,"Enable "+a.label);if(a.id.equals(slidingAlarm)&&priorPosition!=null){
                sw.animateFrom(priorPosition);
                slidingAlarm=null;
                priorPosition=null;
            }
            sw.setOnCheckedChangeListener((b,on)->{
                slidingAlarm=a.id;
                priorPosition=sw.position();
                int y=scroll.getScrollY();
                a.enabled=on;if(!on){a.skip=false;a.snoozedUntil=0;a.snoozeCount=0;}if(!Scheduler.alarm(this,a)){toast("Allow exact alarms to schedule");Scheduler.requestExact(this);}render();ScrollView current=scroll;current.post(()->current.scrollTo(0,y));});if(choosing)selectRow(row,row,a.id,a.label+" "+tm.getText());else row.addView(sw);list.addView(row,new LinearLayout.LayoutParams(-1,-2));ui.gap(list,8);}addCard(list);
        if(choosing)return;
        TextView demo=ui.button("Test alarm sound",false,this::demoAlarm);demo.setBackground(new Motion.Glass(ui,19,false));
        content.addView(demo);


    }
    void clockBanner(Store.Alarm alarm,long at){
        boolean local=alarm==null;
        LinearLayout banner=ui.row();
        banner.setBackground(ui.neumorphic(25,false,true));
        banner.setLayerType(View.LAYER_TYPE_SOFTWARE,null);
        banner.setPadding(ui.d(25),ui.d(16),ui.d(16),ui.d(16));
        LinearLayout labels=ui.col();
        TextView caption=ui.text(local?"Local time":"Next alarm",14,0xffeeeaff,true);
        TextView time=ui.text("",32,Color.WHITE,true);
        time.setSingleLine();
        time.setAutoSizeTextTypeUniformWithConfiguration(16,32,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        TextView sub=ui.text("",14,0xfff6f3ff,false);
        labels.addView(caption);
        ui.gap(labels,3);
        labels.addView(time,new LinearLayout.LayoutParams(-1,ui.d(45)));
        ui.gap(labels,2);
        labels.addView(sub);
        ui.weight(banner,labels);
        Ui.Dial face=ui.new Dial(108);
        banner.addView(face,new LinearLayout.LayoutParams(ui.d(108),ui.d(108)));
        DateTimeFormatter date=DateTimeFormatter.ofPattern("EEE, MMM d");
        Runnable update=()->{
            ZonedDateTime now=local?ZonedDateTime.now():Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault());
            time.setText(Ui.formatTime(now.getHour(),now.getMinute(),store.twelve()));
            sub.setText(local?now.format(date):relative(at));
            face.time(now.getHour(),now.getMinute(),now.getSecond(),local);
        };
        update.run();
        live.add(update);
        if(!local){
            caption.setText("Next alarm  /  "+Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).format(date));
            banner.setOnClickListener(v->editAlarm(alarm.id));
        }
        addCard(banner);
    }
    void demoAlarm(){String id=store.alarms().isEmpty()?"preview":store.alarms().get(0).id;startForegroundService(new Intent(this,RingService.class).setAction(Scheduler.DEMO).putExtra("id",id));startActivity(new Intent(this,RingActivity.class));}
    LinearLayout form(){LinearLayout l=ui.col();l.setPadding(ui.d(12),ui.d(8),ui.d(12),ui.d(16));l.setBackgroundColor(ui.bg);return l;}
    void section(LinearLayout l,String s){ui.gap(l,12);TextView t=ui.text(s.toUpperCase(Locale.ROOT),12,ui.accent,true);t.setLetterSpacing(.09f);l.addView(t);ui.gap(l,9);}
    void fieldLabel(LinearLayout l,String name){l.addView(ui.title(name,14));ui.gap(l,7);}
    EditText input(LinearLayout l,String name,String value,String hint){fieldLabel(l,name);EditText e=new EditText(this);e.setSingleLine(true);e.setTextColor(ui.ink);e.setHintTextColor(ui.muted);e.setTextSize(16);e.setText(value);e.setHint(hint);e.setPadding(ui.d(16),ui.d(12),ui.d(16),ui.d(12));e.setBackground(ui.neumorphic(15,true,false));e.setLayerType(View.LAYER_TYPE_SOFTWARE,null);l.addView(e,new LinearLayout.LayoutParams(-1,ui.d(57)));ui.gap(l,8);return e;}
    SquashSwitch toggle(LinearLayout l,String name,String description,boolean checked){LinearLayout r=ui.row();r.setPadding(ui.d(5),ui.d(9),ui.d(5),ui.d(9));LinearLayout labels=ui.col();labels.addView(ui.title(name,15));if(description!=null){ui.gap(labels,4);labels.addView(ui.caption(description));}r.addView(labels,new LinearLayout.LayoutParams(0,-2,1));SquashSwitch sw=makeSwitch(checked,name);r.addView(sw);r.setOnClickListener(v->sw.toggle());l.addView(r);return sw;}
    Spinner spinner(LinearLayout l,String name,String[] labels,int index){LinearLayout row=ui.row();row.setPadding(ui.d(5),ui.d(7),ui.d(5),ui.d(7));row.addView(ui.title(name,15),new LinearLayout.LayoutParams(0,-2,1));Spinner sp=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,labels){@Override public View getView(int pos,View view,ViewGroup parent){TextView t=(TextView)super.getView(pos,view,parent);t.setTextColor(ui.ink);return t;}};adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);sp.setAdapter(adapter);sp.setSelection(Math.max(0,index));row.addView(sp,new LinearLayout.LayoutParams(ui.d(142),ui.d(42)));l.addView(row);return sp;}
    int idx(int[] a,int value){for(int i=0;i<a.length;i++)if(a[i]==value)return i;return 0;}
    String[] units(int[] vals,String suffix){String[] r=new String[vals.length];for(int i=0;i<vals.length;i++)r[i]=vals[i]+suffix;return r;}
    AlertDialog dialog(String title,LinearLayout form,String positive,Runnable action,String neutral,Runnable other){ScrollView s=new ScrollView(this);s.setFillViewport(false);s.addView(form);AlertDialog.Builder b=new AlertDialog.Builder(this,ui.dark?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert).setTitle(title).setView(s).setNegativeButton("Cancel",(d,w)->{});if(positive!=null)b.setPositiveButton(positive,(d,w)->action.run());if(neutral!=null)b.setNeutralButton(neutral,(d,w)->other.run());AlertDialog d=b.create();d.setOnDismissListener(x->stopSample());d.show();d.getWindow().setBackgroundDrawable(ui.shape(ui.panel,22));return d;}
    Dialog sheet(String title,LinearLayout form,LinearLayout actions){
        Dialog d=new Dialog(this,android.R.style.Theme_Material_Dialog_NoActionBar);
        Window w=d.getWindow();
        w.setBackgroundDrawable(ui.shape(ui.bg,28));
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        LinearLayout body=ui.col();
        body.setPadding(ui.d(12),ui.d(17),ui.d(12),ui.d(10));
        TextView heading=ui.title(title,23);
        heading.setPadding(ui.d(12),0,ui.d(12),ui.d(10));
        body.addView(heading);
        ScrollView sc=new ScrollView(this);
        sc.addView(form);
        body.addView(sc,new LinearLayout.LayoutParams(-1,-2,1));
        body.addView(actions);
        d.setContentView(body);
        d.setOnDismissListener(x->stopSample());
        d.setCanceledOnTouchOutside(true);
        d.show();
        w.setLayout(Math.min(ui.d(520),getResources().getDisplayMetrics().widthPixels-ui.d(24)),-2);
        return d;
    }
    TextView action(LinearLayout bar,String label,boolean primary,Runnable click){
        TextView b=fit(ui.button(label,primary,click),16);
        b.setPadding(ui.d(9),0,ui.d(9),0);
        bar.addView(b,new LinearLayout.LayoutParams(0,ui.d(58),1));
        return b;
    }
    void alarmOptions(Store.Alarm alarm){
        LinearLayout f=form(),bar=ui.row();
        Dialog d=sheet(Ui.formatTime(alarm.hour,alarm.minute,store.twelve()),f,bar);
        f.addView(ui.title(alarm.label,17));
        ui.gap(f,5);
        f.addView(ui.caption(alarm.repeat()));
        action(bar,"Select",false,()->{d.dismiss();beginSelection(alarm.id);});
        action(bar,"Delete",false,()->confirmDelete(alarm,d)).setTextColor(ui.dark?0xffffabae:0xffb42d4a);
        action(bar,"Edit",true,()->{d.dismiss();editAlarm(alarm.id);});
    }
    void confirmDelete(Store.Alarm alarm,Dialog owner){
        LinearLayout f=form(),bar=ui.row();
        f.addView(ui.title(alarm.label+"  /  "+Ui.formatTime(alarm.hour,alarm.minute,store.twelve()),17));
        Dialog d=sheet("Delete alarm?",f,bar);
        action(bar,"Cancel",false,d::dismiss);
        TextView delete=action(bar,"Delete",true,()->{
            Scheduler.cancelAlarm(this,alarm.id);
            store.removeAlarm(alarm.id);
            d.dismiss();
            owner.dismiss();
            render();
        });
        delete.setBackground(new android.graphics.drawable.InsetDrawable(ui.shape(0xffb33150,16),ui.d(6)));
    }
    NumberPicker wheel(LinearLayout row,String description,int low,int high,int value,boolean period){
        NumberPicker n=new NumberPicker(themedContext());
        n.setMinValue(low);
        n.setMaxValue(high);
        n.setWrapSelectorWheel(!period);
        if(period)n.setDisplayedValues(new String[]{"AM","PM"});
        else n.setFormatter(i->String.format(Locale.US,"%02d",i));
        n.setValue(value);
        n.setContentDescription(description);
        if(Build.VERSION.SDK_INT>=29){
            n.setSelectionDividerHeight(0);
            n.setTextSize(ui.d(period?21:30));
            n.setTextColor(ui.ink);
        }
        n.setOnTouchListener((v,event)->{
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN)v.getParent().requestDisallowInterceptTouchEvent(true);
            return false;
        });
        row.addView(n,new LinearLayout.LayoutParams(0,ui.d(148),1));
        return n;
    }
    LinearLayout group(LinearLayout form,String name){
        LinearLayout card=ui.col();
        card.setBackground(new Motion.Glass(ui,18,false));
        card.setPadding(ui.d(13),0,ui.d(13),0);
        LinearLayout header=ui.row();
        ui.weight(header,ui.title(name,16));
        TextView symbol=ui.text("+",23,ui.accent,true);
        header.addView(symbol);
        card.addView(header,new LinearLayout.LayoutParams(-1,ui.d(54)));
        LinearLayout details=ui.col();
        details.setPadding(0,0,0,ui.d(10));
        details.setVisibility(View.GONE);
        card.addView(details);
        header.setFocusable(true);
        header.setOnClickListener(v->{
            boolean opening=details.getVisibility()!=View.VISIBLE;
            symbol.setText(opening?"−":"+");
            details.setVisibility(opening?View.VISIBLE:View.GONE);
            if(opening)header.post(()->header.requestRectangleOnScreen(
                new android.graphics.Rect(0,0,header.getWidth(),ui.d(190)),false));
        });
        form.addView(card);
        ui.gap(form,9);
        return details;
    }
    void editAlarm(String id){
        settingTone=false;Store.Alarm original=id==null?null:store.alarm(id);draft=original==null?new Store.Alarm():original.copy();if(original==null){LocalTime t=LocalTime.now().plusMinutes(5);draft.hour=t.getHour();draft.minute=t.getMinute();draft.volume=store.defaultVolume();store.defaults(draft);draft.label="";}
        LinearLayout f=form();
        f.setPadding(ui.d(6),0,ui.d(6),0);
        boolean twelve=store.twelve();
        FrameLayout clock=new FrameLayout(this);
        clock.setBackground(ui.shape(ui.panel,22));
        View highlight=new View(this);
        highlight.setBackground(ui.shape(ui.dark?0xff514273:0xffe5ddff,15));
        FrameLayout.LayoutParams strip=new FrameLayout.LayoutParams(-1,ui.d(49),Gravity.CENTER);
        strip.setMargins(ui.d(8),0,ui.d(8),0);
        clock.addView(highlight,strip);
        LinearLayout wheels=ui.row();
        wheels.setPadding(ui.d(10),0,ui.d(10),0);
        NumberPicker hour=wheel(wheels,"Hours",twelve?1:0,twelve?12:23,
                twelve?(draft.hour+11)%12+1:draft.hour,false);
        wheels.addView(ui.text(":",28,ui.accent,true));
        NumberPicker minute=wheel(wheels,"Minutes",0,59,draft.minute,false);
        NumberPicker period=twelve?wheel(wheels,"AM or PM",0,1,draft.hour/12,true):null;
        clock.addView(wheels,new FrameLayout.LayoutParams(-1,-2));
        f.addView(clock);
        ui.gap(f,12);
        EditText label=input(f,"Label",draft.label,"Alarm");
        fieldLabel(f,"Repeat");LinearLayout days=ui.row();String[] ds={"Mo","Tu","We","Th","Fr","Sa","Su"};for(int i=0;i<7;i++){int day=(i+1)%7;TextView chip=ui.chip(ds[i],(draft.days&(1<<day))!=0,()->{});chip.setPadding(0,0,0,0);chip.setOnClickListener(v->{draft.days^=1<<day;boolean on=(draft.days&(1<<day))!=0;chip.setBackground(ui.neumorphic(13,false,on));chip.setTextColor(on?Color.WHITE:ui.ink);});days.addView(chip,new LinearLayout.LayoutParams(0,ui.d(49),1));}f.addView(days);
        ui.gap(f,12);
        LinearLayout sound=group(f,"Sound & vibration");
        toneLabel=ui.caption(draft.silent?"Silent":draft.toneName);sound.addView(toneLabel);LinearLayout tones=ui.row();action(tones,"Ringtone",false,this::pickTone);action(tones,"Audio file",false,this::pickFile);action(tones,"Preview",false,this::previewTone);sound.addView(tones);
        sound.addView(ui.button("Use default sound",false,()->{
            stopSample();store.applyTone(draft);toneLabel.setText(draft.toneName);
        }));
        volumeControl(sound,"Volume",draft.volume,false);
        SquashSwitch gradual=toggle(sound,"Gradual volume","Slowly increase alarm sound",draft.gradual);int[] ramps={10,15,30,60,120};Spinner ramp=spinner(sound,"Increase time",units(ramps," sec"),idx(ramps,draft.ramp));SquashSwitch vibration=toggle(sound,"Vibration","Vibrate while ringing",draft.vibrate);
        LinearLayout reminders=group(f,"Snooze & reminders");
        SquashSwitch snooze=toggle(reminders,"Allow snooze","Show Snooze on the alarm screen",draft.snooze);int[] minutes={1,3,5,10,15,20,30};Spinner snoozeMin=spinner(reminders,"Snooze interval",units(minutes," min"),idx(minutes,draft.snoozeMin));int[] limits={1,2,3,5,99};Spinner limit=spinner(reminders,"Maximum snoozes",new String[]{"1 time","2 times","3 times","5 times","Unlimited"},idx(limits,draft.snoozeLimit));int[] pres={0,1,5,10,15,30,60};Spinner pre=spinner(reminders,"Notify before",new String[]{"Off","1 min","5 min","10 min","15 min","30 min","1 hour"},idx(pres,draft.pre));SquashSwitch skip=toggle(reminders,"Skip next alarm","Skip the next occurrence",draft.skip);
        LinearLayout bar=ui.row();
        Dialog editor=sheet(original==null?"New alarm":"Edit alarm",f,bar);
        if(original!=null)action(bar,"Delete",false,()->confirmDelete(original,editor))
                .setTextColor(ui.dark?0xffffabae:0xffb42d4a);
        action(bar,"Cancel",false,editor::dismiss);
        action(bar,"Save",true,()->{
            f.clearFocus();
            draft.hour=twelve?hour.getValue()%12+12*period.getValue():hour.getValue();
            draft.minute=minute.getValue();
            draft.label=label.getText().toString().trim();if(draft.label.isEmpty())draft.label="Alarm";draft.gradual=gradual.isChecked();draft.ramp=ramps[ramp.getSelectedItemPosition()];draft.useRise=draft.gradual==store.gradual()&&draft.ramp==store.ramp();draft.vibrate=vibration.isChecked();draft.snooze=snooze.isChecked();draft.snoozeMin=minutes[snoozeMin.getSelectedItemPosition()];draft.snoozeLimit=limits[limit.getSelectedItemPosition()];draft.pre=pres[pre.getSelectedItemPosition()];draft.useReminder=draft.pre==store.reminder();draft.skip=skip.isChecked();draft.enabled=true;draft.snoozedUntil=0;draft.snoozeCount=0;boolean ok=Scheduler.alarm(this,draft);toast(ok?"Alarm saved":"Alarm saved — exact alarm permission required");editor.dismiss();render();if(!ok)Scheduler.requestExact(this);
        });
    }
    void pickTone(){stopSample();Intent i=new Intent(RingtoneManager.ACTION_RINGTONE_PICKER).putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE,RingtoneManager.TYPE_ALARM).putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT,true).putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT,true);if(!draft.tone.isEmpty())i.putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,Uri.parse(draft.tone));try{startActivityForResult(i,TONE);}catch(Exception e){toast("System ringtone picker unavailable");}}
    void pickFile(){stopSample();Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("audio/*").addCategory(Intent.CATEGORY_OPENABLE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);try{startActivityForResult(i,FILE);}catch(Exception e){toast("File picker unavailable");}}
    @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(result!=RESULT_OK||draft==null||data==null)return;
        if(req==FILE){Uri uri=data.getData();if(uri==null)return;try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);draft.tone=uri.toString();draft.silent=false;String name=uri.getLastPathSegment();try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst())name=c.getString(0);}draft.toneName=name;toast("Custom ringtone selected");}catch(Exception e){toast("Could not retain audio access");return;}}
        else if(req==TONE){Uri uri=data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);draft.silent=uri==null;draft.tone=uri==null?"":uri.toString();Ringtone rt=uri==null?null:RingtoneManager.getRingtone(this,uri);draft.toneName=uri==null?"Silent":rt==null?"System ringtone":rt.getTitle(this);}
        if(settingTone){
            store.p.edit().putString("alarmUri",draft.tone).putString("alarmTitle",draft.toneName)
                .putBoolean("alarmSilent",draft.silent).apply();
        }else draft.useTone=false;
        if(toneLabel!=null)toneLabel.setText(draft.silent?"Silent":draft.toneName);
    }
    void volumeControl(LinearLayout parent,String label,int initial,boolean defaults){
        LinearLayout header=ui.row(),row=ui.row();
        header.setPadding(ui.d(4),0,ui.d(4),0);
        ui.weight(header,ui.title(label,15));
        TextView value=ui.text(initial+"%",16,ui.accent,true);
        header.addView(value);
        parent.addView(header);
        SeekBar bar=new SeekBar(this){
            final android.graphics.Paint paint=new android.graphics.Paint(1);
            @Override public synchronized void onDraw(android.graphics.Canvas c){
                float start=getPaddingLeft(),end=getWidth()-getPaddingRight(),y=getHeight()/2f;
                float x=start+(end-start)*getProgress()/100f,r=ui.d(8);
                if(getLayoutDirection()==LAYOUT_DIRECTION_RTL)c.scale(-1,1,getWidth()/2f,y);
                paint.setColor(ui.dark?0xff59566f:0xffd5d3eb);
                c.drawRoundRect(start-r,y-r,end+r,y+r,r,r,paint);
                paint.setColor(ui.accent);
                c.drawRoundRect(start-r,y-r,x+r,y+r,r,r,paint);
                paint.setColor(0x88ffffff);
                for(int i=0;i<=20;i++)c.drawCircle(start+(end-start)*i/20f,y,ui.d(1),paint);
                paint.setColor(ui.accent);
                c.drawCircle(x,y,ui.d(12),paint);
                paint.setColor(Color.WHITE);
                c.drawCircle(x,y,ui.d(9),paint);
            }
        };
        bar.setMax(100);
        bar.setProgress(initial);
        bar.setContentDescription(label);
        bar.setPadding(ui.d(16),0,ui.d(16),0);
        bar.setBackground(null);
        bar.setKeyProgressIncrement(5);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int p,boolean user){
                if(user && p%5!=0){s.setProgress(5*Math.round(p/5f));return;}
                draft.volume=p;
                value.setText(p+"%");
                if(defaults)store.p.edit().putInt("defaultVolume",p).apply();
                if(sample!=null)sample.setVolume(p/100f,p/100f);
            }
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){}
        });
        for(int step:new int[]{-1,1}){
            if(step==1)row.addView(bar,new LinearLayout.LayoutParams(0,ui.d(48),1));
            TextView key=ui.button(step<0?"−":"+",false,()->bar.setProgress(bar.getProgress()+step));
            key.setPadding(0,0,0,0);
            key.setTextSize(23);
            key.setContentDescription((step<0?"Decrease":"Increase")+" volume by one percent");
            row.addView(key,new LinearLayout.LayoutParams(ui.d(48),ui.d(48)));
        }
        parent.addView(row);
    }

    void previewTone(){stopSample();if(draft.silent){toast("Silent ringtone");return;}try{sample=new MediaPlayer();sample.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());sample.setDataSource(this,draft.tone.isEmpty()?RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM):Uri.parse(draft.tone));sample.prepare();sample.setVolume(draft.volume/100f,draft.volume/100f);sample.start();handler.postDelayed(this::stopSample,5000);}catch(Exception e){stopSample();toast("Unable to preview this sound");}}
    void stopSample(){if(sample!=null){try{sample.stop();}catch(Exception ignored){}sample.release();sample=null;}}
    final String[][] featured={{"Vijayawada","Asia/Kolkata"},{"London","Europe/London"},{"New York","America/New_York"},{"Tokyo","Asia/Tokyo"},{"Sydney","Australia/Sydney"},{"Dubai","Asia/Dubai"},{"Singapore","Asia/Singapore"},{"Los Angeles","America/Los_Angeles"},{"Paris","Europe/Paris"},{"Berlin","Europe/Berlin"},{"Toronto","America/Toronto"},{"Chicago","America/Chicago"},{"Seoul","Asia/Seoul"},{"Hong Kong","Asia/Hong_Kong"},{"Beijing","Asia/Shanghai"},{"Bangkok","Asia/Bangkok"},{"Kathmandu","Asia/Kathmandu"},{"Colombo","Asia/Colombo"},{"Hyderabad","Asia/Kolkata"},{"Mumbai","Asia/Kolkata"},{"New Delhi","Asia/Kolkata"},{"Bengaluru","Asia/Kolkata"},{"Chennai","Asia/Kolkata"},{"Kochi","Asia/Kolkata"},{"Pune","Asia/Kolkata"},{"Ahmedabad","Asia/Kolkata"},{"San Francisco","America/Los_Angeles"},{"Washington DC","America/New_York"},{"Melbourne","Australia/Melbourne"},{"Auckland","Pacific/Auckland"},{"Cape Town","Africa/Johannesburg"},{"São Paulo","America/Sao_Paulo"},{"Cairo","Africa/Cairo"}};
    String zoneId(String key){return key.substring(key.indexOf('|')+1);}
    String displayZone(String zone){if(zone.contains("|"))return zone.substring(0,zone.indexOf('|'));return zone.substring(zone.lastIndexOf('/')+1).replace('_',' ');}
    String zoneDiff(ZonedDateTime a){long seconds=a.getOffset().getTotalSeconds()-ZonedDateTime.now().getOffset().getTotalSeconds();if(seconds==0)return "Same as local";long m=Math.abs(seconds)/60;return (seconds>0?"+":"−")+m/60+"h"+(m%60!=0?" "+m%60+"m":"")+" from local";}
    void worldPage(){
        ArrayList<String> cities=savedCities();
        if(!choosing){
            heading("World clock",cities.size()+" saved cities",null,null);
            worldCard("Local time",ZoneId.systemDefault().getId(),true);
            LinearLayout title=ui.col();
            title.setPadding(ui.d(15),0,ui.d(8),0);
            listTitle(title,"Saved cities",!cities.isEmpty());
            content.addView(title);
            if(cities.isEmpty())content.addView(ui.caption("Tap + Add city to add a clock."));
        }
        for(String zone:cities)try{worldCard(displayZone(zone),zone,false);}
        catch(DateTimeException ignored){}
    }
    void worldCard(String city,String zone,boolean local){ZoneId z=ZoneId.of(zoneId(zone));LinearLayout c=ui.col();
        c.setPadding(ui.d(17),ui.d(15),ui.d(17),ui.d(13));
        android.graphics.drawable.GradientDrawable surface=ui.shape(ui.panel,22);
        surface.setStroke(ui.d(1),ui.light);
        c.setBackground(surface);
        // Cache a bounded number of cards during flings. Android only builds
        // the layer when a card is actually drawn.
        if(content.getChildCount()<22)c.setLayerType(View.LAYER_TYPE_HARDWARE,null);

        LinearLayout r=ui.row();LinearLayout left=ui.col();left.addView(ui.title(local?city:CityFlag.label(city,z.getId()),18));ui.gap(left,5);left.addView(ui.caption(zoneId(zone).replace('_',' ')));ui.gap(left,9);TextView tm=ui.title("",30);left.addView(tm);ui.gap(left,6);TextView day=ui.caption("");left.addView(day);r.addView(left,new LinearLayout.LayoutParams(0,-2,1));Ui.Dial dial=ui.new Dial(100);if(store.analog()&&!choosing)r.addView(dial,new LinearLayout.LayoutParams(ui.d(100),ui.d(100)));c.addView(r);if(choosing&&!local)selectRow(c,r,zone,city);else if(!local){c.setOnLongClickListener(v->{beginSelection(zone);return true;});TextView remove=ui.text("Remove",14,ui.accent,true);remove.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);remove.setMinHeight(ui.d(44));remove.setPadding(0,ui.d(9),ui.d(5),0);remove.setOnClickListener(v->{ArrayList<String> list=store.strings("cities","[]");if(!store.p.contains("cities"))list=store.strings("cities","[\"Europe/London\",\"America/New_York\",\"Asia/Tokyo\",\"Australia/Sydney\"]");list.remove(zone);store.strings("cities",list);render();});c.addView(remove);}
        boolean showDial=dial.getParent()!=null;
        final boolean twelve=store.twelve();
        live.add(new Runnable(){
            long minute=Long.MIN_VALUE,second=Long.MIN_VALUE;
            public void run(){
                long now=System.currentTimeMillis()/1000;
                if(second==now||(worldScrolling&&minute!=Long.MIN_VALUE))return;
                if(minute!=now/60){
                    ZonedDateTime t=Instant.ofEpochSecond(now).atZone(z);
                    tm.setText(Ui.formatTime(t.getHour(),t.getMinute(),twelve));
                    day.setText(t.format(WORLD_DATE)+" · "+(local?"Your device":zoneDiff(t)));
                    minute=now/60;
                }
                if(showDial&&(!c.isLaidOut()||c.getLocalVisibleRect(visible))){
                    ZonedDateTime t=Instant.ofEpochSecond(now).atZone(z);
                    dial.time(t.getHour(),t.getMinute(),t.getSecond(),true);
                }
                second=now;
            }
            final android.graphics.Rect visible=new android.graphics.Rect();
        });
        content.addView(c,new LinearLayout.LayoutParams(-1,-2));
        ui.gap(content,10);
    }
    private static final DateTimeFormatter WORLD_DATE=DateTimeFormatter.ofPattern("EEE, MMM d");
    Context themedContext(){
        return new android.view.ContextThemeWrapper(this,ui.dark ? android.R.style.Theme_Material : android.R.style.Theme_Material_Light);
    }
    TextView centered(TextView label){
        label.setGravity(Gravity.CENTER);
        return label;
    }
    void cityPicker(){LinearLayout form=form();EditText search=input(form,"Search","", "City or time zone");ListView list=new ListView(this);ArrayList<String> zones=new ArrayList<>();for(String[] f:featured){
            String key=displayZone(f[1]).equals(f[0])?f[1]:f[0]+"|"+f[1];
            if(!zones.contains(key))zones.add(key);
        }ArrayList<String> all=new ArrayList<>(ZoneId.getAvailableZoneIds());Collections.sort(all);for(String z:all)if(z.contains("/")&&!zones.contains(z))zones.add(z);ArrayList<String> filtered=new ArrayList<>();ArrayList<String> display=new ArrayList<>();ArrayAdapter<String> adapter=new ArrayAdapter<>(themedContext(),android.R.layout.simple_list_item_1,display);list.setAdapter(adapter);form.addView(list,new LinearLayout.LayoutParams(-1,ui.d(390)));Runnable filter=()->{String q=search.getText().toString().toLowerCase(Locale.ROOT);filtered.clear();display.clear();for(String z:zones){String name=displayZone(z);if((name+" "+zoneId(z)+(zoneId(z).equals("Asia/Kolkata")?" India":"")+(name.equals("Bengaluru")?" Bangalore":"")).toLowerCase(Locale.ROOT).contains(q)){filtered.add(z);display.add(CityFlag.label(name,zoneId(z))+"  ·  "+zoneId(z).replace('_',' '));}}adapter.notifyDataSetChanged();};filter.run();search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int c){filter.run();}public void afterTextChanged(Editable e){}});AlertDialog d=dialog("Add city",form,null,null,null,null);list.setOnItemClickListener((p,v,pos,id)->{String zone=filtered.get(pos);ArrayList<String> cities=store.strings("cities","[\"Europe/London\",\"America/New_York\",\"Asia/Tokyo\",\"Australia/Sydney\"]");if(!cities.contains(zone)){cities.add(0,zone);store.strings("cities",cities);}else toast("City already added");d.dismiss();render();});}
    void timerPage(){ArrayList<Store.Timer> timers=store.timers();Store.Timer selected=selectedTimer==null?null:store.timer(selectedTimer);if(selected==null&&!timers.isEmpty()){selected=timers.get(timers.size()-1);selectedTimer=selected.id;}long running=timers.stream().filter(t->t.end>0).count();heading("Timer",running+" running · "+timers.size()+" saved","+ New",()->newTimer(false));permissionBanner();LinearLayout main=ui.card();cardTitle(main,selected==null?"Countdown":selected.label,null);
        FrameLayout circle=new FrameLayout(this);Ui.Dial ring=ui.new Dial(242);ring.progress(0);FrameLayout.LayoutParams f=new FrameLayout.LayoutParams(ui.d(242),ui.d(242),Gravity.CENTER);circle.addView(ring,f);LinearLayout text=ui.col();text.setGravity(Gravity.CENTER);TextView digits=ui.title("00:00:00",36),status=ui.caption("Choose duration");text.addView(fit(centered(digits),36),new LinearLayout.LayoutParams(ui.d(174),ui.d(49)));ui.gap(text,7);text.addView(centered(status));circle.addView(text,new FrameLayout.LayoutParams(-1,-1));main.addView(circle,new LinearLayout.LayoutParams(-1,ui.d(246)));ui.gap(main,10);
        LinearLayout controls=ui.row();if(selected==null){controls.addView(ui.button("Set timer",true,()->newTimer(false)),new LinearLayout.LayoutParams(0,ui.d(56),1));}else{String id=selected.id;TextView toggle=ui.button(selected.end>0?"Pause":"Start",true,()->toggleTimer(id));controls.addView(toggle,new LinearLayout.LayoutParams(0,ui.d(56),1));controls.addView(ui.button("Reset",false,()->resetTimer(id)),new LinearLayout.LayoutParams(0,ui.d(56),1));live.add(()->{Store.Timer t=store.timer(id);if(t==null)return;long rem=t.remaining(System.currentTimeMillis());digits.setText(Ui.duration(rem));status.setText(t.end>0?"Running":rem>0?"Ready / paused":"Finished");toggle.setText(t.end>0?"Pause":"Start");ring.progress((float)rem/Math.max(1,t.total));});}main.addView(controls);addCard(main);
        LinearLayout presets=ui.card();cardTitle(presets,"Quick presets",null);ArrayList<String> durations=store.strings("presets","[\"60\",\"300\",\"600\",\"1500\"]");LinearLayout row=null;for(int i=0;i<durations.size();i++){if(i%3==0){row=ui.row();presets.addView(row);}int seconds;try{seconds=Integer.parseInt(durations.get(i));}catch(Exception e){continue;}final int sec=seconds;String label=sec%60==0?sec/60+" min":sec<60?sec+" sec":Ui.duration(sec*1000L);row.addView(ui.chip(label,false,()->createTimer(sec,"Timer",true)),new LinearLayout.LayoutParams(0,ui.d(48),1));}presets.addView(ui.button("+ Add preset",false,()->newTimer(true)));addCard(presets);
        LinearLayout list=ui.card();cardTitle(list,"My timers",Integer.toString(timers.size()));if(timers.isEmpty())list.addView(ui.caption("Choose a preset or create a timer."));for(Store.Timer t:timers){LinearLayout r=ui.row();r.setPadding(ui.d(9),ui.d(9),ui.d(9),ui.d(9));r.setBackground(ui.neumorphic(16,true,false));r.setLayerType(View.LAYER_TYPE_SOFTWARE,null);LinearLayout label=ui.col();label.addView(ui.title(t.label,15));ui.gap(label,5);TextView v=ui.title(Ui.duration(t.remaining(System.currentTimeMillis())),23);label.addView(v);label.setOnClickListener(x->{selectedTimer=t.id;render();});label.setFocusable(true);r.addView(label,new LinearLayout.LayoutParams(0,-2,1));TextView play=ui.button(t.end>0?"Ⅱ":"▶",false,()->toggleTimer(t.id));play.setContentDescription("Start or pause "+t.label);r.addView(play,new LinearLayout.LayoutParams(ui.d(58),ui.d(50)));TextView del=ui.button("×",false,()->{Scheduler.cancelTimer(this,t.id);store.removeTimer(t.id);if(t.id.equals(selectedTimer))selectedTimer=null;render();});del.setContentDescription("Delete "+t.label);r.addView(del,new LinearLayout.LayoutParams(ui.d(50),ui.d(50)));list.addView(r);ui.gap(list,7);live.add(()->{Store.Timer current=store.timer(t.id);if(current!=null){if(t.end>0&&current.end==0){t.end=0;handler.post(this::render);}v.setText(Ui.duration(current.remaining(System.currentTimeMillis())));play.setText(current.end>0?"Ⅱ":"▶");}});}addCard(list);
    }
    void createTimer(int sec,String name,boolean start){if(sec<=0){toast("Choose a duration greater than zero");return;}Store.Timer t=new Store.Timer();t.label=name.trim().isEmpty()?"Timer":name.trim();t.total=t.remaining=sec*1000L;if(start){if(!Scheduler.exact(this)){store.put(t);selectedTimer=t.id;render();toast("Timer saved. Allow exact alarms, then tap Start.");Scheduler.requestExact(this);return;}t.end=System.currentTimeMillis()+t.total;}if(!Scheduler.timer(this,t)){t.end=0;store.put(t);toast("Timer saved — exact alarm permission required");Scheduler.requestExact(this);}selectedTimer=t.id;render();}
    void toggleTimer(String id){Store.Timer t=store.timer(id);if(t==null)return;if(t.end>0){t.remaining=t.remaining(System.currentTimeMillis());t.end=0;}else{if(!Scheduler.exact(this)){Scheduler.requestExact(this);return;}if(t.remaining<=0)t.remaining=t.total;t.end=System.currentTimeMillis()+t.remaining;}if(!Scheduler.timer(this,t)){t.end=0;store.put(t);toast("Enable exact alarms to start timer");}selectedTimer=id;render();}
    void resetTimer(String id){Store.Timer t=store.timer(id);if(t!=null){t.end=0;t.remaining=t.total;Scheduler.timer(this,t);render();}}
    void newTimer(boolean preset){LinearLayout f=form();LinearLayout r=ui.row();NumberPicker[] pick=new NumberPicker[3];String[] labels={"Hours","Minutes","Seconds"};for(int i=0;i<3;i++){LinearLayout c=ui.col();c.setGravity(Gravity.CENTER);NumberPicker n=new NumberPicker(themedContext());n.setMinValue(0);n.setMaxValue(i==0?99:59);n.setWrapSelectorWheel(true);n.setFormatter(x->String.format(Locale.US,"%02d",x));pick[i]=n;c.addView(n,new LinearLayout.LayoutParams(-1,ui.d(135)));c.addView(centered(ui.caption(labels[i])));r.addView(c,new LinearLayout.LayoutParams(0,-2,1));}f.addView(r);ui.gap(f,12);EditText label=preset?null:input(f,"Label","","Timer");dialog(preset?"New preset":"New timer",f,preset?"Save":"Start",()->{f.clearFocus();int sec=pick[0].getValue()*3600+pick[1].getValue()*60+pick[2].getValue();if(sec<=0){toast("Choose a duration greater than zero");return;}if(preset){ArrayList<String> p=store.strings("presets","[\"60\",\"300\",\"600\",\"1500\"]");if(!p.contains(""+sec))p.add(""+sec);store.strings("presets",p);render();}else createTimer(sec,label.getText().toString(),true);},preset?null:"Save only",()->{f.clearFocus();int sec=pick[0].getValue()*3600+pick[1].getValue()*60+pick[2].getValue();createTimer(sec,label.getText().toString(),false);});}
    void loadStopwatch(){swElapsed=store.p.getLong("swElapsed",0);swStart=store.p.getLong("swStart",0);if(swStart>SystemClock.elapsedRealtime())swStart=0;for(String x:store.strings("laps","[]"))try{laps.add(Long.parseLong(x));}catch(Exception ignored){}}
    void saveStopwatch(){store.p.edit().putLong("swStart",swStart).putLong("swElapsed",swElapsed).apply();ArrayList<String> ls=new ArrayList<>();for(long l:laps)ls.add(Long.toString(l));store.strings("laps",ls);}
    long elapsed(){return swElapsed+(swStart>0?Math.max(0,SystemClock.elapsedRealtime()-swStart):0);}
    LinearLayout watchControls;
    void attachWatchControls(boolean animate){
        LinearLayout row=ui.row();TextView play=ui.button(swStart>0?"Pause":elapsed()>0?"Resume":"Start",true,()->{if(swStart>0){swElapsed=elapsed();swStart=0;}else swStart=SystemClock.elapsedRealtime();saveStopwatch();render();});TextView lap=ui.button("Lap",false,()->{if(swStart>0){laps.add(elapsed());saveStopwatch();render();}else toast("Start the stopwatch first");});row.addView(lap,new LinearLayout.LayoutParams(0,ui.d(58),1));play.setPadding(0,0,0,0);
        row.addView(play,new LinearLayout.LayoutParams(0,ui.d(58),1.2f));
        row.addView(ui.button("Reset",false,()->{swStart=swElapsed=0;laps.clear();saveStopwatch();render();}),new LinearLayout.LayoutParams(0,ui.d(58),1));
        row.setBackground(new Motion.Glass(ui,26,false));
        row.setPadding(ui.d(4),ui.d(3),ui.d(4),ui.d(3));
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);
        lp.bottomMargin=ui.d(3);
        viewport.addView(row,lp);
        watchControls=row;
        if(animate){
            row.setAlpha(0);
            row.setTranslationY(ui.d(12));
            row.animate().alpha(1).translationY(0).setDuration(160).start();
        }
    }
    void stopwatchPage(){heading("Stopwatch",swStart>0?"Running":elapsed()>0?"Paused":"Ready to start",null,null);LinearLayout c=ui.card();cardTitle(c,"Elapsed time",null);FrameLayout frame=new FrameLayout(this);Ui.Dial dial=ui.new Dial(242);dial.progress(0);frame.addView(dial,new FrameLayout.LayoutParams(ui.d(242),ui.d(242),Gravity.CENTER));LinearLayout clock=ui.col();clock.setGravity(Gravity.CENTER);TextView digits=ui.title(Ui.stopwatch(elapsed()),28);clock.addView(fit(centered(digits),28),new LinearLayout.LayoutParams(ui.d(174),ui.d(42)));ui.gap(clock,6);clock.addView(centered(ui.caption("HRS  ·  MIN  ·  SEC  ·  CS")));frame.addView(clock,new FrameLayout.LayoutParams(-1,-1));c.addView(frame,new LinearLayout.LayoutParams(-1,ui.d(246)));live.add(()->{long ms=elapsed();digits.setText(Ui.stopwatch(ms));dial.progress((ms%60000)/60000f);});content.setPadding(0,0,0,ui.d(78));addCard(c);LinearLayout list=ui.card();cardTitle(list,"Laps",laps.size()+" recorded");if(laps.isEmpty())list.addView(ui.caption("Tap Lap to record your split times."));for(int i=laps.size()-1;i>=0;i--){LinearLayout r=ui.row();r.setPadding(ui.d(5),ui.d(10),ui.d(5),ui.d(10));r.addView(ui.caption("Lap "+(i+1)),new LinearLayout.LayoutParams(0,-2,1));r.addView(ui.title(Ui.stopwatch(laps.get(i)-(i>0?laps.get(i-1):0)),16));ui.gap(r,13);r.addView(ui.caption(Ui.stopwatch(laps.get(i))));list.addView(r);}addCard(list);}
    interface Selection {void pick(int index,View pressed);}
    boolean settingTone;
    void preference(LinearLayout f,String title,String key,int[] values,String[] labels,int initial){
        LinearLayout row=ui.row();
        row.setPadding(ui.d(4),0,ui.d(4),0);
        ui.weight(row,ui.title(title,15));
        TextView choice=ui.text(labels[idx(values,initial)]+"  ›",15,ui.accent,true);
        row.addView(choice);
        row.setFocusable(true);
        row.setOnClickListener(v->{
            LinearLayout list=form(),bar=ui.row();
            Dialog d=sheet(title,list,bar);
            for(int j=0;j<values.length;j++){
                int pos=j;
                list.addView(ui.button(labels[j],values[j]==store.p.getInt(key,initial),()->{
                    int before=store.p.getInt(key,initial);
                    store.p.edit().putInt(key,values[pos]).apply();
                    choice.setText(labels[pos]+"  ›");
                    d.dismiss();
                    if(key.equals("reminder")&&before!=values[pos]){
                        for(Store.Alarm a:store.alarms()){
                            if(a.useReminder&&a.enabled&&a.snoozedUntil==0&&
                               (RingService.current==null||!a.id.equals(RingService.current.id)))
                                Scheduler.alarm(this,a);
                        }
                    }
                }));
            }
            action(bar,"Cancel",false,d::dismiss);
        });
        f.addView(row,new LinearLayout.LayoutParams(-1,ui.d(52)));
    }
    private LinearLayout settingsCard(LinearLayout host,String title){
        TextView label=ui.title(title,18);
        label.setPadding(ui.d(5),ui.d(16),0,ui.d(9));
        host.addView(label);
        LinearLayout card=ui.col();
        card.setBackground(new Motion.Glass(ui,22,false));
        card.setPadding(ui.d(13),ui.d(7),ui.d(13),ui.d(7));
        host.addView(card);
        return card;
    }
    private void rule(LinearLayout host){
        View line=new View(this);
        line.setBackgroundColor(ui.dark?0x22ffffff:0x17614997);
        host.addView(line,new LinearLayout.LayoutParams(-1,Math.max(1,ui.d(.6f))));
    }
    Motion.Pills optionRow(LinearLayout host,String name,String[] items,int selected,Selection listener){
        LinearLayout row=ui.row();
        TextView label=ui.title(name,15);
        label.setPadding(ui.d(4),0,0,0);
        if(!name.isEmpty())row.addView(label,new LinearLayout.LayoutParams(0,-2,.42f));
        Motion.Pills pills=new Motion.Pills(ui,selected);
        pills.setBackground(ui.shape(ui.dark?0xff29253c:0xffe8e6f6,22));
        int pad=ui.d(3);
        pills.setPadding(pad,pad,pad,pad);
        for(int i=0;i<items.length;i++){
            int index=i;
            TextView item=ui.text(items[i],14,i==selected?ui.ink:ui.muted,true);
            item.setSelected(i==selected);
            item.setGravity(Gravity.CENTER);
            item.setFocusable(true);
            item.setContentDescription(name+", "+items[i]);
            item.setOnClickListener(v->{
                if(v.isSelected())return;
                pills.glide(index);
                for(int j=0;j<pills.getChildCount();j++){
                    TextView choice=(TextView)pills.getChildAt(j);
                    choice.setSelected(index==j);
                    choice.setTextColor(index==j?ui.ink:ui.muted);
                }
                listener.pick(index,v);
            });
            pills.addView(fit(item,14),new LinearLayout.LayoutParams(0,ui.d(39),1));
        }
        row.addView(pills,new LinearLayout.LayoutParams(0,-2,.58f));
        host.addView(row,new LinearLayout.LayoutParams(-1,ui.d(59)));
        return pills;
    }
    void settingsHeader(LinearLayout header){
        header.removeAllViews();
        header.setPadding(ui.d(6),0,0,ui.d(6));
        ui.weight(header,ui.title("Settings",27));
        int cross=ui.dark?0xff241840:Color.WHITE;
        View close=new View(this){
            final android.graphics.Paint stroke=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(android.graphics.Canvas canvas){
                float x=getWidth()/2f,y=getHeight()/2f,r=ui.d(7);
                stroke.setColor(cross);
                stroke.setStrokeWidth(ui.d(2.6f));
                stroke.setStrokeCap(android.graphics.Paint.Cap.ROUND);
                canvas.drawLine(x-r,y-r,x+r,y+r,stroke);
                canvas.drawLine(x-r,y+r,x+r,y-r,stroke);
            }
        };
        close.setContentDescription("Close settings");
        close.setBackground(new android.graphics.drawable.InsetDrawable(
            new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x33000000),
                ui.shape(ui.accent,20),null),ui.d(4)));
        close.setFocusable(true);
        close.setOnClickListener(v->closeSettings());
        header.addView(close,new LinearLayout.LayoutParams(ui.d(48),ui.d(48)));
    }
    LinearLayout access,settingsPage,settingsContent,settingsBar;
    ScrollView settingsScroll;
    boolean weatherPrompted;
    int widgetIndex;
    Object settingsBack;
    void settings(){
        if(settingsScroll!=null)return;
        live.clear();
        handler.removeCallbacks(showAdd);
        viewport=null;
        settingsPage=ui.col();
        settingsBar=ui.row();
        settingsContent=ui.col();
        settingsScroll=new ScrollView(this);
        settingsScroll.setVerticalScrollBarEnabled(false);
        settingsScroll.addView(settingsContent);
        settingsPage.addView(settingsBar);
        settingsPage.addView(settingsScroll,new LinearLayout.LayoutParams(-1,0,1));
        int side=Math.max(ui.d(16),(getResources().getDisplayMetrics().widthPixels-ui.d(580))/2);
        settingsPage.setPadding(side,ui.d(10),side,0);
        drawSettings(-1);
        setContentView(settingsPage);
        if(Build.VERSION.SDK_INT>=33){
            android.window.OnBackInvokedCallback back=this::closeSettings;
            settingsBack=back;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,back);
        }
    }
    void closeSettings(){
        if(settingsScroll==null)return;
        if(Build.VERSION.SDK_INT>=33&&settingsBack!=null){
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(
                    (android.window.OnBackInvokedCallback)settingsBack);
            settingsBack=null;
        }
        stopSample();
        settingsScroll=null;
        settingsPage=settingsBar=settingsContent=access=null;
        settingTone=false;
        render();
    }
    void drawSettings(int previous){
        getWindow().setStatusBarColor(ui.bg);
        getWindow().setNavigationBarColor(ui.bg);
        getWindow().getDecorView().setSystemUiVisibility(ui.dark?0:
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        settingsPage.setBackgroundColor(ui.bg);
        settingsHeader(settingsBar);
        fillSettings(settingsContent,previous);
    }
    void changeTheme(View pressed,boolean dark){
        if(ui.dark==dark)return;
        int[] at=new int[2];
        pressed.getLocationOnScreen(at);
        int x=at[0]+pressed.getWidth()/2,y=at[1]+pressed.getHeight()/2;
        Motion.Wipe wipe=android.animation.ValueAnimator.areAnimatorsEnabled()&&settingsPage.getWidth()>0
                ?new Motion.Wipe(settingsPage,x,y,ui,false):null;
        int from=ui.dark?1:0;
        store.p.edit().putBoolean("dark",dark).apply();
        ui=new Ui(this,dark);
        drawSettings(from);
        if(wipe!=null)wipe.show(settingsPage,(float)Math.hypot(settingsPage.getWidth(),settingsPage.getHeight()));
    }
    void fillSettings(LinearLayout f,int previous){
        f.removeAllViews();
        f.setPadding(0,0,0,ui.d(10));
        LinearLayout appearance=settingsCard(f,"Display");
        Motion.Pills theme=optionRow(appearance,"Theme",new String[]{"Light","Dark"},ui.dark?1:0,
                (i,v)->changeTheme(v,i==1));
        if(previous>=0){
            theme.leftEdge=theme.rightEdge=previous;
            theme.glide(ui.dark?1:0);
        }
        rule(appearance);
        optionRow(appearance,"Time format",new String[]{"12-hour","24-hour"},store.twelve()?0:1,(i,v)->{
            store.p.edit().putBoolean("twelve",i==0).apply();render();
        });
        rule(appearance);
        optionRow(appearance,"World clocks",new String[]{"Digital","With dial"},store.analog()?1:0,(i,v)->{
            store.p.edit().putBoolean("analog",i==1).apply();render();
        });
        rule(appearance);
        LinearLayout widgets=ui.row();
        widgets.setPadding(ui.d(4),0,ui.d(4),0);
        ui.weight(widgets,ui.title("Clock widgets",15));
        widgets.addView(ui.text("30 styles  ›",15,ui.accent,true));
        widgets.setFocusable(true);

        appearance.addView(widgets,new LinearLayout.LayoutParams(-1,ui.d(54)));
        LinearLayout alarms=settingsCard(f,"Alarms");
        FrameLayout demo=new FrameLayout(this);
        optionRow(alarms,"Stop alarm",new String[]{"Button","Swipe"},store.swipe()?1:0,
                (i,v)->{store.p.edit().putBoolean("swipe",i==1).apply();stopDemo(demo);});
        alarms.addView(ui.caption("Silent preview · Try the control below"));
        ui.gap(alarms,6);
        alarms.addView(demo,new LinearLayout.LayoutParams(-1,ui.d(65)));
        stopDemo(demo);
        ui.gap(alarms,8);
        rule(alarms);
        int[] durations={1,2,5,10,15,30};
        preference(alarms,"Ring duration","duration",durations,units(durations," min"),store.duration());
        rule(alarms);
        int[] mins={0,1,5,10,15,30,60};
        preference(alarms,"Notify before ringing","reminder",mins,
                new String[]{"Off","1 min","5 min","10 min","15 min","30 min","1 hour"},store.reminder());
        TextView hint=ui.caption("Use the notification to turn off an alarm or skip its next repeat.");
        hint.setPadding(ui.d(4),0,ui.d(4),ui.d(10));
        alarms.addView(hint);
        LinearLayout sound=settingsCard(f,"Sound & volume");
        settingTone=true;
        draft=new Store.Alarm();
        store.defaults(draft);
        draft.volume=store.defaultVolume();
        LinearLayout ringtone=ui.row();
        ringtone.setPadding(ui.d(4),ui.d(8),ui.d(4),ui.d(8));
        LinearLayout labels=ui.col();
        labels.addView(ui.title("Default sound",15));
        ui.gap(labels,4);
        toneLabel=ui.caption(draft.toneName);
        toneLabel.setMaxLines(2);
        toneLabel.setEllipsize(TextUtils.TruncateAt.END);
        labels.addView(toneLabel);
        ui.weight(ringtone,labels);
        TextView preview=ui.text("▶  Preview",14,ui.accent,true);
        preview.setGravity(Gravity.CENTER);
        preview.setFocusable(true);
        preview.setOnClickListener(v->previewTone());
        ringtone.addView(preview,new LinearLayout.LayoutParams(ui.d(95),ui.d(48)));
        ringtone.setOnClickListener(v->pickTone());
        sound.addView(ringtone);
        LinearLayout sources=ui.row();
        for(String name:new String[]{"Ringtone","Audio file"}){
            TextView source=ui.text(name,14,ui.accent,true);
            source.setGravity(Gravity.CENTER);
            source.setBackground(new android.graphics.drawable.InsetDrawable(ui.shape(ui.dark?0xff302946:0xffe6e1fb,14),ui.d(3)));
            source.setOnClickListener(v->{if(name.equals("Ringtone"))pickTone();else pickFile();});
            source.setFocusable(true);
            sources.addView(source,new LinearLayout.LayoutParams(0,ui.d(48),1));
        }
        sound.addView(sources);
        ui.gap(sound,12);
        volumeControl(sound,"Default alarm volume",store.defaultVolume(),true);
        rule(sound);
        SquashSwitch rise=toggle(sound,"Gradual volume","Start quietly and rise to the selected volume.",store.gradual());
        int[] times={10,15,30,60,120};
        preference(sound,"Increase over","riseSeconds",times,units(times," sec"),store.ramp());
        View speed=sound.getChildAt(sound.getChildCount()-1);
        speed.setVisibility(store.gradual()?View.VISIBLE:View.GONE);
        rise.setOnCheckedChangeListener((v,on)->{
            store.p.edit().putBoolean("gradual",on).apply();
            speed.setVisibility(on?View.VISIBLE:View.GONE);
        });
        int section=f.getChildCount();
        LinearLayout gallery=settingsCard(f,"Clock widgets");
        ClockWidgets.gallery(this,gallery);
        View widgetHeading=f.getChildAt(section);
        widgets.setOnClickListener(v->settingsScroll.smoothScrollTo(0,widgetHeading.getTop()));
        access=settingsCard(f,"Permissions");
        refreshAccess();
        ui.gap(f,16);
        LinearLayout tile=ui.col();
        tile.setBackground(new Motion.Glass(ui,22,false));
        tile.setPadding(ui.d(13),ui.d(10),ui.d(13),ui.d(10));
        f.addView(tile);
        LinearLayout about=ui.col();
        LinearLayout line=ui.row();
        LiveMark mark=new LiveMark(this);
        mark.setClickable(false);
        mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        line.addView(mark,new LinearLayout.LayoutParams(ui.d(54),ui.d(54)));
        ui.gap(line,12);
        LinearLayout name=ui.col();
        name.addView(ui.title("App info",17));
        String version="";
        try{
            android.content.pm.PackageInfo pkg=getPackageManager().getPackageInfo(getPackageName(),0);
            version="Version "+pkg.versionName+"  ·  Build "+pkg.versionCode;
        }catch(android.content.pm.PackageManager.NameNotFoundException ignored){}
        name.addView(ui.caption("Pixel Clock · "+version));
        ui.weight(line,name);
        TextView arrow=ui.text("›",28,ui.accent,true);
        arrow.setPadding(ui.d(6),0,ui.d(6),0);
        line.addView(arrow);
        tile.addView(line);
        tile.addView(about);
        about.setVisibility(View.GONE);
        line.setFocusable(true);
        line.setOnClickListener(v->{
            boolean expand=about.getVisibility()!=View.VISIBLE;
            about.setVisibility(expand?View.VISIBLE:View.GONE);
            arrow.animate().rotation(expand?90:0).setDuration(180).start();
            line.setSelected(expand);
            if(expand)tile.post(()->tile.requestRectangleOnScreen(
                new android.graphics.Rect(0,0,tile.getWidth(),Math.min(tile.getHeight(),ui.d(440))),false));
        });
        info(about,"What’s new","Pixel Clock adds 12 faces and panels, live widget previews and optional weather by city. Atlas follows your saved cities. Tap its page number for more cities. Tap a widget to open Pixel Clock. Widgets follow your phone’s time format.");
        info(about,"Recent updates","Adjust volume in 5% steps or use − and + for 1%. Settings apply instantly. Long-press alarms to edit or delete, or select multiple alarms and cities.");
        info(about,"Clock tools","Schedule repeating alarms with snooze, advance reminders and gradual volume. Compare local times around the world, run timers and record lap splits.");
        info(about,"Privacy & storage","Alarms, cities and preferences stay on this device. No account or analytics. Weather connects to Open-Meteo only if you opt in. Clearing app data removes your saved settings and alarms.");
        info(about,"Android 8.0 and later",getPackageName()+"  ·  Android app");
        about.addView(ui.button("Android app details",false,()->startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())))));
    }
    void info(LinearLayout card,String title,String text){
        ui.gap(card,10);
        rule(card);
        ui.gap(card,12);
        card.addView(ui.title(title,15));
        ui.gap(card,5);
        TextView body=ui.text(text,14,ui.muted,false);
        body.setLineSpacing(0,1.18f);
        card.addView(body);
    }
    void stopDemo(FrameLayout demo){
        demo.removeAllViews();
        View control=RingActivity.stopControl(ui,store.swipe(),()->{
            demo.removeAllViews();
            TextView done=ui.title("✓  Alarm stopped · Preview",15);
            done.setGravity(Gravity.CENTER);
            demo.addView(done);
            done.postDelayed(()->{if(done.isAttachedToWindow())stopDemo(demo);},1150);
        });
        demo.addView(control);
    }
    void permissionRow(String name,boolean allowed,Runnable open){
        LinearLayout line=ui.row();
        line.setPadding(ui.d(4),0,ui.d(4),0);
        ui.weight(line,ui.title(name,15));
        line.addView(ui.text(allowed?"Allowed  ›":"Set up  ›",14,allowed?ui.muted:ui.accent,true));
        line.setFocusable(true);
        line.setOnClickListener(v->open.run());
        access.addView(line,new LinearLayout.LayoutParams(-1,ui.d(53)));
    }
    void refreshAccess(){
        if(access==null)return;
        access.removeAllViews();
        if(Build.VERSION.SDK_INT>=31){
            permissionRow("Alarms & reminders",Scheduler.exact(this),()->{
                try{startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+getPackageName())));}
                catch(ActivityNotFoundException e){toast("Open Alarms & reminders in Android Settings");}
            });
            rule(access);
        }
        permissionRow("Notifications",notificationsEnabled(),this::notificationSetup);
        if(Build.VERSION.SDK_INT>=34){
            rule(access);
            permissionRow("Full-screen alerts",getSystemService(NotificationManager.class).canUseFullScreenIntent(),()->{
                try{startActivity(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,Uri.parse("package:"+getPackageName())));}
                catch(ActivityNotFoundException e){toast("Open full-screen alerts in Android Settings");}
            });
        }
    }
}
