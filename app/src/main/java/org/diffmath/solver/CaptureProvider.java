package org.diffmath.solver;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;

public final class CaptureProvider extends ContentProvider {
    static final Uri PHOTO = Uri.parse("content://org.diffmath.solver.capture/photo.jpg");

    private File photo(Uri uri) {
        if (!PHOTO.equals(uri)) throw new IllegalArgumentException("Недопустимый адрес снимка");
        return new File(getContext().getCacheDir(), "photo.jpg");
    }

    @Override public boolean onCreate() { return true; }

    @Override public String getType(Uri uri) {
        photo(uri);
        return "image/jpeg";
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File file = photo(uri);
        switch (mode) {
            case "r": case "w": case "wt": case "rw": case "rwt":
                return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode));
            default: throw new FileNotFoundException("Недопустимый режим");
        }
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection,
                                  String[] args, String order) {
        File file = photo(uri);
        if (projection == null) projection = new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor cursor = new MatrixCursor(projection, 1);
        MatrixCursor.RowBuilder row = cursor.newRow();
        for (String column : projection) {
            if (OpenableColumns.DISPLAY_NAME.equals(column)) row.add(file.getName());
            else if (OpenableColumns.SIZE.equals(column)) row.add(file.length());
            else row.add(null);
        }
        return cursor;
    }

    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String where, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String where, String[] args) { throw new UnsupportedOperationException(); }
}
