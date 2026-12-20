package cn.roadlog;

/** Target pacing only drops frames. Source timestamps are never rescaled. */
final class RecordRate {
    static final int MAX=120;
    static boolean normal(int target,int upper,long duration){
        return target>=10&&upper>=target&&upper<=MAX&&fastEnough(duration,upper);
    }
    static boolean constrained(int target,int low,int high){
        return target>=60&&target<=MAX&&low==MAX&&high==MAX;
    }
    // Estimate the rate passed to MediaRecorder. Do not count dropped source frames.
    static final class Meter {
        private long start=-1;
        private int frames;
        int sample(long time){
            if(start<0||time<=start){start=time;frames=0;return 0;}
            frames++;
            if(time-start<2_000_000_000L)return 0;
            int rate=(int)Math.round(frames*1e9/(time-start));
            start=time;frames=0;
            return Math.max(1,rate);
        }
    }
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
