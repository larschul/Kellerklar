// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.database.sqlite.SQLiteConstraintException;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.view.WindowInsets;
import android.widget.*;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public final class MainActivity extends Activity {
    private static final int BG=0xfff8f5f0, INK=0xff302b2b, MUTED=0xff726666, WINE=0xff69283c, WHITE=Color.WHITE;
    private static final int PHOTO=101, EXPORT=102, IMPORT=103;
    private static final int MAX_BACKUP=24*1024*1024;
    private CellarDb db;
    private LinearLayout root, list;
    private EditText search;
    private boolean history=false, editing=false;
    private long photoId;
    private String query="";
    private List<Bottle> bottles=new ArrayList<>();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        db=new CellarDb(this);
        if(state!=null) { photoId=state.getLong("photoId"); history=state.getBoolean("history"); query=state.getString("query",""); }
        home();
    }
    @Override public void onSaveInstanceState(Bundle out) {
        out.putLong("photoId",photoId); out.putBoolean("history",history); out.putString("query",query);
        super.onSaveInstanceState(out);
    }
    @Override protected void onDestroy() { db.close(); super.onDestroy(); }
    private int dp(float n) { return Math.round(n*getResources().getDisplayMetrics().density); }
    private LinearLayout vertical() { LinearLayout v=new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); return v; }
    private LinearLayout horizontal() { LinearLayout v=new LinearLayout(this); v.setOrientation(LinearLayout.HORIZONTAL); return v; }
    private GradientDrawable rounded(int color,int radius) {
        GradientDrawable d=new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    private void base() {
        root=vertical(); root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v,insets)->{
            int l=insets.getSystemWindowInsetLeft(),t=insets.getSystemWindowInsetTop(),r=insets.getSystemWindowInsetRight(),b=insets.getSystemWindowInsetBottom();
            v.setPadding(l+dp(16),t+dp(12),r+dp(16),b+dp(12)); return insets;
        });
        setContentView(root); root.requestApplyInsets();
    }
    private TextView label(String text,int size,int color,boolean bold) {
        TextView t=new TextView(this); t.setText(text); t.setTextSize(size); t.setTextColor(color);
        if(bold) t.setTypeface(Typeface.DEFAULT,Typeface.BOLD); return t;
    }
    private void gap(LinearLayout parent,int n) { View v=new View(this); parent.addView(v,new LinearLayout.LayoutParams(1,dp(n))); }
    private Button button(String text,boolean primary,Runnable run) {
        Button b=new Button(this); b.setText(text); b.setAllCaps(false); b.setTextSize(15);
        b.setTextColor(primary?WHITE:WINE); b.setBackground(rounded(primary?WINE:0xffefe7e3,10));
        b.setMinHeight(dp(48)); b.setPadding(dp(12),dp(8),dp(12),dp(8)); b.setOnClickListener(v->run.run());
        return b;
    }
    private void addButton(LinearLayout parent,String text,boolean primary,Runnable run) {
        gap(parent,8); parent.addView(button(text,primary,run),new LinearLayout.LayoutParams(-1,dp(48)));
    }
    private void pair(LinearLayout parent,Button first,Button second) {
        LinearLayout row=horizontal(); LinearLayout.LayoutParams left=new LinearLayout.LayoutParams(0,dp(48),1); left.setMarginEnd(dp(8));
        row.addView(first,left); row.addView(second,new LinearLayout.LayoutParams(0,dp(48),1)); parent.addView(row);
    }
    private EditText field(LinearLayout parent,String title,String value,int inputType) {
        gap(parent,10); parent.addView(label(title,14,INK,true)); EditText e=new EditText(this);
        e.setText(value); e.setTextColor(INK); e.setTextSize(16); e.setInputType(inputType);
        e.setPadding(dp(12),dp(8),dp(12),dp(8)); e.setBackground(rounded(WHITE,8));
        e.setMinHeight(dp(48)); parent.addView(e,new LinearLayout.LayoutParams(-1,-2)); return e;
    }
    private String val(EditText e) { return e.getText().toString(); }
    private static String str(Object o) { return o==null?"":o.toString(); }
    private LinearLayout scrollBody() {
        ScrollView scroll=new ScrollView(this); scroll.setFillViewport(true);
        LinearLayout body=vertical(); scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1)); return body;
    }
    private void home() {
        editing=false; base(); bottles=db.list();
        root.addView(label("Kellerklar",30,WINE,true));
        int active=0, priced=0; long total=0;
        for(Bottle b:bottles) if(!b.consumed) { active++; if(b.priceCents!=null){priced++;total+=b.priceCents;} }
        root.addView(label(active+" Flaschen  ·  "+(priced==0?"Kein Kaufpreis erfasst":"CHF "+Bottle.price(total)+" Kaufpreise ("+priced+")"),14,MUTED,false));
        gap(root,12);
        pair(root,button("+ Flasche",true,()->form(new Bottle())),button("Datensicherung",false,this::backupMenu));
        gap(root,8);
        pair(root,button("Bestand",!history,()->{history=false;home();}),button("Getrunken",history,()->{history=true;home();}));
        search=new EditText(this); search.setSingleLine(true); search.setHint("Wein, Produzent, Jahr, Regal suchen");
        search.setText(query); search.setTextColor(INK); search.setTextSize(15);
        search.setBackground(rounded(WHITE,10)); search.setPadding(dp(12),dp(10),dp(12),dp(10));
        gap(root,10); root.addView(search,new LinearLayout.LayoutParams(-1,dp(48))); gap(root,8);
        list=scrollBody(); showResults();
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){query=s.toString();showResults();}
            public void afterTextChanged(Editable e){}
        });
        root.setFocusableInTouchMode(true); root.requestFocus();
    }
    private void showResults() {
        list.removeAllViews(); int found=0; String q=query.trim().toLowerCase(Locale.ROOT);
        int now=Calendar.getInstance().get(Calendar.YEAR);
        for(Bottle b:bottles) {
            if(b.consumed!=history) continue;
            String searchable=(b.name+" "+b.producer+" "+str(b.vintage)+" "+b.rack+" "+b.slot).toLowerCase(Locale.ROOT);
            if(!searchable.contains(q)) continue;
            found++; LinearLayout card=vertical(); card.setPadding(dp(14),dp(12),dp(14),dp(12)); card.setBackground(rounded(WHITE,12));
            card.addView(label(b.name+(b.vintage==null?"":" · "+b.vintage),19,INK,true));
            if(!b.producer.isEmpty()) card.addView(label(b.producer,14,MUTED,false));
            String loc=b.rack.isEmpty()?"Noch kein Lagerplatz":b.rack+" / "+b.slot;
            card.addView(label(loc,14,MUTED,false)); gap(card,5);
            card.addView(label(b.maturity(now)+(b.drinkFrom==null?"":" · "+b.drinkFrom+"–"+b.drinkUntil),14,WINE,true));
            if(b.priceCents!=null) card.addView(label("Kaufpreis CHF "+Bottle.price(b.priceCents),13,MUTED,false));
            card.setFocusable(true); card.setContentDescription(b.name+", Details bearbeiten"); card.setOnClickListener(v->form(b));
            list.addView(card,new LinearLayout.LayoutParams(-1,-2));gap(list,8);
        }
        if(found==0) { gap(list,24); list.addView(label(q.isEmpty()?(history?"Noch keine getrunkenen Flaschen.":"Dein Keller ist noch leer. Erfasse die erste Flasche."):"Keine passenden Flaschen.",16,MUTED,false)); }
    }
    private void form(Bottle bottle) {
        editing=true; base(); root.addView(label(bottle.id==0?"Flasche erfassen":"Flasche bearbeiten",25,WINE,true));
        LinearLayout body=scrollBody();
        int text=InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES;
        int number=InputType.TYPE_CLASS_NUMBER;
        EditText name=field(body,"Weinname *",bottle.name,text), producer=field(body,"Produzent",bottle.producer,text),
            vintage=field(body,"Jahrgang (leer bei NV)",str(bottle.vintage),number),
            rack=field(body,"Regal / Lagerbereich",bottle.rack,text), slot=field(body,"Einzelplatz (z. B. A-01)",bottle.slot,text);
        gap(body,18); body.addView(label("Trinkreife",20,INK,true));
        EditText from=field(body,"Trinkfenster von",str(bottle.drinkFrom),number),
            until=field(body,"Trinkfenster bis",str(bottle.drinkUntil),number),
            peakFrom=field(body,"Persönliches Fenster von",str(bottle.peakFrom),number),
            peakUntil=field(body,"Persönliches Fenster bis",str(bottle.peakUntil),number);
        addButton(body,"Persönliches Fenster vorschlagen",false,()->{
            try {
                Integer a=Bottle.year(val(from)),z=Bottle.year(val(until));
                if(a==null||z==null||a>z) throw new IllegalArgumentException("Zuerst ein gültiges Trinkfenster eingeben.");
                new AlertDialog.Builder(this).setTitle("Wann trinkst du den Wein am liebsten?")
                    .setItems(new String[]{"Eher jung","Ausgewogen","Eher gereift"},(d,w)->{
                        int[] p=Bottle.suggest(a,z,w);
                        peakFrom.setText(str(p[0]));peakUntil.setText(str(p[1]));
                        Toast.makeText(this,"Vorschlag – keine Reifeprognose",Toast.LENGTH_SHORT).show();
                    }).setNegativeButton("Abbrechen",null).show();
            } catch(Exception e){error(e.getMessage());}
        });
        body.addView(label("Unterteilt dein eingegebenes Trinkfenster nach Vorliebe; keine automatische Reifeprognose.",13,MUTED,false));
        EditText price=field(body,"Kaufpreis pro Flasche (CHF)",Bottle.price(bottle.priceCents),number|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText notes=field(body,"Verkostungsnotizen",bottle.notes,text|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        notes.setMinLines(3); notes.setGravity(android.view.Gravity.TOP);
        if(bottle.id!=0) {
            byte[] p=db.photo(bottle.id);
            if(p!=null) {
                Bitmap bit=BitmapFactory.decodeByteArray(p,0,p.length);
                if(bit!=null){gap(body,12);ImageView img=new ImageView(this);img.setImageBitmap(bit);img.setContentDescription("Etikettenfoto");img.setScaleType(ImageView.ScaleType.FIT_CENTER);body.addView(img,new LinearLayout.LayoutParams(-1,dp(220)));}
            }
        }
        gap(body,10);
        addButton(body,"Speichern",true,()->{
            try {
                Bottle b=new Bottle(); b.id=bottle.id;b.consumed=bottle.consumed;
                b.name=val(name);b.producer=val(producer);b.vintage=Bottle.year(val(vintage));
                b.rack=val(rack);b.slot=val(slot);b.drinkFrom=Bottle.year(val(from));b.drinkUntil=Bottle.year(val(until));
                b.peakFrom=Bottle.year(val(peakFrom));b.peakUntil=Bottle.year(val(peakUntil));
                b.priceCents=Bottle.cents(val(price));b.notes=val(notes); b.id=db.save(b);
                Toast.makeText(this,"Flasche gespeichert",Toast.LENGTH_SHORT).show();form(b);
            } catch(SQLiteConstraintException e){error("Dieser Einzelplatz ist bereits belegt. Wähle einen anderen Platz.");}
              catch(Exception e){error(e.getMessage());}
        });
        if(bottle.id!=0) {
            addButton(body,"Etikettenfoto auswählen (gespeicherte Flasche)",false,()->{
                new AlertDialog.Builder(this).setTitle("Foto hinzufügen").setMessage("Das Foto wird an die gespeicherte Version angehängt. Speichere geänderte Angaben zuerst.")
                    .setNegativeButton("Abbrechen",null).setPositiveButton("Foto auswählen",(d,w)->{
                        photoId=bottle.id; Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,PHOTO);
                    }).show();
            });
            if(!bottle.consumed) addButton(body,"Als getrunken markieren",false,()->new AlertDialog.Builder(this).setTitle("Flasche getrunken?")
                .setMessage("Die gespeicherten Angaben bleiben im Archiv. Der Regalplatz wird frei. Noch ungespeicherte Änderungen werden verworfen.")
                .setNegativeButton("Abbrechen",null).setPositiveButton("Getrunken",(d,w)->{db.consume(bottle.id);home();}).show());
            addButton(body,"Flasche löschen",false,()->new AlertDialog.Builder(this).setTitle("Flasche endgültig löschen?")
                .setMessage("Auch das Foto und die Notizen werden entfernt.").setNegativeButton("Abbrechen",null)
                .setPositiveButton("Löschen",(d,w)->{db.delete(bottle.id);home();}).show());
        } else {
            gap(body,8);body.addView(label("Nach dem Speichern kannst du ein Etikettenfoto hinzufügen.",14,MUTED,false));
        }
        addButton(body,"Zurück zur Übersicht",false,this::confirmBack);
        gap(body,12); root.setFocusableInTouchMode(true);root.requestFocus();
    }
    private void confirmBack() { new AlertDialog.Builder(this).setTitle("Zur Übersicht?").setMessage("Nicht gespeicherte Änderungen gehen verloren.").setNegativeButton("Weiter bearbeiten",null).setPositiveButton("Zurück",(d,w)->home()).show(); }
    @Override public void onBackPressed() { if(editing) confirmBack(); else super.onBackPressed(); }
    private void backupMenu() {
        new AlertDialog.Builder(this).setTitle("Lokale Datensicherung")
          .setItems(new String[]{"Backup exportieren","Backup wiederherstellen"},(d,w)->{
            if(w==0) {
                Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType("application/json");i.addCategory(Intent.CATEGORY_OPENABLE);
                i.putExtra(Intent.EXTRA_TITLE,"Kellerklar-Backup.json");
                new AlertDialog.Builder(this).setTitle("Backup exportieren").setMessage("Die JSON-Datei enthält Bestand, Archiv, Notizen und Fotos unverschlüsselt. Bewahre sie an einem sicheren Ort ausserhalb der App auf.")
                    .setNegativeButton("Abbrechen",null).setPositiveButton("Speicherort auswählen",(a,b)->startActivityForResult(i,EXPORT)).show();
            } else {
                Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("application/json");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,IMPORT);
            }
          }).setNegativeButton("Schliessen",null).show();
    }
    private byte[] readLimited(Uri uri) throws IOException {
        try(InputStream in=getContentResolver().openInputStream(uri);ByteArrayOutputStream out=new ByteArrayOutputStream()) {
            if(in==null) throw new IOException("Datei konnte nicht geöffnet werden.");
            byte[] buffer=new byte[8192];int n;
            while((n=in.read(buffer))!=-1){if(out.size()+n>MAX_BACKUP) throw new IOException("Sicherung ist grösser als 24 MB.");out.write(buffer,0,n);}
            return out.toByteArray();
        }
    }
    private byte[] image(Uri uri) throws IOException {
        BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;
        try(InputStream in=getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,opt);}
        if(opt.outWidth<=0||opt.outHeight<=0) throw new IOException("Bild konnte nicht gelesen werden.");
        int sample=1;while(Math.max(opt.outWidth,opt.outHeight)/sample>1600)sample*=2;
        opt.inJustDecodeBounds=false;opt.inSampleSize=sample;
        Bitmap bmp;try(InputStream in=getContentResolver().openInputStream(uri)){bmp=BitmapFactory.decodeStream(in,null,opt);}
        if(bmp==null) throw new IOException("Bild konnte nicht geöffnet werden.");
        try {
            for(int quality=85;quality>=25;quality-=15) {
                ByteArrayOutputStream out=new ByteArrayOutputStream();bmp.compress(Bitmap.CompressFormat.JPEG,quality,out);
                if(out.size()<=500000&&out.size()>0)return out.toByteArray();
            }
            throw new IOException("Bild ist zu gross. Bitte ein kleineres Foto auswählen.");
        } finally {bmp.recycle();}
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();
        try {
            if(request==PHOTO){db.photo(photoId,image(uri));Toast.makeText(this,"Foto gespeichert",Toast.LENGTH_SHORT).show();home();}
            else if(request==EXPORT) {
                byte[] backup=db.exportBackup().toString().getBytes(StandardCharsets.UTF_8);
                if(backup.length>MAX_BACKUP) throw new IOException("Backup ist für diese Alpha-Version zu gross (24 MB).");
                try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")) {
                    if(out==null)throw new IOException("Datei konnte nicht geschrieben werden.");out.write(backup);
                }
                Toast.makeText(this,"Backup gespeichert",Toast.LENGTH_LONG).show();
            } else if(request==IMPORT) {
                JSONObject backup=new JSONObject(new String(readLimited(uri),StandardCharsets.UTF_8));
                int count=backup.getJSONArray("bottles").length();
                new AlertDialog.Builder(this).setTitle("Bestand ersetzen?")
                    .setMessage("Die Sicherung enthält "+count+" Flaschen. Alle aktuellen Flaschen, Notizen und Fotos werden ersetzt. Exportiere zuerst ein Backup deines jetzigen Bestands.")
                    .setNegativeButton("Abbrechen",null).setPositiveButton("Wiederherstellen",(d,w)->{
                        try{db.restoreBackup(backup);history=false;query="";home();Toast.makeText(this,"Backup wiederhergestellt",Toast.LENGTH_LONG).show();}
                        catch(Exception e){error("Wiederherstellung fehlgeschlagen. Der alte Bestand bleibt erhalten. "+e.getMessage());}
                    }).show();
            }
        } catch(Exception e){error(e.getMessage());}
    }
    private void error(String msg) {new AlertDialog.Builder(this).setTitle("Hinweis").setMessage(msg==null?"Vorgang fehlgeschlagen.":msg).setPositiveButton("OK",null).show();}
}
