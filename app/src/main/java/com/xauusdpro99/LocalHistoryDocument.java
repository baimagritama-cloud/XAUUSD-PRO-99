package com.xauusdpro99;
import android.content.ContentResolver;
import android.content.Intent;
import android.net.Uri;
import android.database.sqlite.SQLiteDatabase;
import java.io.*;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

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
    /** One user-selected ZIP containing the 14 original gzip JSON archives.
     * Only isolated candidate staging is written; native BiQuote is untouched.
     * Reject unknown entries, duplicates and incomplete bundles.
     */
    public static int importBundle(ContentResolver resolver, Uri uri, SQLiteDatabase db,
            String source, long closedBefore) throws IOException {
        if(uri==null || !"content".equals(uri.getScheme())) throw new IOException("Expected selected content URI");
        try(InputStream raw=resolver.openInputStream(uri)) {
            if(raw==null) throw new IOException("Cannot open ZIP");
            return importBundleStream(raw,db,source,closedBefore);
        }
    }
    /** Same strict transaction for internally staged, verified archives. */
    static int importBundleStream(InputStream raw, SQLiteDatabase db, String source, long closedBefore) throws IOException {
        Set<String> names=new HashSet<>();
        Set<Integer> frames=new HashSet<>();
        int total=0;
        db.beginTransaction();
        try {
            try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(raw))) {
                ZipEntry entry;
                while((entry=zip.getNextEntry())!=null) {
                    String name=entry.getName();
                    if(entry.isDirectory() || "candidate-manifest.json".equals(name)) {
                        zip.closeEntry(); continue;
                    }
                    if(!name.matches("(60|300|900|3600|14400|86400)-[0-9]{4}\\.json\\.gz")
                            || !names.add(name)) throw new IOException("Unexpected or duplicate ZIP entry: "+name);
                    int seconds=Integer.parseInt(name.substring(0,name.indexOf('-')));
                    // Buffer one compressed ZIP member (bounded) so GZIP read-ahead
                    // cannot consume bytes belonging to the next ZIP entry.
                    ByteArrayOutputStream buffer=new ByteArrayOutputStream();
                    byte[] chunk=new byte[16384]; int read;
                    while((read=zip.read(chunk))!=-1) {
                        if(buffer.size()+read>16*1024*1024) throw new IOException("ZIP member too large");
                        buffer.write(chunk,0,read);
                    }
                    total+=LocalHistoryImport.importFile(db,
                        new ByteArrayInputStream(buffer.toByteArray()),source,seconds,closedBefore);
                    frames.add(seconds);
                    zip.closeEntry();
                }
            }
            if(names.size()!=14 || frames.size()!=6) throw new IOException("Incomplete 14-archive bundle");
            db.setTransactionSuccessful();
            return total;
        } finally {
            db.endTransaction();
        }
    }
}

