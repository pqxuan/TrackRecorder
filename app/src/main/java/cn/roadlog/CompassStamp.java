package cn.roadlog;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.opengl.GLUtils;
import java.nio.*;
import static android.opengl.GLES20.*;

/** Optional second draw over the upright encoder surface. No readback of camera pixels.
 * The camera thread owns the texture; the viewfinder continues to use its own camera stream. */
final class CompassStamp {
    private final DashHud hud;
    private final RoadApp app;
    private final Bitmap pixels=Bitmap.createBitmap(280,336,Bitmap.Config.ARGB_8888);
    private final Canvas canvas=new Canvas(pixels);
    private final FloatBuffer quad=ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder()).asFloatBuffer();
    private final int width,height,inset,program,texture;
    private long next;
    private int last=Integer.MIN_VALUE;
    CompassStamp(RoadApp app,DashHud hud,int position,int h){
        this.app=app;this.hud=hud;
        float factor=h/720f*hud.size/100f;
        width=Math.round(140*factor);height=Math.round(168*factor);inset=Math.round(30*factor);
        canvas.scale(2,2);
        quad.put(new float[]{-1,-1,0,1, 1,-1,1,1, -1,1,0,0, 1,1,1,0}).position(0);
        program=glCreateProgram();
        CameraCrop.attach(program,GL_VERTEX_SHADER,"attribute vec4 p; varying vec2 uv;"+
            "void main(){gl_Position=vec4(p.xy,0.,1.);uv=p.zw;}");
        CameraCrop.attach(program,GL_FRAGMENT_SHADER,"precision mediump float;uniform sampler2D dial; varying vec2 uv;"+
            "void main(){gl_FragColor=texture2D(dial,uv);}");
        glBindAttribLocation(program,position,"p");
        glLinkProgram(program);
        int[] result=new int[1];glGetProgramiv(program,GL_LINK_STATUS,result,0);
        if(result[0]==0)throw new IllegalStateException("Compass shader unavailable");
        glGenTextures(1,result,0);texture=result[0];
        glBindTexture(GL_TEXTURE_2D,texture);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
        GLUtils.texImage2D(GL_TEXTURE_2D,0,pixels,0);
        if(glGetError()!=GL_NO_ERROR)throw new IllegalStateException("Compass texture unavailable");
    }
    void overlay(long timestamp,int w,int h,int camera,int position,FloatBuffer vertices){
        glBindTexture(GL_TEXTURE_2D,texture);
        if(timestamp>=next){
            next=timestamp+50000000L;
            CourseMonitor.Reading value=app.direction();
            int state=value==null?-3:value.stopped?-2:!Double.isFinite(value.degrees)?-1:(int)Math.round(value.degrees*2);
            if(last!=state){
                last=state;pixels.eraseColor(0);
                hud.drawStamp(canvas,value);
                GLUtils.texSubImage2D(GL_TEXTURE_2D,0,0,0,pixels);
            }
        }
        // Canvas stores premultiplied RGBA; preserve the camera outside the shape.
        glViewport(w-width-inset,h-height-inset,width,height);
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
