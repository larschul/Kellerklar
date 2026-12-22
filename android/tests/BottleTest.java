// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;
public final class BottleTest {
    private static int checks;
    private static void check(boolean ok) { checks++; if(!ok) throw new AssertionError("Check "+checks); }
    private static void invalid(Runnable run) {
        try {run.run();}catch(IllegalArgumentException expected){checks++;return;}
        throw new AssertionError("Expected rejection");
    }
    public static void main(String[] args) {
        check(Bottle.year("")==null);check(Bottle.year(" 2022 ")==2022);
        invalid(()->Bottle.year("22"));invalid(()->Bottle.year("2201"));invalid(()->Bottle.year("2022.0"));
        check(Bottle.cents("39,90")==3990);check(Bottle.cents("0")==0);check(Bottle.cents("")==null);
        invalid(()->Bottle.cents("-1"));invalid(()->Bottle.cents("1,999"));invalid(()->Bottle.cents("1e3"));
        check(Bottle.price(999L).equals("9.99"));
        check(Bottle.quantity("1")==1);check(Bottle.quantity("200")==200);
        invalid(()->Bottle.quantity("0"));invalid(()->Bottle.quantity("201"));invalid(()->Bottle.quantity("2.0"));
        check(Bottle.batchSlot("A-01",5).equals("A-06"));
        check(Bottle.batchSlot("A-99",1).equals("A-100"));
        check(Bottle.batchSlot("001",1).equals("002"));
        check(Bottle.batchSlot("",12).equals(""));
        check(Bottle.batchSlot("Z",0).equals("Z"));
        invalid(()->Bottle.batchSlot("Z",1));
        invalid(()->Bottle.batchSlot("A-1234567890",1));
        Bottle b=new Bottle();invalid(b::validate);b.name=" Pinot ";b.rack="A";invalid(b::validate);
        b.slot="1";b.validate();check(b.name.equals("Pinot"));check(Bottle.normalize("  A ").equals("a"));
        check(b.maturity(2026).equals("Trinkfenster offen"));
        b.drinkFrom=2024;invalid(b::validate);b.drinkUntil=2030;b.validate();
        check(b.maturity(2023).equals("Noch lagern"));check(b.maturity(2031).equals("Trinkfenster überschritten"));
        b.peakFrom=2026;b.peakUntil=2028;b.validate();check(b.maturity(2027).equals("Persönliches Trinkfenster"));
        check(b.maturity(2024).equals("Trinkbereit"));b.peakUntil=2031;invalid(b::validate);
        b.consumed=true;check(b.maturity(2027).equals("Getrunken"));
        invalid(()->Bottle.suggest(2026,2025,0));invalid(()->Bottle.suggest(2025,2026,3));
        for(int a=1900;a<=2200;a++) for(int z=a;z<=2200;z++) for(int p=0;p<3;p++) {
            int[] r=Bottle.suggest(a,z,p);
            check(a<=r[0]&&r[0]<=r[1]&&r[1]<=z);
            check(r[0]==a+(int)Math.floor((z-a)*p/3.0));
            check(r[1]==a+(int)Math.ceil((z-a)*(p+1)/3.0));
        }
        System.out.println("Bottle domain checks passed: "+checks);
    }
}

