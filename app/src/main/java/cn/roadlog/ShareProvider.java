package cn.roadlog;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;
import java.util.ArrayList;
import java.util.List;

/** Only completed movies and the explicit diagnostic preview may be sent to a chooser. */
public final class ShareProvider extends ContentProvider {
    @Override public boolean onCreate(){return true;}

    static Uri uriFor(Context context,File file){
        Uri uri=new Uri.Builder().scheme("content").authority(context.getPackageName()+".files")
            .appendPath(file.getParentFile().getName()).appendPath(file.getName()).build();
        if(!resolve(context,uri).equals(file) || !file.isFile())throw new IllegalArgumentException();
        return uri;
    }
    static File resolve(Context context,Uri uri){
        List<String> parts=uri.getPathSegments();
        if("content".equals(uri.getScheme()) && (context.getPackageName()+".files").equals(uri.getEncodedAuthority())
                && parts.size()==2 && uri.getQuery()==null && uri.getFragment()==null){
            String folder=parts.get(0),name=parts.get(1);
            if((folder.equals("movies")||folder.equals("copies")) && name.matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.mp4"))
                return new File(context.getFilesDir(),folder+"/"+name);
            if(folder.equals("dashcam") && name.matches("[0-9]{13}(-[0-9]+)?[.]mp4"))
                return new File(CameraRecorder.folder(context),name);
            if(folder.equals("diagnostics") && name.equals("诊断.json"))
                return new File(context.getCacheDir(),"diagnostics/诊断.json");
        }
        throw new IllegalArgumentException("无效的分享文件");
    }

    @Override public ParcelFileDescriptor openFile(Uri uri,String mode) throws FileNotFoundException {
        if(!"r".equals(mode))throw new FileNotFoundException("只读");
        return ParcelFileDescriptor.open(resolve(getContext(),uri),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public String getType(Uri uri){
        return resolve(getContext(),uri).getName().endsWith(".mp4")?"video/mp4":"application/json";
    }
    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String order){
        File file=resolve(getContext(),uri);
        if(projection==null)projection=new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
        ArrayList<String> columns=new ArrayList<>();
        ArrayList<Object> values=new ArrayList<>();
        for(String column:projection){
            if(OpenableColumns.DISPLAY_NAME.equals(column))values.add(file.getName());
            else if(OpenableColumns.SIZE.equals(column))values.add(file.length());
            else continue;
            columns.add(column);
        }
        MatrixCursor cursor=new MatrixCursor(columns.toArray(new String[0]));
        if(file.isFile())cursor.addRow(values);
        return cursor;
    }
    @Override public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException();}
    @Override public int delete(Uri uri,String selection,String[] args){throw new UnsupportedOperationException();}
    @Override public int update(Uri uri,ContentValues values,String selection,String[] args){throw new UnsupportedOperationException();}
}
