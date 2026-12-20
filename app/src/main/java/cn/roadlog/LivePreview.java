package cn.roadlog;

import android.content.pm.ActivityInfo;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;

/** Native home-page viewfinder. No image pixels cross the WebView bridge. */
final class LivePreview extends FrameLayout {
    private final MainActivity activity;
    private final RoadApp app;
    private final View web,overlay;
    private DashHud hud=new DashHud();
    private final DashTrack empty=new DashTrack();
    private final Matrix transform=new Matrix();
    private CameraFeed feed;
    private TextureView image;
    private DashTrack line=empty;
    private final PreviewScreen screen=new PreviewScreen();
    private final GradientDrawable rounded=new GradientDrawable();
    private final LinearLayout commands;
    private final Button flip;
    private boolean expanded,forced;
    private int previousBehavior,previousCutout;
    private final Rect safe=new Rect();
    private final float[] textureTransform=new float[16];
    private boolean inverted;
    private int applied,previousUpright=-1,previousApplied=-1,previousWidth,previousHeight;
    private boolean previousInverted;
    private long lastFrame;

    LivePreview(MainActivity activity,View web){
        super(activity);
        this.activity=activity;this.web=web;app=(RoadApp)activity.getApplication();
        setVisibility(GONE);
        GradientDrawable background=rounded;
        background.setColor(0xff0a1216);
        background.setCornerRadius(24*getResources().getDisplayMetrics().density);
        setBackground(background);setClipToOutline(true);
        hud.clock=true;hud.altitude=true;hud.grade=true;
        overlay=new View(activity){
            @Override protected void onDraw(Canvas c){
                if(feed==null||!activity.visible)return;
                FixStatus gps=app.request;
                boolean fresh=gps!=null&&gps.valid(SystemClock.elapsedRealtime())&&!line.points.isEmpty();
                CourseMonitor.Reading direction=fresh&&(hud.compass||hud.route)?app.direction():null;
                hud.live(c,getWidth(),getHeight(),fresh?line:empty,System.currentTimeMillis(),direction);
            }
        };
        addView(overlay);
        commands=new LinearLayout(activity);
        LayoutParams toolbar=new LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        toolbar.topMargin=dp(12);addView(commands,toolbar);commands.setVisibility(GONE);
        command("退出全屏",this::exit);
        flip=command("旋转 180°",()->{
            app.cameraLink.invert(!app.cameraLink.invert());activity.event("PREVIEW_SIZE");
        });
        setContentDescription("实时录像，轻触显示或收起控制栏");
        setOnClickListener(v->controls(commands.getVisibility()!=VISIBLE));
        setClickable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    }
    private Button command(String label,Runnable run){
        Button b=new Button(activity);b.setText(label);b.setTextColor(Color.WHITE);
        b.setTextSize(15);b.setMinHeight(dp(48));b.setPadding(dp(16),0,dp(16),0);
        GradientDrawable bg=new GradientDrawable();bg.setColor(0xdc123631);bg.setCornerRadius(dp(24));b.setBackground(bg);
        b.setOnClickListener(v->{run.run();if(expanded)controls(true);});
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-2,-2);
        params.setMargins(dp(4),0,dp(4),0);commands.addView(b,params);
        return b;
    }
    private int dp(int units){return Math.round(units*getResources().getDisplayMetrics().density);}
    private final Runnable fade=()->controls(false);
    private void controls(boolean show){
        removeCallbacks(fade);
        commands.setVisibility(show?VISIBLE:GONE);
        if(show)postDelayed(fade,3800);
    }
    void safeInsets(int left,int top,int right,int bottom){
        safe.set(left,top,right,bottom);
        if(expanded)placeControls();
    }
    private void placeControls(){
        int left=expanded?safe.left:0,top=expanded?safe.top:0;
        int right=expanded?safe.right:0,bottom=expanded?safe.bottom:0;
        LayoutParams readouts=(LayoutParams)overlay.getLayoutParams();
        if(readouts.leftMargin!=left||readouts.topMargin!=top||readouts.rightMargin!=right||readouts.bottomMargin!=bottom){
            readouts.setMargins(left,top,right,bottom);overlay.setLayoutParams(readouts);
        }
        LayoutParams bar=(LayoutParams)commands.getLayoutParams();
        if(bar.topMargin!=dp(12)+top||bar.leftMargin!=left||bar.rightMargin!=right){
            bar.setMargins(left,dp(12)+top,right,0);commands.setLayoutParams(bar);
        }
    }
    private void immersive(boolean on){
        if(expanded==on)return;
        expanded=on;placeControls();
        setClickable(on);
        setImportantForAccessibility(on?IMPORTANT_FOR_ACCESSIBILITY_YES:IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        web.setImportantForAccessibility(on?IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS:IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        setClipToOutline(!on);
        if(on)setBackgroundColor(Color.BLACK);
        else setBackground(rounded);
        controls(on);
        Window window=activity.getWindow();
        if(android.os.Build.VERSION.SDK_INT>=30){
            WindowInsetsController bars=window.getInsetsController();
            if(bars==null)return;
            if(on){
                previousBehavior=bars.getSystemBarsBehavior();
                bars.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                bars.hide(WindowInsets.Type.systemBars());
            }else{
                bars.show(WindowInsets.Type.systemBars());
                bars.setSystemBarsBehavior(previousBehavior);
            }
        }else{
            if(android.os.Build.VERSION.SDK_INT>=28){
                WindowManager.LayoutParams attrs=window.getAttributes();
                if(on)previousCutout=attrs.layoutInDisplayCutoutMode;
                attrs.layoutInDisplayCutoutMode=on?
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES:previousCutout;
                window.setAttributes(attrs);
            }
            View decor=window.getDecorView();
            int flags=SYSTEM_UI_FLAG_FULLSCREEN|SYSTEM_UI_FLAG_HIDE_NAVIGATION|SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
            int old=decor.getSystemUiVisibility();
            decor.setSystemUiVisibility(on?old|flags:old&~flags);
        }
    }
    private final Runnable awaitingLandscape=()->{
        if(!screen.waiting())return;
        exit();
        Toast.makeText(getContext(),"当前窗口无法横屏，请横放手机或退出分屏",Toast.LENGTH_SHORT).show();
    };
    void expand(){
        if(feed==null||feed!=app.feed)return;
        screen.expand();
        if(screen.waiting()){
            orientation(true);
            removeCallbacks(awaitingLandscape);
            postDelayed(awaitingLandscape,2500);
        }
        activity.event("PREVIEW_SIZE");
    }
    boolean exit(){
        if(!expanded&&!screen.waiting())return false;
        removeCallbacks(awaitingLandscape);
        screen.exit();immersive(false);
        orientation(app.cameraLink.landscape());
        activity.event("PREVIEW_SIZE");return true;
    }
    private final Runnable tick=new Runnable(){
        @Override public void run(){
            if(feed==null||getVisibility()!=VISIBLE)return;
            if(feed!=app.feed||!activity.visible){hide(true);return;}
            if(SystemClock.elapsedRealtime()-lastFrame>4000){
                unavailable();return;
            }
            overlay.invalidate();postDelayed(this,(hud.compass||hud.route)&&!line.points.isEmpty()?125:500);
        }
    };
    private void unavailable(){
        // Keep the MP4 stream and original user preference intact for the next clip.
        if(feed==app.feed)app.feed=null;
        hide(true);
        activity.event("PREVIEW_UNAVAILABLE");
    }
    private void orientation(boolean landscape){
        if(landscape==forced)return;
        try{
            activity.setRequestedOrientation(landscape?ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE:
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
            forced=landscape;
        }catch(IllegalStateException ignored){}
    }
    private boolean attach(CameraFeed current){
        if(current==feed)return true;
        release();
        if(!current.bind(this::release))return false;
        feed=current;
        applied=0;previousUpright=-1;
        image=new TextureView(activity);
        image.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->positionImage());
        image.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){
            public void onSurfaceTextureAvailable(SurfaceTexture texture,int w,int h){}
            public void onSurfaceTextureSizeChanged(SurfaceTexture texture,int w,int h){}
            public void onSurfaceTextureUpdated(SurfaceTexture texture){
                if(feed!=current)return;
                lastFrame=SystemClock.elapsedRealtime();
                texture.getTransformMatrix(textureTransform);
                applied=CameraFrame.applied(textureTransform);
                positionImage();
            }
            // The camera session owns this SurfaceTexture across page changes.
            public boolean onSurfaceTextureDestroyed(SurfaceTexture texture){return false;}
        });
        try{
            image.setSurfaceTexture(current.texture);
            addView(image,0,new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.MATCH_PARENT));
            return true;
        }catch(RuntimeException failure){unavailable();return false;}
    }
    void hide(boolean resetOrientation){
        removeCallbacks(tick);
        immersive(false);
        if(resetOrientation){removeCallbacks(awaitingLandscape);screen.reset();}
        if(feed!=null)feed.visible(false);
        line=empty;setVisibility(GONE);
        if(resetOrientation)orientation(false);
    }
    void release(){
        hide(true);
        if(feed!=null){feed.unbind();feed=null;}
        if(image!=null){removeView(image);image=null;}
    }
    // Fractions of the WebView, independent of CSS pixels, density, insets and cutouts.
    void show(float[] rect,DashTrack track,boolean landscape){
        CameraFeed current=app.feed;
        if(!activity.visible||activity.isDestroyed()||current==null||!app.cameraLink.preview()){
            hide(true);return;
        }
        if(!attach(current))return;
        int w=web.getWidth(),h=web.getHeight();
        if(w<=0||h<=0)return;
        View root=(View)getParent();
        boolean horizontal=root.getWidth()>root.getHeight();
        boolean full=screen.update(horizontal);
        if(full)removeCallbacks(awaitingLandscape);
        orientation(landscape||screen.temporary());
        immersive(full);
        flip.setVisibility(horizontal?VISIBLE:GONE);
        int left=0,top=0,width=LayoutParams.MATCH_PARENT,height=LayoutParams.MATCH_PARENT;
        if(full){
            // The camera occupies the entire window, including the area alongside the cutout.
            setClipBounds(null);
        }else{
            int x=Math.round(rect[0]*w),y=Math.round(rect[1]*h);
            left=web.getLeft()+x;top=web.getTop()+y;
            width=Math.round(rect[2]*w);height=Math.round(rect[3]*h);
            int start=Math.max(0,Math.round(rect[4]*h)-y),end=Math.min(height,Math.round(rect[5]*h)-y);
            if(width<=0||height<=0||end<=start){hide(false);return;}
            setClipBounds(new Rect(0,start,width,end));
        }
        LayoutParams box=(LayoutParams)getLayoutParams();
        if(box.width!=width||box.height!=height||box.leftMargin!=left||box.topMargin!=top){
            box.width=width;box.height=height;box.leftMargin=left;box.topMargin=top;
            box.gravity=Gravity.TOP|Gravity.LEFT;setLayoutParams(box);
        }
        inverted=horizontal&&app.cameraLink.invert();
        positionImage();
        line=track;
        if(getVisibility()!=VISIBLE){
            hud=HudEditor.live(activity);
            DashHud fixed=app.activeStamp;
            if(fixed!=null){
                if(app.cameraLink.stampMode()==OriginalMarks.CUSTOM)hud=fixed.copy();
                else if(fixed.compass){
                    hud.compass=true;hud.combine=false;hud.compassStyle=fixed.dialDesign();
                    hud.accent=fixed.accent;hud.size=fixed.size;hud.opacity=fixed.opacity;
                }
            }
            lastFrame=SystemClock.elapsedRealtime();
            setVisibility(VISIBLE);feed.visible(true);post(tick);
        }
        overlay.invalidate();
    }
    private void positionImage(){
        if(feed==null||image==null)return;
        int w=image.getWidth(),h=image.getHeight(),upright=feed.frame.upright();
        if(w<=0||h<=0)return;
        if(upright==previousUpright&&applied==previousApplied&&inverted==previousInverted
                &&w==previousWidth&&h==previousHeight)return;
        previousUpright=upright;previousApplied=applied;previousInverted=inverted;
        previousWidth=w;previousHeight=h;
        // Undo the TextureView stretch in the axes of the actual producer transform.
        int sw=applied%180==0?feed.width:feed.height,sh=applied%180==0?feed.height:feed.width;
        float scale=CameraFrame.previewScale(upright,feed.width,feed.height,w,h);
        float x=w/2f,y=h/2f;
        transform.setScale(scale*sw/w,scale*sh/h,x,y);
        transform.postRotate(CameraFrame.remaining(upright,applied)+(inverted?180:0),x,y);
        image.setTransform(transform);
    }
}
