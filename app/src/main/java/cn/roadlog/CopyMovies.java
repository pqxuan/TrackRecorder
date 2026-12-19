package cn.roadlog;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONObject;
import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.UUID;

/** Independent export slots. A picker URI for a copy can never resolve to the full movie. */
final class CopyMovies {
    private final File dir;
    private final SharedPreferences state;
    CopyMovies(Context context){
        dir=new File(context.getFilesDir(),"copies");
        dir.mkdirs();
        state=context.getSharedPreferences("movie-copies",Context.MODE_PRIVATE);
    }
    File directory(){return dir;}
    File file(String key){return MovieFiles.resolve(dir,key);}
    synchronized JSONObject status(String id)throws Exception{
        String plan=state.getString(id+".plan",null);
        if(plan==null)return null;
        String key=state.getString(id+".file",null);
        return new JSONObject().put("plan",new JSONObject(plan))
            .put("retry",state.getBoolean(id+".retry",true)||key==null||!file(key).isFile());
    }
    synchronized File begin(String id,JSONObject plan)throws Exception{
        if(!id.matches("[a-f0-9-]{36}")||plan.toString().length()>2048)throw new IllegalArgumentException();
        if(!state.edit().putString(id+".plan",plan.toString()).putBoolean(id+".retry",true).commit())
            throw new IOException();
        return file(UUID.randomUUID().toString());
    }
    synchronized void finish(String id,File output)throws Exception{
        String old=state.getString(id+".file",null);
        String name=output.getName();
        if(!output.isFile()||!state.edit().putString(id+".file",name.substring(0,36))
                .putBoolean(id+".retry",false).commit())throw new IOException();
        if(old!=null)file(old).delete();
    }
    synchronized File completed(String id)throws Exception{
        JSONObject saved=status(id);
        if(saved==null||saved.getBoolean("retry"))throw new IOException();
        return file(state.getString(id+".file",""));
    }
    synchronized void remove(String id)throws Exception{
        File output=completed(id);
        if(!output.delete())throw new IOException();
        state.edit().remove(id+".file").remove(id+".plan").remove(id+".retry").apply();
    }
    synchronized void removePublished(String key)throws Exception{
        if(!file(key).delete())throw new IOException();
        SharedPreferences.Editor edit=state.edit();
        for(String field:state.getAll().keySet()){
            if(!field.endsWith(".file")||!key.equals(state.getString(field,"")))continue;
            String id=field.substring(0,field.length()-5);
            edit.remove(field);
            if(!state.getBoolean(id+".retry",false))edit.remove(id+".plan").remove(id+".retry");
        }
        edit.apply();
    }
    // Remove only crop settings for purged trips. Completed files remain in the media list.
    void forgetExpiredPlans(HashSet<String> trips){
        SharedPreferences.Editor edit=state.edit();
        for(String key:state.getAll().keySet()){
            if(key.length()<36||!trips.contains(key.substring(0,36)))edit.remove(key);
        }
        edit.apply();
    }
}
