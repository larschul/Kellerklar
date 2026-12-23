// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import java.util.Locale;
import java.util.List;

/** Coordinates are fixed row-major; the saved slot string is the physical address. */
final class RackLayout {
    final String cellar, rack, prefix;
    final int rows, cols;
    final boolean coordinate;
    RackLayout(String cellar,String rack,int rows,int cols,String prefix,boolean coordinate) {
        this.cellar=cellar.trim();this.rack=rack.trim();this.prefix=prefix.trim();
        if(this.cellar.isEmpty()||this.rack.isEmpty()||this.cellar.length()>120||this.rack.length()>120||this.prefix.length()>80)
            throw new IllegalArgumentException("Keller, Regal und optionales Platzpräfix prüfen.");
        if(rows<1||rows>30||cols<1||cols>20||rows*cols>300)
            throw new IllegalArgumentException("1–30 Reihen, 1–20 Spalten, maximal 300 Plätze pro Modul.");
        this.rows=rows;this.cols=cols;this.coordinate=coordinate;
    }
    String slot(int index){
        if(index<0||index>=rows*cols)throw new IllegalArgumentException("Platz ausserhalb des Moduls.");
        if(coordinate)return prefix+String.format(Locale.ROOT,"%02d-%02d",index/cols+1,index%cols+1);
        return prefix+String.format(Locale.ROOT,"%02d",index+1);
    }
    boolean contains(Bottle b){
        return !b.consumed&&Bottle.matchesValue(b.cellar,cellar)&&Bottle.matchesValue(b.rack,rack);
    }
    int index(String slot){
        for(int i=0;i<rows*cols;i++)if(Bottle.matchesValue(slot(i),slot))return i;
        return -1;
    }
    Bottle[] occupied(List<Bottle> bottles){
        Bottle[] found=new Bottle[rows*cols];
        for(Bottle b:bottles)if(contains(b)){
            int i=index(b.slot);
            if(i>=0&&(found[i]==null||!b.sharedSlot))found[i]=b;
        }
        return found;
    }
    int firstFree(List<Bottle> bottles){
        Bottle[] found=occupied(bottles);for(int i=0;i<found.length;i++)if(found[i]==null)return i;return -1;
    }
}
