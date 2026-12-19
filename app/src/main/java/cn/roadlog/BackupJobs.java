package cn.roadlog;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import java.io.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import org.json.JSONObject;

/** SAF controls where the user reads or writes. Only summaries are returned to the page. */
final class BackupJobs {
    static final int WRITE=31,READ=32;
    private BackupStage stage;
    volatile JSONObject preview;
    void discard(){
        preview=null;
        io.execute(()->{if(stage!=null){stage.close();stage=null;}});
    }
    private String inspect(Uri uri)throws Exception{
        BackupStage candidate=new BackupStage(activity,app.db,app.orders);
        try(InputStream stream=activity.getContentResolver().openInputStream(uri)){
            if(stream==null)throw new IOException();
            candidate.read(stream);
            JSONObject info=candidate.preview();
            stage=candidate;preview=info;
            return "BACKUP_READY";
        }finally{if(stage!=candidate)candidate.close();}
    }
    private final MainActivity activity;
    private final RoadApp app;
    private final ExecutorService io;
    final BackupStore store;
    volatile String savedName="";
    BackupJobs(MainActivity activity,RoadApp app,ExecutorService io){
        this.activity=activity;this.app=app;this.io=io;
        store=new BackupStore(app.db,app.orders);
    }
    void choose(int request){
        activity.runOnUiThread(()->{
            try{
                Intent pick;
                if(request==READ){
                    discard();
                    pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                }else pick=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE,"轨迹备份-"+
                        LocalDateTime.now().format(DateTimeFormatter.ofPattern("uuuuMMdd-HHmmss",Locale.ROOT))+".roadlog");
                activity.startActivityForResult(pick,request);
            }catch(RuntimeException unavailable){app.events.add("export","BACKUP_OPEN_FAIL",null,0);activity.event("BACKUP_OPEN_FAIL");}
        });
    }
    private String name(Uri uri){
        try(Cursor row=activity.getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(row!=null&&row.moveToFirst()&&!row.isNull(0))return row.getString(0);
        }catch(RuntimeException ignored){}
        return "";
    }
    void result(int request,int code,Intent data){
        Uri uri=data==null?null:data.getData();
        if(code!=Activity.RESULT_OK||uri==null){activity.event("BACKUP_CANCEL");return;}
        if(!"content".equals(uri.getScheme())){app.events.add("export","BACKUP_OPEN_FAIL",null,0);activity.event("BACKUP_OPEN_FAIL");return;}
        if(request==READ){run(()->inspect(uri),"BACKUP_READ_FAIL");return;}
        run(()->{
            try(OutputStream out=activity.getContentResolver().openOutputStream(uri,"wt")){
                if(out==null)throw new IOException();
                store.exportTo(out);
            }
            savedName=name(uri);
            return "BACKUP_SAVED";
        },"BACKUP_WRITE_FAIL");
    }
    void restore(boolean similar){
        run(()->{
            if(stage==null||preview==null)throw new IOException();
            try{
                stage.restore(similar);
                return "BACKUP_RESTORED";
            }finally{
                stage.close();stage=null;preview=null;
            }
        },"BACKUP_RESTORE_FAIL");
    }
    private interface Work {String execute()throws Exception;}
    private void run(Work job,String failure){
        synchronized(app){
            if(app.transferring||app.starting||app.db.recording()!=null){activity.event("BACKUP_BUSY");return;}
            app.transferring=true;
        }
        io.execute(()->{
            String code;
            try{code=job.execute();}
            catch(Exception e){code=failure;}
            finally{app.transferring=false;}
            app.events.add("export",code,null,0);
            activity.event(code);
        });
    }
}
