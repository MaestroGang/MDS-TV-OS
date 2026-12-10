package it.mds.tvos;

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

/**
 * Read-only, app-private APK provider used to pass a downloaded OTA package
 * to Android's package installer without exposing file:// URIs.
 * Compatible with Android 4.4 (API 19).
 */
public final class UpdateInstallProvider extends ContentProvider {
    @Override public boolean onCreate() { return true; }

    private File resolve(Uri uri) throws FileNotFoundException {
        String name = uri == null ? null : uri.getLastPathSegment();
        if (name == null || !"MDS-TV-OS-update.apk".equals(name)) {
            throw new FileNotFoundException("Invalid update package path");
        }
        File base = getContext().getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS);
        if (base == null) base = getContext().getFilesDir();
        File file = new File(base, name);
        try {
            String basePath = base.getCanonicalPath() + File.separator;
            if (!file.getCanonicalPath().startsWith(basePath) || !file.isFile()) {
                throw new FileNotFoundException("Update package not found");
            }
        } catch (IOException error) {
            throw new FileNotFoundException("Unable to resolve update package");
        }
        return file;
    }

    @Override public String getType(Uri uri) {
        return "application/vnd.android.package-archive";
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection,
                                  String[] selectionArgs, String sortOrder) {
        try {
            File file = resolve(uri);
            String[] allowed = new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
            String[] columns;
            if (projection == null || projection.length == 0) {
                columns = allowed;
            } else {
                java.util.ArrayList<String> selected = new java.util.ArrayList<String>();
                for (String requested : projection) {
                    if (OpenableColumns.DISPLAY_NAME.equals(requested) || OpenableColumns.SIZE.equals(requested)) {
                        selected.add(requested);
                    }
                }
                columns = selected.toArray(new String[selected.size()]);
            }
            MatrixCursor cursor = new MatrixCursor(columns);
            Object[] row = new Object[columns.length];
            for (int i = 0; i < columns.length; i++) {
                if (OpenableColumns.DISPLAY_NAME.equals(columns[i])) row[i] = file.getName();
                else if (OpenableColumns.SIZE.equals(columns[i])) row[i] = file.length();
            }
            cursor.addRow(row);
            return cursor;
        } catch (Exception error) {
            return null;
        }
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (mode == null || !mode.startsWith("r")) throw new FileNotFoundException("Read-only provider");
        return ParcelFileDescriptor.open(resolve(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { return 0; }
}
