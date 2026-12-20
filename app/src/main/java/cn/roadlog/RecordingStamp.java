package cn.roadlog;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.opengl.GLUtils;
import java.nio.*;
import static android.opengl.GLES20.*;

/** Draw after landscape correction, before submitting the frame to the encoder.
 * Cache the premultiplied texture across frames. Never read the camera pixels back. */
final class RecordingStamp {
    private final DashHud hud;
    private final RoadApp app;
    private final Bitmap pixels;
    private final Canvas canvas;
    private final DashTrack empty=new DashTrack();
    private DashTrack lastLine;
    private final FloatBuffer quad=ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder()).asFloatBuffer();
    private final int width,height,program,texture;
    private final boolean realtime;
    private long next,second=-1;
    private int last=Integer.MIN_VALUE;
    RecordingStamp(RoadApp app,DashHud hud,int position,int w,int h,boolean realtime){
        this.app=app;this.hud=hud;this.realtime=realtime;
        boolean timeOnly=hud.fields()==OriginalMarks.TIME;
        width=timeOnly?Math.min(w,(int)Math.ceil(h*.66)):w;
        height=timeOnly?(int)Math.ceil(h*.18):h;
        float factor=Math.min(1f,1280f/w);
        pixels=Bitmap.createBitmap(Math.round(width*factor),Math.round(height*factor),Bitmap.Config.ARGB_8888);
        canvas=new Canvas(pixels);
        canvas.scale((float)pixels.getWidth()/width,(float)pixels.getHeight()/height);
        quad.put(new float[]{-1,-1,0,1, 1,-1,1,1, -1,1,0,0, 1,1,1,0}).position(0);
        program=glCreateProgram();
        CameraCrop.attach(program,GL_VERTEX_SHADER,"attribute vec4 p; varying vec2 uv;"+
            "void main(){gl_Position=vec4(p.xy,0.,1.);uv=p.zw;}");
        CameraCrop.attach(program,GL_FRAGMENT_SHADER,"precision mediump float;uniform sampler2D dial; varying vec2 uv;"+
            "void main(){gl_FragColor=texture2D(dial,uv);}");
        glBindAttribLocation(program,position,"p");
        glLinkProgram(program);
        int[] result=new int[1];glGetProgramiv(program,GL_LINK_STATUS,result,0);
        if(result[0]==0)throw new IllegalStateException("Recording shader unavailable");
        glGenTextures(1,result,0);texture=result[0];
        glBindTexture(GL_TEXTURE_2D,texture);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
        GLUtils.texImage2D(GL_TEXTURE_2D,0,pixels,0);
        if(glGetError()!=GL_NO_ERROR)throw new IllegalStateException("Recording texture unavailable");
    }
    void overlay(long timestamp,int w,int h,int camera,int position,FloatBuffer vertices){
        glBindTexture(GL_TEXTURE_2D,texture);
        long now=android.os.SystemClock.elapsedRealtime();
        long lag=now-timestamp/1_000_000L;
        long clock=System.currentTimeMillis()-(realtime&&lag>=0&&lag<5000?lag:0);
        if(clock/1000!=second||timestamp>=next){
            next=timestamp+100_000_000L;
            FixStatus gps=app.request;
            RecordingTrace trace=app.recordingTrace;
            DashTrack line=gps!=null&&gps.valid(now)&&trace!=null?trace.latest:null;
            if(line==null||hud.fields()==OriginalMarks.TIME)line=empty;
            CourseMonitor.Reading value=line!=empty&&(hud.compass||hud.route)?app.direction():null;
            int state=value==null?-3:value.stopped?-2:!Double.isFinite(value.degrees)?-1:(int)Math.round(value.degrees*2);
            if(last!=state||line!=lastLine||clock/1000!=second){
                last=state;lastLine=line;second=clock/1000;
                pixels.eraseColor(0);
                hud.live(canvas,w,h,line,clock,value);
                GLUtils.texSubImage2D(GL_TEXTURE_2D,0,0,0,pixels);
            }
        }
        glViewport(0,h-height,width,height);
        glUseProgram(program);
        glEnable(GL_BLEND);glBlendFunc(GL_ONE,GL_ONE_MINUS_SRC_ALPHA);
        glVertexAttribPointer(position,4,GL_FLOAT,false,0,quad);
        glDrawArrays(GL_TRIANGLE_STRIP,0,4);
        glDisable(GL_BLEND);
        glViewport(0,0,w,h);glUseProgram(camera);
        glVertexAttribPointer(position,4,GL_FLOAT,false,0,vertices);
    }
    void close(){
        pixels.recycle();
        glDeleteTextures(1,new int[]{texture},0);glDeleteProgram(program);
    }
}
