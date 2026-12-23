// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import java.util.Locale;
import java.util.List;

/** Coordinates are fixed row-major; the saved slot string is the physical address. */
final class RackLayout {
    final String cellar, rack, prefix;
    final int rows, cols;
    static final int SEQUENTIAL=0, NUMERIC_COORDINATE=1, LETTER_ROW=2;
    final int mode;
    final boolean coordinate;
    private final String[] slots;
    private final java.util.Map<String,Integer> indices=new java.util.HashMap<>();
    RackLayout(String cellar,String rack,int rows,int cols,String prefix,boolean coordinate) {
        this(cellar,rack,rows,cols,prefix,coordinate?NUMERIC_COORDINATE:SEQUENTIAL);
    }
    RackLayout(String cellar,String rack,int rows,int cols,String prefix,int mode) {
        this.cellar=cellar.trim();this.rack=rack.trim();this.prefix=prefix.trim();
        if(this.cellar.isEmpty()||this.rack.isEmpty()||this.cellar.length()>120||this.rack.length()>120||this.prefix.length()>80)
            throw new IllegalArgumentException("Keller, Regal und optionales Platzpräfix prüfen.");
        if(mode<SEQUENTIAL||mode>LETTER_ROW)throw new IllegalArgumentException("Ungültige Regalnummerierung.");
        if(rows<1||rows>30||cols<1||cols>30||rows*cols>300||mode==LETTER_ROW&&rows>26)
            throw new IllegalArgumentException("Maximal 30 Reihen und Spalten, 300 Plätze; mit Buchstaben höchstens 26 Reihen.");
        this.rows=rows;this.cols=cols;this.mode=mode;this.coordinate=mode!=SEQUENTIAL;
        slots=new String[rows*cols];for(int i=0;i<slots.length;i++){slots[i]=formatSlot(i);indices.put(Bottle.normalize(slots[i]),i);}
    }
    String slot(int index){
        if(index<0||index>=rows*cols)throw new IllegalArgumentException("Platz ausserhalb des Moduls.");
        return slots[index];
    }
    private String formatSlot(int index){
        if(mode==LETTER_ROW)return prefix+(char)('A'+index/cols)+"-"+String.format(Locale.ROOT,"%02d",index%cols+1);
        if(mode==NUMERIC_COORDINATE)return prefix+String.format(Locale.ROOT,"%02d-%02d",index/cols+1,index%cols+1);
        return prefix+String.format(Locale.ROOT,"%02d",index+1);
    }
    int startIndex(String first,int count) {
        int start=index(first);
        if(start<0||count<1||count>rows*cols-start)
            throw new IllegalArgumentException("Startplatz oder Anzahl ausserhalb des Regals.");
        return start;
    }
    boolean contains(Bottle b){
        return !b.consumed&&Bottle.matchesValue(b.cellar,cellar)&&Bottle.matchesValue(b.rack,rack);
    }
    int index(String slot){
        Integer i=indices.get(Bottle.normalize(slot));return i==null?-1:i;
    }
    Bottle[] occupied(List<Bottle> bottles){
        Bottle[] found=new Bottle[rows*cols];
        for(Bottle b:bottles)if(contains(b)){
            int i=index(b.slot);
            if(i>=0&&(found[i]==null||!b.sharedSlot))found[i]=b;
        }
        return found;
    }
    /** Serial intake moves forward, skipping occupied slots. A 12-row lettered wall reserves K/L
     * after starting in A–J; users may explicitly start in K/L for large bottles. */
    int serialNext(List<Bottle> bottles,int current){
        if(current<0||current>=slots.length)throw new IllegalArgumentException("Ungültiger Startplatz.");
        int limit=mode==LETTER_ROW&&rows==12&&current<10*cols?10*cols:slots.length;
        Bottle[] found=occupied(bottles);
        for(int i=current+1;i<limit;i++)if(found[i]==null)return i;
        return -1;
    }
    int firstFree(List<Bottle> bottles){
        Bottle[] found=occupied(bottles);for(int i=0;i<found.length;i++)if(found[i]==null)return i;return -1;
    }
}
