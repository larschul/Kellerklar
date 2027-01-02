// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;

/** Executed without Android SDK: simulate providers losing, truncating or corrupting a write. */
public final class BackupExportTest {
    private static int checks;
    private static void check(boolean ok){checks++; if(!ok)throw new AssertionError("Check "+checks);}
    @FunctionalInterface private interface Action {void run() throws Exception;}
    private static void rejected(Action action) throws Exception {
        try {action.run();}catch(IOException expected){checks++; return;}throw new AssertionError("Expected IOException");
    }
    private static void clean(File file) {
        if(file.isDirectory()){File[] children=file.listFiles();if(children!=null)for(File child:children)clean(child);}
        file.delete();
    }
    public static void main(String[] args) throws Exception {
        File cache=Files.createTempDirectory("kk-backup-test").toFile();
        try{
            String json="{\"bottles\":[{\"name\":\"Cuvée\",\"photo\":\""+ "a".repeat(2*1024*1024)+"\"}]}";
            byte[] expected=json.getBytes(StandardCharsets.UTF_8);
            BackupExport.Prepared export=BackupExport.prepare(cache,true,w->{w.write(json);return 1;});
            check(export.records==1);check(export.bytes==expected.length);
            check(export.mime().equals("application/json"));check(BackupExport.validName(export.file.getName()));
            check(BackupExport.sharedFile(cache,export.file.getName()).equals(export.file.getCanonicalFile()));
            ByteArrayOutputStream destination=new ByteArrayOutputStream();
            export.copyTo(destination);check(Arrays.equals(destination.toByteArray(),expected));
            export.verify(new ByteArrayInputStream(destination.toByteArray()));checks++;
            // A provider that accepts writes but delivers a zero-byte file must never report success.
            OutputStream discard=OutputStream.nullOutputStream();export.copyTo(discard);
            rejected(()->export.verify(new ByteArrayInputStream(new byte[0])));
            rejected(()->export.verify(null));
            rejected(()->export.verify(new ByteArrayInputStream(Arrays.copyOf(expected,expected.length-1))));
            byte[] corrupt=expected.clone();corrupt[190]^=1;
            rejected(()->export.verify(new ByteArrayInputStream(corrupt)));
            rejected(()->export.verify(new ByteArrayInputStream(Arrays.copyOf(expected,expected.length+1))));
            rejected(()->export.copyTo(null));
            rejected(()->BackupExport.sharedFile(cache,"../bottles.db"));
            rejected(()->BackupExport.sharedFile(cache,"Kellerklar-20260101-120000-aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa.json"));
            check(!BackupExport.validName("capture.jpg"));check(!BackupExport.validName("Kellerklar-20260101-120000-aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa.json/other"));
            BackupExport.Prepared csv=BackupExport.prepare(cache,false,w->{w.write("\ufeffProduzent;Wein\r\nHeidegg;Cuvée\r\n");return 1;});
            check(csv.mime().equals("text/csv"));check(csv.records==1);check(csv.bytes>0);
            try(InputStream in=new FileInputStream(csv.file)){csv.verify(in);}checks++;
            // A genuinely empty collection still yields a nonempty, valid export document.
            BackupExport.Prepared empty=BackupExport.prepare(cache,true,w->{w.write("{\"bottles\":[]}");return 0;});
            check(empty.records==0&&empty.bytes>0);
            File directory=new File(cache,BackupExport.DIR);
            int before=directory.list().length;
            rejected(()->BackupExport.prepare(cache,true,w->0));
            check(directory.list().length==before);
            rejected(()->BackupExport.prepare(cache,false,w->{w.write("part");throw new IOException("disk full");}));
            check(directory.list().length==before);
            // Old expired private share files are removed, new exports remain independent.
            check(empty.file.setLastModified(System.currentTimeMillis()-2*24*60*60*1000L));
            BackupExport.Prepared next=BackupExport.prepare(cache,false,w->{w.write("next");return 2;});
            check(!empty.file.exists());check(next.file.exists()&&export.file.exists()&&csv.file.exists());
            // Local staging corruption is also caught during final verification.
            try(FileOutputStream sink=new FileOutputStream(next.file)){sink.write(new byte[]{1});}
            rejected(()->next.copyTo(new ByteArrayOutputStream()));
            System.out.println("Backup export checks: "+checks);
        }finally{clean(cache);}
    }
}
