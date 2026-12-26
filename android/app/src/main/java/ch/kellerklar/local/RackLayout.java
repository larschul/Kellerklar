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
        slots=new String[rows*cols];for(int i=0;i<slots.length;i++){
            slots[i]=formatSlot(i);indices.put(Bottle.normalize(slots[i]),i);
            if(mode==LETTER_ROW)indices.put(Bottle.normalize(prefix+(char)('A'+i/cols)+String.format(Locale.ROOT,"%02d",i%cols+1)),i);
        }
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
    /** A visual move requires the selected bottle to still occupy that source
     * position; never overwrite an occupied destination or put a known
     * standard-size bottle in the reserved large-bottle row. */
    String visualMoveTarget(long sourceId,int from,int to,List<Bottle> stock){
        if(from<0||from>=slots.length||to<0||to>=slots.length||from==to)
            throw new IllegalArgumentException("Bitte zwei verschiedene gültige Plätze wählen.");
        Bottle[] current=occupied(stock);
        Bottle source=current[from];
        if(source==null||source.id!=sourceId||source.sharedSlot)
            throw new IllegalArgumentException("Der ursprüngliche Platz hat sich geändert.");
        if(current[to]!=null)throw new IllegalArgumentException("Dieser Platz ist bereits belegt.");
        if(reserved(to)&&source.bottleMl!=null&&source.bottleMl<=750)
            throw new IllegalArgumentException("Reihe L ist für Grossflaschen reserviert.");
        return slot(to);
    }
    /** Find the actual physical bottle by ID; never confuse equal wine names or vintages. */
    int findBottle(long id,List<Bottle> stock){
        Bottle[] current=occupied(stock);
        for(int i=0;i<current.length;i++)if(current[i]!=null&&current[i].id==id&&!current[i].sharedSlot)return i;
        return -1;
    }
    /** Repeat an intake at a free address of the same size class in this rack. */
    int repeatPosition(Bottle sample,List<Bottle> stock){
        int from=index(sample.slot);
        boolean large=sample.bottleMl!=null?sample.bottleMl>750:from>=0&&reserved(from);
        if(large&&reserved((rows-1)*cols)){
            Bottle[] current=occupied(stock);
            for(int i=(rows-1)*cols;i<current.length;i++)if(current[i]==null)return i;
            return -1;
        }
        return firstFree(stock);
    }
    boolean moduleOrder(){return mode==LETTER_ROW&&rows==12&&cols==24;}
    boolean reserved(int index){return mode==LETTER_ROW&&rows==12&&index/cols==rows-1;}
    /** Four-column modules, left to right, top to bottom within each module.
     * Normal intake skips L. Explicitly starting in L stays in the large-bottle row. */
    private int[] intakeOrder(boolean large){
        java.util.ArrayList<Integer> order=new java.util.ArrayList<>();
        int width=moduleOrder()?4:cols;
        for(int start=0;start<cols;start+=width){
            for(int row=0;row<rows;row++){
                if(reserved(row*cols)!=large)continue;
                for(int col=start;col<Math.min(start+width,cols);col++)order.add(row*cols+col);
            }
        }
        return order.stream().mapToInt(Integer::intValue).toArray();
    }
    /** Batch positions follow the same physical order as serial intake.
     * Normal bottles never cross into the reserved large-bottle row. */
    int[] batchIndices(String first,int count){
        int start=index(first);
        if(start<0||count<1)throw new IllegalArgumentException("Ungültiger Startplatz oder Anzahl.");
        int[] order=intakeOrder(reserved(start));
        for(int i=0;i<order.length;i++)if(order[i]==start){
            if(count>order.length-i)throw new IllegalArgumentException("Nicht genügend Plätze in dieser Einräumreihenfolge.");
            return java.util.Arrays.copyOfRange(order,i,i+count);
        }
        throw new IllegalArgumentException("Startplatz ausserhalb der Einräumreihenfolge.");
    }
    int serialNext(List<Bottle> bottles,int current){
        if(current<0||current>=slots.length)throw new IllegalArgumentException("Ungültiger Startplatz.");
        Bottle[] found=occupied(bottles);boolean after=false;
        for(int i:intakeOrder(reserved(current))){
            if(after&&found[i]==null)return i;
            if(i==current)after=true;
        }
        return -1;
    }
    int firstFree(List<Bottle> bottles){
        Bottle[] found=occupied(bottles);for(int i:intakeOrder(false))if(found[i]==null)return i;return -1;
    }
}
