package cn.roadlog;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteStatement;
import java.io.*;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Scanner;
import java.util.regex.Pattern;
import org.json.JSONException;
import org.json.JSONObject;

/** Parse logical rows into a new private database. Never open a user-provided file as SQLite. */
final class BackupStage implements AutoCloseable {
    private static final Pattern ID=Pattern.compile("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}");
    private static final String[] TABLES={"trips","points","fix_sessions","orders"};
    private final Context context;
    private final File file;
    private final Trips trips;
    private final Orders orders;
    private long created;
    private byte[] reviewed;
    private byte[] selection(SQLiteDatabase db){
        try{
            java.security.MessageDigest digest=java.security.MessageDigest.getInstance("SHA-256");
            for(String table:new String[]{"pickedTrips","pickedOrders","similarOrders"}){
                digest.update((byte)0);
                try(Cursor c=db.rawQuery("SELECT id FROM "+table+" ORDER BY id",null)){
                    while(c.moveToNext())digest.update(c.getString(0).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
            }
            return digest.digest();
        }catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    private String previousTrip;
    private long previousTime,sequence;

    BackupStage(Context context,Trips trips,Orders orders)throws IOException{
        this.context=context;this.trips=trips;this.orders=orders;
        file=File.createTempFile("migration-",".db",context.getCacheDir());
    }
    @Override public void close(){SQLiteDatabase.deleteDatabase(file);}
    private static void require(boolean valid)throws IOException{
        if(!valid)throw new IOException("BACKUP_FORMAT");
    }
    private static final Pattern THEME=Pattern.compile(
        "city|night|paper|cyan|neon|hologram|blueprint|xhs|day|mini|toon|vintage|ink|terrain|terrainNight");
    private static void within(Object value,int min,int max)throws IOException{
        require(value instanceof Integer&&(Integer)value>=min&&(Integer)value<=max);
    }
    private static void style(JSONObject object,boolean root)throws JSONException,IOException{
        for(java.util.Iterator<String> it=object.keys();it.hasNext();){
            String key=it.next();
            Object v=object.get(key);
            switch(key){
                case "styleBook":
                    require(root&&v instanceof JSONObject);
                    JSONObject book=(JSONObject)v;
                    for(java.util.Iterator<String> ids=book.keys();ids.hasNext();){
                        String id=ids.next();
                        require(THEME.matcher(id).matches());
                        style(book.getJSONObject(id),false);
                    }
                    break;
                case "seconds":require(root&&(v.equals(15)||v.equals(30)||v.equals(60)||v.equals(90)));break;
                case "theme":require(root&&v instanceof String&&THEME.matcher((String)v).matches());break;
                case "dial":require(v instanceof String&&((String)v).matches("auto|dial|simple|grid|rose|sport|tape"));break;
                case "mapShape":require("circle".equals(v)||"square".equals(v));break;
                case "mapSize":case "dialSize":within(v,80,120);break;
                case "marker":require(v instanceof String&&((String)v).matches("car|arrow|dot"));break;
                case "range":require(v instanceof Number&&object.getDouble(key)>=0&&object.getDouble(key)<=1);break;
                case "color":case "background":case "water":case "roads":case "roof":
                    require(v instanceof String&&((String)v).matches("#[0-9A-Fa-f]{6}"));break;
                case "overview":case "combined":case "compass":case "forward":case "auto":case "labels":case "buildings":case "stats":case "showTitle":case "gpsBar":
                case "grid":case "gradient":case "flow":case "cards":case "stepper":case "summary":
                    require(v instanceof Boolean);break;
                case "relief":within(v,0,300);break;
                case "stroke":within(v,3,16);break;
                case "markerSize":within(v,50,200);break;
                case "roadWidth":within(v,25,250);break;
                case "buildingScale":within(v,0,200);break;
                case "turnOffset":within(v,0,25);break;
                case "pitch":within(v,0,60);break;
                case "opacity":case "dynamics":case "glow":case "grain":case "tilt":case "vignette":
                    within(v,0,100);break;
                case "title":case "subtitle":case "info":case "badge":case "via":
                case "stage0":case "stage1":case "stage2":case "stage3":case "stage4":
                    int max=key.startsWith("stage")?8:key.equals("badge")?12:
                        key.equals("title")||key.equals("subtitle")?14:16;
                    require(v instanceof String&&((String)v).length()<=max);break;
                default:throw new IOException("BACKUP_FORMAT");
            }
        }
    }
    static void options(String raw)throws IOException{
        try{style(new JSONObject(raw),true);}
        catch(JSONException e){throw new IOException("BACKUP_FORMAT");}
    }
    private void validate(BackupFile.Table table,Object[] r)throws IOException{
        switch(table){
            case TRIPS:
                require(ID.matcher((String)r[0]).matches()&&(long)r[4]>=0&&(double)r[5]>=0
                    &&(long)r[6]>=0&&(long)r[7]>=0&&(long)r[6]<=10000000&&(long)r[7]<=(long)r[6]);
                options((String)r[8]);break;
            case POINTS:
                if(!r[0].equals(previousTrip)){sequence=0;previousTime=Long.MIN_VALUE;previousTrip=(String)r[0];}
                require((long)r[1]==sequence++&&(long)r[4]>=previousTime);
                previousTime=(long)r[4];
                require(Math.abs((double)r[2])<=90&&Math.abs((double)r[3])<=180);
                require(r[14]==null||(double)r[14]>=0);
                require(r[15]==null||((double)r[15]>=0&&(double)r[15]<360));
                require(r[16]==null||(r[15]!=null&&r[8]==null&&GyroCourse.valid((String)r[16])));
                require(r[8]==null||((String)r[8]).matches("pause|crash|lost|segment|jump"));
                break;
            case SESSIONS:
                require(((String)r[6]).matches("pause|save|interrupted"));
                require((long)r[1]==0||(long)r[1]==1);
                for(int i=2;i<=5;i++)require(r[i]==null||(long)r[i]>=0);
                break;
            case ORDERS:
                Orders.validateMeta((String)r[6]);
                String date=(String)r[1];
                require(ID.matcher((String)r[0]).matches()&&date.length()==10&&LocalDate.parse(date).getYear()>=1000);
                break;
        }
    }
    private static SQLiteStatement insert(SQLiteDatabase db,BackupFile.Table table){
        String[] marks=new String[table.types.length()];
        Arrays.fill(marks,"?");
        boolean trip=table==BackupFile.Table.TRIPS;
        return db.compileStatement("INSERT INTO "+TABLES[table.ordinal()]+"("+table.columns+(trip?",state":"")+
            ") VALUES("+String.join(",",marks)+(trip?",'saved'":"")+")");
    }
    private void parse(SQLiteDatabase db,InputStream input)throws IOException{
        SQLiteStatement[] statements=new SQLiteStatement[TABLES.length];
        try{
            for(BackupFile.Table table:BackupFile.Table.values())statements[table.ordinal()]=insert(db,table);
            created=BackupFile.read(input,(table,row)->{
                validate(table,row);
                SQLiteStatement statement=statements[table.ordinal()];
                for(int i=0;i<row.length;i++){
                    Object v=row[i];
                    if(v==null)statement.bindNull(i+1);
                    else if(v instanceof Long)statement.bindLong(i+1,(long)v);
                    else if(v instanceof Double)statement.bindDouble(i+1,(double)v);
                    else statement.bindString(i+1,(String)v);
                }
                statement.executeInsert();
            });
        }finally{for(SQLiteStatement statement:statements)if(statement!=null)statement.close();}
        require(created>0&&created<253402300800000L);
        require(number(db,"SELECT count(*) FROM trips a WHERE a.count!=(SELECT count(*) FROM points p WHERE p.trip=a.id) "+
            "OR a.last IS NOT (SELECT t FROM points p WHERE p.trip=a.id ORDER BY seq DESC LIMIT 1)")==0);
    }
    void read(InputStream input)throws IOException{
        try(SQLiteDatabase db=SQLiteDatabase.openOrCreateDatabase(file,null)){
            db.setForeignKeyConstraintsEnabled(true);
            db.beginTransaction();
            try{
                trips.onCreate(db);orders.onCreate(db);
                parse(db,input);db.setTransactionSuccessful();
            }finally{db.endTransaction();}
        }
    }
    private long number(SQLiteDatabase db,String sql){
        try(Cursor c=db.rawQuery(sql,null)){
            if(!c.moveToFirst())throw new IllegalStateException();
            return c.getLong(0);
        }
    }
    private void script(SQLiteDatabase db,String asset)throws IOException{
        try(InputStream input=context.getAssets().open(asset);Scanner scanner=new Scanner(input,"UTF-8").useDelimiter(";")){
            while(scanner.hasNext()){
                String sql=scanner.next().trim();
                if(!sql.isEmpty())db.execSQL(sql);
            }
            if(scanner.ioException()!=null)throw scanner.ioException();
        }
    }
    private void attach(SQLiteDatabase db){
        db.setForeignKeyConstraintsEnabled(true);
        db.execSQL("ATTACH DATABASE ? AS routes",new Object[]{trips.getReadableDatabase().getPath()});
        db.execSQL("ATTACH DATABASE ? AS ledger",new Object[]{orders.getReadableDatabase().getPath()});
    }
    private JSONObject plan(SQLiteDatabase db)throws IOException,JSONException{
        script(db,"backup-plan.sql");
        JSONObject data=BackupStore.summary(db,db).put("created",created);
        long addTrips=number(db,"SELECT count(*) FROM pickedTrips");
        long addOrders=number(db,"SELECT count(*) FROM pickedOrders");
        long similar=number(db,"SELECT count(*) FROM similarOrders");
        return data.put("addTrips",addTrips).put("addOrders",addOrders).put("similar",similar)
            .put("skipTrips",data.getLong("trips")-addTrips)
            .put("skipOrders",data.getLong("orders")-addOrders-similar)
            .put("addPoints",number(db,"SELECT coalesce(sum(count),0) FROM main.trips WHERE id IN (SELECT id FROM pickedTrips)"));
    }
    JSONObject preview()throws IOException,JSONException{
        try(SQLiteDatabase db=SQLiteDatabase.openDatabase(file.getPath(),null,SQLiteDatabase.OPEN_READWRITE)){
            attach(db);
            JSONObject info=plan(db);
            reviewed=selection(db);
            return info;
        }
    }
    void restore(boolean includeSimilar)throws IOException,JSONException{
        try(SQLiteDatabase db=SQLiteDatabase.openDatabase(file.getPath(),null,SQLiteDatabase.OPEN_READWRITE)){
            attach(db);
            db.beginTransactionNonExclusive();
            try{
                plan(db);
                if(reviewed==null||!Arrays.equals(reviewed,selection(db)))throw new IOException("BACKUP_CHANGED");
                if(includeSimilar)db.execSQL("INSERT INTO pickedOrders SELECT id FROM similarOrders");
                script(db,"backup-restore.sql");
                db.setTransactionSuccessful();
            }finally{db.endTransaction();}
        }
    }
}
