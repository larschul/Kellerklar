// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;

/** Single temporary JPEG, exposed only via Android's per-URI camera grant. */
public final class CameraFileProvider extends ContentProvider {
    static final String SUFFIX=".camera";
    static final String NAME="capture.jpg";
    static final String SHARE="label-share.jpg";
    static Uri uri(String packageName) {
        return Uri.parse("content://"+packageName+SUFFIX+"/"+NAME);
    }
    static Uri shareUri(String packageName){return Uri.parse("content://"+packageName+SUFFIX+"/"+SHARE);}
    private File file(Uri uri) {
        String packageName=getContext().getPackageName();
        if(uri.equals(uri(packageName)))return new File(getContext().getCacheDir(),NAME);
        if(uri.equals(shareUri(packageName)))return new File(getContext().getCacheDir(),SHARE);
        throw new SecurityException("Ungültiger Fotopfad.");
    }
    @Override public boolean onCreate(){return true;}
    @Override public String getType(Uri uri){file(uri);return "image/jpeg";}
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        if(uri.equals(shareUri(getContext().getPackageName()))&&!"r".equals(mode))throw new SecurityException("Etikettenfreigabe ist nur lesbar.");
        return ParcelFileDescriptor.open(file(uri),ParcelFileDescriptor.parseMode(mode));
    }
    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String sort){
        File f=file(uri);
        String[] cols=projection!=null?projection:new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
        MatrixCursor c=new MatrixCursor(cols);
        Object[] row=new Object[cols.length];
        for(int i=0;i<cols.length;i++) {
            if(OpenableColumns.DISPLAY_NAME.equals(cols[i]))row[i]=f.getName();
            else if(OpenableColumns.SIZE.equals(cols[i]))row[i]=f.length();
        }
        c.addRow(row); return c;
    }
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}

