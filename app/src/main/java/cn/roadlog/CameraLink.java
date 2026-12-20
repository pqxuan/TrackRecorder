package cn.roadlog;

import android.Manifest;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.view.WindowManager;
import android.widget.Toast;
import java.io.File;

/** All transitions are requested on the main thread. A resumed GPS leg gets a new camera file. */
final class CameraLink {
    private final RoadApp app;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final SharedPreferences prefs;
    private String leg;
    private int generation;
    CameraLink(RoadApp app){
        this.app=app;
        prefs=app.getSharedPreferences("camera-link",Context.MODE_PRIVATE);
    }
    int stampMode(){return OriginalMarks.mode(prefs.getLong("stampMode",-1),prefs.getBoolean("writeCompass",false));}
    void stampMode(int mode){prefs.edit().putLong("stampMode",mode).apply();}
    int marks(File file){
        String name=file.getName();
        return (int)prefs.getLong("marks:"+name,prefs.getBoolean("stamp:"+name,false)?OriginalMarks.COMPASS:0);
    }
    String markLabel(File file){
        String text=OriginalMarks.label(marks(file));
        return text.isEmpty()?"":" · "+text;
    }
    boolean enabled(){return prefs.getBoolean("enabled",false);}
    boolean preview(){return prefs.getBoolean("preview",false);}
    boolean invert(){return prefs.getBoolean("preview_invert",false);}
    void invert(boolean on){prefs.edit().putBoolean("preview_invert",on).apply();}
    boolean landscape(){return prefs.getBoolean("landscape",false);}
    void preview(boolean on,boolean wide){
        prefs.edit().putBoolean("preview",on).putBoolean("landscape",wide).apply();
    }
    void setEnabled(boolean on){
        prefs.edit().putBoolean("enabled",on).apply();
        if(!on)end();
        else{
            String id=app.db.recording();
            if(id!=null)begin(id);
        }
    }
    void begin(String trip){
        if(!enabled())return;
        leg=trip;
        launch(++generation,0);
    }
    private void launch(int token,int attempt){
        if(token!=generation||leg==null||!enabled())return;
        try{
            if(!leg.equals(app.db.recording()))return;
            if(app.cameraRunning){
                if(attempt<30)main.postDelayed(()->launch(token,attempt+1),100);
                else warn("相机未释放，当前仅记录 GPS");
                return;
            }
            if(app.checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){
                warn("未获相机权限，当前仅记录 GPS");return;
            }
            int rotation=app.getSystemService(WindowManager.class).getDefaultDisplay().getRotation()*90;
            app.cameraMessage="联动录像启动中";
            app.cameraRunning=true;app.cameraTrip=leg;
            app.startForegroundService(new Intent(app,CameraRecorder.class)
                .putExtra("rotation",rotation).putExtra("trip",leg));
        }catch(RuntimeException ex){
            app.cameraRunning=false;app.cameraTrip=null;
            warn("未能启动录像，GPS 仍在记录");
        }
    }
    void end(){
        // Only a camera opened by a GPS leg may be closed here.
        generation++;leg=null;
        if(app.cameraTrip!=null){
            try{app.stopService(new Intent(app,CameraRecorder.class));}
            catch(RuntimeException ex){warn("录像未能停止，请从通知检查");}
        }
    }
    private void warn(String msg){
        app.cameraMessage=msg;
        app.events.add("system","CAMERA_FAIL",null,0);
        Toast.makeText(app,msg,Toast.LENGTH_LONG).show();
    }
    void tag(File file,String trip,boolean gps,long duration,int marks){
        String name=file.getName();
        var edit=prefs.edit().putLong("marks:"+name,marks).putBoolean("stamp:"+name,(marks&OriginalMarks.COMPASS)!=0).putBoolean("gps:"+name,gps).putLong("length:"+name,duration);
        if(trip!=null)edit.putString(name,trip);else edit.remove(name);
        edit.apply();
    }
    String owner(File file){return prefs.getString(file.getName(),null);}
    boolean calibrated(File file){return prefs.getBoolean("gps:"+file.getName(),false);}
    long length(File file){return prefs.getLong("length:"+file.getName(),0);}
    void forget(File file){
        String name=file.getName();
        prefs.edit().remove(name).remove("gps:"+name).remove("length:"+name).remove("stamp:"+name).remove("marks:"+name).apply();
    }
    boolean belongs(File file,String trip){
        return trip!=null&&!trip.isEmpty()&&trip.equals(prefs.getString(file.getName(),null));
    }
}
