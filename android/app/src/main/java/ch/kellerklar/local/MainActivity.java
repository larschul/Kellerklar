// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.ClipData;
import android.provider.MediaStore;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.content.Intent;
import android.database.sqlite.SQLiteConstraintException;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Matrix;
import android.media.ExifInterface;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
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
import java.text.SimpleDateFormat;
import java.util.Date;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Arrays;
import java.util.TreeSet;
import java.util.Comparator;
import java.util.Locale;

public final class MainActivity extends Activity {
    private static final int BG=0xfff8f5f0, INK=0xff302b2b, MUTED=0xff726666, WINE=0xff69283c, WHITE=Color.WHITE;
    private static final int PHOTO=101, EXPORT=102, IMPORT=103, CAMERA=104, CSV=105;
    private CellarDb db;
    private LinearLayout root, list;
    private EditText search;
    private boolean history=false, editing=false;
    private interface Save { void run(boolean next); }
    private Bottle currentBottle;
    private byte[] pendingPicture;
    private ImageView photoPreview;
    private TextView photoStatus;
    private final ArrayList<EditText> draftFields=new ArrayList<>();
    private File draftPhoto(){return new File(getCacheDir(),"draft.jpg");}
    private File cameraFile(){return new File(getCacheDir(),CameraFileProvider.NAME);}
    private String query="";
    private List<Bottle> bottles=new ArrayList<>();
    private int visibleLimit=80;
    private final String[] filterNames={"Land","Region","Weintyp","Rebsorten","Regal","Jahrgang"};
    private String[] filters=new String[filterNames.length];
    private int maturityFilter=0, sortOrder=0;
    private Button filterButton;
    private EditText[] scanFields;
    private int scanToken=0;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        db=new CellarDb(this);
        if(state!=null) {
            history=state.getBoolean("history"); query=state.getString("query","");
            String[] saved=state.getStringArray("filters");
            if(saved!=null&&saved.length==filters.length)filters=saved;
            maturityFilter=state.getInt("maturityFilter"); sortOrder=state.getInt("sortOrder");
        }
        if(state!=null&&state.getBoolean("editing")) {
            Bottle b=new Bottle(); long id=state.getLong("bottleId");
            if(id!=0) for(Bottle item:db.list()) if(item.id==id){b=item;break;}
            if(id==0||b.id==id) {
                form(b,true);
                ArrayList<String> values=state.getStringArrayList("draft");
                if(values!=null&&values.size()==draftFields.size())
                    for(int i=0;i<values.size();i++)draftFields.get(i).setText(values.get(i));
                if(state.getBoolean("pendingPhoto")&&draftPhoto().isFile()){
                    try(FileInputStream in=new FileInputStream(draftPhoto());ByteArrayOutputStream out=new ByteArrayOutputStream()){
                        byte[] buf=new byte[8192]; int n;
                        while((n=in.read(buf))!=-1){if(out.size()+n>500000)throw new IOException();out.write(buf,0,n);}
                        pendingPicture=out.toByteArray(); refreshPhoto();
                    }catch(Exception e){error("Entwurfsfoto nicht wiederhergestellt. Bitte erneut auswählen.");}
                }
            } else home();
        } else home();
    }
    @Override public void onSaveInstanceState(Bundle out) {
        out.putBoolean("history",history); out.putString("query",query);
        out.putStringArray("filters",filters); out.putInt("maturityFilter",maturityFilter); out.putInt("sortOrder",sortOrder);
        out.putBoolean("editing",editing);
        if(editing&&currentBottle!=null){
            out.putLong("bottleId",currentBottle.id);
            ArrayList<String> values=new ArrayList<>();
            for(EditText e:draftFields)values.add(val(e));
            out.putStringArrayList("draft",values);out.putBoolean("pendingPhoto",pendingPicture!=null);
        }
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
        e.setMinHeight(dp(48)); parent.addView(e,new LinearLayout.LayoutParams(-1,-2)); if(editing)draftFields.add(e); return e;
    }
    private String val(EditText e) { return e.getText().toString(); }
    private static String str(Object o) { return o==null?"":o.toString(); }
    private LinearLayout scrollBody() {
        ScrollView scroll=new ScrollView(this); scroll.setFillViewport(true);
        LinearLayout body=vertical(); scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1)); return body;
    }
    private void home() {
        scanToken++; scanFields=null; editing=false; currentBottle=null; pendingPicture=null; draftFields.clear(); draftPhoto().delete(); cameraFile().delete(); base(); bottles=db.list();
        root.addView(label("Kellerklar",30,WINE,true));
        int active=0, priced=0; long total=0;
        for(Bottle b:bottles) if(!b.consumed) { active++; if(b.priceCents!=null){priced++;total+=b.priceCents;} }
        root.addView(label(active+" Flaschen  ·  "+(priced==0?"Kein Kaufpreis erfasst":"CHF "+Bottle.price(total)+" Kaufpreise ("+priced+")"),14,MUTED,false));
        gap(root,12);
        pair(root,button("+ Erfassen",true,()->form(new Bottle())),button("Datensicherung",false,this::backupMenu));
        gap(root,8);
        pair(root,button("Bestand",!history,()->{history=false;home();}),button("Getrunken",history,()->{history=true;home();}));
        search=new EditText(this); search.setSingleLine(true); search.setHint("Wein, Produzent, Herkunft, Jahr suchen");
        search.setText(query); search.setTextColor(INK); search.setTextSize(15);
        search.setBackground(rounded(WHITE,10)); search.setPadding(dp(12),dp(10),dp(12),dp(10));
        gap(root,10); root.addView(search,new LinearLayout.LayoutParams(-1,dp(48))); gap(root,8);
        filterButton=button("Filter & Sortierung",false,this::filterDialog);
        root.addView(filterButton,new LinearLayout.LayoutParams(-1,dp(48))); gap(root,8);
        list=scrollBody(); visibleLimit=80; showResults();
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){query=s.toString();visibleLimit=80;showResults();}
            public void afterTextChanged(Editable e){}
        });
        root.setFocusableInTouchMode(true); root.requestFocus();
    }
    private String filterValue(Bottle b,int i) {
        switch(i) {
            case 0:return b.country;
            case 1:return b.region;
            case 2:return b.wineType;
            case 3:return b.grapes;
            case 4:return b.rack;
            default:return str(b.vintage);
        }
    }
    private int activeFilters() {
        int count=!history&&maturityFilter!=0?1:0;
        for(String filter:filters)if(filter!=null)count++;
        return count;
    }
    private Spinner spinner(LinearLayout parent,String title,List<String> options,int selected) {
        parent.addView(label(title,14,INK,true));
        Spinner spin=new Spinner(this);
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,options);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spin.setAdapter(adapter); spin.setSelection(Math.max(0,selected));
        parent.addView(spin,new LinearLayout.LayoutParams(-1,dp(48)));
        gap(parent,8); return spin;
    }
    private void filterDialog() {
        ScrollView scroll=new ScrollView(this); LinearLayout body=vertical();
        body.setPadding(dp(20),dp(12),dp(20),dp(12)); scroll.addView(body);
        ArrayList<Spinner> selectors=new ArrayList<>();
        ArrayList<List<String>> values=new ArrayList<>();
        for(int i=0;i<filters.length;i++) {
            TreeSet<String> available=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            for(Bottle b:bottles)if(b.consumed==history)available.add(filterValue(b,i));
            if(filters[i]!=null)available.add(filters[i]);
            List<String> data=new ArrayList<>();data.add(null);data.addAll(available);
            ArrayList<String> display=new ArrayList<>();
            int selected=0;
            for(int j=0;j<data.size();j++){
                String val=data.get(j);
                display.add(val==null?"Alle":val.isEmpty()?"Nicht erfasst / NV":val);
                if(val!=null&&filters[i]!=null&&val.equalsIgnoreCase(filters[i]))selected=j;
            }
            values.add(data);selectors.add(spinner(body,filterNames[i],display,selected));
        }
        Spinner maturity=history?null:spinner(body,"Trinkreife",Arrays.asList(Bottle.MATURITY_FILTERS),maturityFilter);
        Spinner sorting=spinner(body,"Sortieren nach",Arrays.asList("Weinname A–Z","Trinkfenster endet zuerst","Jahrgang (älteste zuerst)","Land / Region","Produzent A–Z"),sortOrder);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Filter & Sortierung").setView(scroll)
            .setNegativeButton("Abbrechen",null).setNeutralButton("Zurücksetzen",(d,w)->{
                Arrays.fill(filters,null);maturityFilter=0;sortOrder=0;visibleLimit=80;showResults();
            }).setPositiveButton("Anwenden",(d,w)->{
                for(int i=0;i<filters.length;i++)filters[i]=values.get(i).get(selectors.get(i).getSelectedItemPosition());
                if(maturity!=null)maturityFilter=maturity.getSelectedItemPosition();
                sortOrder=sorting.getSelectedItemPosition();visibleLimit=80;showResults();
            }).create();
        dialog.show();
    }
    private void showResults() {
        list.removeAllViews(); int now=Calendar.getInstance().get(Calendar.YEAR);
        List<Bottle> matches=new ArrayList<>();
        for(Bottle b:bottles) {
            if(b.consumed!=history||!b.matchesSearch(query)||(!history&&!b.matchesMaturity(maturityFilter,now)))continue;
            boolean ok=true;
            for(int i=0;i<filters.length;i++) if(!Bottle.matchesValue(filterValue(b,i),filters[i])){ok=false;break;}
            if(ok)matches.add(b);
        }
        Comparator<Bottle> byName=Comparator.comparing(b->Bottle.normalize(b.name));
        Comparator<Bottle> order=byName;
        switch(sortOrder) {
            case 1:order=Comparator.comparingInt(b->b.drinkUntil==null?Integer.MAX_VALUE:b.drinkUntil);break;
            case 2:order=Comparator.comparingInt(b->b.vintage==null?Integer.MAX_VALUE:b.vintage);break;
            case 3:order=Comparator.<Bottle,String>comparing(b->Bottle.normalize(b.country)).thenComparing(b->Bottle.normalize(b.region));break;
            case 4:order=Comparator.comparing(b->Bottle.normalize(b.producer));break;
        }
        matches.sort(order.thenComparing(byName).thenComparingLong(b->b.id));
        filterButton.setText("Filter & Sortierung"+(activeFilters()==0?"":" ("+activeFilters()+")"));
        int found=matches.size();
        list.addView(label(found+" "+(found==1?"Flasche":"Flaschen"),14,MUTED,true));gap(list,8);
        for(int i=0;i<Math.min(found,visibleLimit);i++) {
            Bottle b=matches.get(i); LinearLayout card=vertical();card.setPadding(dp(14),dp(12),dp(14),dp(12));card.setBackground(rounded(WHITE,12));
            card.addView(label(b.name+(b.vintage==null?"":" · "+b.vintage),19,INK,true));
            if(!b.producer.isEmpty())card.addView(label(b.producer,14,MUTED,false));
            String origin=b.country+(b.country.isEmpty()||b.region.isEmpty()?"":" · ")+b.region;
            if(!origin.isEmpty())card.addView(label(origin,14,MUTED,false));
            if(!b.wineType.isEmpty()||!b.grapes.isEmpty())card.addView(label(b.wineType+(b.wineType.isEmpty()||b.grapes.isEmpty()?"":" · ")+b.grapes,13,MUTED,false));
            String loc=b.rack.isEmpty()?"Noch kein Lagerplatz":b.rack+" / "+b.slot;
            card.addView(label(loc,14,MUTED,false));gap(card,5);
            card.addView(label(b.maturity(now)+(b.drinkFrom==null?"":" · "+b.drinkFrom+"–"+b.drinkUntil),14,WINE,true));
            if(b.priceCents!=null)card.addView(label("Kaufpreis CHF "+Bottle.price(b.priceCents),13,MUTED,false));
            card.setFocusable(true);card.setContentDescription(b.name+", Details bearbeiten");card.setOnClickListener(v->form(b));
            list.addView(card,new LinearLayout.LayoutParams(-1,-2));gap(list,8);
        }
        if(found>visibleLimit)addButton(list,"Weitere "+Math.min(80,found-visibleLimit)+" von "+found+" anzeigen",false,()->{visibleLimit+=80;showResults();});
        if(found==0){gap(list,24);list.addView(label(query.trim().isEmpty()&&activeFilters()==0?(history?"Noch keine getrunkenen Flaschen.":"Dein Keller ist noch leer. Erfasse die erste Flasche."):"Keine passenden Flaschen.",16,MUTED,false));}
    }
    private void form(Bottle bottle){form(bottle,false);}
    private void form(Bottle bottle,boolean restoreDraft) {
        scanToken++; scanFields=null; editing=true; currentBottle=bottle; pendingPicture=null; draftFields.clear();
        if(!restoreDraft){draftPhoto().delete();cameraFile().delete();}
        base(); root.addView(label(bottle.id==0?"Flasche erfassen":"Flasche bearbeiten",25,WINE,true));
        LinearLayout body=scrollBody();
        int text=InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES;
        int number=InputType.TYPE_CLASS_NUMBER;
        pair(body,button("Etikett fotografieren",true,this::takePhoto),button("Foto auswählen",false,this::pickPhoto));
        photoStatus=label("",14,MUTED,false);body.addView(photoStatus);
        photoPreview=new ImageView(this);photoPreview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        photoPreview.setContentDescription("Etikettenfoto");body.addView(photoPreview,new LinearLayout.LayoutParams(-1,dp(180)));
        addButton(body,"Text aus Foto übernehmen",false,()->{
            byte[] picture=pendingPicture!=null?pendingPicture:(currentBottle!=null&&currentBottle.id!=0?db.photo(currentBottle.id):null);
            if(picture==null){error("Zuerst Etikett fotografieren oder Foto auswählen.");return;}scanPhoto(picture);
        });
        refreshPhoto();
        EditText name=field(body,"Weinname *",bottle.name,text), producer=field(body,"Produzent",bottle.producer,text),
            vintage=field(body,"Jahrgang (leer bei NV)",str(bottle.vintage),number),
            country=field(body,"Land",bottle.country,text), region=field(body,"Region",bottle.region,text),
            grapes=field(body,"Rebsorten (optional)",bottle.grapes,text), wineType=field(body,"Weintyp (z. B. Rotwein)",bottle.wineType,text),
            rack=field(body,"Regal / Lagerbereich",bottle.rack,text), slot=field(body,"Einzelplatz / Startplatz (z. B. A-01)",bottle.slot,text);
        scanFields=new EditText[]{name,producer,vintage,country,region};
        EditText quantity=bottle.id==0?field(body,"Anzahl identischer Flaschen (1–200)","1",number):null;
        if(quantity!=null)body.addView(label("Bei mehreren Flaschen: fortlaufende Plätze ab Startplatz, z. B. A-01 bis A-06. Ohne Regal und Platz ebenfalls möglich.",13,MUTED,false));
        gap(body,12);
        LinearLayout details=vertical();
        addButton(body,"Weitere Angaben / Trinkreife",false,()->details.setVisibility(details.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE));
        body.addView(details);details.setVisibility(bottle.id==0?View.GONE:View.VISIBLE);
        body=details;
        body.addView(label("Trinkreife",20,INK,true));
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
        Save save=next->{
            try {
                Bottle b=new Bottle(); b.id=bottle.id;b.consumed=bottle.consumed;
                b.name=val(name);b.producer=val(producer);b.vintage=Bottle.year(val(vintage));
                b.country=val(country);b.region=val(region);b.grapes=val(grapes);b.wineType=val(wineType);
                b.rack=val(rack);b.slot=val(slot);b.drinkFrom=Bottle.year(val(from));b.drinkUntil=Bottle.year(val(until));
                b.peakFrom=Bottle.year(val(peakFrom));b.peakUntil=Bottle.year(val(peakUntil));
                b.priceCents=Bottle.cents(val(price));b.notes=val(notes);
                int count=quantity==null?1:Bottle.quantity(val(quantity));
                b.id=db.saveBatch(b,count,pendingPicture);
                Toast.makeText(this,count==1?"Flasche gespeichert":count+" Flaschen gespeichert",Toast.LENGTH_SHORT).show();
                ((InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(root.getWindowToken(),0);
                if(next){
                    Bottle fresh=new Bottle();
                    try {if(!b.rack.isEmpty()&&!b.slot.isEmpty()){
                        fresh.slot=Bottle.batchSlot(b.slot,count);fresh.rack=b.rack;
                    }}catch(IllegalArgumentException ignored){}
                    form(fresh);
                }else{history=b.consumed;query="";Arrays.fill(filters,null);maturityFilter=0;home();}
            } catch(SQLiteConstraintException e){error("Mindestens ein Einzelplatz ist bereits belegt. Keine Flasche wurde gespeichert.");}
              catch(Exception e){error(e.getMessage());}
        };
        if(bottle.id!=0) {
            if(!bottle.consumed) addButton(body,"Als getrunken markieren",false,()->new AlertDialog.Builder(this).setTitle("Flasche getrunken?")
                .setMessage("Die gespeicherten Angaben bleiben im Archiv. Der Regalplatz wird frei. Noch ungespeicherte Änderungen werden verworfen.")
                .setNegativeButton("Abbrechen",null).setPositiveButton("Getrunken",(d,w)->{db.consume(bottle.id);home();}).show());
            addButton(body,"Flasche löschen",false,()->new AlertDialog.Builder(this).setTitle("Flasche endgültig löschen?")
                .setMessage("Auch das Foto und die Notizen werden entfernt.").setNegativeButton("Abbrechen",null)
                .setPositiveButton("Löschen",(d,w)->{db.delete(bottle.id);home();}).show());
        }
        gap(root,8);
        if(bottle.id==0)pair(root,button("Speichern",true,()->save.run(false)),button("Speichern & weiter",true,()->save.run(true)));
        else addButton(root,"Speichern",true,()->save.run(false));
        addButton(root,"Zurück zur Übersicht",false,this::confirmBack);
        root.setFocusableInTouchMode(true);root.requestFocus();
    }
    private void refreshPhoto(){
        byte[] data=pendingPicture!=null?pendingPicture:(currentBottle!=null&&currentBottle.id!=0?db.photo(currentBottle.id):null);
        Bitmap bitmap=data==null?null:BitmapFactory.decodeByteArray(data,0,data.length);
        photoPreview.setImageBitmap(bitmap);photoPreview.setVisibility(bitmap==null?View.GONE:View.VISIBLE);
        photoStatus.setText(bitmap==null?"Kein Etikettenfoto (optional)":pendingPicture!=null?"Foto bereit – wird mit Flasche(n) gespeichert":"Gespeichertes Etikettenfoto");
    }
    private void scanPhoto(byte[] picture) {
        if(scanFields==null)return;
        final int token=++scanToken;
        Bitmap bitmap=BitmapFactory.decodeByteArray(picture,0,picture.length);
        if(bitmap==null){error("Foto nicht lesbar.");return;}
        photoStatus.setText("Etikett wird auf dem Gerät gelesen …");
        TextRecognizer recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        recognizer.process(InputImage.fromBitmap(bitmap,0)).addOnCompleteListener(task->{
            recognizer.close();bitmap.recycle();
            if(isFinishing()||isDestroyed()||!editing||token!=scanToken)return;
            refreshPhoto();
            if(!task.isSuccessful()){error("Texterkennung fehlgeschlagen. Foto bleibt erhalten; Angaben können manuell erfasst werden.");return;}
            String raw=task.getResult().getText();
            LabelScan scan=new LabelScan(raw,Calendar.getInstance().get(Calendar.YEAR));
            if(scan.lines.isEmpty()){error("Kein Text erkannt. Fotografiere das Etikett frontal und bei gutem Licht.");return;}
            reviewScan(scan);
        });
    }
    private EditText proposal(LinearLayout parent,String title,String value) {
        parent.addView(label(title,14,INK,true));
        EditText field=new EditText(this);field.setSingleLine(true);field.setText(value);
        parent.addView(field,new LinearLayout.LayoutParams(-1,-2));gap(parent,8);return field;
    }
    private void reviewScan(LabelScan scan) {
        if(scanFields==null)return;
        final EditText[] target=scanFields;
        ScrollView view=new ScrollView(this);LinearLayout body=vertical();
        body.setPadding(dp(20),dp(10),dp(20),dp(10));view.addView(body);
        body.addView(label("Wähle die passenden Zeilen und prüfe alle Vorschläge. Bestehende Angaben bleiben erhalten, sofern du hier nichts Neues auswählst.",14,MUTED,false));gap(body,12);
        ArrayList<String> lines=new ArrayList<>();lines.add("Nicht übernehmen");lines.addAll(scan.lines);
        Spinner wine=spinner(body,"Weinname – Textzeile",lines,0);
        Spinner producer=spinner(body,"Produzent – Textzeile",lines,0);
        EditText year=proposal(body,"Jahrgang (Vorschlag)",val(target[2]).trim().isEmpty()?scan.year:"");
        year.setInputType(InputType.TYPE_CLASS_NUMBER);
        EditText country=proposal(body,"Land (Vorschlag)",val(target[3]).trim().isEmpty()?scan.country:"");
        EditText region=proposal(body,"Region (Vorschlag)",val(target[4]).trim().isEmpty()?scan.region:"");
        body.addView(label("Unbekannte Angaben leer lassen. Die Fotoerkennung ist kein Abgleich mit einer Weindatenbank.",13,MUTED,false));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Etikett prüfen").setView(view)
            .setNegativeButton("Nur Foto behalten",null).setPositiveButton("Übernehmen",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(target!=scanFields){dialog.dismiss();return;}
            try{Bottle.year(val(year));}catch(IllegalArgumentException e){year.setError(e.getMessage());return;}
            int a=wine.getSelectedItemPosition(),b=producer.getSelectedItemPosition();
            if(a>0)target[0].setText(lines.get(a));if(b>0)target[1].setText(lines.get(b));
            EditText[] proposals={year,country,region};
            for(int i=0;i<proposals.length;i++)if(!val(proposals[i]).trim().isEmpty())target[i+2].setText(val(proposals[i]).trim());
            dialog.dismiss();
        }));
        dialog.show();
    }
    private void pickPhoto(){
        try{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,PHOTO);}
        catch(Exception e){error("Fotoauswahl nicht verfügbar.");}
    }
    private void takePhoto(){
        try {
            cameraFile().delete();
            Uri uri=CameraFileProvider.uri(getPackageName());
            Intent i=new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            i.putExtra(MediaStore.EXTRA_OUTPUT,uri);
            i.setClipData(ClipData.newRawUri("Etikettenfoto",uri));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            startActivityForResult(i,CAMERA);
        }catch(Exception e){error("Kamera nicht verfügbar. Nimm ein Foto mit der Kamera-App auf und wähle es anschliessend aus.");}
    }
    private void confirmBack() { new AlertDialog.Builder(this).setTitle("Zur Übersicht?").setMessage("Nicht gespeicherte Änderungen gehen verloren.").setNegativeButton("Weiter bearbeiten",null).setPositiveButton("Zurück",(d,w)->home()).show(); }
    @Override public void onBackPressed() { if(editing) confirmBack(); else super.onBackPressed(); }
    private void backupMenu() {
        new AlertDialog.Builder(this).setTitle("Lokale Datensicherung")
          .setItems(new String[]{"Vollständiges Backup (JSON)","Excel-Liste (CSV, ohne Fotos)","Backup wiederherstellen"},(d,w)->{
            if(w<2){
                Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType(w==0?"application/json":"text/csv");i.addCategory(Intent.CATEGORY_OPENABLE);
                String stamp=new SimpleDateFormat("yyyyMMdd-HHmmss",Locale.ROOT).format(new Date());
                i.putExtra(Intent.EXTRA_TITLE,"Kellerklar-"+stamp+(w==0?".json":".csv"));
                new AlertDialog.Builder(this).setTitle(w==0?"Backup exportieren":"Liste exportieren").setMessage("Die Datei enthält private Daten unverschlüsselt. Bewahre sie ausserhalb der App sicher auf. "+(w==0?"JSON enthält auch Fotos und kann wiederhergestellt werden.":"CSV dient als zusätzliche lesbare Liste, nicht zur vollständigen Wiederherstellung."))
                    .setNegativeButton("Abbrechen",null).setPositiveButton("Speicherort auswählen",(a,b)->startActivityForResult(i,w==0?EXPORT:CSV)).show();
            }else{
                Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("application/json");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,IMPORT);
            }
          }).setNegativeButton("Schliessen",null).show();
    }
    private void transfer(Uri uri,int request){
        ProgressDialog progress=new ProgressDialog(this);progress.setMessage(request==IMPORT?"Sicherung wird wiederhergestellt …":"Datei wird gespeichert …");
        progress.setCancelable(false);progress.show();
        new Thread(()->{
            String message;boolean ok=false;
            try(CellarDb storage=new CellarDb(getApplicationContext())){
                if(request==IMPORT){
                    InputStream in=getContentResolver().openInputStream(uri);
                    if(in==null)throw new IOException("Datei nicht lesbar.");
                    try(Reader reader=new BufferedReader(new InputStreamReader(in,StandardCharsets.UTF_8))){
                        message=storage.restoreBackup(reader)+" Flaschen wiederhergestellt.";
                    }
                }else{
                    OutputStream os=getContentResolver().openOutputStream(uri,"wt");
                    if(os==null)throw new IOException("Datei nicht beschreibbar.");
                    try(Writer out=new BufferedWriter(new OutputStreamWriter(os,StandardCharsets.UTF_8))){
                        if(request==EXPORT)storage.exportBackup(out);else storage.exportCsv(out);
                    }
                    message=request==EXPORT?"Backup gespeichert.":"Excel-Liste gespeichert.";
                }
                ok=true;
            }catch(Exception e){message=(request==IMPORT?"Wiederherstellung fehlgeschlagen. Alter Bestand bleibt erhalten. ":"Export fehlgeschlagen. Die Zieldatei kann unvollständig sein. ")+e.getMessage();}
            final String result=message;final boolean success=ok;
            runOnUiThread(()->{if(isFinishing()||isDestroyed())return;progress.dismiss();
                if(success){if(request==IMPORT){history=false;query="";Arrays.fill(filters,null);maturityFilter=0;home();}Toast.makeText(this,result,Toast.LENGTH_LONG).show();}
                else error(result);
            });
        }).start();
    }
    private byte[] image(Uri uri) throws IOException {
        int orientation=ExifInterface.ORIENTATION_NORMAL;
        try(InputStream in=getContentResolver().openInputStream(uri)){
            if(in!=null)orientation=new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL);
        }catch(IOException ignored){}
        BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;
        try(InputStream in=getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,opt);}
        if(opt.outWidth<=0||opt.outHeight<=0) throw new IOException("Bild konnte nicht gelesen werden.");
        int sample=1;while((Math.max(opt.outWidth,opt.outHeight)+(long)sample-1)/sample>1600)sample*=2;
        opt.inJustDecodeBounds=false;opt.inSampleSize=sample;
        Bitmap bmp;try(InputStream in=getContentResolver().openInputStream(uri)){bmp=BitmapFactory.decodeStream(in,null,opt);}
        if(bmp==null) throw new IOException("Bild konnte nicht geöffnet werden.");
        try {
            Matrix transform=new Matrix();
            switch(orientation){
                case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:transform.setScale(-1,1);break;
                case ExifInterface.ORIENTATION_ROTATE_180:transform.setRotate(180);break;
                case ExifInterface.ORIENTATION_FLIP_VERTICAL:transform.setScale(1,-1);break;
                case ExifInterface.ORIENTATION_TRANSPOSE:transform.setRotate(90);transform.postScale(-1,1);break;
                case ExifInterface.ORIENTATION_ROTATE_90:transform.setRotate(90);break;
                case ExifInterface.ORIENTATION_TRANSVERSE:transform.setRotate(-90);transform.postScale(-1,1);break;
                case ExifInterface.ORIENTATION_ROTATE_270:transform.setRotate(270);break;
            }
            if(!transform.isIdentity()){
                Bitmap corrected=Bitmap.createBitmap(bmp,0,0,bmp.getWidth(),bmp.getHeight(),transform,true);
                if(corrected!=bmp){bmp.recycle();bmp=corrected;}
            }
            for(int quality=85;quality>=25;quality-=15) {
                ByteArrayOutputStream out=new ByteArrayOutputStream();bmp.compress(Bitmap.CompressFormat.JPEG,quality,out);
                if(out.size()<=500000&&out.size()>0)return out.toByteArray();
            }
            throw new IOException("Bild ist zu gross. Bitte ein kleineres Foto auswählen.");
        } finally {bmp.recycle();}
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request==CAMERA)revokeUriPermission(CameraFileProvider.uri(getPackageName()),Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        if(result!=RESULT_OK){if(request==CAMERA)cameraFile().delete();return;}
        Uri uri=data==null?null:data.getData();
        try {
            if(request==PHOTO||request==CAMERA){
                if(!editing)throw new IOException("Erfassungsentwurf nicht verfügbar. Bitte erneut auswählen.");
                if(request==CAMERA)uri=CameraFileProvider.uri(getPackageName());
                if(uri==null)throw new IOException("Kein Foto erhalten.");
                byte[] picture=image(uri);
                try(FileOutputStream out=new FileOutputStream(draftPhoto())){out.write(picture);}
                pendingPicture=picture;refreshPhoto();scanPhoto(picture);
            }else if(uri!=null&&(request==EXPORT||request==CSV))transfer(uri,request);
            else if(uri!=null&&request==IMPORT){
                final Uri backupUri=uri;
                new AlertDialog.Builder(this).setTitle("Bestand ersetzen?")
                    .setMessage("Alle aktuellen Flaschen, Notizen und Fotos werden durch die Datei ersetzt. Exportiere zuerst ein Backup deines jetzigen Bestands.")
                    .setNegativeButton("Abbrechen",null).setPositiveButton("Wiederherstellen",(d,w)->transfer(backupUri,IMPORT)).show();
            }
        }catch(Exception e){error(e.getMessage());}
        finally{if(request==CAMERA)cameraFile().delete();}
    }
    private void error(String msg) {new AlertDialog.Builder(this).setTitle("Hinweis").setMessage(msg==null?"Vorgang fehlgeschlagen.":msg).setPositiveButton("OK",null).show();}
}


