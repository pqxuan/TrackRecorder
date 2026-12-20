package cn.roadlog;

import android.app.Application;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import java.io.File;

public final class RoadApp extends Application {
    final AutoDrive drive=new AutoDrive();
    int externalPower(){
        try{
            android.content.Intent battery=registerReceiver(null,new android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED));
            if(battery==null)return -1;
            int value=battery.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED,-1);
            return value<0?-1:value==0?0:1;
        }catch(RuntimeException unavailable){return -1;}
    }
    void manual(String reason){
        if(drive.reset())events.add("gps",reason,null,0);
    }
    Trips db;
    Orders orders;
    // Visibility only. Leave existing order data and backup semantics untouched.
    boolean rides(){return getSharedPreferences("features",MODE_PRIVATE).getBoolean("rides",true);}
    final OriginalMarks.NextIncome nextIncome=new OriginalMarks.NextIncome();
    void setRides(boolean on){
        if(!on)nextIncome.set(null);
        getSharedPreferences("features",MODE_PRIVATE).edit().putBoolean("rides",on).apply();
    }
    OfflineMaps maps;
    volatile DashTrack pendingTrack;
    Events events;
    File movies;
    CopyMovies copies;
    volatile boolean online;
    volatile boolean storageFault;
    volatile FixStatus request;
    volatile RecordingTrace recordingTrace;
    volatile CourseMonitor compass;
    CourseMonitor.Reading direction(){
        CourseMonitor source=compass;
        FixStatus fix=request;
        return source!=null&&fix!=null&&fix.valid(android.os.SystemClock.elapsedRealtime())?source.read():null;
    }
    volatile boolean starting;
    volatile long movingUntil;
    RecordingBubble bubble;
    volatile boolean cameraRunning;
    CameraLink cameraLink;
    volatile String cameraTrip;
    volatile long cameraSince;
    volatile int cameraRate;
    volatile CameraFeed feed;
    volatile DashHud activeStamp;
    volatile String cameraMessage="尚未开始录像";
    boolean moving(){return android.os.SystemClock.elapsedRealtime()<movingUntil;}
    volatile boolean transferring;
    volatile String autoSaved="";
    volatile String lastFailure="";

    @Override public void onCreate() {
        super.onCreate();
        events=new Events(this);
        cameraLink=new CameraLink(this);
        new File(getCacheDir(),"trip.gpx").delete();
        new File(getCacheDir(),"quality.json").delete();
        File[] previews=getCacheDir().listFiles((d,name)->name.matches("dash-[a-f0-9-]{36}[.]mp4([.]part)?"));
        if(previews!=null)for(File file:previews)file.delete();
        File[] stages=getCacheDir().listFiles((d,name)->name.startsWith("migration-")&&name.contains(".db"));
        if(stages!=null)for(File file:stages)file.delete();
        db=new Trips(this,events);
        orders=new Orders(this,"orders.db");
        maps=new OfflineMaps(this,"offline.db");
        copies=new CopyMovies(this);
        movies=new File(getFilesDir(),"movies");
        movies.mkdirs();
        MovieFiles.clearParts(movies);
        MovieFiles.clearParts(copies.directory());
        try { db.open(); }
        catch(RuntimeException e) { storageFault=true; events.add("system","STORAGE_ERROR",null,0); }
        if(!storageFault)try{
            copies.forgetExpiredPlans(db.storedIds());
        }catch(RuntimeException e){events.add("system","STORAGE_ERROR",null,0);}
        ConnectivityManager cm=getSystemService(ConnectivityManager.class);
        cm.registerDefaultNetworkCallback(new ConnectivityManager.NetworkCallback() {
            @Override public void onCapabilitiesChanged(Network network,NetworkCapabilities caps) {
                update(caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED));
            }
            @Override public void onLost(Network network) {update(false);}
            private void update(boolean ok) {
                if(online!=ok)events.add("map",ok?"NETWORK_ON":"NETWORK_OFF",null,0);
                online=ok;
            }
        });
    }
}
