package cn.roadlog;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.os.Handler;
import android.os.SystemClock;

/** Owned by one recording segment. No magnetometer alignment or display-rotation assumption. */
final class CourseMonitor implements SensorEventListener {
    static final class Reading {
        final double degrees;
        final boolean gyro,stopped;
        Reading(double degrees,boolean gyro,boolean stopped){
            this.degrees=degrees;this.gyro=gyro;this.stopped=stopped;
        }
    }
    private final GyroCourse gyro=new GyroCourse();
    private final SensorManager sensors;
    private final Handler handler;
    private boolean listening,closed;
    private long gravityMs,fixMs;
    private float gx,gy,gz;
    private Location previous;
    private double heading=Double.NaN,reported=Double.NaN;
    private boolean stopped;
    CourseMonitor(Context context,Handler handler){
        sensors=context.getSystemService(SensorManager.class);this.handler=handler;
    }
    private void start(){
        if(closed||listening||sensors==null)return;
        try{
            Sensor up=sensors.getDefaultSensor(Sensor.TYPE_GRAVITY);
            Sensor spin=sensors.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
            if(up==null||spin==null)return;
            listening=sensors.registerListener(this,up,50000,handler)
                &&sensors.registerListener(this,spin,50000,handler);
            if(!listening)sensors.unregisterListener(this);
        }catch(RuntimeException unsupported){
            try{sensors.unregisterListener(this);}catch(RuntimeException ignored){}
            listening=false;
        }
    }
    private void stop(){
        if(listening)try{sensors.unregisterListener(this);}catch(RuntimeException ignored){}
        listening=false;gyro.reset();gravityMs=0;
    }
    @Override public synchronized void onSensorChanged(SensorEvent e){
        if(!listening||closed)return;
        long t=e.timestamp/1000000L;
        if(e.sensor.getType()==Sensor.TYPE_GRAVITY){
            gx=e.values[0];gy=e.values[1];gz=e.values[2];gravityMs=t;
        }else if(gravityMs>0&&Math.abs(t-gravityMs)<=400){
            gyro.rate(t,e.values[0],e.values[1],e.values[2],gx,gy,gz);
        }else gyro.reset();
    }
    @Override public synchronized void onAccuracyChanged(Sensor sensor,int accuracy){
        if(accuracy==SensorManager.SENSOR_STATUS_UNRELIABLE)gyro.reset();
    }
    static double bearing(Location p){
        return GyroCourse.fix(p.hasSpeed()?p.getSpeed():Double.NaN,p.hasAccuracy()?p.getAccuracy():Double.NaN,
            p.hasBearing()?p.getBearing():Double.NaN,p.hasBearingAccuracy()?p.getBearingAccuracyDegrees():Double.NaN);
    }
    synchronized String profile(Location fix){
        return gyro.profile(fixMs,fix.getElapsedRealtimeNanos()/1000000L,reported,bearing(fix));
    }
    synchronized void accepted(Location p){
        if(closed)return;
        long ms=p.getElapsedRealtimeNanos()/1000000L,dt=ms-fixMs;
        stopped=p.hasSpeed()&&p.getSpeed()>=0&&p.getSpeed()<1.5;
        heading=reported=bearing(p);
        boolean reliable=GyroCourse.usable(p.hasSpeed()?p.getSpeed():Double.NaN,p.hasAccuracy()?p.getAccuracy():Double.NaN);
        if(reliable&&previous!=null&&dt>0&&dt<=5000&&previous.hasAccuracy()&&previous.getAccuracy()<=25
            &&!Double.isFinite(heading)){
            double d=previous.distanceTo(p);
            if(d>=Math.max(4,Math.max(previous.getAccuracy(),p.getAccuracy()))&&d<=dt*.068)
                heading=GyroCourse.wrap(previous.bearingTo(p));
        }
        fixMs=ms;previous=p;
        if(reliable)start();else stop();
    }
    synchronized Reading read(){
        long now=SystemClock.elapsedRealtime();
        if(closed||previous==null||now<fixMs||now-fixMs>5000)return null;
        double delta=gyro.correction(fixMs,now);
        if(!Double.isFinite(heading)||!Double.isFinite(delta))return new Reading(heading,false,stopped);
        return new Reading(GyroCourse.wrap(heading+delta),true,false);
    }
    synchronized void clear(){previous=null;reported=heading=Double.NaN;stop();}
    synchronized void close(){closed=true;clear();}
}
