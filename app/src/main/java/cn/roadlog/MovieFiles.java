package cn.roadlog;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;

/** Only atomically published MP4 files. A trip is not required to keep or find its movie. */
final class MovieFiles {
    static final class Item {
        final String id;
        final boolean copy;
        final long size,modified;
        Item(File file,boolean copy){
            id=file.getName().substring(0,36);
            this.copy=copy;size=file.length();modified=file.lastModified();
        }
    }
    static File resolve(File directory,String id){
        if(id==null||!id.matches("[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}"))
            throw new IllegalArgumentException();
        return new File(directory,id+".mp4");
    }
    private static void append(ArrayList<Item> rows,File directory,boolean copy){
        File[] files=directory.listFiles();
        if(files==null)return;
        for(File f:files){
            String name=f.getName();
            if(!name.endsWith(".mp4")||!f.isFile()||f.length()==0)continue;
            try{
                if(resolve(directory,name.substring(0,name.length()-4)).equals(f))rows.add(new Item(f,copy));
            }catch(IllegalArgumentException invalid){ /* ignore non-movie files */ }
        }
    }
    static ArrayList<Item> list(File originals,File copies){
        ArrayList<Item> rows=new ArrayList<>();
        append(rows,originals,false);append(rows,copies,true);
        rows.sort(Comparator.comparingLong((Item item)->item.modified).reversed());
        return rows;
    }
    static void clearParts(File directory){
        File[] parts=directory.listFiles((d,name)->name.endsWith(".part"));
        if(parts!=null)for(File file:parts)file.delete();
    }
}
