package cn.roadlog;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.hardware.camera2.*;
import android.hardware.camera2.params.OutputConfiguration;
import android.media.MediaRecorder;
import android.os.*;
import android.util.Size;
import android.view.Surface;
import android.view.OrientationEventListener;
import java.io.*;
import java.util.*;

/** User-started video only. Never starts or stops the independent location service. */
public final class CameraRecorder extends Service {
    private static final long MB=1024L*1024,RESERVE=512*MB;
    private static final String CHANNEL="road-camera";
    private HandlerThread worker;
    private Handler io;
    private CameraDevice camera;
    private CameraCaptureSession stream;
    private MediaRecorder recorder;
    private Surface surface,encoder;
    private CameraCrop crop;
    private DashHud stamp;
    private OriginalMarks.Income income;
    private int mode;
    private CameraProfiles.Profile profile;
    private LensChoice lens;
    private LensChoice fallback;
    private CameraFeed feed;
    private OrientationEventListener mount;
    private volatile int mountRotation;
    private File current,next;
    private long started,elapsed,segmentLength;
    private boolean realtime,firstCapture;
    private FixStatus gps;
    private boolean opening,recording,closed;
    private RoadApp app;
    private String trip;
    static File folder(Context context){return new File(context.getFilesDir(),"dashcam");}
    static File[] files(Context context){
        File[] list=folder(context).listFiles((dir,name)->name.matches("[0-9]{13}(-[0-9]+)?[.]mp4"));
        if(list==null)return new File[0];
        Arrays.sort(list,Collections.reverseOrder());return list;
    }
    static long timestamp(File file){return Long.parseLong(file.getName().substring(0,13));}
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public void onCreate(){
        super.onCreate();app=(RoadApp)getApplication();
        worker=new HandlerThread("road-camera");worker.start();io=new Handler(worker.getLooper());
    }
    private Notification notice(String message){
        PendingIntent open=PendingIntent.getActivity(this,10,new Intent(this,CameraActivity.class),
            PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop=PendingIntent.getService(this,11,new Intent(this,CameraRecorder.class).setAction("stop"),
            PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.recording)
            .setContentTitle("行车录像 · 无声音").setContentText(message).setContentIntent(open)
            .setOngoing(true).setOnlyAlertOnce(true).addAction(new Notification.Action.Builder(
                android.graphics.drawable.Icon.createWithResource(this,R.drawable.recording),"停止录像",stop).build()).build();
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent==null||"stop".equals(intent.getAction())){io.post(()->finishVideo(""));return START_NOT_STICKY;}
        if(opening)return START_NOT_STICKY;
        opening=true;
        trip=intent.getStringExtra("trip");
        gps=app.request;
        mode=app.cameraLink.stampMode();
        income=app.nextIncome.take(app.rides(),mode,DashTrack.local(System.currentTimeMillis()).substring(0,10));
        try{
            getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CHANNEL,"行车录像",NotificationManager.IMPORTANCE_LOW));
            startForeground(33,notice("正在启动"+CameraLenses.label(this)));
            mountRotation=intent.getIntExtra("rotation",0);
            // Screen rotation can be locked even when the phone is mounted sideways.
            mount=new OrientationEventListener(this){
                @Override public void onOrientationChanged(int degrees){
                    mountRotation=CameraFrame.mount(degrees,mountRotation);
                }
            };
            boolean sample=mount.canDetectOrientation();
            if(sample)mount.enable();
            // Keep tracking the physical mount, including when the UI is locked or the screen is off.
            io.postDelayed(this::open,sample?220:0);
        }catch(RuntimeException ex){io.post(()->finishVideo("相机服务未获授权"));}
        return START_NOT_STICKY;
    }
    private void open(){
        if(closed)return;
        try{
            File dir=folder(this);
            if((!dir.isDirectory()&&!dir.mkdirs())||dir.getUsableSpace()<RESERVE+160*MB){
                finishVideo("存储不足，请先另存并清理录像");return;
            }
            CameraManager manager=getSystemService(CameraManager.class);
            List<CameraLenses> choices=CameraLenses.scan(manager);
            String selected=CameraLenses.chosen(this);
            CameraLenses option=CameraLenses.find(choices,selected);
            if(option==null){finishVideo("所选镜头不可用，请重新选择录像镜头");return;}
            lens=option.lens;
            var info=option.info;
            var map=option.map;
            profile=option.profiles.pick(CameraProfiles.chosen(this));
            if(profile==null){finishVideo("所选镜头不支持当前规格，请重新选择或改为自动");return;}
            if(LensChoice.AUTO.equals(selected)&&(lens.physical!=null||lens.zoom<1)){
                for(CameraLenses c:choices)if(c.lens.id.equals(lens.id)&&c.lens.physical==null&&c.lens.zoom==1
                        &&c.profiles.pick(profile.label())!=null&&Objects.equals(info.get(CameraCharacteristics.SENSOR_ORIENTATION),
                        c.info.get(CameraCharacteristics.SENSOR_ORIENTATION)))fallback=c.lens;
            }
            Size size=profile.size;
            realtime=Integer.valueOf(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME)
                .equals(info.get(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE));
            current=File.createTempFile("clip-",".part",dir);
            recorder=new MediaRecorder();
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setVideoSize(size.getWidth(),size.getHeight());
            recorder.setVideoFrameRate(profile.fps);recorder.setVideoEncodingBitRate(profile.bps);
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
            CameraFrame frame=new CameraFrame(info.get(CameraCharacteristics.SENSOR_ORIENTATION),()->mountRotation,lens.front);
            // Pixels are upright and landscape even in players which ignore rotation metadata.
            recorder.setOrientationHint(0);
            recorder.setOutputFile(current);recorder.setMaxFileSize(128*MB);
            recorder.setOnErrorListener((r,a,b)->finishVideo("编码中断，请检查最近一段"));
            recorder.setOnInfoListener((r,what,extra)->roll(what));
            recorder.prepare();encoder=recorder.getSurface();
            try{
                stamp=HudEditor.live(this);
                stamp.forRecording(mode);
                if(income!=null&&app.rides()){
                    stamp.incomeDay=income.day;stamp.incomeValue=income.value;
                }
                income=null;
                crop=new CameraCrop();
                surface=crop.setup(encoder,size,frame,profile.pace()?profile.fps:0,io,app,stamp,realtime,
                    ()->finishVideo("横版画面处理失败，请降低录像规格后重试"));
            }catch(RuntimeException error){
                finishVideo("无法启动带时间水印的录像，请降低规格后重试");return;
            }
            // A high-rate stream cannot assume simultaneous camera outputs.
            try{
                if(profile.mirrorPreview()){
                    int w=Math.min(1280,size.getWidth());
                    Size preview=new Size(w,Math.round((float)w*size.getHeight()/size.getWidth()));
                    feed=new CameraFeed(preview,new CameraFrame(0,()->0),on->io.post(()->preview(on)));
                }else{
                    Size[] supported=map.getOutputSizes(android.graphics.SurfaceTexture.class);
                    Size previewSize=null;
                    if(supported!=null)for(Size candidate:supported){
                        int w=candidate.getWidth(),h=candidate.getHeight();
                        if(w>1280||w>size.getWidth()||w*size.getHeight()!=h*size.getWidth())continue;
                        long min=map.getOutputMinFrameDuration(android.graphics.SurfaceTexture.class,candidate);
                        if(!RecordRate.fastEnough(min,profile.ae.getUpper()))continue;
                        if(previewSize==null||w>previewSize.getWidth())previewSize=candidate;
                    }
                    if(previewSize!=null)feed=new CameraFeed(previewSize,frame,on->io.post(()->preview(on)));
                }
            }catch(RuntimeException unsupported){feed=null;}
            if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)throw new SecurityException();
            manager.openCamera(lens.id,new CameraDevice.StateCallback(){
                @Override public void onOpened(CameraDevice device){
                    if(closed){device.close();return;}
                    camera=device;configure();
                }
                @Override public void onError(CameraDevice device,int code){device.close();finishVideo("相机被占用或不可用");}
                @Override public void onDisconnected(CameraDevice device){device.close();finishVideo("相机连接中断");}
            },io);
            io.postDelayed(()->{if(!recording)finishVideo("相机启动超时");},12000);
        }catch(Exception e){finishVideo("无法启动，请检查权限、相机占用和编解码支持");}
    }
    private void repeat(boolean preview)throws CameraAccessException{
        CaptureRequest.Builder request=camera.createCaptureRequest(CameraDevice.TEMPLATE_RECORD);
        request.addTarget(surface);
        request.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,profile.ae);
        if(Build.VERSION.SDK_INT>=30&&lens.zoom<1)request.set(CaptureRequest.CONTROL_ZOOM_RATIO,lens.zoom);
        if(preview)request.addTarget(feed.surface);
        CameraCaptureSession.CaptureCallback callback=new CameraCaptureSession.CaptureCallback(){
            @Override public void onCaptureStarted(CameraCaptureSession session,CaptureRequest r,long time,long number){
                if(firstCapture||closed)return;
                firstCapture=true;
                long now=SystemClock.elapsedRealtime();
                // UNKNOWN timestamps may use a different time base. Use receipt time in that case.
                long frame=time/1_000_000L;
                elapsed=realtime&&frame>0&&frame<=now&&now-frame<5000?frame:now;
                started=System.currentTimeMillis()-(now-elapsed);
            }
        };
        if(profile.highSpeed){
            CameraConstrainedHighSpeedCaptureSession fast=(CameraConstrainedHighSpeedCaptureSession)stream;
            fast.setRepeatingBurst(fast.createHighSpeedRequestList(request.build()),callback,io);
        }else stream.setRepeatingRequest(request.build(),callback,io);
    }
    private void preview(boolean on){
        if(closed||feed==null||!recording)return;
        if(profile.mirrorPreview()){
            if(!crop.preview(on?feed:null))app.feed=null;
            return;
        }
        try{repeat(on);}
        catch(CameraAccessException|RuntimeException failure){
            // A rejected second target should not cost an otherwise valid recording.
            try{repeat(false);}catch(Exception lost){finishVideo("相机连接中断");return;}
            app.feed=null;
            // Keep configured surfaces alive until the camera session itself closes.
        }
    }
    private void configurationFailed(){
        if(closed)return;
        if(feed!=null&&!profile.mirrorPreview()){feed.close();feed=null;}
        else if(fallback!=null){lens=fallback;fallback=null;}
        else {finishVideo("设备不支持此镜头与规格组合，请改选其他镜头或自动规格");return;}
        configure();
    }
    private void configure(){
        try{
            List<Surface> outputs=feed==null||profile.mirrorPreview()?Collections.singletonList(surface):Arrays.asList(surface,feed.surface);
            CameraCaptureSession.StateCallback callback=new CameraCaptureSession.StateCallback(){
                @Override public void onConfigureFailed(CameraCaptureSession session){session.close();configurationFailed();}
                @Override public void onConfigured(CameraCaptureSession session){
                    if(closed){session.close();return;}
                    stream=session;
                    try{
                        try{repeat(false);}
                        catch(CameraAccessException|RuntimeException unsupported){
                            stream=null;session.close();configurationFailed();return;
                        }
                        recorder.start();started=System.currentTimeMillis();elapsed=SystemClock.elapsedRealtime();recording=true;
                        app.activeStamp=stamp.copy();app.feed=feed;
                        app.cameraMessage="正在录像 · "+lens.label()+(profile.highSpeed?" · 高速":"")+" · 横版目标 "+profile.label()+" · "+OriginalMarks.label(stamp.fields());app.cameraSince=started;
                        app.events.add("system","CAMERA_START",null,0);
                        getSystemService(NotificationManager.class).notify(33,notice("正在录像，点此管理或停止"));
                        watch();
                    }catch(Exception ex){finishVideo(profile.highSpeed?"设备未能启动高速录像，请降帧或切换镜头":"录像启动失败");}
                }
            };
            if(profile.highSpeed){
                camera.createConstrainedHighSpeedCaptureSession(outputs,callback,io);
            }else if(lens.physical!=null&&Build.VERSION.SDK_INT>=28){
                List<OutputConfiguration> configs=new ArrayList<>();
                for(Surface target:outputs){
                    OutputConfiguration config=new OutputConfiguration(target);
                    config.setPhysicalCameraId(lens.physical);
                    configs.add(config);
                }
                camera.createCaptureSessionByOutputConfigurations(configs,callback,io);
            }else camera.createCaptureSession(outputs,callback,io);
        }catch(Exception ex){configurationFailed();}
    }
    private void watch(){
        if(closed)return;
        if(folder(this).getUsableSpace()<RESERVE){finishVideo("空间不足，已停止录像");return;}
        io.postDelayed(this::watch,4000);
    }
    private void roll(int what){
        if(closed)return;
        try{
            if(what==MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_APPROACHING&&next==null){
                next=File.createTempFile("clip-",".part",folder(this));
                recorder.setNextOutputFile(next);
            }else if(what==MediaRecorder.MEDIA_RECORDER_INFO_NEXT_OUTPUT_FILE_STARTED&&next!=null){
                long callback=SystemClock.elapsedRealtime();
                boolean saved=publish();
                long boundary=ClipSync.next(elapsed,segmentLength,callback);
                started+=boundary-elapsed;elapsed=boundary;
                current=next;next=null;
                if(!saved)finishVideo("上一段无法归档，请检查存储");
            }else if(what==MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED){
                finishVideo("设备未能连续分段，请重新开始");
            }
        }catch(Exception e){finishVideo("分段失败，已停止录像");}
    }
    private boolean publish(){
        if(current==null||current.length()==0)return false;
        if(trip==null&&(gps==null||gps.fixUtc==0))gps=app.request;
        long utc=gps==null?0:gps.fixUtc;
        long time=ClipSync.start(elapsed,started,gps==null?0:gps.fixElapsed,utc);
        File file=new File(folder(this),time+".mp4");
        for(int i=1;file.exists();i++)file=new File(folder(this),time+"-"+i+".mp4");
        if(!current.renameTo(file))return false;
        segmentLength=ClipCatalog.duration(file);
        app.cameraLink.tag(file,trip,utc>0,segmentLength,stamp.fields());
        app.events.add("system","CAMERA_SEGMENT",null,0);return true;
    }
    private void finishVideo(String reason){
        if(closed)return;
        closed=true;
        app.feed=null;app.activeStamp=null;
        try{if(stream!=null)stream.stopRepeating();}catch(Exception ignored){}
        if(recording){
            try{recorder.stop();if(!publish())reason="录像保存失败";}
            catch(RuntimeException e){reason="最近一段未完成，可能录制时间太短";}
        }
        try{if(stream!=null)stream.close();}catch(RuntimeException ignored){}
        try{if(camera!=null)camera.close();}catch(RuntimeException ignored){}
        if(surface!=null&&surface!=encoder)surface.release();
        if(crop!=null)crop.close();
        if(feed!=null)feed.close();
        try{if(recorder!=null)recorder.release();}catch(RuntimeException ignored){}
        if(encoder!=null)encoder.release();
        if(current!=null&&current.length()==0)current.delete();
        if(next!=null&&next.length()==0)next.delete();
        app.cameraMessage=reason.isEmpty()?(recording?"已停止并保存":"已取消"):reason;
        if(trip!=null&&!reason.isEmpty())new Handler(Looper.getMainLooper()).post(()->android.widget.Toast.makeText(app,app.cameraMessage,android.widget.Toast.LENGTH_LONG).show());
        app.cameraRate=0;app.cameraSince=0;app.cameraTrip=null;app.cameraRunning=false;
        app.events.add("system",reason.isEmpty()?"CAMERA_STOP":"CAMERA_FAIL",null,0);
        stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();
    }
    @Override public void onTaskRemoved(Intent intent){if(trip==null)io.post(()->finishVideo(""));super.onTaskRemoved(intent);}
    @Override public void onDestroy(){
        if(mount!=null)mount.disable();
        io.post(()->finishVideo(""));worker.quitSafely();super.onDestroy();
    }
}
