package cn.roadlog;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.location.Location;
import android.os.SystemClock;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.InputStream;
import java.util.Scanner;
import java.util.UUID;

final class Trips extends SQLiteOpenHelper {
    private final Context context;
    private final Events events;
    private SQLiteDatabase db;

    Trips(Context context, Events events) {
        this(context,events,"road.db");
    }
    Trips(Context context, Events events, String name) {
        super(context,name,null,5);
        this.context=context;
        this.events=events;
        setWriteAheadLoggingEnabled(true);
    }
    @Override public void onConfigure(SQLiteDatabase db) { db.setForeignKeyConstraintsEnabled(true); }
    @Override public void onCreate(SQLiteDatabase db) {
        applySql(db,"schema.sql");
        onUpgrade(db,1,5);
    }
    private void applySql(SQLiteDatabase db,String filename) {
        try (InputStream in=context.getAssets().open(filename); Scanner s=new Scanner(in,"UTF-8").useDelimiter(";")) {
            while(s.hasNext()){
                String sql=s.next().trim();
                if (!sql.isEmpty()&&!sql.startsWith("PRAGMA")) db.execSQL(sql);
            }
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
    @Override public void onUpgrade(SQLiteDatabase db,int from,int to) {
        if (from<1 || from>=to || to>5) throw new IllegalStateException("SCHEMA");
        for(int version=from+1;version<=to;version++)applySql(db,"migrate-"+version+".sql");
    }

    // Run exactly once on process creation. Activity recreation must not interrupt a running service.
    synchronized void open() {
        db=getWritableDatabase();
        String unfinished=recording();
        if(unfinished!=null){
            String reason="INTERRUPTED";
            if(android.os.Build.VERSION.SDK_INT>=30){
                try(Cursor row=db.rawQuery("SELECT updated FROM trips WHERE id=?",new String[]{unfinished})){
                    if(row.moveToFirst())reason=exitReason(row.getLong(0));
                }
            }
            interrupt(reason);
        }
        db.execSQL("UPDATE trips SET job='retry' WHERE job='working'");
        db.delete("trips","deleted < ?",new String[]{String.valueOf(now()-7L*86400000)});
    }
    private String exitReason(long lastWrite){
        if(android.os.Build.VERSION.SDK_INT<30)return "INTERRUPTED";
        try{
            android.app.ActivityManager am=context.getSystemService(android.app.ActivityManager.class);
            String process=context.getApplicationInfo().processName;
            for(android.app.ApplicationExitInfo info:am.getHistoricalProcessExitReasons(context.getPackageName(),0,8)){
                if(!process.equals(info.getProcessName()))continue;
                return ExitReason.classify(lastWrite,now(),info.getTimestamp(),process,info.getProcessName(),info.getReason());
            }
        }catch(RuntimeException unavailable){ /* recovery does not depend on system history */ }
        return "INTERRUPTED";
    }
    private static long now(){return System.currentTimeMillis();}
    private static long uptime(){return SystemClock.elapsedRealtime();}
    private String active(String state){
        try(Cursor c=db.rawQuery("SELECT id FROM trips WHERE "+(state==null?"state!='saved'":"state=?"),
            state==null?null:new String[]{state})){return c.moveToFirst()?c.getString(0):null;}
    }
    synchronized java.util.HashSet<String> storedIds(){
        java.util.HashSet<String> ids=new java.util.HashSet<>();
        try(Cursor row=db.rawQuery("SELECT id FROM trips",null)){
            while(row.moveToNext())ids.add(row.getString(0));
        }
        return ids;
    }
    synchronized String idleStatus(){
        if(active("paused")!=null)return "已暂停";
        if(active("interrupted")!=null)return "已中断";
        return "未记录";
    }
    synchronized boolean unfinished(){return active(null)!=null;}
    synchronized String recording(){return active("recording");}

    synchronized String start(){
        String id=active(null);
        if(id!=null&&recording()!=null)return id;
        boolean initial=id==null;
        long stamp=now(),since=uptime();
        if(initial)id=UUID.randomUUID().toString();
        db.beginTransaction();
        try{
            if(initial){
                db.execSQL("INSERT INTO trips(id,state,started,updated,since) VALUES(?,'recording',?,?,?)",
                    new Object[]{id,stamp,stamp,since});
            }else{
                db.execSQL("UPDATE trips SET pending=CASE state WHEN 'paused' THEN 'pause' ELSE 'crash' END,"+
                    "state='recording',reason='',base=elapsed,since=?,updated=? WHERE id=?",new Object[]{since,stamp,id});
            }
            db.execSQL("INSERT INTO fix_sessions(trip,initial,since) VALUES(?,?,?)",
                new Object[]{id,initial?1:0,since});
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
        events.add("gps",initial?"START":"RESUME",id,0);
        return id;
    }
    synchronized void interrupt(String reason){
        String id=recording();
        if(id==null)return;
        db.beginTransaction();
        try{
            // A crash may cross a reboot. The prior process's end time is unknowable.
            db.execSQL("UPDATE fix_sessions SET outcome='interrupted' WHERE trip=? AND outcome='open'",new Object[]{id});
            db.execSQL("UPDATE trips SET state='interrupted',reason=? WHERE id=?",new Object[]{reason,id});
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
        events.add("gps",reason,id,0);
    }
    synchronized String stop(boolean save){
        String id=active(null);
        if (id==null) return null;
        if (!save && recording()==null) return id;
        long end=uptime();
        db.beginTransaction();
        try{
            // Before closing a trip, elapsed-base still points to the last committed fix.
            db.execSQL("UPDATE fix_sessions SET durationMs=max(0,?-since),outcome=?,"+
                "tailMs=CASE WHEN firstMs IS NOT NULL THEN max(0,?-since-"+
                "(SELECT elapsed-base FROM trips WHERE id=fix_sessions.trip)) END WHERE trip=? AND outcome='open'",
                new Object[]{end,save?"save":"pause",end,id});
            db.execSQL("UPDATE trips SET elapsed=CASE WHEN state='recording' THEN base+max(0,?-since) ELSE elapsed END,"+
                "updated=CASE WHEN state='recording' THEN ? ELSE updated END,state=? WHERE id=?",
                new Object[]{end,now(),save?"saved":"paused",id});
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
        events.add("gps",save?"SAVE":"PAUSE",id,0);
        return id;
    }

    synchronized JSONArray sessions(String id) throws JSONException {
        JSONArray result=new JSONArray();
        try(Cursor c=db.rawQuery("SELECT initial,firstMs,durationMs,tailMs,outcome FROM fix_sessions "+
                "WHERE trip=? ORDER BY seq",new String[]{id})){
            while(c.moveToNext()){
                JSONObject row=new JSONObject();
                for(int i=0;i<c.getColumnCount();i++)row.put(c.getColumnName(i),value(c,i));
                result.put(row);
            }
        }
        return result;
    }

    synchronized void signalLost(){
        db.execSQL("UPDATE trips SET pending='lost' WHERE state='recording' AND pending IS NULL AND count>0");
    }
    boolean append(String id,Location fix){
        return append(id,fix,new DeviceObservation());
    }

    boolean append(String id,Location fix,DeviceObservation sample){
        return append(id,fix,sample,null);
    }
    synchronized boolean append(String id,Location fix,DeviceObservation sample,String turnProfile){
        if (id==null) return false;
        db.beginTransaction();
        try (Cursor c=db.rawQuery("SELECT count,last,pending FROM trips WHERE id=? AND state='recording'",new String[]{id})){
            if (!c.moveToFirst()) return false;
            int seq=c.getInt(0);
            long t=fix.getTime(),dt=t-c.getLong(1);
            if (t<=0 || (seq>0 && dt<=0)) return false;
            String cut=seq==0?null:c.getString(2);
            if (seq>0&&cut==null&&dt>15000) cut="lost";
            double bearing=CourseMonitor.bearing(fix);
            db.execSQL("INSERT INTO points(trip,seq,lat,lon,t,v,a,h,cut,screenOff,saver,battery,plugged,temp,verticalAccuracy,bearing,turnProfile) "+
                "VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",new Object[]{id,seq,fix.getLatitude(),
                fix.getLongitude(),t,fix.hasSpeed()?fix.getSpeed():null,fix.hasAccuracy()?fix.getAccuracy():null,
                fix.hasAltitude()?fix.getAltitude():null,cut,
                sample.screenOff,sample.saver,sample.battery,sample.plugged,sample.temp,
                fix.hasAltitude()&&fix.hasVerticalAccuracy()&&Float.isFinite(fix.getVerticalAccuracyMeters())
                    &&fix.getVerticalAccuracyMeters()>=0?fix.getVerticalAccuracyMeters():null,
                Double.isFinite(bearing)?bearing:null,cut==null&&seq>0&&dt<=5000?turnProfile:null});
            long received=uptime();
            if(seq==0 || "pause".equals(cut) || "crash".equals(cut)){
                db.execSQL("UPDATE fix_sessions SET firstMs=max(0,?-since) WHERE trip=? AND outcome='open' AND firstMs IS NULL",
                    new Object[]{received,id});
            }
            db.execSQL("UPDATE trips SET updated=?,last=?,count=count+1,pending=NULL,elapsed=base+max(0,?-since),"+
                "gaps=gaps+? WHERE id=?",new Object[]{now(),t,received,cut==null?0:1,id});
            db.setTransactionSuccessful();
            if(cut!=null||seq%300==0) events.add("gps","lost".equals(cut)?"GAP":"POINTS",id,seq+1);
            return true;
        } finally { db.endTransaction(); }
    }

    synchronized JSONArray list(boolean trash) throws JSONException {
        JSONArray out=new JSONArray();
        try (Cursor c=db.rawQuery("SELECT id,state,started,updated,last,elapsed,meters,count,gaps,options,job,reason,base,since "+
             "FROM trips WHERE deleted IS "+(trash?"NOT ":"")+"NULL ORDER BY state='saved',started DESC",null)){
            while(c.moveToNext()){
                JSONObject row=new JSONObject();
                for(int i=0;i<12;i++)row.put(c.getColumnName(i),value(c,i));
                if("recording".equals(c.getString(1)))row.put("elapsed",c.getLong(12)+Math.max(0,uptime()-c.getLong(13)));
                out.put(row);
            }
        }
        return out;
    }
    private static Object value(Cursor c,int col){
        switch (c.getType(col)){
            case Cursor.FIELD_TYPE_FLOAT: return c.getDouble(col);
            case Cursor.FIELD_TYPE_INTEGER: return c.getLong(col);
            case Cursor.FIELD_TYPE_STRING: return c.getString(col);
            default: return JSONObject.NULL;
        }
    }
    // Called only on the GPS worker. Resume at the next raw sequence number after each batch.
    synchronized boolean readTrace(String id,RecordingTrace trace){
        int before=trace.seen;
        try(Cursor c=db.rawQuery("SELECT t,lat,lon,v,a,h,verticalAccuracy,cut FROM points "+
                "WHERE trip=? AND seq>=? ORDER BY seq LIMIT 512",new String[]{id,String.valueOf(before)})){
            while(c.moveToNext())trace.add(c.getLong(0),c.getDouble(1),c.getDouble(2),
                c.isNull(3)?Double.NaN:c.getDouble(3),c.isNull(4)?Double.NaN:c.getDouble(4),
                c.isNull(5)?Double.NaN:c.getDouble(5),c.isNull(6)?Double.NaN:c.getDouble(6),!c.isNull(7));
        }
        return trace.seen-before==512;
    }
    synchronized JSONArray points(String id,int from) throws JSONException{
        JSONArray result=new JSONArray();
        try(Cursor c=db.rawQuery("SELECT lat,lon,t,v,a,h,cut,screenOff,saver,battery,plugged,temp,verticalAccuracy,bearing,turnProfile FROM points WHERE trip=? AND seq>=? ORDER BY seq LIMIT 1500",
            new String[]{id,String.valueOf(from)})){
            while(c.moveToNext()){
                JSONObject p=new JSONObject();
                for(int i=0;i<c.getColumnCount();i++){
                    if(i<7||!c.isNull(i))p.put(c.getColumnName(i),value(c,i));
                }
                result.put(p);
            }
        }
        return result;
    }
    synchronized String importTrack(JSONObject data) throws JSONException{
        if (recording()!=null) throw new IllegalStateException("BUSY");
        JSONArray pts=data.getJSONArray("points");
        String id=UUID.randomUUID().toString();
        db.beginTransaction();
        try{
            int size=pts.length();
            long first=pts.getJSONObject(0).getLong("t"),last=pts.getJSONObject(size-1).getLong("t");
            db.execSQL("INSERT INTO trips(id,state,started,updated,last,elapsed,meters,count,gaps) "+
                "VALUES(?,'saved',?,?,?,?,?,?,?)",new Object[]{id,first,last,last,data.getLong("elapsed"),
                    data.getDouble("meters"),size,data.getInt("gaps")});
            for(int i=0;i<size;i++){
                JSONObject p=pts.getJSONObject(i);
                ContentValues v=new ContentValues();
                v.put("trip",id);v.put("seq",i);v.put("t",p.getLong("t"));
                for(String k:new String[]{"lat","lon","v","a","h","verticalAccuracy","bearing"})if(!p.isNull(k))v.put(k,p.getDouble(k));
                if(!p.isNull("cut")) v.put("cut",p.getString("cut"));
                db.insertOrThrow("points",null,v);
            }
            db.setTransactionSuccessful();
            events.add("gps","IMPORT",id,size);
        } finally {db.endTransaction();}
        return id;
    }
    synchronized void distance(String id,double meters){
        db.execSQL("UPDATE trips SET meters=? WHERE id=?",new Object[]{meters,id});
    }
    synchronized void trash(String id,boolean remove){
        db.execSQL("UPDATE trips SET deleted=? WHERE id=? AND state='saved'",new Object[]{remove?now():null,id});
        events.add("gps",remove?"TRASH":"RESTORE",id,0);
    }
    synchronized void settings(String id,String value){
        db.execSQL("UPDATE trips SET options=? WHERE id=?",new Object[]{value,id});
    }
    synchronized void clearCompletedJob(String id){
        db.execSQL("UPDATE trips SET job='' WHERE id=? AND job='done'",new Object[]{id});
    }
    synchronized void job(String id,String stage){
        db.execSQL("UPDATE trips SET job=? WHERE id=?",new Object[]{stage,id});
    }
}
