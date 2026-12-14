package com.xauusdpro99;
import android.content.ContentResolver;
import android.content.Intent;
import android.net.Uri;
import android.database.sqlite.SQLiteDatabase;
import java.io.*;

/** Storage Access Framework adapter. Invoke import on a worker thread. */
public final class LocalHistoryDocument {
    private LocalHistoryDocument() {}
    public static Intent picker() {
        return new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
    }
    public static int importSelected(ContentResolver resolver,Uri uri,SQLiteDatabase db,
            String source,int seconds,long closedBefore) throws IOException {
        if(uri==null || !"content".equals(uri.getScheme())) throw new IOException("Expected selected content URI");
        try(InputStream input=resolver.openInputStream(uri)) {
            if(input==null) throw new IOException("Cannot open selected document");
            return LocalHistoryImport.importFile(db,input,source,seconds,closedBefore);
        }
    }
}
