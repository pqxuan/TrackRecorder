package cn.roadlog;

import android.Manifest;
import android.app.*;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.location.LocationManager;
import android.net.Uri;
import android.database.Cursor;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.os.*;
import android.provider.Settings;
import android.webkit.*;
import android.widget.*;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowInsetsController;
import org.json.JSONObject;

import java.io.*;
import java.nio.file.Files;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

public final class MainActivity extends Activity {
    private static final int LOCATION=10,NOTIFICATIONS=11,OPEN=12,SAVE=13;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private RoadApp app;
    private WebView web;
    LivePreview preview;
    private Bridge bridge;
    BackupJobs backups;
    static final int DASH=45;
    private File pending;
    private String pendingRef;
    private volatile String imported;
    private boolean startRequested;
    private Boolean previouslyAllowed;
    volatile boolean visible;

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        app=(RoadApp)getApplication();
        FrameLayout root=new FrameLayout(this);
        try{web=new WebView(this);}
        catch(RuntimeException unavailable){
            app.events.add("system","WEB_START",null,0);
            TextView message=new TextView(this);
            message.setPadding(48,80,48,48);
            message.setGravity(android.view.Gravity.CENTER);
            message.setTextSize(18);
            message.setText(R.string.webview_unavailable);
            setContentView(message);
            return;
        }
        root.addView(web,new FrameLayout.LayoutParams(-1,-1));
        preview=new LivePreview(this,web);
        root.addView(preview,new FrameLayout.LayoutParams(1,1));
        // Keep the whole content surface for the camera. Only the page and the
        // instrument overlay need safe margins around the camera hole and system UI.
        if(Build.VERSION.SDK_INT>=30){
            WindowManager.LayoutParams attrs=getWindow().getAttributes();
            attrs.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            getWindow().setAttributes(attrs);
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((view,insets)->{
                var p=insets.getInsets(WindowInsets.Type.systemBars()
                    |WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                FrameLayout.LayoutParams box=(FrameLayout.LayoutParams)web.getLayoutParams();
                if(box.leftMargin!=p.left||box.topMargin!=p.top||box.rightMargin!=p.right||box.bottomMargin!=p.bottom){
                    box.setMargins(p.left,p.top,p.right,p.bottom);web.setLayoutParams(box);
                }
                preview.safeInsets(p.left,p.top,p.right,p.bottom);
                return WindowInsets.CONSUMED;
            });
        }else if(Build.VERSION.SDK_INT>=28){
            root.setOnApplyWindowInsetsListener((view,insets)->{
                var cutout=insets.getDisplayCutout();
                if(cutout==null)preview.safeInsets(0,0,0,0);
                else preview.safeInsets(cutout.getSafeInsetLeft(),cutout.getSafeInsetTop(),
                    cutout.getSafeInsetRight(),cutout.getSafeInsetBottom());
                return view.onApplyWindowInsets(insets);
            });
        }
        web.addOnLayoutChangeListener((view,l,t,r,b,ol,ot,or,ob)->{
            if(preview.getVisibility()==View.VISIBLE&&(l!=ol||t!=ot||r!=or||b!=ob))event("PREVIEW_SIZE");
        });
        setContentView(root);
        appearance(getResources().getConfiguration());
        WebSettings settings=web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.setWebViewClient(new AppPages(getAssets()));
        backups=new BackupJobs(this,app,io);
        bridge=new Bridge(this,app);
        web.addJavascriptInterface(bridge,"Road");
        web.loadUrl(AppPages.HOME);
        if(Build.VERSION.SDK_INT>=33)getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
            android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::navigateBack);
    }
    private void appearance(Configuration config){
        if(web==null)return;
        boolean light=(config.uiMode&Configuration.UI_MODE_NIGHT_MASK)!=Configuration.UI_MODE_NIGHT_YES;
        getWindow().getDecorView().setBackgroundColor(light?0xfff6faf8:0xff101513);
        if(Build.VERSION.SDK_INT>=30){
            int flags=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                |WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            WindowInsetsController bars=getWindow().getInsetsController();
            if(bars!=null)bars.setSystemBarsAppearance(light?flags:0,flags);
        }else{
            int flags=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            View decor=getWindow().getDecorView();
            decor.setSystemUiVisibility((decor.getSystemUiVisibility()&~flags)|(light?flags:0));
        }
        if(Build.VERSION.SDK_INT<35){
            int background=light?0xfff6faf8:0xff101513;
            getWindow().setStatusBarColor(background);
            getWindow().setNavigationBarColor(background);
        }
        web.getSettings().setTextZoom(Math.round(config.fontScale*100));
    }
    @Override public void onConfigurationChanged(Configuration config){
        super.onConfigurationChanged(config);appearance(config);
    }
    private void navigateBack(){
        if(preview!=null&&preview.exit())return;
        if(web==null){finish();return;}
        web.evaluateJavascript("window.backPage ? window.backPage() : false",result->{
            if(!"true".equals(result))moveTaskToBack(true);
        });
    }
    @Override public void onBackPressed(){navigateBack();}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);event("HOME");}
    @Override protected void onResume(){
        super.onResume();
        if(web==null)return;
        visible=true;web.onResume();
        boolean fine=allowed(Manifest.permission.ACCESS_FINE_LOCATION);
        if(previouslyAllowed!=null&&previouslyAllowed!=fine)
            app.events.add("gps",fine?"PERMISSION_ON":"PERMISSION_DENIED",null,0);
        previouslyAllowed=fine;
        event("VISIBLE");
        if(startRequested)startTrip();
    }
    @Override protected void onPause(){
        visible=false;
        if(app.drive.cancelWaiting())app.events.add("gps","AUTO_CANCEL",null,0);
        if(preview!=null)preview.hide(false);
        if(web!=null){event("HIDDEN");web.onPause();}
        super.onPause();
    }
    @Override protected void onDestroy(){
        if(preview!=null)preview.release();
        if(bridge!=null)bridge.cancel();
        if(web!=null){web.removeJavascriptInterface("Road");web.destroy();}
        if(backups!=null)backups.discard();
        io.shutdown();
        super.onDestroy();
    }
    void event(String code){
        runOnUiThread(()->{
            if(web!=null&&!isDestroyed())web.evaluateJavascript("window.roadEvent?.("+JSONObject.quote(code)+")",null);
        });
    }
    boolean allowed(String permission){return checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED;}
    boolean gpsOn(){return getSystemService(LocationManager.class).isProviderEnabled(LocationManager.GPS_PROVIDER);}
    boolean canArm(){
        return visible&&!app.storageFault&&!app.starting&&!app.transferring&&
            allowed(Manifest.permission.ACCESS_FINE_LOCATION)&&gpsOn()&&
            app.getSystemService(NotificationManager.class).areNotificationsEnabled()&&!app.db.unfinished();
    }
    void startAutomatic(){
        if(!app.drive.starting())return;
        if(!canArm()||app.externalPower()!=1){app.manual("AUTO_CANCEL");return;}
        app.starting=true;
        try{startForegroundService(new Intent(this,Recorder.class).putExtra("automatic",true));}
        catch(RuntimeException ex){
            app.starting=false;app.manual("AUTO_START_FAIL");event("START_FAIL");
        }
    }
    void startTrip(){
        if(!visible){startRequested=true;return;}
        startRequested=false;
        if(app.transferring){event("BUSY");return;}
        if(app.starting)return;
        if(!allowed(Manifest.permission.ACCESS_FINE_LOCATION)){
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION},LOCATION);
            return;
        }
        if(!gpsOn()){app.events.add("gps","GPS_OFF",null,0);event("GPS_OFF");return;}
        if(Build.VERSION.SDK_INT>=33&&!allowed(Manifest.permission.POST_NOTIFICATIONS)&&
            !getPreferences(0).getBoolean("noticeAsked",false)){
            getPreferences(0).edit().putBoolean("noticeAsked",true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},NOTIFICATIONS);
            return;
        }
        app.starting=true;
        try { startForegroundService(new Intent(this,Recorder.class)); }
        catch(RuntimeException e){app.starting=false;app.events.add("gps","START_FAIL",null,0);event("START_FAIL");}
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){
        super.onRequestPermissionsResult(request,permissions,results);
        if(request==LOCATION&&!allowed(Manifest.permission.ACCESS_FINE_LOCATION)){
            app.events.add("gps","PERMISSION_DENIED",null,0);event("PERMISSION_DENIED");return;
        }
        if(request==NOTIFICATIONS&&!allowed(Manifest.permission.POST_NOTIFICATIONS))
            app.events.add("gps","NOTICE_DENIED",null,0);
        if(request==LOCATION||request==NOTIFICATIONS)startTrip();
    }
    void launch(Intent intent,int code){
        runOnUiThread(()->{
            try {if(code>0)startActivityForResult(intent,code);else startActivity(intent);}
            catch(RuntimeException e){app.events.add("system","OPEN_FAIL",null,0);event("OPEN_FAIL");}
        });
    }
    void settings(boolean location){
        launch(location?new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS):
            new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())),0);
    }
    void chooseGPX(){
        launch(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),OPEN);
    }
    String readImport(){String data=imported;imported=null;return data;}
    void save(File file,String name,String type){
        save(file,name,type,null);
    }
    void save(File file,String name,String type,String ref){
        pending=file;pendingRef=ref;
        launch(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType(type).putExtra(Intent.EXTRA_TITLE,name),SAVE);
    }
    // A successful write stays successful even if this provider cannot rename documents.
    private boolean checkGpxName(Uri uri){
        try{
            String name;
            int flags;
            try(Cursor row=getContentResolver().query(uri,
                    new String[]{Document.COLUMN_DISPLAY_NAME,Document.COLUMN_FLAGS},null,null,null)){
                if(row==null||!row.moveToFirst())return false;
                name=row.getString(row.getColumnIndexOrThrow(Document.COLUMN_DISPLAY_NAME));
                if(GpxName.standard(name))return true;
                flags=row.getInt(row.getColumnIndexOrThrow(Document.COLUMN_FLAGS));
            }
            String fixed=GpxName.repair(name);
            if(fixed==null||fixed.equals(name)||(flags&Document.FLAG_SUPPORTS_RENAME)==0)return false;
            Uri result=DocumentsContract.renameDocument(getContentResolver(),uri,fixed);
            if(result==null)return false;
            try(Cursor row=getContentResolver().query(result,new String[]{Document.COLUMN_DISPLAY_NAME},null,null,null)){
                return row!=null&&row.moveToFirst()&&GpxName.standard(row.getString(0));
            }
        }catch(IOException|RuntimeException unavailable){return false;}
    }

    void share(File file,String mime){
        Uri uri=ShareProvider.uriFor(this,file);
        Intent intent=new Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM,uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.setClipData(ClipData.newRawUri("分享文件",uri));
        launch(Intent.createChooser(intent,"选择分享方式"),0);
    }
    void play(File movie){
        runOnUiThread(()->{
            Dialog dialog=new Dialog(this,android.R.style.Theme_Material_NoActionBar_Fullscreen);
            VideoView view=new VideoView(this);
            view.setMediaController(new MediaController(this));
            view.setVideoPath(movie.getAbsolutePath());
            dialog.setContentView(view);
            dialog.setOnDismissListener(d->view.stopPlayback());
            view.setOnCompletionListener(p->dialog.dismiss());
            dialog.show();view.start();
        });
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==DASH){
            if(result==RESULT_OK&&data!=null){
                String ref=data.getStringExtra("diagnostic");
                if(ref!=null&&ref.matches("[a-f0-9]{8}"))event("DIAG:"+ref);
                else if(data.getBooleanExtra("home",false))event("HOME");
            }
            return;
        }
        if(request==BackupJobs.WRITE||request==BackupJobs.READ){backups.result(request,result,data);return;}
        if(result!=RESULT_OK||data==null||data.getData()==null){
            if(request==SAVE&&pending!=null&&getCacheDir().equals(pending.getParentFile()))pending.delete();
            pending=null;
            return;
        }
        Uri uri=data.getData();
        File file=pending;pending=null;
        String ref=request==SAVE?pendingRef:null;pendingRef=null;
        io.execute(()->{
            try{
                byte[] buf=new byte[32768];
                int n;
                if(request==OPEN){
                    try(InputStream in=getContentResolver().openInputStream(uri);
                        ByteArrayOutputStream out=new ByteArrayOutputStream()){
                        while((n=in.read(buf))!=-1){
                            if(out.size()+n>24*1024*1024)throw new IOException();
                            out.write(buf,0,n);
                        }
                        imported=out.toString("UTF-8");
                    }
                    event("IMPORT_READY");
                }else if(request==SAVE){
                    try(InputStream in=Files.newInputStream(file.toPath());
                        OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                        while((n=in.read(buf))!=-1)out.write(buf,0,n);
                    }

                    boolean checkName="trip.gpx".equals(file.getName())&&!checkGpxName(uri);
                    String eventCode=checkName?"GPX_NAME_CHECK":"FILE_SAVED";
                    app.events.add("export",eventCode,ref,0);event(eventCode);
                }
            }catch(Exception ex){
                app.events.add("export","FILE_FAIL",ref,0);event("FILE_FAIL");
            }finally{
                if(request==SAVE&&file!=null&&getCacheDir().equals(file.getParentFile()))file.delete();
            }
        });
    }
}
