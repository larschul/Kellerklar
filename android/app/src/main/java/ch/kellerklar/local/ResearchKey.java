// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

final class ResearchKey {
    static String id(Bottle bottle) {
        StringBuilder data=new StringBuilder();
        for(String field:new String[]{bottle.name,bottle.producer,bottle.country,bottle.region,bottle.wineType,
                String.valueOf(bottle.vintage),String.valueOf(bottle.bottleMl)}) {
            String v=Bottle.normalize(field);data.append(v.length()).append(':').append(v);
        }
        try{
            byte[] h=MessageDigest.getInstance("SHA-256").digest(data.toString().getBytes(StandardCharsets.UTF_8));
            StringBuilder hex=new StringBuilder();for(int i=0;i<16;i++)hex.append(String.format(java.util.Locale.ROOT,"%02x",h[i]&255));return hex.toString();
        }catch(Exception e){throw new IllegalStateException(e);}
    }
}
