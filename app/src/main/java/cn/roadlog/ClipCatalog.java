package cn.roadlog;

import android.media.MediaMetadataRetriever;
import java.io.File;

/** Read only finished private dashcam movies. Metadata probes run off the UI thread. */
final class ClipCatalog {
    static long duration(File file){
        MediaMetadataRetriever reader=new MediaMetadataRetriever();
        try{
            reader.setDataSource(file.getAbsolutePath());
            return Long.parseLong(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
        }catch(RuntimeException unreadable){return 0;}
        finally{try{reader.release();}catch(Exception ignored){}}
    }
    static ClipSync find(RoadApp app,DashTrack track,String trip,long at){
        ClipSync sync=new ClipSync(track,at);
        CameraLink catalog=app.cameraLink;
        for(File file:CameraRecorder.files(app)){
            if(Thread.currentThread().isInterrupted())break;
            String owner=catalog.owner(file);
            if(owner!=null&&!owner.equals(trip))continue;
            long start=CameraRecorder.timestamp(file);
            if(start>track.end())continue;
            long length=catalog.length(file);
            // Historical recordings have no cached duration. Skip remote days before probing.
            if(length==0&&start+86_400_000L>=track.start())length=duration(file);
            sync.add(file,owner,trip,start,length,catalog.calibrated(file));
        }
        return sync;
    }
}
