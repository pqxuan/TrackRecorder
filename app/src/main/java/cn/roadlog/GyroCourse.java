package cn.roadlog;

/** Relative yaw only. A fresh course over ground supplies the absolute true-north reference. */
final class GyroCourse {
    private static final int COUNT=256;
    private final long[] times=new long[COUNT];
    private final double[] yaw=new double[COUNT];
    private int last=-1,length;
    private double rate;
    static double wrap(double value){return (value%360+360)%360;}
    static double delta(double a,double b){return wrap(b-a+180)-180;}
    static boolean usable(double speed,double accuracy){
        return Double.isFinite(speed)&&speed>=1.5&&speed<=68&&accuracy>0&&accuracy<=25;
    }
    static double fix(double speed,double accuracy,double bearing,double uncertainty){
        return usable(speed,accuracy)&&bearing>=0&&bearing<360&&
            (Double.isNaN(uncertainty)||uncertainty>=0&&uncertainty<=30)?bearing:Double.NaN;
    }
    void reset(){length=0;last=-1;rate=0;}
    // Gravity points up in Android sensor coordinates. Clockwise travel angles have the
    // opposite sign to right-handed rotation rates. Rolling a mounted phone is not a turn.
    void rate(long ms,double x,double y,double z,double gx,double gy,double gz){
        double g=Math.sqrt(gx*gx+gy*gy+gz*gz);
        double omega=-Math.toDegrees((x*gx+y*gy+z*gz)/g);
        if(!(g>=8&&g<=11.5&&Math.abs(omega)<=110)){reset();return;}
        if(Math.abs(omega)<.35)omega=0;
        if(length>0&&ms<=times[last])return;
        if(length>0&&ms-times[last]>250)reset();
        double next=length==0?0:yaw[last]+(rate+omega)*(ms-times[last])*.0005;
        last=(last+1)%COUNT;length=Math.min(COUNT,length+1);
        times[last]=ms;yaw[last]=next;rate=omega;
    }
    private double at(long ms){
        if(length<2)return Double.NaN;
        if(ms>=times[last])return ms-times[last]<=125?yaw[last]:Double.NaN;
        for(int k=1;k<length;k++){
            int i=(last-k+COUNT)%COUNT;
            if(times[i]<=ms){
                int j=(i+1)%COUNT;
                return yaw[i]+(yaw[j]-yaw[i])*(ms-times[i])/(times[j]-times[i]);
            }
        }
        return Double.NaN;
    }
    double correction(long fixMs,long now){
        if(length<2||now<fixMs||now-fixMs>5000||now-times[last]>300)return Double.NaN;
        double change=yaw[last]-at(fixMs);
        return Math.abs(change)<=115?change:Double.NaN;
    }
    // Retain just the quarter-point shape of a turn (tenths of a degree). The two GPS
    // anchors remove accumulated drift. Discard conflicting readings and insignificant noise.
    String profile(long start,long end,double from,double to){
        if(end<=start||end-start>5000||!Double.isFinite(from+to))return null;
        double base=at(start),change=at(end)-base;
        if(!Double.isFinite(change)||Math.abs(change-delta(from,to))>18)return null;
        int[] bends=new int[3];int max=0;
        for(int i=1;i<=3;i++){
            double measured=at(start+(end-start)*i/4)-base;
            if(!Double.isFinite(measured))return null;
            int bend=(int)Math.round((measured-change*i/4)*10);
            max=Math.max(max,Math.abs(bend));bends[i-1]=bend;
        }
        return max<10||max>450?null:bends[0]+","+bends[1]+","+bends[2];
    }
    static boolean valid(String value){
        if(value==null||!value.matches("-?[0-9]{1,3},-?[0-9]{1,3},-?[0-9]{1,3}"))return false;
        for(String v:value.split(","))if(Math.abs(Integer.parseInt(v))>450)return false;
        return true;
    }
}
