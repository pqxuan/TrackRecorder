package cn.roadlog;

import java.util.ArrayList;

/** Half-open source intervals. Output time is contiguous and never selects a frame outside them. */
final class ClipPlan {
    static final int MAX_MS=180000;
    static final class Span {
        final int from,to,frames,fps;
        Span(int from,int to,int fps){
            if(from<0||to<=from||fps<1)throw new IllegalArgumentException();
            this.from=from;this.to=to;this.fps=fps;
            frames=(int)(((long)(to-from)*fps+999)/1000);
        }
        long targetUs(int frame){
            if(frame<0||frame>=frames)throw new IllegalArgumentException();
            return from*1000L+frame*1000000L/fps;
        }
        boolean contains(long us){return us>=from*1000L&&us<to*1000L;}
    }
    final ArrayList<Span> spans=new ArrayList<>();
    final int frames,ms;
    ClipPlan(int from,int to,int fps){
        this(from,to,-1,-1,fps);
    }
    ClipPlan(int from,int to,int hideFrom,int hideTo,int fps){
        if(hideFrom==-1&&hideTo==-1)spans.add(new Span(from,to,fps));
        else{
            if(hideFrom<=from||hideTo>=to||hideFrom>=hideTo)throw new IllegalArgumentException();
            spans.add(new Span(from,hideFrom,fps));
            spans.add(new Span(hideTo,to,fps));
        }
        int length=0,n=0;
        for(Span s:spans){length+=s.to-s.from;n+=s.frames;}
        ms=length;frames=n;
        if(ms>MAX_MS||frames>MAX_MS/1000*fps)throw new IllegalArgumentException();
    }
    boolean keeps(int time){
        for(Span span:spans)if(span.contains(time*1000L))return true;
        return false;
    }
    /** Never pass outside points to the share renderer, even as a hidden path or distance prefix. */
    DashTrack visibleTrack(DashTrack source,long base){
        DashTrack result=new DashTrack();
        double distance=0;
        for(Span span:spans){
            DashTrack.Point previous=null;
            for(DashTrack.Point p:source.points){
                if(p.t<base+span.from)continue;
                if(p.t>=base+span.to)break;
                boolean cut=previous==null||p.cut||p.t-previous.t>5000;
                if(!cut)distance+=Math.max(0,p.meters-previous.meters);
                // A stationary display anchor can lie outside this span. Anchor the
                // retained stop to its own first raw position and never reuse the old one.
                DashTrack.Point prior=cut?null:result.points.get(result.points.size()-1);
                boolean stopped=prior!=null&&previous.x==p.x&&previous.y==p.y;
                result.add(new DashTrack.Point(p.t,stopped?prior.x:p.rawX,stopped?prior.y:p.rawY,p.v,p.h,distance,cut,p.rawX,p.rawY,
                    p.accuracy,p.verticalAccuracy,p.bearing,cut?null:p.turnProfile));
                previous=p;
            }
        }
        return result;
    }
    static int dimension(int side,int longest){
        if(side<=0||longest<side)throw new IllegalArgumentException();
        return Math.max(16,16*Math.round(Math.min(1f,1280f/longest)*side/16));
    }
    // Map displayed pixels back to the raw decoder plane before rotation.
    static int sourceX(int x,int y,int w,int h,int rotation){
        switch(rotation){
            case 90:return y;
            case 180:return w-1-x;
            case 270:return h-1-y;
            default:return x;
        }
    }
    static int sourceY(int x,int y,int w,int h,int rotation){
        switch(rotation){
            case 90:return w-1-x;
            case 180:return h-1-y;
            case 270:return x;
            default:return y;
        }
    }
}
