package cn.roadlog;

import java.util.function.IntSupplier;

/** Shared camera geometry. Both the MP4 and the viewfinder use a landscape frame. */
final class CameraFrame {
    private final int sensor;
    private final IntSupplier mountRotation;
    private final boolean front;
    CameraFrame(int sensor,IntSupplier mountRotation){
        this(sensor,mountRotation,false);
    }
    CameraFrame(int sensor,IntSupplier mountRotation,boolean front){
        this.sensor=sensor;this.mountRotation=mountRotation;this.front=front;
    }
    int upright(){return (sensor+(front?1:-1)*mountRotation.getAsInt()+360)%360;}
    static int mount(int clockwise,int fallback){
        if(clockwise<0)return fallback;
        int nearest=((clockwise+45)/90)*90;
        return Math.abs(clockwise-nearest)>30?fallback:(360-nearest)%360;
    }
    // SurfaceTexture may already include the sensor turn. Its first column is the
    // sampled direction of +X, after the Android-to-GL vertical flip and any crop.
    static int applied(float[] matrix){
        if(Math.abs(matrix[0])>=Math.abs(matrix[1]))return matrix[0]<0?180:0;
        return matrix[1]<0?90:270;
    }
    static int remaining(int upright,int applied){
        return (upright-applied+360)%360;
    }
    static float[] landscapeQuad(int upright,int applied,float aspect){
        return quad(remaining(upright,applied),applied%180==0?aspect:1f/aspect,aspect);
    }
    // Scale to the recorded crop first. A different screen ratio can crop the clip further,
    // but must never reveal portions of the sensor that did not make it into the recording.
    static float previewScale(int upright,int width,int height,int viewWidth,int viewHeight){
        float crop=upright%180==0?1f:(float)width/height;
        return crop*Math.max((float)viewWidth/width,(float)viewHeight/height);
    }
    // Triangle strip in bottom-left GL coordinates. Scale both axes equally, cropping excess at the edges.
    static float[] quad(int turn,float inputAspect,float outputAspect){
        float aspect=turn%180==0?inputAspect:1f/inputAspect;
        float scaleX=Math.min(1,outputAspect/aspect),scaleY=Math.min(1,aspect/outputAspect);
        float[] result=new float[16];
        for(int i=0;i<4;i++){
            float x=(i&1)*2-1,y=(i>>1)*2-1;
            result[i*4]=x;result[i*4+1]=y;
            float u=x*scaleX,v=y*scaleY;
            for(int rotation=0;rotation<turn;rotation+=90){
                float tmp=u;u=-v;v=tmp;
            }
            result[i*4+2]=(u+1)/2;result[i*4+3]=(v+1)/2;
        }
        return result;
    }
}
