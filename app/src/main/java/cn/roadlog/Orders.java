package cn.roadlog;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.Scanner;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Independent of the GPS journal. Amounts and distances always use integer units. */
final class Orders extends SQLiteOpenHelper {
    private final Context context;
    Orders(Context context,String name){
        super(context,name,null,2);
        this.context=context;
    }

    @Override public void onCreate(SQLiteDatabase db){
        apply(db,"orders.sql");
        apply(db,"orders-2.sql");
    }
    private void apply(SQLiteDatabase db,String file){
        try(InputStream in=context.getAssets().open(file);
            Scanner scanner=new Scanner(in,"UTF-8").useDelimiter(";")){
            while(scanner.hasNext()){
                String statement=scanner.next().trim();
                if(!statement.isEmpty())db.execSQL(statement);
            }
        }catch(Exception e){throw new IllegalStateException(e);}
    }
    @Override public void onUpgrade(SQLiteDatabase db,int from,int to){
        if(from!=1||to!=2)throw new IllegalStateException("Unsupported orders schema");
        apply(db,"orders-2.sql");
    }

    private static String date(String value){
        LocalDate parsed=LocalDate.parse(value);
        if(parsed.getYear()<1000||parsed.getYear()>9999||!parsed.toString().equals(value))
            throw new IllegalArgumentException();
        return value;
    }
    private static int units(JSONObject data,String field) throws JSONException {
        String value=data.getString(field);
        if(!value.matches("[0-9]{1,8}"))throw new IllegalArgumentException();
        return Integer.parseInt(value);
    }
    static final String[] KEYS={"cents","meters","estimateCents","estimateMeters"};
    static void validateMeta(String text){
        if(text==null)return;
        try{
            if(text.length()>1024)throw new IllegalArgumentException();
            JSONObject meta=new JSONObject(text);
            int count=0;
            for(String key:KEYS)if(meta.has(key)){
                count++;
                JSONObject entry=meta.getJSONObject(key);
                if(entry.length()!=2||!(entry.get("at") instanceof Number)||entry.getLong("at")<=0||
                    !entry.getString("label").matches("手填|GPS选段|全程预估|预估金额|行驶里程|本单收入|司机总收入|司机劳动报酬"))
                    throw new IllegalArgumentException();
            }
            if(count!=meta.length()||!text.equals(meta.toString()))throw new IllegalArgumentException();
        }catch(JSONException e){throw new IllegalArgumentException();}
    }
    private static ContentValues fields(JSONObject data) throws JSONException {
        ContentValues row=new ContentValues();
        row.put("day",date(data.getString("day")));
        for(String key:KEYS){
            if(data.isNull(key))row.putNull(key);
            else row.put(key,units(data,key));
        }
        String meta=data.isNull("meta")?null:data.getJSONObject("meta").toString();
        validateMeta(meta);
        row.put("meta",meta);
        return row;
    }

    String add(JSONObject data) throws JSONException {
        ContentValues row=fields(data);
        String id=UUID.randomUUID().toString();
        row.put("id",id);
        getWritableDatabase().insertOrThrow("orders",null,row);
        return id;
    }

    void update(String id,JSONObject data) throws JSONException {
        JSONObject before=data.optJSONObject("expected");
        StringBuilder where=new StringBuilder("id=?");
        java.util.List<String> args=new java.util.ArrayList<>();
        args.add(id);
        if(before!=null){
            where.append(" AND day=?");args.add(before.getString("day"));
            for(String key:KEYS){
                where.append(" AND ").append(key);
                if(before.isNull(key))where.append(" IS NULL");
                else {where.append("=?");args.add(String.valueOf(units(before,key)));}
            }
        }
        if(getWritableDatabase().update("orders",fields(data),where.toString(),args.toArray(new String[0]))!=1)
            throw new IllegalStateException();
    }

    void delete(String id){
        if(getWritableDatabase().delete("orders","id=?",new String[]{id})!=1)
            throw new IllegalStateException();
    }

    Long dayCents(String day){
        try(Cursor c=getReadableDatabase().rawQuery("SELECT sum(cents) FROM orders WHERE day=?",new String[]{date(day)})){
            return c.moveToFirst()&&!c.isNull(0)?c.getLong(0):null;
        }
    }

    JSONArray daily(String from,String to) throws JSONException {
        JSONArray result=new JSONArray();
        try(Cursor c=getReadableDatabase().rawQuery(
                "SELECT day,count(*),sum(cents),sum(meters) FROM orders WHERE day BETWEEN ? AND ? AND cents IS NOT NULL GROUP BY day ORDER BY day DESC",
                new String[]{date(from),date(to)})){
            while(c.moveToNext())result.put(new JSONObject().put("day",c.getString(0))
                .put("count",c.getLong(1)).put("cents",c.getLong(2)).put("meters",c.isNull(3)?JSONObject.NULL:c.getLong(3)));
        }
        return result;
    }

    JSONArray range(String from,String to) throws JSONException {
        return range(from,to,-1);
    }

    JSONArray range(String from,String to,int page) throws JSONException {
        String limit=page<0?"":" LIMIT 50 OFFSET "+(50L*page);
        JSONArray result=new JSONArray();
        try(Cursor c=getReadableDatabase().rawQuery(
                "SELECT id,day,cents,meters,estimateCents,estimateMeters,meta FROM orders WHERE day BETWEEN ? AND ? "+(page<0?"":"AND cents IS NOT NULL ")+"ORDER BY day DESC,rowid DESC"+limit,
                new String[]{date(from),date(to)})){
            while(c.moveToNext()){
                JSONObject row=new JSONObject().put("id",c.getString(0)).put("day",c.getString(1));
                for(int i=0;i<KEYS.length;i++)row.put(KEYS[i],c.isNull(i+2)?JSONObject.NULL:c.getInt(i+2));
                result.put(row.put("meta",c.isNull(6)?new JSONObject():new JSONObject(c.getString(6))));
            }
        }
        return result;
    }
}
