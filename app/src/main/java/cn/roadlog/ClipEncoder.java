package cn.roadlog;

import android.content.Context;
import android.graphics.*;
import android.media.*;
import android.net.Uri;
import android.os.SystemClock;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

/** Sequential decoding keeps the actual presentation timestamps available for each source frame. */
final class ClipEncoder {
    private final int w,h;
    private final int[] pixels;
    private final Plane[] planes={new Plane(),new Plane(),new Plane()};
    private final DashHud hud;
    private final DashTrack track;
    private final long base;
    private int done;
    private FusionLayer fusion=new FusionLayer();
    private File mapFile;
    private FusionSource movie;

    ClipEncoder fusion(FusionLayer layer,File file){
        fusion=layer;mapFile=layer.enabled?file:null;
        return this;
    }

    ClipEncoder(int width,int height,long base,DashTrack track,DashHud hud){
        int longest=Math.max(width,height);
        w=ClipPlan.dimension(width,longest);h=ClipPlan.dimension(height,longest);
        this.track=track;this.base=base;this.hud=hud;
        pixels=new int[w*h];
    }
    private static final class Plane {
        byte[] data=new byte[0];
        int row,stride;
        void read(Image.Plane plane){
            ByteBuffer buf=plane.getBuffer().duplicate();
            row=plane.getRowStride();stride=plane.getPixelStride();
            if(data.length<buf.remaining())data=new byte[buf.remaining()];
            buf.get(data,0,buf.remaining());
        }
        int get(int x,int y){return data[y*row+x*stride]&255;}
    }
    private static int clamp(int v){return Math.max(0,Math.min(255,v>>8));}
    private void convert(Image image,int rotation)throws IOException{
        if(image==null||image.getFormat()!=ImageFormat.YUV_420_888)throw new IOException("YUV");
        Image.Plane[] src=image.getPlanes();
        for(int i=0;i<3;i++)planes[i].read(src[i]);
        Rect r=image.getCropRect();
        boolean swap=rotation==90||rotation==270;
        int sw=swap?h:w,sh=swap?w:h;
        for(int y=0;y<h;y++){
            for(int x=0;x<w;x++){
                int px=r.left+ClipPlan.sourceX(x,y,w,h,rotation)*r.width()/sw;
                int py=r.top+ClipPlan.sourceY(x,y,w,h,rotation)*r.height()/sh;
                int l=298*(planes[0].get(px,py)-16)+128;
                int u=planes[1].get(px/2,py/2)-128,v=planes[2].get(px/2,py/2)-128;
                pixels[y*w+x]=0xff000000|(clamp(l+409*v)<<16)|(clamp(l-100*u-208*v)<<8)|clamp(l+516*u);
            }
        }
    }
    private void check(BooleanSupplier cancelled)throws IOException{
        if(cancelled.getAsBoolean()||Thread.currentThread().isInterrupted())throw new IOException("CANCEL");
    }
    void encode(Context context,Uri input,File output,ClipPlan plan,BooleanSupplier cancelled,IntConsumer progress)throws IOException{
        MovieWriter writer=new MovieWriter(output,plan.frames,w,h);
        Bitmap bitmap=null;
        try{
            if(mapFile!=null)movie=new FusionSource(mapFile);
            bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
            for(ClipPlan.Span span:plan.spans){
                check(cancelled);
                decode(context,input,writer,span,bitmap,cancelled,progress);
            }
            check(cancelled);
            writer.finish();
        }finally{
            if(movie!=null)movie.close();
            if(bitmap!=null)bitmap.recycle();
            writer.cancel();
        }
    }
    private void emit(MovieWriter writer,Bitmap bitmap,Canvas canvas,long timeUs,IntConsumer progress)throws IOException{
        bitmap.setPixels(pixels,0,w,0,0,w,h);
        long utc=base+timeUs/1000;
        Bitmap frame=movie==null?null:movie.frame(track,utc);
        fusion.draw(canvas,w,h,hud,track,utc,movie!=null,frame);
        writer.frame(bitmap);
        progress.accept(++done);
    }
    private void decode(Context context,Uri input,MovieWriter writer,ClipPlan.Span span,Bitmap bitmap,
                        BooleanSupplier cancelled,IntConsumer progress)throws IOException{
        MediaExtractor extractor=new MediaExtractor();
        MediaCodec decoder=null;
        try{
            extractor.setDataSource(context,input,null);
            MediaFormat format=null;
            for(int i=0;i<extractor.getTrackCount();i++){
                MediaFormat f=extractor.getTrackFormat(i);
                if(f.getString(MediaFormat.KEY_MIME).startsWith("video/")){
                    extractor.selectTrack(i);format=f;break;
                }
            }
            if(format==null)throw new IOException("NO_VIDEO");
            int rotation=format.containsKey(MediaFormat.KEY_ROTATION)?format.getInteger(MediaFormat.KEY_ROTATION):0;
            format.setInteger(MediaFormat.KEY_ROTATION,0);
            format.setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
            decoder=MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME));
            decoder.configure(format,null,null,0);decoder.start();
            extractor.seekTo(span.from*1000L,MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
            MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
            Canvas canvas=new Canvas(bitmap);
            boolean inputEnd=false;
            int next=0;
            long last=-1,deadline=SystemClock.elapsedRealtime()+15000;
            while(next<span.frames){
                check(cancelled);
                if(SystemClock.elapsedRealtime()>deadline)throw new IOException("DECODE_TIMEOUT");
                if(!inputEnd){
                    int slot=decoder.dequeueInputBuffer(5000);
                    if(slot>=0){
                        ByteBuffer buffer=decoder.getInputBuffer(slot);
                        if(buffer==null)throw new IOException("DECODE");
                        int n=extractor.readSampleData(buffer,0);
                        if(n<0){
                            decoder.queueInputBuffer(slot,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);inputEnd=true;
                        }else{
                            decoder.queueInputBuffer(slot,0,n,extractor.getSampleTime(),0);extractor.advance();
                        }
                    }
                }
                int out=decoder.dequeueOutputBuffer(info,5000);
                if(out<0)continue;
                long pts=info.presentationTimeUs;
                try{
                    if(info.size>0&&pts>=span.to*1000L)break;
                    if(info.size>0&&span.contains(pts)&&pts>=span.targetUs(next)){
                        if(pts-span.targetUs(next)>500000)throw new IOException("FRAME_GAP");
                        try(Image frame=decoder.getOutputImage(out)){convert(frame,rotation);}
                        last=pts;
                        while(next<span.frames&&span.targetUs(next)<=pts){
                            check(cancelled);
                            emit(writer,bitmap,canvas,span.targetUs(next++),progress);
                        }
                    }
                    if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)break;
                }finally{decoder.releaseOutputBuffer(out,false);}
                deadline=SystemClock.elapsedRealtime()+15000;
            }
            // Only reuse a final frame from this same span for the remaining fraction of a second.
            if(last<0||span.targetUs(span.frames-1)-last>500000)throw new IOException("SHORT_VIDEO");
            while(next<span.frames){check(cancelled);emit(writer,bitmap,canvas,span.targetUs(next++),progress);}
        }finally{
            if(decoder!=null)decoder.release();
            extractor.release();
        }
    }
}
