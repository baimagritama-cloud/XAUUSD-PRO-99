package com.xauusdpro99.data.candle;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.DigestInputStream;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** Exact, bounded, versioned app-private BiQuote native closed-history snapshot format. */
final class NativeHistoryBackupCodec {
    private static final int MAGIC = 0x4241494d; // BAIM
    private static final int VERSION = 1;
    static final int MAX_ROWS = 500_000;
    static final long MAX_BYTES = 40L * 1024L * 1024L;
    static final String SQLITE_SOURCE = "BiQuote OHLC SQLite";

    interface RowSink { void accept(Candle candle) throws IOException; }
    interface RowSource { Candle next() throws IOException; }

    static final class Summary {
        final long capturedAt;
        final int rows;
        final byte[] checksum;
        Summary(long capturedAt, int rows, byte[] checksum) { this.capturedAt = capturedAt; this.rows = rows; this.checksum=checksum.clone(); }
    }

    static Summary write(OutputStream stream, long capturedAt, RowSource source) throws IOException {
        if (capturedAt <= 0) throw new IOException("Waktu cadangan tidak valid");
        MessageDigest sha = sha256();
        DigestOutputStream digest = new DigestOutputStream(stream, sha);
        DataOutputStream out = new DataOutputStream(digest);
        out.writeInt(MAGIC);
        out.writeInt(VERSION);
        out.writeLong(capturedAt);
        int count = 0;
        Candle previous = null;
        for (Candle c; (c = source.next()) != null;) {
            if (++count > MAX_ROWS) throw new IOException("Batas cadangan lokal terlampaui; cadangan lama dipertahankan");
            validate(c, capturedAt, previous);
            out.writeByte(c.timeframe.ordinal() + 1);
            out.writeLong(c.openTimeMs);
            out.writeDouble(c.open);
            out.writeDouble(c.high);
            out.writeDouble(c.low);
            out.writeDouble(c.close);
            out.writeDouble(c.volume);
            out.writeLong(c.tickVolume);
            out.writeLong(c.receivedAtMs);
            previous = c;
        }
        if (count == 0) throw new IOException("Histori kosong; cadangan lama dipertahankan");
        out.writeByte(0);
        out.writeInt(count);
        digest.on(false);
        byte[] checksum=sha.digest();
        out.write(checksum);
        out.flush();
        return new Summary(capturedAt, count, checksum);
    }

    /** Fully validates footer, chronology, provenance and row values; callers MUST roll back any sink effects if this throws. */
    static Summary read(InputStream stream, long now, RowSink sink) throws IOException {
        MessageDigest sha = sha256();
        DigestInputStream digest = new DigestInputStream(stream, sha);
        DataInputStream in = new DataInputStream(digest);
        if (in.readInt() != MAGIC || in.readInt() != VERSION) throw new IOException("Format cadangan tidak didukung");
        long capturedAt = in.readLong();
        if (capturedAt <= 0 || capturedAt > now) throw new IOException("Waktu cadangan tidak valid");
        CandleTimeframe[] frames = CandleTimeframe.values();
        int count = 0;
        Candle previous = null;
        for (int code; (code = in.readUnsignedByte()) != 0;) {
            if (code > frames.length || ++count > MAX_ROWS) throw new IOException("Kode atau batas baris cadangan tidak valid");
            Candle c = new Candle("XAUUSD", frames[code - 1], in.readLong(), in.readDouble(), in.readDouble(),
                    in.readDouble(), in.readDouble(), in.readDouble(), in.readLong(), false, SQLITE_SOURCE, in.readLong());
            validate(c, capturedAt, previous);
            if (sink != null) sink.accept(c);
            previous = c;
        }
        if (count == 0 || in.readInt() != count) throw new IOException("Jumlah baris cadangan tidak cocok");
        byte[] actual = sha.digest();
        digest.on(false);
        byte[] expected = new byte[actual.length];
        in.readFully(expected);
        if (!MessageDigest.isEqual(actual, expected) || in.read() != -1)
            throw new IOException("Checksum atau akhir cadangan tidak valid");
        return new Summary(capturedAt, count, actual);
    }

    private static void validate(Candle c, long capturedAt, Candle previous) throws IOException {
        if (c == null || c.timeframe == null || !c.timeframe.nativeSupported || c.isOpen
                || !SQLITE_SOURCE.equals(c.source) || !CandleEngine.isValid(c, capturedAt)
                || c.receivedAtMs < c.closeTimeMs() || c.receivedAtMs > capturedAt)
            throw new IOException("Baris bukan histori native tertutup yang valid");
        if (previous != null && (c.timeframe.ordinal() < previous.timeframe.ordinal()
                || (c.timeframe == previous.timeframe && c.openTimeMs <= previous.openTimeMs)))
            throw new IOException("Urutan atau kunci candle tidak valid");
    }

    private static MessageDigest sha256() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
}
