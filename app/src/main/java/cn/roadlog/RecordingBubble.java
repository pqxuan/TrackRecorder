package cn.roadlog;

import android.os.*;
import android.content.*;
import android.graphics.PixelFormat;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

/** Status only. No screen capture or order data. */
final class RecordingBubble {
    private static RoadApp owner(Context context){return (RoadApp)context.getApplicationContext();}
    private final Context context;
    private final WindowManager wm;
    private final WindowManager.LayoutParams params;
    private final LinearLayout root,actions;
    private final Button handle;
    private final Handler main=new Handler(Looper.getMainLooper());
    static boolean enable(Context context){
        close(context);
        try{
            RecordingBubble active=owner(context).bubble=new RecordingBubble(context.getApplicationContext());
            active.wm.addView(active.root,active.params);active.refresh();return true;
        }catch(RuntimeException e){close(context);return false;}
    }
    static void close(Context context){
        RecordingBubble active=owner(context).bubble;
        if(active==null)return;
        active.main.removeCallbacksAndMessages(null);
        try{active.wm.removeViewImmediate(active.root);}catch(RuntimeException ignored){}
        owner(context).bubble=null;
    }
    private void refresh(){
        RoadApp app=owner(context);
        if(app.bubble!=this)return;
        if(!Settings.canDrawOverlays(context)){close(context);return;}
        FixStatus fix=app.request;
        String gps=app.starting?"启动中":fix==null?"未记录":fix.valid(SystemClock.elapsedRealtime())?"记录中":fix.last<0?"定位中":"信号弱";
        if(fix==null&&!app.starting){
            try{gps=app.db.idleStatus();}catch(RuntimeException e){gps="状态未知";}
        }
        String video=app.cameraSince>0?"录像中":app.cameraRunning?"相机启动":"未录像";
        String caption="GPS "+gps+" · "+video;
        if(!caption.contentEquals(handle.getText()))handle.setText(caption);
        main.postDelayed(this::refresh,1500);
    }
    private RecordingBubble(Context app){
        context=app;
        wm=app.getSystemService(WindowManager.class);
        params=new WindowManager.LayoutParams(-2,-2,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_SECURE,PixelFormat.TRANSLUCENT);
        params.gravity=Gravity.TOP|Gravity.START;
        params.y=300;
        root=new LinearLayout(app);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(0xff006b60);
        handle=new Button(app);handle.setTextColor(0xffffffff);handle.setBackgroundColor(0xff006b60);
        handle.setMinWidth(0);handle.setMinimumWidth(0);handle.setTextSize(13);
        root.addView(handle);
        actions=new LinearLayout(app);actions.setOrientation(LinearLayout.VERTICAL);root.addView(actions);
        actions.setVisibility(View.GONE);
        handle.setOnClickListener(v->actions.setVisibility(actions.getVisibility()==View.GONE?View.VISIBLE:View.GONE));
        handle.setOnLongClickListener(v->{close(context);return true;});
        handle.setOnTouchListener(new View.OnTouchListener(){
            float x,y;int left,top;boolean dragged;
            @Override public boolean onTouch(View v,MotionEvent event){
                int action=event.getActionMasked();
                if(action==MotionEvent.ACTION_DOWN){
                    left=params.x;top=params.y;x=event.getRawX();y=event.getRawY();dragged=false;
                }else if(action==MotionEvent.ACTION_MOVE){
                    float dx=event.getRawX()-x,dy=event.getRawY()-y;
                    if(Math.hypot(dx,dy)>ViewConfiguration.get(app).getScaledTouchSlop())dragged=true;
                    if(dragged){
                        android.util.DisplayMetrics dm=app.getResources().getDisplayMetrics();
                        params.x=Math.max(0,Math.min(dm.widthPixels-root.getWidth(),left+(int)dx));
                        params.y=Math.max(0,Math.min(dm.heightPixels-root.getHeight(),top+(int)dy));
                        try{wm.updateViewLayout(root,params);}catch(RuntimeException e){close(context);}
                    }
                }else if(action==MotionEvent.ACTION_UP&&!dragged){
                    if(event.getEventTime()-event.getDownTime()>=ViewConfiguration.getLongPressTimeout())v.performLongClick();
                    else v.performClick();
                }
                return true;
            }
        });
        add("关闭浮窗",()->close(context));
    }
    private void add(String text,Runnable run){
        Button b=new Button(context);b.setText(text);b.setOnClickListener(v->run.run());actions.addView(b);
    }
}
