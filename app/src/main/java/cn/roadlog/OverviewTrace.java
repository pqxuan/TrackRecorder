package cn.roadlog;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

/** Local to one preview or encode. Never reuse geometry from a different (e.g. cropped) track. */
final class OverviewTrace {
    private DashTrack fitted;
    private final Path full=new Path(),past=new Path();
    private int cursor=-1;
    private double cx,cy,zoom;
    private float radius,firstX,firstY,lastX,lastY;
    private float x(DashTrack.Point p){return (float)((p.x-cx)*zoom);}
    private float y(DashTrack.Point p){return (float)((p.y-cy)*zoom);}
    private void append(Path path,DashTrack track,int i){
        DashTrack.Point p=track.points.get(i);
        if(i==0||p.cut||p.t-track.points.get(i-1).t>5000)path.moveTo(x(p),y(p));
        else path.lineTo(x(p),y(p));
    }
    private void fit(DashTrack track,float r){
        fitted=track;radius=r;cursor=-1;full.reset();past.reset();
        int[] shape=track.liveShape;
        if(shape!=null){
            // The normal live tail contains only 150 fixes. This compact, already projected
            // shape spans the entire recording so far, including any earlier breaks.
            for(int i=0;i<shape.length;i+=3){
                lastX=r*shape[i]/1000f;lastY=r*shape[i+1]/1000f;
                if(i==0){firstX=lastX;firstY=lastY;}
                if(i==0||shape[i+2]!=0)full.moveTo(lastX,lastY);else full.lineTo(lastX,lastY);
            }
            return;
        }
        double west=Double.POSITIVE_INFINITY,north=west,east=-west,south=-west;
        for(DashTrack.Point p:track.points){
            west=Math.min(west,p.x);east=Math.max(east,p.x);
            north=Math.min(north,p.y);south=Math.max(south,p.y);
        }
        cx=(west+east)*.5;cy=(north+south)*.5;
        double extent=1e-12;
        for(DashTrack.Point p:track.points)extent=Math.max(extent,Math.hypot(p.x-cx,p.y-cy));
        zoom=r/extent;
        for(int i=0;i<track.points.size();i++)append(full,track,i);
        DashTrack.Point start=track.points.get(0),end=track.points.get(track.points.size()-1);
        firstX=x(start);firstY=y(start);lastX=x(end);lastY=y(end);
    }
    void draw(Canvas c,Paint paint,DashTrack track,int index,long utc,float r,int accent){
        if(index<0)return;
        if(fitted!=track||radius!=r)fit(track,r);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeJoin(Paint.Join.ROUND);paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(5);paint.setColor(0x97dce6ec);c.drawPath(full,paint);
        paint.setColor(accent);paint.setStrokeWidth(4);
        float px=lastX,py=lastY;
        if(track.liveShape!=null)c.drawPath(full,paint);
        else{
            if(index<cursor){cursor=-1;past.reset();}
            while(cursor<index)append(past,track,++cursor);
            c.drawPath(past,paint);
            DashTrack.Point p=track.points.get(index);
            px=x(p);py=y(p);
            float f=(float)FusionClock.fraction(track,index,utc);
            if(f>0){
                DashTrack.Point next=track.points.get(index+1);
                float nx=px+(x(next)-px)*f,ny=py+(y(next)-py)*f;
                c.drawLine(px,py,nx,ny,paint);px=nx;py=ny;
            }
        }
        paint.setStyle(Paint.Style.FILL);paint.setColor(0xfff7fffd);
        c.drawCircle(firstX,firstY,4,paint);c.drawCircle(lastX,lastY,5,paint);
        paint.setColor(0xff142832);c.drawCircle(lastX,lastY,3,paint);c.drawCircle(px,py,9,paint);
        paint.setColor(0xffffffff);c.drawCircle(px,py,7,paint);
        paint.setColor(accent);c.drawCircle(px,py,5,paint);
    }
}
