// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.UUID;

/** Create a complete private export before touching an external document provider. */
final class BackupExport {
    static final String DIR = "verified-exports";
    private static final long MAX_AGE = 24L * 60 * 60 * 1000;
    private static final int BUFFER = 64 * 1024;

    @FunctionalInterface interface WriterAction { int write(Writer writer) throws Exception; }

    static final class Prepared {
        final File file;
        final int records;
        final long bytes;
        private final byte[] digest;

        private Prepared(File file, int records, long bytes, byte[] digest) {
            this.file = file; this.records = records; this.bytes = bytes; this.digest = digest;
        }
        String mime() { return file.getName().endsWith(".json") ? "application/json" : "text/csv"; }

        /** Caller owns the destination stream; verify after it has been closed. */
        void copyTo(OutputStream destination) throws IOException {
            if(destination == null) throw new IOException("Zieldatei nicht beschreibbar.");
            if(file.length() != bytes) throw new IOException("Interne Exportdatei wurde verändert.");
            try(InputStream in = new BufferedInputStream(new FileInputStream(file))) {
                byte[] buffer = new byte[BUFFER];
                long copied = 0;
                for(int n; (n = in.read(buffer)) != -1;) {
                    destination.write(buffer, 0, n); copied += n;
                }
                destination.flush();
                if(copied != bytes) throw new IOException("Export unvollständig geschrieben.");
            }
        }

        /** A successful provider write alone is insufficient: reject empty, truncated or changed files. */
        void verify(InputStream destination) throws IOException {
            if(destination == null) throw new IOException("Gespeicherte Datei nicht lesbar.");
            Fingerprint result = fingerprint(destination);
            if(result.bytes != bytes || !MessageDigest.isEqual(digest, result.hash))
                throw new IOException("Zieldatei unvollständig oder verändert (" + result.bytes + " statt " + bytes + " Byte).");
        }
    }

    private static final class Fingerprint {
        final long bytes; final byte[] hash;
        Fingerprint(long bytes, byte[] hash) { this.bytes = bytes; this.hash = hash; }
    }

    private static Fingerprint fingerprint(InputStream in) throws IOException {
        final MessageDigest md;
        try { md = MessageDigest.getInstance("SHA-256"); }
        catch(NoSuchAlgorithmException e) { throw new IOException("Integritätsprüfung nicht verfügbar.", e); }
        byte[] buffer = new byte[BUFFER];
        long bytes = 0;
        for(int n; (n = in.read(buffer)) != -1;) { md.update(buffer, 0, n); bytes += n; }
        return new Fingerprint(bytes, md.digest());
    }

    static boolean validName(String name) {
        return name != null && name.matches("Kellerklar-[0-9]{8}-[0-9]{6}-[0-9a-f]{32}\\.(json|csv)");
    }

    static File sharedFile(File cache, String name) throws IOException {
        if(!validName(name)) throw new IOException("Ungültiger Exportname.");
        File directory = new File(cache, DIR).getCanonicalFile();
        File file = new File(directory, name).getCanonicalFile();
        if(!directory.equals(file.getParentFile()) || !file.isFile() || file.length() == 0)
            throw new IOException("Exportdatei nicht verfügbar.");
        return file;
    }

    static Prepared prepare(File cache, boolean json, WriterAction action) throws Exception {
        File directory = new File(cache, DIR);
        if(!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Exportordner nicht verfügbar.");
        File[] old = directory.listFiles();
        long cutoff = System.currentTimeMillis() - MAX_AGE;
        if(old != null) for(File file : old)
            if(validName(file.getName()) && file.lastModified() < cutoff) file.delete();
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date());
        File file = new File(directory, "Kellerklar-" + stamp + "-" + UUID.randomUUID().toString().replace("-", "") + (json ? ".json" : ".csv"));
        if(!file.createNewFile()) throw new IOException("Exportdatei konnte nicht angelegt werden.");
        boolean complete = false;
        try {
            final int records;
            try(FileOutputStream stream = new FileOutputStream(file);
                Writer writer = new BufferedWriter(new OutputStreamWriter(stream, StandardCharsets.UTF_8))) {
                records = action.write(writer);
                writer.flush();
                stream.getFD().sync();
            }
            Fingerprint actual;
            try(InputStream input = new BufferedInputStream(new FileInputStream(file))) { actual = fingerprint(input); }
            if(records < 0 || actual.bytes <= 0 || actual.bytes != file.length())
                throw new IOException("Interne Exportdatei leer oder unvollständig.");
            complete = true;
            return new Prepared(file, records, actual.bytes, actual.hash);
        } finally {
            if(!complete) file.delete();
        }
    }
}
