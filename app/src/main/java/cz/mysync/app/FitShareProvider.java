package cz.mysync.app;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

/** Temporary read-only content URI, granted only by Android's share chooser. */
public final class FitShareProvider extends ContentProvider {
    static final String AUTHORITY="cz.mysync.app.fitshare";
    static boolean purge(Context context,boolean all){
        File dir=new File(context.getCacheDir(),"fit-share");
        File[] files=dir.listFiles();if(files==null)return !dir.exists();
        boolean ok=true;
        for(File f:files){
            if(!f.isFile()){ok=false;continue;}
            if(all||f.lastModified()<System.currentTimeMillis()-86400000L){
                Uri uri=Uri.parse("content://"+AUTHORITY+"/share/"+Uri.encode(f.getName()));
                try{context.revokeUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception e){ok=false;}
                if(!f.delete()&&f.exists())ok=false;
            }
        }
        return ok;
    }
    @Override public boolean onCreate(){return true;}
    private File locate(Uri uri)throws FileNotFoundException{
        String name=uri.getLastPathSegment();
        if(uri.getPathSegments().size()!=2||!uri.getPathSegments().get(0).equals("share")||name==null||!name.matches("[A-Za-z0-9._-]{1,160}\\.fit"))throw new FileNotFoundException();
        try{
            File dir=new File(getContext().getCacheDir(),"fit-share").getCanonicalFile();
            File f=new File(dir,name).getCanonicalFile();
            if(!dir.equals(f.getParentFile())||!f.isFile())throw new FileNotFoundException();
            return f;
        }catch(IOException e){throw new FileNotFoundException();}
    }
    @Override public String getType(Uri uri){return "application/octet-stream";}
    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String sort){
        try{
            File f=locate(uri);String[] cols=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;
            MatrixCursor c=new MatrixCursor(cols);Object[] row=new Object[cols.length];
            for(int i=0;i<cols.length;i++)row[i]=cols[i].equals(OpenableColumns.DISPLAY_NAME)?f.getName():cols[i].equals(OpenableColumns.SIZE)?f.length():null;
            c.addRow(row);return c;
        }catch(FileNotFoundException e){return null;}
    }
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        if(!"r".equals(mode))throw new FileNotFoundException("Pouze pro čtení");
        return ParcelFileDescriptor.open(locate(uri),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Uri insert(Uri uri,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int update(Uri uri,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    @Override public int delete(Uri uri,String s,String[] a){throw new UnsupportedOperationException();}
}
