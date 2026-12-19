package cn.roadlog;

import android.Manifest;
import android.app.ActivityManager;
import android.app.NotificationManager;
import android.content.Intent;
import android.os.*;
import android.webkit.JavascriptInterface;
import org.json.*;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.UUID;

public final class Bridge {
    private final MainActivity activity;
    private final RoadApp app;
    private final Trips db;
    private MovieWriter movie;
    private File copyTarget;
    private boolean completedCopy;
    private DashTrack draftTrack;
    private String job, exportId, completedTrip, completedRef;
    private JSONArray lastShown;
    Bridge(MainActivity activity,RoadApp app){this.activity=activity;this.app=app;this.db=app.db;}

    private File video(String id){
        return MovieFiles.resolve(app.movies,id);
    }
    private JSONObject status(boolean home) throws JSONException{
        PowerManager power=app.getSystemService(PowerManager.class);
        FixStatus request=app.request;
        long now=SystemClock.elapsedRealtime();
        if(app.drive.ready()){
            boolean begin=app.drive.pulse(now,home&&activity.canArm(),app.externalPower()==1);
            if(begin)activity.runOnUiThread(activity::startAutomatic);
            else if(!app.drive.ready())app.events.add("gps","AUTO_CANCEL",null,0);
        }
        boolean waiting=request!=null&&request.last<0;
        boolean valid=request!=null&&request.valid(now);
        CameraFeed feed=app.feed;
        return new JSONObject().put("rides",app.rides()).put("cameraRunning",app.cameraRunning).put("linked",app.cameraLink.enabled()).put("filming",app.cameraSince>0)
            .put("preview",app.cameraLink.preview()).put("landscape",app.cameraLink.landscape())
            .put("cameraOverview",feed!=null&&HudEditor.needsOverview(app))
            .put("previewReady",feed!=null).put("previewAspect",feed==null?16.0/9:feed.aspect)
            .put("failure",app.lastFailure).put("online",app.online).put("starting",app.starting)
            .put("drive",app.drive.mode()).put("autoIn",app.drive.countdown(now))
            .put("autoHeld",app.drive.held()).put("autoStopIn",app.drive.remaining(now)).put("autoSaved",app.autoSaved)
            .put("fine",activity.allowed(Manifest.permission.ACCESS_FINE_LOCATION))
            .put("gps",activity.gpsOn()).put("fix",valid)
            .put("waitSec",waiting?request.age(now)/1000:JSONObject.NULL)
            .put("satellites",waiting&&request.satellites>=0?request.satellites:JSONObject.NULL)
            .put("staleSec",request!=null&&!waiting&&!valid?request.age(now)/1000:JSONObject.NULL)
            .put("notice",app.getSystemService(NotificationManager.class).areNotificationsEnabled())
            .put("low",power.isPowerSaveMode())
            .put("restricted",Build.VERSION.SDK_INT>=28?app.getSystemService(ActivityManager.class).isBackgroundRestricted():JSONObject.NULL)
            .put("fault",app.storageFault).put("version",BuildConfig.VERSION_NAME);
    }
    synchronized void cancel(){
        if(movie!=null)movie.cancel();
        movie=null;
        if(job!=null){
            try{if(copyTarget==null)db.job(job,"retry");}catch(RuntimeException ignored){}
            app.events.add("export","EXPORT_CANCEL",exportId,0);
        }
        job=null;copyTarget=null;
    }
    @JavascriptInterface public String call(String action,String payload){
        JSONObject result=new JSONObject();
        if(app.transferring&&!action.matches("status|list|sessions|points|logs"))return "{\"error\":\"BACKUP_BUSY\"}";
        try {
            JSONObject data=new JSONObject(payload);
            result.put("value",perform(action,data));
        }catch(Exception ex){
            String code="SPACE".equals(ex.getMessage())?"SPACE":action.startsWith("movie")?"MOVIE_FAIL":"STORAGE_ERROR";
            if(action.startsWith("cache")&&!"SPACE".equals(code))code="CACHE_FAIL";
            app.events.add(action.startsWith("movie")?"export":"system",code,action.matches("movie(Begin|Frame|Finish|Cancel)")?exportId:null,0);
            try{result.put("error",code);}catch(JSONException ignored){}
        }
        return result.toString();
    }

