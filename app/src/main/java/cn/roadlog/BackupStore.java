package cn.roadlog;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.io.*;
import org.json.JSONException;
import org.json.JSONObject;

final class BackupStore {
    private static final String SAVED="state='saved' AND deleted IS NULL";
    private final Trips trips;
    private final Orders orders;
    BackupStore(Trips trips,Orders orders){this.trips=trips;this.orders=orders;}
    static JSONObject summary(SQLiteDatabase routes,SQLiteDatabase ledger)throws JSONException{
        JSONObject result=new JSONObject();
        try(Cursor c=routes.rawQuery("SELECT count(*),total(count),min(started),max(updated) FROM trips WHERE "+SAVED,null)){
            c.moveToFirst();
            result.put("trips",c.getLong(0)).put("points",c.getLong(1)).put("start",c.getLong(2)).put("end",c.getLong(3));
        }
        try(Cursor c=ledger.rawQuery("SELECT count(*),min(day),max(day) FROM orders",null)){
            c.moveToFirst();
            result.put("orders",c.getLong(0)).put("firstDay",c.getString(1)).put("lastDay",c.getString(2));
        }
        return result;
    }
    JSONObject summary()throws JSONException{
        return summary(trips.getReadableDatabase(),orders.getReadableDatabase());
    }
    private void rows(SQLiteDatabase db,BackupFile.Table table,String clause,BackupFile.Consumer sink)throws IOException{
        try(Cursor c=db.rawQuery("SELECT "+table.columns+" FROM "+clause,null)){
            Object[] row=new Object[c.getColumnCount()];
            while(c.moveToNext()){
                for(int i=0;i<row.length;i++){
                    if(c.isNull(i)){row[i]=null;continue;}
                    switch(Character.toUpperCase(table.types.charAt(i))){
                        case 'L':row[i]=c.getLong(i);break;
                        case 'D':row[i]=c.getDouble(i);break;
                        default:row[i]=c.getString(i);
                    }
                }
                sink.row(table,row);
            }
        }
    }
    void exportTo(OutputStream stream)throws IOException{
        SQLiteDatabase routes=trips.getReadableDatabase(),ledger=orders.getReadableDatabase();
        if(trips.recording()!=null)throw new IOException("BUSY");
        BackupFile.write(stream,System.currentTimeMillis(),sink->{
            String selected=" WHERE trip IN (SELECT id FROM trips WHERE "+SAVED+") ORDER BY trip,seq";
            rows(routes,BackupFile.Table.TRIPS,"trips WHERE "+SAVED+" ORDER BY id",sink);
            rows(routes,BackupFile.Table.POINTS,"points"+selected,sink);
            rows(routes,BackupFile.Table.SESSIONS,"fix_sessions"+selected,sink);
            rows(ledger,BackupFile.Table.ORDERS,"orders ORDER BY rowid",sink);
        });
    }
}
