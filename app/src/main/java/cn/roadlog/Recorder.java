package cn.roadlog;

import android.Manifest;
import android.app.*;
import android.content.Intent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
import android.location.GnssStatus;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.*;

public final class Recorder extends Service implements LocationListener {
    private RoadApp app;
    private LocationManager gps;
    private DeviceObservation.Sampler sampler;
    private HandlerThread worker;
    private Handler handler;
    private volatile String id;
    private volatile boolean stopping;
    private FixStatus request;
    private CourseMonitor compass;
    private final RecordingTrace trace=new RecordingTrace();
    private void updateTrace(){
        if(stopping||app.recordingTrace!=trace||!app.cameraRunning)return;
        try{
            if(app.db.readTrace(id,trace)){
                handler.post(this::updateTrace);
                return;
            }
            DashTrack view=trace.snapshot();
            trace.latest=view.points.isEmpty()||view.end()!=lastFixTime?null:view;
        }catch(RuntimeException failure){
            // A missing instrument must never stop GPS logging.
            trace.latest=null;
        }
    }
    private long lastFixTime;
    private boolean satelliteListener,screenListener;
    private volatile int count;
    private static final String CHANNEL="recording";

    @Override public void onCreate(){
        super.onCreate();
        app=(RoadApp)getApplication();
        gps=getSystemService(LocationManager.class);
        sampler=new DeviceObservation.Sampler(this);
        worker=new HandlerThread("GPS-writer");
        worker.start();
        handler=new Handler(worker.getLooper());
        getSystemService(NotificationManager.class).createNotificationChannel(
            new NotificationChannel(CHANNEL,"行程记录",NotificationManager.IMPORTANCE_LOW));
    }

