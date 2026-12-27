// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A physical, multi-cellar gross-compartment view. Logical bottle locations never change. */
final class PhysicalRack {
    static final int ROW_MAJOR=0,COLUMN_MAJOR=1,LETTER_ROW=2;
    private static final Pattern NUMBER=Pattern.compile("(?iu)^(?:(?:grossfach|großfach|fach|f|#)[ _-]*)?([0-9]{1,6})$");
    private static final Pattern LETTER=Pattern.compile("(?i)^([a-z])[ -]?([0-9]{1,3})$");
    static final class Link {
        final String cellar,rack;
        Link(String cellar,String rack){this.cellar=checked(cellar);this.rack=checked(rack);}
        boolean matches(String cellar,String rack){return Bottle.matchesValue(this.cellar,cellar)&&Bottle.matchesValue(this.rack,rack);}
        String label(){return cellar+" · "+rack;}
    }
    final String name;
    final int rows,cols,mode,first;
    final List<Link> links;

    PhysicalRack(String name,int rows,int cols,int mode,int first,List<Link> links){
        this.name=checked(name);
        if(rows<1||rows>30||cols<1||cols>30||rows*cols>300||mode<0||mode>2||mode==LETTER_ROW&&rows>26)
            throw new IllegalArgumentException("Bitte ein gültiges Raster mit maximal 300 Fächern angeben.");
        if(first<1||first>999700)throw new IllegalArgumentException("Erste Fachnummer muss zwischen 1 und 999700 liegen.");
        if(links==null||links.isEmpty()||links.size()>30)throw new IllegalArgumentException("Bitte mindestens einen Lagerbereich verbinden (maximal 30).");
        List<Link> copy=new ArrayList<>();
        for(Link link:links){
            for(Link existing:copy)if(existing.matches(link.cellar,link.rack))throw new IllegalArgumentException("Lagerbereich doppelt verbunden.");
            copy.add(link);
        }
        this.rows=rows;this.cols=cols;this.mode=mode;this.first=first;this.links=Collections.unmodifiableList(copy);
    }
    private static String checked(String value){
        String s=value==null?"":value.trim();
        if(s.isEmpty()||s.length()>120)throw new IllegalArgumentException("Name des Gestells, Keller und Regal müssen angegeben sein.");
        return s;
    }
    Link link(String cellar,String rack){
        for(Link l:links)if(l.matches(cellar,rack))return l;return null;
    }
    boolean includesCellar(String cellar){
        if(cellar==null)return true;for(Link l:links)if(Bottle.matchesValue(l.cellar,cellar))return true;return false;
    }
    int index(String slot){
        String s=slot==null?"":slot.trim();
        if(mode==LETTER_ROW){
            Matcher m=LETTER.matcher(s);if(!m.matches())return -1;
            int row=Character.toUpperCase(m.group(1).charAt(0))-'A',col=Integer.parseInt(m.group(2))-1;
            return row>=0&&row<rows&&col>=0&&col<cols?row*cols+col:-1;
        }
        Matcher m=NUMBER.matcher(s);if(!m.matches())return -1;
        int n=Integer.parseInt(m.group(1))-first;
        if(n<0||n>=rows*cols)return -1;
        return mode==ROW_MAJOR?n:(n%rows)*cols+n/rows;
    }
    int physicalNumber(int position){
        if(position<0||position>=rows*cols)throw new IllegalArgumentException("Fach ausserhalb des Gestells.");
        return first+(mode==COLUMN_MAJOR?(position%cols)*rows+position/cols:position);
    }
    String label(int position){
        if(position<0||position>=rows*cols)throw new IllegalArgumentException("Fach ausserhalb des Gestells.");
        return mode==LETTER_ROW?String.format(Locale.ROOT,"%c-%02d",'A'+position/cols,position%cols+1):"Fach "+physicalNumber(position);
    }
    /** Carry the existing logical area's naming convention into a newly occupied compartment. */
    String suggestedSlot(Link link,int pos,List<Bottle> stock){
        for(Bottle b:stock)if(link.matches(b.cellar,b.rack)&&b.sharedSlot&&index(b.slot)>=0){
            String s=b.slot.trim();
            if(mode==LETTER_ROW){
                Matcher m=LETTER.matcher(s);if(!m.matches())continue;
                String sep=s.substring(m.end(1),m.start(2));
                return String.format(Locale.ROOT,"%c%s%0"+m.group(2).length()+"d",'A'+pos/cols,sep,pos%cols+1);
            }
            Matcher m=NUMBER.matcher(s);if(!m.matches())continue;
            String digits=m.group(1),prefix=s.substring(0,m.start(1));
            return prefix+String.format(Locale.ROOT,"%0"+digits.length()+"d",physicalNumber(pos));
        }
        return label(pos);
    }
    static final class Bin{
        final Link link;
        final String slot;
        final boolean shared;
        final List<Bottle> bottles=new ArrayList<>();
        Bin(Link link,String slot,boolean shared){this.link=link;this.slot=slot;this.shared=shared;}
    }
    static final class Projection{
        final List<List<Bin>> cells=new ArrayList<>();
        final List<Bin> outside=new ArrayList<>();
        int bottleCount,occupied,collisions,outsideCount;
        Projection(int size){for(int i=0;i<size;i++)cells.add(new ArrayList<>());}
    }
    /** Same physical number with multiple logical bins is shown as an explicit conflict, not merged. */
    Projection project(List<Bottle> stock){
        Projection result=new Projection(rows*cols);
        Map<List<String>,Bin> bins=new LinkedHashMap<>();
        for(Bottle b:stock){
            if(b.consumed)continue;
            Link l=link(b.cellar,b.rack);if(l==null)continue;
            List<String> key=Arrays.asList(Bottle.normalize(l.cellar),Bottle.normalize(l.rack),Bottle.normalize(b.slot),Boolean.toString(b.sharedSlot));
            Bin bin=bins.computeIfAbsent(key,k->new Bin(l,b.slot,b.sharedSlot));bin.bottles.add(b);
            result.bottleCount++;
        }
        for(Bin bin:bins.values()){
            int i=bin.shared?index(bin.slot):-1;
            if(i<0){result.outside.add(bin);result.outsideCount+=bin.bottles.size();}
            else result.cells.get(i).add(bin);
        }
        for(List<Bin> cell:result.cells)if(!cell.isEmpty()){result.occupied++;if(cell.size()>1)result.collisions++;}
        return result;
    }
}