    private Object perform(String action,JSONObject d) throws Exception{
        String id=d.optString("id");
        boolean copy=d.optBoolean("private");
        if((action.startsWith("order")||"capture".equals(action))&&!app.rides())
            throw new IllegalStateException("RIDES_DISABLED");
        switch(action){
            case "rideMode":app.setRides(d.getBoolean("on"));break;
            case "course":{
                CourseMonitor.Reading reading=activity.visible?app.direction():null;
                if(reading==null)return JSONObject.NULL;
                return new JSONObject().put("degrees",Double.isFinite(reading.degrees)?reading.degrees:JSONObject.NULL)
                    .put("gyro",reading.gyro).put("stopped",reading.stopped);
            }
            case "status":return status(d.optBoolean("home"));
            case "autoArm":
                if(!activity.canArm()||!app.drive.arm(SystemClock.elapsedRealtime()))return false;
                app.events.add("gps","AUTO_ARM",null,0);break;
            case "autoHold":{
                boolean hold=d.getBoolean("hold");
                if(!app.drive.hold(id,hold))return false;
                app.events.add("gps",hold?"AUTO_HOLD":"AUTO_RELEASE",id,0);
                return true;
            }
            case "manual":app.manual("AUTO_MANUAL");break;
            case "cacheAreas":return app.maps.areas();
            case "cacheKeys":return app.maps.keys();
            case "cachePlan":app.maps.register(id,d);break;
            case "cachePut":app.maps.put(d.getString("key"),d.getString("base64"));break;
            case "cacheGet":return app.maps.get(d.getString("key"));
            case "cacheEvict":app.maps.evict(d.getString("key"));break;
            case "cacheRemove":app.maps.remove(id);break;
            case "backupInfo":return activity.backups.store.summary().put("savedName",activity.backups.savedName);
            case "backupRestore":activity.backups.restore(d.getBoolean("similar"));break;
            case "backupRead":activity.backups.choose(BackupJobs.READ);break;
            case "backupPreview":return activity.backups.preview;
            case "backupDiscard":activity.backups.discard();break;
            case "backupWrite":activity.backups.choose(BackupJobs.WRITE);break;
            case "dashPoints":{
                if(d.getBoolean("first"))draftTrack=new DashTrack();
                JSONArray points=d.getJSONArray("points");
                for(int i=0;i<points.length();i++){
                    JSONArray p=points.getJSONArray(i);
                    draftTrack.add(new DashTrack.Point(p.getLong(0),p.getDouble(1),p.getDouble(2),
                        p.optDouble(3,Double.NaN),p.optDouble(4,Double.NaN),p.getDouble(5),p.getBoolean(6),
                        p.getDouble(7),p.getDouble(8),p.optDouble(9,Double.NaN),p.optDouble(10,Double.NaN),
                        p.optDouble(11,Double.NaN),p.isNull(12)?null:p.optString(12)));
                }
                break;
            }
            case "dashOpen":{
                DashTrack ready=draftTrack;
                draftTrack=null;
                if(ready==null||ready.points.isEmpty())throw new IllegalArgumentException();
                long at=d.optLong("at",ready.start());
                String color=d.optString("color","");
                activity.runOnUiThread(()->{
                    if(!activity.visible||activity.isFinishing())return;
                    app.pendingTrack=ready;
                    activity.launch(new Intent(activity,DashActivity.class).putExtra("trip",id).putExtra("at",at).putExtra("color",color),MainActivity.DASH);
                });
                break;
            }
            case "list":return db.list(d.optBoolean("trash"));
            case "previewFull":activity.runOnUiThread(activity.preview::expand);break;
            case "previewMode":
                app.cameraLink.preview(d.getBoolean("on"),d.getBoolean("wide"));
                break;
            case "viewfinder":{
                if(!d.has("rect")){
                    boolean reset=d.optBoolean("reset",true);
                    activity.runOnUiThread(()->activity.preview.hide(reset));
                    break;
                }
                JSONArray rect=d.getJSONArray("rect");
                float[] box=new float[6];
                for(int i=0;i<box.length;i++)box[i]=(float)rect.getDouble(i);
                DashTrack tail=new DashTrack();
                JSONArray shape=d.optJSONArray("shape");
                if(shape!=null&&shape.length()>0&&shape.length()<=3600&&shape.length()%3==0){
                    tail.liveShape=new int[shape.length()];
                    for(int i=0;i<shape.length();i++)tail.liveShape[i]=Math.max(-1000,Math.min(1000,shape.getInt(i)));
                }
                JSONArray points=d.getJSONArray("points");
                for(int i=Math.max(0,points.length()-150);i<points.length();i++){
                    JSONArray p=points.getJSONArray(i);
                    double x=p.getDouble(1),y=p.getDouble(2);
                    tail.add(new DashTrack.Point(p.getLong(0),x,y,p.optDouble(3,Double.NaN),p.optDouble(4,Double.NaN),
                        p.getDouble(5),p.getBoolean(6),x,y,p.optDouble(7,Double.NaN),p.optDouble(8,Double.NaN),
                        p.optDouble(9,Double.NaN),p.isNull(10)?null:p.optString(10)));
                }
                activity.runOnUiThread(()->activity.preview.show(box,tail,app.cameraLink.landscape()));
                break;
            }
            case "cameraOpen":activity.launch(new Intent(activity,CameraActivity.class),0);break;
            case "capture":
                activity.launch(new Intent(activity,CaptureActivity.class).putExtra("day",d.getString("day")),0);
                break;
            case "orders":return app.orders.range(d.getString("from"),d.getString("to"),d.optInt("page",-1));
            case "orderUpdate":app.orders.update(id,d);break;
            case "orderDelete":app.orders.delete(id);break;
            case "orderDays":return app.orders.daily(d.getString("from"),d.getString("to"));
            case "orderAdd":return app.orders.add(d);
            case "sessions":return db.sessions(id);
            case "points":return db.points(id,d.getInt("from"));
            case "distance":db.distance(id,d.getDouble("meters"));break;
            case "start":
                app.manual("AUTO_MANUAL");cancel();
                activity.runOnUiThread(activity::startTrip);break;
            case "pause":
            case "save":{
                app.manual("AUTO_MANUAL");
                String stopped=db.stop("save".equals(action));
                activity.stopService(new Intent(activity,Recorder.class));
                return stopped;
            }
            case "settings":activity.settings(d.optBoolean("gps"));break;
            case "delete":db.trash(id,d.getBoolean("remove"));break;
            case "choose":activity.chooseGPX();break;
            case "read":return activity.readImport();
            case "import":return db.importTrack(d);
            case "qualitySave":{
                File f=new File(activity.getCacheDir(),"quality.json");
                Files.write(f.toPath(),d.getString("text").getBytes(StandardCharsets.UTF_8));
                activity.save(f,"记录质量.json","application/json");break;
            }
            case "gpx":{
                File f=new File(activity.getCacheDir(),"trip.gpx");
                Files.write(f.toPath(),d.getString("text").getBytes(StandardCharsets.UTF_8));
                app.events.add("export","GPX",id,0);
                // Some pickers treat the MIME subtype as a literal extension (.gpx+xml).
                activity.save(f,"原始行程.gpx","*/*",id);break;
            }
            case "options":db.settings(id,d.getJSONObject("options").toString());break;
            case "movieList":{
                JSONArray rows=new JSONArray();
                for(MovieFiles.Item item:MovieFiles.list(app.movies,app.copies.directory())){
                    rows.put(new JSONObject().put("id",item.id).put("private",item.copy)
                        .put("size",item.size).put("modified",item.modified));
                }
                return rows;
            }
            case "copyStatus":return app.copies.status(id);
            case "movieExists":return video(id).isFile();
            case "movieAttempt":
                exportId=UUID.randomUUID().toString();
                app.events.add("export","EXPORT_CHECK",exportId,0);
                return exportId.substring(0,8);
            case "movieBegin":
                synchronized(this){
                    if(db.recording()!=null||!activity.visible)throw new IllegalStateException();
                    cancel();
                    if(copy)copyTarget=app.copies.begin(id,d.getJSONObject("plan"));
                    else db.job(id,"working");
                    job=id;
                    app.events.add("export",copy?"COPY_BEGIN":"EXPORT_START",exportId,0);
                    movie=new MovieWriter(copy?copyTarget:video(id),d.getInt("count"));
                }
                break;
            case "movieFrame":
                synchronized(this){
                    if(movie==null||!activity.visible||db.recording()!=null)throw new IllegalStateException();
                    movie.frame(d.getString("jpeg"));
                }
                break;
            case "movieFinish":
                synchronized(this){
                    movie.finish();movie=null;
                    completedCopy=copyTarget!=null;
                    if(completedCopy)app.copies.finish(job,copyTarget);
                    else db.job(job,"done");
                    completedTrip=job;completedRef=exportId;job=null;copyTarget=null;
                    app.events.add("export",completedCopy?"COPY_DONE":"EXPORT_DONE",exportId,0);
                }
                break;
            case "movieCancel":
                cancel();
                if(!copy&&!id.isEmpty())db.job(id,"retry");
                break;
            case "moviePlay":
            case "movieSave":
            case "movieShare":{
                boolean library=d.optBoolean("library");
                File output=copy?(library?app.copies.file(id):app.copies.completed(id)):video(id);
                if(action.equals("movieSave"))activity.save(output,copy?"行程分享副本.mp4":"行程视频.mp4","video/mp4",
                    id.equals(completedTrip)&&copy==completedCopy?completedRef:id);
                else if(action.equals("moviePlay"))activity.play(output);
                else activity.share(output,"video/mp4");
                break;
            }
            case "movieDelete":
                if(copy){
                    if(d.optBoolean("library"))app.copies.removePublished(id);else app.copies.remove(id);
                }else{Files.deleteIfExists(video(id).toPath());db.clearCompletedJob(id);}
                break;
            case "event":
                String group=d.getString("group"), code=d.getString("code");
                if("export".equals(group)&&"MAP_LOAD".equals(code)&&!id.isEmpty())db.job(id,"retry");
                app.events.add(group,code,d.optBoolean("attempt")?exportId:id,0);break;
            case "logs":lastShown=app.events.list();return lastShown;
            case "clear":
                app.events.clear();
                lastShown=null;
                Files.deleteIfExists(new File(activity.getCacheDir(),"diagnostics/诊断.json").toPath());
                break;
            case "shareLogs":{
                File dir=new File(activity.getCacheDir(),"diagnostics");dir.mkdirs();
                File file=new File(dir,"诊断.json");
                if(lastShown==null)throw new IllegalStateException();
                JSONArray indices=d.getJSONArray("indices"),selected=new JSONArray();
                int previous=-1;
                for(int i=0;i<indices.length();i++){
                    int index=indices.getInt(i);
                    if(index<=previous)throw new IllegalArgumentException();
                    selected.put(lastShown.getJSONObject(index));previous=index;
                }
                if(selected.length()==0)throw new IllegalArgumentException();
                Files.write(file.toPath(),selected.toString(2).getBytes(StandardCharsets.UTF_8));
                activity.share(file,"application/json");break;
            }
            default:throw new IllegalArgumentException();
        }
        return true;
    }
}
