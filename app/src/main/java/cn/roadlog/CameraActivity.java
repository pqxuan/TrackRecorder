package cn.roadlog;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

public final class CameraActivity extends Activity {
    private RoadApp app;
    private TextView status;
    private LinearLayout library;
    private Button toggle,bubbleButton,lens,spec;
    private Switch link;
    private Button watermark,editMarks,income;
    private File pending;
    private boolean previous;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable tick=new Runnable(){
        @Override public void run(){
            if(previous!=app.cameraRunning){previous=app.cameraRunning;list();}
            bubbleButton.setText(app.bubble==null?"显示记录状态浮窗":"关闭记录状态浮窗");
            refreshToggle();
            long elapsed=app.cameraSince==0?0:Math.max(0,(System.currentTimeMillis()-app.cameraSince)/1000);
            status.setText(getString(R.string.cam_space,app.cameraMessage+
                (app.cameraRate>0?" · 编码输入约 "+app.cameraRate+" fps":""),(app.cameraSince>0?String.format(Locale.ROOT," · %02d:%02d",elapsed/60,elapsed%60):""),
                getFilesDir().getUsableSpace()/1048576));
            handler.postDelayed(this,1000);
        }
    };
    private int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    private TextView text(LinearLayout box,String content,int size){
        TextView label=new TextView(this);label.setText(content);label.setTextSize(size);
        label.setPadding(0,dp(10),0,dp(10));box.addView(label);return label;
    }
    private Button button(LinearLayout box,String label,Runnable run){
        Button b=new Button(this);b.setText(label);b.setTextColor(0xff006b60);b.setOnClickListener(v->run.run());
        box.addView(b,-1,-2);return b;
    }
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);app=(RoadApp)getApplication();
        if(saved!=null&&saved.getString("file")!=null)pending=new File(CameraRecorder.folder(this),saved.getString("file"));
        ScrollView scroller=new ScrollView(this);scroller.setFitsSystemWindows(true);
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(20),dp(24),dp(20),dp(24));scroller.addView(body);
        text(body,"行车录像",26);
        status=text(body,"",18);
        link=new Switch(this);
        link.setText("记录轨迹时同步录像");
        link.setTextSize(18);
        link.setMinHeight(dp(56));
        link.setChecked(app.cameraLink.enabled());
        link.setOnClickListener(v->changeLink());
        body.addView(link,-1,-2);
        text(body,"开启后，轨迹开始或继续时启动所选相机，暂停或结束时保存本段。相机异常不会中止 GPS。",15);
        text(body,"固定横版录像",18);
        text(body,"手机横放或竖放都录制横版视频。竖放时居中取景，横放可保留更多视野。",14);
        lens=button(body,"",()->configure(true));
        text(body,"自动优先选择视野最宽的后置镜头。可手动选择系统开放的其他镜头，焦距为估算的等效值。切换镜头后录像规格恢复自动。",14);
        spec=button(body,"",()->configure(false));
        text(body,"先选分辨率，再滑动选择目标帧率，最高 120 fps。只显示当前镜头和编码器支持的组合。若没有 120 fps，可切换主摄或降低分辨率。高速模式预览最高约 30 帧，弱光和发热可能降低录像帧率。",14);
        toggle=button(body,"开始行车录像",this::toggle);
        toggle.setBackgroundColor(0xff006b60);toggle.setTextColor(Color.WHITE);
        Switch preview=new Switch(this);
        preview.setText("首页实时录像预览");preview.setTextSize(18);preview.setMinHeight(dp(52));
        preview.setChecked(app.cameraLink.preview());body.addView(preview,-1,-2);
        Switch wide=new Switch(this);
        wide.setText("锁定横屏预览");wide.setTextSize(17);wide.setMinHeight(dp(48));
        wide.setChecked(app.cameraLink.landscape());wide.setEnabled(preview.isChecked());body.addView(wide,-1,-2);
        Switch flip=new Switch(this);
        flip.setText("横屏预览额外旋转 180°");flip.setTextSize(17);flip.setMinHeight(dp(48));
        flip.setChecked(app.cameraLink.invert());body.addView(flip,-1,-2);
        flip.setOnCheckedChangeListener((v,on)->app.cameraLink.invert(on));
        preview.setOnCheckedChangeListener((v,on)->{
            app.cameraLink.preview(on,wide.isChecked());wide.setEnabled(on);
        });
        wide.setOnCheckedChangeListener((v,on)->app.cameraLink.preview(preview.isChecked(),on));
        text(body,"竖屏时在记录页上方显示横版画面，横屏时等比铺满全屏。屏幕比例不同会裁去少量边缘，原片不受影响。轻触实景可退出全屏或旋转预览。",14);
        text(body,"原片水印",20);
        text(body,"日期和时间 · 始终开启",17);
        watermark=button(body,"",()->{
            if(app.cameraRunning)return;
            new AlertDialog.Builder(this).setTitle("录制时写入原片")
                .setSingleChoiceItems(OriginalMarks.MODES,app.cameraLink.stampMode(),(d,which)->{
                    if(!app.cameraRunning){
                        app.cameraLink.stampMode(which);
                        if(which!=OriginalMarks.CUSTOM)app.nextIncome.set(null);
                    }
                    d.dismiss();refreshToggle();
                }).setNegativeButton("取消",null).show();
        });
        editMarks=button(body,"编辑行程水印",()->new HudEditor(this,HudEditor.live(this),h->{
            refreshToggle();message("已保存 · "+HudEditor.STYLES[h.style]);
        }));
        text(body,"新录像始终显示拍摄日期和时间。选择全部已选水印后，可自定义车速、里程、小地图、指南针、海拔、坡度和文字。请同步记录轨迹以获取数据。水印在开始录像时固定，写入后无法移除。",14);
        income=button(body,"",this::incomeForNext);
        bubbleButton=button(body,"显示记录状态浮窗",this::toggleBubble);
        text(body,"浮窗只显示 GPS 和录像状态。拖动移位，长按关闭。",14);
        button(body,"返回轨迹记录",this::finish);
        text(body,"仅在停车时操作。请先固定手机，确认所选镜头无遮挡。仅录视频，不录音。每段约 128 MB，剩余不足 512 MB 时停止，不覆盖旧录像。",15);
        text(body,"关闭联动可单独录像。通知中的停止按钮仅停止本段录像，GPS 继续。原片可在行程详情合成仪表，卸载前请另存。",15);
        text(body,"本机原始录像",20);
        library=new LinearLayout(this);library.setOrientation(LinearLayout.VERTICAL);body.addView(library);
        setContentView(scroller);
    }
    @Override protected void onSaveInstanceState(Bundle state){
        if(pending!=null)state.putString("file",pending.getName());super.onSaveInstanceState(state);
    }
    @Override protected void onResume(){super.onResume();list();tick.run();}
    @Override protected void onPause(){handler.removeCallbacks(tick);super.onPause();}
    private void message(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private void toggleBubble(){
        if(app.bubble!=null){RecordingBubble.close(this);return;}
        if(android.provider.Settings.canDrawOverlays(this)){
            if(!RecordingBubble.enable(this))message("系统不允许显示浮窗");
            return;
        }
        try{
            startActivityForResult(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                android.net.Uri.parse("package:"+getPackageName())),3);
        }catch(RuntimeException e){message("请在系统设置允许显示悬浮窗");}
    }
    private void incomeForNext(){
        if(app.cameraRunning||!app.rides()||app.cameraLink.stampMode()!=OriginalMarks.CUSTOM)return;
        String today=DashTrack.local(System.currentTimeMillis()).substring(0,10);
        if(app.nextIncome.armed(today)){
            app.nextIncome.set(null);refreshToggle();return;
        }
        if(app.moving()){message("请停车后设置");return;}
        Long amount;
        try{amount=app.orders.dayCents(today);}
        catch(RuntimeException e){message("暂时无法读取收入");return;}
        if(amount==null){message("今日还没有已记录的收入");return;}
        var value=new OriginalMarks.Income(today,amount);
        new AlertDialog.Builder(this).setTitle("将这笔汇总永久写入原片？")
            .setMessage(today+" 已记录 "+value.value+"\n仅用于今天下一次开始的录像，含联动启动和连续分段。金额固定为此处显示的数值，暂停后继续需重新确认。分享原片也会显示收入。")
            .setNegativeButton("取消",null).setPositiveButton("仅下次写入",(d,i)->{
                if(!app.cameraRunning&&value.valid(app.rides(),app.cameraLink.stampMode(),
                        DashTrack.local(System.currentTimeMillis()).substring(0,10))){
                    app.nextIncome.set(value);refreshToggle();
                }
            }).show();
    }
    private void configure(boolean lenses){
        if(app.cameraRunning)return;
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.CAMERA},lenses?5:6);return;
        }
        CameraLenses.open(this,lenses,this::refreshToggle);
    }
    private void refreshToggle(){
        lens.setText(getString(R.string.cam_lens,CameraLenses.label(this)));lens.setEnabled(!app.cameraRunning);
        spec.setText(getString(R.string.cam_profile,CameraProfiles.chosen(this)));spec.setEnabled(!app.cameraRunning);
        boolean linked=app.cameraLink.enabled();
        link.setChecked(linked);
        watermark.setText(getString(R.string.cam_stamp,OriginalMarks.MODES[app.cameraLink.stampMode()]));
        watermark.setEnabled(!app.cameraRunning);editMarks.setEnabled(!app.cameraRunning);
        income.setVisibility(app.rides()&&app.cameraLink.stampMode()==OriginalMarks.CUSTOM?View.VISIBLE:View.GONE);
        income.setEnabled(!app.cameraRunning);
        DashHud active=app.activeStamp;
        income.setText(app.cameraRunning?(active!=null&&active.incomeValue!=null?"本次录像已写入收入":"本次录像不含收入"):
            app.nextIncome.armed(DashTrack.local(System.currentTimeMillis()).substring(0,10))?"下次写入收入 · 已确认，点按取消":"下次写入当日收入 · 关闭");
        boolean wait=linked&&!app.cameraRunning&&app.request==null;
        toggle.setEnabled(!wait);
        toggle.setAlpha(wait?.55f:1f);
        toggle.setText(app.cameraRunning?"停止并保存录像":wait?"等待轨迹开始":linked?"重试本段录像":"开始行车录像");
    }
    private void changeLink(){
        boolean on=link.isChecked();
        link.setChecked(app.cameraLink.enabled());
        if(!on){
            app.cameraLink.setEnabled(false);refreshToggle();return;
        }
        if(app.cameraRunning){message("请先停止独立录像，再开启联动");return;}
        if(app.moving()){message("请停车后设置");return;}
        new AlertDialog.Builder(this).setTitle("让所选镜头跟随 GPS？")
            .setMessage("录像镜头 · "+CameraLenses.label(this)+"\n此设置会保留。手动和自动开始轨迹、继续记录时都会启动无声录像。若正在记录，将立即开始录像。关闭联动会保存当前录像，GPS 不受影响。")
            .setNegativeButton("取消",null).setPositiveButton("开启联动",(d,i)->{
                if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)
                    requestPermissions(new String[]{Manifest.permission.CAMERA},4);
                else {app.cameraLink.setEnabled(true);refreshToggle();}
            }).show();
    }
    private void toggle(){
        if(app.cameraRunning){
            try{startService(new Intent(this,CameraRecorder.class).setAction("stop"));}
            catch(RuntimeException ex){message("请从通知停止录像");}
            return;
        }
        if(app.moving()){message("检测到移动，请停车后再开始");return;}
        if(app.cameraLink.enabled()){app.cameraLink.setEnabled(true);return;}
        new AlertDialog.Builder(this).setTitle("开始行车录像？")
            .setMessage("录像镜头 · "+CameraLenses.label(this)+"\n录像保存在应用内，可能包含车牌和位置。请确认当地允许拍摄，并注意设备温度。GPS 需单独开始。")
            .setPositiveButton("开始录像",(d,i)->{
                if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)
                    requestPermissions(new String[]{Manifest.permission.CAMERA},1);
                else start();
            }).setNegativeButton("取消",null).show();
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==5||code==6){
            if(results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED)configure(code==5);
            else message("需要相机权限才能识别镜头与规格");
            return;
        }
        if(code==4){
            if(results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED)app.cameraLink.setEnabled(true);
            else message("未获相机权限，联动未开启");
            refreshToggle();return;
        }
        if(code==1&&results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED)start();
        else message("未获相机权限，仍可正常记录 GPS");
    }
    private void start(){
        if(app.cameraRunning||isFinishing())return;
        app.cameraMessage="正在启动…";app.cameraRunning=true;
        try{
            int rotation=getWindowManager().getDefaultDisplay().getRotation()*90;
            startForegroundService(new Intent(this,CameraRecorder.class).putExtra("rotation",rotation));
            if(!getSystemService(NotificationManager.class).areNotificationsEnabled())message("通知已关闭，请回本页停止录像");
        }catch(RuntimeException e){app.cameraRunning=false;app.cameraMessage="相机前台服务不可用";}
    }
    static String label(File f){
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.ROOT).format(new Date(CameraRecorder.timestamp(f)))+
            " · "+String.format(Locale.ROOT,"%.1f MB",f.length()/1048576d);
    }
    private void list(){
        library.removeAllViews();
        File[] files=CameraRecorder.files(this);
        if(files.length==0)text(library,"暂无已保存的录像",16);
        for(File f:files)button(library,label(f)+app.cameraLink.markLabel(f),()->manage(f));
        if(!app.cameraRunning){
            File[] parts=CameraRecorder.folder(this).listFiles((d,n)->n.endsWith(".part"));
            if(parts!=null&&parts.length>0)button(library,"清理中断文件（"+parts.length+"）",()->
                new AlertDialog.Builder(this).setTitle("永久删除未完成的录像？").setMessage("不影响已保存的 MP4。")
                    .setNegativeButton("取消",null).setPositiveButton("确认删除",(d,i)->{
                        if(!app.cameraRunning)for(File part:parts)if(!part.delete())message("清理未完成");
                        list();
                    }).show());
        }
    }
    private void manage(File f){
        new AlertDialog.Builder(this).setTitle(label(f)).setItems(new String[]{"播放","另存原始 MP4","删除"},(d,i)->{
            if(i==0){
                Dialog player=new Dialog(this,android.R.style.Theme_Material_NoActionBar_Fullscreen);
                VideoView view=new VideoView(this);player.setContentView(view);
                view.setMediaController(new MediaController(this));player.setOnDismissListener(x->view.stopPlayback());
                player.show();view.setVideoURI(ShareProvider.uriFor(this,f));view.start();
            }else if(i==1){
                pending=f;
                try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("video/mp4")
                    .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"行车录像-"+f.getName()),2);}
                catch(RuntimeException ex){pending=null;message("文件选择器不可用");}
            }else new AlertDialog.Builder(this).setTitle("永久删除本段原始录像？").setMessage(label(f))
                .setNegativeButton("取消",null).setPositiveButton("删除",(x,n)->{if(!f.delete())message("删除失败");else app.cameraLink.forget(f);list();}).show();
        }).show();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==3){
            if(android.provider.Settings.canDrawOverlays(this))toggleBubble();
            else message("未开启状态浮窗");
            return;
        }
        File f=pending;pending=null;
        if(request!=2||result!=RESULT_OK||data==null||data.getData()==null||f==null)return;
        new Thread(()->{
            try{
                try(InputStream in=new FileInputStream(f);OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")){
                    byte[] buf=new byte[65536];int n;
                    while((n=in.read(buf))!=-1)out.write(buf,0,n);
                }
                runOnUiThread(()->message("已另存原始录像"));
            }catch(Exception e){runOnUiThread(()->message("另存失败，原录像仍在应用内"));}
        },"save-camera").start();
    }
}
