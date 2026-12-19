package cn.roadlog;

import java.util.Locale;

/** Only repair recognizable GPX suffixes added by a document picker. */
final class GpxName {
    private GpxName(){}

    static String repair(String name){
        if(name==null)return null;
        String lower=name.toLowerCase(Locale.ROOT);
        for(String suffix:new String[]{".gpx.gpx+xml",".gpx+xml",".gpx.xml",".gpx.gpx",".gpx.bin",".gpx.txt"}){
            if(lower.endsWith(suffix)&&name.length()>suffix.length())
                return name.substring(0,name.length()-suffix.length())+".gpx";
        }
        return name;
    }
    static boolean standard(String name){
        return name!=null&&name.toLowerCase(Locale.ROOT).endsWith(".gpx");
    }
}
