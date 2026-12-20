package cn.roadlog;

import java.util.ArrayDeque;

/** Incremental native counterpart of Track.add. Owned only by the GPS worker.
 * Each published snapshot is independent of the worker and the WebView. */
final class RecordingTrace {
    private static final int LIMIT=1024;
    private final ArrayDeque<DashTrack.Point> tail=new ArrayDeque<>();
    private final ArrayDeque<double[]> recent=new ArrayDeque<>();
    private final DashTrack.Point[] shape=new DashTrack.Point[LIMIT];
    private int count,step=1,skip;
    private boolean disconnected;
    private double lat,lon,meters;
    private boolean gap,jump;
    int seen;
    volatile DashTrack latest;
    private static double distance(double a,double b,double c,double d){
        double x=Math.sin(Math.toRadians(d-b)/2),y=Math.sin(Math.toRadians(c-a)/2);
        return 12742000*Math.asin(Math.min(1,Math.sqrt(y*y+Math.cos(Math.toRadians(a))*Math.cos(Math.toRadians(c))*x*x)));
    }
    void add(long t,double latitude,double longitude,double speed,double accuracy,double altitude,double vertical,boolean cut){
        seen++;
        DashTrack.Point prev=tail.peekLast();
        double dt=prev==null?0:(t-prev.t)*.001;
        double d=prev==null?0:distance(lat,lon,latitude,longitude);
        cut=prev!=null&&(cut||gap);
        if(accuracy>65||(!cut&&d>Math.max(12,dt*68))){
            gap=cut;jump=true;recent.clear();return;
        }
        cut|=prev!=null&&jump;gap=jump=false;
        if(cut||dt>10)recent.clear();
        if(recent.size()==6)recent.removeFirst();
        recent.add(new double[]{latitude,longitude});
        boolean quiet=false;
        if(prev!=null&&!cut&&!(prev.v>=.45&&dt>0&&d<=prev.v*dt+1)&&(!Double.isFinite(speed)||speed<.45)){
            double radius=Math.min(24,Math.max(3,accuracy>0?accuracy*1.15:5.75));
            boolean stopped=speed<.15&&prev.v<.15&&dt<=10;
            quiet=stopped||d<radius;
            if(recent.size()==6){
                double[] first=recent.peekFirst(),last=first;
                double walked=0;
                for(double[] p:recent){walked+=distance(last[0],last[1],p[0],p[1]);last=p;}
                double straight=distance(first[0],first[1],latitude,longitude);
                if(straight<.76*walked&&d<Math.max(40,radius*4))quiet=true;
                if(stopped&&straight>.92*walked&&d>=radius&&straight>=2)quiet=false;
            }
        }
        if(!quiet){lat=latitude;lon=longitude;if(!cut)meters+=d;}
        double x=(lon+180)/360;
        if(prev!=null)x+=Math.round(prev.x-x);
        double y=(1-Math.log(Math.tan(Math.PI/4+Math.toRadians(Math.max(-85.05,Math.min(85.05,lat)))/2))/Math.PI)/2;
        DashTrack.Point p=new DashTrack.Point(t,x,y,speed,altitude,meters,cut,x,y,accuracy,vertical);
        if(tail.size()==150)tail.removeFirst();
        tail.add(p);
        disconnected|=cut||prev!=null&&t-prev.t>5000;
        if(skip-->0)return;
        if(count==LIMIT){
            for(int i=1;i<LIMIT/2;i++){
                DashTrack.Point a=shape[2*i-1],b=shape[2*i];
                shape[i]=a.cut&&!b.cut?withCut(b):b;
            }
            disconnected|=shape[LIMIT-1].cut;
            count=LIMIT/2;step*=2;
        }
        shape[count++]=disconnected?withCut(p):p;
        disconnected=false;skip=step-1;
    }
    private static DashTrack.Point withCut(DashTrack.Point p){
        return new DashTrack.Point(p.t,p.x,p.y,p.v,p.h,p.meters,true);
    }
    DashTrack snapshot(){
        DashTrack line=new DashTrack();
        line.points.addAll(tail);
        if(count==0)return line;
        DashTrack.Point last=tail.getLast();
        int n=count+(shape[count-1].t==last.t?0:1);
        double l=last.x,r=l,t=last.y,b=t;
        for(int i=0;i<count;i++){
            var p=shape[i];l=Math.min(p.x,l);r=Math.max(p.x,r);t=Math.min(p.y,t);b=Math.max(p.y,b);
        }
        double cx=(l+r)/2,cy=(t+b)/2,extent=Math.hypot(last.x-cx,last.y-cy);
        for(int i=0;i<count;i++)extent=Math.max(extent,Math.hypot(shape[i].x-cx,shape[i].y-cy));
        double k=1000/Math.max(extent,1e-12);
        line.liveShape=new int[3*n];
        for(int i=0;i<n;i++){
            var p=i==count?last:shape[i];
            line.liveShape[i*3]=(int)Math.round((p.x-cx)*k);
            line.liveShape[i*3+1]=(int)Math.round((p.y-cy)*k);
            line.liveShape[i*3+2]=(i==count?disconnected:p.cut)?1:0;
        }
        return line;
    }
}
