package cn.roadlog;

/** A single uninterrupted GPS request. All durations use elapsed realtime, including sleep. */
final class FixStatus {
    static final long LIMIT_MS=15_000;
    final long started;
    volatile long last=-1;
    long fixElapsed;
    volatile long fixUtc;

    // Publish the paired clocks only after the first accepted measurement is stored.
    void anchor(long measuredNanos,long utc){
        if(fixUtc!=0||utc<=0)return;
        fixElapsed=measuredNanos/1_000_000L;
        fixUtc=utc;
    }
    volatile int satellites=-1;
    volatile boolean missing;

    FixStatus(long started){this.started=started;}

    boolean accepts(long measuredNanos,long nowNanos){
        return measuredNanos>=started*1_000_000L && measuredNanos<=nowNanos
            && nowNanos-measuredNanos<=LIMIT_MS*1_000_000L;
    }
    long age(long now){
        long fix=last;
        return Math.max(0,now-(fix<0?started:fix));
    }
    boolean valid(long now){return last>=0&&!missing&&age(now)<=LIMIT_MS;}
    void received(long now){last=now;missing=false;}
}
