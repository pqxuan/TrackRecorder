package cn.roadlog;

import android.graphics.SurfaceTexture;
import android.opengl.*;
import android.os.Handler;
import android.util.Size;
import android.view.Surface;
import java.nio.*;

import static android.opengl.EGL14.*;
import static android.opengl.GLES20.*;
import static android.opengl.GLES11Ext.GL_TEXTURE_EXTERNAL_OES;

/** Renders the same wide output through mount changes and paces intermediate frame rates. Owned by the camera handler. */
final class CameraCrop {
    private EGLDisplay display=EGL_NO_DISPLAY;
    private EGLContext context=EGL_NO_CONTEXT;
    private EGLSurface output=EGL_NO_SURFACE;
    private SurfaceTexture source;
    private EGLConfig config;
    private EGLSurface mirror=EGL_NO_SURFACE;
    private int previewWidth,previewHeight;
    private long previewAt;
    private final RecordRate.Meter meter=new RecordRate.Meter();
    private final float[] matrix=new float[16];
    private int transform,previousTurn=-1,previousApplied=-1;
    private FloatBuffer vertices;
    private boolean closed;
    private long last;
    private RecordingStamp stamp;
    private static void require(boolean ok){
        if(!ok)throw new IllegalStateException("Camera transform unavailable");
    }
    static void attach(int program,int type,String code){
        int shader=glCreateShader(type);
        glShaderSource(shader,code);glCompileShader(shader);
        glAttachShader(program,shader);glDeleteShader(shader);
    }
    Surface setup(Surface encoder,Size size,CameraFrame framing,int target,Handler handler,RoadApp app,DashHud hud,boolean realtime,Runnable failed){
        RecordRate pace=target>0?new RecordRate(target):null;
        int w=size.getWidth(),h=size.getHeight();
        display=eglGetDisplay(EGL_DEFAULT_DISPLAY);
        int[] version=new int[2];
        require(display!=EGL_NO_DISPLAY&&eglInitialize(display,version,0,version,1));
        int[] attrs={EGL_RENDERABLE_TYPE,EGL_OPENGL_ES2_BIT,EGL_SURFACE_TYPE,EGL_WINDOW_BIT,
            EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,0x3142,1,EGL_NONE}; // EGL_RECORDABLE_ANDROID
        EGLConfig[] configs=new EGLConfig[1];
        int[] count=new int[1];
        require(eglChooseConfig(display,attrs,0,configs,0,1,count,0)&&count[0]>0);
        config=configs[0];
        context=eglCreateContext(display,config,EGL_NO_CONTEXT,new int[]{EGL_CONTEXT_CLIENT_VERSION,2,EGL_NONE},0);
        require(context!=EGL_NO_CONTEXT);
        output=eglCreateWindowSurface(display,configs[0],encoder,new int[]{EGL_NONE},0);
        require(output!=EGL_NO_SURFACE&&eglMakeCurrent(display,output,output,context));
        int program=glCreateProgram();
        attach(program,GL_VERTEX_SHADER,"attribute vec4 p;uniform mat4 transform;varying vec2 uv;"+
            "void main(){gl_Position=vec4(p.xy,0.,1.);uv=(transform*vec4(p.zw,0.,1.)).xy;}");
        attach(program,GL_FRAGMENT_SHADER,"#extension GL_OES_EGL_image_external : require\n"+
            "precision mediump float;uniform samplerExternalOES camera;varying vec2 uv;"+
            "void main(){gl_FragColor=texture2D(camera,uv);}");
        glLinkProgram(program);
        glGetProgramiv(program,GL_LINK_STATUS,count,0);require(count[0]!=0);
        glUseProgram(program);
        transform=glGetUniformLocation(program,"transform");
        int p=glGetAttribLocation(program,"p");
        vertices=ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder()).asFloatBuffer();
        glEnableVertexAttribArray(p);glVertexAttribPointer(p,4,GL_FLOAT,false,0,vertices);
        glViewport(0,0,w,h);
        int[] texture=new int[1];glGenTextures(1,texture,0);
        glBindTexture(GL_TEXTURE_EXTERNAL_OES,texture[0]);
        glTexParameteri(GL_TEXTURE_EXTERNAL_OES,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_EXTERNAL_OES,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_EXTERNAL_OES,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_EXTERNAL_OES,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
        require(glGetError()==GL_NO_ERROR);
        stamp=new RecordingStamp(app,hud,p,w,h,realtime);
        source=new SurfaceTexture(texture[0]);source.setDefaultBufferSize(w,h);
        source.setOnFrameAvailableListener(frame->{
            if(closed)return;
            try{
                frame.updateTexImage();
                long time=frame.getTimestamp();
                if(time<=last||pace!=null&&!pace.keep(time))return;
                frame.getTransformMatrix(matrix);
                int upright=framing.upright(),applied=CameraFrame.applied(matrix);
                if(upright!=previousTurn||applied!=previousApplied){
                    vertices.position(0);
                    vertices.put(CameraFrame.landscapeQuad(upright,applied,(float)w/h)).position(0);
                    previousTurn=upright;previousApplied=applied;
                }
                glUniformMatrix4fv(transform,1,false,matrix,0);
                glDrawArrays(GL_TRIANGLE_STRIP,0,4);
                stamp.overlay(time,w,h,program,p,vertices);
                require(glGetError()==GL_NO_ERROR&&EGLExt.eglPresentationTimeANDROID(display,output,time)
                        &&eglSwapBuffers(display,output));
                int rate=meter.sample(time);
                if(rate>0)app.cameraRate=rate;
                last=time;
                if(mirror!=EGL_NO_SURFACE&&time>=previewAt){
                    previewAt=time+33_000_000L;
                    mirrorFrame(w,h);
                }
            }catch(RuntimeException e){failed.run();}
        },handler);
        return new Surface(source);
    }
    // High speed uses one camera output. Reuse the already oriented video quad for
    // the visible TextureView. LivePreview supplies the HUD, so do not draw it twice.
    boolean preview(CameraFeed feed){
        if(closed)return false;
        releaseMirror();
        if(feed==null)return true;
        try{
            previewWidth=feed.width;previewHeight=feed.height;
            mirror=eglCreateWindowSurface(display,config,feed.surface,new int[]{EGL_NONE},0);
            return mirror!=EGL_NO_SURFACE;
        }catch(RuntimeException unsupported){return false;}
    }
    private void releaseMirror(){
        if(mirror==EGL_NO_SURFACE)return;
        eglDestroySurface(display,mirror);mirror=EGL_NO_SURFACE;
    }
    private void mirrorFrame(int w,int h){
        if(!eglMakeCurrent(display,mirror,mirror,context)){releaseMirror();return;}
        glViewport(0,0,previewWidth,previewHeight);
        glDrawArrays(GL_TRIANGLE_STRIP,0,4);
        boolean shown=glGetError()==GL_NO_ERROR&&eglSwapBuffers(display,mirror);
        require(eglMakeCurrent(display,output,output,context));
        glViewport(0,0,w,h);
        if(!shown)releaseMirror();
    }
    void close(){
        closed=true;
        releaseMirror();
        if(source!=null)source.release();
        if(stamp!=null){stamp.close();stamp=null;}
        if(display==EGL_NO_DISPLAY)return;
        eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
        if(output!=EGL_NO_SURFACE)eglDestroySurface(display,output);
        if(context!=EGL_NO_CONTEXT)eglDestroyContext(display,context);
        eglTerminate(display);eglReleaseThread();
    }
}
