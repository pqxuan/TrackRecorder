package cn.roadlog;

import java.util.Locale;

/** IDs are opaque. Estimate field of view by sensor diagonal, not focal length alone. */
final class LensChoice {
    static final String AUTO="auto";
    final String id,physical;
    final boolean front;
    final float zoom;
    final double equivalent;
    LensChoice(String id,String physical,boolean front,float zoom,double sensorDiagonal,float[] focals){
        this.id=id;this.physical=physical;this.front=front;this.zoom=zoom;
        double focal=Double.POSITIVE_INFINITY;
        if(focals!=null)for(float f:focals)if(Float.isFinite(f)&&f>0)focal=Math.min(focal,f);
        equivalent=sensorDiagonal>0&&Double.isFinite(sensorDiagonal)?
            focal*Math.hypot(36,24)*zoom/sensorDiagonal:Double.POSITIVE_INFINITY;
    }
    String key(){
        return (front?"front/":"back/")+id.length()+"/"+id+
            (physical!=null?"/physical/"+physical:zoom<1?"/wide":"/normal");
    }
    boolean matches(String selected){return AUTO.equals(selected)?!front:key().equals(selected);}
    static int compare(LensChoice a,LensChoice b){
        if(a.front!=b.front)return a.front?1:-1;
        // Prefer a directly addressable output when two entries describe the same field of view.
        int order=Long.compare(Math.round(a.equivalent),Math.round(b.equivalent));
        if(order!=0)return order;
        if((a.physical==null)!=(b.physical==null))return a.physical==null?-1:1;
        return Float.compare(a.zoom,b.zoom);
    }
    String label(){
        String kind=!Double.isFinite(equivalent)?"镜头":equivalent<20?"超广角":equivalent<36?"广角":
            equivalent<55?"标准":"长焦";
        return (front?"前置":"后置")+kind+(zoom<1?String.format(Locale.ROOT," %.2f×",zoom):"")+
            (Double.isFinite(equivalent)?" · 约 "+Math.round(equivalent)+" mm":"")+
            " · "+(physical==null?"ID "+id:"物理 "+physical+" / "+id);
    }
}
