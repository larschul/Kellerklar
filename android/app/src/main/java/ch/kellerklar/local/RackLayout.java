// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Coordinates describe the display, whereas a saved slot string is a permanent physical address. */
final class RackLayout {
    final String cellar, rack, prefix;
    final int rows, cols;
    static final int SEQUENTIAL=0, NUMERIC_COORDINATE=1, LETTER_ROW=2;
    private static final int MAX_EDGE=60, MAX_GRID=1800;
    final int mode;
    final boolean coordinate;
    private static final Pattern LETTER_ALIAS=Pattern.compile("^(.*[A-Za-z])-([0-9]+)$");
    private static final Pattern NUMBER_SUFFIX=Pattern.compile("^(.+-)([0-9]{1,6})$");
    private static final Pattern NEGATIVE=Pattern.compile("^(.+)−([1-9][0-9]{0,5})$");
    private final Pattern basePositive,baseNegative;
    private final String[] slots;
    private final boolean[] large;
    private final int[] ranks;
    private final Map<String,Integer> indices=new HashMap<>();
    final boolean custom;
    final int capacity;
    RackLayout(String cellar,String rack,int rows,int cols,String prefix,boolean coordinate) {
        this(cellar,rack,rows,cols,prefix,coordinate?NUMERIC_COORDINATE:SEQUENTIAL);
    }
    RackLayout(String cellar,String rack,int rows,int cols,String prefix,int mode) {
        this(cellar,rack,rows,cols,prefix,mode,"");
    }
    RackLayout(String cellar,String rack,int rows,int cols,String prefix,int mode,String geometry) {
        this.cellar=cellar.trim();this.rack=rack.trim();this.prefix=prefix.trim();
        if(this.cellar.isEmpty()||this.rack.isEmpty()||this.cellar.length()>120||this.rack.length()>120||this.prefix.length()>80)
            throw new IllegalArgumentException("Keller, Regal und optionales Platzpräfix prüfen.");
        if(mode<SEQUENTIAL||mode>LETTER_ROW)throw new IllegalArgumentException("Ungültige Regalnummerierung.");
        this.custom=geometry!=null&&!geometry.isEmpty();
        if(custom){checkGrid(rows,cols);}
        else if(rows<1||rows>30||cols<1||cols>30||(long)rows*cols>300||mode==LETTER_ROW&&rows>26)
            throw new IllegalArgumentException("Maximal 30 Reihen und Spalten, 300 Plätze; mit Buchstaben höchstens 26 Reihen.");
        this.rows=rows;this.cols=cols;this.mode=mode;this.coordinate=mode!=SEQUENTIAL;
        basePositive=Pattern.compile("^"+Pattern.quote(this.prefix)+"([A-Z])-([0-9]{2,6})$",Pattern.CASE_INSENSITIVE);
        baseNegative=Pattern.compile("^"+Pattern.quote(this.prefix)+"([A-Z])−([1-9][0-9]{0,5})$",Pattern.CASE_INSENSITIVE);
        slots=new String[rows*cols];large=new boolean[slots.length];ranks=new int[slots.length];
        Arrays.fill(ranks,-1);
        if(custom){
            String[] cells=geometry.split("\n",-1);
            if(cells.length!=slots.length)throw new IllegalArgumentException("Ungültige Regalgeometrie.");
            Set<Integer> seen=new HashSet<>();
            for(int i=0;i<cells.length;i++){
                if(cells[i].equals("-"))continue;
                String[] p=cells[i].split("\t",-1);
                if(p.length!=3||(!p[0].equals("0")&&!p[0].equals("1")))throw new IllegalArgumentException("Ungültiger Regalplatz.");
                int rank=Integer.parseInt(p[1]);
                if(rank<0||rank>1000000||!seen.add(rank))throw new IllegalArgumentException("Ungültige Platzreihenfolge.");
                slots[i]=checkedSlot(p[2]);large[i]=p[0].equals("1");ranks[i]=rank;
            }
        }else{
            int width=moduleOrder()?4:cols;
            int rank=0;
            for(int start=0;start<cols;start+=width)
                for(int row=0;row<rows;row++)
                    for(int col=start;col<Math.min(start+width,cols);col++)ranks[row*cols+col]=rank++;
            for(int i=0;i<slots.length;i++){
                slots[i]=formatSlot(i);
                large[i]=mode==LETTER_ROW&&rows==12&&i/cols==rows-1;
            }
        }
        int count=0;
        // Register canonical names first. A former A01 spelling remains an alias of A-01.
        for(int i=0;i<slots.length;i++)if(slots[i]!=null){register(slots[i],i);count++;}
        if(mode==LETTER_ROW)for(int i=0;i<slots.length;i++)if(slots[i]!=null){
            Matcher m=LETTER_ALIAS.matcher(slots[i]);
            if(m.matches())register(m.group(1)+m.group(2),i);
        }
        // Signed columns use a distinct minus character, so A−10 can never replace the old A-10 (A10).
        // Accept ordinary keyboard minus when unambiguous; the explicit A(-10) spelling always works.
        for(int i=0;i<slots.length;i++)if(slots[i]!=null){
            Matcher m=NEGATIVE.matcher(slots[i]);
            if(m.matches()){
                indices.putIfAbsent(Bottle.normalize(m.group(1)+"-"+m.group(2)),i);
                indices.putIfAbsent(Bottle.normalize(m.group(1)+"(-"+m.group(2)+")"),i);
            }
        }
        if(count==0)throw new IllegalArgumentException("Ein Regal muss mindestens einen Platz haben.");
        capacity=count;
    }
    private static void checkGrid(int rows,int cols){
        if(rows<1||cols<1||rows>MAX_EDGE||cols>MAX_EDGE||(long)rows*cols>MAX_GRID)
            throw new IllegalArgumentException("Maximal 60 Reihen und Spalten sowie 1800 Rasterfelder.");
    }
    private static String checkedSlot(String value){
        String s=value==null?"":value.trim();
        if(s.isEmpty()||s.length()>120||s.chars().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Bitte einen gültigen, eindeutigen Platznamen eingeben.");
        return s;
    }
    private void register(String name,int pos){
        Integer before=indices.putIfAbsent(Bottle.normalize(name),pos);
        if(before!=null&&before!=pos)throw new IllegalArgumentException("Platzname "+name+" ist bereits vorhanden.");
    }
    boolean available(int index){return index>=0&&index<slots.length&&slots[index]!=null;}
    String slot(int index){
        if(!available(index))throw new IllegalArgumentException("Kein Regalplatz an dieser Position.");
        return slots[index];
    }
    /** Render old A-01 as A01; render signed addresses with their explicit minus. */
    String displaySlot(int index){
        String name=slot(index);
        Matcher m=basePositive.matcher(name);
        if(mode==LETTER_ROW&&m.matches())return prefix+m.group(1).toUpperCase(Locale.ROOT)+m.group(2);
        return name;
    }
    private String baseRowAt(int row){
        if(mode!=LETTER_ROW||row<0||row>=rows)return "";
        String result="";
        for(int c=0;c<cols;c++){
            int i=row*cols+c;if(!available(i))continue;String name=slots[i];
            Matcher m=basePositive.matcher(name);if(!m.matches()){m=baseNegative.matcher(name);if(!m.matches())continue;}
            String label=m.group(1).toUpperCase(Locale.ROOT);
            if(!result.isEmpty()&&!result.equals(label))return "";
            result=label;
        }
        return result;
    }
    int firstBaseRow(){
        for(int r=0;r<rows;r++)if(!baseRowAt(r).isEmpty())return r;
        return 0;
    }
    /** A logical axis label is used only when its physical column has a consistent original address. */
    String columnLabel(int col){
        if(col<0||col>=cols||mode!=LETTER_ROW)return "";
        Integer number=null;
        for(int r=0;r<rows;r++){
            int i=r*cols+col;if(!available(i))continue;
            Matcher m=basePositive.matcher(slots[i]);int n;
            if(m.matches())n=Integer.parseInt(m.group(2));else{
                m=baseNegative.matcher(slots[i]);if(!m.matches())continue;n=-Integer.parseInt(m.group(2));
            }
            if(number!=null&&number!=n)return "";
            number=n;
        }
        return number==null?"":(number<0?"−"+(-number):String.format(Locale.ROOT,"%02d",number));
    }
    String rowLabel(int row){
        String base=baseRowAt(row);if(!base.isEmpty())return base;
        String upper="";Pattern tier=Pattern.compile("^([A-Za-z]+[0-9]+)[-−][0-9]+$");
        for(int c=0;c<cols;c++){
            int i=row*cols+c;if(!available(i))continue;Matcher m=tier.matcher(slots[i]);if(!m.matches())continue;
            String label=m.group(1);if(!upper.isEmpty()&&!upper.equalsIgnoreCase(label))return "";
            upper=label;
        }
        return upper;
    }
    private String formatSlot(int index){
        if(mode==LETTER_ROW)return prefix+(char)('A'+index/cols)+"-"+String.format(Locale.ROOT,"%02d",index%cols+1);
        if(mode==NUMERIC_COORDINATE)return prefix+String.format(Locale.ROOT,"%02d-%02d",index/cols+1,index%cols+1);
        return prefix+String.format(Locale.ROOT,"%02d",index+1);
    }
    private static String encode(String[] labels,boolean[] reserve,int[] order){
        StringJoiner cells=new StringJoiner("\n");
        for(int i=0;i<labels.length;i++)cells.add(labels[i]==null?"-":(reserve[i]?"1":"0")+"\t"+order[i]+"\t"+labels[i]);
        return cells.toString();
    }
    String geometry(){return custom?encode(slots,large,ranks):"";}
    boolean sameLayout(RackLayout other){
        return other!=null&&cellar.equals(other.cellar)&&rack.equals(other.rack)&&rows==other.rows&&cols==other.cols
            &&prefix.equals(other.prefix)&&mode==other.mode&&geometry().equals(other.geometry());
    }
    void requirePreserves(RackLayout original){
        if(!cellar.equals(original.cellar)||!rack.equals(original.rack)||mode!=original.mode||!prefix.equals(original.prefix))
            throw new IllegalArgumentException("Keller, Regal und bisherige Nummerierung müssen erhalten bleiben.");
        for(int i=0;i<original.slots.length;i++)if(original.available(i)){
            int pos=index(original.slot(i));
            if(pos<0||!slot(pos).equals(original.slot(i))||reserved(pos)!=original.reserved(i))
                throw new IllegalArgumentException("Bestehender Platz "+original.slot(i)+" darf nicht umbenannt, entfernt oder umgewidmet werden.");
        }
    }
    private RackLayout changed(int r,int c,String[] labels,boolean[] reserve,int[] order){
        return new RackLayout(cellar,rack,r,c,prefix,mode,encode(labels,reserve,order));
    }
    private int nextRank(){return Arrays.stream(ranks).max().orElse(-1)+1;}
    private static void checkBlock(int height,int width){
        if(height<1||width<1||height>MAX_EDGE||width>MAX_EDGE||(long)height*width>MAX_GRID)
            throw new IllegalArgumentException("Bitte gültige Reihen- und Spaltenzahl eingeben.");
    }
    interface NameAt{String name(int row,int col);}
    /** Add a rectangle at zero-based coordinates; negative coordinates expand up or left. */
    private RackLayout append(int top,int left,int height,int width,boolean reserveLast,NameAt naming){
        checkBlock(height,width);
        if(top< -MAX_EDGE||left< -MAX_EDGE||top>MAX_EDGE||left>MAX_EDGE)throw new IllegalArgumentException("Position ausserhalb des Regals.");
        int minRow=Math.min(0,top),minCol=Math.min(0,left);
        int nr=Math.max(rows,top+height)-minRow,nc=Math.max(cols,left+width)-minCol;
        checkGrid(nr,nc);
        String[] labels=new String[nr*nc];boolean[] reserve=new boolean[labels.length];int[] order=new int[labels.length];
        Arrays.fill(order,-1);
        for(int i=0;i<slots.length;i++)if(available(i)){
            int target=(i/cols-minRow)*nc+i%cols-minCol;
            labels[target]=slots[i];reserve[target]=large[i];order[target]=ranks[i];
        }
        int rank=nextRank();
        for(int r=0;r<height;r++)for(int c=0;c<width;c++){
            int index=(r+top-minRow)*nc+c+left-minCol;
            if(labels[index]!=null)throw new IllegalArgumentException("Der neue Bereich überlappt bestehende Plätze.");
            labels[index]=checkedSlot(naming.name(r,c));reserve[index]=reserveLast&&r==height-1;order[index]=rank++;
        }
        return changed(nr,nc,labels,reserve,order);
    }
    private String blockName(String namePrefix,int row,int col){
        String p=namePrefix==null?"":namePrefix.trim();
        if(p.isEmpty())throw new IllegalArgumentException("Bitte ein eindeutiges Präfix für die neuen Plätze eingeben.");
        return p+(row<26?String.valueOf((char)('A'+row)):"R"+(row+1))+"-"+String.format(Locale.ROOT,"%02d",col+1);
    }
    RackLayout addSide(boolean left,int height,int width,String namePrefix,boolean reserveLast){
        checkBlock(height,width);
        int top=rows-height;
        String p=namePrefix==null?"":namePrefix.trim();
        if(!left&&p.isEmpty()){
            // Continue A-24 → A-25 (and other matching row addresses) without moving old labels.
            String[] stems=new String[height];int[] last=new int[height];
            for(int r=0;r<height;r++){
                int oldRow=top+r;
                if(oldRow<0)throw new IllegalArgumentException("Für höhere Gestelle rechts bitte ein Präfix eingeben.");
                for(int c=cols-1;c>=0;c--){
                    int i=oldRow*cols+c;if(!available(i))continue;
                    Matcher m=NUMBER_SUFFIX.matcher(slot(i));
                    if(m.matches()){stems[r]=m.group(1);last[r]=Integer.parseInt(m.group(2));}
                    break;
                }
                if(stems[r]==null)throw new IllegalArgumentException("Für diese Erweiterung bitte ein Präfix eingeben.");
                for(int c=0;c<cols;c++){
                    int i=oldRow*cols+c;if(!available(i))continue;
                    Matcher m=NUMBER_SUFFIX.matcher(slot(i));
                    if(m.matches()&&stems[r].equalsIgnoreCase(m.group(1)))last[r]=Math.max(last[r],Integer.parseInt(m.group(2)));
                }
            }
            return append(top,cols,height,width,reserveLast,(r,c)->stems[r]+String.format(Locale.ROOT,"%02d",last[r]+c+1));
        }
        return append(top,left?-width:cols,height,width,reserveLast,(r,c)->blockName(p,r,c));
    }
    /** Extend to the left of the existing positive column sequence, without renumbering any address. */
    RackLayout addLeftNegative(int top,int height,int width,boolean reserveLast){
        checkBlock(height,width);
        if(mode!=LETTER_ROW||top<0||top>rows-height)throw new IllegalArgumentException("Negative Spalten benötigen vorhandene Buchstabenreihen A–Z. Bitte passende Rasterzeilen auswählen.");
        String[] letters=new String[height];int maxNegative=0;
        for(int i=0;i<slots.length;i++)if(available(i)){
            Matcher m=baseNegative.matcher(slots[i]);if(m.matches())maxNegative=Math.max(maxNegative,Integer.parseInt(m.group(2)));
        }
        for(int r=0;r<height;r++){
            letters[r]=baseRowAt(top+r);
            if(letters[r].isEmpty())throw new IllegalArgumentException("Diese Rasterzeile hat keinen eindeutigen bestehenden Reihenbuchstaben. Bitte andere Zeilen wählen oder ein eigenes Präfix verwenden.");
        }
        final int base=maxNegative;
        RackLayout result=append(top,-width,height,width,reserveLast,(r,c)->prefix+letters[r]+"−"+(base+width-c));
        result.requirePreserves(this);return result;
    }

    /** Add above columns whose current highest real row is the same. The lower new row is O1. */
    RackLayout addAbove(int firstCol,int width,int height,String prefix){
        checkBlock(height,width);
        if(firstCol<0||firstCol>cols-width)throw new IllegalArgumentException("Spaltenbereich ausserhalb des Regals.");
        int top=-1;
        for(int c=firstCol;c<firstCol+width;c++){
            int highest=-1;for(int r=0;r<rows;r++)if(available(r*cols+c)){highest=r;break;}
            if(highest<0||(top>=0&&highest!=top))throw new IllegalArgumentException("Bitte Spalten mit derselben Oberkante wählen.");
            top=highest;
        }
        String p=prefix==null?"":prefix.trim();
        if(p.isEmpty())throw new IllegalArgumentException("Bitte ein Präfix für den Oberbau eingeben (z. B. O).");
        int previousTier=0;
        Pattern tiers=Pattern.compile("^"+Pattern.quote(p)+"([0-9]{1,6})[-−][0-9]+$",Pattern.CASE_INSENSITIVE);
        for(int c=firstCol;c<firstCol+width;c++)for(int r=0;r<rows;r++){
            int i=r*cols+c;if(!available(i))continue;
            Matcher m=tiers.matcher(slot(i));if(m.matches())previousTier=Math.max(previousTier,Integer.parseInt(m.group(1)));
        }
        final int base=previousTier;
        return append(top-height,firstCol,height,width,false,(r,c)->{
            String axis=columnLabel(firstCol+c);
            if(axis.isEmpty())axis=String.format(Locale.ROOT,"%02d",firstCol+c+1);
            return p+(base+height-r)+(axis.startsWith("−")?axis:"-"+axis);
        });
    }
    RackLayout addArea(int top,int left,int height,int width,String prefix,boolean reserveLast){
        return append(top,left,height,width,reserveLast,(r,c)->blockName(prefix,r,c));
    }
    /** Move a physical block while retaining every stable address and intake rank. */
    RackLayout moveArea(int top,int left,int height,int width,int destRow,int destCol){
        checkBlock(height,width);
        if(top<0||left<0||top>rows-height||left>cols-width)throw new IllegalArgumentException("Auswahl ausserhalb des Regals.");
        if(destRow< -MAX_EDGE||destCol< -MAX_EDGE||destRow>MAX_EDGE||destCol>MAX_EDGE)throw new IllegalArgumentException("Ziel ausserhalb des Regals.");
        if(destRow==top&&destCol==left)throw new IllegalArgumentException("Bitte ein anderes Ziel wählen.");
        int minRow=Math.min(0,destRow),minCol=Math.min(0,destCol);
        int nr=Math.max(rows,destRow+height)-minRow,nc=Math.max(cols,destCol+width)-minCol;
        checkGrid(nr,nc);
        String[] labels=new String[nr*nc];boolean[] reserve=new boolean[labels.length];int[] order=new int[labels.length];
        Arrays.fill(order,-1);boolean moved=false;
        for(int i=0;i<slots.length;i++)if(available(i)){
            int r=i/cols,c=i%cols;
            if(r>=top&&r<top+height&&c>=left&&c<left+width){r+=destRow-top;c+=destCol-left;moved=true;}
            int dest=(r-minRow)*nc+c-minCol;
            if(labels[dest]!=null)throw new IllegalArgumentException("Ziel überschneidet bestehende Plätze.");
            labels[dest]=slots[i];reserve[dest]=large[i];order[dest]=ranks[i];
        }
        if(!moved)throw new IllegalArgumentException("Die Auswahl enthält keine Plätze.");
        return changed(nr,nc,labels,reserve,order);
    }
    RackLayout editNew(int pos,String name,boolean reserve,boolean remove,RackLayout original){
        if(!available(pos)||original.index(slot(pos))>=0)throw new IllegalArgumentException("Nur neu hinzugefügte Plätze dürfen geändert werden.");
        String[] labels=slots.clone();boolean[] reserved=large.clone();int[] order=ranks.clone();
        labels[pos]=remove?null:checkedSlot(name);reserved[pos]=!remove&&reserve;if(remove)order[pos]=-1;
        RackLayout result=changed(rows,cols,labels,reserved,order);
        result.requirePreserves(original);return result;
    }
    int startIndex(String first,int count) {
        int start=index(first);
        if(start<0||count<1||count>slots.length-start)throw new IllegalArgumentException("Startplatz oder Anzahl ausserhalb des Regals.");
        return start;
    }
    boolean contains(Bottle b){return !b.consumed&&Bottle.matchesValue(b.cellar,cellar)&&Bottle.matchesValue(b.rack,rack);}
    int index(String slot){Integer i=indices.get(Bottle.normalize(slot));return i==null?-1:i;}
    Bottle[] occupied(List<Bottle> bottles){
        Bottle[] found=new Bottle[slots.length];
        for(Bottle b:bottles)if(contains(b)){
            int i=index(b.slot);
            if(i>=0&&(found[i]==null||!b.sharedSlot))found[i]=b;
        }
        return found;
    }
    /** A visual move requires the selected bottle to still occupy that source position. */
    String visualMoveTarget(long sourceId,int from,int to,List<Bottle> stock){
        if(!available(from)||!available(to)||from==to)throw new IllegalArgumentException("Bitte zwei verschiedene gültige Plätze wählen.");
        Bottle[] current=occupied(stock);Bottle source=current[from];
        if(source==null||source.id!=sourceId||source.sharedSlot)throw new IllegalArgumentException("Der ursprüngliche Platz hat sich geändert.");
        if(current[to]!=null)throw new IllegalArgumentException("Dieser Platz ist bereits belegt.");
        if(reserved(to)&&source.bottleMl!=null&&source.bottleMl<=750)throw new IllegalArgumentException("Dieser Platz ist für Grossflaschen reserviert.");
        return slot(to);
    }
    int findBottle(long id,List<Bottle> stock){
        Bottle[] current=occupied(stock);
        for(int i=0;i<current.length;i++)if(current[i]!=null&&current[i].id==id&&!current[i].sharedSlot)return i;
        return -1;
    }
    int repeatPosition(Bottle sample,List<Bottle> stock){
        int from=index(sample.slot);
        boolean big=sample.bottleMl!=null?sample.bottleMl>750:reserved(from);
        if(big&&hasReserved()){
            Bottle[] current=occupied(stock);for(int i:intakeOrder(true))if(current[i]==null)return i;return -1;
        }
        return firstFree(stock);
    }
    boolean moduleOrder(){return !custom&&mode==LETTER_ROW&&rows==12&&cols==24;}
    boolean reserved(int index){return available(index)&&large[index];}
    boolean hasReserved(){for(boolean value:large)if(value)return true;return false;}
    /** Intake ranks retain their previous order even when a block is moved. New places append. */
    private int[] intakeOrder(boolean big){
        ArrayList<Integer> order=new ArrayList<>();
        for(int i=0;i<slots.length;i++)if(available(i)&&reserved(i)==big)order.add(i);
        order.sort(Comparator.comparingInt(i->ranks[i]));
        return order.stream().mapToInt(Integer::intValue).toArray();
    }
    int[] batchIndices(String first,int count){
        int start=index(first);
        if(start<0||count<1)throw new IllegalArgumentException("Ungültiger Startplatz oder Anzahl.");
        int[] order=intakeOrder(reserved(start));
        for(int i=0;i<order.length;i++)if(order[i]==start){
            if(count>order.length-i)throw new IllegalArgumentException("Nicht genügend Plätze in dieser Einräumreihenfolge.");
            return Arrays.copyOfRange(order,i,i+count);
        }
        throw new IllegalArgumentException("Startplatz ausserhalb der Einräumreihenfolge.");
    }
    int serialNext(List<Bottle> bottles,int current){
        if(!available(current))throw new IllegalArgumentException("Ungültiger Startplatz.");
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
