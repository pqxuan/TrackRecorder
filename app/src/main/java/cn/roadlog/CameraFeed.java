package cn.roadlog;

import android.graphics.SurfaceTexture;
import android.os.Handler;
import android.os.Looper;
import android.util.Size;
import android.view.Surface;
import java.util.function.Consumer;

/** Service owns the producer for the entire clip. Only the foreground home screen consumes frames. */
final class CameraFeed {
    final SurfaceTexture texture;
    final Surface surface;
    final int width,height;
    final CameraFrame frame;
    final float aspect;
    private final Consumer<Boolean> enable;
    private boolean showing;
    private Runnable detach;
    private volatile boolean stopped;
    CameraFeed(Size size,CameraFrame framing,Consumer<Boolean> enable){
        width=size.getWidth();height=size.getHeight();
        frame=framing;aspect=(float)width/height;
        this.enable=enable;
        texture=new SurfaceTexture(false);
        texture.setDefaultBufferSize(width,height);
        surface=new Surface(texture);
    }
    // The following attachment and visibility transitions run on the main thread.
    boolean bind(Runnable remove){
        if(stopped||detach!=null)return false;
        detach=remove;return true;
    }
    void visible(boolean on){
        if(stopped||showing==on)return;
        showing=on;enable.accept(on);
    }
    void unbind(){
        visible(false);detach=null;
    }
    void close(){
        if(stopped)return;
        stopped=true;
        new Handler(Looper.getMainLooper()).post(()->{
            if(detach!=null)detach.run();
            surface.release();texture.release();
        });
    }
}
