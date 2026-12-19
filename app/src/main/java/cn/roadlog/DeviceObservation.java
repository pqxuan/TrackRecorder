package cn.roadlog;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.PowerManager;
import android.os.SystemClock;

/** A measurement at fix delivery, independent of route filtering. Unknown values stay null. */
final class DeviceObservation {
    Integer screenOff, saver, battery, plugged, temp;

    static final class Sampler {
        private final Context context;
        private long nextBatteryMs;

        Sampler(Context context) { this.context=context; }

        DeviceObservation sample() {
            DeviceObservation result=new DeviceObservation();
            try {
                PowerManager power=context.getSystemService(PowerManager.class);
                result.screenOff=power.isInteractive()?0:1;
                result.saver=power.isPowerSaveMode()?1:0;
                long now=SystemClock.elapsedRealtime();
                if (now>=nextBatteryMs) {
                    nextBatteryMs=now+300_000L;
                    // Read the last sticky value only. Never keep a receiver or wake the phone.
                    Intent intent=context.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                    if (intent!=null) result.readBattery(intent);
                }
            } catch (RuntimeException unavailable) {
                // A device without usable power information must still save GPS.
            }
            return result;
        }
    }

    void readBattery(Intent intent) {
        int raw=intent.getIntExtra(BatteryManager.EXTRA_LEVEL,-1);
        int scale=intent.getIntExtra(BatteryManager.EXTRA_SCALE,0);
        if (scale>0 && raw>=0 && raw<=scale) battery=Math.round(100f*raw/scale);
        if (intent.hasExtra(BatteryManager.EXTRA_PLUGGED))
            plugged=intent.getIntExtra(BatteryManager.EXTRA_PLUGGED,0)==0?0:1;
        int value=intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,Integer.MIN_VALUE);
        if (value>=-500 && value<=1000) temp=value;
    }
}
