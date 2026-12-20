package cn.roadlog;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.hardware.camera2.*;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.os.Build;
import android.util.SizeF;
import android.widget.Toast;
import java.util.*;

final class CameraLenses {
    static final String AUTOMATIC="自动 · 后置广角优先";
    final LensChoice lens;
    final CameraCharacteristics info;
    final StreamConfigurationMap map;
    final CameraProfiles profiles;

    private CameraLenses(LensChoice lens,CameraCharacteristics info,StreamConfigurationMap map,CameraProfiles profiles){
        this.lens=lens;this.info=info;this.map=map;this.profiles=profiles;
    }
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("camera-link",Context.MODE_PRIVATE);}
    static String chosen(Context c){return prefs(c).getString("lens",LensChoice.AUTO);}
    static String label(Context c){return prefs(c).getString("lensLabel",AUTOMATIC);}
    static boolean capable(CameraCharacteristics c,int required){
        int[] values=c.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES);
        if(values!=null)for(int v:values)if(v==required)return true;
        return false;
    }
    private static void add(List<CameraLenses> out,String id,String physical,CameraCharacteristics info,
                            boolean front,CameraCharacteristics parent){
        StreamConfigurationMap map=info.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
        if(map==null||info.get(CameraCharacteristics.SENSOR_ORIENTATION)==null)return;
        CameraProfiles modes=CameraProfiles.read(info,map,parent,true);
        if(modes.pick("自动")==null)return;
        SizeF size=info.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE);
        double diagonal=size==null?0:Math.hypot(size.getWidth(),size.getHeight());
        float[] focals=info.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);
        LensChoice direct=new LensChoice(id,physical,front,1,diagonal,focals);
        out.add(new CameraLenses(direct,info,map,modes));
        if(Build.VERSION.SDK_INT>=30&&physical==null){
            var range=info.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE);
            if(range!=null&&range.getLower()>0&&range.getLower()<1){
                LensChoice wide=new LensChoice(id,null,front,range.getLower(),diagonal,focals);
                CameraProfiles wideModes=CameraProfiles.read(info,map,parent,false);
                if(wideModes.pick("自动")!=null)out.add(new CameraLenses(wide,info,map,wideModes));
            }
        }
    }
    static List<CameraLenses> scan(CameraManager manager)throws CameraAccessException{
        List<CameraLenses> out=new ArrayList<>();
        String[] ids=manager.getCameraIdList();
        Set<String> direct=new HashSet<>(Arrays.asList(ids));
        for(String id:ids){
            try{
                CameraCharacteristics info=manager.getCameraCharacteristics(id);
                Integer side=info.get(CameraCharacteristics.LENS_FACING);
                if(side==null||side!=CameraCharacteristics.LENS_FACING_FRONT&&side!=CameraCharacteristics.LENS_FACING_BACK)continue;
                boolean front=side==CameraCharacteristics.LENS_FACING_FRONT;
                add(out,id,null,info,front,null);
                if(Build.VERSION.SDK_INT>=29&&capable(info,CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_LOGICAL_MULTI_CAMERA)){
                    for(String sub:new TreeSet<>(info.getPhysicalCameraIds())){
                        if(direct.contains(sub))continue;
                        try{add(out,id,sub,manager.getCameraCharacteristics(sub),front,info);}
                        catch(CameraAccessException|RuntimeException ignored){/* Other sensors may be usable. */}
                    }
                }
            }catch(CameraAccessException|RuntimeException ignored){/* Some auxiliary sensors are inaccessible to apps. */}
        }
        out.sort((a,b)->LensChoice.compare(a.lens,b.lens));
        return out;
    }
    static CameraLenses find(List<CameraLenses> choices,String key){
        for(CameraLenses option:choices)if(option.lens.matches(key))return option;
        return null;
    }
    static void open(CameraActivity activity,boolean lenses,Runnable updated){
        new Thread(()->{
            List<CameraLenses> choices;
            try{choices=scan(activity.getSystemService(CameraManager.class));}
            catch(CameraAccessException|RuntimeException e){choices=Collections.emptyList();}
            final List<CameraLenses> results=choices;
            activity.runOnUiThread(()->{
                if(activity.isFinishing()||activity.isDestroyed()||((RoadApp)activity.getApplication()).cameraRunning)return;
                CameraLenses current=find(results,chosen(activity));
                if(results.isEmpty())Toast.makeText(activity,"未发现可录像的镜头，请检查相机权限",Toast.LENGTH_LONG).show();
                else if(lenses||current==null)choose(activity,results,updated);
                else current.profiles.choose(activity,updated);
            });
        },"camera-lenses").start();
    }
    private static void choose(CameraActivity a,List<CameraLenses> choices,Runnable updated){
        List<String> rows=new ArrayList<>(),keys=new ArrayList<>();
        CameraLenses automatic=find(choices,LensChoice.AUTO);
        if(automatic!=null){
            keys.add(LensChoice.AUTO);
            rows.add(AUTOMATIC+"\n"+automatic.lens.label());
        }
        for(CameraLenses c:choices){keys.add(c.lens.key());rows.add(c.lens.label());}
        new AlertDialog.Builder(a).setTitle("选择录像镜头")
            .setSingleChoiceItems(rows.toArray(new String[0]),keys.indexOf(chosen(a)),(dialog,index)->{
                String key=keys.get(index);
                Runnable save=()->{
                    if(((RoadApp)a.getApplication()).cameraRunning)return;
                    SharedPreferences.Editor edit=prefs(a).edit().putString("lens",key)
                        .putString("lensLabel",key.equals(LensChoice.AUTO)?AUTOMATIC:rows.get(index));
                    if(!key.equals(chosen(a)))edit.remove("profile");
                    edit.apply();updated.run();
                };
                dialog.dismiss();
                if(key.startsWith("front/")){
                    new AlertDialog.Builder(a).setTitle("改用前置镜头？")
                        .setMessage("以后独立录像和轨迹联动都会拍摄车内。请确认拍摄范围并注意乘客隐私。")
                        .setPositiveButton("使用前置",(d,i)->save.run()).setNegativeButton("取消",null).show();
                }else save.run();
            }).setNegativeButton("取消",null).show();
    }
}
