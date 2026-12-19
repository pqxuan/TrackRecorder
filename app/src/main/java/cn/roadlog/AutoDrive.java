package cn.roadlog;

/** Per-trip opt-in. Timers use elapsed realtime, never wall time or app persistence. */
final class AutoDrive {
    static final long ARM_MS=30*60_000L,START_MS=10_000L,STOP_MS=10*60_000L;
    private long stillSince=-1,lastFix=-1;
    private double anchorLat,anchorLon;
    private String mode="manual";
    private long armed,connected=-1,previous=-1;
    private String trip;
    private boolean held;

    synchronized String mode(){return mode;}
    synchronized boolean ready(){return mode.equals("ready");}
    synchronized boolean starting(){return mode.equals("starting");}
    synchronized boolean arm(long now){
        if(!mode.equals("manual"))return false;
        armed=now;connected=previous=-1;mode="ready";return true;
    }
    synchronized boolean reset(){
        boolean changed=!mode.equals("manual");
        clearStop();held=false;mode="manual";trip=null;connected=previous=-1;
        return changed;
    }
    synchronized boolean cancelWaiting(){
        if(!ready()&&!starting())return false;
        return reset();
    }
    synchronized int countdown(long now){
        if(!ready()||connected<0)return -1;
        return (int)Math.max(0,(connected+START_MS-now+999)/1000);
    }
    synchronized boolean pulse(long now,boolean foreground,boolean power){
        if(!ready())return false;
        if(!foreground||now-armed>=ARM_MS||now<armed){reset();return false;}
        if(previous<0||now-previous>5000||!power)connected=-1;
        previous=now;
        if(!power)return false;
        if(connected<0)connected=now;
        if(now-connected<START_MS)return false;
        mode="starting";
        return true;
    }
    synchronized boolean started(String id){
        if(!starting())return false;
        mode="driving";trip=id;
        return true;
    }
    synchronized boolean held(){return held;}
    synchronized boolean hold(String id,boolean value){
        if(!owns(id)||held==value)return false;
        held=value;
        clearStop();
        return true;
    }
    synchronized void clearStop(){
        stillSince=lastFix=-1;
        anchorLat=anchorLon=0;
    }
    synchronized int remaining(long now){
        if(stillSince<0||now-lastFix>FixStatus.LIMIT_MS)return -1;
        return (int)Math.max(0,(stillSince+STOP_MS-now+999)/1000);
    }
    // Only a newly persisted, recent fix may finish a trip. No timer callback can save it.
    synchronized boolean observe(String id,long now,long measured,int power,double speed,double accuracy,
                                 double lat,double lon){
        if(held||!owns(id))return false;
        if(power!=0||!(speed>=0&&speed<=0.7&&accuracy>0&&accuracy<=20)||
            !(Math.abs(lat)<=90&&Math.abs(lon)<=180)||measured>now||now-measured>5000||
            measured<=lastFix){
            clearStop();return false;
        }
        if(stillSince<0||measured-lastFix>FixStatus.LIMIT_MS||moved(lat,lon)){
            stillSince=measured;
            anchorLat=lat;anchorLon=lon;
        }
        lastFix=measured;
        return measured-stillSince>=STOP_MS;
    }
    private boolean moved(double lat,double lon){
        double y=Math.sin(Math.toRadians(lat-anchorLat)/2),x=Math.sin(Math.toRadians(lon-anchorLon)/2);
        double radius=Math.sin(30.0/(2*6371000));
        return y*y+Math.cos(Math.toRadians(anchorLat))*Math.cos(Math.toRadians(lat))*x*x>radius*radius;
    }
    synchronized boolean owns(String id){return id!=null&&id.equals(trip);}
}
