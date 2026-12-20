package cn.roadlog;

/** Write policy for new recordings, and independent per-file flags for later composition. */
final class OriginalMarks {
    static final int TIME=1, COMPASS=2, SPEED=4, DISTANCE=8, MAP=16, ALTITUDE=32, GRADE=64, CAPTION=128;
    static final int CLOCK_ONLY=0, WITH_COMPASS=1, CUSTOM=2;
    static final String[] MODES={"仅日期和时间","时间和指南针","时间和全部已选行程水印"};
    static int mode(long saved,boolean legacy){
        return saved>=0&&saved<MODES.length?(int)saved:legacy?WITH_COMPASS:CLOCK_ONLY;
    }
    static int select(int mode,int fields){
        if(mode==CUSTOM)return TIME|fields;
        return mode==WITH_COMPASS?TIME|COMPASS:TIME;
    }
    static String label(int flags){
        if(flags==0)return "";
        if(flags==COMPASS)return "已含指南针";
        if(flags==TIME)return "已含时间";
        if(flags==(TIME|COMPASS))return "已含时间和指南针";
        return "已含时间和行程水印";
    }
}
