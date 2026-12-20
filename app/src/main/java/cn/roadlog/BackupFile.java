package cn.roadlog;

import java.io.*;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** Stable logical rows, no SQLite pages, SQL, file paths, service state or media. */
final class BackupFile {
    static final String MAGIC="RoadLog/4";
    // Uppercase fields are required, lowercase fields are nullable. Long, double, string.
    enum Table {
        TRIPS("id,started,updated,last,elapsed,meters,count,gaps,options","SLLlLDLLS"),
        POINTS("trip,seq,lat,lon,t,v,a,h,cut,screenOff,saver,battery,plugged,temp,verticalAccuracy,bearing,turnProfile","SLDDLdddsllllldds"),
        SESSIONS("trip,initial,since,firstMs,durationMs,tailMs,outcome","SLLlllS");
        final String columns,types;
        Table(String columns,String types){this.columns=columns;this.types=types;}
    }
    interface Consumer {void row(Table table,Object[] values)throws IOException;}
    interface Producer {void send(Consumer out)throws IOException;}
    private static final Table[] TABLES=Table.values();
    private static final int MAX_ROWS=10_000_000;
    private static void check(boolean ok)throws IOException{if(!ok)throw new IOException("BACKUP_FORMAT");}
    private static String bounded(Table table,int column,String text)throws IOException{
        // Only trip options may contain the per-theme styles. Keep the other fields bounded as before.
        check(text.length()<=(table==Table.TRIPS&&column==8?16384:1024));return text;
    }
    static void write(OutputStream stream,long created,Producer producer)throws IOException{
        try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(stream,65536)))){
            out.writeUTF(MAGIC);out.writeLong(created);
            int[] count={0};
            producer.send((table,row)->{
                check(++count[0]<=MAX_ROWS&&row.length==table.types.length());
                out.writeByte(table.ordinal()+1);
                for(int i=0;i<row.length;i++){
                    char type=table.types.charAt(i);
                    Object value=row[i];
                    if(Character.isLowerCase(type)){
                        out.writeBoolean(value!=null);
                        if(value==null)continue;
                    }
                    check(value!=null);
                    switch(Character.toUpperCase(type)){
                        case 'S':out.writeUTF(bounded(table,i,(String)value));break;
                        case 'D':double v=((Number)value).doubleValue();check(Double.isFinite(v));out.writeDouble(v);break;
                        case 'L':out.writeLong(((Number)value).longValue());break;
                        default:throw new IOException();
                    }
                }
            });
            out.writeByte(0);out.writeInt(count[0]);
        }
    }
    // Full editions append an optional fourth record type. Skip its bytes in place,
    // without allocating strings, passing rows to SQLite or copying them to future exports.
    private static void skipExtra(DataInputStream in,int version)throws IOException{
        String layout=version<3?"SSLL":"SSlllls";
        for(int i=0;i<layout.length();i++){
            char type=layout.charAt(i);
            if(Character.isLowerCase(type)){
                int present=in.readUnsignedByte();
                check(present<=1);
                if(present==0)continue;
            }
            if(type=='L'||type=='l')in.readLong();
            else{
                int size=in.readUnsignedShort();
                check(size<=3072&&in.skipBytes(size)==size);
            }
        }
    }
    static long read(InputStream stream,Consumer consumer)throws IOException{
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new GZIPInputStream(stream,65536)))){
            String header=in.readUTF();
            int version="RoadLog/1".equals(header)?1:"RoadLog/2".equals(header)?2:"RoadLog/3".equals(header)?3:MAGIC.equals(header)?4:0;
            check(version>0);
            long created=in.readLong();
            int count=0,last=0;
            while(true){
                int tag=in.readUnsignedByte();
                if(tag==0)break;
                check(tag<=4&&tag>=last&&++count<=MAX_ROWS);
                last=tag;
                if(tag==4){skipExtra(in,version);continue;}
                Table table=TABLES[tag-1];
                Object[] row=new Object[table.types.length()];
                String types=table.types;
                int fields=table==Table.POINTS&&version<4?(version==1?14:15):types.length();
                for(int i=0;i<fields;i++){
                    char type=types.charAt(i);
                    if(Character.isLowerCase(type)){
                        int present=in.readUnsignedByte();check(present<=1);
                        if(present==0)continue;
                    }
                    switch(Character.toUpperCase(type)){
                        case 'S':row[i]=bounded(table,i,in.readUTF());break;
                        case 'D':double v=in.readDouble();check(Double.isFinite(v));row[i]=v;break;
                        case 'L':row[i]=in.readLong();break;
                        default:throw new IOException();
                    }
                }
                consumer.row(table,row);
            }
            // Reading to EOF verifies the compressed stream's checksum and length.
            check(in.readInt()==count&&in.read()==-1);
            return created;
        }
    }
}
