package cn.roadlog;

import android.app.*;
import android.content.*;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.*;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.*;
import android.util.Range;
import android.util.Size;
import android.widget.*;
import java.util.*;

/** The exact camera output, session type and AVC encoder must all support the selected rate. */
final class CameraProfiles {
    static final class Profile {
        final Size size;
        final int fps,bps;
        final Range<Integer> ae;
        final boolean highSpeed;
        Profile(Size size,int fps,Range<Integer> ae,boolean highSpeed){
            this.highSpeed=highSpeed;
            this.size=size;this.fps=fps;this.ae=ae;
            bps=RecordRate.bitrate(size.getWidth(),size.getHeight(),fps);
        }
        boolean pace(){return ae.getUpper()>fps;}
        boolean mirrorPreview(){return highSpeed||fps>60;}
        String label(){return size+" · "+fps+" fps";}
    }
    private final LinkedHashMap<Size,List<Profile>> modes=new LinkedHashMap<>();
    private Profile automatic;
    private static SharedPreferences settings(Context c){return c.getSharedPreferences("camera-link",Context.MODE_PRIVATE);}
    static String chosen(Context c){return settings(c).getString("profile","自动");}
    Profile pick(String key){
        if("自动".equals(key))return automatic;
        for(List<Profile> options:modes.values())for(Profile p:options)if(p.label().equals(key))return p;
        return null;
    }
    private static boolean encodes(List<MediaCodecInfo.VideoCapabilities> encoders,Profile profile){
        for(var encoder:encoders){
            if(encoder.getBitrateRange().contains(profile.bps)&&encoder.areSizeAndRateSupported(
                profile.size.getWidth(),profile.size.getHeight(),profile.fps))return true;
        }
        return false;
    }
    private static Range<Integer> range(Range<Integer>[] ranges,int fps,long min){
        Range<Integer> best=null;
        for(var option:ranges){
            if(!RecordRate.normal(fps,option.getUpper(),min))continue;
            if(best==null||option.getUpper()<best.getUpper()||
                option.getUpper().equals(best.getUpper())&&option.getLower()>best.getLower())best=option;
        }
        return best;
    }
    static CameraProfiles read(CameraCharacteristics info,StreamConfigurationMap map,CameraCharacteristics parent,boolean allowHighSpeed){
        CameraProfiles profiles=new CameraProfiles();
        var ranges=(parent==null?info:parent).get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
        Size[] sizes=map.getOutputSizes(MediaRecorder.class),textures=map.getOutputSizes(SurfaceTexture.class);
        if(ranges==null)return profiles;
        Set<Size> ordinary=new LinkedHashSet<>(),fast=new LinkedHashSet<>();
        if(sizes!=null&&textures!=null){
            ordinary.addAll(Arrays.asList(sizes));
            ordinary.retainAll(Arrays.asList(textures));
        }
        // A constrained session accepts a single preview SurfaceTexture. A physical output
        // or a forced zoom ratio cannot be relied upon in this mode.
        if(allowHighSpeed&&parent==null&&CameraLenses.capable(info,
                CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_CONSTRAINED_HIGH_SPEED_VIDEO)){
            try{
                for(Size s:map.getHighSpeedVideoSizes()){
                    for(var r:map.getHighSpeedVideoFpsRangesFor(s)){
                        if(RecordRate.constrained(RecordRate.MAX,r.getLower(),r.getUpper()))fast.add(s);
                    }
                }
            }catch(RuntimeException unsupported){/* Retain independently validated modes. */}
        }
        Set<Size> all=new LinkedHashSet<>(ordinary);
        all.addAll(fast);
        sizes=all.toArray(new Size[0]);
        var encoders=new ArrayList<MediaCodecInfo.VideoCapabilities>();
        for(MediaCodecInfo codec:new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()){
            if(!codec.isEncoder())continue;
            try{
                var caps=codec.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC);
                for(int format:caps.colorFormats)if(format==MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface){
                    encoders.add(caps.getVideoCapabilities());break;
                }
            }catch(IllegalArgumentException ignored){}
        }
        Arrays.sort(sizes,Comparator.comparingInt((Size s)->s.getWidth()*s.getHeight()).reversed());
        int score=Integer.MAX_VALUE;
        for(Size s:sizes){
            int w=s.getWidth(),h=s.getHeight();
            if(w<640||h<360||w>3840||h>2160||w<=h)continue;
            boolean regular=ordinary.contains(s);
            long min=0;
            if(regular)try{
                min=Math.max(map.getOutputMinFrameDuration(MediaRecorder.class,s),
                    map.getOutputMinFrameDuration(SurfaceTexture.class,s));
            }catch(IllegalArgumentException|UnsupportedOperationException inconsistent){
                // A malformed entry must not hide the other sizes or high-speed sessions.
                regular=false;
            }
            List<Profile> options=new ArrayList<>();
            for(int fps=10;fps<=RecordRate.MAX;fps++){
                Range<Integer> ae=regular?range(ranges,fps,min):null;
                boolean high=fast.contains(s)&&RecordRate.constrained(fps,RecordRate.MAX,RecordRate.MAX)
                        &&(ae==null||fps>60&&ae.getLower()<fps);
                if(high)ae=new Range<>(RecordRate.MAX,RecordRate.MAX);
                if(ae==null)continue;
                Profile p=new Profile(s,fps,ae,high);
                if(!encodes(encoders,p))continue;
                options.add(p);
                int rank=Math.abs(fps-30)*100000+Math.abs(w-1280)+Math.abs(h-720)+(p.pace()?10000:0);
                if(rank<score){score=rank;profiles.automatic=p;}
            }
            if(!options.isEmpty())profiles.modes.put(s,options);
        }
        return profiles;
    }
    private void save(CameraActivity activity,String value,Runnable updated){
        if(((RoadApp)activity.getApplication()).cameraRunning)return;
        settings(activity).edit().putString("profile",value).apply();updated.run();
    }
    void choose(CameraActivity a,Runnable updated){
        List<String> rows=new ArrayList<>();
        rows.add("自动 · "+automatic.label());
        for(var row:modes.entrySet()){
            List<Profile> choices=row.getValue();
            rows.add(row.getKey()+" · 最高 "+choices.get(choices.size()-1).fps+" fps");
        }
        new AlertDialog.Builder(a).setTitle("原片分辨率 · 当前镜头").setItems(rows.toArray(new String[0]),(dialog,which)->{
            if(which==0){save(a,"自动",updated);return;}
            Size size=new ArrayList<>(modes.keySet()).get(which-1);
            List<Profile> options=modes.get(size);
            NumberPicker picker=new NumberPicker(a);
            picker.setDescendantFocusability(NumberPicker.FOCUS_BLOCK_DESCENDANTS);
            String[] labels=new String[options.size()];
            Profile old=pick(chosen(a));
            int initial=options.size()-1;
            for(int i=0;i<labels.length;i++){
                Profile p=options.get(i);
                labels[i]=p.fps+" fps"+(p.highSpeed?" 高速":"")+" · "+Math.round(p.bps*60d/8/1048576)+" MB/分";
                if(p==old||p.fps==30&&!options.contains(old))initial=i;
            }
            picker.setMaxValue(labels.length-1);picker.setDisplayedValues(labels);picker.setValue(initial);
            picker.setWrapSelectorWheel(false);
            LinearLayout box=new LinearLayout(a);
            box.setOrientation(LinearLayout.VERTICAL);
            LinearLayout quick=new LinearLayout(a);
            for(int i=0;i<options.size();i++){
                int fps=options.get(i).fps;
                if(fps!=30&&fps!=60&&fps!=90&&fps!=120)continue;
                int index=i;
                Button preset=new Button(a);
                preset.setMinWidth(0);preset.setText(String.valueOf(fps));
                preset.setContentDescription(fps+" fps");
                preset.setOnClickListener(v->picker.setValue(index));
                quick.addView(preset,new LinearLayout.LayoutParams(0,-2,1));
            }
            box.addView(quick,-1,-2);
            box.addView(picker,-1,-2);
            ScrollView scroll=new ScrollView(a);scroll.addView(box);
            new AlertDialog.Builder(a).setTitle(size+" · 目标帧率").setView(scroll)
                .setNegativeButton("取消",null).setPositiveButton("保存",(d,i)->save(a,options.get(picker.getValue()).label(),updated)).show();
        }).setNegativeButton("取消",null).show();
    }
}