    // Satellite counts only inform the waiting screen. Never save or infer coordinates from them.
    private final GnssStatus.Callback satellites=new GnssStatus.Callback(){
        @Override public void onSatelliteStatusChanged(GnssStatus status){
            if(!stopping&&request.last<0)request.satellites=status.getSatelliteCount();
        }
    };
    private final BroadcastReceiver screen=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){
            if(stopping)return;
            if(Intent.ACTION_POWER_CONNECTED.equals(intent.getAction())&&app.drive.owns(id)){
                app.drive.clearStop();
                showStop(false);
            }
            if(Intent.ACTION_SCREEN_OFF.equals(intent.getAction()))app.events.add("gps","SCREEN_OFF",id,count);
            if(Intent.ACTION_SCREEN_ON.equals(intent.getAction()))app.events.add("gps","SCREEN_ON",id,count);
        }
    };
    private void observe(){
        try{
            IntentFilter filter=new IntentFilter(Intent.ACTION_SCREEN_OFF);
            filter.addAction(Intent.ACTION_SCREEN_ON);
            filter.addAction(Intent.ACTION_POWER_CONNECTED);
            if(Build.VERSION.SDK_INT>=33)registerReceiver(screen,filter,null,handler,Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(screen,filter,null,handler);
            screenListener=true;
            boolean on=getSystemService(PowerManager.class).isInteractive();
            app.events.add("gps",on?"SCREEN_ON":"SCREEN_OFF",id,count);
        }catch(RuntimeException unavailable){app.events.add("gps","SCREEN_UNKNOWN",id,0);}
        try{
            if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED)return;
            satelliteListener=Build.VERSION.SDK_INT>=30
                ?gps.registerGnssStatusCallback(handler::post,satellites)
                :gps.registerGnssStatusCallback(satellites,handler);
        }catch(SecurityException revoked){satelliteListener=false;}
        catch(RuntimeException unavailable){satelliteListener=false;}
    }
    private synchronized void stopSatellites(){
        if(!satelliteListener)return;
        satelliteListener=false;
        try{gps.unregisterGnssStatusCallback(satellites);}catch(RuntimeException ignored){}
    }

    private Notification notice(String text){
        Intent open=new Intent(this,MainActivity.class).setAction(getPackageName()+".RETURN")
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent back=PendingIntent.getActivity(this,1,open,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this,CHANNEL)
            .setSmallIcon(R.drawable.recording).setContentTitle("正在记录")
            .setContentText(text+" · 点按返回记录页").setOngoing(true)
            .setOnlyAlertOnce(true).setContentIntent(back).build();
    }
    private void update(String text){
        if(!stopping)getSystemService(NotificationManager.class).notify(1,notice(text));
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(id!=null){app.starting=false;return START_NOT_STICKY;}
        try {
            startForeground(1,notice("正在获取定位"));
            boolean automatic=intent!=null&&intent.getBooleanExtra("automatic",false);
            if(automatic&&(!app.drive.starting()||app.db.unfinished()||app.externalPower()!=1)){
                app.manual("AUTO_CANCEL");stopSelf();return START_NOT_STICKY;
            }
            synchronized(app.drive){
                if(automatic&&!app.drive.starting()){stopSelf();return START_NOT_STICKY;}
                id=app.db.start();
                app.autoSaved="";
                if(automatic&&app.drive.started(id))app.events.add("gps","AUTO_POWER",id,0);
            }
            app.lastFailure="";
            app.recordingTrace=trace;
            app.request=request=new FixStatus(SystemClock.elapsedRealtime());
            app.compass=compass=new CourseMonitor(this,handler);
            observe();
            gps.requestLocationUpdates(LocationManager.GPS_PROVIDER,2000,0,this,worker.getLooper());
            handler.postDelayed(watch,5000);
            app.cameraLink.begin(id);
            handler.post(this::updateTrace);
        } catch(SecurityException ex) {fail("PERMISSION_DENIED");}
          catch(RuntimeException ex) {fail("START_FAIL");}
        finally {app.starting=false;}
        return START_NOT_STICKY;
    }
    private final Runnable watch=new Runnable(){
        @Override public void run(){
            if(stopping)return;
            if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){
                fail("PERMISSION_DENIED");return;
            }
            if(request.age(SystemClock.elapsedRealtime())>FixStatus.LIMIT_MS)lost();
            else if(counting&&app.drive.remaining(SystemClock.elapsedRealtime())<0)showStop(false);
            handler.postDelayed(this,5000);
        }
    };
    private void lost(){
        if(request.missing||stopping)return;
        request.missing=true;
        if(compass!=null)compass.clear();
        if(app.drive.owns(id))app.drive.clearStop();
        showStop(false);
        if(request.last<0){
            app.events.add("gps","FIRST_WAIT",id,0);
            update("仍在等待本段首个定位");
            return;
        }
        try { app.db.signalLost(); }
        catch(RuntimeException ex){fail("STORAGE_ERROR");return;}
        app.events.add("gps","SIGNAL_LOST",id,count);
        update("暂时无定位，已保留先前轨迹");
    }
    private boolean counting;
    private void showStop(boolean active){
        if(counting==active)return;
        counting=active;
        app.events.add("gps",active?"AUTO_STILL":"AUTO_RESUME",id,count);
        if(!request.missing)update(active?"已断电，持续静止 10 分钟后保存":"定位正常");
    }
    private void checkStop(Location fix){
        if(fix.hasSpeed()&&fix.getSpeed()>1.5f)app.movingUntil=fix.getElapsedRealtimeNanos()/1_000_000L+8000L;
        if(!app.drive.owns(id)||app.drive.held()){showStop(false);return;}
        int power=app.externalPower();
        long now=SystemClock.elapsedRealtime();
        synchronized(app.drive){
            if(stopping||!app.drive.owns(id))return;
            boolean done=app.drive.observe(id,now,fix.getElapsedRealtimeNanos()/1_000_000L,power,
                fix.hasSpeed()?fix.getSpeed():Double.NaN,fix.hasAccuracy()?fix.getAccuracy():Double.NaN,
                fix.getLatitude(),fix.getLongitude());
            if(!done){showStop(app.drive.remaining(now)>=0);return;}
            if(app.externalPower()!=0){app.drive.clearStop();showStop(false);return;}
            synchronized(app.db){
                if(!id.equals(app.db.recording()))return;
                app.db.stop(true);
            }
            stopping=true;
            app.autoSaved=id;
            app.drive.reset();
            app.events.add("gps","AUTO_END",id,count);
            stopSelf();
        }
    }
    @Override public void onLocationChanged(Location location){
        if(stopping||!request.accepts(location.getElapsedRealtimeNanos(),SystemClock.elapsedRealtimeNanos()))return;
        try{
            if(!app.db.append(id,location,sampler.sample(),compass.profile(location)))return;
            compass.accepted(location);
            request.anchor(location.getElapsedRealtimeNanos(),location.getTime());
            boolean first=request.last<0,recovered=request.missing;
            lastFixTime=location.getTime();
            updateTrace();
            request.received(SystemClock.elapsedRealtime());
            count++;
            if(first)stopSatellites();
            if(first||recovered){
                update("定位正常");
                app.events.add("gps",first?"FIRST_FIX":"SIGNAL_BACK",id,count);
            }
            checkStop(location);
        } catch(RuntimeException e){fail("STORAGE_ERROR");}
    }
    @Override public void onProviderDisabled(String name){
        if(stopping)return;
        app.events.add("gps","GPS_OFF",id,count);
        if(request.last>=0)lost();
        update("系统定位已关闭");
    }
    @Override public void onProviderEnabled(String name){
        if(stopping)return;
        app.events.add("gps","GPS_ON",id,count);
        update("正在获取定位");
    }
    @Override public void onStatusChanged(String provider,int status,Bundle extras){}
    private void fail(String reason){
        stopping=true;
        try{
            if(id!=null)app.db.interrupt(reason);
            else app.events.add("gps",reason,null,0);
        }catch(RuntimeException e){app.storageFault=true;}
        app.manual("AUTO_CANCEL");
        app.lastFailure=reason;
        stopSelf();
    }
    @Override public void onDestroy(){
        stopping=true;app.starting=false;
        if(app.request==request)app.request=null;
        if(app.recordingTrace==trace)app.recordingTrace=null;
        if(app.compass==compass)app.compass=null;
        if(compass!=null)compass.close();
        if(id!=null)app.cameraLink.end();
        if(app.drive.owns(id))app.manual("AUTO_CANCEL");
        stopSatellites();
        if(screenListener)try{unregisterReceiver(screen);}catch(IllegalArgumentException ignored){}
        handler.removeCallbacksAndMessages(null);
        try { gps.removeUpdates(this); }catch(SecurityException ignored){}
        worker.quitSafely();
        try { synchronized(app.db){if(id!=null&&id.equals(app.db.recording()))app.db.interrupt("SERVICE_STOPPED");} }
        catch(RuntimeException e){app.storageFault=true;}
        if(id!=null){
            if(request!=null && request.last<0)app.events.add("gps","NO_FIX",id,0);
            else if(request!=null && request.age(SystemClock.elapsedRealtime())>FixStatus.LIMIT_MS)
                app.events.add("gps","TAIL_GAP",id,count);
            app.events.add("gps","SEGMENT",id,count);
        }
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent){return null;}
}
