package cn.roadlog;

/** Target pacing only drops frames. Source timestamps are never rescaled. */
final class RecordRate {
    private final int fps;
    private long start=-1,number;
    RecordRate(int fps){this.fps=fps;}
    boolean keep(long nanos){
        if(start<0){start=nanos;number=1;return true;}
        long elapsed=nanos-start;
        if(elapsed+1_000_000L<number*1_000_000_000L/fps)return false;
        number=Math.max(number+1,elapsed*fps/1_000_000_000L+1);
        return true;
    }
    static boolean fastEnough(long minNanos,int fps){
        return minNanos<=0||minNanos*fps<=1_005_000_000L;
    }
    static int bitrate(int width,int height,int fps){
        long bits=4_000_000L*width*height*fps/(1280L*720*30);
        return (int)Math.min(60_000_000L,Math.max(1_000_000L,bits));
    }
}
