package cn.roadlog;

import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import java.io.*;

/** One private map film, one decoder per thread. Cache repeated frames on compressed trip timelines. */
final class FusionSource implements AutoCloseable {
    private final MediaMetadataRetriever reader=new MediaMetadataRetriever();
    private final long duration;
    private Bitmap image;
    private long previous=-1;
    FusionSource(File file)throws IOException{
        try{
            reader.setDataSource(file.getAbsolutePath());
            duration=Long.parseLong(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
            if(duration<=0)throw new IllegalArgumentException();
        }catch(RuntimeException e){close();throw new IOException("MAP_MOVIE",e);}
    }
    Bitmap frame(DashTrack line,long time)throws IOException{
        long us=FusionClock.movieTime(line,time,duration,MovieWriter.FPS);
        if(us<0)return null;
        if(previous==us&&image!=null)return image;
        try{
            if(android.os.Build.VERSION.SDK_INT>=27)
                image=reader.getScaledFrameAtTime(us,MediaMetadataRetriever.OPTION_CLOSEST,360,640);
            else{
                Bitmap original=reader.getFrameAtTime(us,MediaMetadataRetriever.OPTION_CLOSEST);
                if(original==null)throw new IOException("MAP_MOVIE");
                image=Bitmap.createScaledBitmap(original,360,640,true);
                if(image!=original)original.recycle();
            }
            if(image==null)throw new IOException("MAP_MOVIE");
            previous=us;return image;
        }catch(RuntimeException e){throw new IOException("MAP_MOVIE",e);}
    }
    public void close(){
        image=null;
        try{reader.release();}catch(Exception ignored){}
    }
}
