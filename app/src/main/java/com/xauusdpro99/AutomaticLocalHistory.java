package com.xauusdpro99;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.provider.DocumentsContract;
import java.io.*;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

/** Explicitly authorized, device-local seed. Never downloads, writes native candles, or marks LIVE. */
public final class AutomaticLocalHistory {
    private AutomaticLocalHistory() {}
    static final String SOURCE="EVTradeLabs-local";
    static final String VERIFIED_SHA="decfa55320a6afed2397abe2c4bc3ab3f7a6316d10a7376397720c8de733f1a9";
    static final int VERIFIED_SOURCE_ROWS=497479;
    static final String PREFS="candidate_history_auto";
    static final String TREE="tree_uri";
    static final String BUNDLED_ASSET="personal-history/xauusd-14-verified.zip";
    private static final long MAX_ZIP=20L*1024*1024;
    private static final String COLS="source,seconds,ts,o,h,l,c,ao,ah,al,ac";

    static Intent folderPicker() {
        return new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
    }
    static boolean isOldArchiveName(String name) {
        return name!=null && name.matches("HISTORI-XAUUSD-14-FILE-ANDROID(?: ?\\([0-9]+\\))?\\.zip");
    }
    static final class Result {
        final int rawRows, stagedRows;
        final boolean alreadyStored;
        Result(int rawRows,int stagedRows,boolean alreadyStored) {
            this.rawRows=rawRows;this.stagedRows=stagedRows;this.alreadyStored=alreadyStored;
        }
        String message() {
            return (alreadyStored?"Histori otomatis sudah tersimpan: ":"Histori otomatis berhasil dimuat: ")
                +rawRows+" candle sumber; "+stagedRows+" kandidat termasuk agregasi. Bukan LIVE; BiQuote tetap";
        }
    }
    private static boolean tableExists(SQLiteDatabase db,String name) {
        try(Cursor c=db.rawQuery("SELECT 1 FROM sqlite_master WHERE type='table' AND name=?",new String[]{name})) {
            return c.moveToFirst();
        }
    }
    static Result priorReceipt(SQLiteDatabase db,String digest,int expected) {
        if(!tableExists(db,"local_history_auto_receipt")||!tableExists(db,"local_history_candidate")) return null;
        try(Cursor c=db.rawQuery("SELECT raw_rows, staged_rows FROM local_history_auto_receipt WHERE sha=? AND source=?",
                new String[]{digest,SOURCE})) {
            if(!c.moveToFirst()||c.getInt(0)!=expected||c.getInt(1)<expected)return null;
            int staged=c.getInt(1);
            // Receipt and candidate rows are committed together. If storage was cleared, do not skip.
            try(Cursor n=db.rawQuery("SELECT count(*) FROM local_history_candidate WHERE source=?",new String[]{SOURCE})) {
                if(n.moveToFirst() && n.getLong(0)>=staged) return new Result(expected,staged,true);
            }
        }
        return null;
    }
    private static String shaAndCopy(InputStream in,File file) throws IOException {
        try {
            MessageDigest sha=MessageDigest.getInstance("SHA-256");
            try(OutputStream out=new BufferedOutputStream(new FileOutputStream(file))) {
                byte[] bytes=new byte[32768];int n;long count=0;
                while((n=in.read(bytes))!=-1) {
                    count+=n;
                    if(count>MAX_ZIP)throw new IOException("Archive exceeds size limit");
                    sha.update(bytes,0,n);out.write(bytes,0,n);
                }
            }
            return hex(sha.digest());
        }catch(java.security.NoSuchAlgorithmException impossible){throw new IOException(impossible);}
    }
    private static String hex(byte[] bytes) {
        StringBuilder out=new StringBuilder(64);
        for(byte b:bytes)out.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
        return out.toString();
    }
    static String archiveDigest(File file)throws IOException {
        try(InputStream in=new BufferedInputStream(new FileInputStream(file))){
            MessageDigest sha=MessageDigest.getInstance("SHA-256");
            byte[] bytes=new byte[32768];int n;long count=0;
            while((n=in.read(bytes))!=-1){
                count+=n;if(count>MAX_ZIP)throw new IOException("Archive exceeds size limit");
                sha.update(bytes,0,n);
            }
            return hex(sha.digest());
        }catch(java.security.NoSuchAlgorithmException impossible){throw new IOException(impossible);}
    }
    static Result importAuthorizedFolder(Context context,Uri tree) throws IOException {
        if(tree==null || !"content".equals(tree.getScheme()) || !DocumentsContract.isTreeUri(tree))
            throw new IOException("Pilih folder Android yang sah");
        try(SQLiteDatabase db=context.openOrCreateDatabase("local_history_staging.db",Context.MODE_PRIVATE,null)) {
            Result existing=priorReceipt(db,VERIFIED_SHA,VERIFIED_SOURCE_ROWS);
            if(existing!=null)return existing;
            ContentResolver resolver=context.getContentResolver();
            Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
            List<Uri> candidates=new ArrayList<>();
            String[] columns={DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE};
            try(Cursor cursor=resolver.query(children,columns,null,null,null)) {
                if(cursor==null)throw new IOException("Folder tidak tersedia");
                int seen=0;
                while(cursor.moveToNext()){
                    if(++seen>2048)throw new IOException("Gunakan folder khusus histori");
                    if(isOldArchiveName(cursor.getString(1)) &&
                      !DocumentsContract.Document.MIME_TYPE_DIR.equals(cursor.getString(2))) {
                        if(candidates.size()>=8)throw new IOException("Terlalu banyak salinan ZIP");
                        candidates.add(DocumentsContract.buildDocumentUriUsingTree(tree,cursor.getString(0)));
                    }
                }
            }
            if(candidates.isEmpty())throw new IOException("ZIP histori lama belum ada di folder pilihan");
            File zip=File.createTempFile("history-verified-", ".zip",context.getCacheDir());
            try {
                for(Uri candidate:candidates) {
                    try(InputStream in=resolver.openInputStream(candidate)){
                        if(in==null)continue;
                        if(!VERIFIED_SHA.equals(shaAndCopy(in,zip)))continue;
                    }
                    return stageAndMerge(context.getCacheDir(),db,zip,VERIFIED_SHA,
                        VERIFIED_SOURCE_ROWS,System.currentTimeMillis()/1000L);
                }
                throw new IOException("ZIP tidak sama dengan arsip lama yang sudah diperiksa");
            }finally{zip.delete();}
        }
    }
    /** Public/CI builds intentionally do not carry this optional private asset. */
    static boolean hasBundledArchive(Context context) {
        try {
            String[] entries=context.getAssets().list("personal-history");
            if(entries!=null)for(String entry:entries)
                if("xauusd-14-verified.zip".equals(entry))return true;
        }catch(IOException ignored){}
        return false;
    }
    static Result importBundledAsset(Context context) throws IOException {
        try(SQLiteDatabase db=context.openOrCreateDatabase("local_history_staging.db",Context.MODE_PRIVATE,null)) {
            Result prior=priorReceipt(db,VERIFIED_SHA,VERIFIED_SOURCE_ROWS);
            if(prior!=null)return prior;
            try(InputStream in=context.getAssets().open(BUNDLED_ASSET)) {
                return stageBundledStream(context.getCacheDir(),db,in,VERIFIED_SHA,
                    VERIFIED_SOURCE_ROWS,System.currentTimeMillis()/1000L);
            }
        }
    }
    /** Same exact-byte, row-count, candidate-only transaction as the local SAF import. */
    static Result stageBundledStream(File cache,SQLiteDatabase db,InputStream in,
            String digest,int expectedRaw,long closedBefore) throws IOException {
        Result prior=priorReceipt(db,digest,expectedRaw);
        if(prior!=null)return prior;
        File zip=File.createTempFile("history-bundled-", ".zip",cache);
        try {
            if(!digest.equals(shaAndCopy(in,zip)))throw new IOException("Bundled archive digest mismatch");
            return stageAndMerge(cache,db,zip,digest,expectedRaw,closedBefore);
        }finally{zip.delete();}
    }
    /** Testable transaction from an already verified, private local ZIP. */
    static Result stageAndMerge(File cache,SQLiteDatabase db,File zip,String digest,int expectedRaw,long closedBefore)
            throws IOException {
        Result receipt=priorReceipt(db,digest,expectedRaw);
        if(receipt!=null)return receipt;
        if(!archiveDigest(zip).equals(digest))throw new IOException("Archive digest mismatch");
        File scratch=File.createTempFile("history-stage-", ".sqlite",cache);
        try {
            int raw;
            try(SQLiteDatabase isolated=SQLiteDatabase.openOrCreateDatabase(scratch,null);
                InputStream in=new BufferedInputStream(new FileInputStream(zip))) {
                raw=LocalHistoryDocument.importBundleStream(in,isolated,SOURCE,closedBefore);
                if(raw!=expectedRaw)throw new IOException("Unexpected source candle count");
            }
            return merge(db,scratch,digest,raw);
        }finally{SQLiteDatabase.deleteDatabase(scratch);}
    }
    /** Exact duplicates retained, conflicting prices reject all changes. No LIVE tables referenced. */
    private static Result merge(SQLiteDatabase db,File scratch,String digest,int raw) throws IOException {
        db.execSQL("ATTACH DATABASE ? AS candidate_seed",new Object[]{scratch.getCanonicalPath()});
        try {
            db.beginTransaction();
            try {
                LocalHistoryStaging.ensureTable(db);
                int staged;
                try(Cursor c=db.rawQuery("SELECT count(*) FROM candidate_seed.local_history_candidate WHERE source=?",new String[]{SOURCE})){
                    c.moveToFirst();staged=c.getInt(0);
                }
                if(staged<raw)throw new IOException("Incomplete staging");
                String join="p.source=s.source AND p.seconds=s.seconds AND p.ts=s.ts";
                String different="p.o<>s.o OR p.h<>s.h OR p.l<>s.l OR p.c<>s.c OR p.ao<>s.ao OR p.ah<>s.ah OR p.al<>s.al OR p.ac<>s.ac";
                try(Cursor c=db.rawQuery("SELECT 1 FROM candidate_seed.local_history_candidate s JOIN main.local_history_candidate p ON "
                    +join+" WHERE s.source=? AND ("+different+") LIMIT 1",new String[]{SOURCE})) {
                    if(c.moveToFirst())throw new IOException("Konflik histori kandidat; seluruh transaksi dibatalkan");
                }
                db.execSQL("INSERT OR IGNORE INTO main.local_history_candidate("+COLS+") SELECT "+COLS+
                    " FROM candidate_seed.local_history_candidate WHERE source=?",new Object[]{SOURCE});
                try(Cursor c=db.rawQuery("SELECT count(*) FROM candidate_seed.local_history_candidate s JOIN main.local_history_candidate p ON "
                    +join+" WHERE s.source=? AND NOT ("+different+")",new String[]{SOURCE})){
                    if(!c.moveToFirst()||c.getInt(0)!=staged)throw new IOException("Candidate readback mismatch");
                }
                db.execSQL("CREATE TABLE IF NOT EXISTS local_history_auto_receipt (sha TEXT NOT NULL, source TEXT NOT NULL, raw_rows INTEGER NOT NULL, staged_rows INTEGER NOT NULL, imported_at INTEGER NOT NULL, PRIMARY KEY(sha,source))");
                db.execSQL("INSERT OR REPLACE INTO local_history_auto_receipt(sha,source,raw_rows,staged_rows,imported_at) VALUES(?,?,?,?,?)",
                    new Object[]{digest,SOURCE,raw,staged,System.currentTimeMillis()});
                db.setTransactionSuccessful();
                return new Result(raw,staged,false);
            }finally{db.endTransaction();}
        }finally{db.execSQL("DETACH DATABASE candidate_seed");}
    }
}
