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
import java.io.IOException;

/** Only explicit, read-only grants for a completed private export; no database access. */
public final class BackupFileProvider extends ContentProvider {
    private static final String SUFFIX = ".exports";
    static Uri uri(String packageName, File file) {
        if(!BackupExport.validName(file.getName())) throw new IllegalArgumentException("Ungültiger Exportname.");
        return new Uri.Builder().scheme("content").authority(packageName + SUFFIX)
            .appendPath(file.getName()).build();
    }
    private File file(Uri uri) throws FileNotFoundException {
        if(!"content".equals(uri.getScheme()) ||
            !(getContext().getPackageName() + SUFFIX).equals(uri.getAuthority()) ||
            uri.getPathSegments().size() != 1 || uri.getQuery() != null || uri.getFragment() != null)
            throw new FileNotFoundException("Ungültiger Exportpfad.");
        try { return BackupExport.sharedFile(getContext().getCacheDir(), uri.getLastPathSegment()); }
        catch(IOException e) { throw new FileNotFoundException(e.getMessage()); }
    }
    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri uri) {
        try { return file(uri).getName().endsWith(".json") ? "application/json" : "text/csv"; }
        catch(FileNotFoundException e) { throw new IllegalArgumentException(e.getMessage()); }
    }
    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if(!"r".equals(mode)) throw new FileNotFoundException("Exportfreigabe ist nur lesbar.");
        return ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
        final File f;
        try { f = file(uri); }
        catch(FileNotFoundException e) { throw new IllegalArgumentException(e.getMessage()); }
        String[] cols = projection != null ? projection : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor cursor = new MatrixCursor(cols);
        Object[] row = new Object[cols.length];
        for(int i = 0; i < cols.length; i++) {
            if(OpenableColumns.DISPLAY_NAME.equals(cols[i])) row[i] = f.getName();
            else if(OpenableColumns.SIZE.equals(cols[i])) row[i] = f.length();
        }
        cursor.addRow(row);
        return cursor;
    }
    @Override public Uri insert(Uri u, ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri u, String s, String[] a) { throw new UnsupportedOperationException(); }
}
