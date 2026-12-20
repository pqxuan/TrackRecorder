package cn.roadlog;

import android.app.Activity;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Local editing session. Neither the input URI nor the derived track is persisted. */
public final class DashActivity extends Activity {
    private static final int PICK=40;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private RoadApp app;
    private final String clipId=java.util.UUID.randomUUID().toString();
    private DashTrack track;
    private ClipSync matched;
    private int selected=-1;
    private LinearLayout navigation;
    private Button prior,following;
    private TextView ordinal;
    private LinearLayout root,body,controls;
    private FrameLayout stage;
    private ScrollView scroll;
    private VideoView video;
    private View overlay;
    private DashHud hud;
    private TextView stampNote;
    private MediaPlayer player;
    private TextView clock,status,source;
    private Button play,choose,recordingBanner;
    private long nextStatus;
    private CheckBox income,incomePlacement;
    private TextView incomeStatus;
    private SeekBar seek;
    private EditText entry;
    private Uri clip;
    private int width=16,height=9,duration,position;
    private long origin,base;
    private boolean dragging,aligned,visible;
    private int ink,muted,accent,paper,tint;
    private final Runnable tick=new Runnable(){
        @Override public void run(){
            if(!visible)return;
            if(SystemClock.uptimeMillis()>=nextStatus){
                nextStatus=SystemClock.uptimeMillis()+2000;
                updateRecordingBanner();
            }
            if(!dragging&&player!=null&&video.isPlaying()){
                position=video.getCurrentPosition();
                refresh();
            }
            main.postDelayed(this,80);
        }
    };
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private void note(String text){Toast.makeText(this,text,Toast.LENGTH_LONG).show();}
    private LinearLayout column(){
        LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;
    }
    private LinearLayout row(LinearLayout parent){
        LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);
        parent.addView(r,new LinearLayout.LayoutParams(-1,-2));return r;
    }
    private TextView label(LinearLayout parent,String title,int size,int color){
        TextView t=new TextView(this);
        t.setText(title);t.setTextSize(size);t.setTextColor(color);
        t.setPadding(dp(5),dp(7),dp(5),dp(7));parent.addView(t);return t;
    }
    private Button button(LinearLayout parent,String text,boolean primary,Runnable action){
        Button b=new Button(this);
        b.setAllCaps(false);b.setText(text);b.setTextSize(14);b.setMinWidth(0);b.setMinimumWidth(0);
        b.setMinHeight(dp(48));b.setPadding(dp(8),dp(5),dp(8),dp(5));
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(primary?accent:tint);bg.setCornerRadius(dp(24));b.setBackground(bg);
        b.setTextColor(primary?paper:ink);b.setOnClickListener(v->action.run());
        LinearLayout.LayoutParams lp=parent.getOrientation()==LinearLayout.HORIZONTAL?
            new LinearLayout.LayoutParams(0,-2,1):new LinearLayout.LayoutParams(-1,-2);
        lp.setMargins(dp(3),dp(4),dp(3),dp(4));parent.addView(b,lp);return b;
    }
    private CheckBox option(String text,boolean selected,java.util.function.Consumer<Boolean> set){
        CheckBox check=new CheckBox(this);
        check.setText(text);check.setTextColor(ink);check.setTextSize(15);check.setMinHeight(dp(48));
        check.setButtonTintList(android.content.res.ColorStateList.valueOf(accent));check.setChecked(selected);
        check.setOnCheckedChangeListener((button,yes)->{set.accept(yes);overlay.invalidate();});
        controls.addView(check);return check;
    }
    private void clearIncome(){
        if(income!=null){
            boolean baked=hud.has(OriginalMarks.INCOME);
            income.setChecked(false);income.setEnabled(!baked);
            incomePlacement.setEnabled(!baked);
            incomeStatus.setText(baked?"原片已含收入，无法移除":"收入已关闭 · 导出不含收入");
        }
        hud.incomeDay=null;hud.incomeValue=null;
    }
    private void showIncome(boolean enabled){
        hud.incomeDay=null;hud.incomeValue=null;
        if(hud.has(OriginalMarks.INCOME)){incomeStatus.setText("原片已含收入，无法移除");return;}
        incomeStatus.setText("收入已关闭 · 导出不含收入");
        if(!enabled)return;
        if(!aligned||clip==null){
            clearIncome();note("请先确认录像时间对齐");return;
        }
        String day=DashTrack.local(base).substring(0,10);
        try{
            Long amount=app.orders.dayCents(day);
            if(amount==null){clearIncome();note(day+" 暂无记录");return;}
            hud.incomeDay=day;
            hud.incomeValue=String.format(Locale.ROOT,"¥%d.%02d",amount/100,amount%100);
            incomeStatus.setText(getString(R.string.dash_income_on,day,hud.incomeValue));
        }catch(RuntimeException ex){
            clearIncome();note("暂时无法读取收入，已关闭显示");
        }
    }
    private static final int SAVE_COPY=41;
    private int from,to;
    private TextView rangeText,hiddenText;
    private int hideFrom=-1,hideTo=-1;
    private ClipPlan sharePlan;
    private DashTrack sharedTrack;
    private CheckBox privateCopy;
    private boolean cropped(){return privateCopy.isChecked()||from>0||to<duration||hideFrom>=0;}
    private void hideMark(boolean start){
        if(player==null)return;
        pause();
        if(start){
            if(position<=from||position>=to){note("请在选段中间标记。如需隐藏开头，请调整起点");return;}
            hideFrom=position;hideTo=-1;
        }else{
            if(hideFrom<0||position<=hideFrom||position>=to){
                note("请先标记隐藏开始，再选其后的结束点，须早于选段终点");return;
            }
            hideTo=position;
        }
        describeRange();
    }
    private final FusionLayer fusion=new FusionLayer();
    private java.io.File mapMovie;
    private Button fusionButton;
    private TextView fusionMessage;
    private boolean preferMovie,readingFrame;
    private long imageAt=-1;
    private android.graphics.Bitmap mapImage;
    private FusionSource previewSource; // owned exclusively by the single editor I/O executor

    private boolean movieInset(){return fusion.enabled&&preferMovie&&mapMovie!=null&&!cropped();}
    private String fusionLabel(){
        return !fusion.enabled?"仅仪表":movieInset()?"同趟地图视频":"动态轨迹";
    }
    private void fusionPanel(){
        String id=getIntent().getStringExtra("trip"),color=getIntent().getStringExtra("color");
        if(id!=null&&id.matches("[0-9a-f-]{36}")){
            try{
                java.io.File candidate=MovieFiles.resolve(app.movies,id);
                if(candidate.isFile())mapMovie=candidate;
            }catch(IllegalArgumentException ignored){}
        }
        if(color!=null&&color.matches("#[a-fA-F0-9]{6}"))fusion.color=android.graphics.Color.parseColor(color);
        fusionButton=button(controls,"融合导出 · 仅仪表",false,()->{
            pause();
            String[] choices=mapMovie==null||cropped()?new String[]{"仅仪表","动态轨迹画中画"}:
                new String[]{"仅仪表","动态轨迹画中画","同趟地图视频画中画"};
            new android.app.AlertDialog.Builder(this).setTitle("录像与轨迹融合")
                .setItems(choices,(d,index)->{
                    fusion.enabled=index>0;preferMovie=index==2;updateFusion();
                }).setNegativeButton("取消",null).show();
        });
        fusionMessage=label(controls,"",13,muted);
        LinearLayout placement=row(controls);
        Button side=button(placement,"移到左边",false,()->{
            fusion.left=!fusion.left;updateFusion();
        });
        Button size=button(placement,"放大画中画",false,()->{
            fusion.large=!fusion.large;updateFusion();
        });
        fusionControls=()->{
            placement.setVisibility(fusion.enabled?View.VISIBLE:View.GONE);
            side.setText(fusion.left?"移到右边":"移到左边");
            size.setText(fusion.large?"缩小画中画":"放大画中画");
        };

    }
    private Runnable fusionControls;
    private void updateFusion(){
        fusionButton.setText("融合导出 · "+fusionLabel());
        String help=cropped()?"分享或裁剪时仅使用保留路段绘制动态轨迹，不读取完整地图视频。":
            mapMovie==null?"可直接叠加动态轨迹。如需地图画面，请先在本趟「导出视频」生成完整版。":
            "地图视频会按同一时刻取帧，包含地名及原始路线。可改用动态轨迹。";
        fusionMessage.setText(help);
        fusionControls.run();overlay.invalidate();
        if(!movieInset())clearMap();
    }
    private void clearMap(){
        imageAt=-1;mapImage=null;
        io.execute(this::closeMap);
    }
    private void closeMap(){
        if(previewSource!=null){previewSource.close();previewSource=null;}
    }
    private void requestFrame(long utc){
        if(readingFrame||!visible||working||utc==imageAt||track.index(utc)<0||isDestroyed())return;
        readingFrame=true;
        java.io.File file=mapMovie;
        io.execute(()->{
            android.graphics.Bitmap loaded=null;
            try{
                if(previewSource==null)previewSource=new FusionSource(file);
                loaded=previewSource.frame(track,utc);
            }catch(Exception|OutOfMemoryError e){closeMap();}
            android.graphics.Bitmap result=loaded;
            main.post(()->{
                readingFrame=false;
                if(isDestroyed()||isFinishing()||working||!movieInset())return;
                if(result==null){
                    preferMovie=false;updateFusion();note("地图视频暂时无法读取，已改为动态轨迹");return;
                }
                imageAt=utc;mapImage=result;overlay.invalidate();
            });
        });
    }
    private void compose(android.graphics.Canvas canvas,int w,int h,DashTrack display,long time){
        boolean movie=movieInset();
        if(movie)requestFrame(time);
        fusion.draw(canvas,w,h,hud,display,time,movie,Math.abs(imageAt-time)<300?mapImage:null);
    }
    private void drawOverlay(android.graphics.Canvas canvas,int w,int h){
        if(player==null)return;
        if(cropped()){
            if(sharePlan==null&&(hideTo<0||to-from>ClipPlan.MAX_MS)){
                // Keep the source visible while the user finds the trim points in a long recording.
                if(position>=from&&position<to)return;
            }
            if(sharePlan==null||!sharePlan.keeps(position)){
                canvas.drawColor(0xff101513);
                android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                paint.setColor(0xffe0eae6);paint.setTextSize(Math.min(w/15f,dp(18)));
                paint.setTextAlign(android.graphics.Paint.Align.CENTER);
                canvas.drawText(sharePlan==null?"请完成选段":"已裁掉 · 不会导出",w/2f,h/2f,paint);
                return;
            }
            compose(canvas,w,h,sharedTrack,base+position);
        }else compose(canvas,w,h,track,base+position);
    }
    private java.io.File pending;
    private volatile boolean cancel;
    private boolean working;
    private void exportPanel(){
        label(controls,"导出 MP4",18,ink);
        rangeText=label(controls,"选择录像后可设置导出范围",14,accent);
        LinearLayout marks=row(controls);
        button(marks,"设为起点",false,()->{
            if(player==null)return;
            pause();from=position;
            if(to<=from)to=duration;
            describeRange();
        });
        button(marks,"设为终点",false,()->{
            if(player==null)return;
            pause();if(position<=from){note("终点须晚于起点");return;}
            to=position;describeRange();
        });
        button(marks,"重置范围",false,()->{from=0;to=duration;hideFrom=hideTo=-1;describeRange();});
        label(controls,"分享前隐藏敏感路段",17,ink);
        privateCopy=option("分享副本 · 仅使用所选范围内的 GPS",false,v->describeRange());
        label(controls,"在时间轴选好起点和终点，可另裁一段中途画面。裁剪会限制小路线图并重新累计里程。编辑时仍可听原声，合成预览只含保留片段。",13,muted);
        hiddenText=label(controls,"还未标记中途时段",14,accent);
        LinearLayout hidden=row(controls);
        button(hidden,"隐藏开始",false,()->hideMark(true));
        button(hidden,"隐藏结束",false,()->hideMark(false));
        button(hidden,"清除中段",false,()->{hideFrom=hideTo=-1;describeRange();});
        label(controls,"在时间轴上暂停并设置起终点。单次最多 180 秒，合成副本静音。请检查门牌、路标等可识别信息。",13,muted);
        button(controls,"合成并检查视频",true,this::prepareExport);
    }
    private void describeRange(){
        boolean forced=from>0||to<duration||hideFrom>=0;
        privateCopy.setEnabled(!forced);
        if(forced&&!privateCopy.isChecked()){privateCopy.setChecked(true);return;}
        sharePlan=null;sharedTrack=null;
        hiddenText.setText(hideFrom<0?"未标记中途时段":"隐藏 "+elapsed(hideFrom)+" 至 "+(hideTo<0?"待标记":elapsed(hideTo)));
        String range=elapsed(from)+" 至 "+elapsed(to);
        try{
            ClipPlan plan=new ClipPlan(from,to,hideFrom,hideTo,MovieWriter.FPS);
            if(cropped()){
                sharePlan=plan;sharedTrack=plan.visibleTrack(track,base);
            }
            rangeText.setText(getString(R.string.dash_range,cropped()?"分享副本":"完整画面",range,elapsed(plan.ms)));
        }catch(IllegalArgumentException ex){
            rangeText.setText(getString(R.string.dash_range_invalid,range));
        }
        updateFusion();
    }
    private void prepareExport(){
        pause();
        if(working||player==null||!aligned||!entry.getText().toString().equals(DashTrack.local(base))){
            note("请先应用首帧时间并确认已对齐");return;
        }
        if(app.db.recording()!=null){note("请先暂停或保存当前 GPS 记录");return;}
        ClipPlan plan;
        try{plan=new ClipPlan(from,to,hideFrom,hideTo,MovieWriter.FPS);}
        catch(IllegalArgumentException e){note("请核对起终点、中段标记和 180 秒时长上限");return;}
        if(plan.ms<1000){note("至少需要保留 1 秒");return;}
        if(!track.overlaps(base+from,to-from)){note("导出时段与 GPS 无交集");return;}
        String summary=fusionLabel()+(movieInset()?" · 含完整地图画面与地名":"")+"\n"+rangeText.getText()+"\n"+(hideFrom<0?"":hiddenText.getText()+"\n")+
            (incomeStatus==null?"":incomeStatus.getText()+"\n")+"静音 MP4 · 请检查门牌、地标及画面自带的文字";
        new android.app.AlertDialog.Builder(this).setTitle("确认生成本机预览？").setMessage(summary)
            .setNegativeButton("返回检查",null).setPositiveButton("开始合成",(d,b)->encode(plan,summary)).show();
    }
    private void encode(ClipPlan plan,String summary){
        if(!visible||working||clip==null)return;
        if(app.db.recording()!=null){note("先记录，暂停导出");return;}
        working=true;cancel=false;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        android.app.ProgressDialog progress=new android.app.ProgressDialog(this);
        progress.setProgressStyle(android.app.ProgressDialog.STYLE_HORIZONTAL);
        progress.setMax(plan.frames);progress.setTitle("合成视频");progress.setMessage("请保持前台，退出将中止任务");
        progress.setCancelable(false);progress.setButton(android.app.Dialog.BUTTON_NEGATIVE,"中止",(d,b)->{});
        progress.show();
        progress.getButton(android.app.Dialog.BUTTON_NEGATIVE).setOnClickListener(v->{
            cancel=true;progress.setMessage("正在中止…");v.setEnabled(false);
        });
        java.io.File output=new java.io.File(getCacheDir(),"dash-"+java.util.UUID.randomUUID()+".mp4");
        Uri input=clip;
        int w=width,h=height;
        long start=base;
        DashHud artwork=hud.copy();
        FusionLayer layout=fusion.copy();
        java.io.File map=movieInset()?mapMovie:null;
        clearMap();
        DashTrack retained=cropped()?plan.visibleTrack(track,start):track;
        if(cropped())app.events.add("export","CLIP_CROP",clipId,0);
        app.events.add("export","CLIP_ENCODE",clipId,0);
        io.execute(()->{
            String failure=null;
            try{
                new ClipEncoder(w,h,start,retained,artwork).fusion(layout,map).encode(this,input,output,plan,
                    ()->cancel,done->{if(done%6==0||done==plan.frames)main.post(()->progress.setProgress(done));});
            }catch(Exception|OutOfMemoryError e){
                failure=cancel?"CLIP_CANCEL":"SPACE".equals(e.getMessage())?"SPACE":
                    "FRAME_GAP".equals(e.getMessage())||"SHORT_VIDEO".equals(e.getMessage())?"CLIP_SHORT":
                    "YUV".equals(e.getMessage())?"CLIP_COLOR_FAIL":"CLIP_ENCODE_FAIL";
            }
            String error=failure;
            main.post(()->{
                working=false;
                if(!isDestroyed()){
                    progress.dismiss();getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                }
                if(cancel||error!=null||!visible||isFinishing()||isDestroyed()){
                    output.delete();
                    String code=cancel||error==null?"CLIP_CANCEL":error;
                    app.events.add("export",code,clipId,0);
                    if("CLIP_CANCEL".equals(code)){if(visible)note("已中止合成");}
                    else failure("合成失败，请检查空间、格式或缩短选段",code);
                    return;
                }
                app.events.add("export","CLIP_DONE",clipId,0);
                review(output,summary);
            });
        });
    }
    private void review(java.io.File output,String summary){
        LinearLayout review=column();review.setBackgroundColor(paper);
        VideoView movie=new VideoView(this);
        MediaController media=new MediaController(this);movie.setMediaController(media);
        review.addView(movie,new LinearLayout.LayoutParams(-1,0,1));
        label(review,summary,14,ink);
        android.app.Dialog dialog=new android.app.Dialog(this,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        dialog.setContentView(review);
        LinearLayout actions=row(review);
        button(actions,"返回修改",false,dialog::dismiss);
        Button save=button(actions,"另存 MP4",true,()->{
            try{
                pending=output;
                Intent create=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("video/mp4").putExtra(Intent.EXTRA_TITLE,"行车仪表盘.mp4");
                startActivityForResult(create,SAVE_COPY);dialog.dismiss();
            }catch(RuntimeException ex){pending=null;note("无法打开保存位置");}
        });
        save.setEnabled(false);
        dialog.setOnDismissListener(d->{movie.stopPlayback();if(pending!=output)output.delete();});
        movie.setOnPreparedListener(mp->{save.setEnabled(true);movie.start();});
        movie.setOnErrorListener((mp,what,extra)->{save.setEnabled(false);note("无法播放合成结果，请返回重试");return true;});
        dialog.show();movie.setVideoPath(output.getAbsolutePath());
    }
    private void saveCopy(Uri out){
        java.io.File file=pending;pending=null;
        if(file==null)return;
        if(out==null||out.equals(clip)||!"content".equals(out.getScheme())){
            file.delete();if(out!=null)note("请选择新的输出文件");return;
        }
        io.execute(()->{
            try{
                try(java.io.OutputStream stream=getContentResolver().openOutputStream(out,"wt")){
                    if(stream==null)throw new java.io.IOException();
                    java.nio.file.Files.copy(file.toPath(),stream);
                }
                app.events.add("export","FILE_SAVED",clipId,0);
                main.post(()->{if(!isDestroyed()){clearIncome();note("已另存静音 MP4");}});
            }catch(Exception ex){
                app.events.add("export","FILE_FAIL",clipId,0);
                main.post(()->{failure("另存失败，请检查可用空间与目录权限","FILE_FAIL");});
            }finally{file.delete();}
        });
    }
    private void updateRecordingBanner(){
        try{
            boolean active=app.db.recording()!=null;
            recordingBanner.setVisibility(active?View.VISIBLE:View.GONE);
        }catch(RuntimeException error){
            recordingBanner.setText("暂时无法确认记录状态 · 返回记录页");
            recordingBanner.setVisibility(View.VISIBLE);
            return;
        }
        recordingBanner.setText("正在记录 · 返回记录页");
    }
    private void goHome(){
        Runnable leave=()->{
            setResult(RESULT_OK,new Intent().putExtra("home",true));finish();
        };
        if(clip==null){leave.run();return;}
        pause();
        new android.app.AlertDialog.Builder(this).setTitle("返回记录页？")
            .setMessage("将离开本次录像编辑，原录像和 GPS 行程不受影响。")
            .setPositiveButton("返回记录页",(d,w)->leave.run()).setNegativeButton("继续编辑",null).show();
    }
    private void showDiagnostics(){
        setResult(RESULT_OK,new Intent().putExtra("diagnostic",clipId.substring(0,8)));
        finish();
    }
    private void failure(String message,String code){
        if(isFinishing()||isDestroyed()||!visible)return;
        new android.app.AlertDialog.Builder(this).setTitle(message+" · "+code)
            .setMessage("可继续修改或退出录像编辑，查看本次操作的诊断记录。")
            .setNegativeButton("继续编辑",null)
            .setPositiveButton("退出并查看诊断",(d,w)->showDiagnostics()).show();
    }
    private void panel(){
        label(controls,"行程水印",18,ink);
        stampNote=label(controls,"",14,muted);
        stampNote.setVisibility(View.GONE);
        TextView appearance=label(controls,HudEditor.STYLES[hud.style],14,accent);
        button(controls,"水印风格与自定义",false,()->{
            pause();
            new HudEditor(this,hud,value->{
                hud=value;appearance.setText(HudEditor.STYLES[hud.style]);overlay.invalidate();
            });
        });
        label(controls,"按最近至少 200 米的连续轨迹估算平均坡度。定位精度不足、停车、断段或高度波动过大时隐藏。",13,muted);
        if(!app.rides())return;
        label(controls,"收入",18,ink);
        incomeStatus=label(controls,"收入已关闭 · 导出不含收入",14,accent);
        income=option("显示录像首日已记录收入",false,this::showIncome);
        incomePlacement=option("将收入移至右上方",false,v->hud.incomeRight=v);
        label(controls,"按首帧本地日期显示全天汇总，跨午夜也保持该日期。订单没有完成时刻，金额不会随播放增长。",13,muted);
    }
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        app=(RoadApp)getApplication();track=app.pendingTrack;app.pendingTrack=null;
        if(track==null){note("请从行程详情重新选择录像");finish();return;}
        app.events.add("export","CLIP_ENTER",clipId,0);
        try{
            hud=new DashHud();HudEditor.load(this,hud);
            buildEditor();
            app.events.add("export","CLIP_READY",clipId,0);
        }catch(RuntimeException|LinkageError failure){
            String code=failure instanceof NullPointerException?"CLIP_NULL_FAIL":
                failure instanceof LinkageError?"CLIP_API_FAIL":"CLIP_INIT_FAIL";
            app.events.add("export",code,clipId,0);
            note("录像编辑暂时无法打开，行程仍在本机 · "+code);
            setResult(RESULT_OK,new Intent().putExtra("diagnostic",clipId.substring(0,8)));
            finish();
        }
    }
    private void buildEditor(){
        boolean dark=(getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
        ink=dark?0xffe0eae6:0xff17201e;muted=dark?0xffb8cbc5:0xff465653;
        paper=dark?0xff101513:0xfff6faf8;accent=dark?0xff74dbc7:0xff006c60;tint=dark?0xff184f46:0xffd8eee7;
        root=column();root.setBackgroundColor(paper);
        if(Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v,insets)->{
                var p=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                v.setPadding(p.left,p.top,p.right,p.bottom);return WindowInsets.CONSUMED;
            });
            int light=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
                public void onViewAttachedToWindow(View view){
                    WindowInsetsController bars=view.getWindowInsetsController();
                    if(bars!=null)bars.setSystemBarsAppearance(dark?0:light,light);
                    view.requestApplyInsets();
                }
                public void onViewDetachedFromWindow(View view){}
            });
        }
        LinearLayout heading=row(root);
        button(heading,"返回",false,this::finish);
        TextView title=label(heading,"录像合成",19,ink);title.setGravity(Gravity.CENTER);
        choose=button(heading,"选择录像",true,this::choose);
        recordingBanner=button(root,"正在记录 · 返回记录页",false,this::goHome);
        recordingBanner.setVisibility(View.GONE);
        body=new LinearLayout(this);root.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        stage=new FrameLayout(this);stage.setBackgroundColor(0xff101513);body.addView(stage);
        video=new VideoView(this);stage.addView(video,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        overlay=new View(this){
            @Override protected void onDraw(android.graphics.Canvas canvas){
                drawOverlay(canvas,getWidth(),getHeight());
            }
        };
        stage.addView(overlay,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        stage.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->fit());
        scroll=new ScrollView(this);body.addView(scroll);
        controls=column();controls.setPadding(dp(13),dp(8),dp(13),dp(24));scroll.addView(controls);
        source=label(controls,"正在按回放时间查找本机录像…",14,muted);
        navigation=row(controls);
        prior=button(navigation,"上一段",false,()->switchMatch(selected-1));
        ordinal=label(navigation,"",14,ink);
        following=button(navigation,"下一段",false,()->switchMatch(selected+1));
        navigation.setVisibility(View.GONE);
        label(controls,"GPS  "+DashTrack.local(track.start())+"\n至  "+DashTrack.local(track.end()),13,muted);
        clock=label(controls,"尚未选择录像",15,ink);
        seek=new SeekBar(this);seek.setEnabled(false);seek.setMinimumHeight(dp(48));seek.setContentDescription("录像时间轴");
        controls.addView(seek,new LinearLayout.LayoutParams(-1,-2));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){pause();dragging=true;}
            public void onProgressChanged(SeekBar b,int p,boolean user){
                if(user){position=p;refresh();if(!dragging)seekTo(p);}
            }
            public void onStopTrackingTouch(SeekBar b){dragging=false;seekTo(b.getProgress());}
        });
        LinearLayout transport=row(controls);
        button(transport,"退 1 秒",false,()->seekTo(position-1000));
        play=button(transport,"播放",true,this::toggle);
        button(transport,"进 1 秒",false,()->seekTo(position+1000));
        status=label(controls,"需校准",15,accent);
        label(controls,"录像首帧时间 · 手机本地时区",14,ink);
        entry=new EditText(this);entry.setSingleLine(true);entry.setTextColor(ink);entry.setTextSize(16);
        entry.setHint("年-月-日 时:分:秒.毫秒");entry.setHintTextColor(muted);
        entry.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        entry.setContentDescription("录像首帧日期和时间");controls.addView(entry);
        entry.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(android.text.Editable value){
                if(player==null)return;
                if(!value.toString().equals(DashTrack.local(base))){
                    aligned=false;clearIncome();
                }
                refresh();
            }
        });
        LinearLayout actions=row(controls);
        button(actions,"首帧对齐 GPS 起点",false,()->change(track.start()));
        button(actions,"应用输入时间",false,()->{
            try{change(DashTrack.entered(entry.getText().toString().trim()));}
            catch(RuntimeException ex){note("请输入有效本地时间，例如 2026-01-01 08:00:00.000");}
        });
        LinearLayout nudge=row(controls);
        for(int n:new int[]{-1000,-100,100,1000})
            button(nudge,n%1000==0?(n<0?"−1 秒":"+1 秒"):(n<0?"−0.1 秒":"+0.1 秒"),false,()->change(base+n));
        button(controls,"确认已对齐",true,this::confirmAlignment);
        label(controls,"文件时间可能是写入时间。请拖到起步或转弯处核对，微调只影响当前合成。",13,muted);
        fusionPanel();panel();exportPanel();updateFusion();
        video.setOnErrorListener((mp,what,extra)->{fail();return true;});
        video.setOnCompletionListener(mp->{position=duration;play.setText("重播");refresh();});
        video.setOnPreparedListener(mp->{
            player=mp;duration=mp.getDuration();
            mp.setOnSeekCompleteListener(current->{
                if(player!=current||dragging||!visible||video.isPlaying())return;
                position=Math.max(0,Math.min(duration-1,current.getCurrentPosition()));
                refresh();
            });
            if(duration<=0){fail();return;}
            choose.setEnabled(true);showSegments();
            if(position>=duration&&selected>=0)aligned=false;
            if(to==0){from=0;to=duration;describeRange();}
            seek.setMax(duration);seek.setEnabled(true);fit();seekTo(position);
        });
        setContentView(root);layout();findRecording(0);
    }
    private void layout(){
        boolean wide=getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE;
        body.setOrientation(wide?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        stage.setLayoutParams(wide?new LinearLayout.LayoutParams(0,-1,1):new LinearLayout.LayoutParams(-1,0,0.8f));
        scroll.setLayoutParams(wide?new LinearLayout.LayoutParams(0,-1,1):new LinearLayout.LayoutParams(-1,0,1));
    }
    @Override public void onConfigurationChanged(Configuration cfg){super.onConfigurationChanged(cfg);if(scroll!=null)layout();}
    private void fit(){
        if(stage.getWidth()==0||stage.getHeight()==0)return;
        float scale=Math.min(stage.getWidth()/(float)width,stage.getHeight()/(float)height);
        int w=Math.max(1,Math.round(width*scale)),h=Math.max(1,Math.round(height*scale));
        video.setLayoutParams(new FrameLayout.LayoutParams(w,h,Gravity.CENTER));
        overlay.setLayoutParams(new FrameLayout.LayoutParams(w,h,Gravity.CENTER));
    }
    private void findRecording(int retry){
        choose.setEnabled(false);
        String trip=getIntent().getStringExtra("trip");
        if(retry<12&&trip!=null&&trip.equals(app.cameraTrip)&&app.request==null){
            source.setText("正在等待本趟录像保存…");
            main.postDelayed(()->findRecording(retry+1),250);
            return;
        }
        long target=getIntent().getLongExtra("at",track.start());
        io.execute(()->{
            ClipSync found=ClipCatalog.find(app,track,trip,target);
            int index=found.best();
            main.post(()->{
                if(isDestroyed()||isFinishing())return;
                choose.setEnabled(true);
                if(index<0){
                    source.setText(found.clips.isEmpty()?"未找到与有效轨迹重叠的本机录像。可选择其他 MP4。":
                        "同一时间有多段录像，无法确定。请点「选择录像」核对。");
                    return;
                }
                matched=found;
                openMatch(index);
            });
        });
    }
    private void switchMatch(int index){
        if(!choose.isEnabled()||working||matched==null||index<0||index>=matched.clips.size())return;
        pause();
        if(cropped()||base!=origin||!aligned){
            new android.app.AlertDialog.Builder(this).setTitle("切换录像？")
                .setMessage("本段的选段和时间微调将重置，原片会保留。")
                .setNegativeButton("取消",null).setPositiveButton("切换",(dialog,btn)->openMatch(index)).show();
        }else openMatch(index);
    }
    private void openMatch(int index){
        ClipSync.Match match=matched.clips.get(index);
        try{
            Uri uri=ShareProvider.uriFor(this,match.file);
            selected=index;
            loadVideo(uri,match.start,match,app.cameraLink.marks(match.file));
        }catch(RuntimeException e){note("此段录像已不可用，可选择其他录像");}
    }
    private void showSegments(){
        boolean show=matched!=null&&matched.clips.size()>1&&selected>=0;
        navigation.setVisibility(show?View.VISIBLE:View.GONE);
        if(show){
            prior.setEnabled(selected>0);
            following.setEnabled(selected+1<matched.clips.size());
            ordinal.setText(String.format(Locale.ROOT,"%d / %d",selected+1,matched.clips.size()));
        }
    }
    private void choose(){
        pause();
        java.io.File[] files=CameraRecorder.files(this);
        if(files.length==0){pickFile();return;}
        String trip=getIntent().getStringExtra("trip");
        java.util.Arrays.sort(files,java.util.Comparator.comparing(f->!app.cameraLink.belongs(f,trip)));
        String[] items=new String[files.length+1];
        items[0]="从系统文件选择其他录像";
        for(int i=0;i<files.length;i++){
            long started=CameraRecorder.timestamp(files[i]);
            items[i+1]=CameraActivity.label(files[i])+app.cameraLink.markLabel(files[i])+
                (app.cameraLink.belongs(files[i],trip)?" · 本趟联动录像":
                (started>=track.start()&&started<=track.end()?" · 时段重叠":""));
        }
        new android.app.AlertDialog.Builder(this).setTitle("选择录像 · 本趟联动优先")
            .setItems(items,(dialog,which)->{
                if(which==0){pickFile();return;}
                try{
                    java.io.File file=files[which-1];
                    selected=-1;
                    loadVideo(ShareProvider.uriFor(this,file),CameraRecorder.timestamp(file),null,app.cameraLink.marks(file));
                }catch(RuntimeException e){note("本机录像已不可用，请重新选择");}
            }).setNegativeButton("取消",null).show();
    }
    private void pickFile(){
        try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("video/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),PICK);}
        catch(RuntimeException ex){note("系统未提供录像选择器");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==SAVE_COPY){saveCopy(result==RESULT_OK&&data!=null?data.getData():null);return;}
        if(request!=PICK||result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();
        if(!"content".equals(uri.getScheme())){note("请选择系统文件中的可读录像");return;}
        selected=-1;loadVideo(uri,null,null,0);
    }
    private void loadVideo(Uri uri,Long started,ClipSync.Match match,int marks){
        hud.baked=marks;
        stampNote.setText(getString(R.string.cam_baked,OriginalMarks.label(marks)));
        stampNote.setVisibility(marks!=0?View.VISIBLE:View.GONE);
        navigation.setVisibility(View.GONE);
        play.setText("播放");
        video.stopPlayback();player=null;clip=null;aligned=false;clearIncome();overlay.invalidate();duration=position=from=to=0;hideFrom=hideTo=-1;sharePlan=null;sharedTrack=null;rangeText.setText("读取中…");
        seek.setEnabled(false);seek.setProgress(0);choose.setEnabled(false);
        source.setText("正在读取录像…");clock.setText("");status.setText("需校准");entry.setText("");
        io.execute(()->inspect(uri,started,match));
    }
    private void inspect(Uri uri,Long started,ClipSync.Match match){
        MediaMetadataRetriever reader=new MediaMetadataRetriever();
        try{
            reader.setDataSource(this,uri);
            int w=Integer.parseInt(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
            int h=Integer.parseInt(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            if(w<=0||h<=0)throw new IllegalArgumentException();
            String rotation=reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
            boolean swap="90".equals(rotation)||"270".equals(rotation);
            Long date=started!=null?started:DashTrack.metadata(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE));
            main.post(()->{
                if(isDestroyed()||isFinishing())return;
                width=swap?h:w;height=swap?w:h;
                clip=uri;origin=base=date==null?track.start():date;
                entry.setText(DashTrack.local(base));
                String info=started!=null?"本机分段起始时间，请核对偏移":date==null?"无录像时间，暂用 GPS 首点，请核对":"已读文件时间，请核对";
                if(match!=null){
                    position=(int)(match.at-match.start);
                    aligned=true;
                    info=(match.linked?"本趟联动":"时段匹配")+(match.gps?" · 已按 GPS 校准":" · 按录像时钟估算，请核对");
                    if(match.at!=matched.target)info+=" · 已跳到最近有效时间";
                }
                source.setText(getString(R.string.dash_resolution,width,height,info));
                app.events.add("export",date==null?"CLIP_NO_TIME":"CLIP_OPEN",clipId,0);
                fit();video.setVideoURI(uri);
            });
        }catch(Exception ex){main.post(this::fail);}
        finally{try{reader.release();}catch(Exception ignored){}}
    }
    private void fail(){
        if(isDestroyed())return;
        choose.setEnabled(true);player=null;clip=null;aligned=false;clearIncome();overlay.invalidate();
        seek.setEnabled(false);clock.setText("");status.setText("需校准");
        showSegments();source.setText(R.string.dash_input_failed);
        app.events.add("export","CLIP_INPUT_FAIL",clipId,0);
        failure("无法读取录像","CLIP_INPUT_FAIL");
    }
    private void pause(){
        if(player!=null&&video.isPlaying()){
            video.pause();position=Math.max(0,Math.min(duration-1,video.getCurrentPosition()));refresh();
        }
        play.setText("播放");
    }
    private void toggle(){
        if(player==null){note("请先选择录像并等待读取完成");return;}
        if(video.isPlaying()){pause();return;}
        if(position>=duration)seekTo(0);
        video.start();play.setText("暂停");
    }
    private void seekTo(int target){
        if(player==null)return;
        pause();position=Math.max(0,Math.min(duration-1,target));
        player.seekTo(position,MediaPlayer.SEEK_CLOSEST);refresh();
    }
    private void change(long value){
        if(player==null){note("请先选择录像");return;}
        pause();aligned=false;clearIncome();base=value;entry.setText(DashTrack.local(base));describeRange();refresh();
    }
    private void confirmAlignment(){
        pause();
        if(player==null||!track.overlaps(base,duration)){note("录像和 GPS 时间无交集，请调整首帧时间");return;}
        if(!entry.getText().toString().equals(DashTrack.local(base))){note("请先应用输入时间");return;}
        if(track.index(base+position)<0){
            app.events.add("export","CLIP_NO_GPS",clipId,0);
            note("当前画面没有定位，请拖到有定位处核对");return;
        }
        aligned=true;app.events.add("export","CLIP_OFFSET",clipId,base-origin);refresh();
    }
    private static String elapsed(int ms){
        return String.format(Locale.ROOT,"%02d:%02d.%03d",ms/60000,ms/1000%60,ms%1000);
    }
    private void refresh(){
        overlay.invalidate();
        if(!dragging)seek.setProgress(position);
        long time=base+position;
        clock.setText(getString(R.string.dash_position,elapsed(position),elapsed(duration),DashTrack.local(time)));
        int i=track.index(time);
        String gps="无定位数据";
        if(i>=0){
            DashTrack.Point p=track.points.get(i);
            gps=Double.isFinite(p.v)&&p.v>=0?Math.round(p.v*3.6)+" km/h":"车速缺测";
        }
        if(!entry.getText().toString().equals(DashTrack.local(base)))status.setText(R.string.dash_pending);
        else status.setText(getString(R.string.dash_alignment,aligned?"已对齐":"需校准",gps,
            String.format(Locale.ROOT,"%+.3f",(base-origin)/1000.0)));
    }
    @Override protected void onResume(){super.onResume();visible=true;nextStatus=0;if(track!=null&&!isFinishing()&&recordingBanner!=null)tick.run();}
    @Override protected void onPause(){
        visible=false;if(working)cancel=true;main.removeCallbacks(tick);
        if(video!=null&&play!=null)pause();super.onPause();
    }
    @Override protected void onDestroy(){
        if(video!=null)video.stopPlayback();
        if(pending!=null)pending.delete();
        io.execute(this::closeMap);io.shutdown();main.removeCallbacksAndMessages(null);super.onDestroy();
    }
}
