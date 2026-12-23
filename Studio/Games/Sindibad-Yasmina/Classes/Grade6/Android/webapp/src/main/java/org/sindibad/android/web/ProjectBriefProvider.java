package org.sindibad.android.web;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.os.ParcelFileDescriptor;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.io.IOException;

/** Gives the system PDF viewer read-only access to the one public document linked in About. */
public final class ProjectBriefProvider extends ContentProvider {
    static final Uri URI = Uri.parse("content://org.sindibad.android.web.brief/original-project-brief.pdf");

    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri uri) { return URI.equals(uri) ? "application/pdf" : null; }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!URI.equals(uri) || !"r".equals(mode) || getContext() == null) throw new FileNotFoundException();
        File temp = null;
        try (InputStream source = getContext().getAssets().open(BundleRoutes.BRIEF)) {
            // PDF readers often need a seekable whole-file descriptor, not an offset into the APK.
            temp = File.createTempFile("project-brief-", ".pdf", getContext().getCacheDir());
            Files.copy(source, temp.toPath(), StandardCopyOption.REPLACE_EXISTING);
            return ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY);
        } catch (IOException cause) {
            FileNotFoundException failure = new FileNotFoundException("Project brief missing");
            failure.initCause(cause);
            throw failure;
        } finally {
            if (temp != null) temp.delete(); // The open file descriptor remains readable.
        }
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
        if (!URI.equals(uri) || getContext() == null) return null;
        String[] columns = projection == null ? new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE} : projection;
        MatrixCursor result = new MatrixCursor(columns);
        try (AssetFileDescriptor descriptor = getContext().getAssets().openFd(BundleRoutes.BRIEF)) {
            Object[] row = new Object[columns.length];
            for (int i = 0; i < columns.length; i++) {
                if (OpenableColumns.DISPLAY_NAME.equals(columns[i])) row[i] = uri.getLastPathSegment();
                if (OpenableColumns.SIZE.equals(columns[i])) row[i] = descriptor.getLength();
            }
            result.addRow(row);
        } catch (IOException missing) {
            // Report no row if the bundled document could not be opened.
        }
        return result;
    }

    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String where, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String where, String[] args) { throw new UnsupportedOperationException(); }
}
