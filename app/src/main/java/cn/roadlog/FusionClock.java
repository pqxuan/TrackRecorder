package cn.roadlog;

/** Inverse of Track.frame(). The start and end camera moves are outside the driving timeline. */
final class FusionClock {
    static long movieTime(DashTrack track,long utc,long movieDurationMs,int fps){
        if(track.points.isEmpty()||track.index(utc)<0||movieDurationMs<=0||fps<1)return -1;
        long frames=Math.round(movieDurationMs*fps/1000d);
        if(frames<=1)return -1;
        double position=(utc-track.start())/(double)Math.max(1,track.end()-track.start());
        return Math.round((.065+.81*position)*(frames-1))*1_000_000L/fps;
    }
    static double fraction(DashTrack line,int i,long time){
        if(i<0||i+1>=line.points.size()||line.index(time)!=i)return 0;
        var point=line.points.get(i);
        var next=line.points.get(i+1);
        if(next.cut||next.t-point.t>5000||next.t<=point.t)return 0;
        return Math.max(0,Math.min(1,(time-point.t)/(double)(next.t-point.t)));
    }
}
