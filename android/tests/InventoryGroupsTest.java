// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;
import java.util.*;
public final class InventoryGroupsTest {
    private static Bottle b(long id,String place,Integer year,Integer ml){
        Bottle b=new Bottle();b.id=id;b.producer="Example";b.name="Reserve";b.country="Schweiz";b.region="Luzern";
        b.cellar="Privatkeller";b.rack="G01";b.slot=place;b.vintage=year;b.bottleMl=ml;b.wineType="Rotwein";return b;
    }
    private static void eq(Object a,Object b){if(!Objects.equals(a,b))throw new AssertionError(a+" != "+b);}
    public static void main(String[] args){
        Bottle a=b(1,"A01",2020,750),c=b(2,"A02",2020,750),d=b(3,"A03",2019,750),e=b(4,"A04",2020,1500);
        c.notes="Individuelle Notiz";c.priceCents=1234L;
        List<Bottle> input=Arrays.asList(a,c,d,e);
        List<List<Bottle>> grouped=InventoryGroups.cards(input,true);
        eq(grouped.size(),3);eq(grouped.get(0).size(),2);eq(grouped.get(0).get(1).slot,"A02");eq(c.notes,"Individuelle Notiz");
        eq(InventoryGroups.locations(grouped.get(0)).size(),2);eq(InventoryGroups.indistinguishableLot(grouped.get(0)),false);
        eq(InventoryGroups.cards(input,false).size(),4);eq(InventoryGroups.forPhysicalEdits(grouped).size(),4);
        eq(InventoryGroups.cards(Arrays.asList(b(5,"A05",null,750),b(6,"A06",null,750)),true).size(),2);
        eq(InventoryGroups.cards(Arrays.asList(b(7,"A07",2020,null),b(8,"A08",2020,null)),true).size(),2);
        c.producer="Other";eq(InventoryGroups.cards(Arrays.asList(a,c),true).size(),2);c.producer=" example ";
        c.region="Genf";eq(InventoryGroups.cards(Arrays.asList(a,c),true).size(),2);c.region="Luzern";
        c.consumed=true;eq(InventoryGroups.cards(Arrays.asList(a,c),true).size(),2);c.consumed=false;
        c.marketValueCents=1200L;eq(InventoryGroups.sameResearch(Arrays.asList(a,c)),false);
        c.drinkFrom=2025;c.drinkUntil=2032;eq(InventoryGroups.sameDrinkingWindow(Arrays.asList(a,c)),false);
        Bottle x=b(9,"1",2020,750),y=b(10,"1",2020,750);x.sharedSlot=y.sharedSlot=true;
        eq(InventoryGroups.indistinguishableLot(Arrays.asList(x,y)),true);y.notes="Andere Notiz";
        eq(InventoryGroups.indistinguishableLot(Arrays.asList(x,y)),false);
        System.out.println("Inventory grouping checks passed: identity, form, vintage, location, archive, heterogeneous research, and individual metadata.");
    }
}
