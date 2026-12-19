package cn.roadlog;

import java.time.*;
import java.time.format.*;
import java.util.ArrayList;
import java.util.Locale;

/** Coordinates and cumulative distance come from the same filtered Track as the map. */
final class DashTrack {
    static final DateTimeFormatter LOCAL=DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss.SSS",Locale.ROOT)
        .withResolverStyle(ResolverStyle.STRICT);
    static final class Point {
        final long t;
        final double x,y,v,h,meters,rawX,rawY,accuracy,verticalAccuracy;
        final boolean cut;
        final double bearing;
        final String turnProfile;
        final int[] curve;
        double error(){return Double.isNaN(accuracy)?0:accuracy;}
        boolean usable(){return error()>=0&&error()<=25&&(Double.isNaN(v)||v>=1.5);}
        Point(long t,double x,double y,double v,double h,double meters,boolean cut){
            this(t,x,y,v,h,meters,cut,x,y);
        }
        Point(long t,double x,double y,double v,double h,double meters,boolean cut,double rawX,double rawY){
            this(t,x,y,v,h,meters,cut,rawX,rawY,Double.NaN,Double.NaN);
        }
        Point(long t,double x,double y,double v,double h,double meters,boolean cut,
              double rawX,double rawY,double accuracy,double verticalAccuracy){
            this(t,x,y,v,h,meters,cut,rawX,rawY,accuracy,verticalAccuracy,Double.NaN,null);
        }
        Point(long t,double x,double y,double v,double h,double meters,boolean cut,
              double rawX,double rawY,double accuracy,double verticalAccuracy,double bearing,String profile){
            this.accuracy=accuracy;this.verticalAccuracy=verticalAccuracy;
            this.bearing=bearing>=0&&bearing<360?bearing:Double.NaN;
            turnProfile=!cut&&GyroCourse.valid(profile)?profile:null;
            if(turnProfile!=null){
                String[] samples=turnProfile.split(",");
                curve=new int[]{0,Integer.parseInt(samples[0]),Integer.parseInt(samples[1]),Integer.parseInt(samples[2]),0};
            }else curve=null;
            this.rawX=rawX;this.rawY=rawY;
            this.t=t;this.x=x;this.y=y;this.v=v;this.h=h;this.meters=meters;this.cut=cut;
        }
    }
    int[] liveShape;
    final ArrayList<Point> points=new ArrayList<>();
    void add(Point p){
        if(!points.isEmpty()&&p.t<end())throw new IllegalArgumentException();
        points.add(p);
    }
    // Fit elevation vs. driven distance over a short, continuous, high-quality window.
    // Use only the supplied track, so a cropped video cannot sample across a hidden section.
    double grade(int end){
        if(end<4||end>=points.size())return Double.NaN;
        Point last=points.get(end);
        double sx=0,sy=0,sxx=0,sxy=0;
        int count=0;
        for(int i=end;i>=0&&count<120;i--){
            Point p=points.get(i);
            double x=last.meters-p.meters,y=last.h-p.h;
            if(!(p.accuracy>0&&p.accuracy<=12&&p.verticalAccuracy>0&&p.verticalAccuracy<=3)
                ||!Double.isFinite(y)||last.t-p.t>90000||x>400)return Double.NaN;
            if(i<end){
                Point next=points.get(i+1);
                long dt=next.t-p.t;
                double step=next.meters-p.meters;
                if(next.cut||dt<=0||dt>5000||step<=0||step>dt*.068)return Double.NaN;
            }
            count++;sx+=x;sy+=y;sxx+=x*x;sxy+=x*y;
            if(x<200||count<5)continue;
            double variance=sxx-sx*sx/count;
            if(variance<=0)return Double.NaN;
            double slope=(sxy-sx*sy/count)/variance;
            double intercept=(sy-slope*sx)/count;
            if(!Double.isFinite(slope)||Math.abs(slope)>.35)return Double.NaN;
            double uncertainty=0;
            for(int k=i;k<=end;k++){
                Point q=points.get(k);
                double d=last.meters-q.meters;
                if(Math.abs(last.h-q.h-slope*d-intercept)>Math.max(1.5,2*q.verticalAccuracy))
                    return Double.NaN;
                double e=(d-sx/count)*q.verticalAccuracy;
                uncertainty+=e*e;
            }
            if(Math.sqrt(uncertainty)/variance<=.015)return 100*slope;
        }
        return Double.NaN;
    }
    long start(){return points.get(0).t;}
    long end(){return points.get(points.size()-1).t;}
    boolean overlaps(long base,long length){return base<=end()&&base+length>=start();}
    static String local(long t){
        return LOCAL.format(Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()));
    }
    static long entered(String text){
        if(text.length()==19)text+=".000";
        LocalDateTime d=LocalDateTime.parse(text,LOCAL);
        ZoneId zone=ZoneId.systemDefault();
        if(zone.getRules().getValidOffsets(d).size()!=1)throw new IllegalArgumentException();
        return d.atZone(zone).toInstant().toEpochMilli();
    }
    static Long metadata(String value){
        if(value==null)return null;
        for(String pattern:new String[]{"uuuuMMdd'T'HHmmss[.SSS]XX","uuuu-MM-dd'T'HH:mm:ss[.SSS]XXX"}){
            try{
                return OffsetDateTime.parse(value,DateTimeFormatter.ofPattern(pattern,Locale.ROOT)
                    .withResolverStyle(ResolverStyle.STRICT)).toInstant().toEpochMilli();
            }catch(DateTimeException ignored){}
        }
        return null;
    }
    // Same north-up geometry and short arcs as heading.js. Only visible fixes participate.
    private double edge(int index){
        if(index<1||index>=points.size())return Double.NaN;
        Point p=points.get(index),prev=points.get(index-1);
        long dt=p.t-prev.t;
        double accuracy=Math.max(p.error(),prev.error());
        if(p.cut||dt<=0||dt>5000||accuracy>25||
           p.meters-prev.meters<Math.max(Math.max(4,accuracy),dt*.0015))return Double.NaN;
        double dx=p.x-prev.x,dy=p.y-prev.y;
        if(dx==0&&dy==0)return Double.NaN;
        return GyroCourse.wrap(Math.toDegrees(Math.atan2(dx,-dy)));
    }
    double heading(int index){
        return index>=0&&index<points.size()&&points.get(index).usable()?edge(index):Double.NaN;
    }
    private double atFix(int index){
        Point p=points.get(index);
        if(!p.usable())return Double.NaN;
        if(Double.isFinite(p.bearing))return p.bearing;
        double in=heading(index),out=edge(index+1);
        if(!Double.isFinite(in))return out;
        if(!Double.isFinite(out))return in;
        return GyroCourse.wrap(in+GyroCourse.delta(in,out)*.5);
    }
    double courseAt(int index,long time){
        if(index<0||index>=points.size())return Double.NaN;
        Point p=points.get(index);
        double from=atFix(index);
        if(time==p.t)return from;
        if(time<p.t||index+1==points.size()||!Double.isFinite(from))return Double.NaN;
        Point q=points.get(index+1);
        if(q.cut||time>=q.t||q.t-p.t>5000)return Double.NaN;
        double to=atFix(index+1);
        if(!Double.isFinite(to))return from;
        double f=(time-p.t)/(double)(q.t-p.t),value=from+GyroCourse.delta(from,to)*f;
        if(q.curve!=null&&Double.isFinite(p.bearing)&&Double.isFinite(q.bearing)){
            int knot=(int)(4*f);
            double w=4*f-knot;
            value+=.1*(q.curve[knot]*(1-w)+q.curve[knot+1]*w);
        }
        return GyroCourse.wrap(value);
    }
    private static final String[] CARDINALS={"北","东北","东","东南","南","西南","西","西北"};
    static String compassLabel(double course,boolean stopped,boolean missing){
        if(!Double.isFinite(course))return missing?"无定位":stopped?"低速":"待定";
        int angle=(int)Math.round(GyroCourse.wrap(course))%360;
        return CARDINALS[((angle+22)/45)%8]+(angle<10?" 00":angle<100?" 0":" ")+angle+"°";
    }
    int progress(long time){
        int i=index(time);
        if(i<0)return -1;
        double total=points.get(points.size()-1).meters;
        if(!(total>0))return 0;
        double current=points.get(i).meters,f=FusionClock.fraction(this,i,time);
        if(f>0)current+=(points.get(i+1).meters-current)*f;
        return current>=total?100:(int)Math.min(99,Math.round(current*100/total));
    }
    int index(long time){
        int lo=0,hi=points.size();
        while(lo<hi){
            int m=(lo+hi)>>>1;
            if(points.get(m).t<=time)lo=m+1;else hi=m;
        }
        if(lo==0)return -1;
        Point p=points.get(lo-1);
        if(time==p.t)return lo-1;
        if(lo==points.size())return -1;
        Point next=points.get(lo);
        if(next.cut||next.t-p.t>5000)return -1;
        return lo-1;
    }
}
