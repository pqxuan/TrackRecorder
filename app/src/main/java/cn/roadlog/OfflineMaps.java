package cn.roadlog;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.*;
import android.util.Base64;
import java.io.InputStream;
import java.util.Scanner;
import org.json.*;

/** An opt-in, independent cache. Area membership can outlive or overlap other trips. */
final class OfflineMaps extends SQLiteOpenHelper {
    private final Context context;
    OfflineMaps(Context context,String name){
        super(context,name,null,1);this.context=context;
    }
    @Override public void onConfigure(SQLiteDatabase db){db.setForeignKeyConstraintsEnabled(true);}
    @Override public void onCreate(SQLiteDatabase db){
        try(InputStream in=context.getAssets().open("offline.sql");Scanner scan=new Scanner(in,"UTF-8").useDelimiter(";")){
            while(scan.hasNext()){
                String sql=scan.next().trim();
                if(!sql.isEmpty())db.execSQL(sql);
            }
        }catch(Exception ex){throw new IllegalStateException(ex);}
    }
    @Override public void onUpgrade(SQLiteDatabase db,int from,int to){throw new IllegalStateException();}
    private static String valid(String key){
        String xyzKey=key.startsWith("dem/")?key.substring(4):key;
        if(!xyzKey.matches("[0-9]{1,2}/[0-9]{1,5}/[0-9]{1,5}"))throw new IllegalArgumentException();
        String[] xyz=xyzKey.split("/");
        int z=Integer.parseInt(xyz[0]);
        if(z>14||Integer.parseInt(xyz[1])>=(1<<z)||Integer.parseInt(xyz[2])>=(1<<z))throw new IllegalArgumentException();
        return key;
    }
    JSONArray keys()throws JSONException{
        JSONArray keys=new JSONArray();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT k FROM tiles",null)){
            while(c.moveToNext())keys.put(c.getString(0));
        }
        return keys;
    }
    JSONObject areas()throws JSONException{
        JSONArray result=new JSONArray();
        SQLiteDatabase db=getReadableDatabase();
        try(Cursor c=db.rawQuery("SELECT a.id,a.started,a.ended,a.meters,a.updated,count(t.k),count(*),coalesce(sum(length(t.data)),0) "+
            "FROM areas a JOIN needed n ON a.id=n.id LEFT JOIN tiles t USING(k) GROUP BY a.id ORDER BY a.updated DESC",null)){
            while(c.moveToNext())result.put(new JSONObject().put("id",c.getString(0)).put("started",c.getLong(1))
                .put("ended",c.getLong(2)).put("meters",c.getDouble(3)).put("updated",c.getLong(4))
                .put("ready",c.getLong(5)).put("expected",c.getLong(6)).put("size",c.getLong(7)));
        }
        return new JSONObject().put("areas",result).put("size",size(db));
    }
    private long size(SQLiteDatabase db){
        try(Cursor c=db.rawQuery("SELECT coalesce(sum(length(data)),0) FROM tiles",null)){c.moveToFirst();return c.getLong(0);}
    }
    void register(String id,JSONObject data)throws JSONException{
        JSONArray list=data.getJSONArray("keys");
        if(!id.matches("[a-f0-9-]{36}")||list.length()<1||list.length()>5000)throw new IllegalArgumentException();
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try(SQLiteStatement add=db.compileStatement("INSERT OR IGNORE INTO needed(id,k) VALUES(?,?)")){
            db.execSQL("INSERT OR IGNORE INTO areas VALUES(?,?,?,?,?)",new Object[]{id,data.getLong("started"),
                data.getLong("ended"),data.getDouble("meters"),System.currentTimeMillis()});
            db.execSQL("UPDATE areas SET updated=? WHERE id=?",new Object[]{System.currentTimeMillis(),id});
            add.bindString(1,id);
            for(int i=0;i<list.length();i++){
                add.bindString(2,valid(list.getString(i)));add.execute();
            }
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    void put(String key,String encoded){
        SQLiteDatabase db=getWritableDatabase();
        if(encoded.length()>2097152)throw new IllegalArgumentException();
        byte[] bytes=Base64.decode(encoded,Base64.NO_WRAP);
        if(bytes.length==0)throw new IllegalArgumentException();
        if(size(db)+bytes.length>256L*1024*1024||context.getFilesDir().getUsableSpace()<96L*1024*1024)
            throw new IllegalStateException("SPACE");
        db.execSQL("INSERT OR IGNORE INTO tiles(k,data) SELECT ?,? WHERE EXISTS(SELECT 1 FROM needed WHERE k=?)",
            new Object[]{valid(key),bytes,key});
    }
    String get(String key){
        try(Cursor c=getReadableDatabase().rawQuery("SELECT data FROM tiles WHERE k=?",new String[]{valid(key)})){
            return c.moveToFirst()?Base64.encodeToString(c.getBlob(0),Base64.NO_WRAP):"";
        }
    }
    void evict(String key){
        getWritableDatabase().delete("tiles","k=?",new String[]{valid(key)});
    }
    void remove(String id){
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try{
            db.delete("areas","id=?",new String[]{id});
            db.execSQL("DELETE FROM tiles WHERE NOT EXISTS(SELECT 1 FROM needed n WHERE n.k=tiles.k)");
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
        db.execSQL("VACUUM");
    }
}
