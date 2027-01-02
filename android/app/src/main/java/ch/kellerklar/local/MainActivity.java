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
import android.view.Gravity;
import android.view.WindowInsets;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Calendar;
import java.util.List;
import java.util.Arrays;
import java.util.TreeSet;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Locale;

public final class MainActivity extends Activity {
    private static final int URGENT=0xffa1252e, SOON=0xff9a620a, READY=0xff276344;
    private static final int BG=0xfff7f5f1, INK=0xff282323, MUTED=0xff746b67, WINE=0xff713c4b, WHITE=0xfffffdf9;
    private static final int LINE=0xffe6e0d9, SOFT=0xfff0e6e8, RACK_INK=0xff33443a, HERO=0xffefe4e4;
    private static final int PHOTO=101, EXPORT=102, IMPORT=103, CAMERA=104, CSV=105, MODEL_IMPORT=106, RESEARCH_IMPORT=107;
    private CellarDb db;
    private String researchImportCellar;
    private boolean researchImportPending;
    private LinearLayout root, list;
    private EditText search;
    private boolean history=false, editing=false, dashboard=true, morePage=false, racksPage=false;
    private String dashboardRack=null;
    private interface Save { void run(boolean next); }
    private Bottle currentBottle;
    private byte[] pendingPicture;
    private ImageView photoPreview;
    private TextView photoStatus;
    private final ArrayList<EditText> draftFields=new ArrayList<>();
    private File draftPhoto(){return new File(getCacheDir(),"draft.jpg");}
    private File cameraFile(){return new File(getCacheDir(),CameraFileProvider.NAME);}
    private String query="";
    private String selectedCellar=null;
    private List<Bottle> bottles=new ArrayList<>();
    private static final int PAGE_SIZE=36;
    private int visibleLimit=PAGE_SIZE;
    // A temporary selection never includes hidden or differently grouped results.
    private static final int MAX_BULK_GROUPS=100;
    private boolean bulkMode;
    private final LinkedHashSet<Long> bulkSelected=new LinkedHashSet<>();
    private List<List<Bottle>> bulkCards=Collections.emptyList();
    private final HashMap<Long,CheckBox> bulkChecks=new HashMap<>();
    private final HashMap<Long,View> bulkHighlights=new HashMap<>();
    private LinearLayout bulkBar,mainNavigation;
    private TextView bulkCount;
    private Button bulkAll,bulkContinue;
    private boolean statistics=false;
    private String returnRackCellar,returnRackName,returnPhysicalRackName;
    private RackZoomViewport.Position returnRackPosition;
    private boolean returnRackCompact;
    private Runnable pendingSearch;
    private final java.util.concurrent.ExecutorService thumbnailWorker=java.util.concurrent.Executors.newSingleThreadExecutor();
    private java.util.concurrent.Future<?> thumbnailJob;
    private volatile int thumbnailGeneration;
    private final android.util.LruCache<Long,Bitmap> thumbnailCache=new android.util.LruCache<Long,Bitmap>(12*1024*1024){
        @Override protected int sizeOf(Long key,Bitmap image){return image.getByteCount();}
    };
    private final HashSet<Long> thumbnailMissing=new HashSet<>();
    private ScrollView currentScroll;
    private int inventoryScroll,inventoryLimit=PAGE_SIZE;
    private ArrayList<String> initialDraft;
    private boolean initialShared;
    private boolean formDirty(){
        if(pendingPicture!=null||!extraVintages.isEmpty()||sharedBox!=null&&sharedBox.isChecked()!=initialShared)return true;
        if(initialDraft==null||draftFields.size()<initialDraft.size())return true;
        for(int i=0;i<initialDraft.size();i++)if(!initialDraft.get(i).equals(val(draftFields.get(i))))return true;
        return false;
    }
    private android.content.SharedPreferences uiPrefs(){return getSharedPreferences("kellerklar_ui",MODE_PRIVATE);}
    private void cancelSearch(){
        if(pendingSearch!=null&&search!=null)search.removeCallbacks(pendingSearch);
        pendingSearch=null;
    }
    private final String[] filterNames={"Land","Region","Weintyp","Rebsorten","Regal","Jahrgang","Fach / Platz","Produzent","Marktwert","Datenqualität","Kaufquelle"};
    private String[] filters=new String[filterNames.length];
    private int maturityFilter=0, sortOrder=0;
    private Button sortButton;
    private Button filterButton;
    private LinearLayout activeFilterStrip,quickTypeStrip;
    private static final class InventorySession {
        final String query;final String[] filters;final int maturity,sort,scroll,limit;
        InventorySession(String q,String[] f,int m,int s,int y,int l){query=q;filters=f.clone();maturity=m;sort=s;scroll=y;limit=l;}
    }
    private final java.util.HashMap<String,InventorySession> inventorySessions=new java.util.HashMap<>();
    private EditText[] scanFields;
    private EditText scanSource;
    private String lastScanQuery="";
    private File scanPhotoFile(){return new File(getCacheDir(),"scan-hi.jpg");}
    private File sharePhotoFile(){return new File(getCacheDir(),CameraFileProvider.SHARE);}
    private int scanToken=0;
    private LocalVisionClient localVision;
    private EditText scanDrinkFrom,scanDrinkUntil;
    private java.util.concurrent.atomic.AtomicBoolean modelCancel;
    private boolean downloadingModel=false;
    private boolean serialCapture=false,scanAfterPhoto=false;
    private Button readPhotoButton;
    private Button serialButton;
    private TextView serialPlace;
    private EditText serialCellar,serialRack,serialSlot;
    private CheckBox sharedBox;
    private LinearLayout extraVintageContainer;
    private Button addVintageButton;
    private static final class VintageRow {
        final EditText year,quantity;
        VintageRow(EditText year,EditText quantity){this.year=year;this.quantity=quantity;}
    }
    private final ArrayList<VintageRow> extraVintages=new ArrayList<>();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        db=new CellarDb(this);
        selectedCellar=uiPrefs().getString("selectedCellar",null);
        if(state!=null) {
            researchImportCellar=state.getString("researchImportCellar");researchImportPending=state.getBoolean("researchImportPending");
            serialCapture=state.getBoolean("serialCapture");scanAfterPhoto=state.getBoolean("scanAfterPhoto");
            statistics=state.getBoolean("statistics");racksPage=state.getBoolean("racksPage");
            returnPhysicalRackName=state.getString("returnPhysicalRackName");returnRackCellar=state.getString("returnRackCellar");returnRackName=state.getString("returnRackName");
            history=state.getBoolean("history");dashboard=state.getBoolean("dashboard",!history);dashboardRack=state.getString("dashboardRack"); query=state.getString("query","");selectedCellar=state.getString("selectedCellar");
            String[] saved=state.getStringArray("filters");
            if(saved!=null&&saved.length==filters.length)filters=saved;
            maturityFilter=state.getInt("maturityFilter"); sortOrder=MarketRanking.clamp(state.getInt("sortOrder"));
        }
        if(state!=null&&state.getBoolean("editing")) {
            Bottle b=new Bottle(); long id=state.getLong("bottleId");
            if(id!=0) for(Bottle item:db.list()) if(item.id==id){b=item;break;}
            if(id==0||b.id==id) {
                form(b,true);
                ArrayList<String> values=state.getStringArrayList("draft");
                if(values!=null&&values.size()==draftFields.size())
                    for(int i=0;i<values.size();i++)draftFields.get(i).setText(values.get(i));
                if(sharedBox!=null)sharedBox.setChecked(state.getBoolean("sharedSlot",b.sharedSlot));
                ArrayList<String> extra=state.getStringArrayList("vintageDraft");
                if(extra!=null)for(int i=0;i+1<extra.size()&&extraVintages.size()<20;i+=2)
                    addVintageRow(extra.get(i),extra.get(i+1));
                if(state.getBoolean("pendingPhoto")&&draftPhoto().isFile()){
                    try(FileInputStream in=new FileInputStream(draftPhoto());ByteArrayOutputStream out=new ByteArrayOutputStream()){
                        byte[] buf=new byte[8192]; int n;
                        while((n=in.read(buf))!=-1){if(out.size()+n>500000)throw new IOException();out.write(buf,0,n);}
                        pendingPicture=out.toByteArray(); refreshPhoto();
                    }catch(Exception e){error("Entwurfsfoto nicht wiederhergestellt. Bitte erneut auswählen.");}
                }
            } else home();
        } else home();
        if(state==null)handleResearchIntent(getIntent());
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);setIntent(intent);handleResearchIntent(intent);
    }
    /** JSON opened or shared from Downloads/Files/ChatGPT goes through the same local preview as the picker. */
    private void handleResearchIntent(Intent intent){
        if(intent==null)return;
        String action=intent.getAction();
        if(!Intent.ACTION_VIEW.equals(action)&&!Intent.ACTION_SEND.equals(action))return;
        if(editing){error("Bitte die aktuelle Weinerfassung zuerst speichern oder verlassen und die Recherchedatei erneut öffnen.");return;}
        android.os.Parcelable stream=intent.getParcelableExtra(Intent.EXTRA_STREAM);
        Uri uri=Intent.ACTION_VIEW.equals(action)?intent.getData():stream instanceof Uri?(Uri)stream:null;
        if(uri==null&&intent.getClipData()!=null&&intent.getClipData().getItemCount()==1)
            uri=intent.getClipData().getItemAt(0).getUri();
        if(uri!=null){
            if(!"content".equals(uri.getScheme())){error("Bitte die JSON-Datei zuerst auf dem Gerät speichern.");return;}
            readResearchFile(uri,defaultResearchCellar());return;
        }
        CharSequence payload=intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
        if(payload!=null&&payload.toString().contains("kellerklar-price-research")){
            try{reviewResearchText(payload.toString(),defaultResearchCellar());}catch(Exception e){error(e.getMessage());}
        }else error("Keine Kellerklar-Recherchedatei erhalten. Öffne oder teile die heruntergeladene JSON-Datei.");
    }
    @Override public void onSaveInstanceState(Bundle out) {
        out.putString("researchImportCellar",researchImportCellar);out.putBoolean("researchImportPending",researchImportPending);
        out.putBoolean("history",history);out.putBoolean("dashboard",dashboard);out.putString("dashboardRack",dashboardRack); out.putString("query",query);out.putString("selectedCellar",selectedCellar);
        out.putStringArray("filters",filters); out.putInt("maturityFilter",maturityFilter); out.putInt("sortOrder",sortOrder);
        out.putBoolean("editing",editing);out.putBoolean("serialCapture",serialCapture);out.putBoolean("scanAfterPhoto",scanAfterPhoto);
        out.putBoolean("statistics",statistics);out.putBoolean("racksPage",racksPage);out.putString("returnPhysicalRackName",returnPhysicalRackName);out.putString("returnRackCellar",returnRackCellar);out.putString("returnRackName",returnRackName);
        if(editing&&currentBottle!=null){
            out.putLong("bottleId",currentBottle.id);
            ArrayList<String> values=new ArrayList<>();
            for(EditText e:draftFields)values.add(val(e));
            out.putStringArrayList("draft",values);out.putBoolean("pendingPhoto",pendingPicture!=null);
            out.putBoolean("sharedSlot",sharedBox!=null&&sharedBox.isChecked());
            ArrayList<String> extra=new ArrayList<>();
            for(VintageRow row:extraVintages){extra.add(val(row.year));extra.add(val(row.quantity));}
            out.putStringArrayList("vintageDraft",extra);
        }
        super.onSaveInstanceState(out);
    }
    @Override protected void onDestroy() {
        cancelSearch();cancelThumbnails(true);thumbnailWorker.shutdownNow();
        if(localVision!=null)localVision.close();
        if(modelCancel!=null)modelCancel.set(true);
        db.close();super.onDestroy();
    }
    private int dp(float n) { return Math.round(n*getResources().getDisplayMetrics().density); }
    private LinearLayout vertical() { LinearLayout v=new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); return v; }
    private LinearLayout horizontal() { LinearLayout v=new LinearLayout(this); v.setOrientation(LinearLayout.HORIZONTAL); return v; }
    private GradientDrawable rounded(int color,int radius) {
        GradientDrawable d=new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    private GradientDrawable surface(int color,int radius,int border) {
        GradientDrawable d=rounded(color,radius);d.setStroke(dp(1),border);return d;
    }
    private android.graphics.drawable.RippleDrawable ripple(int color,int radius,int border){
        return new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x22613344),
            surface(color,radius,border),rounded(WHITE,radius));
    }
    private void base() {
        // Keep already decoded labels across tab navigation; explicit write paths invalidate.
        cancelSearch();cancelThumbnails(false);
        discardBulkSelection();bulkBar=null;mainNavigation=null;
        root=vertical(); root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v,insets)->{
            int l=insets.getSystemWindowInsetLeft(),t=insets.getSystemWindowInsetTop(),r=insets.getSystemWindowInsetRight(),b=insets.getSystemWindowInsetBottom();
            v.setPadding(l+dp(14),t+dp(10),r+dp(14),b+dp(8)); return insets;
        });
        setContentView(root); root.requestApplyInsets();
    }
    private TextView label(String text,int size,int color,boolean bold) {
        TextView t=new TextView(this); t.setText(text); t.setTextSize(size); t.setTextColor(color);
        t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));t.setIncludeFontPadding(false);t.setLineSpacing(dp(2),1f);return t;
    }
    private void gap(LinearLayout parent,int n) { View v=new View(this); parent.addView(v,new LinearLayout.LayoutParams(1,dp(n))); }
    private Button button(String text,boolean primary,Runnable run) {
        Button b=new Button(this); b.setText(text); b.setAllCaps(false); b.setTextSize(15);
        b.setTextColor(primary?WHITE:INK);b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        b.setLetterSpacing(0);b.setElevation(0);b.setStateListAnimator(null);b.setMinWidth(0);b.setMinimumWidth(0);
        b.setBackground(ripple(primary?WINE:WHITE,12,primary?WINE:LINE));
        b.setMinHeight(dp(48)); b.setPadding(dp(12),dp(8),dp(12),dp(8)); b.setOnClickListener(v->run.run());
        return b;
    }
    private void addButton(LinearLayout parent,String text,boolean primary,Runnable run) {
        gap(parent,8); parent.addView(button(text,primary,run),new LinearLayout.LayoutParams(-1,dp(48)));
    }
    private LinearLayout collapsible(LinearLayout parent,String title,boolean expanded){
        LinearLayout content=vertical();content.setVisibility(expanded?View.VISIBLE:View.GONE);
        Button toggle=button((expanded?"−  ":"＋  ")+title,false,()->{});
        toggle.setOnClickListener(v->{boolean open=content.getVisibility()!=View.VISIBLE;content.setVisibility(open?View.VISIBLE:View.GONE);toggle.setText((open?"−  ":"＋  ")+title);});
        gap(parent,8);parent.addView(toggle,new LinearLayout.LayoutParams(-1,dp(48)));parent.addView(content);return content;
    }
    private void pair(LinearLayout parent,Button first,Button second) {
        LinearLayout row=horizontal(); LinearLayout.LayoutParams left=new LinearLayout.LayoutParams(0,dp(48),1); left.setMarginEnd(dp(8));
        row.addView(first,left); row.addView(second,new LinearLayout.LayoutParams(0,dp(48),1)); parent.addView(row);
    }
    private EditText field(LinearLayout parent,String title,String value,int inputType) {
        return mountField(parent,title,value,inputType,new EditText(this));
    }
    private <T extends EditText> T mountField(LinearLayout parent,String title,String value,int inputType,T e){
        gap(parent,8);parent.addView(label(title,12,MUTED,true));gap(parent,3);
        e.setText(value);e.setTextColor(INK);e.setTextSize(16);e.setInputType(inputType);
        e.setPadding(dp(12),dp(8),dp(12),dp(8));e.setBackground(surface(WHITE,12,LINE));
        e.setMinHeight(dp(48));parent.addView(e,new LinearLayout.LayoutParams(-1,-2));if(editing)draftFields.add(e);return e;
    }
    private final class SuggestionAdapter extends ArrayAdapter<String>{
        private final List<String> all;
        private final boolean grapes;
        SuggestionAdapter(List<String> values,boolean grapes){
            super(MainActivity.this,android.R.layout.simple_dropdown_item_1line,new ArrayList<>(values));
            all=new ArrayList<>(values);this.grapes=grapes;
        }
        private final Filter filter=new Filter(){
            @Override protected FilterResults performFiltering(CharSequence constraint){
                FilterResults result=new FilterResults();String q=constraint==null?"":constraint.toString();
                List<String> matches=grapes?GrapeCatalog.suggestions(all,q):StemSuggestions.matching(all,q);
                result.values=matches;result.count=matches.size();return result;
            }
            @SuppressWarnings("unchecked")
            @Override protected void publishResults(CharSequence constraint,FilterResults result){
                setNotifyOnChange(false);clear();if(result.values!=null)addAll((List<String>)result.values);notifyDataSetChanged();
            }
        };
        @Override public Filter getFilter(){return filter;}
    }
    private void setSuggestions(AutoCompleteTextView field,List<String> suggestions){setSuggestions(field,suggestions,false);}
    private void setSuggestions(AutoCompleteTextView field,List<String> suggestions,boolean grapes){
        if(field.getAdapter() instanceof SuggestionAdapter){SuggestionAdapter previous=(SuggestionAdapter)field.getAdapter();if(previous.grapes==grapes&&previous.all.equals(suggestions))return;}
        SuggestionAdapter adapter=new SuggestionAdapter(suggestions,grapes);
        field.setAdapter(adapter);field.setThreshold(1);
        Runnable open=()->{
            if(emptySuggestionToken(field)&&field.hasFocus()&&(grapes||!suggestions.isEmpty()))
                adapter.getFilter().filter("",count->{if(field.hasFocus()&&emptySuggestionToken(field)&&count>0)field.showDropDown();});
        };
        field.setOnClickListener(v->open.run());
        field.setOnFocusChangeListener((v,focused)->{if(focused)open.run();});
    }
    private boolean emptySuggestionToken(AutoCompleteTextView field){
        String text=field.getText().toString();
        if(!(field instanceof MultiAutoCompleteTextView))return text.trim().isEmpty();
        int end=field.getSelectionEnd();if(end<0)return false;
        int start=end;while(start>0&&!grapeSeparator(text.charAt(start-1)))start--;
        return text.substring(start,end).trim().isEmpty();
    }
    private AutoCompleteTextView suggestField(LinearLayout parent,String title,String value,int inputType,List<String> suggestions){
        AutoCompleteTextView field=mountField(parent,title,value,inputType,new AutoCompleteTextView(this));
        setSuggestions(field,suggestions);return field;
    }
    private static boolean grapeSeparator(char c){return ",;/+&".indexOf(c)>=0;}
    private static final MultiAutoCompleteTextView.Tokenizer GRAPE_TOKENS=new MultiAutoCompleteTextView.Tokenizer(){
        public int findTokenStart(CharSequence text,int cursor){
            int start=cursor;while(start>0&&!grapeSeparator(text.charAt(start-1)))start--;
            while(start<cursor&&Character.isWhitespace(text.charAt(start)))start++;
            return start;
        }
        public int findTokenEnd(CharSequence text,int cursor){
            int end=cursor;while(end<text.length()&&!grapeSeparator(text.charAt(end)))end++;return end;
        }
        public CharSequence terminateToken(CharSequence text){return text.toString().trim()+", ";}
    };
    private MultiAutoCompleteTextView grapeField(LinearLayout parent,String value,int inputType,List<String> suggestions){
        MultiAutoCompleteTextView field=mountField(parent,"Rebsorten (mit Komma trennen)",value,inputType,new MultiAutoCompleteTextView(this));
        field.setTokenizer(GRAPE_TOKENS);
        setSuggestions(field,suggestions,true);return field;
    }
    private void confirmGrapeTypos(EditText field,String previous,Runnable save){
        String raw=val(field);if(previous!=null&&raw.equals(previous)){save.run();return;}
        java.util.Map<String,String> corrections=GrapeCatalog.corrections(raw);
        if(corrections.isEmpty()){save.run();return;}
        StringBuilder message=new StringBuilder();
        for(java.util.Map.Entry<String,String> pair:corrections.entrySet()){
            if(message.length()>0)message.append("\n");
            message.append(pair.getKey()).append(" → ").append(pair.getValue());
        }
        new AlertDialog.Builder(this).setTitle("Meintest du diese Rebsorten?").setMessage(message.toString())
            .setNegativeButton("Zurück",null).setNeutralButton("So lassen",(d,w)->save.run())
            .setPositiveButton("Übernehmen",(d,w)->{field.setText(GrapeCatalog.corrected(raw));save.run();}).show();
    }
    private EditText cellarField(LinearLayout parent,String title,String value,boolean draft){
        EditText e=draft?field(parent,title,value,InputType.TYPE_CLASS_TEXT):proposal(parent,title,value);
        e.setKeyListener(null);e.setCursorVisible(false);e.setFocusable(false);e.setClickable(true);e.setHint("Keller auswählen");
        e.setCompoundDrawablesWithIntrinsicBounds(0,0,android.R.drawable.arrow_down_float,0);
        e.setOnClickListener(v->chooseCellar(e));
        return e;
    }
    private void chooseCellar(EditText target){
        ArrayList<String> options=new ArrayList<>(cellarNames());String current=val(target).trim();
        int selected=-1;
        for(int i=0;i<options.size();i++)if(Bottle.matchesValue(options.get(i),current)){selected=i;break;}
        if(selected<0&&!current.isEmpty()){selected=options.size();options.add(current);}
        options.add("＋ Neuen Keller eingeben");
        new AlertDialog.Builder(this).setTitle("Keller wählen")
            .setSingleChoiceItems(options.toArray(new String[0]),selected,(d,w)->{
                d.dismiss();
                if(w<options.size()-1){target.setText(options.get(w));return;}
                EditText name=new EditText(this);name.setSingleLine(true);name.setHint("Name des neuen Kellers");name.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
                AlertDialog add=new AlertDialog.Builder(this).setTitle("Neuer Keller").setView(name).setNegativeButton("Abbrechen",null).setPositiveButton("Übernehmen",null).create();
                add.setOnShowListener(v->add.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(b->{
                    String entered=val(name).trim();if(entered.isEmpty()){name.setError("Bitte einen Namen eingeben.");return;}
                    for(String existing:cellarNames())if(Bottle.matchesValue(existing,entered)){target.setText(existing);add.dismiss();return;}
                    target.setText(entered);add.dismiss();
                }));add.show();
            }).setNegativeButton("Abbrechen",null).show();
    }
    private List<String> rackSuggestions(String cellar,List<Bottle> stock,List<RackLayout> layouts){
        ArrayList<String> names=new ArrayList<>();
        for(Bottle b:stock)if(Bottle.matchesValue(b.cellar,cellar))names.add(b.rack);
        for(RackLayout r:layouts)if(Bottle.matchesValue(r.cellar,cellar))names.add(r.rack);
        for(PhysicalRack physical:db.physicalRacks())for(PhysicalRack.Link l:physical.links)if(Bottle.matchesValue(l.cellar,cellar))names.add(l.rack);
        List<String> ordered=StemSuggestions.unique(names);String recent=uiPrefs().getString("lastIntakeRack:"+Bottle.normalize(cellar),"");
        for(String name:ordered)if(Bottle.matchesValue(name,recent))return StemSuggestions.preferred(Collections.singletonList(name),ordered);
        return ordered;
    }
    private List<String> slotSuggestions(String cellar,String rack,List<Bottle> stock,List<RackLayout> layouts){
        ArrayList<String> names=new ArrayList<>();
        if(rack.trim().isEmpty())return names;
        for(RackLayout layout:layouts)if(Bottle.matchesValue(layout.cellar,cellar)&&Bottle.matchesValue(layout.rack,rack)){
            Bottle[] occupied=layout.occupied(stock);
            for(int i=0;i<occupied.length;i++)if(layout.available(i)&&occupied[i]==null)names.add(layout.slot(i));return names;
        }
        for(Bottle b:stock)if(!b.consumed&&Bottle.matchesValue(b.cellar,cellar)&&Bottle.matchesValue(b.rack,rack))names.add(b.slot);
        return StemSuggestions.unique(names);
    }
    private void bindLocationSuggestions(EditText cellar,AutoCompleteTextView rack,AutoCompleteTextView slot,List<Bottle> stock,List<RackLayout> layouts){
        Runnable racks=()->setSuggestions(rack,rackSuggestions(val(cellar),stock,layouts));
        Runnable slots=()->setSuggestions(slot,slotSuggestions(val(cellar),val(rack),stock,layouts));
        ranksAndSlots(racks,slots);
        cellar.addTextChangedListener(onTextChanged(()->ranksAndSlots(racks,slots)));
        rack.addTextChangedListener(onTextChanged(slots));
    }
    private void ranksAndSlots(Runnable racks,Runnable slots){racks.run();slots.run();}
    private TextWatcher onTextChanged(Runnable action){
        return new TextWatcher(){
            public void beforeTextChanged(CharSequence t,int start,int count,int after){}
            public void onTextChanged(CharSequence t,int start,int before,int count){action.run();}
            public void afterTextChanged(Editable t){}
        };
    }
    private EditText wineTypeField(LinearLayout parent,String value,boolean draft){
        String canonical=Bottle.wineTypeSuggestion(value);
        String current=draft?value:(canonical.isEmpty()?value:canonical);
        EditText e=draft?field(parent,"Weintyp",current,InputType.TYPE_CLASS_TEXT):proposal(parent,"Weintyp",current);
        e.setKeyListener(null);e.setCursorVisible(false);e.setFocusable(false);e.setClickable(true);
        e.setHint("Weintyp auswählen");
        e.setCompoundDrawablesWithIntrinsicBounds(0,0,android.R.drawable.arrow_down_float,0);
        e.setOnClickListener(v->{
            ArrayList<String> options=new ArrayList<>(Arrays.asList(Bottle.WINE_TYPES));
            String existing=val(e);
            if(!existing.isEmpty()&&!options.contains(existing))options.add(existing); // legacy values survive until changed
            options.add("Nicht erfasst");
            int selected=existing.isEmpty()?options.size()-1:options.indexOf(existing);
            new AlertDialog.Builder(this).setTitle("Weintyp wählen")
                .setSingleChoiceItems(options.toArray(new String[0]),selected,(d,w)->{
                    e.setText(w==options.size()-1?"":options.get(w));d.dismiss();
                }).setNegativeButton("Abbrechen",null).show();
        });
        return e;
    }
    private String val(EditText e) { return e.getText().toString(); }
    private static String str(Object o) { return o==null?"":o.toString(); }
    private LinearLayout scrollBody() {
        ScrollView scroll=new ScrollView(this); scroll.setFillViewport(true);currentScroll=scroll;
        LinearLayout body=vertical(); scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1)); return body;
    }
    private void home() {
        morePage=false;activeFilterStrip=null;quickTypeStrip=null;
        serialCapture=false;scanAfterPhoto=false;readPhotoButton=null;serialButton=null;serialPlace=null;serialCellar=null;serialRack=null;serialSlot=null;
        returnPhysicalRackName=null;returnRackCellar=null;returnRackName=null;returnRackPosition=null;
        scanToken++;scanFields=null;scanDrinkFrom=null;scanDrinkUntil=null;sharedBox=null;extraVintageContainer=null;extraVintages.clear();editing=false;currentBottle=null;pendingPicture=null;draftFields.clear();draftPhoto().delete();cameraFile().delete();scanPhotoFile().delete();sharePhotoFile().delete();lastScanQuery="";scanSource=null;
        base();bottles=db.list();search=null;filterButton=null;
        LinearLayout header=horizontal();header.setGravity(android.view.Gravity.CENTER_VERTICAL);
        if(dashboard&&!statistics&&!racksPage){
            LinearLayout mark=new LinearLayout(this);mark.setGravity(Gravity.CENTER);mark.setBackground(rounded(WINE,10));
            mark.addView(navIcon(1,WHITE),new LinearLayout.LayoutParams(dp(21),dp(21)));
            LinearLayout.LayoutParams markParams=new LinearLayout.LayoutParams(dp(36),dp(36));markParams.setMarginEnd(dp(8));header.addView(mark,markParams);
        }
        TextView heading=label(racksPage?"Regale":dashboard?(statistics?"Statistik":"Kellerklar"):(history?"Archiv":"Weine"),24,INK,true);
        heading.setSingleLine(true);heading.setEllipsize(android.text.TextUtils.TruncateAt.END);
        header.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        Button scope=button(selectedCellar==null?"Alle Keller":selectedCellar,false,this::cellarMenu);
        scope.setTextSize(13);scope.setSingleLine(true);scope.setEllipsize(android.text.TextUtils.TruncateAt.END);
        scope.setBackground(ripple(SOFT,22,SOFT));
        int scopeWidth=Math.min(154,Math.max(110,(int)(getResources().getDisplayMetrics().widthPixels/getResources().getDisplayMetrics().density*.40f)));
        header.addView(scope,new LinearLayout.LayoutParams(dp(scopeWidth),dp(44)));scope.setText(scope.getText()+"  ▾");root.addView(header);gap(root,10);
        if(racksPage){
            list=scrollBody();renderRackOverview();
        }else if(dashboard){
            list=scrollBody();
            if(statistics)renderDashboardSafely();else renderStart();
        }else{
            if(history){addButton(root,"Zum aktuellen Bestand",false,this::openInventoryTab);gap(root,6);}
            search=new EditText(this);search.setSingleLine(true);search.setHint("Wein, Produzent, Jahrgang suchen");
            search.setText(query);search.setTextColor(INK);search.setTextSize(15);search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
            LinearLayout searchRow=horizontal();searchRow.setGravity(Gravity.CENTER_VERTICAL);searchRow.setBackground(surface(WHITE,14,LINE));
            LinearLayout.LayoutParams searchIcon=new LinearLayout.LayoutParams(dp(21),dp(21));searchIcon.setMarginStart(dp(12));searchIcon.setMarginEnd(dp(2));
            View magnifier=navIcon(5,MUTED);magnifier.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);searchRow.addView(magnifier,searchIcon);
            search.setBackgroundColor(Color.TRANSPARENT);search.setPadding(dp(6),dp(10),dp(6),dp(10));searchRow.addView(search,new LinearLayout.LayoutParams(0,dp(50),1));
            Button clearSearch=button("×",false,()->search.setText(""));clearSearch.setTextSize(21);clearSearch.setContentDescription("Suche löschen");clearSearch.setBackground(ripple(WHITE,12,WHITE));clearSearch.setVisibility(query.isEmpty()?View.GONE:View.VISIBLE);searchRow.addView(clearSearch,new LinearLayout.LayoutParams(dp(48),dp(48)));
            root.addView(searchRow);gap(root,8);
            LinearLayout tools=horizontal();
            filterButton=button("Filter",false,this::filterDialog);
            filterButton.setTextSize(13);filterButton.setPadding(dp(6),dp(4),dp(6),dp(4));tools.addView(filterButton,new LinearLayout.LayoutParams(0,dp(48),1));
            sortButton=button("Sortieren",false,this::sortDialog);sortButton.setTextSize(13);sortButton.setPadding(dp(5),dp(4),dp(5),dp(4));
            LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,dp(48),1.55f);cp.setMarginStart(dp(6));tools.addView(sortButton,cp);
            Button presets=button("Gespeichert",false,this::savedFilterMenu);presets.setTextSize(12);presets.setPadding(dp(3),dp(4),dp(3),dp(4));LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(0,dp(48),1);pp.setMarginStart(dp(6));tools.addView(presets,pp);
            root.addView(tools);gap(root,5);
            HorizontalScrollView types=new HorizontalScrollView(this);types.setHorizontalScrollBarEnabled(false);
            quickTypeStrip=horizontal();types.addView(quickTypeStrip);root.addView(types);
            HorizontalScrollView chips=new HorizontalScrollView(this);chips.setHorizontalScrollBarEnabled(false);
            activeFilterStrip=horizontal();chips.addView(activeFilterStrip);root.addView(chips);
            gap(root,4);
            list=scrollBody();visibleLimit=PAGE_SIZE;createBulkBar();showResults();
            final EditText activeSearch=search;
            search.addTextChangedListener(new TextWatcher(){
                public void beforeTextChanged(CharSequence s,int start,int count,int after){}
                public void onTextChanged(CharSequence s,int start,int before,int count){
                    query=s.toString();clearSearch.setVisibility(query.isEmpty()?View.GONE:View.VISIBLE);cancelSearch();visibleLimit=PAGE_SIZE;
                    pendingSearch=()->{if(!editing&&!dashboard&&search==activeSearch){pendingSearch=null;resetResults();}};
                    activeSearch.postDelayed(pendingSearch,180);
                }
                public void afterTextChanged(Editable e){}
            });
            search.setOnEditorActionListener((v,action,event)->{
                if(action==android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH){
                    cancelSearch();resetResults();
                    ((InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(search.getWindowToken(),0);return true;
                }return false;
            });
        }
        gap(root,8);mainNav();
        root.setFocusableInTouchMode(true);root.requestFocus();
    }
    private View navIcon(int kind,int color){
        return new View(this){
            final android.graphics.Paint p=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(android.graphics.Canvas canvas){
                super.onDraw(canvas);canvas.save();float k=Math.min(getWidth(),getHeight())/24f;
                canvas.translate((getWidth()-24*k)/2,(getHeight()-24*k)/2);canvas.scale(k,k);
                p.setColor(color);p.setStrokeWidth(1.75f);p.setStrokeCap(android.graphics.Paint.Cap.ROUND);p.setStrokeJoin(android.graphics.Paint.Join.ROUND);p.setStyle(android.graphics.Paint.Style.STROKE);
                if(kind==0){
                    android.graphics.Path q=new android.graphics.Path();q.moveTo(3,11);q.lineTo(12,3);q.lineTo(21,11);q.moveTo(5,10);q.lineTo(5,21);q.lineTo(19,21);q.lineTo(19,10);q.moveTo(10,21);q.lineTo(10,15);q.lineTo(14,15);q.lineTo(14,21);canvas.drawPath(q,p);
                }else if(kind==1){
                    android.graphics.Path q=new android.graphics.Path();q.moveTo(10,3);q.lineTo(14,3);q.lineTo(14,8);q.cubicTo(14,10,17,11,17,14);q.lineTo(17,21);q.lineTo(7,21);q.lineTo(7,14);q.cubicTo(7,11,10,10,10,8);q.close();canvas.drawPath(q,p);canvas.drawLine(8,15,16,15,p);canvas.drawLine(8,18,16,18,p);
                }else if(kind==2){
                    canvas.drawRoundRect(3,3,21,21,2,2,p);canvas.drawLine(12,3,12,21,p);canvas.drawLine(3,12,21,12,p);
                }else if(kind==4){
                    canvas.drawLine(5,12,19,12,p);canvas.drawLine(12,5,12,19,p);
                }else if(kind==5){
                    canvas.drawCircle(10,10,5.5f,p);canvas.drawLine(14,14,20,20,p);
                }else if(kind==6){
                    canvas.drawRoundRect(3,6,21,20,3,3,p);
                    canvas.drawRoundRect(8,3,16,7,1,1,p);canvas.drawCircle(12,13,3.8f,p);
                }else{
                    p.setStyle(android.graphics.Paint.Style.FILL);for(int x=5;x<=19;x+=7)canvas.drawCircle(x,12,1.65f,p);
                }canvas.restore();
            }
        };
    }
    private void mainNav(){
        LinearLayout nav=horizontal();nav.setPadding(dp(3),dp(4),dp(3),dp(4));nav.setBackground(surface(WHITE,20,LINE));
        String[] names={"Start","Weine","Erfassen","Regale","Mehr"};
        int[] icons={0,1,4,2,3};
        boolean[] active={dashboard&&!statistics&&!morePage&&!racksPage,!dashboard&&!morePage&&!racksPage,false,racksPage&&!morePage,morePage||statistics&&!racksPage};
        Runnable[] actions={
            ()->{rememberInventory();racksPage=false;dashboard=true;statistics=false;history=false;dashboardRack=null;home();},
            this::openInventoryTab,this::intakeMenu,this::rackMenu,this::moreMenu
        };
        for(int i=0;i<names.length;i++){
            final int tabIndex=i;int color=active[i]||i==2?WINE:MUTED;
            LinearLayout tab=vertical();tab.setGravity(Gravity.CENTER);
            tab.setBackground(ripple(active[i]?SOFT:WHITE,14,active[i]?SOFT:WHITE));
            if(i==2){
                LinearLayout plus=horizontal();plus.setGravity(Gravity.CENTER);plus.setBackground(rounded(WINE,19));
                plus.addView(navIcon(icons[i],WHITE),new LinearLayout.LayoutParams(dp(22),dp(22)));
                tab.addView(plus,new LinearLayout.LayoutParams(dp(38),dp(38)));gap(tab,3);
            }else{
                tab.addView(navIcon(icons[i],color),new LinearLayout.LayoutParams(dp(23),dp(23)));gap(tab,5);
            }
            TextView tabLabel=label(names[i],11,color,active[i]||i==2);tabLabel.setGravity(Gravity.CENTER);tabLabel.setSingleLine(true);tab.addView(tabLabel,new LinearLayout.LayoutParams(-1,-2));tab.setContentDescription(names[i]+(active[i]?", ausgewählt":""));tab.setFocusable(true);tab.setSelected(active[i]);
            tab.setOnClickListener(v->actions[tabIndex].run());
            nav.addView(tab,new LinearLayout.LayoutParams(0,dp(64),1));
        }mainNavigation=nav;root.addView(nav);
        nav.setVisibility(bulkMode?View.GONE:View.VISIBLE);
    }
    private void intakeMenu(){
        new AlertDialog.Builder(this).setTitle("Wein erfassen").setItems(new String[]{"Etikett scannen","Manuell erfassen","Vom Regal aus erfassen"},(d,i)->{
            if(i==0)newFromScope(true);else if(i==1)newFromScope();else rackMenu();
        }).setNegativeButton("Abbrechen",null).show();
    }
    private void moreMenu(){
        rememberInventory();racksPage=false;morePage=true;editing=false;search=null;base();
        root.addView(label("Mehr",26,WINE,true));gap(root,12);list=scrollBody();
        LinearLayout cellar=dashboardCard(list);cellar.addView(label("Weinkeller",19,WINE,true));
        addButton(cellar,"Statistik & Marktwert",false,()->{dashboard=true;statistics=true;history=false;home();});
        addButton(cellar,"Archiv / Entnahmen",false,()->openInventory(true));
        addButton(cellar,"Keller verwalten",false,this::manageCellars);
        LinearLayout smart=dashboardCard(list);smart.addView(label("Intelligente Funktionen",19,WINE,true));
        addButton(smart,"Datenqualität prüfen",false,this::qualityMenu);
        addButton(smart,"Recherchedatei importieren",true,()->pickResearchFile(defaultResearchCellar()));
        addButton(smart,"Weinrecherche",false,this::researchMenu);
        addButton(smart,"Essensbegleitung",false,this::foodPairing);
        LinearLayout setup=dashboardCard(list);setup.addView(label("Einstellungen",19,WINE,true));
        addButton(setup,"Startseite personalisieren",false,this::dashboardSetup);
        addButton(setup,"KI-Scan einrichten",false,this::aiSettings);
        addButton(setup,"Datensicherung / Import & Export",false,this::backupMenu);
        gap(root,8);mainNav();
    }
    private void sortDialog(){
        new AlertDialog.Builder(this).setTitle("Sortierung").setSingleChoiceItems(MarketRanking.LABELS,sortOrder,(d,w)->{
            sortOrder=w;d.dismiss();resetResults();
        }).setNegativeButton("Abbrechen",null).show();
    }
    private void renderQuickTypes(){
        if(quickTypeStrip==null)return;
        // Keep the row and its scroll position while searching; refresh only after selection changes.
        String selected=filters[2];
        String state=selected==null?"*":selected;
        if(state.equals(quickTypeStrip.getTag()))return;
        quickTypeStrip.setTag(state);quickTypeStrip.removeAllViews();
        String[] values={null,"Rotwein","Weisswein","Rosé","Schaumwein","Süsswein","Portwein"};
        String[] names={"Alle Typen","Rot","Weiss","Rosé","Schaum","Süss","Port"};
        java.util.List<String> active=selected==null?Collections.emptyList():Arrays.asList(selected.split(FILTER_SEPARATOR,-1));
        for(int i=0;i<values.length;i++){
            final String type=values[i];
            boolean on=type==null?selected==null:active.stream().anyMatch(v->Bottle.matchesWineType(v,type));
            Button chip=button(names[i],on,()->{
                filters[2]=type==null||type.equals(filters[2])?null:type;resetResults();
            });
            chip.setTextSize(12);chip.setContentDescription(names[i]+(on?", ausgewählt":""));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,dp(42));lp.setMarginEnd(dp(5));quickTypeStrip.addView(chip,lp);
        }
    }
    private void renderActiveFilters(){
        renderQuickTypes();
        if(activeFilterStrip==null)return;activeFilterStrip.removeAllViews();
        for(int i=0;i<filters.length;i++)if(filters[i]!=null&&(i!=2||!Arrays.asList("Rotwein","Weisswein","Rosé","Schaumwein","Süsswein","Portwein").contains(filters[i]))){
            final int index=i;String value=filterDisplay(filters[i]);
            Button chip=button(filterNames[i]+": "+value+" ×",false,()->{filters[index]=null;resetResults();});
            chip.setTextSize(12);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,dp(40));lp.setMarginEnd(dp(4));activeFilterStrip.addView(chip,lp);
        }
        if(!history&&maturityFilter!=0){Button chip=button(Bottle.MATURITY_FILTERS[maturityFilter]+" ×",false,()->{maturityFilter=0;resetResults();});chip.setTextSize(12);activeFilterStrip.addView(chip,new LinearLayout.LayoutParams(-2,dp(40)));}
        if(activeFilters()>0){Button clear=button("Alle Filter löschen",false,()->{Arrays.fill(filters,null);maturityFilter=0;resetResults();});clear.setTextSize(12);activeFilterStrip.addView(clear,new LinearLayout.LayoutParams(-2,dp(44)));}
        activeFilterStrip.setVisibility(activeFilterStrip.getChildCount()==0?View.GONE:View.VISIBLE);
    }
    private void quickSearch(){
        racksPage=false;dashboard=false;statistics=false;history=false;query="";Arrays.fill(filters,null);maturityFilter=0;sortOrder=0;inventoryScroll=0;home();
        search.requestFocus();search.post(()->{
            if(search!=null&&!editing&&!dashboard)((InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE)).showSoftInput(search,InputMethodManager.SHOW_IMPLICIT);
        });
    }
    private static final String[] DASH_IDS={"bestand","suche","trinkreife","regale","neu","markt","daten","rebsorten","laender","archiv","recherche"};
    private static final String[] DASH_LABELS={"Bestand","Suche","Trinkreife","Meine Regale","Zuletzt erfasst","Marktwert","Datenqualität","Rebsorten","Länder","Archiv","Recherchefortschritt"};
    private String scopeKey(){return selectedCellar==null?"*":Bottle.normalize(selectedCellar);}
    private String dashboardKey(){return "dashboardModules:"+scopeKey();}
    private static final class FilterPreset{
        final String id,name,query;final String[] filters;final int maturity,sort;final boolean history;
        FilterPreset(String id,String name,String query,String[] filters,int maturity,int sort,boolean history){
            this.id=id;this.name=name;this.query=query;this.filters=filters.clone();this.maturity=maturity;this.sort=sort;this.history=history;
        }
        String module(){return "filter:"+id;}
        org.json.JSONObject json() throws org.json.JSONException{
            org.json.JSONArray choices=new org.json.JSONArray();for(String f:filters)choices.put(f==null?org.json.JSONObject.NULL:f);
            return new org.json.JSONObject().put("id",id).put("name",name).put("query",query).put("filters",choices).put("maturity",maturity).put("sort",sort).put("history",history);
        }
    }
    private ArrayList<FilterPreset> savedFilters(){
        ArrayList<FilterPreset> stored=new ArrayList<>();
        try{
            org.json.JSONArray records=new org.json.JSONArray(uiPrefs().getString("savedFilters:"+scopeKey(),"[]"));
            for(int i=0;i<records.length()&&i<40;i++){
                org.json.JSONObject o=records.getJSONObject(i);String[] criteria=new String[filterNames.length];org.json.JSONArray values=o.getJSONArray("filters");
                for(int j=0;j<Math.min(criteria.length,values.length());j++)if(!values.isNull(j))criteria[j]=values.getString(j);
                int maturity=Math.max(0,Math.min(Bottle.MATURITY_FILTERS.length-1,o.optInt("maturity",0))),sort=MarketRanking.clamp(o.optInt("sort",0));
                stored.add(new FilterPreset(o.getString("id"),o.getString("name"),o.optString("query",""),criteria,maturity,sort,o.optBoolean("history",false)));
            }
        }catch(Exception ignored){}
        return stored;
    }
    private void savePresets(List<FilterPreset> presets) throws org.json.JSONException{
        org.json.JSONArray records=new org.json.JSONArray();for(FilterPreset f:presets)records.put(f.json());
        uiPrefs().edit().putString("savedFilters:"+scopeKey(),records.toString()).apply();
    }
    private FilterPreset presetForModule(String id){for(FilterPreset p:savedFilters())if(p.module().equals(id))return p;return null;}
    private void applyPreset(FilterPreset preset){
        filters=preset.filters.clone();query=preset.query;maturityFilter=preset.maturity;sortOrder=preset.sort;
        racksPage=false;dashboard=false;statistics=false;dashboardRack=null;history=preset.history;inventoryScroll=0;home();
    }
    private int presetCount(FilterPreset preset){
        int n=0,year=Calendar.getInstance().get(Calendar.YEAR);
        for(Bottle b:bottles)if(b.consumed==preset.history&&inCellar(b)&&b.matchesSearch(preset.query)&&(preset.history||b.matchesMaturity(preset.maturity,year))){
            boolean yes=true;for(int i=0;i<preset.filters.length;i++)if(!filterMatches(b,i,preset.filters[i])){yes=false;break;}if(yes)n++;
        }
        return n;
    }
    private void savedFilterMenu(){
        ArrayList<FilterPreset> presets=savedFilters();ArrayList<String> options=new ArrayList<>();options.add("＋ Aktuelle Ansicht speichern");
        for(FilterPreset p:presets)options.add(p.name+" · "+presetCount(p)+" Fl.");
        if(!presets.isEmpty())options.add("Gespeicherte Filter verwalten");
        new AlertDialog.Builder(this).setTitle("Gespeicherte Filter").setItems(options.toArray(new String[0]),(d,w)->{
            if(w==0)saveCurrentFilter();else if(w<=presets.size())applyPreset(presets.get(w-1));else manageSavedFilters();
        }).setNegativeButton("Schliessen",null).show();
    }
    private void saveCurrentFilter(){
        ArrayList<FilterPreset> presets=savedFilters();if(presets.size()>=40){error("Maximal 40 gespeicherte Filter pro Keller.");return;}
        LinearLayout body=vertical();body.setPadding(dp(18),dp(6),dp(18),dp(12));
        EditText name=proposal(body,"Name der Ansicht",query.isEmpty()?"":query);
        CheckBox pin=new CheckBox(this);pin.setText("Auf Startseite anzeigen");pin.setChecked(true);body.addView(pin);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Ansicht speichern").setView(body).setNegativeButton("Abbrechen",null).setPositiveButton("Speichern",null).create();
        dialog.setOnShowListener(d->dialog.getButton(-1).setOnClickListener(v->{try{
            String title=val(name).trim();if(title.isEmpty()||title.length()>60)throw new IllegalArgumentException("Bitte einen Namen mit 1–60 Zeichen eingeben.");
            FilterPreset preset=new FilterPreset(java.util.UUID.randomUUID().toString(),title,query,filters,maturityFilter,sortOrder,history);
            presets.add(preset);savePresets(presets);
            if(pin.isChecked()){ArrayList<String> modules=dashboardModules();if(!modules.contains(preset.module()))modules.add(preset.module());uiPrefs().edit().putString(dashboardKey(),android.text.TextUtils.join(",",modules)).apply();}
            dialog.dismiss();Toast.makeText(this,"Ansicht gespeichert",Toast.LENGTH_SHORT).show();
        }catch(Exception e){error(e.getMessage());}}));dialog.show();
    }
    private void manageSavedFilters(){
        ArrayList<FilterPreset> presets=savedFilters();
        if(presets.isEmpty()){error("Noch keine Filter gespeichert.");return;}
        String[] names=new String[presets.size()];for(int i=0;i<names.length;i++)names[i]=presets.get(i).name;
        new AlertDialog.Builder(this).setTitle("Gespeicherte Filter verwalten").setItems(names,(d,w)->{
            FilterPreset preset=presets.get(w);
            new AlertDialog.Builder(this).setTitle(preset.name+" löschen?").setMessage("Nur die gespeicherte Ansicht wird entfernt, keine Weine.")
                .setNegativeButton("Abbrechen",null).setPositiveButton("Löschen",(a,b)->{
                    try{presets.remove(w);savePresets(presets);ArrayList<String> modules=dashboardModules();modules.remove(preset.module());
                        uiPrefs().edit().putString(dashboardKey(),android.text.TextUtils.join(",",modules)).apply();
                        Toast.makeText(this,"Ansicht gelöscht",Toast.LENGTH_SHORT).show();
                    }catch(Exception e){error(e.getMessage());}
                }).show();
        }).setNegativeButton("Schliessen",null).show();
    }
    private ArrayList<String> dashboardModules(){
        String defaults="suche,bestand,regale,trinkreife,neu";
        if(selectedCellar!=null&&Bottle.normalize(selectedCellar).contains("privat"))defaults="suche,bestand,regale,trinkreife,neu,markt,recherche";
        String saved=uiPrefs().getString(dashboardKey(),defaults);
        ArrayList<String> result=new ArrayList<>();
        HashSet<String> available=new HashSet<>(Arrays.asList(DASH_IDS));for(FilterPreset f:savedFilters())available.add(f.module());
        for(String id:saved.split(","))if(available.contains(id)&&!result.contains(id))result.add(id);
        return result;
    }
    private String dashboardModuleLabel(String id){int i=Arrays.asList(DASH_IDS).indexOf(id);FilterPreset preset=presetForModule(id);return i>=0?DASH_LABELS[i]:preset==null?id:preset.name;}
    private void dashboardSetup(){
        ArrayList<String> enabled=dashboardModules();ArrayList<String> order=new ArrayList<>(enabled);
        for(String id:DASH_IDS)if(!order.contains(id))order.add(id);for(FilterPreset f:savedFilters())if(!order.contains(f.module()))order.add(f.module());
        ScrollView scroll=new ScrollView(this);LinearLayout body=vertical();body.setPadding(dp(16),dp(8),dp(16),dp(12));scroll.addView(body);
        Runnable[] render=new Runnable[1];
        render[0]=()->{
            body.removeAllViews();
            body.addView(label("Module für "+(selectedCellar==null?"alle Keller":selectedCellar),14,MUTED,true));
            for(int i=0;i<order.size();i++){
                final int pos=i;final String id=order.get(i);
                LinearLayout line=horizontal();line.setGravity(android.view.Gravity.CENTER_VERTICAL);
                CheckBox check=new CheckBox(this);check.setText(dashboardModuleLabel(id));check.setChecked(enabled.contains(id));line.addView(check,new LinearLayout.LayoutParams(0,dp(48),1));
                check.setOnCheckedChangeListener((b,on)->{if(on&&!enabled.contains(id))enabled.add(id);else if(!on)enabled.remove(id);});
                Button up=button("↑",false,()->{Collections.swap(order,pos,pos-1);render[0].run();});up.setEnabled(pos>0);line.addView(up,new LinearLayout.LayoutParams(dp(48),dp(44)));
                Button down=button("↓",false,()->{Collections.swap(order,pos,pos+1);render[0].run();});down.setEnabled(pos<order.size()-1);line.addView(down,new LinearLayout.LayoutParams(dp(48),dp(44)));body.addView(line);
                line.setOnLongClickListener(v->{v.startDragAndDrop(ClipData.newPlainText("Modul",id),new View.DragShadowBuilder(v),id,0);return true;});
                line.setOnDragListener((v,event)->{
                    if(event.getAction()==android.view.DragEvent.ACTION_DRAG_STARTED)return event.getLocalState() instanceof String&&order.contains(event.getLocalState());
                    if(event.getAction()==android.view.DragEvent.ACTION_DROP){String from=(String)event.getLocalState();int target=order.indexOf(id);order.remove(from);order.add(Math.min(target,order.size()),from);render[0].run();return true;}
                    return true;
                });
            }
        };render[0].run();
        new AlertDialog.Builder(this).setTitle("Startseite personalisieren").setView(scroll)
            .setNeutralButton("Standard",(d,w)->{uiPrefs().edit().remove(dashboardKey()).apply();dashboard=true;statistics=false;home();})
            .setNegativeButton("Abbrechen",null).setPositiveButton("Speichern",(d,w)->{
                ArrayList<String> result=new ArrayList<>();for(String id:order)if(enabled.contains(id))result.add(id);
                uiPrefs().edit().putString(dashboardKey(),android.text.TextUtils.join(",",result)).apply();dashboard=true;statistics=false;home();
            }).show();
    }
    private View miniRack(int rows,int cols,int[] colors){
        return new View(this){
            final android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(android.graphics.Canvas c){
                super.onDraw(c);float cell=Math.min((float)getWidth()/cols,(float)getHeight()/rows);
                float left=(getWidth()-cols*cell)/2,top=(getHeight()-rows*cell)/2;
                float inset=Math.min(dp(2),cell*.12f);
                for(int i=0;i<colors.length;i++){
                    paint.setColor(colors[i]);float x=left+(i%cols)*cell,y=top+(i/cols)*cell;
                    c.drawRoundRect(x+inset,y+inset,x+cell-inset,y+cell-inset,Math.min(dp(4),cell*.15f),Math.min(dp(4),cell*.15f),paint);
                }
            }
        };
    }
    private LinearLayout miniCard(String title,String detail,View preview,Runnable open){
        LinearLayout card=vertical();card.setPadding(dp(11),dp(10),dp(11),dp(10));card.setBackground(ripple(WHITE,16,LINE));
        TextView heading=label(title,14,INK,true);heading.setMaxLines(2);card.addView(heading);
        if(preview!=null){gap(card,6);preview.setBackground(rounded(BG,8));card.addView(preview,new LinearLayout.LayoutParams(-1,dp(80)));}
        gap(card,5);card.addView(label(detail,12,MUTED,false));card.setFocusable(true);card.setOnClickListener(v->open.run());return card;
    }
    private void dashboardRacks(){
        LinearLayout section=vertical();sectionTitle(section,"Meine Regale","Alle ansehen ›",this::rackMenu);gap(section,4);list.addView(section);
        ArrayList<LinearLayout> cards=new ArrayList<>();List<RackLayout> layouts=db.racks();List<PhysicalRack> physical=db.physicalRacks();
        for(PhysicalRack rack:physical)if(rack.includesCellar(selectedCellar)){
            PhysicalRack.Projection projection=rack.project(bottles);
            int[] colors=new int[rack.rows*rack.cols];int relevant=0;
            for(int i=0;i<colors.length;i++){
                List<PhysicalRack.Bin> cell=projection.cells.get(i);
                boolean in=false;for(PhysicalRack.Bin bin:cell)if(Bottle.matchesValue(bin.link.cellar,selectedCellar))in=true;
                if(in)relevant++;
                colors[i]=cell.isEmpty()?SOFT:cell.size()>1?URGENT:in?WINE:0xffb8aaa6;
            }
            String detail=relevant+" eigene · "+(colors.length-projection.occupied)+" frei";
            if(selectedCellar==null)detail=projection.occupied+" belegt · "+(colors.length-projection.occupied)+" frei";
            cards.add(miniCard(rack.name,detail,miniRack(rack.rows,rack.cols,colors),()->physicalView(rack,null)));
        }
        for(RackLayout rack:layouts)if(Bottle.matchesValue(rack.cellar,selectedCellar)){
            Bottle[] occupied=rack.occupied(bottles);int[] colors=new int[occupied.length];int used=0;
            for(int i=0;i<colors.length;i++){if(!rack.available(i)){colors[i]=0;continue;}if(occupied[i]!=null){used++;colors[i]=rackWineColor(occupied[i]);}else colors[i]=rack.reserved(i)?RACK_RESERVED:RACK_FREE;}
            cards.add(miniCard(rack.rack,(selectedCellar==null?rack.cellar+" · ":"")+used+" belegt · "+(rack.capacity-used)+" frei",miniRack(rack.rows,rack.cols,colors),()->rackView(rack)));
        }
        for(StorageAreas.Area area:StorageAreas.unconfigured(bottles,layouts,selectedCellar)){
            boolean linked=false;for(PhysicalRack rack:physical)if(rack.link(area.cellar,area.rack)!=null){linked=true;break;}
            if(linked||area.rack.isEmpty())continue;
            cards.add(miniCard(area.rack,area.count+" Fl. · "+area.bins.size()+" Fächer",null,()->areaView(area.cellar,area.rack)));
        }
        for(int i=0;i<cards.size();i+=2){
            LinearLayout line=horizontal();LinearLayout.LayoutParams left=new LinearLayout.LayoutParams(0,-2,1);left.setMarginEnd(dp(5));line.addView(cards.get(i),left);
            View right=i+1<cards.size()?cards.get(i+1):new View(this);line.addView(right,new LinearLayout.LayoutParams(0,-2,1));section.addView(line);gap(section,5);
        }
        if(cards.isEmpty())addButton(section,"Regale einrichten",false,this::rackMenu);gap(list,10);
    }
    private void dashboardRecent(boolean consumed,ArrayList<LabelThumb> pending){
        LinearLayout section=dashboardCard(list);sectionTitle(section,consumed?"Zuletzt entnommen":"Zuletzt erfasst","Alle ›",()->openInventory(consumed));
        ArrayList<Bottle> recent=new ArrayList<>();for(Bottle b:bottles)if(b.consumed==consumed&&inCellar(b))recent.add(b);
        if(consumed)recent.sort(Comparator.<Bottle,String>comparing(b->b.removedOn).reversed().thenComparing(Comparator.comparingLong((Bottle b)->b.id).reversed()));
        else recent.sort(Comparator.comparingLong((Bottle b)->b.id).reversed());
        int shown=0;HashSet<String> keys=new HashSet<>();
        for(Bottle b:recent){if(!keys.add(DashboardStats.wineKey(b)))continue;if(shown++>=3)break;
            LinearLayout row=horizontal();row.setGravity(android.view.Gravity.CENTER_VERTICAL);gap(section,8);
            row.addView(labelTile(b,pending),new LinearLayout.LayoutParams(dp(42),dp(54)));
            LinearLayout info=vertical();info.setPadding(dp(9),0,dp(6),0);info.addView(singleLine(b.name+" · "+(b.vintage==null?"o. J.":b.vintage),15,INK,true));
            info.addView(singleLine(consumed?(b.removedOn.isEmpty()?"Entnahmedatum unbekannt":b.removedOn)+" · "+b.producer:b.producer,12,MUTED,false));
            if(!consumed)info.addView(singleLine(b.rack+" "+b.slot,12,WINE,true));
            row.addView(info,new LinearLayout.LayoutParams(0,-2,1));row.addView(label("›",22,WINE,false));row.setFocusable(true);row.setOnClickListener(v->galleryDetails(Collections.singletonList(b)));section.addView(row);
        }
        if(shown==0)section.addView(label("Noch keine Einträge",13,MUTED,false));
    }
    private TextView singleLine(String value,int size,int color,boolean bold){
        TextView t=label(value,size,color,bold);t.setSingleLine(true);t.setEllipsize(android.text.TextUtils.TruncateAt.END);return t;
    }
    private View colorDot(int color){
        View v=new View(this);v.setBackground(rounded(color,5));return v;
    }
    private void sectionTitle(LinearLayout parent,String title,String action,Runnable open){
        LinearLayout row=horizontal();row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(label(title,19,INK,true),new LinearLayout.LayoutParams(0,-2,1));
        if(action!=null){Button b=button(action,false,open);b.setTextColor(WINE);b.setTextSize(12);b.setBackground(ripple(WHITE,12,WHITE));b.setPadding(dp(6),0,dp(6),0);row.addView(b,new LinearLayout.LayoutParams(-2,dp(44)));}
        parent.addView(row);
    }
    private void stockHero(DashboardStats.Summary summary,boolean includeMarket){
        LinearLayout hero=vertical();hero.setPadding(dp(16),dp(14),dp(16),dp(14));hero.setBackground(rounded(HERO,20));
        hero.addView(label("Bestand",13,WINE,true));gap(hero,8);
        LinearLayout numbers=horizontal();numbers.setGravity(Gravity.BOTTOM);
        LinearLayout count=vertical();count.addView(label(Integer.toString(summary.bottles),40,INK,true));count.addView(label("Flaschen",13,MUTED,false));
        LinearLayout wines=vertical();
        if(includeMarket){
            count.addView(label(summary.wines+" Weine & Jahrgänge",12,MUTED,false));
            wines.addView(label(summary.valued==0?"Offen":DashboardStats.money(summary.marketCents),23,WINE,true));
            wines.addView(label(summary.bottles>0&&summary.valued==summary.bottles?"Geschätzter Marktwert":"Marktwert · erfasster Teil",12,MUTED,false));
            wines.addView(label(summary.valued+" / "+summary.bottles+" bewertet",12,MUTED,false));
            if(summary.referenceOnly>0)wines.addView(label("+"+summary.referenceOnly+" mit Preisreferenz",12,MUTED,true));
        }else{wines.addView(label(Integer.toString(summary.wines),29,WINE,true));wines.addView(label("Weine & Jahrgänge",12,MUTED,false));}
        numbers.addView(count,new LinearLayout.LayoutParams(0,-2,1));numbers.addView(wines,new LinearLayout.LayoutParams(0,-2,1));hero.addView(numbers);
        if(summary.bottles>0){
            int[] colors={RACK_RED,RACK_WHITE,RACK_ROSE,RACK_SPARKLING,RACK_SWEET,RACK_PORT,RACK_UNKNOWN};
            String[] names={"Rot","Weiss","Rosé","Schaum","Süss","Port","Offen"};
            int[] amounts=DashboardStats.wineTypeCounts(summary.stock);
            gap(hero,12);LinearLayout track=horizontal();track.setBackground(rounded(WHITE,6));track.setClipToOutline(true);
            java.util.StringJoiner description=new java.util.StringJoiner(" · ");
            for(int i=0;i<colors.length;i++)if(amounts[i]>0){View slice=new View(this);slice.setBackgroundColor(colors[i]);track.addView(slice,new LinearLayout.LayoutParams(0,dp(8),amounts[i]));description.add(names[i]+" "+amounts[i]);}
            track.setContentDescription("Weintypen: "+description);hero.addView(track,new LinearLayout.LayoutParams(-1,dp(8)));
            gap(hero,7);hero.addView(label(description.toString(),12,MUTED,false));
        }
        hero.setOnClickListener(v->openInventory(false));hero.setFocusable(true);list.addView(hero);gap(list,10);
    }
    private void openMarketRanking(int sort){
        String rackFilter=statistics?dashboardRack:null;
        racksPage=false;dashboard=false;statistics=false;morePage=false;history=false;query="";dashboardRack=null;
        Arrays.fill(filters,null);filters[4]=rackFilter;maturityFilter=0;sortOrder=sort;inventoryScroll=0;inventoryLimit=PAGE_SIZE;home();
    }
    private void marketRankings(List<Bottle> stock,int year){
        List<List<Bottle>> groups=InventoryGroups.cards(stock,true);
        LinearLayout card=dashboardCard(list);sectionTitle(card,"Höchste bekannte Preise","Alle",()->openMarketRanking(MarketRanking.BEST_PRICE_DESC));
        marketTop(card,groups,MarketRanking.BEST_PRICE_DESC,year);
        card.addView(label("Marktwert, falls vorhanden; sonst Preisreferenz (auch historische).",12,MUTED,false));
        gap(card,10);sectionTitle(card,"Marktpotenzial","Alle",()->openMarketRanking(MarketRanking.POTENTIAL));
        marketTop(card,groups,MarketRanking.POTENTIAL,year);
        card.addView(label("Indikator aus Kritik und Trinkfenster, keine Renditeprognose.",12,MUTED,false));
    }
    private void marketTop(LinearLayout card,List<List<Bottle>> groups,int sort,int year){
        int count=0;for(List<Bottle> group:MarketRanking.sorted(groups,sort,year,b->CriticReviews.averageHundred(b.criticReviews))){
            if(MarketRanking.metric(group,sort,year,b->CriticReviews.averageHundred(b.criticReviews))==null)continue;
            Bottle b=group.get(0);TextView row=label(b.name+(b.vintage==null?"":" "+b.vintage)+" · "+(b.producer.isEmpty()?"":b.producer+" · ")+marketMetric(group,sort,year),13,INK,true);
            row.setPadding(dp(4),dp(7),dp(4),dp(7));row.setOnClickListener(v->galleryDetails(group));card.addView(row);
            if(++count==3)break;
        }
        if(count==0)card.addView(label("Noch keine ausreichend vollständigen Angaben.",13,MUTED,false));
    }
    private LinearLayout startAction(String title,int icon,boolean primary,Runnable action){
        LinearLayout tile=horizontal();tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setPadding(dp(12),dp(10),dp(12),dp(10));
        tile.setBackground(ripple(primary?WINE:WHITE,14,primary?WINE:LINE));
        int color=primary?WHITE:WINE;
        LinearLayout.LayoutParams iconParams=new LinearLayout.LayoutParams(dp(23),dp(23));iconParams.setMarginEnd(dp(8));
        tile.addView(navIcon(icon,color),iconParams);
        tile.addView(label(title,15,primary?WHITE:INK,true),new LinearLayout.LayoutParams(0,-2,1));
        tile.setMinimumHeight(dp(52));tile.setFocusable(true);tile.setContentDescription(title);tile.setOnClickListener(v->action.run());
        return tile;
    }
    private void startActions(){
        LinearLayout row=horizontal();
        LinearLayout.LayoutParams left=new LinearLayout.LayoutParams(0,-1,1);left.setMarginEnd(dp(8));
        row.addView(startAction("Etikett scannen",6,true,()->newFromScope(true)),left);
        row.addView(startAction("Wein suchen",5,false,this::quickSearch),new LinearLayout.LayoutParams(0,-1,1));
        list.addView(row,new LinearLayout.LayoutParams(-1,-2));gap(list,10);
    }
    private void marketOverview(DashboardStats.Summary d,boolean valueAlreadyShown){
        LinearLayout card=dashboardCard(list);
        sectionTitle(card,"Preise & Marktwert","Statistik ›",()->{dashboard=true;statistics=true;dashboardRack=null;home();});
        if(!valueAlreadyShown){
            card.addView(label(d.valued==0?"Noch kein Marktwert":DashboardStats.money(d.marketCents),26,WINE,true));
            card.addView(label(d.valued+" von "+d.bottles+" Flaschen bewertet",13,MUTED,false));gap(card,6);
        }
        int referenced=d.valued+d.referenceOnly;
        card.addView(label(referenced+" von "+d.bottles+" Flaschen mit Preisangabe",13,INK,true));gap(card,5);
        progressBar(card,referenced,d.bottles,READY,7);
        gap(card,10);
        Button known=button("Nach Preis",false,()->openMarketRanking(MarketRanking.BEST_PRICE_DESC));
        Button potential=button("Marktpotenzial",false,()->openMarketRanking(MarketRanking.POTENTIAL));
        pair(card,known,potential);
        addButton(card,"Recherchedatei importieren",true,()->pickResearchFile(defaultResearchCellar()));
    }
    private void renderStart(){
        int year=Calendar.getInstance().get(Calendar.YEAR);
        DashboardStats.Summary d=DashboardStats.summarize(bottles,selectedCellar,null,year);
        ArrayList<LabelThumb> pending=new ArrayList<>();
        sectionTitle(list,"Übersicht","Anpassen",this::dashboardSetup);
        ArrayList<String> modules=dashboardModules();
        boolean combinedMarket=modules.contains("bestand")&&modules.contains("markt");
        for(String id:modules){
            if(id.startsWith("filter:")){
                FilterPreset preset=presetForModule(id);if(preset!=null){
                    LinearLayout card=dashboardCard(list);card.addView(label(preset.name,19,WINE,true));
                    card.addView(label(presetCount(preset)+" passende Flaschen",14,MUTED,false));addButton(card,"Ansicht öffnen",false,()->applyPreset(preset));
                }continue;
            }
            switch(id){
                case "bestand":stockHero(d,combinedMarket);break;
                case "suche":startActions();break;
                case "trinkreife":{
                    LinearLayout card=dashboardCard(list);sectionTitle(card,"Trinkreife","Details ›",()->{dashboard=true;statistics=true;dashboardRack=null;home();});
                    int urgent=d.maturity[0]+d.maturity[1];
                    gap(card,4);card.addView(label(urgent+" Flaschen bald trinken",21,urgent>0?URGENT:READY,true));
                    if(d.bottles>0){
                        gap(card,8);LinearLayout track=horizontal();track.setBackground(rounded(WHITE,5));track.setClipToOutline(true);
                        for(int i=0;i<d.maturity.length;i++)if(d.maturity[i]>0){View seg=new View(this);seg.setBackgroundColor(MATURITY_COLORS[i]);track.addView(seg,new LinearLayout.LayoutParams(0,dp(8),d.maturity[i]));}
                        track.setContentDescription("Trinkreifeverteilung");card.addView(track,new LinearLayout.LayoutParams(-1,dp(8)));
                    }
                    gap(card,5);card.addView(label(d.maturity[2]+" trinkbereit · "+d.maturity[3]+" lagern · "+d.maturity[4]+" offen",13,MUTED,false));
                    if(urgent>0)addButton(card,"Dringend trinken ansehen",true,()->dashboardDrill(-1,null,null,7));break;
                }
                case "regale":dashboardRacks();break;
                case "neu":dashboardRecent(false,pending);break;
                case "archiv":dashboardRecent(true,pending);break;
                case "markt":marketOverview(d,combinedMarket);break;
                case "recherche":{
                    LinearLayout card=dashboardCard(list);sectionTitle(card,"Recherchefortschritt",null,null);
                    PriceResearch.Coverage rc=PriceResearch.Coverage.of(PriceResearch.groups(d.stock,selectedCellar,false));
                    card.addView(label(rc.any+" von "+rc.total+" Weinpositionen mit Zusatzdaten",16,WINE,true));gap(card,7);
                    progressBar(card,rc.any,rc.total,READY,8);gap(card,10);
                    coverage(card,"Kritikerbewertungen",rc.critics,rc.total);
                    coverage(card,"Trinkfenster",rc.windows,rc.total);
                    coverage(card,"Positionen mit Preisangabe",rc.anyPrice,rc.total);
                    coverage(card,"Preisreferenzen",rc.references,rc.total);
                    coverage(card,"Marktwertschätzungen",rc.estimates,rc.total);
                    if(!modules.contains("markt"))addButton(card,"Recherchedatei importieren",true,()->pickResearchFile(defaultResearchCellar()));
                    addButton(card,"Recherche verwalten",false,this::researchMenu);break;
                }
                case "daten":{LinearLayout card=dashboardCard(list);card.addView(label("Datenqualität",19,WINE,true));coverage(card,"Trinkfenster",d.bottles-d.maturity[4],d.bottles);coverage(card,"Bewertete Flaschen",d.valued,d.bottles);addButton(card,"Bestand prüfen",false,this::qualityMenu);break;}
                case "rebsorten":chartCard("Rebsorten",DashboardStats.grapes(d.stock,6),d.bottles,false,null,"Anzahl Flaschen (Cuvées mehrfach)");break;
                case "laender":chartCard("Länder",DashboardStats.categories(d.stock,b->b.country,5),d.bottles,false,b->dashboardDrill(0,b.raw,null,0),"Anzahl Flaschen");break;
            }
        }
        loadThumbnails(pending);
    }
    private void qualityMenu(){
        new AlertDialog.Builder(this).setTitle("Datenqualität")
            .setItems(new String[]{"Weintyp-Schreibweisen gesammelt korrigieren","Fehlende und auffällige Angaben","Fehlende Etikettenfotos ergänzen","Weintypen mit ChatGPT prüfen"},(d,w)->{
                if(w==0)qualityWineTypes();else if(w==1)qualityDialog();else if(w==2)qualityPhotoDialog();else qualityResearchPrompt();
            }).setNegativeButton("Schliessen",null).show();
    }
    private void qualityWineTypes(){
        java.util.Map<String,List<Bottle>> groups=Bottle.wineTypeCorrections(db.list(),selectedCellar);
        if(groups.isEmpty()){error("Keine eindeutigen Weintyp-Schreibfehler in diesem Keller gefunden.");return;}
        List<String> keys=new ArrayList<>(groups.keySet());
        String[] labels=new String[keys.size()];boolean[] picked=new boolean[keys.size()];
        int total=0;
        for(int i=0;i<keys.size();i++){
            String raw=keys.get(i);int size=groups.get(raw).size();total+=size;
            labels[i]=raw+" → "+Bottle.wineTypeSuggestion(raw)+" · "+size+" "+(size==1?"Flasche":"Flaschen");
        }
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Schreibweisen prüfen · "+total+" Flaschen")
            .setMultiChoiceItems(labels,picked,(d,i,on)->picked[i]=on)
            .setNeutralButton("Alle wählen",null).setNegativeButton("Abbrechen",null)
            .setPositiveButton("Korrigieren",null).create();
        dialog.setOnShowListener(d->{
            dialog.getButton(-3).setOnClickListener(v->{Arrays.fill(picked,true);for(int i=0;i<picked.length;i++)dialog.getListView().setItemChecked(i,true);});
            dialog.getButton(-1).setOnClickListener(v->{
                List<Bottle> approved=new ArrayList<>();
                for(int i=0;i<picked.length;i++)if(picked[i])approved.addAll(groups.get(keys.get(i)));
                if(approved.isEmpty()){error("Bitte mindestens eine Schreibweise auswählen.");return;}
                try{int count=db.correctWineTypes(approved);dialog.dismiss();home();Toast.makeText(this,count+" Flaschen korrigiert",Toast.LENGTH_LONG).show();}
                catch(Exception e){error(e.getMessage());}
            });
        });dialog.show();
    }
    private void qualityPhotoDialog(){
        List<Bottle> stock=db.list();HashSet<Long> pictures=db.photoIds();
        ArrayList<Bottle> targets=new ArrayList<>(),sources=new ArrayList<>();
        for(Bottle target:stock)if(!target.consumed&&inCellar(target)&&!pictures.contains(target.id)){
            for(Bottle candidate:stock)if(pictures.contains(candidate.id)&&Bottle.sameLabelVintage(target,candidate)){targets.add(target);sources.add(candidate);break;}
        }
        if(targets.isEmpty()){error("Keine fehlenden Fotos mit exakter Wein-, Jahrgangs- und Formatübereinstimmung gefunden.");return;}
        String[] labels=new String[targets.size()];boolean[] chosen=new boolean[targets.size()];
        for(int i=0;i<labels.length;i++){
            Bottle b=targets.get(i),source=sources.get(i);labels[i]=b.name+" · "+b.vintage+" · "+b.bottleMl+" ml\n"+b.cellar+" · "+b.rack+" "+b.slot+" ← "+source.cellar+" · "+source.rack+" "+source.slot;
        }
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Passende Fotos · "+targets.size()).setMultiChoiceItems(labels,chosen,(d,i,on)->chosen[i]=on)
            .setNeutralButton("Alle wählen",null).setNegativeButton("Abbrechen",null).setPositiveButton("Fotos übernehmen",null).create();
        dialog.setOnShowListener(d->{
            dialog.getButton(-3).setOnClickListener(v->{Arrays.fill(chosen,true);for(int i=0;i<chosen.length;i++)dialog.getListView().setItemChecked(i,true);});
            dialog.getButton(-1).setOnClickListener(v->{
                LinkedHashMap<Long,Long> pairs=new LinkedHashMap<>();for(int i=0;i<chosen.length;i++)if(chosen[i])pairs.put(targets.get(i).id,sources.get(i).id);
                if(pairs.isEmpty()){error("Bitte mindestens ein Foto auswählen.");return;}
                try{int updated=db.copyMissingPhotos(pairs);dialog.dismiss();cancelThumbnails(true);home();Toast.makeText(this,updated+" fehlende Fotos ergänzt",Toast.LENGTH_LONG).show();}
                catch(Exception e){error(e.getMessage());}
            });
        });dialog.show();
    }
    private void qualityResearchPrompt(){
        LinkedHashMap<String,Bottle> unique=new LinkedHashMap<>();for(Bottle b:db.list())if(!b.consumed&&inCellar(b)&&!b.isPendingLabel())unique.putIfAbsent(DashboardStats.wineKey(b),b);
        if(unique.isEmpty()){error("Keine Weine mit erfasster Identität.");return;}
        List<Bottle> values=new ArrayList<>(unique.values());String[] labels=new String[values.size()];boolean[] picked=new boolean[values.size()];
        for(int i=0;i<labels.length;i++){Bottle b=values.get(i);labels[i]=b.name+" · "+b.producer+" · "+(b.vintage==null?"NV":b.vintage)+" · "+b.wineType;picked[i]=i<25;}
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Bis zu 25 konkrete Weine prüfen").setMultiChoiceItems(labels,picked,(d,i,on)->picked[i]=on)
            .setNegativeButton("Abbrechen",null).setPositiveButton("Prüfauftrag kopieren",null).create();
        dialog.setOnShowListener(d->dialog.getButton(-1).setOnClickListener(v->{try{
            org.json.JSONArray rows=new org.json.JSONArray();for(int i=0;i<picked.length;i++)if(picked[i]){
                Bottle b=values.get(i);rows.put(new org.json.JSONObject().put("wein",b.name).put("produzent",b.producer).put("jahrgang",b.vintage==null?org.json.JSONObject.NULL:b.vintage)
                    .put("land",b.country).put("region",b.region).put("rebsorten",b.grapes).put("weintyp",b.wineType));
            }
            if(rows.length()<1||rows.length()>25){error("Bitte 1 bis 25 Weine auswählen.");return;}
            String prompt="Prüfe im Web die Weinidentität und klassifiziere Weintyp, Herkunft und Rebsorten anhand konkreter Produzenten- oder Händlerquellen für den angegebenen Wein und Jahrgang. Gib je Wein alte und vorgeschlagene Angaben, belegende URLs und Unsicherheit an. Nicht aus der Rebsorte allein auf Rotwein, Weisswein oder Rosé schliessen. Unklare Ergebnisse als ungeklärt markieren. Keine erfundenen Daten. Keine automatischen Änderungen; ich prüfe die Vorschläge manuell.\n\n"+rows.toString(2);
            dialog.dismiss();copyOrShare("Wein-Datenprüfung",prompt);
        }catch(Exception e){error(e.getMessage());}}));dialog.show();
    }
    private void qualityDialog(){
        List<Bottle> stock=db.list();ArrayList<Bottle> flagged=new ArrayList<>();
        java.util.Map<String,HashSet<String>> seenTypes=new java.util.HashMap<>();
        for(Bottle b:stock)if(!b.consumed&&!b.producer.isEmpty()&&!b.name.isEmpty()&&!Bottle.wineTypeSuggestion(b.wineType).isEmpty()){
            String key=Bottle.normalize(b.producer)+"|"+Bottle.normalize(b.name);
            seenTypes.computeIfAbsent(key,k->new HashSet<>()).add(Bottle.wineTypeSuggestion(b.wineType));
        }
        java.util.function.Predicate<Bottle> conflict=b->seenTypes.getOrDefault(Bottle.normalize(b.producer)+"|"+Bottle.normalize(b.name),new HashSet<>()).size()>1;
        for(Bottle b:stock)if(!b.consumed&&inCellar(b)&&(b.wineType.isEmpty()||Bottle.wineTypeSuggestion(b.wineType).isEmpty()||b.country.isEmpty()||b.grapes.isEmpty()||b.isPendingLabel()||conflict.test(b)||b.vintage!=null&&b.vintage>Calendar.getInstance().get(Calendar.YEAR)||!b.wineType.isEmpty()&&!Bottle.wineTypeSuggestion(b.wineType).equals(b.wineType)))flagged.add(b);
        ArrayList<String> labels=new ArrayList<>();for(Bottle b:flagged){
            ArrayList<String> issues=new ArrayList<>();if(b.wineType.isEmpty()||Bottle.wineTypeSuggestion(b.wineType).isEmpty())issues.add("Weintyp prüfen");if(b.country.isEmpty())issues.add("Herkunft fehlt");if(b.grapes.isEmpty())issues.add("Rebsorten fehlen");if(b.isPendingLabel())issues.add("Etikett offen");if(conflict.test(b))issues.add("Unterschiedliche Weintypen für denselben Wein");if(b.vintage!=null&&b.vintage>Calendar.getInstance().get(Calendar.YEAR))issues.add("Jahrgang liegt in der Zukunft");if(!b.wineType.isEmpty()&&!Bottle.wineTypeSuggestion(b.wineType).isEmpty()&&!Bottle.wineTypeSuggestion(b.wineType).equals(b.wineType))issues.add("Weintyp-Schreibweise prüfen");
            labels.add(b.name+" · "+(b.vintage==null?"NV":b.vintage)+"\n"+android.text.TextUtils.join(" · ",issues)+"\n"+b.rack+" / "+b.slot);
        }
        AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle("Datenprüfung · "+flagged.size()+" Einträge").setNegativeButton("Schliessen",null);
        if(flagged.isEmpty())dialog.setMessage("Keine fehlenden oder unbekannten Angaben in dieser lokalen Prüfung. Die tatsächliche Weinklassifikation braucht einen Abgleich mit Quellen.");
        else dialog.setItems(labels.toArray(new String[0]),(d,i)->form(flagged.get(i)));
        dialog.show();
    }
    private void newFromScope(){newFromScope(false);}
    private void newFromScope(boolean capture){
        Bottle b=new Bottle();if(selectedCellar!=null)b.cellar=selectedCellar;
        else {String recent=uiPrefs().getString("lastIntakeCellar",null);if(recent!=null&&cellarNames().contains(recent))b.cellar=recent;}
        if(!dashboard&&!history&&selectedCellar!=null&&filters[4]!=null&&!filters[4].isEmpty()){
            b.rack=filters[4];RackLayout layout=findRack(b.cellar,b.rack);
            if(layout!=null){
                int free=layout.firstFree(bottles);if(free<0){error("Dieses Regal ist voll. Bitte einen anderen Lagerort wählen.");return;}
                b.slot=layout.slot(free);
            }else if(filters[6]!=null&&!filters[6].isEmpty()){
                for(Bottle existing:bottles)if(!existing.consumed&&existing.sharedSlot&&Bottle.matchesValue(existing.cellar,b.cellar)&&Bottle.matchesValue(existing.rack,b.rack)&&Bottle.matchesValue(existing.slot,filters[6])){
                    b.slot=existing.slot;b.sharedSlot=true;break;
                }
            }
        }
        if(dashboard&&statistics&&dashboardRack!=null&&!dashboardRack.isEmpty()){
            b.rack=dashboardRack;RackLayout layout=findRack(b.cellar,b.rack);
            if(layout!=null){int free=layout.firstFree(bottles);if(free<0){error("Dieses Regal ist voll. Bitte einen anderen Lagerort wählen.");return;}b.slot=layout.slot(free);}
        }
        if(b.rack.isEmpty()&&!b.cellar.isEmpty()){
            String last=uiPrefs().getString("lastIntakeRack:"+Bottle.normalize(b.cellar),"");
            RackLayout r=findRack(b.cellar,last);
            if(r!=null){int pos=r.firstFree(bottles);if(pos>=0){b.rack=r.rack;b.slot=r.slot(pos);}}
        }
        form(b);
        if(capture){scanAfterPhoto=true;takePhoto();}
    }
    private void rememberInventory(){
        if(!dashboard&&!racksPage&&!morePage&&!editing&&!history&&currentScroll!=null)
            inventorySessions.put(scopeKey(),new InventorySession(query,filters,maturityFilter,sortOrder,currentScroll.getScrollY(),visibleLimit));
    }
    private void openInventoryTab(){
        if(!dashboard&&!racksPage&&!morePage&&!history)return;
        InventorySession session=inventorySessions.get(scopeKey());
        racksPage=false;dashboard=false;statistics=false;history=false;dashboardRack=null;
        query=session==null?"":session.query;
        filters=session==null?new String[filterNames.length]:session.filters.clone();
        maturityFilter=session==null?0:session.maturity;sortOrder=session==null?0:session.sort;
        inventoryScroll=session==null?0:session.scroll;inventoryLimit=session==null?PAGE_SIZE:session.limit;
        home();
        if(inventoryLimit>visibleLimit){visibleLimit=inventoryLimit;showResults();}
        ScrollView sc=currentScroll;int y=inventoryScroll;if(sc!=null)sc.post(()->sc.scrollTo(0,y));
    }
    private void resetResults(){
        if(bulkMode&&!bulkSelected.isEmpty())Toast.makeText(this,"Auswahl wegen geänderter Ansicht aufgehoben",Toast.LENGTH_SHORT).show();
        discardBulkSelection();
        visibleLimit=PAGE_SIZE;inventoryScroll=0;inventoryLimit=PAGE_SIZE;
        if(currentScroll!=null)currentScroll.scrollTo(0,0);
        showResults();
    }
    private void openInventory(boolean consumed){
        rememberInventory();
        if(dashboard||morePage||history!=consumed){Arrays.fill(filters,null);filters[4]=statistics?dashboardRack:null;maturityFilter=0;sortOrder=0;query="";}
        inventoryScroll=0;inventoryLimit=PAGE_SIZE;
        racksPage=false;dashboard=false;statistics=false;history=consumed;home();
    }
    private void dashboardDrill(int field,String value,String country,int maturity){
        String rackFilter=statistics?dashboardRack:null;
        racksPage=false;dashboard=false;statistics=false;history=false;query="";dashboardRack=null;Arrays.fill(filters,null);filters[4]=rackFilter;
        if(field>=0)filters[field]=value;if(country!=null)filters[0]=country;
        maturityFilter=maturity;sortOrder=maturity>0?1:0;home();
    }
    private void dashboardScopeDialog(){
        ArrayList<String[]> choices=new ArrayList<>();ArrayList<String> labels=new ArrayList<>();
        labels.add("Alle Regale");LinkedHashMap<List<String>,String[]> distinct=new LinkedHashMap<>();
        for(Bottle b:bottles)if(!b.consumed&&inCellar(b))distinct.putIfAbsent(Arrays.asList(Bottle.normalize(b.cellar),Bottle.normalize(b.rack)),new String[]{b.cellar,b.rack});
        for(RackLayout r:db.racks())if(selectedCellar==null||Bottle.matchesValue(r.cellar,selectedCellar))distinct.putIfAbsent(Arrays.asList(Bottle.normalize(r.cellar),Bottle.normalize(r.rack)),new String[]{r.cellar,r.rack});
        choices.addAll(distinct.values());choices.sort(Comparator.<String[],String>comparing(a->a[0],String.CASE_INSENSITIVE_ORDER).thenComparing(a->a[1],String.CASE_INSENSITIVE_ORDER));
        for(String[] c:choices){int n=0;for(Bottle b:bottles)if(!b.consumed&&Bottle.matchesValue(b.cellar,c[0])&&Bottle.matchesValue(b.rack,c[1]))n++;
            labels.add((selectedCellar==null?c[0]+" · ":"")+(c[1].isEmpty()?"Ohne Regal":c[1])+" · "+n+" Fl.");}
        new AlertDialog.Builder(this).setTitle("Regal für die Übersicht wählen").setItems(labels.toArray(new String[0]),(d,w)->{
            if(w==0)dashboardRack=null;else{String[] c=choices.get(w-1);selectedCellar=c[0];dashboardRack=c[1];}
            dashboard=true;history=false;home();
        }).setNegativeButton("Abbrechen",null).show();
    }
    private LinearLayout dashboardCard(LinearLayout parent){
        LinearLayout card=vertical();card.setPadding(dp(14),dp(13),dp(14),dp(13));card.setBackground(surface(WHITE,16,LINE));
        parent.addView(card,new LinearLayout.LayoutParams(-1,-2));gap(parent,10);return card;
    }
    private LinearLayout metricCard(String title,String value,String detail){
        LinearLayout c=vertical();c.setPadding(dp(12),dp(12),dp(12),dp(12));c.setBackground(rounded(WHITE,12));
        c.addView(label(title,13,MUTED,true));gap(c,5);c.addView(label(value,26,WINE,true));if(!detail.isEmpty())c.addView(label(detail,12,MUTED,false));return c;
    }
    private void twoMetrics(LinearLayout parent,LinearLayout first,LinearLayout second){
        LinearLayout line=horizontal();LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);lp.setMarginEnd(dp(8));line.addView(first,lp);
        line.addView(second,new LinearLayout.LayoutParams(0,-1,1));parent.addView(line,new LinearLayout.LayoutParams(-1,-2));gap(parent,10);
    }
    private void progressBar(LinearLayout parent,long numerator,long denominator,int color,int height){
        LinearLayout track=horizontal();track.setBackground(rounded(0xffeee6e1,5));track.setClipToOutline(true);
        float proportion=denominator<=0?0f:Math.max(0f,Math.min(1f,(float)((double)numerator/denominator)));
        if(proportion>0){View fill=new View(this);fill.setBackground(rounded(color,5));track.addView(fill,new LinearLayout.LayoutParams(0,dp(height),proportion));}
        if(proportion<1){View remainder=new View(this);track.addView(remainder,new LinearLayout.LayoutParams(0,dp(height),1-proportion));}
        parent.addView(track,new LinearLayout.LayoutParams(-1,dp(height)));
    }
    private String percent(long n,long total){return total==0?"0%":Math.round(n*100.0/total)+"%";}
    private static final int[] CHART_COLORS={0xff69283c,0xffb66555,0xffbd9352,0xff476b60,0xff737d95,0xffa9978c,0xffc7bcae};
    private static final int[] MATURITY_COLORS={URGENT,SOON,READY,0xff526b91,0xffaaa19c};
    private final class DonutView extends View{
        private final List<DashboardStats.Bucket> values;private final long total;
        private final android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        DonutView(List<DashboardStats.Bucket> values,long total){super(MainActivity.this);this.values=values;this.total=total;setContentDescription("Diagramm Weintypen, "+total+" Flaschen");}
        @Override protected void onDraw(android.graphics.Canvas canvas){
            super.onDraw(canvas);float size=Math.min(getWidth(),getHeight()),cx=getWidth()/2f,cy=getHeight()/2f;
            float stroke=dp(21),radius=(size-stroke)/2-dp(4);if(radius<=0)return;
            android.graphics.RectF rect=new android.graphics.RectF(cx-radius,cy-radius,cx+radius,cy+radius);
            paint.setStyle(android.graphics.Paint.Style.STROKE);paint.setStrokeWidth(stroke);paint.setColor(0xffeee6e1);canvas.drawCircle(cx,cy,radius,paint);
            if(total>0){float start=-90;for(int i=0;i<values.size();i++){float angle=(float)(360.0*values.get(i).value/total);
                paint.setColor(CHART_COLORS[i%CHART_COLORS.length]);canvas.drawArc(rect,start,angle,false,paint);start+=angle;}}
            paint.setStyle(android.graphics.Paint.Style.FILL);paint.setColor(WINE);paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextAlign(android.graphics.Paint.Align.CENTER);paint.setTextSize(dp(23));
            canvas.drawText(Long.toString(total),cx,cy+dp(5),paint);
        }
    }
    private void priceCoverage(LinearLayout card,DashboardStats.Summary d){
        gap(card,8);sectionTitle(card,"Preisabdeckung",null,null);
        legendLine(card,"Mit Marktwert",Integer.toString(d.valued),WINE,()->dashboardDrill(8,"Bewertet",null,0));
        legendLine(card,"Nur Preisreferenz",Integer.toString(d.referenceOnly),READY,()->dashboardDrill(8,"Nur Preisreferenz",null,0));
        if(d.referenceOnly>0)card.addView(label("Preisreferenzen können auch historisch sein. Nicht im Marktwert enthalten.",12,MUTED,false));
        legendLine(card,"Ohne Preis",Integer.toString(d.bottles-d.valued-d.referenceOnly),MUTED,()->dashboardDrill(8,"Ohne Preis",null,0));
        addButton(card,"Preise recherchieren",false,()->researchActions(defaultResearchCellar()));
    }
    private void renderDashboardSafely(){
        try{renderDashboard();}
        catch(RuntimeException e){
            android.util.Log.e("Kellerklar","Statistik konnte nicht aufgebaut werden",e);
            list.removeAllViews();
            LinearLayout card=dashboardCard(list);
            card.addView(label("Statistik nicht verfügbar",20,INK,true));
            card.addView(label("Die Ansicht konnte nicht geladen werden. Dein Bestand wurde nicht verändert.",14,MUTED,false));
            addButton(card,"Erneut versuchen",true,this::home);
            addButton(card,"Zur Startseite",false,()->{statistics=false;dashboardRack=null;home();});
        }
    }
    private void renderDashboard(){
        DashboardStats.Summary d=DashboardStats.summarize(bottles,selectedCellar,dashboardRack,Calendar.getInstance().get(Calendar.YEAR));
        String scope=dashboardRack==null?"Alle Regale":dashboardRack.isEmpty()?"Ohne Regal":dashboardRack;
        addButton(list,"Regal: "+scope,false,this::dashboardScopeDialog);gap(list,10);
        twoMetrics(list,metricCard("Flaschen",Integer.toString(d.bottles),"Aktueller Bestand"),metricCard("Weine",Integer.toString(d.wines),"Je Wein & Jahrgang"));
        LinearLayout value=dashboardCard(list);
        value.addView(label(d.valued==d.bottles&&d.bottles>0?"Geschätzter Gesamtmarktwert":"Marktwert · erfasster Teil",14,MUTED,true));
        value.addView(label(d.valued==0?"–":DashboardStats.money(d.marketCents),30,WINE,true));
        value.addView(label(d.valued+" von "+d.bottles+" Flaschen bewertet · "+percent(d.valued,d.bottles),13,MUTED,false));gap(value,6);
        progressBar(value,d.valued,d.bottles,WINE,8);priceCoverage(value,d);gap(value,12);
        value.addView(label("Erfasste Kaufpreise",14,MUTED,true));
        value.addView(label(d.priced==0?"–":DashboardStats.money(d.purchaseCents),21,INK,true));
        value.addView(label(d.priced+" von "+d.bottles+" Flaschen mit Kaufpreis",12,MUTED,false));
        if(d.valued<d.bottles)value.addView(label("Fehlende Marktwerte werden nicht als null bewertet.",12,MUTED,false));
        marketRankings(d.stock,Calendar.getInstance().get(Calendar.YEAR));
        pair(list,button("Regalansicht",false,this::rackMenu),button("Weinrecherche",false,this::researchMenu));gap(list,8);
        int open=0;for(Bottle b:d.stock)if(b.isPendingLabel())open++;
        if(open>0)addButton(list,"Offene Etiketten · "+open,false,()->{
            dashboard=false;history=false;query=Bottle.OPEN_LABEL_NAME;Arrays.fill(filters,null);filters[4]=dashboardRack;maturityFilter=0;home();
        });
        if(dashboardRack!=null&&!dashboardRack.isEmpty()&&selectedCellar!=null){
            RackLayout rack=findRack(selectedCellar,dashboardRack);
            if(rack!=null){int used=0;for(Bottle b:rack.occupied(bottles))if(b!=null)used++;
                LinearLayout occupancy=dashboardCard(list);occupancy.addView(label("Regalbelegung",19,WINE,true));occupancy.addView(label(used+" von "+rack.capacity+" Plätzen belegt · "+(rack.capacity-used)+" frei",14,INK,false));gap(occupancy,7);progressBar(occupancy,used,rack.capacity,READY,10);}
        }
        if(d.bottles==0){LinearLayout empty=dashboardCard(list);empty.addView(label("Noch keine Flaschen in diesem Bereich",18,WINE,true));empty.addView(label("Erfasse Weine, um hier deine Kennzahlen und Diagramme zu sehen.",14,MUTED,false));return;}
        LinearLayout maturity=dashboardCard(list);
        maturity.addView(label("Trinkreife",20,WINE,true));gap(maturity,8);
        LinearLayout segments=horizontal();segments.setBackground(rounded(0xffeee6e1,5));
        for(int i=0;i<5;i++)if(d.maturity[i]>0){View segment=new View(this);segment.setBackgroundColor(MATURITY_COLORS[i]);segments.addView(segment,new LinearLayout.LayoutParams(0,dp(13),d.maturity[i]));}
        maturity.addView(segments,new LinearLayout.LayoutParams(-1,dp(13)));gap(maturity,8);
        String[] maturityLabels={"Trinkfenster überschritten","Bald trinken","Trinkbereit","Noch lagern","Trinkfenster unbekannt"};
        int[] maturityFilters={4,6,8,3,5};
        for(int i=0;i<5;i++){final int f=maturityFilters[i];legendLine(maturity,maturityLabels[i],d.maturity[i]+" · "+percent(d.maturity[i],d.bottles),MATURITY_COLORS[i],()->dashboardDrill(-1,null,null,f));}
        if(d.maturity[0]+d.maturity[1]>0){
            addButton(maturity,"Dringend / bald trinken · "+(d.maturity[0]+d.maturity[1]),true,()->dashboardDrill(-1,null,null,7));
            ArrayList<Bottle> urgent=new ArrayList<>();for(Bottle b:d.stock)if(b.drinkingPriority(Calendar.getInstance().get(Calendar.YEAR))<2)urgent.add(b);
            urgent.sort(Comparator.<Bottle>comparingInt(b->b.drinkUntil).thenComparing(b->b.name));
            HashSet<String> shown=new HashSet<>();
            for(Bottle b:urgent){if(!shown.add(DashboardStats.wineKey(b)))continue;if(shown.size()>3)break;
                TextView name=label(b.name+(b.vintage==null?"":" · "+b.vintage)+" · bis "+b.drinkUntil,14,INK,true);name.setPadding(0,dp(7),0,dp(7));name.setOnClickListener(v->form(b));maturity.addView(name);}
        }
        List<DashboardStats.Bucket> types=DashboardStats.wineTypes(d.stock);
        LinearLayout type=dashboardCard(list);type.addView(label("Weintypen",20,WINE,true));gap(type,6);
        LinearLayout donutRow=horizontal();donutRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        donutRow.addView(new DonutView(types,d.bottles),new LinearLayout.LayoutParams(dp(120),dp(130)));
        LinearLayout legend=vertical();legend.setPadding(dp(8),0,0,0);donutRow.addView(legend,new LinearLayout.LayoutParams(0,-2,1));
        for(int i=0;i<types.size();i++){DashboardStats.Bucket b=types.get(i);legendLine(legend,b.label,Long.toString(b.value),CHART_COLORS[i%CHART_COLORS.length],b.raw==null?null:()->dashboardDrill(2,b.raw,null,0));}
        type.addView(donutRow);
        chartCard("Top Regionen",DashboardStats.regions(d.stock,5,false),d.bottles,false,b->dashboardDrill(1,b.raw,b.extra,0),"Anzahl Flaschen");
        chartCard("Länder",DashboardStats.categories(d.stock,b->b.country,5),d.bottles,false,b->dashboardDrill(0,b.raw,null,0),"Anzahl Flaschen");
        if(d.valued>0)chartCard("Marktwert nach Region",DashboardStats.regions(d.stock,5,true),d.marketCents,true,b->dashboardDrill(1,b.raw,b.extra,0),"Nur erfasste Marktwerte");
        chartCard("Rebsorten",DashboardStats.grapes(d.stock,6),d.bottles,false,null,"Mehrfachnennungen bei Cuvées möglich");
        chartCard("Jahrgänge",DashboardStats.categories(d.stock,b->b.vintage==null?"":b.vintage.toString(),6),d.bottles,false,b->dashboardDrill(5,b.raw,null,0),"Anzahl Flaschen");
        chartCard("Top Produzenten",DashboardStats.categories(d.stock,b->b.producer,5),d.bottles,false,null,"Anzahl Flaschen");
        if(dashboardRack==null)chartCard("Regale",DashboardStats.racks(d.stock,6,selectedCellar!=null),d.bottles,false,b->{selectedCellar=b.extra;dashboardRack=b.raw;home();},"Regal antippen für Wert und Bestand");
        LinearLayout completeness=dashboardCard(list);completeness.addView(label("Datenqualität",20,WINE,true));
        coverage(completeness,"Lagerplätze",d.located,d.bottles);coverage(completeness,"Kritikerbewertungen",d.critics,d.bottles);
        coverage(completeness,"Trinkfenster",d.bottles-d.maturity[4],d.bottles);
    }
    private void legendLine(LinearLayout parent,String title,String count,int color,Runnable onClick){
        LinearLayout line=horizontal();line.setGravity(android.view.Gravity.CENTER_VERTICAL);line.setPadding(0,dp(4),0,dp(4));
        View mark=new View(this);mark.setBackground(rounded(color,3));LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(dp(10),dp(10));mp.setMarginEnd(dp(7));line.addView(mark,mp);
        TextView text=label(title,13,INK,false);line.addView(text,new LinearLayout.LayoutParams(0,-2,1));
        TextView number=label(count,13,INK,true);line.addView(number);parent.addView(line);
        if(onClick!=null){line.setFocusable(true);line.setOnClickListener(v->onClick.run());}
    }
    private void coverage(LinearLayout parent,String title,int n,int total){
        gap(parent,9);legendLine(parent,title,n+" / "+total,READY,null);progressBar(parent,n,total,READY,7);
    }
    private void chartCard(String title,List<DashboardStats.Bucket> buckets,long total,boolean money,java.util.function.Consumer<DashboardStats.Bucket> select,String subtitle){
        LinearLayout card=dashboardCard(list);card.addView(label(title,20,WINE,true));card.addView(label(subtitle,12,MUTED,false));
        for(DashboardStats.Bucket b:buckets){
            LinearLayout row=vertical();row.setPadding(0,dp(7),0,dp(4));
            LinearLayout header=horizontal();TextView name=label(b.label,14,INK,true);header.addView(name,new LinearLayout.LayoutParams(0,-2,1));
            TextView amount=label(money?DashboardStats.money(b.value):b.value+" · "+percent(b.value,total),13,INK,false);header.addView(amount);
            row.addView(header);gap(row,5);progressBar(row,b.value,total,WINE,8);card.addView(row);
            if(select!=null&&b.raw!=null){row.setFocusable(true);row.setOnClickListener(v->select.accept(b));}
        }
    }
    private boolean inCellar(Bottle b){return Bottle.matchesValue(b.cellar,selectedCellar);}
    private TreeSet<String> cellarNames(){
        TreeSet<String> names=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for(Bottle b:db.list())names.add(b.cellar);
        for(RackLayout r:db.racks())names.add(r.cellar);
        for(PhysicalRack p:db.physicalRacks())for(PhysicalRack.Link l:p.links)names.add(l.cellar);
        if(names.isEmpty())names.add(Bottle.DEFAULT_CELLAR);
        return names;
    }
    private void cellarMenu(){
        ArrayList<String> names=new ArrayList<>(cellarNames());ArrayList<String> display=new ArrayList<>();display.add("Alle Keller");
        for(String name:names){
            int n=0;for(Bottle b:bottles)if(!b.consumed&&Bottle.matchesValue(b.cellar,name))n++;
            display.add(name+" · "+n+" Fl.");
        }
        display.add("+ Neuen Keller erfassen");display.add("Keller verwalten / löschen");
        new AlertDialog.Builder(this).setTitle("Keller wählen").setItems(display.toArray(new String[0]),(d,w)->{
            if(w==display.size()-1){manageCellars();return;}
            if(w==display.size()-2){
                Bottle b=new Bottle();b.cellar="";form(b);return;
            }
            rememberInventory();selectedCellar=w==0?null:names.get(w-1);uiPrefs().edit().putString("selectedCellar",selectedCellar).apply();dashboardRack=null;query="";Arrays.fill(filters,null);maturityFilter=0;inventoryScroll=0;inventoryLimit=PAGE_SIZE;home();
        }).setNegativeButton("Abbrechen",null).show();
    }
    private void manageCellars(){
        List<Bottle> stock=db.list();TreeSet<String> names=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for(Bottle b:stock)names.add(b.cellar);
        for(RackLayout r:db.racks())names.add(r.cellar);
        if(names.isEmpty()){error("Keine angelegten Keller vorhanden.");return;}
        ArrayList<String> choices=new ArrayList<>(names),labels=new ArrayList<>();
        for(String cellar:choices){
            long count=stock.stream().filter(b->Bottle.matchesValue(b.cellar,cellar)).count();
            labels.add(cellar+" · "+count+" Einträge");
        }
        new AlertDialog.Builder(this).setTitle("Keller löschen").setItems(labels.toArray(new String[0]),(d,w)->{
            String cellar=choices.get(w);int count=0,active=0;
            for(Bottle b:db.list())if(Bottle.matchesValue(b.cellar,cellar)){count++;if(!b.consumed)active++;}
            int total=count;
            new AlertDialog.Builder(this).setTitle(cellar+" endgültig löschen?")
                .setMessage("Löscht die Regal-Konfigurationen und "+total+" Flascheneinträge ("+active+" im Bestand, "+(total-active)+" im Archiv) samt Fotos und Notizen. Andere Keller bleiben erhalten. Bei Bedarf zuerst Datensicherung erstellen.")
                .setNegativeButton("Abbrechen",null).setPositiveButton("Keller löschen",(a,c)->{
                    try{db.deleteCellar(cellar,total);cancelThumbnails(true);inventorySessions.clear();
                        if(Bottle.matchesValue(cellar,selectedCellar)){selectedCellar=null;uiPrefs().edit().remove("selectedCellar").apply();}
                        if(Bottle.matchesValue(cellar,uiPrefs().getString("lastIntakeCellar",null)))uiPrefs().edit().remove("lastIntakeCellar").apply();
                        dashboardRack=null;query="";Arrays.fill(filters,null);maturityFilter=0;home();
                    }catch(Exception e){error(e.getMessage());}
                }).show();
        }).setNegativeButton("Schliessen",null).show();
    }
    private RackLayout findRack(String cellar,String rack){
        for(RackLayout r:db.racks())if(Bottle.matchesValue(r.cellar,cellar)&&Bottle.matchesValue(r.rack,rack))return r;return null;
    }
    private void rackOverviewCard(LinearLayout parent,String title,String subtitle,String occupancy,View thumbnail,int used,int capacity,Runnable open,Runnable edit){
        LinearLayout card=vertical();card.setPadding(dp(12),dp(12),dp(12),dp(12));card.setBackground(surface(WHITE,16,LINE));
        LinearLayout row=horizontal();row.setGravity(Gravity.CENTER_VERTICAL);
        if(thumbnail!=null){
            thumbnail.setBackground(rounded(BG,10));thumbnail.setContentDescription("Vorschau "+title);
            LinearLayout.LayoutParams preview=new LinearLayout.LayoutParams(dp(102),dp(82));preview.setMarginEnd(dp(12));row.addView(thumbnail,preview);
        }
        LinearLayout info=vertical();TextView name=label(title,18,INK,true);name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);info.addView(name);
        gap(info,4);info.addView(label(subtitle,12,MUTED,false));gap(info,5);info.addView(label(occupancy,14,WINE,true));
        row.addView(info,new LinearLayout.LayoutParams(0,-2,1));row.addView(label("›",24,WINE,false),new LinearLayout.LayoutParams(-2,-2));card.addView(row);
        row.setBackground(ripple(WHITE,10,WHITE));row.setFocusable(true);row.setContentDescription(title+", "+occupancy+", öffnen");row.setOnClickListener(v->open.run());
        if(capacity>0){gap(card,9);progressBar(card,used,capacity,WINE,6);}
        if(edit!=null){gap(card,8);Button configure=button("Regal bearbeiten",false,edit);configure.setTextSize(13);card.addView(configure,new LinearLayout.LayoutParams(-1,dp(48)));}
        parent.addView(card,new LinearLayout.LayoutParams(-1,-2));gap(parent,10);
    }
    private void rackMenu(){
        rememberInventory();racksPage=true;dashboard=true;statistics=false;history=false;dashboardRack=null;home();
    }
    private void renderRackOverview(){
        List<RackLayout> layouts=db.racks();List<PhysicalRack> physical=db.physicalRacks();
        List<StorageAreas.Area> areas=StorageAreas.unconfigured(bottles,layouts,selectedCellar);
        int entries=0;
        pair(list,button("+ Regal einrichten",true,this::newRackMenu),button("Grossfach befüllen",false,()->chooseGrossIntake(selectedCellar==null?cellarNames().first():selectedCellar,"","")));gap(list,12);
        boolean heading=false;
        for(PhysicalRack view:physical)if(view.includesCellar(selectedCellar)){
            if(!heading){sectionTitle(list,"Gemeinsame Grossregale",null,null);gap(list,6);heading=true;}
            PhysicalRack.Projection projection=view.project(bottles);int[] colors=new int[view.rows*view.cols];
            for(int i=0;i<colors.length;i++){
                List<PhysicalRack.Bin> cell=projection.cells.get(i);
                colors[i]=cell.isEmpty()?RACK_FREE:cell.size()>1?URGENT:physicalColor(view,cell.get(0).link.cellar);
            }
            rackOverviewCard(list,view.name,projection.bottleCount+" Flaschen im gesamten Gestell",projection.occupied+" / "+colors.length+" Fächer belegt",miniRack(view.rows,view.cols,colors),projection.occupied,colors.length,()->physicalView(view,null),()->physicalConfig(view));entries++;
        }
        heading=false;
        for(RackLayout rack:layouts)if(Bottle.matchesValue(rack.cellar,selectedCellar)){
            if(!heading){sectionTitle(list,"Einzelflaschenregale",null,null);gap(list,6);heading=true;}
            Bottle[] occupied=rack.occupied(bottles);int[] colors=new int[occupied.length];int used=0;
            for(int i=0;i<colors.length;i++){
                if(!rack.available(i)){colors[i]=Color.TRANSPARENT;continue;}
                if(occupied[i]!=null){colors[i]=rackWineColor(occupied[i]);used++;}else colors[i]=rack.reserved(i)?RACK_RESERVED:RACK_FREE;
            }
            rackOverviewCard(list,rack.rack,rack.cellar+" · "+rack.capacity+" Plätze",used+" belegt · "+(rack.capacity-used)+" frei",miniRack(rack.rows,rack.cols,colors),used,rack.capacity,()->rackView(rack),()->rackEditor(rack));entries++;
        }
        heading=false;
        for(StorageAreas.Area area:areas){
            if(!heading){sectionTitle(list,"Lagerbereiche",null,null);gap(list,6);heading=true;}
            String linked="";for(PhysicalRack rack:physical)if(rack.link(area.cellar,area.rack)!=null){linked=" · "+rack.name;break;}
            rackOverviewCard(list,area.rack.isEmpty()?"Ohne Lagerplatz":area.rack,area.cellar+linked,
                area.count+" Flaschen"+(area.rack.isEmpty()?"":" · "+area.bins.size()+" Fächer"),null,0,0,()->areaView(area.cellar,area.rack),null);entries++;
        }
        if(entries==0){LinearLayout card=dashboardCard(list);card.addView(label("Noch keine Regale in diesem Keller",17,INK,true));card.addView(label("Wähle einen anderen Keller oben oder richte ein Regal ein.",14,MUTED,false));}
    }
    private void newRackMenu(){
        new AlertDialog.Builder(this).setTitle("Regaltyp").setItems(new String[]{"Gemeinsames Grossregal (mehrere Keller)","Regalwand A–L / 01–24 (288 Plätze)","Einzelregal / Modul","Sechs identische Module A–F"},(d,i)->{if(i==0)physicalConfig(null);else rackConfig(null,i==3,i==1);}).setNegativeButton("Abbrechen",null).show();
    }
    private static final int[] PHYSICAL_COLORS={0xff613344,0xff376c60,0xff496387,0xff986626,0xff61548b,0xff465e4b};
    private int physicalColor(PhysicalRack view,String cellar){
        TreeSet<String> names=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for(PhysicalRack.Link l:view.links)names.add(l.cellar);
        int i=0;for(String name:names){if(Bottle.matchesValue(name,cellar))return PHYSICAL_COLORS[i%PHYSICAL_COLORS.length];i++;}
        return WINE;
    }
    private void physicalConfig(PhysicalRack existing){
        List<Bottle> stock=db.list();
        ScrollView scroll=new ScrollView(this);LinearLayout body=vertical();body.setPadding(dp(20),dp(12),dp(20),dp(16));scroll.addView(body);
        EditText name=proposal(body,"Name des Gestells",existing==null?"Grossregal":existing.name);
        EditText rows=proposal(body,"Reihen (von oben nach unten)",existing==null?"":String.valueOf(existing.rows));rows.setInputType(InputType.TYPE_CLASS_NUMBER);
        EditText cols=proposal(body,"Spalten (von links nach rechts)",existing==null?"":String.valueOf(existing.cols));cols.setInputType(InputType.TYPE_CLASS_NUMBER);
        Spinner mode=spinner(body,"Fachnummerierung",Arrays.asList("1, 2, 3 … zeilenweise","1, 2, 3 … spaltenweise","A01, A02 … Buchstaben pro Reihe"),existing==null?0:existing.mode);
        EditText first=proposal(body,"Erste Fachnummer (bei A01 ohne Bedeutung)",existing==null?"1":String.valueOf(existing.first));first.setInputType(InputType.TYPE_CLASS_NUMBER);
        gap(body,8);body.addView(label("Lagerbereiche verbinden",18,INK,true));
        body.addView(label("Wähle die bereits erfassten Grossregale aus beiden Kellern. Die Weine bleiben in ihren bisherigen Kellern und Fächern.",13,MUTED,false));gap(body,6);
        List<PhysicalRack.Link> links=new ArrayList<>();List<CheckBox> checks=new ArrayList<>();
        LinearLayout choices=vertical();body.addView(choices);
        for(StorageAreas.Area area:StorageAreas.unconfigured(stock,db.racks(),null)){
            boolean shared=false;for(StorageAreas.Bin bin:area.bins)if(bin.shared)shared=true;
            if(shared&&!area.rack.isEmpty())physicalLinkChoice(choices,links,checks,new PhysicalRack.Link(area.cellar,area.rack),existing!=null&&existing.link(area.cellar,area.rack)!=null);
        }
        if(existing!=null)for(PhysicalRack.Link l:existing.links)physicalLinkChoice(choices,links,checks,l,true);
        addButton(body,"＋ Weiteren Lagerbereich verbinden",false,()->{
            LinearLayout form=vertical();form.setPadding(dp(20),dp(8),dp(20),dp(12));
            Spinner cellar=spinner(form,"Keller",new ArrayList<>(cellarNames()),0);
            EditText rack=proposal(form,"Vorhandener oder neuer Grossregalname","");
            AlertDialog add=new AlertDialog.Builder(this).setTitle("Lagerbereich").setView(form).setNegativeButton("Abbrechen",null).setPositiveButton("Verbinden",null).create();
            add.setOnShowListener(d->add.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                try{
                    String c=cellar.getSelectedItem().toString(),r=val(rack);
                    if(findRack(c,r)!=null)throw new IllegalArgumentException("Dieses Regal ist ein Einzelplatzregal.");
                    physicalLinkChoice(choices,links,checks,new PhysicalRack.Link(c,r),true);add.dismiss();
                }catch(Exception e){rack.setError(e.getMessage());}
            }));add.show();
        });
        final AlertDialog[] editorRef=new AlertDialog[1];
        if(existing!=null){gap(body,6);addButton(body,"Gemeinsame Ansicht entfernen",false,()->new AlertDialog.Builder(this).setTitle("Ansicht entfernen?")
            .setMessage("Nur das gemeinsame Raster wird entfernt. Alle Keller, Regale, Fachnummern und Weine bleiben erhalten.")
            .setNegativeButton("Abbrechen",null).setPositiveButton("Entfernen",(d,w)->{
                db.deletePhysicalRack(existing.name);if(editorRef[0]!=null)editorRef[0].dismiss();rackMenu();Toast.makeText(this,"Ansicht entfernt",Toast.LENGTH_SHORT).show();
            }).show());}
        AlertDialog editor=new AlertDialog.Builder(this).setTitle(existing==null?"Gemeinsames Grossregal":"Grossregal konfigurieren").setView(scroll)
            .setNegativeButton("Zurück",(d,w)->{if(existing==null)rackMenu();else if(db.physicalRacks().stream().anyMatch(r->Bottle.matchesValue(r.name,existing.name)))physicalView(existing,null);else rackMenu();})
            .setPositiveButton("Vorschau",null).create();editorRef[0]=editor;
        editor.setOnShowListener(d->editor.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{
                List<PhysicalRack.Link> selected=new ArrayList<>();for(int i=0;i<links.size();i++)if(checks.get(i).isChecked())selected.add(links.get(i));
                PhysicalRack view=new PhysicalRack(val(name),Integer.parseInt(val(rows)),Integer.parseInt(val(cols)),mode.getSelectedItemPosition(),mode.getSelectedItemPosition()==PhysicalRack.LETTER_ROW?1:Integer.parseInt(val(first)),selected);
                PhysicalRack.Projection projection=view.project(db.list());
                String message=projection.occupied+" von "+(view.rows*view.cols)+" Fächern erkannt · "+projection.bottleCount+" Flaschen.";
                if(projection.outsideCount>0)message+="\n\n"+projection.outsideCount+" Flaschen passen nicht zur Nummerierung. Sie bleiben erhalten und können unter «Nicht im Raster» angezeigt werden.";
                if(projection.collisions>0)message+="\n\n"+projection.collisions+" Fachnummern sind mehrfach zugeordnet. Diese werden ausdrücklich markiert.";
                new AlertDialog.Builder(this).setTitle("Zuordnung prüfen").setMessage(message).setNegativeButton("Anpassen",null)
                    .setPositiveButton("Speichern",(confirm,w)->{
                        try{db.savePhysicalRack(view,existing==null?null:existing.name);editor.dismiss();if(racksPage)home();physicalView(view,null);}
                        catch(Exception e){error(e.getMessage());}
                    }).show();
            }catch(NumberFormatException e){error("Bitte Reihen, Spalten und erste Fachnummer als ganze Zahlen eingeben.");}
            catch(Exception e){error(e.getMessage());}
        }));editor.show();
    }
    private void physicalLinkChoice(LinearLayout choices,List<PhysicalRack.Link> links,List<CheckBox> checks,PhysicalRack.Link link,boolean checked){
        for(int i=0;i<links.size();i++)if(links.get(i).matches(link.cellar,link.rack)){if(checked)checks.get(i).setChecked(true);return;}
        CheckBox check=new CheckBox(this);check.setText(link.label());check.setTextColor(INK);check.setChecked(checked);choices.addView(check);
        links.add(link);checks.add(check);
    }
    private void physicalView(PhysicalRack view,RackZoomViewport.Position position){
        List<Bottle> stock=db.list();PhysicalRack.Projection projection=view.project(stock);
        final String colorKey="physicalColor:"+Bottle.normalize(view.name);
        final int colorMode=uiPrefs().getInt(colorKey,0),currentYear=Calendar.getInstance().get(Calendar.YEAR);
        LinearLayout panel=vertical();panel.setBackgroundColor(BG);panel.setPadding(dp(14),dp(10),dp(14),dp(12));
        AlertDialog dialog=new AlertDialog.Builder(this).setView(panel).create();
        LinearLayout top=horizontal();top.setGravity(android.view.Gravity.CENTER_VERTICAL);
        top.addView(button("‹ Regale",false,()->{dialog.dismiss();rackMenu();}),new LinearLayout.LayoutParams(-2,dp(44)));
        top.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
        top.addView(button("Konfigurieren",false,()->{dialog.dismiss();physicalConfig(view);}),new LinearLayout.LayoutParams(-2,dp(44)));
        top.addView(button("×",false,dialog::dismiss),new LinearLayout.LayoutParams(dp(44),dp(44)));panel.addView(top);gap(panel,9);
        panel.addView(label(view.name,25,INK,true));gap(panel,4);
        panel.addView(label(projection.bottleCount+" Flaschen · "+projection.occupied+" / "+(view.rows*view.cols)+" Fächer belegt",14,MUTED,false));gap(panel,8);
        progressBar(panel,projection.occupied,view.rows*view.cols,WINE,5);gap(panel,6);
        TreeSet<String> names=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);for(PhysicalRack.Link link:view.links)names.add(link.cellar);
        LinearLayout legend=vertical();
        if(colorMode==0){int shown=0;for(String cellar:names){
            if(shown++>=4)break;
            int count=0;for(Bottle b:stock)if(!b.consumed&&view.link(b.cellar,b.rack)!=null&&Bottle.matchesValue(cellar,b.cellar))count++;
            legendLine(legend,cellar,count+" Fl.",physicalColor(view,cellar),null);
        }
        if(names.size()>4)legend.addView(label("Weitere "+(names.size()-4)+" Keller im Raster bezeichnet",12,MUTED,false));
        }else{
            if(colorMode==1)rackLegend(legend,false,false);else rackMaturityLegend(legend,false);
            legend.addView(label("Gemischt: mehrere "+(colorMode==1?"Weintypen":"Trinkreifestufen")+" im selben Fach.",12,MUTED,false));
        }
        panel.addView(legend);
        if(projection.outsideCount>0||projection.collisions>0){
            TextView warning=label((projection.outsideCount>0?projection.outsideCount+" Fl. nicht im Raster  ·  ":"")+(projection.collisions>0?projection.collisions+" doppelte Fachnummern":"Details anzeigen"),13,URGENT,true);
            warning.setPadding(dp(4),dp(7),dp(4),dp(7));panel.addView(warning);
            warning.setOnClickListener(v->{if(projection.outsideCount>0)physicalOutside(view,projection,dialog);else error("Mehrfach zugeordnete Fächer sind rot markiert. Tippe auf das Fach, um die einzelnen Lagerorte einzusehen.");});
        }
        gap(panel,6);
        LinearLayout grid=vertical();grid.setPadding(dp(5),dp(5),dp(5),dp(5));grid.setBackground(rounded(RACK_INK,10));
        RackZoomViewport viewport=new RackZoomViewport(this,grid);viewport.setBackground(surface(WHITE,12,LINE));
        panel.addView(viewport,new LinearLayout.LayoutParams(-1,0,1));
        Runnable refresh=()->{RackZoomViewport.Position old=viewport.position();dialog.dismiss();physicalView(view,old);};
        for(int row=0;row<view.rows;row++){
            LinearLayout line=horizontal();grid.addView(line);
            for(int col=0;col<view.cols;col++){
                final int pos=row*view.cols+col;List<PhysicalRack.Bin> bins=projection.cells.get(pos);
                boolean empty=bins.isEmpty(),conflict=bins.size()>1;
                int hue=empty?RACK_FREE:conflict?URGENT:physicalColor(view,bins.get(0).link.cellar);
                boolean mixed=false;
                if(!empty&&!conflict&&colorMode!=0){
                    List<Bottle> contents=bins.get(0).bottles;
                    if(!contents.isEmpty()){
                        Bottle first=contents.get(0);
                        hue=colorMode==1?rackWineColor(first):maturityRackColor(first,currentYear);
                        for(Bottle b:contents)if((colorMode==1?rackWineColor(b):maturityRackColor(b,currentYear))!=hue){mixed=true;break;}
                        if(mixed)hue=RACK_UNKNOWN;
                    }
                }
                int fg=rackTextColor(hue);
                LinearLayout cell=vertical();cell.setPadding(dp(7),dp(7),dp(7),dp(7));cell.setGravity(android.view.Gravity.CENTER);
                cell.setBackground(ripple(hue,7,RACK_INK));
                cell.addView(label(view.label(pos),12,fg,true));gap(cell,3);
                int count=0;for(PhysicalRack.Bin bin:bins)count+=bin.bottles.size();
                TextView quantity=label(empty?"+":Integer.toString(count),empty?28:24,fg,true);quantity.setGravity(android.view.Gravity.CENTER);cell.addView(quantity);
                TextView detail=label(empty?"Frei":conflict?"Zuordnung prüfen":mixed?"Gemischt":colorMode==0||bins.get(0).bottles.isEmpty()?bins.get(0).link.cellar:colorMode==1?rackType(bins.get(0).bottles.get(0)):bins.get(0).bottles.get(0).priorityLabel(currentYear),11,fg,false);
                detail.setGravity(android.view.Gravity.CENTER);detail.setMaxLines(2);detail.setEllipsize(android.text.TextUtils.TruncateAt.END);cell.addView(detail);
                LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(dp(112),dp(96));size.setMargins(dp(3),dp(3),dp(3),dp(3));line.addView(cell,size);
                cell.setFocusable(true);cell.setContentDescription(view.label(pos)+", "+(empty?"frei":count+" Flaschen")+(conflict?", mehrere Zuordnungen":""));
                cell.setOnClickListener(v->{
                    if(empty)physicalEmpty(view,pos,dialog,refresh);
                    else if(conflict){String[] labels=new String[bins.size()];for(int j=0;j<bins.size();j++){PhysicalRack.Bin bin=bins.get(j);labels[j]=bin.link.label()+" / "+bin.slot+" · "+bin.bottles.size()+" Fl.";}
                        new AlertDialog.Builder(this).setTitle("Mehrere Zuordnungen · "+view.label(pos)).setItems(labels,(d,j)->physicalBin(view,bins.get(j),dialog,refresh)).setNegativeButton("Zurück",null).show();
                    }else physicalBin(view,bins.get(0),dialog,refresh);
                });
            }
        }
        gap(panel,7);LinearLayout bottom=horizontal();bottom.setGravity(android.view.Gravity.CENTER_VERTICAL);
        Button color=button(new String[]{"Keller ▾","Weintyp ▾","Trinkreife ▾"}[Math.max(0,Math.min(2,colorMode))],false,()->new AlertDialog.Builder(this).setTitle("Regalfarben")
            .setItems(new String[]{"Nach Keller färben","Nach Weintyp färben","Nach Trinkreife färben"},(d,i)->{
                if(i!=colorMode){uiPrefs().edit().putInt(colorKey,i).apply();refresh.run();}
            }).setNegativeButton("Schliessen",null).show());
        color.setTextSize(12);color.setPadding(dp(4),0,dp(4),0);
        bottom.addView(color,new LinearLayout.LayoutParams(0,dp(44),1));
        bottom.addView(button("−",false,()->viewport.step(1f/1.35f)),new LinearLayout.LayoutParams(dp(40),dp(44)));
        bottom.addView(button("Einpassen",false,viewport::fit),new LinearLayout.LayoutParams(dp(102),dp(44)));
        bottom.addView(button("+",false,()->viewport.step(1.35f)),new LinearLayout.LayoutParams(dp(40),dp(44)));panel.addView(bottom);
        dialog.show();dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(BG));dialog.getWindow().setLayout(-1,-1);
        if(position!=null)viewport.restore(position);else viewport.post(viewport::fit);
    }
    private void physicalOutside(PhysicalRack view,PhysicalRack.Projection projection,AlertDialog parent){
        String[] labels=new String[projection.outside.size()];for(int i=0;i<labels.length;i++){PhysicalRack.Bin b=projection.outside.get(i);labels[i]=b.link.label()+" / "+b.slot+" · "+b.bottles.size()+" Fl.";}
        new AlertDialog.Builder(this).setTitle("Nicht im Raster").setItems(labels,(d,i)->{
            PhysicalRack.Bin b=projection.outside.get(i);parent.dismiss();showLocationStock(b.link.cellar,b.link.rack,b.slot);
        }).setNegativeButton("Zurück",null).show();
    }
    private void physicalEmpty(PhysicalRack view,int pos,AlertDialog parent,Runnable refresh){
        String[] labels=new String[view.links.size()];for(int i=0;i<labels.length;i++)labels[i]=view.links.get(i).label();
        new AlertDialog.Builder(this).setTitle(view.label(pos)+" · Keller wählen").setItems(labels,(d,i)->{
            PhysicalRack.Link link=view.links.get(i);String slot=view.suggestedSlot(link,pos,db.list());
            physicalBin(view,new PhysicalRack.Bin(link,slot,true),parent,refresh);
        }).setNegativeButton("Zurück",null).show();
    }
    private void physicalBin(PhysicalRack view,PhysicalRack.Bin bin,AlertDialog parent,Runnable refresh){
        ScrollView scroll=new ScrollView(this);LinearLayout body=vertical();body.setPadding(dp(20),dp(8),dp(20),dp(14));scroll.addView(body);
        body.addView(label(bin.link.label(),14,physicalColor(view,bin.link.cellar),true));gap(body,6);
        body.addView(label(bin.bottles.size()+" Flaschen",22,INK,true));gap(body,10);
        final AlertDialog[] binDialog=new AlertDialog[1];
        LinkedHashMap<List<Object>,List<Bottle>> groups=new LinkedHashMap<>();
        for(Bottle b:bin.bottles)groups.computeIfAbsent(StorageAreas.selectionGroupKey(b),k->new ArrayList<>()).add(b);
        for(List<Bottle> group:groups.values()){
            Bottle b=group.get(0);LinearLayout line=vertical();line.setPadding(dp(12),dp(10),dp(12),dp(10));line.setBackground(surface(WHITE,9,LINE));
            line.addView(label(group.size()+" × "+b.name+(b.vintage==null?"":" "+b.vintage),15,INK,true));
            if(!b.producer.isEmpty())line.addView(label(b.producer,12,MUTED,false));body.addView(line);gap(body,5);
            line.setFocusable(true);line.setOnClickListener(v->{
                // A fach group retains exact per-bottle metadata. The parent rack stays open.
                galleryDetails(group,()->{if(binDialog[0]!=null)binDialog[0].dismiss();refresh.run();},x->{if(binDialog[0]!=null)binDialog[0].dismiss();parent.dismiss();returnPhysicalRackName=view.name;form(x);},x->{},true);
            });
        }
        if(groups.isEmpty())body.addView(label("Dieses Fach ist frei.",14,MUTED,false));
        gap(body,8);
        AlertDialog details=new AlertDialog.Builder(this).setTitle(bin.slot).setView(scroll).setNegativeButton("Zurück",null).create();binDialog[0]=details;
        if(!bin.bottles.isEmpty())addButton(body,"Bestand anzeigen",true,()->{details.dismiss();parent.dismiss();showLocationStock(bin.link.cellar,bin.link.rack,bin.slot);});
        addButton(body,"Bereits erfasste Flaschen hinzufügen",bin.bottles.isEmpty(),()->{
            details.dismiss();selectExistingForTarget(bin.link.cellar,bin.link.rack,bin.slot,true,refresh);
        });
        addButton(body,"Neue Flaschen erfassen",false,()->{
            details.dismiss();parent.dismiss();Bottle b=new Bottle();b.cellar=bin.link.cellar;b.rack=bin.link.rack;b.slot=bin.slot;b.sharedSlot=true;returnPhysicalRackName=view.name;form(b);
        });
        if(!bin.bottles.isEmpty())addButton(body,"Alle Flaschen verschieben",false,()->{
            details.dismiss();parent.dismiss();moveBinDialog(bin.link.cellar,bin.link.rack,bin.slot);
        });
        details.show();
    }
    private void showLocationStock(String cellar,String rack,String slot){
        racksPage=false;selectedCellar=cellar;dashboard=false;history=false;statistics=false;dashboardRack=null;query="";
        Arrays.fill(filters,null);filters[4]=rack;filters[6]=slot;maturityFilter=0;sortOrder=5;inventoryScroll=0;home();
    }
    private void areaView(String cellar,String rack){
        StorageAreas.Area area=null;
        for(StorageAreas.Area a:StorageAreas.unconfigured(db.list(),db.racks(),cellar))if(Bottle.matchesValue(a.rack,rack)){area=a;break;}
        if(area==null||rack.isEmpty()){showLocationStock(cellar,rack,null);return;}
        ArrayList<String> labels=new ArrayList<>();ArrayList<Runnable> actions=new ArrayList<>();
        labels.add("Alle "+area.count+" Flaschen anzeigen");actions.add(()->showLocationStock(cellar,rack,null));
        for(StorageAreas.Bin bin:area.bins){
            labels.add(bin.slot+" · "+bin.count+" Fl."+(bin.shared?" · Grossfach":""));
            actions.add(()->binMenu(cellar,rack,bin));
        }
        labels.add("+ Neues Fach / Platz befüllen");actions.add(()->chooseGrossIntake(cellar,rack,""));
        new AlertDialog.Builder(this).setTitle(rack+" · "+cellar).setItems(labels.toArray(new String[0]),(d,w)->actions.get(w).run())
            .setNegativeButton("Zurück", (d,w)->rackMenu()).show();
    }
    private void binMenu(String cellar,String rack,StorageAreas.Bin bin){
        String[] items=bin.shared?new String[]{"Bestand anzeigen","Bereits erfasste Flaschen hinzufügen","Alle "+bin.count+" Flaschen verschieben","Neue Flaschen erfassen"}:new String[]{"Bestand anzeigen"};
        new AlertDialog.Builder(this).setTitle(rack+" / "+bin.slot).setItems(items,(d,w)->{
            if(w==0)showLocationStock(cellar,rack,bin.slot);
            else if(w==1)selectExistingForTarget(cellar,rack,bin.slot,true,()->showLocationStock(cellar,rack,bin.slot));
            else if(w==2)moveBinDialog(cellar,rack,bin.slot);
            else{Bottle b=new Bottle();b.cellar=cellar;b.rack=rack;b.slot=bin.slot;b.sharedSlot=true;returnRackCellar=cellar;returnRackName=rack;form(b);}
        }).setNegativeButton("Zurück",(d,w)->areaView(cellar,rack)).show();
    }
    private void chooseGrossIntake(String cellar,String rack,String slot){
        new AlertDialog.Builder(this).setTitle("Grossfach befüllen")
            .setItems(new String[]{"Bereits erfasste Flaschen hinzufügen","Neue Flaschen erfassen"},(d,i)->{
                if(i==0){if(!rack.isEmpty()&&!slot.isEmpty())selectExistingForTarget(cellar,rack,slot,true,()->showLocationStock(cellar,rack,slot));
                    else chooseGrossTarget(cellar,rack,slot);}
                else{Bottle b=new Bottle();b.cellar=cellar;b.rack=rack;b.slot=slot;b.sharedSlot=true;
                    if(!rack.isEmpty()){returnRackCellar=cellar;returnRackName=rack;}form(b);}
            }).setNegativeButton("Abbrechen",null).show();
    }
    private void chooseGrossTarget(String cellar,String rack,String slot){
        LinearLayout body=vertical();body.setPadding(dp(20),dp(12),dp(20),dp(14));
        EditText c=cellarField(body,"Zielkeller",cellar,false);
        AutoCompleteTextView r=proposalSuggest(body,"Zielregal",rack,Collections.emptyList()),z=proposalSuggest(body,"Zielfach",slot,Collections.emptyList());
        bindLocationSuggestions(c,r,z,db.list(),db.racks());
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Grossfach festlegen").setView(body)
            .setNegativeButton("Abbrechen",null).setPositiveButton("Weine auswählen",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{
                StorageAreas.Destination t=StorageAreas.destination(-1,val(c),val(r),val(z),true,db.racks(),db.list());
                dialog.dismiss();selectExistingForTarget(t.cellar,t.rack,t.slot,true,()->showLocationStock(t.cellar,t.rack,t.slot));
            }catch(Exception e){error(e.getMessage());}
        }));dialog.show();
    }
    /** Search existing stock, choose quantities per wine/location, then atomically move the selected IDs. */
    private void selectExistingForTarget(String cellar,String rack,String slot,boolean shared,Runnable after){
        final StorageAreas.Destination target;
        List<Bottle> stock=db.list();
        try{target=StorageAreas.destination(-1,cellar,rack,slot,shared,db.racks(),stock);}
        catch(Exception e){error(e.getMessage());return;}
        LinkedHashMap<List<Object>,List<Bottle>> grouped=new LinkedHashMap<>();
        for(Bottle b:stock)if(!b.consumed&&!StorageAreas.sameLocation(b,target.cellar,target.rack,target.slot))
            grouped.computeIfAbsent(StorageAreas.selectionGroupKey(b),k->new ArrayList<>()).add(b);
        ArrayList<List<Bottle>> groups=new ArrayList<>(grouped.values());
        groups.sort(Comparator.comparing((List<Bottle> g)->!g.get(0).rack.isEmpty()).thenComparing(g->Bottle.normalize(g.get(0).name)).thenComparing(g->Bottle.normalize(g.get(0).producer)));
        if(groups.isEmpty()){error("Keine weiteren erfassten Flaschen im Bestand.");return;}
        int[] amount=new int[groups.size()];
        LinearLayout body=vertical();body.setPadding(dp(16),dp(8),dp(16),dp(8));
        body.addView(label("Ziel: "+target.cellar+" · "+target.rack+" / "+target.slot,14,WINE,true));gap(body,8);
        EditText queryBox=new EditText(this);queryBox.setSingleLine(true);queryBox.setHint("Wein, Jahrgang oder Lagerort suchen");
        queryBox.setTextSize(15);queryBox.setPadding(dp(10),dp(8),dp(10),dp(8));queryBox.setBackground(surface(WHITE,12,LINE));body.addView(queryBox,new LinearLayout.LayoutParams(-1,dp(48)));gap(body,8);
        TextView selection=label("0 ausgewählt",13,MUTED,true);body.addView(selection);gap(body,4);
        ListView choices=new ListView(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_list_item_1,new ArrayList<String>());
        choices.setAdapter(adapter);body.addView(choices,new LinearLayout.LayoutParams(-1,dp(300)));
        ArrayList<Integer> filtered=new ArrayList<>();
        Runnable refresh=()->{
            filtered.clear();adapter.clear();String q=val(queryBox);int total=0;
            for(int i=0;i<groups.size();i++){
                List<Bottle> g=groups.get(i);total+=amount[i];
                if(g.get(0).matchesSearch(q)){
                    filtered.add(i);adapter.add((amount[i]>0?"✓ "+amount[i]+" gewählt · ":"")+bulkLabel(g)+(g.get(0).rack.isEmpty()?" · Ohne Lagerplatz":""));
                }
            }
            selection.setText(total+" "+(total==1?"Flasche":"Flaschen")+" ausgewählt");adapter.notifyDataSetChanged();
        };
        queryBox.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence c,int a,int b,int z){}public void onTextChanged(CharSequence c,int a,int b,int z){refresh.run();}public void afterTextChanged(Editable e){}});
        choices.setOnItemClickListener((parent,view,pos,id)->{
            int i=filtered.get(pos),available=groups.get(i).size();
            if(!shared){boolean was=amount[i]==1;Arrays.fill(amount,0);if(!was)amount[i]=1;refresh.run();return;}
            if(available==1){amount[i]=amount[i]==0?1:0;refresh.run();return;}
            LinearLayout quantityBody=vertical();quantityBody.setPadding(dp(20),dp(8),dp(20),dp(12));
            quantityBody.addView(label(groups.get(i).get(0).name+" · "+available+" verfügbar",15,INK,true));
            EditText quantity=proposal(quantityBody,"Anzahl auswählen",Integer.toString(amount[i]==0?available:amount[i]));quantity.setInputType(InputType.TYPE_CLASS_NUMBER);quantity.selectAll();
            AlertDialog number=new AlertDialog.Builder(this).setTitle("Flaschen auswählen").setView(quantityBody).setNegativeButton("Abbrechen",null)
                .setNeutralButton("Abwählen",(d,w)->{amount[i]=0;refresh.run();}).setPositiveButton("Übernehmen",null).create();
            number.setOnShowListener(d->number.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                try{amount[i]=StorageAreas.withdrawalQuantity(val(quantity),available);number.dismiss();refresh.run();}catch(Exception e){quantity.setError(e.getMessage());}
            }));number.show();
        });
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(shared?"Weine aus Bestand hinzufügen":"Flasche aus Bestand wählen").setView(body)
            .setNegativeButton("Abbrechen",null).setPositiveButton("Weiter",null).create();
        dialog.setOnShowListener(d->{
            dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
            body.setFocusableInTouchMode(true);body.requestFocus();
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                try{
                    List<Bottle> selected=new ArrayList<>();
                    for(int i=0;i<groups.size();i++)if(amount[i]>0)selected.addAll(groups.get(i).subList(0,amount[i]));
                    StorageAreas.SelectedMove plan=StorageAreas.planSelectedMove(selected,target.cellar,target.rack,target.slot,shared,db.racks(),db.list());
                    String message="Ziel: "+target.cellar+" · "+target.rack+" / "+target.slot+"\n\nDie ausgewählten Flaschen wechseln ihren bisherigen Lagerort. Es werden keine neuen Flaschen angelegt.";
                    if(!plan.targetIds.isEmpty())message+="\n\nIm Zielfach liegen danach "+(plan.targetIds.size()+selected.size())+" Flaschen.";
                    new AlertDialog.Builder(this).setTitle(selected.size()+(selected.size()==1?" Flasche einräumen?":" Flaschen einräumen?")).setMessage(message)
                        .setNegativeButton("Zurück",null).setPositiveButton("Einräumen",(confirm,w)->{
                            try{int moved=db.moveSelected(plan);dialog.dismiss();after.run();Toast.makeText(this,moved+(moved==1?" Flasche eingeräumt":" Flaschen eingeräumt"),Toast.LENGTH_SHORT).show();}
                            catch(Exception e){error(e.getMessage());}
                        }).show();
                }catch(Exception e){error(e.getMessage());}
            });
        });refresh.run();dialog.show();
    }
    private void moveBinDialog(String sourceCellar,String sourceRack,String sourceSlot){
        List<Bottle> stock=db.list();final List<Long> initial;
        try{initial=StorageAreas.binBottleIds(sourceCellar,sourceRack,sourceSlot,stock);}
        catch(Exception e){error(e.getMessage());return;}
        if(initial.isEmpty()){error("Dieses Grossfach ist leer.");return;}
        ScrollView scroll=new ScrollView(this);LinearLayout body=vertical();body.setPadding(dp(20),dp(10),dp(20),dp(16));scroll.addView(body);
        LinearLayout summary=vertical();summary.setPadding(dp(14),dp(12),dp(14),dp(12));summary.setBackground(surface(SOFT,14,LINE));
        summary.addView(label(initial.size()+" Flaschen",23,WINE,true));gap(summary,4);
        summary.addView(label(sourceCellar+" · "+sourceRack+" / "+sourceSlot,14,INK,false));gap(summary,6);
        summary.addView(label("Der komplette Fachinhalt wird verschoben.",13,MUTED,false));body.addView(summary);gap(body,12);
        ArrayList<String> otherCellars=new ArrayList<>();
        for(String name:cellarNames())if(!Bottle.matchesValue(name,sourceCellar))otherCellars.add(name);
        EditText cellar=cellarField(body,"Zielkeller",otherCellars.size()==1?otherCellars.get(0):"",false);
        AutoCompleteTextView rack=proposalSuggest(body,"Zielregal / Lagerbereich",sourceRack,Collections.emptyList());
        AutoCompleteTextView slot=proposalSuggest(body,"Zielfach",sourceSlot,Collections.emptyList());
        bindLocationSuggestions(cellar,rack,slot,stock,db.racks());
        addButton(body,"Grossfach wählen",false,()->{
            ArrayList<String> labels=new ArrayList<>();ArrayList<Runnable> choose=new ArrayList<>();
            for(StorageAreas.Area area:StorageAreas.unconfigured(db.list(),db.racks(),null))for(StorageAreas.Bin bin:area.bins)if(bin.shared&&!Bottle.matchesValue(area.cellar,sourceCellar)){
                labels.add(area.cellar+" · "+area.rack+" / "+bin.slot+" · "+bin.count+" Fl.");
                choose.add(()->{cellar.setText(area.cellar);rack.setText(area.rack);slot.setText(bin.slot);});
            }
            if(labels.isEmpty()){error("Kein vorhandenes Grossfach in einem anderen Keller. Zielregal und Zielfach können direkt eingegeben werden.");return;}
            new AlertDialog.Builder(this).setTitle("Vorhandenes Grossfach wählen").setItems(labels.toArray(new String[0]),(d,i)->choose.get(i).run())
                .setNegativeButton("Abbrechen",null).show();
        });
        gap(body,12);body.addView(label("Regal und Fach sind vorausgefüllt. Du kannst sie ändern. Ist das Zielfach belegt, wird der Inhalt zusammengeführt.",13,MUTED,false));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Grossfach verschieben").setView(scroll)
            .setNegativeButton("Abbrechen",(d,i)->areaView(sourceCellar,sourceRack)).setPositiveButton("Weiter",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{
                StorageAreas.BinMove plan=StorageAreas.planBinMove(sourceCellar,sourceRack,sourceSlot,val(cellar),val(rack),val(slot),db.racks(),db.list());
                if(!plan.sourceIds.equals(initial))throw new IllegalArgumentException("Der Fachinhalt hat sich geändert. Bitte Vorgang erneut starten.");
                String message="Von: "+plan.sourceCellar+" · "+plan.sourceRack+" / "+plan.sourceSlot+"\nNach: "+plan.target.cellar+" · "+plan.target.rack+" / "+plan.target.slot;
                if(!plan.targetIds.isEmpty())message+="\n\nDas Zielfach enthält bereits "+plan.targetIds.size()+" Flaschen. Zusammen werden es "+(plan.targetIds.size()+initial.size())+" Flaschen sein.";
                message+="\n\nWeindaten, Fotos, Notizen und Jahrgänge bleiben erhalten.";
                new AlertDialog.Builder(this).setTitle(initial.size()+" Flaschen verschieben?").setMessage(message)
                    .setNegativeButton("Zurück",null).setPositiveButton("Verschieben",(confirm,which)->{
                        try{
                            int moved=db.moveBin(plan);dialog.dismiss();
                            showLocationStock(plan.target.cellar,plan.target.rack,plan.target.slot);
                            Toast.makeText(this,moved+" Flaschen verschoben",Toast.LENGTH_SHORT).show();
                        }catch(SQLiteConstraintException e){error("Zielfach nicht verfügbar. Keine Flasche verschoben.");}
                        catch(Exception e){error(e.getMessage());}
                    }).show();
            }catch(Exception e){error(e.getMessage());}
        }));dialog.show();
    }
    private void rackEditor(RackLayout original){new RackEditor(original).show();}
    /** Local draft of a physical layout. Only Save updates the rack row; stock is never edited here. */
    private final class RackEditor {
        final RackLayout original;
        RackLayout draft;
        final ArrayDeque<RackLayout> undo=new ArrayDeque<>();
        AlertDialog dialog;
        LinearLayout panel;
        RackEditor(RackLayout original){this.original=original;this.draft=original;}
        void show(){
            panel=vertical();panel.setBackgroundColor(BG);panel.setPadding(dp(14),dp(10),dp(14),dp(12));
            dialog=new AlertDialog.Builder(MainActivity.this).setView(panel).setCancelable(false).create();
            render();dialog.show();dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(BG));dialog.getWindow().setLayout(-1,-1);
        }
        void update(RackLayout updated){
            updated.requirePreserves(original);undo.push(draft);draft=updated;render();
        }
        void cancel(){
            Runnable close=()->{dialog.dismiss();rackView(original);};
            if(undo.isEmpty()){close.run();return;}
            new AlertDialog.Builder(MainActivity.this).setTitle("Änderungen verwerfen?")
                .setMessage("Das bisherige Regal und alle Flaschen bleiben unverändert.")
                .setNegativeButton("Weiter bearbeiten",null).setPositiveButton("Verwerfen",(d,w)->close.run()).show();
        }
        void confirm(){
            if(undo.isEmpty()){dialog.dismiss();rackView(original);return;}
            new AlertDialog.Builder(MainActivity.this).setTitle("Regaländerung speichern?")
                .setMessage(original.capacity+" bisherige + "+(draft.capacity-original.capacity)+" neue Plätze = "+draft.capacity+" Plätze. Bestehende Platznamen, Fotos und Flaschen bleiben unverändert. Verschobene Rasterbereiche müssen der physischen Anordnung entsprechen.")
                .setNegativeButton("Prüfen",null).setPositiveButton("Speichern",(d,w)->{
                    try{db.saveEditedRack(original,draft);dialog.dismiss();home();rackView(draft);}
                    catch(Exception e){error(e.getMessage());}
                }).show();
        }
        void render(){
            panel.removeAllViews();
            pair(panel,button("Abbrechen",false,this::cancel),button("Speichern",true,this::confirm));
            gap(panel,7);panel.addView(label(original.rack+" bearbeiten",22,INK,true));
            panel.addView(label(original.cellar+" · "+draft.capacity+" Plätze (+ "+(draft.capacity-original.capacity)+")",13,MUTED,false));
            gap(panel,7);
            pair(panel,button("＋ Bereich",true,this::chooseAdd),button("Bereich verschieben",false,this::moveDialog));
            gap(panel,5);
            Button undoButton=button("Rückgängig",false,()->{if(!undo.isEmpty()){draft=undo.pop();render();}});
            undoButton.setEnabled(!undo.isEmpty());
            TextView legend=label("Bestehende Adressen bleiben gleich",12,MUTED,false);legend.setMaxLines(2);
            LinearLayout legendRow=horizontal();legendRow.setGravity(Gravity.CENTER_VERTICAL);
            legendRow.addView(legend,new LinearLayout.LayoutParams(0,-2,1));legendRow.addView(undoButton,new LinearLayout.LayoutParams(dp(124),dp(42)));panel.addView(legendRow);
            rackLegend(panel,draft.hasReserved(),true);gap(panel,4);
            LinearLayout grid=vertical();grid.setPadding(dp(5),dp(5),dp(5),dp(5));grid.setBackground(rounded(RACK_INK,10));
            RackLayout layout=draft;Bottle[] occupied=layout.occupied(db.list());
            LinearLayout header=horizontal();grid.addView(header);
            header.addView(label("",10,WHITE,true),new LinearLayout.LayoutParams(dp(34),dp(24)));
            for(int c=0;c<layout.cols;c++){TextView h=label(visibleRackAxis(layout,false,c),12,WHITE,true);h.setGravity(Gravity.CENTER);header.addView(h,new LinearLayout.LayoutParams(dp(76),dp(24)));}
            for(int r=0;r<layout.rows;r++){
                LinearLayout row=horizontal();grid.addView(row);TextView h=label(visibleRackAxis(layout,true,r),12,WHITE,true);h.setGravity(Gravity.CENTER);row.addView(h,new LinearLayout.LayoutParams(dp(34),dp(46)));
                for(int c=0;c<layout.cols;c++){
                    int index=r*layout.cols+c;LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(76),dp(46));
                    if(!layout.available(index)){row.addView(new View(MainActivity.this),lp);continue;}
                    boolean fresh=original.index(layout.slot(index))<0;
                    int fill=occupied[index]!=null?rackWineColor(occupied[index]):layout.reserved(index)?RACK_RESERVED:fresh?RACK_NEW:RACK_FREE;
                    TextView cell=label(layout.displaySlot(index)+(occupied[index]!=null?"  ●":""),11,rackTextColor(fill),true);
                    cell.setGravity(Gravity.CENTER);cell.setMaxLines(2);cell.setBackground(ripple(fill,4,RACK_INK));row.addView(cell,lp);
                    if(fresh)cell.setOnClickListener(v->editPlace(index));
                    else cell.setOnClickListener(v->Toast.makeText(MainActivity.this,layout.slot(index)+" bleibt unverändert",Toast.LENGTH_SHORT).show());
                    cell.setContentDescription(layout.displaySlot(index)+(fresh?" neu, bearbeiten":", bestehend")+(occupied[index]!=null?", "+rackType(occupied[index]):", frei"));
                }
            }
            RackZoomViewport preview=new RackZoomViewport(MainActivity.this,grid);
            panel.addView(preview,new LinearLayout.LayoutParams(-1,0,1));gap(panel,5);
            LinearLayout tools=horizontal();tools.setGravity(Gravity.CENTER_VERTICAL);
            TextView hint=label("Neue Plätze antippen, um sie zu bearbeiten",12,MUTED,false);
            tools.addView(hint,new LinearLayout.LayoutParams(0,-2,1));
            tools.addView(button("−",false,()->preview.step(1f/1.35f)),new LinearLayout.LayoutParams(dp(42),dp(42)));
            tools.addView(button("Einpassen",false,preview::fit),new LinearLayout.LayoutParams(dp(90),dp(42)));
            tools.addView(button("+",false,()->preview.step(1.35f)),new LinearLayout.LayoutParams(dp(42),dp(42)));panel.addView(tools);
            preview.post(()->preview.fit());
        }
        void chooseAdd(){
            new AlertDialog.Builder(MainActivity.this).setTitle("Bereich hinzufügen")
                .setItems(new String[]{"Gestell links","Gestell rechts","Oberbau über Spalten","Freie Rasterfläche"},(d,w)->addDialog(w))
                .setNegativeButton("Abbrechen",null).show();
        }
        int integer(EditText field){return Integer.parseInt(val(field).trim());}
        /** Select using the displayed physical place labels. Index translation stays in the app. */
        Spinner axisChoice(LinearLayout body,String title,boolean row,boolean outside,int initial){
            int size=row?draft.rows:draft.cols;
            List<String> labels=new ArrayList<>();
            java.util.Map<String,Integer> counts=new java.util.HashMap<>();
            for(int i=0;i<size;i++){String name=visibleRackAxis(draft,row,i);counts.merge(name,1,Integer::sum);}
            if(outside)labels.add(row?"Oberhalb des Regals":"Links neben dem Regal");
            for(int i=0;i<size;i++){
                String name=visibleRackAxis(draft,row,i);
                String physical=(i+1)+". "+(row?"Reihe von oben":"Spalte von links");
                labels.add(name.isEmpty()?physical:counts.get(name)>1?name+" · "+physical:name);
            }
            if(outside)labels.add(row?"Unterhalb des Regals":"Rechts neben dem Regal");
            return spinner(body,title,labels,Math.max(0,Math.min(labels.size()-1,initial+(outside?1:0))));
        }
        LinearLayout editBody(){LinearLayout b=vertical();b.setPadding(dp(20),dp(8),dp(20),dp(12));return b;}
        ScrollView scroll(LinearLayout body){ScrollView sv=new ScrollView(MainActivity.this);sv.addView(body);return sv;}
        void addDialog(int kind){
            LinearLayout body=editBody();
            final boolean above=kind==2,area=kind==3;
            String title=kind==0?"Gestell links":kind==1?"Gestell rechts":above?"Oberbau hinzufügen":"Freie Rasterfläche";
            boolean signedLeft=kind==0&&draft.mode==RackLayout.LETTER_ROW;
            body.addView(label(above?"Erste Spalte auswählen; die ausgewählten Spalten müssen dieselbe Oberkante haben.":area?"Reihe und Spalte auswählen. Bestehende Plätze werden nicht überschrieben.":signedLeft?"Links wird automatisch negativ nummeriert. Die vorhandenen Plätze behalten ihre Adressen.":kind==0?"Gestell links neben dem bestehenden Regal anfügen.":"Ein neues Gestell wird unten bündig ausgerichtet.",13,MUTED,false));
            Spinner startRow=(area||kind==0)?axisChoice(body,"Erste Reihe",true,false,kind==0?draft.firstBaseRow():0):null;
            Spinner startCol=(above||area)?axisChoice(body,"Erste Spalte",false,false,0):null;
            EditText rows=field(body,"Anzahl Reihen",above?"6":"11",InputType.TYPE_CLASS_NUMBER);
            EditText cols=field(body,"Plätze pro Reihe",kind==0||above?"4":"2",InputType.TYPE_CLASS_NUMBER);
            EditText name=signedLeft?null:field(body,kind==1?"Präfix (optional; leer = Nummerierung fortsetzen)":"Präfix",kind==0?"L-":kind==1?"":above?"O":"N-",InputType.TYPE_CLASS_TEXT);
            CheckBox big=new CheckBox(MainActivity.this);big.setText("Unterste neue Reihe für Grossflaschen reservieren");big.setTextColor(INK);
            if(!above){big.setChecked(kind==1&&draft.hasReserved());body.addView(big);}
            body.addView(label("Anzahl Reihen × Plätze pro Reihe = neue Kapazität. Einzelne neue Plätze kannst du anschliessend entfernen oder umbenennen.",12,MUTED,false));
            AlertDialog form=new AlertDialog.Builder(MainActivity.this).setTitle(title).setView(scroll(body)).setNegativeButton("Abbrechen",null).setPositiveButton("Vorschau",null).create();
            form.setOnShowListener(d->form.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                try{
                    int h=integer(rows),w=integer(cols);RackLayout next;
                    if(above)next=draft.addAbove(startCol.getSelectedItemPosition(),w,h,val(name));
                    else if(area)next=draft.addArea(startRow.getSelectedItemPosition(),startCol.getSelectedItemPosition(),h,w,val(name),big.isChecked());
                    else if(kind==0)next=signedLeft?draft.addLeftNegative(startRow.getSelectedItemPosition(),h,w,big.isChecked()):draft.addArea(startRow.getSelectedItemPosition(),-w,h,w,val(name),big.isChecked());
                    else next=draft.addSide(false,h,w,val(name),big.isChecked());
                    update(next);form.dismiss();
                }catch(NumberFormatException e){error("Bitte gültige ganze Zahlen eingeben.");}
                 catch(Exception e){error(e.getMessage());}
            }));form.show();
        }
        void moveDialog(){
            LinearLayout body=editBody();body.addView(label("Bereich und Ziel anhand der angezeigten Reihen und Spalten auswählen. Die Lagerplatznamen bleiben erhalten. Nur verschieben, wenn auch das physische Gestell so angeordnet ist.",13,MUTED,false));
            Spinner fromRow=axisChoice(body,"Auswahl: erste Reihe",true,false,0);
            Spinner fromCol=axisChoice(body,"Auswahl: erste Spalte",false,false,0);
            EditText rows=field(body,"Anzahl Reihen",str(draft.rows),InputType.TYPE_CLASS_NUMBER);
            EditText cols=field(body,"Anzahl Spalten","4",InputType.TYPE_CLASS_NUMBER);
            Spinner toRow=axisChoice(body,"Ziel: erste Reihe",true,true,0);
            Spinner toCol=axisChoice(body,"Ziel: erste Spalte",false,true,draft.cols);
            AlertDialog form=new AlertDialog.Builder(MainActivity.this).setTitle("Bereich verschieben").setView(scroll(body)).setNegativeButton("Abbrechen",null).setPositiveButton("Vorschau",null).create();
            form.setOnShowListener(d->form.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                try{update(draft.moveArea(fromRow.getSelectedItemPosition(),fromCol.getSelectedItemPosition(),integer(rows),integer(cols),toRow.getSelectedItemPosition()-1,toCol.getSelectedItemPosition()-1));form.dismiss();}
                catch(NumberFormatException e){error("Bitte gültige ganze Zahlen eingeben.");}catch(Exception e){error(e.getMessage());}
            }));form.show();
        }
        void editPlace(int pos){
            if(!draft.available(pos)||original.index(draft.slot(pos))>=0)return;
            LinearLayout body=editBody();EditText name=field(body,"Platzname",draft.slot(pos),InputType.TYPE_CLASS_TEXT);
            CheckBox big=new CheckBox(MainActivity.this);big.setText("Für Grossflaschen reserviert");big.setChecked(draft.reserved(pos));body.addView(big);
            AlertDialog form=new AlertDialog.Builder(MainActivity.this).setTitle("Neuer Platz").setView(body).setNegativeButton("Abbrechen",null).setNeutralButton("Entfernen",null).setPositiveButton("Übernehmen",null).create();
            form.setOnShowListener(d->{
                form.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{update(draft.editNew(pos,val(name),big.isChecked(),false,original));form.dismiss();}catch(Exception e){error(e.getMessage());}});
                form.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{try{update(draft.editNew(pos,"",false,true,original));form.dismiss();}catch(Exception e){error(e.getMessage());}});
            });form.show();
        }
    }

    private void rackConfig(RackLayout existing,boolean six){rackConfig(existing,six,false);}
    private void rackConfig(RackLayout existing,boolean six,boolean wall){
        if(existing!=null){rackEditor(existing);return;}
        LinearLayout body=vertical();body.setPadding(dp(20),dp(8),dp(20),dp(8));ScrollView scroll=new ScrollView(this);scroll.addView(body);
        int text=InputType.TYPE_CLASS_TEXT,number=InputType.TYPE_CLASS_NUMBER;
        String defaultCellar=selectedCellar==null?cellarNames().first():selectedCellar;
        EditText cellar=cellarField(body,"Keller",existing==null?defaultCellar:existing.cellar,true);
        EditText name=field(body,six?"Regalname vor Modulbuchstaben":"Regalname / Modul",existing==null?(six||wall?"Einzelflaschen":"A"):existing.rack,text);
        EditText rows=field(body,"Reihen von oben nach unten",existing==null?(wall?"12":six?"12":""):str(existing.rows),number);
        EditText cols=field(body,"Spalten von links nach rechts",existing==null?(wall?"24":six?"4":""):str(existing.cols),number);
        EditText prefix=six?null:field(body,"Platzpräfix (z. B. A- oder leer)",existing==null?(wall?"":"A-"):existing.prefix,text);
        Spinner numbering=spinner(body,"Nummerierung",Arrays.asList("Fortlaufend (01, 02 …)","Reihe–Spalte (01-01 …)","Buchstabenreihe (A-01 …)"),existing!=null?existing.mode:wall?RackLayout.LETTER_ROW:RackLayout.SEQUENTIAL);
        if(wall)body.addView(label("A–L von oben nach unten, 01–24 von links nach rechts. Sechs physische Module mit je vier Positionen pro Reihe.",13,MUTED,false));
        if(existing!=null){cellar.setEnabled(false);name.setEnabled(false);}
        body.addView(label("Zuerst oben links, dann zeilenweise. Nur die Regalansicht wird konfiguriert; bestehende Lagerorte werden nicht umbenannt.",13,MUTED,false));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(wall?"Regalwand einrichten":six?"Sechs Module anlegen":"Regal konfigurieren").setView(scroll)
            .setNegativeButton("Abbrechen",null).setPositiveButton("Speichern",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{
                int r=Integer.parseInt(val(rows).trim()),c=Integer.parseInt(val(cols).trim());
                ArrayList<RackLayout> configs=new ArrayList<>();
                if(six){
                    for(char letter='A';letter<='F';letter++){
                        String rack=val(name).trim()+" "+letter;
                        if(findRack(val(cellar),rack)!=null)throw new IllegalArgumentException("Modul "+rack+" bereits vorhanden.");
                        configs.add(new RackLayout(val(cellar),rack,r,c,letter+"-",numbering.getSelectedItemPosition()));
                    }
                }else{
                    RackLayout layout=new RackLayout(val(cellar),val(name),r,c,val(prefix),numbering.getSelectedItemPosition());
                    if(existing==null&&findRack(layout.cellar,layout.rack)!=null)throw new IllegalArgumentException("Regal bereits eingerichtet; öffne es und wähle Konfigurieren.");
                    configs.add(layout);
                }
                // Do not silently hide already assigned active positions in a configured rack.
                for(RackLayout layout:configs)for(Bottle b:db.list())if(layout.contains(b)&&(b.sharedSlot||layout.index(b.slot)<0))
                    throw new IllegalArgumentException("Bestehender Platz "+b.rack+" / "+b.slot+" passt nicht zur Nummerierung. Wähle einen passenden Modulnamen oder ein passendes Präfix.");
                db.saveRacks(configs);
                dialog.dismiss();if(racksPage)home();rackView(configs.get(0));
            }catch(NumberFormatException e){error("Bitte Reihen und Spalten als ganze Zahlen angeben.");}
             catch(Exception e){error(e.getMessage());}
        }));dialog.show();
    }
    /** Show only meaningful address axes; do not expose the editor's internal coordinate indexes. */
    private String visibleRackAxis(RackLayout layout,boolean row,int i){
        String address=row?layout.rowLabel(i):layout.columnLabel(i);
        if(!address.isEmpty())return address;
        if(layout.mode==RackLayout.LETTER_ROW)return "";
        return String.format(Locale.ROOT,"%02d",i+1);
    }
    private String rackPreference(RackLayout layout,String name){return name+":"+Bottle.normalize(layout.cellar)+"|"+Bottle.normalize(layout.rack);}
    private boolean compactRack(RackLayout layout){return uiPrefs().getBoolean(rackPreference(layout,"rackCompact"),true);}
    private void rackView(RackLayout layout){rackView(layout,compactRack(layout));}
    private void rackView(RackLayout layout,boolean compact){rackView(layout,compact,null,false,-1);}
    private void rackView(RackLayout layout,boolean compact,RackZoomViewport.Position position,boolean moving,int selected){
        rackView(layout,compact,position,moving,selected,-1);
    }
    private void rackView(RackLayout layout,boolean compact,RackZoomViewport.Position position,boolean moving,int selected,int locate){
        List<Bottle> stock=db.list();Bottle[] occupied=layout.occupied(stock);
        final boolean maturityMode=uiPrefs().getBoolean(rackPreference(layout,"rackMaturity"),false);
        final int currentYear=Calendar.getInstance().get(Calendar.YEAR);
        LinearLayout panel=vertical();panel.setBackgroundColor(BG);panel.setPadding(dp(16),dp(12),dp(16),dp(14));
        AlertDialog dialog=new AlertDialog.Builder(this).setView(panel).create();
        LinearLayout top=horizontal();top.setGravity(android.view.Gravity.CENTER_VERTICAL);
        Button back=button("‹  Regale",false,()->{dialog.dismiss();rackMenu();});top.addView(back,new LinearLayout.LayoutParams(-2,dp(44)));
        View spacer=new View(this);top.addView(spacer,new LinearLayout.LayoutParams(0,1,1));
        Button config=button("⋯",false,()->{dialog.dismiss();rackEditor(layout);});config.setContentDescription("Regaleditor öffnen");top.addView(config,new LinearLayout.LayoutParams(dp(48),dp(44)));
        Button close=button("×",false,dialog::dismiss);close.setContentDescription("Regal schliessen");LinearLayout.LayoutParams closeParams=new LinearLayout.LayoutParams(dp(48),dp(44));closeParams.setMarginStart(dp(6));top.addView(close,closeParams);panel.addView(top);gap(panel,7);
        panel.addView(label(layout.rack,23,INK,true));gap(panel,3);
        panel.addView(label(layout.cellar,12,MUTED,true));gap(panel,4);
        int used=0;for(Bottle b:occupied)if(b!=null)used++;
        panel.addView(label(used+" belegt  ·  "+(layout.capacity-used)+" frei  ·  "+layout.capacity+" Plätze",14,MUTED,false));gap(panel,7);
        progressBar(panel,used,layout.capacity,WINE,5);gap(panel,8);
        int free=layout.firstFree(stock);
        Button nextButton=free<0?null:button("＋  "+layout.slot(free)+" befüllen",true,()->{});
        Button manual=button("Platz eingeben",false,()->{});
        if(nextButton!=null)pair(panel,nextButton,manual);
        else panel.addView(manual,new LinearLayout.LayoutParams(-1,dp(48)));
        gap(panel,7);
        Button viewMode=button(compact?"Etikettenansicht":"Platzansicht",false,()->{});
        Button moveMode=button("Verschieben",false,()->{});
        pair(panel,viewMode,moveMode);
        gap(panel,8);
        TextView rackHint=label("Belegte Flaschen antippen, um Weindaten zu sehen.",13,MUTED,false);
        rackHint.setMinLines(1);panel.addView(rackHint);
        LinearLayout palette=vertical();if(maturityMode)rackMaturityLegend(palette,layout.hasReserved());else rackLegend(palette,layout.hasReserved(),false);palette.setVisibility(View.GONE);
        panel.addView(palette);gap(panel,4);
        LinearLayout grid=vertical();grid.setPadding(dp(6),dp(6),dp(6),dp(6));grid.setBackground(rounded(RACK_INK,12));
        RackZoomViewport viewport=new RackZoomViewport(this,grid);
        viewport.setBackground(surface(WHITE,12,LINE));
        panel.addView(viewport,new LinearLayout.LayoutParams(-1,0,1));gap(panel,8);
        LinearLayout bottom=horizontal();bottom.setGravity(android.view.Gravity.CENTER_VERTICAL);
        Button legend=button(maturityMode?"Trinkreife ▾":"Weintyp ▾",false,()->{});legend.setTextSize(12);legend.setPadding(dp(4),0,dp(4),0);
        bottom.addView(legend,new LinearLayout.LayoutParams(0,dp(44),1));
        Button minus=button("−",false,()->viewport.step(1f/1.35f));minus.setContentDescription("Regal verkleinern");
        Button reset=button("Einpassen",false,viewport::fit);reset.setContentDescription("Gesamtes Regal einpassen");
        Button zoomPlus=button("+",false,()->viewport.step(1.35f));zoomPlus.setContentDescription("Regal vergrössern");
        bottom.addView(minus,new LinearLayout.LayoutParams(dp(40),dp(44)));
        bottom.addView(reset,new LinearLayout.LayoutParams(dp(74),dp(44)));
        bottom.addView(zoomPlus,new LinearLayout.LayoutParams(dp(40),dp(44)));panel.addView(bottom);
        viewport.setZoomListener(level->{reset.setText("Einpassen");minus.setEnabled(level>viewport.minimumZoom()+.001f);zoomPlus.setEnabled(level<RackZoomViewport.MAX-.001f);});
        RackMoveController move=new RackMoveController(dialog,layout,compact,occupied,viewport,rackHint,moveMode,nextButton,manual);
        if(nextButton!=null)nextButton.setOnClickListener(v->move.tap(free));
        manual.setOnClickListener(v->chooseSlot(layout,free<0?"":layout.slot(free),move::tap));
        moveMode.setOnClickListener(v->move.setMode(!move.enabled,-1));
        viewMode.setOnClickListener(v->{uiPrefs().edit().putBoolean(rackPreference(layout,"rackCompact"),!compact).apply();dialog.dismiss();rackView(layout,!compact,null,move.enabled,move.source,move.located);});
        legend.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Regalfarben")
            .setItems(new String[]{"Nach Weintyp färben","Nach Trinkreife färben","Farblegende ein-/ausblenden"},(d,i)->{
                if(i==2){palette.setVisibility(palette.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE);return;}
                if((i==1)==maturityMode)return;
                uiPrefs().edit().putBoolean(rackPreference(layout,"rackMaturity"),i==1).apply();
                RackZoomViewport.Position old=viewport.position();dialog.dismiss();rackView(layout,compact,old,move.enabled,move.source,move.located);
            }).setNegativeButton("Schliessen",null).show());
        ArrayList<ImageView> thumbnailViews=new ArrayList<>();ArrayList<Long> thumbnailIds=new ArrayList<>();
        if(compact){
            grid.setBackground(rounded(RACK_INK,12));
            int width=layout.custom?72:48; // preserve full address labels for custom geometry
            LinearLayout header=horizontal();grid.addView(header);
            header.addView(label("",11,WHITE,true),new LinearLayout.LayoutParams(dp(27),dp(27)));
            for(int col=0;col<layout.cols;col++){
                TextView c=label(visibleRackAxis(layout,false,col),11,WHITE,true);c.setGravity(android.view.Gravity.CENTER);
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(width),dp(27));if(layout.moduleOrder()&&col>0&&col%4==0)lp.setMarginStart(dp(2));header.addView(c,lp);
            }
            for(int row=0;row<layout.rows;row++){
                LinearLayout line=horizontal();grid.addView(line);TextView letter=label(visibleRackAxis(layout,true,row),12,WHITE,true);letter.setGravity(android.view.Gravity.CENTER);
                line.addView(letter,new LinearLayout.LayoutParams(dp(27),dp(48)));
                for(int col=0;col<layout.cols;col++){
                    final int i=row*layout.cols+col;Bottle b=occupied[i];
                    if(!layout.available(i)){line.addView(new View(this),new LinearLayout.LayoutParams(dp(width),dp(48)));continue;}
                    int fill=b==null?(layout.reserved(i)?RACK_RESERVED:RACK_FREE):(maturityMode?maturityRackColor(b,currentYear):rackWineColor(b));
                    TextView cell=label(layout.displaySlot(i)+"\n"+(b==null?"+":"●"),11,rackTextColor(fill),true);cell.setMaxLines(2);
                    cell.setGravity(android.view.Gravity.CENTER);cell.setBackground(ripple(fill,5,RACK_INK));
                    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(width),dp(48));if(layout.moduleOrder()&&col>0&&col%4==0)lp.setMarginStart(dp(2));line.addView(cell,lp);
                    move.bind(cell,i);
                }
            }

        }else for(int row=0;row<layout.rows;row++){
            LinearLayout line=horizontal();grid.addView(line);
            for(int col=0;col<layout.cols;col++){
                int i=row*layout.cols+col;Bottle b=occupied[i];
                if(!layout.available(i)){LinearLayout.LayoutParams hole=new LinearLayout.LayoutParams(dp(106),dp(125));hole.setMargins(dp(2),dp(2),dp(2),dp(2));line.addView(new View(this),hole);continue;}
                LinearLayout cell=vertical();cell.setPadding(dp(4),dp(4),dp(4),dp(4));cell.setGravity(android.view.Gravity.CENTER);
                int fill=b==null?(layout.reserved(i)?RACK_RESERVED:RACK_FREE):(maturityMode?maturityRackColor(b,currentYear):rackWineColor(b));
                cell.setBackground(ripple(fill,8,RACK_INK));
                TextView addr=label(layout.displaySlot(i),12,rackTextColor(fill),true);addr.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);cell.addView(addr);
                ImageView photo=new ImageView(this);photo.setScaleType(ImageView.ScaleType.FIT_CENTER);
                if(b!=null){
                    photo.setImageDrawable(rounded(fill,8));
                    thumbnailViews.add(photo);thumbnailIds.add(b.id);
                    cell.addView(photo,new LinearLayout.LayoutParams(-1,dp(57)));
                    TextView name=label(b.name+(b.vintage==null?"":" "+b.vintage),12,rackTextColor(fill),true);name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);cell.addView(name);
                }else{
                    TextView plus=label("+",30,rackTextColor(fill),false);plus.setGravity(android.view.Gravity.CENTER);cell.addView(plus,new LinearLayout.LayoutParams(-1,dp(57)));
                    cell.addView(label(layout.reserved(i)?"Grossflasche":"Frei",12,rackTextColor(fill),false));
                }
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(106),dp(125));lp.setMargins(dp(2),dp(2),dp(2),dp(2));line.addView(cell,lp);
                move.bind(cell,i);
            }
        }
        move.setMode(moving,selected);
        if(!moving&&locate>=0)move.locate(locate);
        dialog.show();
        dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(BG));
        dialog.getWindow().setLayout(-1,-1);
        viewport.restore(position);
        if(position==null&&!moving&&move.located<0&&compact)viewport.getViewTreeObserver().addOnGlobalLayoutListener(new android.view.ViewTreeObserver.OnGlobalLayoutListener(){
            public void onGlobalLayout(){if(viewport.getWidth()<=0||viewport.getHeight()<=0||grid.getMeasuredWidth()<=0)return;viewport.getViewTreeObserver().removeOnGlobalLayoutListener(this);viewport.fit();}
        });
        if(!moving&&move.located>=0&&move.cells[move.located]!=null)
            viewport.reveal(move.cells[move.located],compact?2.4f:1f);
        if(!thumbnailIds.isEmpty()){
            java.util.concurrent.atomic.AtomicBoolean cancelled=new java.util.concurrent.atomic.AtomicBoolean();
            dialog.setOnDismissListener(d->cancelled.set(true));
            new Thread(()->{
                try(CellarDb storage=new CellarDb(getApplicationContext())){
                    for(int i=0;i<thumbnailIds.size()&&!cancelled.get();i++){
                        byte[] data=storage.photo(thumbnailIds.get(i));if(data==null)continue;
                        BitmapFactory.Options o=new BitmapFactory.Options();o.inSampleSize=8;
                        Bitmap bmp=BitmapFactory.decodeByteArray(data,0,data.length,o);if(bmp==null)continue;
                        ImageView target=thumbnailViews.get(i);
                        runOnUiThread(()->{if(!cancelled.get()&&!isDestroyed()&&dialog.isShowing())target.setImageBitmap(bmp);else bmp.recycle();});
                    }
                }catch(Exception ignored){/* placeholder stays visible */}
            },"rack-thumbnails").start();
        }
    }
    // Shared palette for the dashboard, occupied rack cells, thumbnails, editor and legend.
    private static final int RACK_RED=0xffa52c48,RACK_WHITE=0xfff3d67a,RACK_ROSE=0xffee98b7,
        RACK_SPARKLING=0xff58b7ae,RACK_SWEET=0xffeea14d,RACK_PORT=0xff72509b,
        RACK_UNKNOWN=0xff8495a7,RACK_FREE=0xffe8ebe7,RACK_RESERVED=0xffd9cff0,RACK_NEW=0xffbbebcb;
    private String rackType(Bottle b){
        String type=Bottle.wineTypeSuggestion(b.wineType);
        return type.isEmpty()?"Weintyp offen":type;
    }
    private int rackWineColor(Bottle b){
        switch(rackType(b)){
            case "Rotwein":return RACK_RED;
            case "Weisswein":return RACK_WHITE;
            case "Rosé":return RACK_ROSE;
            case "Schaumwein":return RACK_SPARKLING;
            case "Süsswein":return RACK_SWEET;
            case "Portwein":return RACK_PORT;
            default:return RACK_UNKNOWN;
        }
    }
    private int maturityRackColor(Bottle b,int year){
        return MATURITY_COLORS[Math.min(4,b.drinkingPriority(year))];
    }
    private void rackMaturityLegend(LinearLayout parent,boolean reserved){
        String[] names={"Überfällig","Bald trinken","Trinkbereit","Lagern","Offen","Frei","Grossfl."};
        int[] colors={MATURITY_COLORS[0],MATURITY_COLORS[1],MATURITY_COLORS[2],MATURITY_COLORS[3],MATURITY_COLORS[4],RACK_FREE,RACK_RESERVED};
        LinearLayout row=null;
        for(int i=0;i<(reserved?7:6);i++){
            if(i%3==0){row=horizontal();parent.addView(row);gap(parent,3);}
            TextView item=label(names[i],11,rackTextColor(colors[i]),true);item.setGravity(Gravity.CENTER);item.setBackground(rounded(colors[i],5));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(24),1);lp.setMargins(dp(2),0,dp(2),0);row.addView(item,lp);
        }
    }
    private int rackTextColor(int background){return Color.luminance(background)>0.179f?Color.BLACK:WHITE;}
    private void rackLegend(LinearLayout parent,boolean reserved,boolean editor){
        String[] names={"Rot","Weiss","Rosé","Schaum","Süss","Port","Offen","Frei","Grossfl.","Neu"};
        int[] colors={RACK_RED,RACK_WHITE,RACK_ROSE,RACK_SPARKLING,RACK_SWEET,RACK_PORT,RACK_UNKNOWN,RACK_FREE,RACK_RESERVED,RACK_NEW};
        LinearLayout row=null;int visible=0;
        for(int i=0;i<names.length;i++){
            if(i==8&&!reserved||i==9&&!editor)continue;
            if(visible%4==0){row=horizontal();parent.addView(row);gap(parent,2);}
            TextView item=label(names[i],11,rackTextColor(colors[i]),true);item.setGravity(Gravity.CENTER);
            item.setBackground(rounded(colors[i],4));item.setContentDescription(i==8?"Freier Grossflaschenplatz":i==7?"Freier Einzelplatz":names[i]);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(20),1);lp.setMargins(dp(2),0,dp(2),0);row.addView(item,lp);visible++;
        }
        if(visible%4!=0)for(int i=visible%4;i<4;i++)row.addView(new View(MainActivity.this),new LinearLayout.LayoutParams(0,dp(20),1));
    }
    /** Select then tap the free destination. A selection never changes stock. */
    private final class RackMoveController {
        final AlertDialog dialog;
        final RackLayout layout;
        final boolean compact;
        final Bottle[] occupied;
        final RackZoomViewport viewport;
        final TextView hint;
        final Button toggle,next,manual;
        final View[] cells;
        boolean enabled;
        int source=-1,located=-1;
        RackMoveController(AlertDialog dialog,RackLayout layout,boolean compact,Bottle[] occupied,
                           RackZoomViewport viewport,TextView hint,Button toggle,Button next,Button manual){
            this.dialog=dialog;this.layout=layout;this.compact=compact;this.occupied=occupied;
            this.viewport=viewport;this.hint=hint;this.toggle=toggle;this.next=next;this.manual=manual;
            cells=new View[occupied.length];
        }
        void bind(View cell,int i){
            cells[i]=cell;
            Bottle b=occupied[i];
            cell.setContentDescription(layout.displaySlot(i)+(b==null?", frei":", "+rackType(b)+", "+b.name+(b.vintage==null?"":", "+b.vintage)));cell.setFocusable(true);cell.setClickable(true);
            cell.setOnClickListener(v->tap(i));
            if(b!=null)cell.setOnLongClickListener(v->{
                if(enabled)setMode(true,i);
                else rackBottleActions(dialog,layout,b,()->setMode(true,i),compact,viewport);
                return true;
            });
        }
        void locate(int i){
            if(i<0||i>=occupied.length||occupied[i]==null||cells[i]==null)return;
            if(located>=0&&cells[located]!=null){cells[located].setForeground(null);cells[located].setSelected(false);}
            located=i;
            GradientDrawable marker=rounded(0x221fbeac,5);marker.setStroke(dp(3),0xfff7d46d);
            cells[i].setForeground(marker);cells[i].setSelected(true);
            hint.setText("Gefunden: "+layout.slot(i)+" · "+occupied[i].name);
            hint.setTextColor(WINE);
        }
        void setMode(boolean active,int index){
            if(source>=0&&cells[source]!=null){cells[source].setForeground(null);cells[source].setSelected(false);}
            if(located>=0&&cells[located]!=null){cells[located].setForeground(null);cells[located].setSelected(false);located=-1;}
            enabled=active;
            source=active&&index>=0&&index<occupied.length&&occupied[index]!=null&&!occupied[index].sharedSlot?index:-1;
            toggle.setText(active?"Fertig":"Verschieben");
            if(next!=null)next.setEnabled(!active);manual.setEnabled(!active);
            if(!active){hint.setText("Platz antippen · Zum Zoomen zwei Finger verwenden.");hint.setTextColor(MUTED);return;}
            hint.setTextColor(WINE);
            if(source<0)hint.setText("Verschieben: Belegten Platz wählen.");
            else{
                hint.setText(layout.slot(source)+" ausgewählt · Freien Zielplatz antippen");
                GradientDrawable highlight=rounded(0x55ffe470,3);highlight.setStroke(dp(3),0xffffdf55);
                if(cells[source]!=null){cells[source].setForeground(highlight);cells[source].setSelected(true);}
            }
        }
        void tap(int i){
            Bottle b=occupied[i];
            if(!enabled){
                if(b==null){new AlertDialog.Builder(MainActivity.this).setTitle(layout.slot(i)+" befüllen")
                    .setItems(new String[]{"Bereits erfasste Flasche hinzufügen","Neue Flasche erfassen"},(d,w)->{
                        if(w==0)selectExistingForTarget(layout.cellar,layout.rack,layout.slot(i),false,()->{
                            RackZoomViewport.Position pos=viewport.position();dialog.dismiss();home();rackView(layout,compact,pos,false,-1,i);
                        });else{returnRackPosition=viewport.position();returnRackCompact=compact;dialog.dismiss();intakeAt(layout,i);}
                    }).setNegativeButton("Abbrechen",null).show();}
                else{locate(i);rackBottleActions(dialog,layout,b,()->setMode(true,i),compact,viewport);}
                return;
            }
            if(source<0){
                if(b==null){Toast.makeText(MainActivity.this,"Zuerst eine Flasche auswählen.",Toast.LENGTH_SHORT).show();return;}
                if(b.sharedSlot){error("Bitte diese Flasche über die Bestandsansicht umlagern.");return;}
                setMode(true,i);return;
            }
            if(i==source){setMode(true,-1);return;}
            if(b!=null){Toast.makeText(MainActivity.this,"Zielplatz belegt. Bitte einen freien Platz wählen.",Toast.LENGTH_SHORT).show();return;}
            final int from=source;final Bottle chosen=occupied[from];
            try{layout.visualMoveTarget(chosen.id,from,i,db.list());}catch(Exception e){error(e.getMessage());return;}
            String warning=layout.reserved(i)?"\n\nDieser Platz ist für Grossflaschen reserviert.":"";
            new AlertDialog.Builder(MainActivity.this).setTitle("Flasche verschieben?")
                .setMessage(chosen.name+(chosen.vintage==null?"":" "+chosen.vintage)+"\n"+layout.slot(from)+" → "+layout.slot(i)+warning)
                .setNegativeButton("Abbrechen",null).setPositiveButton("Verschieben",(d,w)->{
                    try{
                        String target=layout.visualMoveTarget(chosen.id,from,i,db.list());
                        db.moveBottle(chosen.id,layout.cellar,layout.rack,target,false);
                        RackZoomViewport.Position pos=viewport.position();
                        dialog.dismiss();home();rackView(layout,compact,pos,true,-1);
                        Toast.makeText(MainActivity.this,"Flasche nach "+target+" verschoben",Toast.LENGTH_SHORT).show();
                    }catch(Exception e){error(e.getMessage());}
                }).show();
        }
    }
    private void rackBottleActions(AlertDialog rackDialog,RackLayout layout,Bottle b,Runnable visualMove,boolean compact,RackZoomViewport viewport){
        List<Bottle> one=java.util.Collections.singletonList(b);
        Runnable refresh=()->{RackZoomViewport.Position pos=viewport.position();rackDialog.dismiss();home();rackView(layout,compact,pos,false,-1);};
        ScrollView scroll=new ScrollView(this);LinearLayout body=vertical();body.setPadding(dp(20),dp(14),dp(20),dp(18));scroll.addView(body);
        body.addView(label(layout.rack+" / "+b.slot,13,WINE,true));gap(body,8);
        LinearLayout hero=horizontal();hero.setGravity(android.view.Gravity.TOP);
        ImageView photo=new ImageView(this);photo.setScaleType(ImageView.ScaleType.FIT_CENTER);photo.setBackground(rounded(SOFT,12));photo.setContentDescription("Etikettenfoto");
        LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(dp(94),dp(124));pp.setMarginEnd(dp(14));hero.addView(photo,pp);
        LinearLayout info=vertical();info.addView(label(b.name,23,INK,true));gap(info,6);
        if(!b.producer.isEmpty()){info.addView(label(b.producer,16,MUTED,false));gap(info,6);}
        info.addView(label(b.vintage==null?"Ohne Jahrgang":Integer.toString(b.vintage),19,WINE,true));
        if(!b.wineType.isEmpty()||b.bottleMl!=null){gap(info,6);info.addView(label(b.wineType+(b.bottleMl==null?"":(b.wineType.isEmpty()?"":" · ")+b.bottleMl+" ml"),13,MUTED,false));}
        hero.addView(info,new LinearLayout.LayoutParams(0,-2,1));body.addView(hero);gap(body,14);
        String origin=b.country+(b.country.isEmpty()||b.region.isEmpty()?"":" · ")+b.region;
        if(!origin.isEmpty()){body.addView(label(origin,14,INK,false));gap(body,6);}
        if(!b.grapes.isEmpty()){body.addView(label(b.grapes,14,MUTED,false));gap(body,6);}
        int year=Calendar.getInstance().get(Calendar.YEAR);
        body.addView(label(b.priorityLabel(year)+(b.drinkFrom==null||b.drinkUntil==null?"":" · "+b.drinkFrom+"–"+b.drinkUntil),14,priorityColor(b,year),true));
        String brief=researchBrief(b);if(!brief.isEmpty()){gap(body,5);body.addView(label(brief,14,WINE,true));}
        if(!b.notes.isEmpty()){gap(body,10);TextView notes=label(b.notes,14,MUTED,false);notes.setMaxLines(3);notes.setEllipsize(android.text.TextUtils.TruncateAt.END);body.addView(notes);}
        gap(body,12);
        AlertDialog preview=new AlertDialog.Builder(this).setView(scroll).setNegativeButton("Schliessen",null).create();
        java.util.function.Consumer<Bottle> editExact=x->{returnRackPosition=viewport.position();returnRackCompact=compact;preview.dismiss();rackDialog.dismiss();openRackBottle(layout,x);};
        pair(body,button("Entnehmen",true,()->{preview.dismiss();confirmConsume(one,refresh);}),button("Verschieben",false,()->{preview.dismiss();visualMove.run();}));
        addButton(body,"Vollständige Weindetails",false,()->{preview.dismiss();galleryDetails(one,refresh,editExact,x->{},true);});
        addButton(body,"Bearbeiten",false,()->editExact.accept(b));
        addButton(body,"Anderen Lagerort wählen",false,()->{preview.dismiss();moveBottleDialog(b,refresh);});
        preview.show();
        photo.setVisibility(View.GONE);Bitmap cached=thumbnailCache.get(b.id);
        if(cached!=null){photo.setVisibility(View.VISIBLE);photo.setImageBitmap(cached);}
        new Thread(()->{
            try(CellarDb storage=new CellarDb(getApplicationContext())){
                byte[] data=storage.photo(b.id);if(data==null)return;
                BitmapFactory.Options opt=new BitmapFactory.Options();opt.inSampleSize=2;
                Bitmap image=BitmapFactory.decodeByteArray(data,0,data.length,opt);if(image==null)return;
                runOnUiThread(()->{if(preview.isShowing()&&!isDestroyed()){photo.setVisibility(View.VISIBLE);photo.setImageBitmap(image);}else image.recycle();});
            }catch(Exception ignored){}
        },"rack-bottle-preview").start();
    }
    private interface SlotChoice {void choose(int index);}
    private void chooseSlot(RackLayout layout,String initial,SlotChoice action){
        LinearLayout body=vertical();body.setPadding(dp(20),dp(8),dp(20),dp(8));
        List<String> free=new ArrayList<>();Bottle[] occupied=layout.occupied(db.list());for(int i=0;i<occupied.length;i++)if(layout.available(i)&&occupied[i]==null)free.add(layout.slot(i));
        EditText input=proposalSuggest(body,"Freier Platz (z. B. A01)",initial,free);
        input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        input.selectAll();
        AlertDialog picker=new AlertDialog.Builder(this).setTitle("Freien Platz eingeben").setView(body)
            .setNegativeButton("Abbrechen",null).setPositiveButton("Übernehmen",null).create();
        picker.setOnShowListener(d->picker.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            int pos=layout.index(val(input));
            if(pos<0){input.setError("Ungültiger Platz in diesem Regal.");return;}
            if(layout.occupied(db.list())[pos]!=null){input.setError("Dieser Platz ist belegt.");return;}
            picker.dismiss();action.choose(pos);
        }));
        picker.show();
    }
    private void changeSerialSlot(){
        if(serialCellar==null||serialRack==null||serialSlot==null)return;
        RackLayout layout=findRack(val(serialCellar),val(serialRack));
        if(layout==null){error("Bitte zuerst Keller und konfiguriertes Regal auswählen.");return;}
        chooseSlot(layout,val(serialSlot),pos->serialSlot.setText(layout.slot(pos)));
    }
    private void intakeAt(RackLayout rack,int i){
        Bottle b=new Bottle();b.cellar=rack.cellar;b.rack=rack.rack;b.slot=rack.slot(i);b.sharedSlot=false;openRackBottle(rack,b);
    }
    private void openRackBottle(RackLayout rack,Bottle b){
        returnRackCellar=rack.cellar;returnRackName=rack.rack;form(b);
    }
    private void finishForm(){
        String physical=returnPhysicalRackName,cellar=returnRackCellar,rack=returnRackName;RackZoomViewport.Position savedPosition=returnRackPosition;boolean savedCompact=returnRackCompact;
        home();
        if(physical!=null){for(PhysicalRack view:db.physicalRacks())if(Bottle.matchesValue(view.name,physical)){physicalView(view,null);return;}}
        if(cellar!=null&&rack!=null){RackLayout layout=findRack(cellar,rack);if(layout!=null){if(savedPosition==null)rackView(layout);else rackView(layout,savedCompact,savedPosition,false,-1);}else areaView(cellar,rack);}
        else if(!dashboard&&currentScroll!=null){
            if(inventoryLimit>visibleLimit){visibleLimit=inventoryLimit;showResults();}
            ScrollView sc=currentScroll;int y=inventoryScroll;sc.post(()->sc.scrollTo(0,y));
        }
    }
    private void foodPairing(){
        LinearLayout body=vertical();body.setPadding(dp(20),dp(10),dp(20),dp(10));
        EditText dish=field(body,"Was gibt es zu essen?","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        EditText preferences=field(body,"Vorlieben / Anlass (optional)","",InputType.TYPE_CLASS_TEXT);
        CheckBox ready=new CheckBox(this);ready.setText("Weine vor ihrem Trinkfenster ausschliessen");ready.setChecked(true);body.addView(ready);
        body.addView(label("ChatGPT erhält eine Liste der Weine aus dem gewählten Keller und empfiehlt passende Flaschen. Keine Lagerplätze, Kaufpreise oder Mengen werden übertragen.",13,MUTED,false));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Essensbegleitung mit ChatGPT").setView(body)
            .setNegativeButton("Abbrechen",null).setPositiveButton("Auftrag erstellen",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{
                if(val(dish).trim().isEmpty())throw new IllegalArgumentException("Bitte Gericht oder Menü eingeben.");
                int year=Calendar.getInstance().get(Calendar.YEAR);
                LinkedHashMap<String,Bottle> unique=new LinkedHashMap<>();
                List<Bottle> stock=researchStock();stock.sort(Comparator.comparingInt(b->b.drinkingPriority(year)));
                for(Bottle b:stock)if(!b.consumed&&inCellar(b)&&(!ready.isChecked()||b.drinkingPriority(year)!=3)&&(dashboard||b.matchesSearch(query))){
                    boolean match=true;for(int i=0;i<filters.length&&!dashboard;i++)if(!filterMatches(b,i)){match=false;break;}
                    if(match)unique.putIfAbsent(ResearchKey.id(b),b);
                }
                if(unique.isEmpty())throw new IllegalArgumentException("Keine Weine passen zu den aktuellen Filtern.");
                org.json.JSONArray items=new org.json.JSONArray();
                for(Bottle b:unique.values()){
                    if(items.length()>=100)break;
                    items.put(new org.json.JSONObject().put("name",b.name).put("producer",b.producer).put("vintage",b.vintage==null?org.json.JSONObject.NULL:b.vintage)
                        .put("country",b.country).put("region",b.region).put("grapes",b.grapes).put("type",b.wineType)
                        .put("maturity",b.priorityLabel(year)).put("drinkUntil",b.drinkUntil==null?org.json.JSONObject.NULL:b.drinkUntil));
                }
                String prompt="Empfiehl bis zu fünf passende Weine ausschliesslich aus meinem folgenden Kellerbestand für das Gericht "+val(dish)+" und diese Wünsche: "+val(preferences)+". Begründe Säure, Tannin, Körper und Aromatik; priorisiere passende trinkreife Flaschen und nenne Serviertemperatur. Kennzeichne Annahmen bei unbekanntem Stil; erfinde keine vorhandenen Weine, Reifeangaben oder Bewertungen. "+(unique.size()>100?"Auszug (100 Weine) aus dem Bestand. ":"")+"Weine: "+items.toString();
                dialog.dismiss();copyOrShare("Kellerklar Essensbegleitung",prompt);
            }catch(Exception e){error(e.getMessage());}
        }));dialog.show();
    }
    private void copyOrShare(String title,String prompt){
        ((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText(title,prompt));
        new AlertDialog.Builder(this).setTitle("Auftrag kopiert").setMessage("Füge den Auftrag in ChatGPT ein oder teile ihn. Es wird keine automatische API-Anfrage ausgelöst.")
            .setNegativeButton("Schliessen",null).setPositiveButton("Teilen",(d,w)->{
                Intent share=new Intent(Intent.ACTION_SEND);share.setType("text/plain");share.putExtra(Intent.EXTRA_TEXT,prompt);
                startActivity(Intent.createChooser(share,"ChatGPT-Auftrag teilen"));
            }).show();
    }
    private List<Bottle> researchStock(){
        List<Bottle> values=db.list();if(dashboard&&dashboardRack!=null)values.removeIf(b->!Bottle.matchesValue(b.rack,dashboardRack));return values;
    }
    private String defaultResearchCellar(){
        if(selectedCellar!=null)return selectedCellar;
        for(String cellar:cellarNames())if(Bottle.normalize(cellar).contains("privat"))return cellar;
        return null;
    }
    private void researchMenu(){researchActions(defaultResearchCellar());}
    private void researchChooseCellar(){
        ArrayList<String> choices=new ArrayList<>(cellarNames());
        choices.sort(Comparator.comparingInt(c->Bottle.normalize(c).contains("privat")?0:1));
        choices.add("Alle Keller");
        String[] names=choices.toArray(new String[0]);
        int initial=selectedCellar==null?0:Math.max(0,choices.indexOf(selectedCellar));
        new AlertDialog.Builder(this).setTitle("Sammlung recherchieren")
            .setSingleChoiceItems(names,initial,(d,w)->{d.dismiss();researchActions(w==names.length-1?null:names[w]);})
            .setNegativeButton("Abbrechen",null).show();
    }
    private android.content.SharedPreferences researchPrefs(){return getSharedPreferences("kellerklar_research_round",MODE_PRIVATE);}
    private LinkedHashMap<String,List<Bottle>> researchOrdered(List<Bottle> stock,String cellar,boolean missing,boolean onlyOpen){
        return ResearchQueue.ordered(PriceResearch.groups(stock,cellar,missing),
            b->researchPrefs().getLong(ResearchQueue.attemptKey(b),0L),System.currentTimeMillis(),
            Calendar.getInstance().get(Calendar.YEAR),onlyOpen);
    }
    private LinkedHashMap<String,List<Bottle>> researchPrices(List<Bottle> stock,String cellar,boolean onlyOpen){
        return ResearchQueue.orderedPrices(PriceResearch.priceGroups(stock,cellar),
            b->researchPrefs().getLong(ResearchQueue.priceAttemptKey(b),0L),System.currentTimeMillis(),onlyOpen);
    }
    private void researchActions(String cellar){
        List<Bottle> stock=db.list();
        PriceResearch.Coverage results=PriceResearch.Coverage.of(PriceResearch.groups(stock,cellar,false));
        int eligible=results.total,missing=PriceResearch.groups(stock,cellar,true).size();
        int open=researchOrdered(stock,cellar,true,true).size(),deferred=missing-open;
        LinearLayout panel=vertical();panel.setPadding(dp(18),dp(8),dp(18),dp(16));
        TextView scope=label(cellar==null?"Alle Keller":cellar,13,MUTED,true);panel.addView(scope);gap(panel,8);
        LinearLayout hero=vertical();hero.setPadding(dp(14),dp(12),dp(14),dp(12));hero.setBackground(rounded(HERO,16));
        hero.addView(label(results.any+" / "+eligible,32,WINE,true));hero.addView(label("Weinpositionen mit Zusatzdaten",13,INK,true));gap(hero,10);
        progressBar(hero,results.any,eligible,READY,8);gap(hero,9);
        hero.addView(label(results.complete+" vollständig · "+(eligible-results.any)+" ohne Zusatzdaten",12,MUTED,false));panel.addView(hero);gap(panel,12);
        LinearLayout counts=horizontal();detailMetric(counts,"Kritik",Integer.toString(results.critics));detailMetric(counts,"Trinkfenster",Integer.toString(results.windows));panel.addView(counts);gap(panel,6);
        LinearLayout prices=horizontal();detailMetric(prices,"Preisreferenzen",Integer.toString(results.references));detailMetric(prices,"Marktwert",Integer.toString(results.estimates));panel.addView(prices);gap(panel,14);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.addView(panel);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Weinrecherche").setView(scroll).setNegativeButton("Schliessen",null).create();
        panel.addView(label("Ergebnisse übernehmen",17,INK,true));
        addButton(panel,"JSON-Datei importieren",true,()->{dialog.dismiss();pickResearchFile(cellar);});
        addButton(panel,"Aus Zwischenablage",false,()->{dialog.dismiss();importResearch(cellar);});
        gap(panel,16);panel.addView(label("Weiter recherchieren",17,INK,true));gap(panel,5);
        int priceMissing=PriceResearch.priceGroups(stock,cellar).size(),priceOpen=researchPrices(stock,cellar,true).size();
        panel.addView(label(results.anyPrice+" / "+eligible+" Positionen mit Preisangabe · "+priceMissing+" mit bekanntem Format ohne Marktwert",13,INK,true));
        Button priceNext=button("Preise zuerst recherchieren ("+Math.min(priceOpen,ResearchQueue.BATCH_SIZE)+")",true,()->{dialog.dismiss();exportResearch(cellar,true,true,true);});priceNext.setEnabled(priceOpen>0);panel.addView(priceNext,new LinearLayout.LayoutParams(-1,dp(48)));gap(panel,6);
        addButton(panel,"Preispositionen auswählen",false,()->{dialog.dismiss();exportResearch(cellar,true,false,true);});
        gap(panel,8);
        panel.addView(label(open+" offen · "+deferred+" vorübergehend zurückgestellt (allgemeine Recherche)",13,MUTED,false));
        long unidentified=stock.stream().filter(b->!b.consumed&&Bottle.matchesValue(b.cellar,cellar)&&(b.isPendingLabel()||b.vintage==null||Bottle.normalize(b.name).isEmpty()||Bottle.normalize(b.producer).isEmpty())).count();
        if(unidentified>0)panel.addView(label(unidentified+" Flaschen ohne eindeutige Weinidentität",12,SOON,true));
        Button next=button("Nächsten Auftrag vorbereiten ("+Math.min(open,ResearchQueue.BATCH_SIZE)+")",false,()->{dialog.dismiss();exportResearch(cellar,true,true);});
        next.setEnabled(open>0);if(open==0)next.setAlpha(.5f);gap(panel,8);panel.addView(next,new LinearLayout.LayoutParams(-1,dp(48)));
        addButton(panel,"Weinpositionen auswählen",false,()->{dialog.dismiss();exportResearch(cellar,false,false);});
        addButton(panel,"Keller wechseln",false,()->{dialog.dismiss();researchChooseCellar();});
        dialog.show();
    }
    private void exportResearch(String cellar,boolean missing,boolean onlyOpen){exportResearch(cellar,missing,onlyOpen,false);}
    private void exportResearch(String cellar,boolean missing,boolean onlyOpen,boolean priceFocus){
        try{
            LinkedHashMap<String,List<Bottle>> groups=priceFocus?researchPrices(db.list(),cellar,onlyOpen):researchOrdered(db.list(),cellar,missing,onlyOpen);
            if(groups.isEmpty()){error("Keine passenden Weine. Für sichere Treffer müssen Produzent und Jahrgang erfasst sein; für Preise und Trinkfenster zusätzlich das Flaschenformat.");return;}
            ArrayList<String> ids=new ArrayList<>(groups.keySet());String[] labels=new String[ids.size()];boolean[] chosen=new boolean[ids.size()];
            for(int i=0;i<ids.size();i++){
                Bottle b=groups.get(ids.get(i)).get(0);List<Bottle> group=groups.get(ids.get(i));
                String gaps=(group.stream().anyMatch(x->"[]".equals(x.criticReviews))?" · Kritik offen":"")+(group.stream().anyMatch(x->x.drinkFrom==null)?" · Trinkfenster offen":"")+(group.stream().anyMatch(x->x.marketValueCents==null)?" · Wert offen":"");
                if(ResearchQueue.deferred(group,x->researchPrefs().getLong((priceFocus?ResearchQueue.priceAttemptKey(x):ResearchQueue.attemptKey(x)),0L),System.currentTimeMillis()))gaps+=" · kürzlich geprüft";
                labels[i]=b.name+" · "+b.producer+" · "+b.vintage+" · "+(b.bottleMl==null?"Format offen":b.bottleMl+" ml")+gaps;chosen[i]=i<ResearchQueue.BATCH_SIZE;
            }
            AlertDialog select=new AlertDialog.Builder(this).setTitle("Max. 12 Weine auswählen")
                .setMultiChoiceItems(labels,chosen,(d,i,on)->chosen[i]=on)
                .setNegativeButton("Abbrechen",null).setPositiveButton("Recherche vorbereiten",null).create();
            select.setOnShowListener(d->select.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                try{
                    LinkedHashMap<String,List<Bottle>> picked=new LinkedHashMap<>();
                    for(int i=0;i<ids.size();i++)if(chosen[i])picked.put(ids.get(i),groups.get(ids.get(i)));
                    if(picked.isEmpty()||picked.size()>ResearchQueue.BATCH_SIZE){error("Bitte 1 bis "+ResearchQueue.BATCH_SIZE+" Weine auswählen.");return;}
                    String prompt=PriceResearch.prompt(picked,ResearchQueue.BATCH_SIZE,priceFocus);
                    ((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Kellerklar Recherche",prompt));
                    select.dismiss();
                    new AlertDialog.Builder(this).setTitle("Rechercheauftrag kopiert")
                        .setMessage("Teile den Auftrag mit ChatGPT oder füge ihn dort ein. Danach kopierst du das Ergebnis oder öffnest die JSON-Datei direkt mit Kellerklar. Kein Backup nötig. Die Reihenfolge wird erst nach deiner bestätigten Übernahme fortgesetzt.")
                        .setNegativeButton("Schliessen",null).setPositiveButton("Teilen",(dd,ww)->{
                            Intent share=new Intent(Intent.ACTION_SEND);share.setType("text/plain");share.putExtra(Intent.EXTRA_TEXT,prompt);
                            startActivity(Intent.createChooser(share,"Rechercheauftrag teilen"));
                        }).show();
                }catch(Exception e){error(e.getMessage());}
            }));select.show();
        }catch(Exception e){error(e.getMessage());}
    }
    private void pickResearchFile(String cellar){
        try{
            researchImportCellar=cellar;researchImportPending=true;
            Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT);pick.addCategory(Intent.CATEGORY_OPENABLE);pick.setType("*/*");
            startActivityForResult(pick,RESEARCH_IMPORT);
        }catch(Exception e){researchImportPending=false;error("Dateiauswahl nicht verfügbar. Nutze die Zwischenablage.");}
    }
    private void readResearchFile(Uri uri,String cellar){
        ProgressDialog progress=new ProgressDialog(this);progress.setMessage("Recherchedatei lesen …");progress.setCancelable(false);progress.show();
        new Thread(()->{
            String text=null,problem=null;
            try(InputStream in=getContentResolver().openInputStream(uri)){
                if(in==null)throw new IOException("Datei nicht lesbar.");
                try(Reader reader=new InputStreamReader(in,StandardCharsets.UTF_8)){
                    StringBuilder contents=new StringBuilder();char[] buffer=new char[4096];int n;
                    while((n=reader.read(buffer))!=-1){if(contents.length()+n>PriceResearch.MAX_IMPORT_CHARS)throw new IOException("Recherchedatei zu gross (max. 4 Mio. Zeichen). Kein vollständiges Backup wählen.");contents.append(buffer,0,n);}
                    text=contents.toString();
                }
            }catch(Exception e){problem=e.getMessage();}
            final String raw=text,failure=problem;
            runOnUiThread(()->{if(isFinishing()||isDestroyed())return;progress.dismiss();if(raw==null){error(failure);return;}try{reviewResearchText(raw,cellar);}catch(Exception e){error(e.getMessage());}});
        },"research-file-import").start();
    }
    private void importResearch(String cellar){
        EditText input=new EditText(this);input.setMinLines(5);input.setHint("JSON-Antwort von ChatGPT einfügen");input.setGravity(android.view.Gravity.TOP);
        input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        android.content.ClipboardManager clip=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
        if(clip!=null&&clip.hasPrimaryClip()){
            ClipData data=clip.getPrimaryClip();if(data!=null&&data.getItemCount()>0){CharSequence c=data.getItemAt(0).getText();if(c!=null&&c.length()<=PriceResearch.MAX_IMPORT_CHARS&&c.toString().contains("kellerklar-price-research"))input.setText(c);}
        }
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Weinrecherche importieren").setView(input)
            .setNegativeButton("Abbrechen",null).setPositiveButton("Prüfen",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{
                String raw=val(input);
                reviewResearchText(raw,cellar);dialog.dismiss();
            }catch(Exception e){error(e.getMessage());}
        }));dialog.show();
    }
    private void reviewResearchText(String raw,String cellar)throws Exception{
        PriceResearch.ImportTarget target=PriceResearch.resolveImportTarget(raw,db.list(),cellar);
        reviewResearch(target.batch,target.cellar,raw);
    }
    private void selectResearchScope(String raw,AlertDialog preview){
        ArrayList<String> choices=new ArrayList<>(cellarNames());choices.add("Alle Keller");
        new AlertDialog.Builder(this).setTitle("Importziel wählen").setItems(choices.toArray(new String[0]),(d,i)->{
            try{
                String scope=i==choices.size()-1?null:choices.get(i);
                PriceResearch.Batch next=PriceResearch.parseBatch(raw,PriceResearch.groups(db.list(),scope,false));
                preview.dismiss();reviewResearch(next,scope,raw);
            }catch(Exception e){error(e.getMessage());}
        }).setNegativeButton("Abbrechen",null).show();
    }
    private void reviewResearch(PriceResearch.Batch batch,String cellar,String raw){
        List<PriceResearch.Proposal> proposals=batch.proposals;List<List<Bottle>> noResults=batch.noResults;
        boolean[] selected=new boolean[proposals.size()+noResults.size()];
        int[] changes=new int[proposals.size()];boolean[] prices=new boolean[proposals.size()],critics=new boolean[proposals.size()],windows=new boolean[proposals.size()];
        try{
            for(int i=0;i<proposals.size();i++){
                PriceResearch.Proposal p=proposals.get(i);prices[i]=p.value.marketLowCents!=null||p.value.marketValueCents!=null;
                critics[i]=!"[]".equals(p.value.criticReviews);windows[i]=p.value.drinkFrom!=null;
                for(Bottle b:p.group)if(PriceResearch.changes(b,p.value).any())changes[i]++;
                selected[i]=changes[i]>0; // Already imported results are not selected again.
            }
        }catch(Exception e){error("Vorschau konnte nicht erstellt werden: "+e.getMessage());return;}
        LinearLayout body=vertical();body.setPadding(dp(18),dp(8),dp(18),dp(16));ScrollView scroll=new ScrollView(this);scroll.addView(body);
        TextView scope=label("Importziel: "+(cellar==null?"Alle Keller":cellar),14,INK,true);body.addView(scope);gap(body,8);
        LinearLayout hero=vertical();hero.setPadding(dp(14),dp(14),dp(14),dp(14));hero.setBackground(rounded(HERO,16));body.addView(hero);
        TextView headline=label("",29,WINE,true),sub=label("",14,INK,false);
        hero.addView(headline);gap(hero,5);hero.addView(sub);gap(hero,10);
        TextView coverageText=label("",13,MUTED,true);hero.addView(coverageText);gap(body,12);
        TextView warning=label(batch.unmatched+" von "+batch.total+" Dateipositionen stimmen nicht mit dem gewählten Bestand überein. Sie werden nicht importiert.",13,SOON,true);
        if(batch.unmatched>0)body.addView(warning);
        int already=0;for(int change:changes)if(change==0)already++;
        if(already>0){gap(body,6);body.addView(label(already+" Positionen bereits aktuell oder durch Bestandsschutz unverändert.",12,MUTED,false));}
        if(!noResults.isEmpty()){gap(body,6);body.addView(label(noResults.size()+" Positionen ohne Treffer. Nur über «Details» zur Rückstellung auswählen.",12,MUTED,false));}
        gap(body,8);
        body.addView(label("Notizen, Lagerort, Fotos, Kaufpreise und bestehende Trinkfenster bleiben erhalten. Neuere Marktwerte werden nicht durch ältere ersetzt; Preise aus Einzelreferenzen ersetzen keine bestehende Schätzung.",13,MUTED,false));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Recherche übernehmen").setView(scroll)
            .setNegativeButton("Schliessen",null).setPositiveButton("Übernehmen",null).create();
        addButton(body,"Details & Auswahl",false,()->showResearchSelection(batch,selected,()->{
            refreshResearchPreview(dialog,headline,sub,coverageText,proposals,selected,changes,prices,critics,windows);
        }));
        addButton(body,"Keller wechseln",false,()->selectResearchScope(raw,dialog));
        dialog.setOnShowListener(d->{
            refreshResearchPreview(dialog,headline,sub,coverageText,proposals,selected,changes,prices,critics,windows);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                try{
                    ArrayList<List<Bottle>> groups=new ArrayList<>(),finished=new ArrayList<>();ArrayList<Bottle> values=new ArrayList<>();
                    int unchanged=0,matched=0;
                    for(int i=0;i<proposals.size();i++)if(selected[i]){PriceResearch.Proposal p=proposals.get(i);groups.add(p.group);finished.add(p.group);values.add(p.value);matched+=p.group.size();}
                    for(int i=0;i<noResults.size();i++)if(selected[proposals.size()+i])finished.add(noResults.get(i));
                    if(finished.isEmpty())return;
                    int changed=groups.isEmpty()?0:db.updateResearch(groups,values);unchanged=matched-changed;
                    long now=System.currentTimeMillis();android.content.SharedPreferences.Editor attempts=researchPrefs().edit();
                    for(List<Bottle> group:finished)for(Bottle b:group)attempts.putLong(batch.priceFocus?ResearchQueue.priceAttemptKey(b):ResearchQueue.attemptKey(b),now);
                    attempts.apply();dialog.dismiss();home();
                    String result=groups.size()+" Weinpositionen · "+changed+" Flaschen aktualisiert"+(unchanged>0?" · "+unchanged+" unverändert":"");
                    if(finished.size()>groups.size())result+=" · "+(finished.size()-groups.size())+" ohne Treffer zurückgestellt";
                    if(batch.unmatched>0)result+=" · "+batch.unmatched+" nicht zugeordnet";
                    new AlertDialog.Builder(this).setTitle("Import abgeschlossen").setMessage(result)
                        .setPositiveButton("Fertig",null).setNeutralButton("Rechercheübersicht",(dd,ww)->researchActions(cellar)).show();
                }catch(Exception e){error(e.getMessage());}
            });
        });dialog.show();
    }
    private void refreshResearchPreview(AlertDialog dialog,TextView headline,TextView sub,TextView coverage,
                                        List<PriceResearch.Proposal> proposals,boolean[] selected,int[] changes,boolean[] prices,boolean[] critics,boolean[] windows){
        int identities=0,bottles=0,updated=0,price=0,critic=0,window=0,deferred=0;
        for(int i=0;i<proposals.size();i++)if(selected[i]){
            identities++;bottles+=proposals.get(i).group.size();updated+=changes[i];if(prices[i])price++;if(critics[i])critic++;if(windows[i])window++;
        }
        for(int i=proposals.size();i<selected.length;i++)if(selected[i])deferred++;
        headline.setText(updated+" "+(updated==1?"Flasche":"Flaschen")+" aktualisieren");
        sub.setText(identities+" ausgewählte Weinpositionen · "+bottles+" passende Flaschen"+(deferred>0?" · "+deferred+" zurückstellen":""));
        coverage.setText(price+" mit Preis · "+critic+" mit Kritik · "+window+" mit Trinkfenster");
        Button confirm=dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        confirm.setText(updated>0?"Jetzt übernehmen":deferred>0?"Zurückstellen":identities>0?"Recherche bestätigen":"Keine Änderungen");
        confirm.setEnabled(identities+deferred>0);
    }
    private void showResearchSelection(PriceResearch.Batch batch,boolean[] selected,Runnable refresh){
        String[] labels=new String[selected.length];boolean[] staged=selected.clone();
        for(int i=0;i<batch.proposals.size();i++)labels[i]=batch.proposals.get(i).title();
        for(int i=0;i<batch.noResults.size();i++){Bottle b=batch.noResults.get(i).get(0);labels[batch.proposals.size()+i]=b.name+" · "+b.producer+" · "+b.vintage+" — keine Treffer";}
        AlertDialog details=new AlertDialog.Builder(this).setTitle("Belege und Auswahl")
            .setMultiChoiceItems(labels,staged,(d,i,on)->staged[i]=on)
            .setNegativeButton("Abbrechen",null).setNeutralButton("Alle / keine",null).setPositiveButton("Auswahl speichern",(d,i)->{
                System.arraycopy(staged,0,selected,0,selected.length);refresh.run();
            }).create();
        details.setOnShowListener(d->details.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{
            boolean all=true;for(int i=0;i<batch.proposals.size();i++)all&=staged[i];
            for(int i=0;i<batch.proposals.size();i++){staged[i]=!all;details.getListView().setItemChecked(i,!all);}
        }));details.show();
    }
    private String filterValue(Bottle b,int i) {
        switch(i) {
            case 0:return b.country;
            case 1:return b.region;
            case 2:return Bottle.displayWineType(b.wineType);
            case 3:return b.grapes;
            case 4:return b.rack;
            case 5:return str(b.vintage);
            case 6:return b.slot;
            case 7:return b.producer;
            case 8:return DashboardStats.priceStatus(b);
            case 9:return b.wineType.isEmpty()||b.country.isEmpty()||b.grapes.isEmpty()?"Fehlende Angaben":"Grunddaten vorhanden";
            case 10:return b.purchaseSource;
            default:return "";
        }
    }
    private static final String FILTER_SEPARATOR="\u001e";
    private boolean filterMatches(Bottle b,int i){return filterMatches(b,i,filters[i]);}
    private boolean filterMatches(Bottle b,int i,String selected){
        if(selected==null)return true;
        if(i==5&&selected.startsWith("range:")){
            String[] years=selected.substring(6).split(":",-1);
            if(b.vintage==null||years.length!=2)return false;
            return (years[0].isEmpty()||b.vintage>=Integer.parseInt(years[0]))&&(years[1].isEmpty()||b.vintage<=Integer.parseInt(years[1]));
        }
        for(String option:selected.split(FILTER_SEPARATOR,-1))if(i==8&&"Ohne Marktwert".equals(option)?b.marketValueCents==null:i==3?GrapeCatalog.matches(b.grapes,option):i==2?Bottle.matchesWineType(b.wineType,option):Bottle.matchesValue(filterValue(b,i),option))return true;
        return false;
    }
    private String filterDisplay(String selected){
        if(selected==null)return "Alle";
        if(selected.startsWith("range:")){String[] years=selected.substring(6).split(":",-1);return (years[0].isEmpty()?"ab offen":years[0])+" – "+(years[1].isEmpty()?"offen":years[1]);}
        ArrayList<String> display=new ArrayList<>();for(String value:selected.split(FILTER_SEPARATOR,-1))display.add(value.isEmpty()?"Nicht erfasst":value);
        return android.text.TextUtils.join(", ",display);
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
        String[] draft=filters.clone();final int[] maturity={maturityFilter};
        ScrollView scroll=new ScrollView(this);LinearLayout body=vertical();body.setPadding(dp(16),dp(6),dp(16),dp(10));scroll.addView(body);
        TextView count=label("",15,WINE,true);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Filter").setView(scroll)
            .setNegativeButton("Abbrechen",null).setNeutralButton("Zurücksetzen",null).setPositiveButton("Anzeigen",null).create();
        Runnable refreshCount=()->{
            int n=0;for(Bottle b:bottles)if(b.consumed==history&&inCellar(b)&&b.matchesSearch(query)&&(history||b.matchesMaturity(maturity[0],Calendar.getInstance().get(Calendar.YEAR)))){
                boolean match=true;for(int i=0;i<draft.length;i++)if(!filterMatches(b,i,draft[i])){match=false;break;}if(match)n++;
            }
            count.setText(n+" passende Flaschen");if(dialog.isShowing())dialog.getButton(-1).setText(n+" anzeigen");
        };
        Runnable[] render=new Runnable[1];render[0]=()->{
            body.removeAllViews();body.addView(count);gap(body,6);
            int[] order={2,0,1,3,5,7,4,6,10,8,9};
            for(int field:order){
                if(field==5){
                    addButton(body,"Jahrgang: "+filterDisplay(draft[field]),false,()->{
                        LinearLayout range=vertical();range.setPadding(dp(16),dp(6),dp(16),dp(12));
                        String[] existing=draft[field]!=null&&draft[field].startsWith("range:")?draft[field].substring(6).split(":",-1):new String[]{"",""};
                        EditText low=proposal(range,"Von",existing[0]),high=proposal(range,"Bis",existing[1]);low.setInputType(InputType.TYPE_CLASS_NUMBER);high.setInputType(InputType.TYPE_CLASS_NUMBER);
                        AlertDialog pick=new AlertDialog.Builder(this).setTitle("Jahrgangsbereich").setView(range).setNeutralButton("Alle",(d,w)->{draft[field]=null;render[0].run();}).setNegativeButton("Abbrechen",null).setPositiveButton("Übernehmen",null).create();
                        pick.setOnShowListener(d->pick.getButton(-1).setOnClickListener(v->{try{
                            Integer x=Bottle.year(val(low)),y=Bottle.year(val(high));if(x!=null&&y!=null&&x>y)throw new IllegalArgumentException("Der erste Jahrgang muss vor dem letzten liegen.");
                            draft[field]=x==null&&y==null?null:"range:"+str(x)+":"+str(y);pick.dismiss();render[0].run();
                        }catch(Exception e){error(e.getMessage());}}));pick.show();
                    });continue;
                }
                addButton(body,filterNames[field]+": "+filterDisplay(draft[field]),false,()->{
                    TreeSet<String> available=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
                    for(Bottle b:bottles)if(b.consumed==history&&inCellar(b)&&(field!=1||filterMatches(b,0,draft[0]))&&(field!=6||filterMatches(b,4,draft[4]))){
                        if(field==3){List<String> grapes=GrapeCatalog.varieties(b.grapes);if(grapes.isEmpty())available.add("");else available.addAll(grapes);}
                        else available.add(filterValue(b,field));
                    }
                    if(draft[field]!=null)available.addAll(Arrays.asList(draft[field].split(FILTER_SEPARATOR,-1)));
                    ArrayList<String> data=new ArrayList<>(available),display=new ArrayList<>();
                    for(String option:data)display.add(option.isEmpty()?"Nicht erfasst":option);
                    boolean single=field==4||field==6;
                    if(single){display.add(0,"Alle");new AlertDialog.Builder(this).setTitle(filterNames[field]).setItems(display.toArray(new String[0]),(d,w)->{
                        draft[field]=w==0?null:data.get(w-1);if(field==4)draft[6]=null;render[0].run();
                    }).setNegativeButton("Abbrechen",null).show();return;}
                    boolean[] checked=new boolean[data.size()];List<String> chosen=draft[field]==null?Collections.emptyList():Arrays.asList(draft[field].split(FILTER_SEPARATOR,-1));
                    for(int i=0;i<data.size();i++)checked[i]=chosen.contains(data.get(i));
                    new AlertDialog.Builder(this).setTitle(filterNames[field]).setMultiChoiceItems(display.toArray(new String[0]),checked,(d,w,on)->checked[w]=on)
                        .setNeutralButton("Alle",(d,w)->{draft[field]=null;if(field==0)draft[1]=null;render[0].run();})
                        .setNegativeButton("Abbrechen",null).setPositiveButton("Übernehmen",(d,w)->{
                            ArrayList<String> selected=new ArrayList<>();for(int i=0;i<checked.length;i++)if(checked[i])selected.add(data.get(i));
                            draft[field]=selected.isEmpty()?null:android.text.TextUtils.join(FILTER_SEPARATOR,selected);
                            if(field==0)draft[1]=null;render[0].run();
                        }).show();
                });
            }
            if(!history)addButton(body,"Trinkreife: "+Bottle.MATURITY_FILTERS[maturity[0]],false,()->new AlertDialog.Builder(this).setTitle("Trinkreife")
                .setSingleChoiceItems(Bottle.MATURITY_FILTERS,maturity[0],(d,w)->{maturity[0]=w;d.dismiss();render[0].run();}).setNegativeButton("Abbrechen",null).show());
            refreshCount.run();
        };render[0].run();
        dialog.setOnShowListener(d->{
            dialog.getButton(-3).setOnClickListener(v->{Arrays.fill(draft,null);maturity[0]=0;render[0].run();});
            dialog.getButton(-1).setOnClickListener(v->{filters=draft;maturityFilter=maturity[0];dialog.dismiss();resetResults();});refreshCount.run();
        });dialog.show();
    }
    private static final class LabelThumb {
        final long id;final ImageView image;final View empty;
        LabelThumb(long id,ImageView image,View empty){this.id=id;this.image=image;this.empty=empty;}
        void display(Bitmap bitmap){image.setImageBitmap(bitmap);empty.setVisibility(bitmap==null?View.VISIBLE:View.GONE);}
    }
    private void cancelThumbnails(boolean clear){
        thumbnailGeneration++;
        if(thumbnailJob!=null){thumbnailJob.cancel(true);thumbnailJob=null;}
        if(clear){thumbnailCache.evictAll();thumbnailMissing.clear();}
    }
    private void loadThumbnails(List<LabelThumb> pending){
        if(pending.isEmpty()||thumbnailWorker.isShutdown())return;
        final int generation=thumbnailGeneration;
        thumbnailJob=thumbnailWorker.submit(()->{
            try(CellarDb reader=new CellarDb(getApplicationContext())){
                for(LabelThumb thumb:pending){
                    if(Thread.currentThread().isInterrupted()||thumbnailGeneration!=generation)return;
                    byte[] data=reader.photo(thumb.id);Bitmap bitmap=null;
                    if(data!=null){
                        BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=4;
                        bitmap=BitmapFactory.decodeByteArray(data,0,data.length,options);
                    }
                    final Bitmap decoded=bitmap;
                    runOnUiThread(()->{
                        if(generation!=thumbnailGeneration||isDestroyed()){if(decoded!=null)decoded.recycle();return;}
                        if(decoded==null)thumbnailMissing.add(thumb.id);else thumbnailCache.put(thumb.id,decoded);
                        thumb.display(decoded);
                    });
                }
            }catch(Exception ignored){/* text and location remain usable */}
        });
    }
    private FrameLayout labelTile(Bottle b,List<LabelThumb> pending){
        FrameLayout tile=new FrameLayout(this);tile.setBackground(rounded(0xffefe7e3,8));tile.setClipToOutline(true);
        View empty=navIcon(1,MUTED);empty.setContentDescription("Kein Etikettenfoto");
        FrameLayout.LayoutParams bottleMark=new FrameLayout.LayoutParams(dp(30),dp(36),Gravity.CENTER);
        tile.addView(empty,bottleMark);
        ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setContentDescription("Etikett: "+b.name);
        tile.addView(image,new FrameLayout.LayoutParams(-1,-1));
        LabelThumb thumb=new LabelThumb(b.id,image,empty);
        Bitmap cached=thumbnailCache.get(b.id);
        if(cached!=null)thumb.display(cached);else if(!thumbnailMissing.contains(b.id))pending.add(thumb);
        return tile;
    }
    private void showResults() {
        cancelThumbnails(false);list.removeAllViews();
        ArrayList<LabelThumb> pending=new ArrayList<>();
        int now=Calendar.getInstance().get(Calendar.YEAR);
        List<Bottle> matches=new ArrayList<>();
        for(Bottle b:bottles) {
            if(b.consumed!=history||!inCellar(b)||!b.matchesSearch(query)||(!history&&!b.matchesMaturity(maturityFilter,now)))continue;
            boolean ok=true;
            for(int i=0;i<filters.length;i++) if(!filterMatches(b,i)){ok=false;break;}
            if(ok)matches.add(b);
        }
        Comparator<Bottle> byName=Comparator.comparing(b->Bottle.normalize(b.name));
        Comparator<Bottle> order=byName;
        switch(sortOrder) {
            case 1:order=Comparator.<Bottle>comparingInt(b->b.drinkingPriority(now)).thenComparingInt(b->b.drinkUntil==null?Integer.MAX_VALUE:b.drinkUntil);break;
            case 2:order=Comparator.comparingInt(b->b.vintage==null?Integer.MAX_VALUE:b.vintage);break;
            case 3:order=Comparator.<Bottle,String>comparing(b->Bottle.normalize(b.country)).thenComparing(b->Bottle.normalize(b.region));break;
            case 4:order=Comparator.comparing(b->Bottle.normalize(b.producer));break;
            case 5:order=Comparator.<Bottle,String>comparing(b->Bottle.normalize(b.cellar)).thenComparing(b->Bottle.normalize(b.rack)).thenComparing(b->Bottle.normalize(b.slot));break;
            case 6:order=Comparator.comparing((Bottle b)->b.removedOn,Comparator.reverseOrder());break;
        }
        matches.sort(order.thenComparing(byName).thenComparingLong(b->b.id));
        filterButton.setText("Filter"+(activeFilters()==0?"":" ("+activeFilters()+")"));renderActiveFilters();
        int found=matches.size();
        boolean combined=!history&&uiPrefs().getBoolean("groupWines:"+scopeKey(),true);
        List<List<Bottle>> groupedCards=InventoryGroups.cards(matches,combined);
        final List<List<Bottle>> cards=MarketRanking.isMarket(sortOrder)?MarketRanking.sorted(groupedCards,sortOrder,now,b->CriticReviews.averageHundred(b.criticReviews)):groupedCards;
        if(sortButton!=null){sortButton.setText(MarketRanking.shortLabel(sortOrder)+" ▾");sortButton.setContentDescription("Sortieren: "+MarketRanking.LABELS[MarketRanking.clamp(sortOrder)]);}
        bulkCards=cards;bulkChecks.clear();bulkHighlights.clear();
        HashSet<Long> availablePhotos=db.photoIds();
        LinearLayout resultsHeader=horizontal();resultsHeader.setGravity(android.view.Gravity.CENTER_VERTICAL);
        LinearLayout count=vertical();count.addView(label(cards.size()+" "+(combined?(cards.size()==1?"Wein":"Weine"):(cards.size()==1?"Eintrag":"Einträge")),17,INK,true));
        count.addView(label(found+" "+(found==1?"Flasche":"Flaschen"),12,MUTED,false));
        resultsHeader.addView(count,new LinearLayout.LayoutParams(0,-2,1.15f));
        boolean gallery=uiPrefs().getBoolean("gallery:"+scopeKey(),false);
        if(found>0&&!bulkMode){
            Button display=button(gallery?"Galerie ▾":"Liste ▾",false,this::inventoryViewMenu);display.setTextSize(13);display.setPadding(dp(4),0,dp(4),0);
            LinearLayout.LayoutParams viewParams=new LinearLayout.LayoutParams(0,dp(48),.9f);viewParams.setMarginEnd(dp(6));resultsHeader.addView(display,viewParams);
            Button select=button("Auswählen",false,()->selectBulk(cards,null));select.setTextSize(13);select.setPadding(dp(4),0,dp(4),0);resultsHeader.addView(select,new LinearLayout.LayoutParams(0,dp(48),.9f));
        }
        gap(list,4);list.addView(resultsHeader);gap(list,5);
        if(MarketRanking.isMarket(sortOrder)){
            String note=sortOrder==MarketRanking.POTENTIAL?"Marktpotenzial: Indikator, keine Preisprognose  ⓘ":"Fehlende Preisangaben zuletzt";
            TextView explain=label(note,12,MUTED,false);
            if(sortOrder==MarketRanking.POTENTIAL){explain.setFocusable(true);explain.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Marktpotenzial").setMessage(MarketRanking.EXPLANATION).setPositiveButton("OK",null).show());}
            list.addView(explain);gap(list,5);
        }
        gap(list,4);
        if(!bulkMode&&!history&&selectedCellar!=null&&filters[4]!=null&&filters[6]!=null&&!filters[4].isEmpty()&&!filters[6].isEmpty()){
            try{
                final String currentCellar=selectedCellar,currentRack=filters[4],currentSlot=filters[6];
                List<Long> allInBin=StorageAreas.binBottleIds(currentCellar,currentRack,currentSlot,bottles);
                if(!allInBin.isEmpty()){
                    addButton(list,"Alle "+allInBin.size()+" Flaschen im Fach verschieben",false,()->moveBinDialog(currentCellar,currentRack,currentSlot));gap(list,8);
                    addButton(list,"Bereits erfasste Flaschen hinzufügen",false,()->selectExistingForTarget(currentCellar,currentRack,currentSlot,true,()->showLocationStock(currentCellar,currentRack,currentSlot)));gap(list,8);
                }
            }catch(IllegalArgumentException ignored){/* a single-place bin has no bulk move */}
        }

        if(gallery)renderGallery(cards,pending,now,availablePhotos);
        else for(int i=0;i<Math.min(cards.size(),visibleLimit);i++) {
            List<Bottle> group=cards.get(i);Bottle b=group.get(0);
            LinearLayout card=vertical();card.setPadding(dp(11),dp(10),dp(9),dp(10));card.setBackground(surface(WHITE,16,LINE));
            LinearLayout content=horizontal();content.setGravity(android.view.Gravity.CENTER_VERTICAL);
            FrameLayout photo=labelTile(photoBottle(group,availablePhotos),pending);
            LinearLayout.LayoutParams thumbParams=new LinearLayout.LayoutParams(dp(58),dp(80));thumbParams.setMarginEnd(dp(10));content.addView(photo,thumbParams);
            LinearLayout info=vertical();
            LinearLayout nameRow=horizontal();nameRow.setGravity(Gravity.CENTER_VERTICAL);
            TextView name=label(b.name+(b.vintage==null?"":" · "+b.vintage),16,INK,true);
            name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);nameRow.addView(name,new LinearLayout.LayoutParams(0,-2,1));
            TextView quantity=label(group.size()+"×",12,WINE,true);quantity.setGravity(Gravity.CENTER);quantity.setPadding(dp(6),dp(4),dp(6),dp(4));quantity.setBackground(rounded(SOFT,8));
            LinearLayout.LayoutParams quantityParams=new LinearLayout.LayoutParams(-2,-2);quantityParams.setMarginStart(dp(4));nameRow.addView(quantity,quantityParams);info.addView(nameRow);
            String origin=b.country+(b.country.isEmpty()||b.region.isEmpty()?"":" · ")+b.region;
            if(showWineField("origin")){if(!b.producer.isEmpty())info.addView(singleLine(b.producer,13,MUTED,true));
            if(!origin.isEmpty())info.addView(singleLine(origin,12,MUTED,false));}
            String loc=groupLocation(group,selectedCellar==null);
            TextView location=label(loc,13,WINE,true);location.setMaxLines(2);location.setEllipsize(android.text.TextUtils.TruncateAt.END);if(showWineField("location"))info.addView(location);
            if(!history&&showWineField("maturity")){
                LinearLayout status=horizontal();status.setGravity(Gravity.CENTER_VERTICAL);status.addView(colorDot(rackWineColor(b)),new LinearLayout.LayoutParams(dp(9),dp(9)));
                TextView type=singleLine(rackType(b),11,MUTED,true);LinearLayout.LayoutParams typeParams=new LinearLayout.LayoutParams(-2,-2);typeParams.setMarginStart(dp(4));status.addView(type,typeParams);
                TextView maturity=singleLine(" · "+groupMaturity(group,now),11,groupMaturityColor(group,now),false);status.addView(maturity,new LinearLayout.LayoutParams(0,-2,1));info.addView(status);
            }
            if(MarketRanking.isMarket(sortOrder))info.addView(label(marketMetric(group,sortOrder,now),13,WINE,true));
            String insight=inventoryResearchBrief(group,now);
            if(showWineField("research")&&!insight.isEmpty()){TextView researchLine=label(insight,12,WINE,true);researchLine.setMaxLines(2);researchLine.setEllipsize(android.text.TextUtils.TruncateAt.END);info.addView(researchLine);}
            content.addView(info,new LinearLayout.LayoutParams(0,-2,1));
            if(bulkMode){
                content.addView(bulkCheck(group,card),new LinearLayout.LayoutParams(dp(40),dp(48)));
            }else{
                Button more=button("⋯",false,()->cardActions(group));more.setTextSize(21);more.setPadding(0,0,0,0);
                more.setBackground(ripple(WHITE,12,WHITE));more.setContentDescription("Aktionen für "+b.name);
                content.addView(more,new LinearLayout.LayoutParams(dp(48),dp(48)));
            }
            card.addView(content);
            if(!history&&!bulkMode){location.setOnClickListener(v->chooseBottle(group,"Flasche im Regal finden",this::findBottleInRack));location.setContentDescription("Lagerorte anzeigen: "+loc);}
            content.setFocusable(true);if(!bulkMode)content.setBackground(ripple(WHITE,12,WHITE));content.setContentDescription(b.name+(bulkMode?", Auswahl ändern":", Details öffnen"));
            content.setOnClickListener(v->{if(bulkMode)toggleBulk(group);else galleryDetails(group);});
            content.setOnLongClickListener(v->{if(bulkMode)toggleBulk(group);else selectBulk(cards,group);return true;});
            list.addView(card,new LinearLayout.LayoutParams(-1,-2));gap(list,6);
        }
        updateBulkBar();loadThumbnails(pending);
        if(cards.size()>visibleLimit)addButton(list,"Weitere "+Math.min(PAGE_SIZE,cards.size()-visibleLimit)+" Einträge anzeigen",false,()->{visibleLimit+=PAGE_SIZE;showResults();});
        if(found==0){
            gap(list,16);LinearLayout empty=dashboardCard(list);
            boolean unfiltered=query.trim().isEmpty()&&activeFilters()==0;
            empty.addView(label(unfiltered?(history?"Noch keine Entnahmen":"Noch keine Weine"):"Keine passenden Flaschen",18,INK,true));gap(empty,5);
            if(!unfiltered){empty.addView(label("Passe die Suche oder Filter an.",14,MUTED,false));addButton(empty,"Suche und Filter zurücksetzen",true,()->{Arrays.fill(filters,null);maturityFilter=0;query="";search.setText("");cancelSearch();resetResults();});}
            else if(!history)addButton(empty,"Erste Flasche erfassen",true,this::intakeMenu);
        }
    }
    private void renderGallery(List<List<Bottle>> cards,List<LabelThumb> pending,int year,HashSet<Long> availablePhotos){
        for(int i=0;i<Math.min(cards.size(),visibleLimit);i+=2){
            LinearLayout row=horizontal();
            for(int col=0;col<2;col++){
                int index=i+col;
                if(index>=Math.min(cards.size(),visibleLimit)){row.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));break;}
                List<Bottle> group=cards.get(index);Bottle b=group.get(0);
                LinearLayout tile=vertical();tile.setPadding(dp(9),dp(9),dp(9),dp(9));tile.setBackground(surface(WHITE,14,LINE));
                if(bulkMode){
                    LinearLayout selection=horizontal();selection.setGravity(Gravity.END);
                    selection.addView(bulkCheck(group,tile),new LinearLayout.LayoutParams(dp(40),dp(40)));tile.addView(selection);
                }
                tile.addView(labelTile(photoBottle(group,availablePhotos),pending),new LinearLayout.LayoutParams(-1,dp(128)));gap(tile,5);
                TextView title=label(b.name,14,INK,true);title.setLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);tile.addView(title);
                tile.addView(label((b.vintage==null?"NV":b.vintage)+" · "+group.size()+" Fl.",13,WINE,true));
                TextView producer=label(b.producer.isEmpty()?"Produzent unbekannt":b.producer,12,MUTED,false);producer.setSingleLine(true);producer.setEllipsize(android.text.TextUtils.TruncateAt.END);if(showWineField("origin"))tile.addView(producer);
                TextView location=label(groupLocation(group,selectedCellar==null),11,MUTED,false);location.setSingleLine(true);location.setEllipsize(android.text.TextUtils.TruncateAt.END);if(showWineField("location"))tile.addView(location);
                if(!history&&showWineField("maturity")){TextView priority=label(groupMaturity(group,year),11,groupMaturityColor(group,year),true);priority.setSingleLine(true);priority.setEllipsize(android.text.TextUtils.TruncateAt.END);tile.addView(priority);}
                if(MarketRanking.isMarket(sortOrder))tile.addView(label(marketMetric(group,sortOrder,year),12,WINE,true));
                String insight=inventoryResearchBrief(group,year);if(showWineField("research")&&!insight.isEmpty())tile.addView(singleLine(insight,11,WINE,true));
                tile.setFocusable(true);tile.setContentDescription(b.name+" "+(b.vintage==null?"NV":b.vintage)+(bulkMode?", Auswahl ändern":", Details öffnen"));
                tile.setOnClickListener(v->{if(bulkMode)toggleBulk(group);else galleryDetails(group);});
                tile.setOnLongClickListener(v->{if(bulkMode)toggleBulk(group);else selectBulk(cards,group);return true;});
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);if(col==0)lp.setMarginEnd(dp(6));row.addView(tile,lp);
            }
            list.addView(row);gap(list,6);
        }
    }
    private void inventoryViewMenu(){
        boolean gallery=uiPrefs().getBoolean("gallery:"+scopeKey(),false);
        new AlertDialog.Builder(this).setTitle("Darstellung der Weine")
            .setSingleChoiceItems(new String[]{"Liste","Galerie","Angezeigte Daten & Gruppierung"},gallery?1:0,(dialog,choice)->{
                dialog.dismiss();
                if(choice==2){inventoryDisplayMenu();return;}
                uiPrefs().edit().putBoolean("gallery:"+scopeKey(),choice==1).apply();showResults();
            }).setNegativeButton("Schliessen",null).show();
    }
    private boolean showWineField(String field){return uiPrefs().getBoolean("wineCard:"+scopeKey()+":"+field,true);}
    private void inventoryDisplayMenu(){
        String[] names={"Gleiche Weine zusammenfassen","Produzent und Herkunft","Lagerort","Trinkreife","Kritikerbewertungen und Marktwert"};
        String[] keys={"","origin","location","maturity","research"};
        boolean[] picked={uiPrefs().getBoolean("groupWines:"+scopeKey(),true),showWineField(keys[1]),showWineField(keys[2]),showWineField(keys[3]),showWineField(keys[4])};
        new AlertDialog.Builder(this).setTitle("Weinkarten personalisieren").setMultiChoiceItems(names,picked,(d,i,on)->picked[i]=on)
            .setNegativeButton("Abbrechen",null).setPositiveButton("Übernehmen",(d,w)->{
                android.content.SharedPreferences.Editor editor=uiPrefs().edit().putBoolean("groupWines:"+scopeKey(),picked[0]);
                for(int i=1;i<keys.length;i++)editor.putBoolean("wineCard:"+scopeKey()+":"+keys[i],picked[i]);
                editor.apply();resetResults();
            }).show();
    }
    private Bottle photoBottle(List<Bottle> group,HashSet<Long> available){
        for(Bottle b:group)if(available.contains(b.id))return b;
        return group.get(0);
    }
    private String bottleLocation(Bottle b,boolean cellar){
        return (cellar?b.cellar+" · ":"")+(b.rack.isEmpty()?"Ohne Lagerplatz":b.rack+(b.slot.isEmpty()?"":" / "+b.slot)+(b.sharedSlot?" · Grossfach":""));
    }
    private String groupLocation(List<Bottle> group,boolean cellar){
        int places=InventoryGroups.locations(group).size();
        return places==1?bottleLocation(group.get(0),cellar):places+" Lagerorte";
    }
    private String groupMaturity(List<Bottle> group,int year){
        Bottle b=group.get(0);
        if(!InventoryGroups.sameDrinkingWindow(group))return "Trinkreife je Flasche";
        return (b.drinkFrom==null||b.drinkUntil==null?"":b.drinkFrom+"–"+b.drinkUntil+" · ")+b.priorityLabel(year);
    }
    private int groupMaturityColor(List<Bottle> group,int year){
        return InventoryGroups.sameDrinkingWindow(group)?priorityColor(group.get(0),year):MUTED;
    }
    private String marketMetric(List<Bottle> group,int sort,int year){
        Double value=MarketRanking.metric(group,sort,year,b->CriticReviews.averageHundred(b.criticReviews));
        if(value==null)return "Nicht vollständig erfasst";
        switch(sort){
            case MarketRanking.BEST_PRICE_DESC:case MarketRanking.BEST_PRICE_ASC:
                String basis=group.stream().allMatch(b->b.marketValueCents!=null)?"Marktwert":group.stream().allMatch(b->b.marketValueCents==null)?"Preisreferenz":"gemischte Preisbasis";
                return DashboardStats.money(Math.round(value))+" / Fl. · "+basis;
            case MarketRanking.POTENTIAL:return Math.round(value)+"/100 · Indikator";
            case MarketRanking.CHANGE_PERCENT:return String.format(java.util.Locale.forLanguageTag("de-CH"),"%+.1f %%",value);
            case MarketRanking.CHANGE_CENTS:return (value>0?"+":"")+DashboardStats.money(Math.round(value))+" Differenz";
            case MarketRanking.TOTAL_DESC:return DashboardStats.money(Math.round(value))+" gesamt · geschätzt";
            case MarketRanking.PURCHASE_ASC:case MarketRanking.PURCHASE_DESC:return DashboardStats.money(Math.round(value))+" Kauf / Fl.";
            default:return DashboardStats.money(Math.round(value))+" / Fl. · geschätzt";
        }
    }
    private void marketDetails(LinearLayout body,List<Bottle> group,int year){
        gap(body,7);body.addView(label("Gesamtmarktwert: "+marketMetric(group,MarketRanking.TOTAL_DESC,year),13,INK,true));
        body.addView(label("Differenz zum Kauf: "+marketMetric(group,MarketRanking.CHANGE_CENTS,year)+" · "+marketMetric(group,MarketRanking.CHANGE_PERCENT,year),13,MUTED,false));
        body.addView(label("Marktpotenzial: "+marketMetric(group,MarketRanking.POTENTIAL,year),13,INK,true));
        TextView help=label("Grundlage des Indikators  ⓘ",12,MUTED,true);
        help.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Marktpotenzial").setMessage(MarketRanking.EXPLANATION).setPositiveButton("OK",null).show());body.addView(help);
    }
    private String inventoryResearchBrief(List<Bottle> group,int year){
        if((sortOrder==MarketRanking.BEST_PRICE_ASC||sortOrder==MarketRanking.BEST_PRICE_DESC||
            sortOrder==MarketRanking.MARKET_ASC||sortOrder==MarketRanking.MARKET_DESC)
            &&MarketRanking.metric(group,sortOrder,year,b->CriticReviews.averageHundred(b.criticReviews))!=null){
            // The ranking line already displays the relevant price. Do not repeat it in every card.
            return InventoryGroups.same(group,b->b.criticReviews)?CriticReviews.compactScore(group.get(0).criticReviews):
                "Bewertungen je Flasche";
        }
        return researchBrief(group);
    }
    private String researchBrief(List<Bottle> group){
        Bottle b=group.get(0);
        String value=InventoryGroups.same(group,x->x.marketValueCents)&&b.marketValueCents!=null?DashboardStats.money(b.marketValueCents)+" geschätzt":"";
        if(value.isEmpty()&&InventoryGroups.same(group,x->x.marketLowCents)&&b.marketLowCents!=null)value=DashboardStats.money(b.marketLowCents)+" Preisref.";
        String score=InventoryGroups.same(group,x->x.criticReviews)?CriticReviews.compactScore(b.criticReviews):"";
        if(value.isEmpty()&&score.isEmpty()&&group.stream().anyMatch(x->x.marketValueCents!=null||x.marketLowCents!=null||!"[]".equals(x.criticReviews)))return "Angaben je Flasche";
        return value+(score.isEmpty()||value.isEmpty()?"":" · ")+score;
    }
    private String researchBrief(Bottle b){
        String value=b.marketValueCents!=null?DashboardStats.money(b.marketValueCents)+" geschätzt":b.marketLowCents!=null?DashboardStats.money(b.marketLowCents)+" Preisref.":"";
        String score=CriticReviews.compactScore(b.criticReviews);
        return value+(score.isEmpty()||value.isEmpty()?"":" · ")+score;
    }
    private void linkedText(LinearLayout body,String content){
        TextView t=label(content,12,MUTED,false);
        t.setAutoLinkMask(android.text.util.Linkify.WEB_URLS);t.setLinksClickable(true);t.setText(content);body.addView(t);
    }
    private void researchDetails(LinearLayout body,Bottle b){
        gap(body,8);body.addView(label("Trinkreife, Kritik & Marktwert",15,WINE,true));gap(body,4);
        String range=b.drinkFrom==null||b.drinkUntil==null?"Nicht erfasst":b.drinkFrom+"–"+b.drinkUntil;
        body.addView(label("Empfohlenes Trinkfenster: "+range,14,INK,true));
        if(!b.drinkWindowEvidence.isEmpty())linkedText(body,b.drinkWindowEvidence);
        if(b.peakFrom!=null)body.addView(label("Persönliches Fenster: "+b.peakFrom+"–"+b.peakUntil,12,MUTED,false));
        gap(body,6);body.addView(label("Kritikerbewertungen",13,INK,true));
        String critics=CriticReviews.display(b.criticReviews,true);
        if(critics.isEmpty())body.addView(label("Noch keine belegte Bewertung",12,MUTED,false));else linkedText(body,critics);
        gap(body,6);body.addView(label("Geschätzter Marktwert pro Flasche: "+(b.marketValueCents==null?"Offen":DashboardStats.money(b.marketValueCents)),14,INK,true));
        if(b.marketLowCents!=null)body.addView(label("Belegte Preisreferenz: "+DashboardStats.money(b.marketLowCents),12,MUTED,false));
        if(!b.marketSource.isEmpty())linkedText(body,b.marketSource+(b.marketAsOf.isEmpty()?"":" · Stand "+b.marketAsOf));
    }
    private void galleryDetails(List<Bottle> group){
        galleryDetails(group,this::refreshStock,this::form,this::findBottleInRack,false);
    }
    private void galleryDetails(List<Bottle> group,Runnable refresh,java.util.function.Consumer<Bottle> editBottle,java.util.function.Consumer<Bottle> findBottle,boolean rackContext){
        if(group.isEmpty())return;
        Bottle b=group.get(0);int year=Calendar.getInstance().get(Calendar.YEAR);
        LinearLayout body=vertical();body.setPadding(dp(16),dp(8),dp(16),dp(16));ScrollView scroll=new ScrollView(this);scroll.addView(body);
        AlertDialog detail=new AlertDialog.Builder(this).setTitle(b.name).setView(scroll).setNegativeButton("Schliessen",null).create();
        LinearLayout hero=horizontal();hero.setGravity(Gravity.CENTER_VERTICAL);
        Bottle photoSource=photoBottle(group,db.photoIds());byte[] raw=db.photo(photoSource.id);Bitmap picture=null;
        if(raw!=null){BitmapFactory.Options opts=new BitmapFactory.Options();opts.inSampleSize=2;picture=BitmapFactory.decodeByteArray(raw,0,raw.length,opts);}
        if(picture!=null){
            ImageView photo=new ImageView(this);photo.setScaleType(ImageView.ScaleType.FIT_CENTER);photo.setImageBitmap(picture);photo.setContentDescription("Etikett vergrössern");photo.setBackground(rounded(BG,10));
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(dp(94),dp(126));params.setMarginEnd(dp(10));hero.addView(photo,params);
            final Bitmap fullPreview=picture;photo.setOnClickListener(v->{ImageView large=new ImageView(this);large.setScaleType(ImageView.ScaleType.FIT_CENTER);large.setImageBitmap(fullPreview);FrameLayout frame=new FrameLayout(this);frame.addView(large,new FrameLayout.LayoutParams(-1,Math.round(getResources().getDisplayMetrics().heightPixels*.60f)));new AlertDialog.Builder(this).setTitle("Etikett").setView(frame).setNegativeButton("Schliessen",null).show();});
        }
        LinearLayout info=vertical();info.addView(label(b.vintage==null?"Ohne Jahrgang":Integer.toString(b.vintage),28,WINE,true));gap(info,4);
        if(!b.producer.isEmpty()){info.addView(label(b.producer,17,INK,true));gap(info,4);}
        String origin=b.country+(b.country.isEmpty()||b.region.isEmpty()?"":" · ")+b.region;
        if(!origin.isEmpty())info.addView(label(origin,13,MUTED,false));
        info.addView(label(rackType(b)+(b.bottleMl==null?"":" · "+b.bottleMl+" ml"),14,INK,false));
        if(!b.consumed){gap(info,4);info.addView(label(groupMaturity(group,year),13,groupMaturityColor(group,year),true));}
        hero.addView(info,new LinearLayout.LayoutParams(0,-2,1));body.addView(hero);gap(body,12);
        LinearLayout stats=horizontal();
        detailMetric(stats,b.consumed?"Archiv":"Bestand",group.size()+" Fl.");
        String score=InventoryGroups.same(group,x->x.criticReviews)?CriticReviews.firstScore(b.criticReviews):"";
        detailMetric(stats,"Kritiker",score.isEmpty()?(InventoryGroups.same(group,x->x.criticReviews)?"Offen":"Je Fl."):score);
        detailMetric(stats,"Marktwert",InventoryGroups.same(group,x->x.marketValueCents)?b.marketValueCents==null?"Offen":DashboardStats.money(b.marketValueCents):"Je Fl.");
        body.addView(stats);gap(body,12);
        Runnable edit=()->{detail.dismiss();chooseBottle(group,"Flasche bearbeiten",editBottle);};
        if(!b.consumed){
            Button take=button("Entnehmen",true,()->{detail.dismiss();confirmConsume(group,refresh);});
            Button move=button("Umlagern",false,()->{detail.dismiss();chooseBottle(group,"Flasche umlagern",x->moveBottleDialog(x,refresh));});
            pair(body,take,move);gap(body,7);
            pair(body,button("Bearbeiten",false,edit),rackContext?button("Zurück zum Regal",false,detail::dismiss):button("Im Regal finden",false,()->{detail.dismiss();chooseBottle(group,"Flasche finden",findBottle);}));
        }else pair(body,button("Bearbeiten",false,edit),button("Wieder aufnehmen",true,()->{detail.dismiss();restoreArchived(group,refresh);}));
        if(!rackContext)addButton(body,"Weitere Aktionen",false,()->{detail.dismiss();cardActions(group);});gap(body,12);
        LinearLayout location=dashboardCard(body);sectionTitle(location,"Lagerorte",null,null);gap(location,4);
        List<List<Bottle>> places=InventoryGroups.locations(group);
        for(List<Bottle> at:places){
            Bottle atBottle=at.get(0);
            TextView row=label(bottleLocation(atBottle,true)+" · "+at.size()+" Fl.  ›",14,INK,true);
            row.setPadding(dp(9),dp(11),dp(9),dp(11));row.setMinHeight(dp(48));row.setBackground(ripple(BG,10,LINE));row.setFocusable(true);
            row.setOnClickListener(v->chooseBottle(at,"Flasche am Lagerort",x->{
                if(group.size()==1){if(!x.consumed){detail.dismiss();if(!rackContext)findBottle.accept(x);}else edit.run();}
                else{detail.dismiss();galleryDetails(Collections.singletonList(x),refresh,editBottle,findBottle,rackContext);}
            }));
            location.addView(row,new LinearLayout.LayoutParams(-1,-2));gap(location,5);
        }
        LinearLayout research=dashboardCard(body);sectionTitle(research,"Trinkreife & Marktwert",null,null);
        if(InventoryGroups.sameResearch(group)){
            gap(research,6);
            if(b.drinkFrom!=null&&b.drinkUntil!=null){
                research.addView(label(b.drinkFrom+"–"+b.drinkUntil,22,WINE,true));
                research.addView(label(b.priorityLabel(year),13,priorityColor(b,year),true));gap(research,6);
                research.addView(drinkWindowStrip(b.drinkFrom,b.drinkUntil,year),new LinearLayout.LayoutParams(-1,dp(38)));
            }else research.addView(label("Noch kein Trinkfenster",14,MUTED,false));
            if(b.peakFrom!=null)research.addView(label("Persönliches Fenster: "+b.peakFrom+"–"+b.peakUntil,13,MUTED,false));
            gap(research,6);research.addView(label("Geschätzter Marktwert pro Flasche: "+(b.marketValueCents==null?"Offen":DashboardStats.money(b.marketValueCents)),14,INK,true));
            if(b.marketLowCents!=null)research.addView(label("Belegte Preisreferenz: "+DashboardStats.money(b.marketLowCents),13,MUTED,false));
            LinearLayout evidence=collapsible(research,"Kritikerbewertungen & Quellen",false);researchDetails(evidence,b);
        }else{
            research.addView(label("Die einzelnen Flaschen haben unterschiedliche oder noch fehlende Rechercheangaben.",14,MUTED,false));
            addButton(research,"Angaben einer Flasche ansehen",false,()->chooseBottle(group,"Flasche wählen",x->{detail.dismiss();galleryDetails(Collections.singletonList(x),refresh,editBottle,findBottle,rackContext);}));
        }
        marketDetails(research,group,year);
        boolean different=!InventoryGroups.same(group,x->x.grapes)||!InventoryGroups.same(group,x->x.priceCents)||!InventoryGroups.same(group,x->x.purchaseSource)||!InventoryGroups.same(group,x->x.notes);
        LinearLayout facts=collapsible(body,"Weitere Weindaten & Notizen",group.size()==1);
        if(InventoryGroups.same(group,x->x.grapes)&&!b.grapes.isEmpty())facts.addView(label("Rebsorten: "+b.grapes,14,INK,false));
        if(InventoryGroups.same(group,x->x.priceCents)&&b.priceCents!=null)facts.addView(label("Kaufpreis: "+DashboardStats.money(b.priceCents),14,INK,false));
        if(InventoryGroups.same(group,x->x.purchaseSource)&&!b.purchaseSource.isEmpty())facts.addView(label("Kaufquelle: "+b.purchaseSource,14,INK,false));
        if(InventoryGroups.same(group,x->x.notes)&&!b.notes.isEmpty())facts.addView(label(b.notes,14,INK,false));
        if(different){facts.addView(label("Einzelne Angaben unterscheiden sich je Flasche.",13,MUTED,false));addButton(facts,"Details einer Flasche anzeigen",false,()->chooseBottle(group,"Flasche wählen",x->{detail.dismiss();galleryDetails(Collections.singletonList(x),refresh,editBottle,findBottle,rackContext);}));}
        if(b.consumed){LinearLayout archive=dashboardCard(body);archive.addView(label("Entnahme",17,INK,true));archive.addView(label((b.removedOn.isEmpty()?"Datum unbekannt":b.removedOn)+" · "+b.removedReason+(b.removedRating==null?"":" · "+b.removedRating+"/5"),14,WINE,true));if(!b.removedNote.isEmpty())archive.addView(label(b.removedNote,14,MUTED,false));}
        detail.show();
    }
    private void detailMetric(LinearLayout row,String title,String value){
        LinearLayout cell=vertical();cell.setPadding(dp(7),dp(9),dp(7),dp(9));cell.setBackground(rounded(SOFT,12));
        cell.addView(label(title,11,MUTED,true));gap(cell,5);TextView main=label(value,16,WINE,true);main.setMaxLines(2);cell.addView(main);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);if(row.getChildCount()>0)lp.setMarginStart(dp(5));row.addView(cell,lp);
    }
    private View drinkWindowStrip(int from,int until,int year){
        View strip=new View(this){
            final android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(android.graphics.Canvas c){
                super.onDraw(c);float pad=dp(20),right=getWidth()-pad,y=dp(9);
                if(right<=pad)return;
                paint.setColor(READY);c.drawRoundRect(pad,y-dp(3),right,y+dp(3),dp(3),dp(3),paint);
                float pos=until==from?.5f:Math.max(0f,Math.min(1f,(year-from)/(float)(until-from)));
                paint.setColor(year<from||year>until?SOON:WINE);c.drawCircle(pad+(right-pad)*pos,y,dp(5),paint);
                paint.setColor(MUTED);paint.setTextSize(dp(11));paint.setTextAlign(android.graphics.Paint.Align.CENTER);c.drawText(Integer.toString(from),pad,dp(29),paint);
                c.drawText(Integer.toString(until),right,dp(29),paint);
                if(year>from&&year<until&&pos>.22f&&pos<.78f)c.drawText(Integer.toString(year),pad+(right-pad)*pos,dp(29),paint);
            }
        };
        strip.setContentDescription("Trinkfenster "+from+" bis "+until+", aktuelles Jahr "+year);return strip;
    }
    private String bulkLabel(List<Bottle> group){
        Bottle b=group.get(0);
        return (group.size()>1?group.size()+" × ":"")+b.name+" · "+(b.vintage==null?"NV":b.vintage)
            +(b.producer.isEmpty()?"":" · "+b.producer)+"\n"+groupLocation(group,true)
            +(b.bottleMl==null?"":" · "+b.bottleMl+" ml");
    }
    private void discardBulkSelection(){
        bulkMode=false;bulkSelected.clear();bulkChecks.clear();bulkHighlights.clear();
        bulkCards=Collections.emptyList();
    }
    private void createBulkBar(){
        bulkBar=vertical();bulkBar.setPadding(dp(10),dp(8),dp(10),dp(8));bulkBar.setBackground(surface(WHITE,16,LINE));bulkBar.setVisibility(View.GONE);
        bulkCount=label("0 Weine ausgewählt",14,INK,true);bulkBar.addView(bulkCount);gap(bulkBar,5);
        LinearLayout actions=horizontal();
        Button cancel=button("Abbruch",false,this::exitBulk);cancel.setTextSize(13);cancel.setPadding(dp(4),0,dp(4),0);
        bulkAll=button("Alle",false,this::toggleAllBulk);bulkAll.setTextSize(13);bulkAll.setPadding(dp(4),0,dp(4),0);
        bulkContinue=button("Weiter",true,this::continueBulk);bulkContinue.setTextSize(13);bulkContinue.setPadding(dp(5),0,dp(5),0);
        for(Button action:new Button[]{cancel,bulkAll,bulkContinue}){
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(48),1);
            if(actions.getChildCount()>0)lp.setMarginStart(dp(5));actions.addView(action,lp);
        }
        bulkBar.addView(actions);root.addView(bulkBar);
    }
    private void selectBulk(List<List<Bottle>> cards,List<Bottle> initial){
        if(cards.isEmpty())return;
        bulkMode=true;bulkSelected.clear();
        if(initial!=null&&!initial.isEmpty())bulkSelected.add(initial.get(0).id);
        if(search!=null)((InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(search.getWindowToken(),0);
        renderBulkPreservingScroll();
    }
    private void renderBulkPreservingScroll(){
        ScrollView sc=currentScroll;int y=sc==null?0:sc.getScrollY();showResults();
        if(sc!=null)sc.post(()->sc.scrollTo(0,y));
    }
    private void exitBulk(){
        discardBulkSelection();renderBulkPreservingScroll();
    }
    private CheckBox bulkCheck(List<Bottle> group,View card){
        long id=group.get(0).id;
        CheckBox check=new CheckBox(this);check.setButtonTintList(android.content.res.ColorStateList.valueOf(WINE));
        check.setContentDescription(group.get(0).name+" auswählen");check.setOnClickListener(v->{toggleBulk(group);refreshBulkCard(id);});
        bulkChecks.put(id,check);bulkHighlights.put(id,card);refreshBulkCard(id);return check;
    }
    private void refreshBulkCard(long id){
        boolean checked=bulkSelected.contains(id);CheckBox check=bulkChecks.get(id);View card=bulkHighlights.get(id);
        if(check!=null)check.setChecked(checked);
        if(card!=null){card.setBackground(surface(checked?SOFT:WHITE,14,checked?WINE:LINE));card.setSelected(checked);}
    }
    private void toggleBulk(List<Bottle> group){
        long id=group.get(0).id;
        if(!bulkSelected.remove(id)){
            if(bulkSelected.size()>=MAX_BULK_GROUPS){error("Maximal 100 Weinpositionen gleichzeitig bearbeiten. Bitte die Auswahl verkleinern.");return;}
            bulkSelected.add(id);
        }
        refreshBulkCard(id);updateBulkBar();
    }
    private void toggleAllBulk(){
        if(bulkSelected.size()==bulkCards.size()){bulkSelected.clear();}
        else{
            if(bulkCards.size()>MAX_BULK_GROUPS){error("Die gefilterte Liste enthält mehr als 100 Weinpositionen. Bitte zuerst enger filtern oder einzelne Weine markieren.");return;}
            bulkSelected.clear();for(List<Bottle> group:bulkCards)bulkSelected.add(group.get(0).id);
        }
        for(Long id:bulkChecks.keySet())refreshBulkCard(id);
        updateBulkBar();
    }
    private void updateBulkBar(){
        if(bulkBar==null)return;
        bulkBar.setVisibility(bulkMode?View.VISIBLE:View.GONE);
        if(mainNavigation!=null)mainNavigation.setVisibility(bulkMode?View.GONE:View.VISIBLE);
        if(!bulkMode)return;
        int n=0,fl=0;
        for(List<Bottle> group:bulkCards)if(bulkSelected.contains(group.get(0).id)){n++;fl+=group.size();}
        bulkCount.setText(n+" "+(n==1?"Wein":"Weine")+" · "+fl+" "+(fl==1?"Flasche":"Flaschen")+" ausgewählt");
        bulkAll.setText(n==bulkCards.size()?"Keine":"Alle");bulkAll.setEnabled(!bulkCards.isEmpty());
        bulkContinue.setEnabled(n>0);
    }
    private void continueBulk(){
        ArrayList<List<Bottle>> selected=new ArrayList<>();
        for(List<Bottle> group:bulkCards)if(bulkSelected.contains(group.get(0).id))selected.add(group);
        if(selected.isEmpty()||selected.size()>MAX_BULK_GROUPS)return;
        chooseBulkFields(selected);
    }
    private void chooseBulkFields(List<List<Bottle>> groups){
        int count=0;for(List<Bottle> group:groups)count+=group.size();
        new AlertDialog.Builder(this).setTitle(groups.size()+" Einträge · "+count+" Flaschen")
            .setItems(new String[]{"Kaufpreise & Degustationsnotizen","Marktpreise","Ausgewählte Flaschen löschen"},(d,w)->{
                if(w==0)bulkDetails(groups);else if(w==1)bulkMarkets(groups);
                else{ArrayList<Bottle> selected=new ArrayList<>();for(List<Bottle> group:groups)selected.addAll(group);confirmDelete(selected);}
            }).setNegativeButton("Abbrechen",null).show();
    }
    private void commonValue(List<EditText> targets,boolean price){
        LinearLayout body=vertical();body.setPadding(dp(20),dp(8),dp(20),dp(8));
        EditText input=field(body,price?"Kaufpreis pro Flasche (CHF)":"Gemeinsame Degustationsnotiz","",
            price?InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL:InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        body.addView(label("Ersetzt dieses Feld bei allen ausgewählten Einträgen im Entwurf. Leeres Feld löscht den Wert. Erst Speichern übernimmt die Änderungen.",13,MUTED,false));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(price?"Gleicher Kaufpreis für alle":"Gleiche Notiz für alle")
            .setView(body).setNegativeButton("Abbrechen",null).setPositiveButton("Übernehmen",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{
                String value=price?Bottle.price(Bottle.cents(val(input))):Bottle.cleanNotes(val(input));
                for(EditText target:targets)target.setText(value);
                dialog.dismiss();
            }catch(Exception e){input.setError(e.getMessage());}
        }));dialog.show();
    }
    private void bulkDetails(List<List<Bottle>> selection){
        List<List<Bottle>> groups=InventoryGroups.forPhysicalEdits(selection);
        if(groups.size()>200){error("Bitte Auswahl verfeinern (max. 200 individuelle Einträge).");return;}
        ScrollView scroll=new ScrollView(this);LinearLayout body=vertical();body.setPadding(dp(16),dp(8),dp(16),dp(8));scroll.addView(body);
        ArrayList<EditText> prices=new ArrayList<>(),notes=new ArrayList<>();
        body.addView(label("Pro Eintrag bearbeiten oder einen gemeinsamen Wert übernehmen. Bestehende Angaben bleiben erhalten, solange du sie nicht änderst.",14,MUTED,false));
        addButton(body,"Gleichen Kaufpreis für alle setzen",false,()->commonValue(prices,true));
        addButton(body,"Gleiche Degustationsnotiz für alle setzen",false,()->commonValue(notes,false));
        for(List<Bottle> group:groups){
            Bottle b=group.get(0);gap(body,16);body.addView(label(bulkLabel(group),16,WINE,true));
            prices.add(priceDialogField(body,"Kaufpreis pro Flasche (CHF)",Bottle.price(b.priceCents),InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL));
            EditText note=field(body,"Degustationsnotiz",b.notes,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            note.setMinLines(2);note.setGravity(android.view.Gravity.TOP);notes.add(note);
        }
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Mehrfachbearbeitung").setView(scroll)
            .setNegativeButton("Abbrechen",null).setPositiveButton("Speichern",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{
                ArrayList<Long> values=new ArrayList<>();ArrayList<String> texts=new ArrayList<>();
                for(int i=0;i<groups.size();i++){
                    values.add(Bottle.cents(val(prices.get(i))));texts.add(Bottle.cleanNotes(val(notes.get(i))));
                }
                db.updateDetails(groups,values,texts);dialog.dismiss();home();
                Toast.makeText(this,"Änderungen gespeichert",Toast.LENGTH_SHORT).show();
            }catch(Exception e){error(e.getMessage());}
        }));dialog.show();
    }
    private void bulkMarkets(List<List<Bottle>> selection){
        List<List<Bottle>> groups=InventoryGroups.forPhysicalEdits(selection);
        if(groups.size()>200){error("Bitte Auswahl verfeinern (max. 200 individuelle Einträge).");return;}
        ScrollView scroll=new ScrollView(this);LinearLayout body=vertical();body.setPadding(dp(16),dp(8),dp(16),dp(8));scroll.addView(body);
        body.addView(label("Marktwerte je Jahrgang und Flaschengrösse erfassen. Kaufpreis und Degustationsnotizen bleiben unverändert.",14,MUTED,false));
        ArrayList<EditText[]> fields=new ArrayList<>();
        int number=InputType.TYPE_CLASS_NUMBER,decimal=number|InputType.TYPE_NUMBER_FLAG_DECIMAL;
        for(List<Bottle> group:groups){
            Bottle b=group.get(0);gap(body,16);body.addView(label(bulkLabel(group),16,WINE,true));
            EditText size=priceDialogField(body,"Flaschengrösse (ml)",str(b.bottleMl),number);
            EditText low=priceDialogField(body,"Tiefstes Angebot (CHF / Fl.)",Bottle.price(b.marketLowCents),decimal);
            EditText market=priceDialogField(body,"Marktwert (CHF / Fl.)",Bottle.price(b.marketValueCents),decimal);
            EditText source=priceDialogField(body,"Quelle / Händler",b.marketSource,InputType.TYPE_CLASS_TEXT);
            EditText date=priceDialogField(body,"Preisdatum (JJJJ-MM-TT, leer = heute)",b.marketAsOf,InputType.TYPE_CLASS_DATETIME|InputType.TYPE_DATETIME_VARIATION_DATE);
            fields.add(new EditText[]{size,low,market,source,date});
        }
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Marktpreise bearbeiten").setView(scroll)
            .setNegativeButton("Abbrechen",null).setPositiveButton("Speichern",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{
                ArrayList<List<Bottle>> changed=new ArrayList<>();ArrayList<Bottle> values=new ArrayList<>();
                for(int i=0;i<groups.size();i++){
                    Bottle b=groups.get(i).get(0);EditText[] f=fields.get(i);
                    if(val(f[0]).equals(str(b.bottleMl))&&val(f[1]).equals(Bottle.price(b.marketLowCents))
                        &&val(f[2]).equals(Bottle.price(b.marketValueCents))&&val(f[3]).equals(b.marketSource)&&val(f[4]).equals(b.marketAsOf))continue;
                    Bottle value=b.additionalVintage(b.vintage);readMarket(value,f[0],f[1],f[2],f[3],f[4]);value.validate();
                    changed.add(groups.get(i));values.add(value);
                }
                if(!changed.isEmpty())db.updateMarkets(changed,values);
                dialog.dismiss();home();Toast.makeText(this,"Marktpreise gespeichert",Toast.LENGTH_SHORT).show();
            }catch(Exception e){error(e.getMessage());}
        }));dialog.show();
    }
    private int priorityColor(Bottle b,int year){
        switch(b.drinkingPriority(year)){case 0:return URGENT;case 1:return SOON;case 2:return READY;default:return MUTED;}
    }
    private void priorityFilter(int value){
        racksPage=false;dashboard=false;statistics=false;history=false;query="";Arrays.fill(filters,null);maturityFilter=value;sortOrder=1;home();
    }
    private void priorityOverview(int now,List<Bottle> active){
        int[] counts=new int[5];ArrayList<Bottle> urgent=new ArrayList<>();
        for(Bottle b:active){int pri=b.drinkingPriority(now);counts[pri]++;if(pri<=1)urgent.add(b);}
        LinearLayout box=vertical();box.setPadding(dp(12),dp(10),dp(12),dp(10));box.setBackground(rounded(WHITE,12));
        box.addView(label("Trinkpriorität",19,WINE,true));gap(box,5);
        box.addView(label(counts[0]+" überschritten · "+counts[1]+" bald trinken",15,counts[0]>0?URGENT:counts[1]>0?SOON:MUTED,true));
        box.addView(label(counts[2]+" trinkbereit · "+counts[3]+" weiter lagern",13,MUTED,false));
        if(counts[4]>0){
            TextView unknown=label(counts[4]+" ohne Trinkfenster · ergänzen",14,WINE,true);
            unknown.setPadding(0,dp(6),0,dp(6));unknown.setOnClickListener(v->priorityFilter(5));unknown.setFocusable(true);box.addView(unknown);
        }
        urgent.sort(Comparator.<Bottle>comparingInt(b->b.drinkingPriority(now)).thenComparingInt(b->b.drinkUntil).thenComparing(b->Bottle.normalize(b.name)));
        LinkedHashMap<List<Object>,List<Bottle>> groups=new LinkedHashMap<>();
        for(Bottle b:urgent)groups.computeIfAbsent(b.groupKey(),k->new ArrayList<>()).add(b);
        int shown=0;
        for(List<Bottle> group:groups.values()){
            if(shown++>=3)break;
            Bottle b=group.get(0);gap(box,8);
            LinearLayout row=vertical();row.setPadding(dp(8),dp(6),dp(8),dp(6));row.setBackground(rounded(BG,8));
            row.addView(label((group.size()>1?group.size()+" × ":"")+b.name+(b.vintage==null?"":" · "+b.vintage),16,INK,true));
            row.addView(label(b.priorityLabel(now)+" · bis "+b.drinkUntil,13,priorityColor(b,now),true));
            row.addView(label(b.cellar+(b.rack.isEmpty()?" · ohne Platz":" · "+b.rack+" / "+b.slot),13,MUTED,false));
            row.setFocusable(true);row.setOnClickListener(v->{if(group.size()==1)form(b);else groupDialog(group);});box.addView(row);
        }
        if(!urgent.isEmpty())addButton(box,"Alle dringenden / bald fälligen ("+urgent.size()+")",false,()->priorityFilter(7));
        box.addView(label("Trinkfenster sind Empfehlungen, keine Verfallsdaten. Bald = Ende dieses oder nächsten Kalenderjahrs.",12,MUTED,false));
        list.addView(box,new LinearLayout.LayoutParams(-1,-2));gap(list,12);
    }
    private void refreshStock(){
        int y=currentScroll==null?0:currentScroll.getScrollY();int limit=visibleLimit;
        home();
        if(!dashboard&&currentScroll!=null){
            if(limit>visibleLimit){visibleLimit=limit;showResults();}
            ScrollView sc=currentScroll;sc.post(()->sc.scrollTo(0,y));
        }
    }
    private void confirmConsume(Bottle b){confirmConsume(java.util.Collections.singletonList(b),this::refreshStock);}
    private void confirmConsume(List<Bottle> group,Runnable after){
        if(group.isEmpty())return;
        if(group.size()>1&&!InventoryGroups.indistinguishableLot(group)){
            String[] names=new String[group.size()];boolean[] selected=new boolean[group.size()];
            for(int i=0;i<names.length;i++)names[i]=bottleChoiceLabel(group.get(i));
            AlertDialog pick=new AlertDialog.Builder(this).setTitle("Welche Flaschen entnehmen?").setMultiChoiceItems(names,selected,(d,i,on)->selected[i]=on)
                .setNegativeButton("Abbrechen",null).setPositiveButton("Weiter",null).create();
            pick.setOnShowListener(d->pick.getButton(-1).setOnClickListener(v->{ArrayList<Bottle> chosen=new ArrayList<>();for(int i=0;i<selected.length;i++)if(selected[i])chosen.add(group.get(i));
                if(chosen.isEmpty()){error("Bitte mindestens eine Flasche auswählen.");return;}pick.dismiss();confirmConsumeSelected(chosen,after,true);}));
            pick.show();return;
        }
        confirmConsumeSelected(group,after,false);
    }
    private void confirmConsumeSelected(List<Bottle> group,Runnable after,boolean exact){
        Bottle b=group.get(0);
        LinearLayout body=vertical();body.setPadding(dp(18),dp(8),dp(18),dp(8));ScrollView scroll=new ScrollView(this);scroll.addView(body);
        body.addView(label(b.name+" · "+(b.vintage==null?"NV":b.vintage),17,INK,true));
        body.addView(label(groupLocation(group,true)+" · "+group.size()+" Flaschen ausgewählt",14,MUTED,false));
        EditText amount=group.size()>1&&!exact?proposal(body,"Anzahl entnehmen (1–"+group.size()+")","1"):null;
        if(amount!=null){amount.setInputType(InputType.TYPE_CLASS_NUMBER);amount.selectAll();}
        LinearLayout details=collapsible(body,"Grund, Datum & Notiz (optional)",false);
        ArrayList<String> reasons=new ArrayList<>(Arrays.asList(Bottle.REMOVAL_REASONS));reasons.set(0,"Nicht angegeben");
        Spinner reason=spinner(details,"Entnahmegrund",reasons,0);
        EditText date=proposal(details,"Entnahmedatum",java.time.LocalDate.now().toString());
        EditText note=proposal(details,"Degustationsnotiz","");note.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        EditText rating=proposal(details,"Bewertung (1–5)","");rating.setInputType(InputType.TYPE_CLASS_NUMBER);
        gap(body,8);body.addView(label("Die Flaschen bleiben im Archiv; die Lagerplätze werden frei.",13,MUTED,false));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(group.size()==1?"Flasche entnehmen?":"Flaschen entnehmen").setView(scroll)
            .setNegativeButton("Abbrechen",null).setPositiveButton("Entnehmen",null).create();
        dialog.setOnShowListener(d->dialog.getButton(-1).setOnClickListener(v->{
            try{
                int n=amount==null?group.size():StorageAreas.withdrawalQuantity(val(amount),group.size());
                List<Bottle> removed=new ArrayList<>(group.subList(0,n));db.consumeMany(removed,Bottle.REMOVAL_REASONS[reason.getSelectedItemPosition()],val(date),val(note),Bottle.removalRating(val(rating)));
                dialog.dismiss();after.run();undoBar(removed,after);
            }catch(Exception e){error(e.getMessage());}
        }));dialog.show();
    }
    private void undoBar(List<Bottle> removed,Runnable after){
        if(root==null)return;LinearLayout holder=root;LinearLayout bar=horizontal();bar.setGravity(android.view.Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(10),dp(4),dp(6),dp(4));bar.setBackground(rounded(WINE,10));
        bar.addView(label(removed.size()==1?"Flasche entnommen":removed.size()+" Flaschen entnommen",13,WHITE,true),new LinearLayout.LayoutParams(0,-2,1));
        Button undo=button("Rückgängig",false,()->{holder.removeView(bar);restoreArchived(removed,after);});undo.setTextSize(12);bar.addView(undo,new LinearLayout.LayoutParams(-2,dp(42)));
        holder.addView(bar,Math.max(0,holder.getChildCount()-1),new LinearLayout.LayoutParams(-1,-2));
        bar.postDelayed(()->{if(bar.getParent()==holder)holder.removeView(bar);},10000);
    }
    private void restoreArchived(List<Bottle> group,Runnable after){
        try{db.restoreConsumed(group);after.run();Toast.makeText(this,"Bestand wiederhergestellt",Toast.LENGTH_SHORT).show();}
        catch(SQLiteConstraintException e){error("Der frühere Lagerplatz ist inzwischen belegt. Bitte einen anderen Platz wählen.");}
        catch(Exception e){error(e.getMessage());}
    }
    private void moveBottleDialog(Bottle b,Runnable after){
        LinearLayout body=vertical();body.setPadding(dp(20),dp(8),dp(20),dp(8));
        ScrollView scroll=new ScrollView(this);scroll.addView(body);
        body.addView(label("Aktuell: "+b.cellar+(b.rack.isEmpty()?" · Ohne Lagerplatz":" · "+b.rack+" / "+b.slot),14,MUTED,false));
        EditText cellar=cellarField(body,"Zielkeller",b.cellar,false);
        AutoCompleteTextView rack=proposalSuggest(body,"Zielregal / Lagerbereich",b.rack,Collections.emptyList());
        AutoCompleteTextView slot=proposalSuggest(body,"Zielplatz / Fach",b.slot,Collections.emptyList());
        bindLocationSuggestions(cellar,rack,slot,db.list(),db.racks());
        CheckBox shared=new CheckBox(this);shared.setText("Grossfach (mehrere Flaschen am Platz)");shared.setChecked(b.sharedSlot);body.addView(shared);
        addButton(body,"Vorhandenen Lagerort wählen",false,()->{
            List<Bottle> stock=db.list();List<RackLayout> racks=db.racks();
            ArrayList<String> labels=new ArrayList<>();ArrayList<Runnable> actions=new ArrayList<>();
            for(RackLayout layout:racks){
                labels.add(layout.cellar+" · "+layout.rack+" · Einzelplatz");
                actions.add(()->{
                    int free=layout.firstFree(stock);chooseSlot(layout,free<0?"":layout.slot(free),pos->{
                        cellar.setText(layout.cellar);rack.setText(layout.rack);slot.setText(layout.slot(pos));shared.setChecked(false);
                    });
                });
            }
            for(StorageAreas.Area area:StorageAreas.unconfigured(stock,racks,null))for(StorageAreas.Bin bin:area.bins)if(bin.shared){
                labels.add(area.cellar+" · "+area.rack+" / "+bin.slot+" · Grossfach");
                actions.add(()->{cellar.setText(area.cellar);rack.setText(area.rack);slot.setText(bin.slot);shared.setChecked(true);});
            }
            if(labels.isEmpty()){error("Noch keine vorhandenen Lagerorte. Ziel manuell eingeben.");return;}
            new AlertDialog.Builder(this).setTitle("Ziel wählen").setItems(labels.toArray(new String[0]),(d,w)->actions.get(w).run()).setNegativeButton("Abbrechen",null).show();
        });
        addButton(body,"Kein Lagerplatz zugewiesen",false,()->{rack.setText("");slot.setText("");shared.setChecked(false);});
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Flasche umlagern").setView(scroll)
            .setNegativeButton("Abbrechen",null).setPositiveButton("Umlagern",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{
                db.moveBottle(b.id,val(cellar),val(rack),val(slot),shared.isChecked());dialog.dismiss();after.run();
                Toast.makeText(this,"Lagerort aktualisiert",Toast.LENGTH_SHORT).show();
            }catch(android.database.sqlite.SQLiteConstraintException e){error("Zielplatz ist belegt oder wird als anderer Platztyp genutzt.");}
            catch(Exception e){error(e.getMessage());}
        }));dialog.show();
    }
    private void findBottleInRack(Bottle snapshot){
        Bottle actual=null;
        List<Bottle> actualStock=db.list();
        for(Bottle candidate:actualStock)if(candidate.id==snapshot.id&&!candidate.consumed){actual=candidate;break;}
        if(actual==null){error("Diese Flasche ist nicht mehr im Bestand.");refreshStock();return;}
        final Bottle b=actual;
        RackLayout layout=findRack(b.cellar,b.rack);
        if(layout!=null&&!b.sharedSlot){
            int i=layout.findBottle(b.id,actualStock);
            if(i>=0){rackView(layout,compactRack(layout),null,false,-1,i);return;}
        }
        new AlertDialog.Builder(this).setTitle(b.name+(b.vintage==null?"":" · "+b.vintage))
            .setMessage(b.cellar+"\n"+(b.rack.isEmpty()?"Kein Lagerplatz zugewiesen":b.rack+" / "+b.slot))
            .setNegativeButton("Schliessen",null)
            .setPositiveButton("Fachinhalt anzeigen",(d,w)->showLocationStock(b.cellar,b.rack,b.slot)).show();
    }
    private void repeatWine(Bottle sample){
        Bottle copy=sample.additionalVintage(sample.vintage);
        if(!copy.sharedSlot){
            RackLayout layout=findRack(copy.cellar,copy.rack);
            if(layout!=null){
                int free=layout.repeatPosition(sample,db.list());
                if(free>=0)copy.slot=layout.slot(free);
                else{copy.rack="";copy.slot="";}
            }else{copy.rack="";copy.slot="";}
        }
        form(copy);
    }
    private String bottleChoiceLabel(Bottle b){
        StringBuilder label=new StringBuilder(bottleLocation(b,true));
        if(b.priceCents!=null)label.append(" · Kaufpreis ").append(DashboardStats.money(b.priceCents));
        if(b.drinkFrom!=null)label.append(" · ").append(b.drinkFrom).append("–").append(b.drinkUntil);
        if(b.marketValueCents!=null)label.append(" · Markt ").append(DashboardStats.money(b.marketValueCents));
        if(!b.notes.isEmpty())label.append("\n").append(b.notes.length()>100?b.notes.substring(0,100)+"…":b.notes);
        return label.toString();
    }
    private void chooseBottle(List<Bottle> group,String title,java.util.function.Consumer<Bottle> action){
        if(group.isEmpty())return;
        if(group.size()==1){action.accept(group.get(0));return;}
        String[] options=new String[group.size()];
        for(int i=0;i<options.length;i++)options[i]=bottleChoiceLabel(group.get(i));
        new AlertDialog.Builder(this).setTitle(title).setItems(options,(d,i)->action.accept(group.get(i))).setNegativeButton("Abbrechen",null).show();
    }
    private void cardActions(List<Bottle> group){
        Bottle b=group.get(0);
        ArrayList<String> names=new ArrayList<>();ArrayList<Runnable> actions=new ArrayList<>();
        names.add("Bearbeiten");actions.add(()->chooseBottle(group,"Flasche bearbeiten",this::form));
        if(b.consumed){names.add("Wieder in Bestand aufnehmen");actions.add(()->restoreArchived(group,this::refreshStock));}
        if(!b.consumed){
            names.add(group.size()==1?"Flasche entnehmen":"Flaschen entnehmen");actions.add(()->confirmConsume(group,this::refreshStock));
            names.add(group.size()==1?"Flasche umlagern":"Eine Flasche umlagern");actions.add(()->chooseBottle(group,"Flasche umlagern",x->moveBottleDialog(x,this::refreshStock)));
            if(group.stream().anyMatch(x->!x.rack.isEmpty())){names.add("Flasche finden");actions.add(()->chooseBottle(group,"Flasche finden",this::findBottleInRack));}
            names.add("Weitere Flaschen erfassen");actions.add(()->chooseBottle(group,"Weineingabe übernehmen",this::repeatWine));
        }
        if(group.size()>1){names.add("Details für alle "+group.size()+" Flaschen");actions.add(()->groupDialog(group));}
        names.add(group.size()==1?"Flasche löschen":"Alle "+group.size()+" Flaschen löschen");actions.add(()->confirmDelete(group));
        new AlertDialog.Builder(this).setTitle(b.name).setItems(names.toArray(new String[0]),(d,w)->actions.get(w).run()).setNegativeButton("Schliessen",null).show();
    }
    private void confirmDelete(List<Bottle> group){
        if(group.isEmpty())return;
        String title=group.size()==1?"Flasche endgültig löschen?":group.size()+" Flaschen endgültig löschen?";
        String name=group.size()==1?group.get(0).name+" · "+str(group.get(0).vintage)+"\n":"";
        new AlertDialog.Builder(this).setTitle(title)
            .setMessage(name+"Fotos, Notizen und Einträge werden endgültig entfernt. Die Plätze werden freigegeben.")
            .setNegativeButton("Abbrechen",null).setPositiveButton("Löschen",(d,w)->{
                try{db.deleteBottles(group);cancelThumbnails(true);home();Toast.makeText(this,group.size()+" Flaschen gelöscht",Toast.LENGTH_SHORT).show();}
                catch(Exception e){error(e.getMessage());}
            }).show();
    }
    private void groupDialog(List<Bottle> group) {
        Bottle b=group.get(0);
        ArrayList<String> actions=new ArrayList<>();
        actions.add("Eine Flasche bearbeiten");
        actions.add("Marktpreise für alle "+group.size()+" Flaschen");
        actions.add("Kaufpreis & Degustationsnotizen für alle "+group.size()+" Flaschen");
        if(!b.consumed){actions.add("Flaschen entnehmen");actions.add("Weitere Flaschen dieses Weins erfassen");actions.add("Trinkfenster für alle "+group.size()+" Flaschen");actions.add("Eine Flasche umlagern");}
        new AlertDialog.Builder(this).setTitle(group.size()+" × "+b.name+" "+str(b.vintage))
            .setItems(actions.toArray(new String[0]),(d,w)->{
                if(w==0)chooseBottle(group,"Flasche bearbeiten",this::form);
                else if(w==1)groupMarketDialog(group);
                else if(w==2)bulkDetails(java.util.Collections.singletonList(group));
                else if(w==3)confirmConsume(group,this::refreshStock);
                else if(w==4)chooseBottle(group,"Lagerort übernehmen",this::repeatWine);
                else if(w==5)groupMaturityDialog(group);
                else chooseBottle(group,"Flasche umlagern",x->moveBottleDialog(x,this::refreshStock));
            }).setNegativeButton("Schliessen",null).show();
    }
    private void groupMaturityDialog(List<Bottle> group){
        if(!InventoryGroups.sameDrinkingWindow(group)){chooseBottle(group,"Unterschiedliche Trinkfenster – Flasche wählen",this::form);return;}
        Bottle sample=group.get(0);LinearLayout body=vertical();body.setPadding(dp(20),dp(10),dp(20),dp(10));
        EditText from=priceDialogField(body,"Trinkfenster von",str(sample.drinkFrom),InputType.TYPE_CLASS_NUMBER);
        EditText until=priceDialogField(body,"Trinkfenster bis",str(sample.drinkUntil),InputType.TYPE_CLASS_NUMBER);
        body.addView(label("Gilt für alle Flaschen dieses Eintrags. Das persönliche Trinkfenster wird zurückgesetzt.",13,MUTED,false));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Trinkfenster · "+group.size()+" Flaschen").setView(body)
            .setNegativeButton("Abbrechen",null).setPositiveButton("Speichern",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{Bottle result=sample.additionalVintage(sample.vintage);result.drinkFrom=Bottle.year(val(from));result.drinkUntil=Bottle.year(val(until));result.validate();
                if(java.util.Objects.equals(result.drinkFrom,sample.drinkFrom)&&java.util.Objects.equals(result.drinkUntil,sample.drinkUntil)){dialog.dismiss();return;}
                db.updateDrinkingWindow(group,result);dialog.dismiss();home();}
            catch(Exception e){error(e.getMessage());}
        }));dialog.show();
    }
    private void openMarketSearch(String name,String producer,Integer vintage,Integer volume,EditText source,EditText date) {
        try{
            String identity=MarketSearch.identity(name,producer);
            if(volume==null)throw new IllegalArgumentException("Bitte zuerst Flaschengrösse in ml eingeben.");
            new AlertDialog.Builder(this).setTitle(identity+" "+(vintage==null?"NV":vintage))
                .setItems(new String[]{"Wine-Searcher – Schweiz (CHF)","Google – Schweizer Angebote","Wine-Searcher – Europa (CHF)"},(d,w)->{
                    String url=w==1?MarketSearch.google(name,producer,vintage,volume):MarketSearch.wineSearcher(name,producer,vintage,w==0);
                    try{
                        startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));
                        if(val(source).trim().isEmpty())source.setText(w==0?"Wine-Searcher CH":w==1?"Google / Händler (bitte präzisieren)":"Wine-Searcher Europa");
                        if(val(date).trim().isEmpty())date.setText(java.time.LocalDate.now().toString());
                    }catch(Exception e){error("Kein Browser verfügbar.");}
                }).setNegativeButton("Abbrechen",null).show();
        }catch(Exception e){error(e.getMessage());}
    }
    private EditText priceDialogField(LinearLayout body,String title,String value,int type) {
        body.addView(label(title,14,INK,true));EditText e=new EditText(this);e.setSingleLine(true);e.setText(value);e.setInputType(type);
        body.addView(e,new LinearLayout.LayoutParams(-1,-2));gap(body,5);return e;
    }
    private void readMarket(Bottle b,EditText size,EditText low,EditText market,EditText source,EditText date) {
        b.bottleMl=Bottle.volume(val(size));b.marketLowCents=Bottle.cents(val(low));b.marketValueCents=Bottle.cents(val(market));
        b.marketSource=val(source);b.marketAsOf=val(date).trim();
        if((b.marketLowCents!=null||b.marketValueCents!=null)&&b.marketAsOf.isEmpty())b.marketAsOf=java.time.LocalDate.now().toString();
    }
    private void groupMarketDialog(List<Bottle> group) {
        if(!InventoryGroups.sameMarket(group)){bulkMarkets(Collections.singletonList(group));return;}
        Bottle sample=group.get(0);
        ScrollView scroll=new ScrollView(this);LinearLayout body=vertical();body.setPadding(dp(20),dp(10),dp(20),dp(10));scroll.addView(body);
        int number=InputType.TYPE_CLASS_NUMBER,decimal=number|InputType.TYPE_NUMBER_FLAG_DECIMAL;
        EditText size=priceDialogField(body,"Flaschengrösse (ml)",str(sample.bottleMl),number);
        EditText low=priceDialogField(body,"Günstigstes gefundenes Angebot (CHF / Fl.)",Bottle.price(sample.marketLowCents),decimal);
        EditText market=priceDialogField(body,"Geschätzter Marktwert (CHF / Fl.)",Bottle.price(sample.marketValueCents),decimal);
        EditText source=priceDialogField(body,"Quelle / Händler / URL",sample.marketSource,InputType.TYPE_CLASS_TEXT);
        EditText date=priceDialogField(body,"Stand (JJJJ-MM-TT, leer = heute)",sample.marketAsOf,InputType.TYPE_CLASS_DATETIME|InputType.TYPE_DATETIME_VARIATION_DATE);
        addButton(body,"Preise im Web suchen",true,()->{
            try{openMarketSearch(sample.name,sample.producer,sample.vintage,Bottle.volume(val(size)),source,date);}
            catch(Exception e){error(e.getMessage());}
        });
        body.addView(label("Nur passende Jahrgänge und Flaschengrössen vergleichen. Werte manuell übernehmen; Versand, Steuern und Verfügbarkeit prüfen.",13,MUTED,false));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Marktpreise · "+group.size()+" Flaschen").setView(scroll)
            .setNegativeButton("Abbrechen",null).setPositiveButton("Speichern",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{Bottle result=sample.additionalVintage(sample.vintage);readMarket(result,size,low,market,source,date);
                db.updateMarket(group,result);dialog.dismiss();home();}
            catch(Exception e){error(e.getMessage());}
        }));dialog.show();
    }
    private EditText vintageInput(String hint,String value,int weight,LinearLayout row) {
        EditText e=new EditText(this);e.setSingleLine(true);e.setTextColor(INK);e.setTextSize(16);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);e.setHint(hint);e.setText(value);
        e.setBackground(surface(WHITE,12,LINE));e.setPadding(dp(8),dp(8),dp(8),dp(8));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(48),weight);lp.setMarginEnd(dp(6));row.addView(e,lp);return e;
    }
    private void addVintageRow(String year,String quantity) {
        if(extraVintageContainer==null||extraVintages.size()>=20)return;
        LinearLayout row=horizontal();row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        EditText y=vintageInput("Jahr / NV",year,3,row),q=vintageInput("Anzahl",quantity,2,row);
        VintageRow extra=new VintageRow(y,q);extraVintages.add(extra);
        Button remove=button("−",false,()->{extraVintages.remove(extra);extraVintageContainer.removeView(row);if(addVintageButton!=null)addVintageButton.setEnabled(sharedBox.isChecked()&&extraVintages.size()<20);});
        remove.setContentDescription("Jahrgang entfernen");row.addView(remove,new LinearLayout.LayoutParams(dp(48),dp(48)));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(6);extraVintageContainer.addView(row,lp);
        if(addVintageButton!=null)addVintageButton.setEnabled(sharedBox.isChecked()&&extraVintages.size()<20);
    }
    private void form(Bottle bottle){form(bottle,false);}
    private void form(Bottle bottle,boolean restoreDraft) {
        if(!editing&&!dashboard&&!morePage&&!racksPage&&currentScroll!=null){inventoryScroll=currentScroll.getScrollY();inventoryLimit=visibleLimit;}
        if(bottle.id!=0)serialCapture=false;
        if(!restoreDraft)scanAfterPhoto=false;readPhotoButton=null;
        serialButton=null;serialPlace=null;serialCellar=null;serialRack=null;serialSlot=null;
        scanToken++; scanFields=null;scanDrinkFrom=null;scanDrinkUntil=null; sharedBox=null; extraVintageContainer=null; addVintageButton=null; extraVintages.clear(); editing=true; currentBottle=bottle; pendingPicture=null; draftFields.clear();
        if(!restoreDraft){draftPhoto().delete();cameraFile().delete();scanPhotoFile().delete();sharePhotoFile().delete();lastScanQuery="";}
        base();LinearLayout heading=horizontal();heading.setGravity(android.view.Gravity.CENTER_VERTICAL);
        heading.addView(label(bottle.id==0?"Wein erfassen":"Wein bearbeiten",24,WINE,true),new LinearLayout.LayoutParams(0,-2,1));
        heading.addView(button("Abbrechen",false,this::confirmBack),new LinearLayout.LayoutParams(-2,dp(48)));
        root.addView(heading);gap(root,8);
        LinearLayout body=scrollBody();
        int text=InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS;
        int number=InputType.TYPE_CLASS_NUMBER;
        LinearLayout photoCard=vertical();photoCard.setPadding(dp(12),dp(10),dp(12),dp(10));photoCard.setBackground(surface(WHITE,16,LINE));body.addView(photoCard);
        photoCard.addView(label("Etikett (optional)",16,WINE,true));gap(photoCard,6);
        pair(photoCard,button("Etikett scannen",true,()->{serialCapture=false;scanAfterPhoto=true;takePhoto();}),button("Foto wählen",false,()->{serialCapture=false;scanAfterPhoto=true;pickPhoto();}));
        photoStatus=label("",13,MUTED,false);gap(photoCard,5);photoCard.addView(photoStatus);
        photoPreview=new ImageView(this);photoPreview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        photoPreview.setContentDescription("Etikettenfoto");photoCard.addView(photoPreview,new LinearLayout.LayoutParams(-1,dp(86)));
        readPhotoButton=button("Etikett erneut auslesen",false,()->{
            byte[] picture=labelPhoto();if(picture==null){error("Zuerst ein Etikettenfoto hinzufügen.");return;}
            if(aiReady())startAiScan();else scanPhoto(picture);
        });photoCard.addView(readPhotoButton,new LinearLayout.LayoutParams(-1,dp(48)));
        LinearLayout scanOptions=collapsible(photoCard,"Weitere Scan-Optionen",false);
        addButton(scanOptions,"Nur Foto aufnehmen (ohne Scan)",false,()->{serialCapture=false;scanAfterPhoto=false;takePhoto();});
        if(bottle.id==0){
            LinearLayout serialPanel=(serialCapture||returnRackName!=null&&findRack(bottle.cellar,bottle.rack)!=null)?photoCard:scanOptions;
            serialButton=button("Serienmodus: Etikett fotografieren",true,()->{});
            gap(serialPanel,6);serialPanel.addView(serialButton,new LinearLayout.LayoutParams(-1,dp(54)));
            serialPlace=label("Für die Serienerfassung einen freien Einzelplatz wählen.",13,MUTED,false);
            serialPanel.addView(serialPlace);
            addButton(serialPanel,"Flaschenplatz ändern / eingeben",false,this::changeSerialSlot);gap(serialPanel,6);
        }
        pair(scanOptions,button("KI-Analyse",false,this::startAiScan),button("KI-Einstellungen",false,this::aiSettings));
        gap(scanOptions,6);
        pair(scanOptions,button("Offline-Scan",false,()->{
            byte[] picture=labelPhoto();if(picture==null){error("Zuerst Etikett fotografieren oder Foto auswählen.");return;}scanPhoto(picture);
        }),button("ChatGPT-Fotoanalyse",false,this::shareLabelPhoto));
        addButton(scanOptions,"ChatGPT-Ergebnis einfügen",false,this::importChatGptLabel);
        addButton(scanOptions,"Weindatenbank abgleichen",false,()->catalogDialog(scanFields,"",val(scanFields[2])));
        refreshPhoto();
        gap(body,12);body.addView(label("Weindaten",20,INK,true));
        Button reuse=bottle.id==0?button("Bereits bekannten Wein übernehmen",false,()->{}):null;
        if(reuse!=null){gap(body,6);body.addView(reuse,new LinearLayout.LayoutParams(-1,dp(48)));}
        List<Bottle> stems=db.list();
        EditText producer=suggestField(body,"Produzent",bottle.producer,text,StemSuggestions.of(stems,b->b.producer)),
            name=suggestField(body,"Weinname *",bottle.name,text,StemSuggestions.of(stems,b->b.name));
        LinearLayout vintageRow=horizontal();LinearLayout vintageCol=vertical(),typeCol=vertical();
        LinearLayout.LayoutParams vc=new LinearLayout.LayoutParams(0,-2,1);vc.setMarginEnd(dp(8));vintageRow.addView(vintageCol,vc);vintageRow.addView(typeCol,new LinearLayout.LayoutParams(0,-2,1));body.addView(vintageRow);
        EditText vintage=suggestField(vintageCol,"Jahrgang (optional)",str(bottle.vintage),number,StemSuggestions.of(stems,b->str(b.vintage)));
        EditText wineType=wineTypeField(typeCol,bottle.wineType,true);
        LinearLayout formatRow=horizontal(),formatCol=vertical(),amountCol=vertical();
        LinearLayout.LayoutParams formatParams=new LinearLayout.LayoutParams(0,-2,1.4f);formatParams.setMarginEnd(dp(8));formatRow.addView(formatCol,formatParams);
        body.addView(formatRow);
        EditText size=suggestField(formatCol,"Flaschengrösse (ml)",bottle.id==0&&bottle.bottleMl==null?"750":str(bottle.bottleMl),number,StemSuggestions.of(stems,b->str(b.bottleMl)));
        if(bottle.id==0)formatRow.addView(amountCol,new LinearLayout.LayoutParams(0,-2,1));
        EditText quantity=bottle.id==0?field(amountCol,"Anzahl","1",number):null;
        LinearLayout memoryRow=vertical();body.addView(memoryRow);
        gap(body,14);body.addView(label("Lagerort",20,INK,true));
        EditText cellar=cellarField(body,"Keller",bottle.cellar,true);
        LinearLayout storageRow=horizontal();LinearLayout rackCol=vertical(),slotCol=vertical();
        LinearLayout.LayoutParams rc=new LinearLayout.LayoutParams(0,-2,1.45f);rc.setMarginEnd(dp(8));storageRow.addView(rackCol,rc);storageRow.addView(slotCol,new LinearLayout.LayoutParams(0,-2,1));body.addView(storageRow);
        AutoCompleteTextView rack=suggestField(rackCol,"Regal",bottle.rack,text,Collections.emptyList()),
            slot=suggestField(slotCol,"Platz / Fach",bottle.slot,text,Collections.emptyList());
        bindLocationSuggestions(cellar,rack,slot,stems,db.racks());
        LinearLayout originHolder=vertical();
        LinearLayout origin=collapsible(originHolder,"Herkunft & Rebsorten",false);
        AutoCompleteTextView country=suggestField(origin,"Land",bottle.country,text,StemSuggestions.countries(stems)),
            region=suggestField(origin,"Region",bottle.region,text,StemSuggestions.regions(stems,bottle.country));
        EditText grapes=grapeField(origin,bottle.grapes,text,StemSuggestions.grapes(stems));
        country.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence t,int start,int count,int after){}
            public void onTextChanged(CharSequence t,int start,int before,int count){setSuggestions(region,StemSuggestions.regions(stems,t.toString()));}
            public void afterTextChanged(Editable t){}
        });
        scanFields=new EditText[]{name,producer,vintage,country,region,grapes,wineType,size};
        bindWineMemory(memoryRow,stems,scanFields);
        scanSource=field(origin,"Weindatenquelle (optional)",bottle.wineSource,text);
        serialCellar=cellar;serialRack=rack;serialSlot=slot;
        if(serialButton!=null){
            TextWatcher locationWatcher=new TextWatcher(){
                public void beforeTextChanged(CharSequence t,int start,int count,int after){}
                public void onTextChanged(CharSequence t,int start,int before,int count){updateSerialControl();}
                public void afterTextChanged(Editable t){}
            };
            cellar.addTextChangedListener(locationWatcher);rack.addTextChangedListener(locationWatcher);slot.addTextChangedListener(locationWatcher);
            serialButton.setOnClickListener(v->serialAction());updateSerialControl();
        }
        if(reuse!=null)reuse.setOnClickListener(v->chooseWine(name,producer,country,region,grapes,wineType));
        addButton(body,"Platz wählen",false,()->{
            ArrayList<RackLayout> racks=new ArrayList<>();ArrayList<String> names=new ArrayList<>();
            for(RackLayout r:db.racks())if(Bottle.matchesValue(r.cellar,val(cellar))){racks.add(r);names.add(r.rack);}
            if(racks.isEmpty()){error("In diesem Keller ist kein Einzelplatzregal eingerichtet. Regal und Fach können direkt eingegeben werden.");return;}
            new AlertDialog.Builder(this).setTitle("Regal wählen").setItems(names.toArray(new String[0]),(d,w)->{
                RackLayout chosen=racks.get(w);int free=chosen.firstFree(db.list());
                chooseSlot(chosen,free<0?"":chosen.slot(free),pos->{rack.setText(chosen.rack);slot.setText(chosen.slot(pos));if(sharedBox!=null)sharedBox.setChecked(false);});
            }).setNegativeButton("Abbrechen",null).show();
        });
        gap(body,8);
        sharedBox=new CheckBox(this);sharedBox.setText("Grossfach – mehrere Flaschen am gleichen Platz");sharedBox.setTextColor(INK);sharedBox.setChecked(bottle.sharedSlot);
        body.addView(sharedBox);TextView storageHint=label("",13,MUTED,false);body.addView(storageHint);
        if(quantity!=null){
            gap(body,8);extraVintageContainer=vertical();body.addView(extraVintageContainer);
            addVintageButton=button("+ Weiteren Jahrgang erfassen",false,()->addVintageRow("","1"));
            body.addView(addVintageButton,new LinearLayout.LayoutParams(-1,dp(48)));
            TextView vintageHint=label("Weitere Jahrgänge übernehmen Wein und Grossfach, aber keine Preise, Fotos oder Notizen.",13,MUTED,false);
            body.addView(vintageHint);vintageHint.setVisibility(bottle.sharedSlot?View.VISIBLE:View.GONE);
            sharedBox.setTag(vintageHint);
        }
        Runnable updateLocation=()->{
            boolean shared=sharedBox.isChecked();
            storageHint.setText(shared?"Alle Flaschen teilen sich dieses Fach, auch unterschiedliche Weine und Jahrgänge.":"Bei mehreren Flaschen werden Einzelplätze fortlaufend nummeriert.");
            if(addVintageButton!=null){addVintageButton.setEnabled(shared&&extraVintages.size()<20);addVintageButton.setVisibility(shared?View.VISIBLE:View.GONE);}
            if(sharedBox.getTag() instanceof View)((View)sharedBox.getTag()).setVisibility(shared?View.VISIBLE:View.GONE);
        };
        sharedBox.setOnCheckedChangeListener((button,checked)->updateLocation.run());
        Runnable inferStorage=()->{
            if(bottle.id!=0&&Bottle.matchesValue(val(cellar),bottle.cellar)&&Bottle.matchesValue(val(rack),bottle.rack)){sharedBox.setEnabled(true);return;}
            RackLayout configured=findRack(val(cellar),val(rack));
            if(configured!=null){
                sharedBox.setChecked(false);sharedBox.setEnabled(false);
            }else{
                sharedBox.setEnabled(true);
                for(PhysicalRack view:db.physicalRacks())if(view.link(val(cellar),val(rack))!=null){sharedBox.setChecked(true);sharedBox.setEnabled(false);break;}
            }
        };
        cellar.addTextChangedListener(onTextChanged(inferStorage));rack.addTextChangedListener(onTextChanged(inferStorage));inferStorage.run();
        updateLocation.run();
        body.addView(originHolder);gap(body,12);
        LinearLayout outer=body;
        LinearLayout details=collapsible(body,"Trinkreife, Kaufpreis & Notizen",false);
        body=details;
        body.addView(label("Trinkreife",20,INK,true));
        EditText from=field(body,"Trinkfenster von",str(bottle.drinkFrom),number),
            until=field(body,"Trinkfenster bis",str(bottle.drinkUntil),number),
            peakFrom=field(body,"Persönliches Fenster von",str(bottle.peakFrom),number),
            peakUntil=field(body,"Persönliches Fenster bis",str(bottle.peakUntil),number);
        scanDrinkFrom=from;scanDrinkUntil=until;
        if(!bottle.drinkWindowEvidence.isEmpty())linkedText(body,bottle.drinkWindowEvidence);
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
        EditText purchaseSource=suggestField(body,"Kaufquelle / Händler",bottle.purchaseSource,text,StemSuggestions.of(stems,b->b.purchaseSource));
        EditText removedOn=null,removedReason=null,removedNote=null,removedRating=null;
        if(bottle.consumed){
            LinearLayout archive=collapsible(body,"Entnahme bearbeiten",false);
            removedOn=field(archive,"Datum (JJJJ-MM-TT)",bottle.removedOn,text);
            removedReason=suggestField(archive,"Grund",bottle.removedReason,text,Arrays.asList(Bottle.REMOVAL_REASONS).subList(1,Bottle.REMOVAL_REASONS.length));
            removedNote=field(archive,"Entnahmenotiz",bottle.removedNote,text|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            removedRating=field(archive,"Bewertung (1–5)",str(bottle.removedRating),number);
        }
        final EditText archiveDate=removedOn,archiveReason=removedReason,archiveNote=removedNote,archiveRating=removedRating;
        EditText notes=field(body,"Verkostungsnotizen",bottle.notes,text|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        notes.setMinLines(3); notes.setGravity(android.view.Gravity.TOP);
        EditText criticState=new EditText(this);criticState.setText(bottle.criticReviews);draftFields.add(criticState);
        TextView criticText=label(CriticReviews.display(bottle.criticReviews,true),13,MUTED,false);
        criticText.setAutoLinkMask(android.text.util.Linkify.WEB_URLS);criticText.setLinksClickable(true);criticText.setText(criticText.getText());
        // hidden draft field survives Activity state restoration; user sees formatted reviews.
        criticState.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence t,int a,int c,int n){}
            public void onTextChanged(CharSequence t,int a,int before,int count){criticText.setText(CriticReviews.display(t.toString(),true));}
            public void afterTextChanged(Editable t){}
        });
        addButton(body,"Kritikerbewertung hinzufügen",false,()->editCritic(criticState));
        body.addView(criticText);
        addButton(body,"Kritikerbewertungen verwalten",false,()->manageCritics(criticState));
        addButton(body,"Kritiker-Trinkfenster übernehmen",false,()->chooseCriticWindow(criticState,from,until,peakFrom,peakUntil));

        body=outer;LinearLayout pricing=collapsible(body,"Marktwert & Preissuche",false);
        EditText marketLow=field(pricing,"Günstigstes gefundenes Angebot (CHF / Fl.)",Bottle.price(bottle.marketLowCents),number|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText marketValue=field(pricing,"Geschätzter Marktwert (CHF / Fl.)",Bottle.price(bottle.marketValueCents),number|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText marketSource=field(pricing,"Quelle / Händler / URL",bottle.marketSource,text);
        EditText marketDate=field(pricing,"Stand (JJJJ-MM-TT, leer = heute)",bottle.marketAsOf,text);
        addButton(pricing,"Preise im Web suchen",true,()->{
            try{openMarketSearch(val(name),val(producer),Bottle.year(val(vintage)),Bottle.volume(val(size)),marketSource,marketDate);}
            catch(Exception e){error(e.getMessage());}
        });
        pricing.addView(label("Nur denselben Jahrgang und dieselbe Flaschengrösse vergleichen. Preise im Browser prüfen und manuell übernehmen. Kaufpreis bleibt unverändert.",13,MUTED,false));
        Save save=next->{
            try {
                Bottle b=new Bottle(); b.id=bottle.id;b.consumed=bottle.consumed;
                b.name=val(name);b.producer=val(producer);b.vintage=Bottle.year(val(vintage));
                b.country=val(country);b.region=val(region);b.grapes=bottle.id!=0&&val(grapes).equals(bottle.grapes)?bottle.grapes:StemSuggestions.cleanGrapeInput(val(grapes));b.wineType=val(wineType);
                b.cellar=val(cellar);b.rack=val(rack);b.slot=val(slot);b.sharedSlot=sharedBox.isChecked();b.drinkFrom=Bottle.year(val(from));b.drinkUntil=Bottle.year(val(until));
                b.peakFrom=Bottle.year(val(peakFrom));b.peakUntil=Bottle.year(val(peakUntil));
                b.priceCents=Bottle.cents(val(price));b.purchaseSource=val(purchaseSource);
                if(b.consumed){b.removedReason=val(archiveReason);b.removedOn=val(archiveDate);b.removedNote=val(archiveNote);b.removedRating=Bottle.removalRating(val(archiveRating));}
                b.notes=val(notes);b.criticReviews=CriticReviews.clean(val(criticState));b.wineSource=val(scanSource);
                if(!Bottle.OPEN_LABEL_NAME.equals(b.name.trim())&&Bottle.OPEN_LABEL_SOURCE.equals(b.wineSource))b.wineSource="Etikettenfoto – manuell ergänzt";
                if(bottle.id!=0&&!"[]".equals(b.criticReviews)&&
                    (!Bottle.matchesValue(b.name,bottle.name)||!Bottle.matchesValue(b.producer,bottle.producer)||!java.util.Objects.equals(b.vintage,bottle.vintage)))
                    throw new IllegalArgumentException("Weinname, Produzent oder Jahrgang geändert. Entferne zuerst die bisherigen Kritikerbewertungen, damit keine falschen Bewertungen zugeordnet werden.");
                readMarket(b,size,marketLow,marketValue,marketSource,marketDate);
                if(ResearchKey.id(bottle).equals(ResearchKey.id(b))&&java.util.Objects.equals(b.drinkFrom,bottle.drinkFrom)&&java.util.Objects.equals(b.drinkUntil,bottle.drinkUntil))
                    b.drinkWindowEvidence=bottle.drinkWindowEvidence;
                int count=quantity==null?1:Bottle.quantity(val(quantity)),total=count;
                RackLayout configured=findRack(b.cellar,b.rack);
                if(configured!=null){
                    if(b.sharedSlot)throw new IllegalArgumentException("Dieses Regal ist als Einzelplatzregal eingerichtet.");
                    configured.batchIndices(b.slot,count);
                }
                ArrayList<Bottle> batches=new ArrayList<>();ArrayList<Integer> quantities=new ArrayList<>();
                batches.add(b);quantities.add(count);
                HashSet<Integer> years=new HashSet<>();years.add(b.vintage);
                if(!extraVintages.isEmpty()&&!b.sharedSlot)throw new IllegalArgumentException("Aktiviere Grossfach oder entferne die zusätzlichen Jahrgänge.");
                for(VintageRow row:extraVintages){
                    Integer year=Bottle.year(val(row.year));
                    if(!years.add(year))throw new IllegalArgumentException("Jeder Jahrgang darf pro Erfassung nur einmal vorkommen; passe seine Anzahl an.");
                    int n=Bottle.quantity(val(row.quantity));total+=n;
                    batches.add(b.additionalVintage(year));quantities.add(n);
                }
                b.id=db.saveBatches(batches,quantities,pendingPicture);cancelThumbnails(true);
                if(bottle.id==0)uiPrefs().edit().putString("lastIntakeCellar",b.cellar).putString("lastIntakeRack:"+Bottle.normalize(b.cellar),b.rack).apply();
                Toast.makeText(this,total==1?"Flasche gespeichert":total+" Flaschen gespeichert",Toast.LENGTH_SHORT).show();
                ((InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(root.getWindowToken(),0);
                if(next){
                    Bottle fresh=new Bottle();fresh.cellar=b.cellar;
                    if(configured!=null){
                        List<Bottle> stock=db.list();RackLayout target=configured;
                        int[] savedPositions=target.batchIndices(b.slot,count);
                        int free=target.serialNext(stock,savedPositions[savedPositions.length-1]);
                        if(free<0&&target.rack.matches(".* [A-F]")){
                            String stem=target.rack.substring(0,target.rack.length()-1);
                            for(char letter=(char)(target.rack.charAt(target.rack.length()-1)+1);letter<='F';letter++){
                                RackLayout adjacent=findRack(target.cellar,stem+letter);
                                if(adjacent==null||adjacent.rows!=configured.rows||adjacent.cols!=configured.cols)break;
                                int nextFree=adjacent.firstFree(stock);if(nextFree>=0){target=adjacent;free=nextFree;break;}
                            }
                        }
                        if(free<0){finishForm();Toast.makeText(this,"Keine weiteren freien Plätze in dieser Reihenfolge",Toast.LENGTH_LONG).show();return;}
                        fresh.rack=target.rack;fresh.slot=target.slot(free);
                    }else try {if(!b.rack.isEmpty()&&!b.slot.isEmpty()){
                        fresh.slot=b.storageSlot(count);fresh.rack=b.rack;fresh.sharedSlot=b.sharedSlot;
                    }}catch(IllegalArgumentException ignored){}
                    form(fresh);
                }else{finishForm();}
            } catch(SQLiteConstraintException e){error("Ein Einzelplatz ist belegt oder das Fach wird bereits mit einem anderen Platztyp genutzt. Keine Flasche wurde gespeichert.");}
              catch(Exception e){error(e.getMessage());}
        };
        if(bottle.id!=0) {
            if(!bottle.consumed)addButton(body,"Entnehmen",false,()->{
                Runnable action=()->confirmConsume(Collections.singletonList(bottle),this::finishForm);
                if(formDirty())new AlertDialog.Builder(this).setTitle("Ungespeicherte Änderungen").setMessage("Die Entnahme verwendet den gespeicherten Wein. Änderungen vorher speichern oder verwerfen.").setNegativeButton("Abbrechen",null).setPositiveButton("Verwerfen und entnehmen",(d,w)->action.run()).show();
                else action.run();
            });
            addButton(body,"Flasche löschen",false,()->new AlertDialog.Builder(this).setTitle("Flasche endgültig löschen?")
                .setMessage("Auch das Foto und die Notizen werden entfernt.").setNegativeButton("Abbrechen",null)
                .setPositiveButton("Löschen",(d,w)->{db.delete(bottle.id);cancelThumbnails(true);finishForm();}).show());
        }
        gap(root,8);
        Save reviewed=next->reusePhotoBeforeSave(name,producer,vintage,size,()->save.run(next));
        if(bottle.id==0)pair(root,button("Speichern",false,()->confirmGrapeTypos(grapes,null,()->reviewed.run(false))),button("Speichern + nächste",true,()->confirmGrapeTypos(grapes,null,()->reviewed.run(true))));
        else addButton(root,"Änderungen speichern",true,()->confirmGrapeTypos(grapes,bottle.grapes,()->reviewed.run(false)));
        initialDraft=new ArrayList<>();for(EditText e:draftFields)initialDraft.add(val(e));initialShared=sharedBox.isChecked();
        root.setFocusableInTouchMode(true);root.requestFocus();
    }
    private void editCritic(EditText state){
        ScrollView scroll=new ScrollView(this);LinearLayout body=vertical();body.setPadding(dp(20),dp(8),dp(20),dp(8));scroll.addView(body);
        int text=InputType.TYPE_CLASS_TEXT,number=InputType.TYPE_CLASS_NUMBER;
        EditText critic=priceDialogField(body,"Kritiker / Publikation","",text);
        EditText score=priceDialogField(body,"Bewertung in Originalskala (z. B. 94/100)","",text);
        EditText from=priceDialogField(body,"Kritiker-Trinkfenster von","",number),until=priceDialogField(body,"Kritiker-Trinkfenster bis","",number);
        EditText note=priceDialogField(body,"Notiz / kurze Zusammenfassung","",text);note.setSingleLine(false);note.setMinLines(3);
        EditText publication=priceDialogField(body,"Publikationsdatum / Jahr (optional)","",text);
        EditText url=priceDialogField(body,"Quellenlink (https://…)","",text);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Kritikerbewertung").setView(scroll).setNegativeButton("Abbrechen",null).setPositiveButton("Übernehmen",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{
                org.json.JSONObject review=new org.json.JSONObject().put("critic",val(critic)).put("score",val(score)).put("note",val(note)).put("url",val(url)).put("published",val(publication))
                    .put("from",val(from).trim().isEmpty()?org.json.JSONObject.NULL:val(from)).put("until",val(until).trim().isEmpty()?org.json.JSONObject.NULL:val(until));
                state.setText(CriticReviews.merge(val(state),new org.json.JSONArray().put(review).toString()));dialog.dismiss();
            }catch(Exception e){error(e.getMessage());}
        }));dialog.show();
    }
    private void chooseCriticWindow(EditText state,EditText from,EditText until,EditText peakFrom,EditText peakUntil){
        try{
            org.json.JSONArray reviews=new org.json.JSONArray(CriticReviews.clean(val(state)));
            ArrayList<org.json.JSONObject> choices=new ArrayList<>();ArrayList<String> labels=new ArrayList<>();
            for(int i=0;i<reviews.length();i++){
                org.json.JSONObject r=reviews.getJSONObject(i);
                if(!r.isNull("from")){choices.add(r);labels.add(r.getString("critic")+" · "+r.getInt("from")+"–"+r.getInt("until"));}
            }
            if(choices.isEmpty()){error("Kein belegtes Kritiker-Trinkfenster vorhanden.");return;}
            new AlertDialog.Builder(this).setTitle("Trinkfenster auswählen").setItems(labels.toArray(new String[0]),(d,w)->{
                org.json.JSONObject r=choices.get(w);String a=r.optString("from"),z=r.optString("until");
                new AlertDialog.Builder(this).setTitle("Trinkfenster übernehmen?").setMessage("Dein bisheriges allgemeines Trinkfenster wird durch "+a+"–"+z+" ersetzt. Das persönliche Fenster wird nicht geändert; überprüfe es vor dem Speichern.")
                    .setNegativeButton("Abbrechen",null).setPositiveButton("Übernehmen",(dd,ww)->{from.setText(a);until.setText(z);}).show();
            }).setNegativeButton("Abbrechen",null).show();
        }catch(Exception e){error(e.getMessage());}
    }
    private void manageCritics(EditText state){
        try{
            org.json.JSONArray reviews=new org.json.JSONArray(CriticReviews.clean(val(state)));if(reviews.length()==0){error("Keine Kritikerbewertungen vorhanden.");return;}
            String[] labels=new String[reviews.length()];for(int i=0;i<labels.length;i++)labels[i]=CriticReviews.display(new org.json.JSONArray().put(reviews.getJSONObject(i)).toString(),true);
            new AlertDialog.Builder(this).setTitle("Bewertung anzeigen / entfernen").setItems(labels,(d,w)->{
                new AlertDialog.Builder(this).setTitle("Kritikerbewertung entfernen?").setMessage(labels[w]).setNegativeButton("Behalten",null)
                    .setPositiveButton("Entfernen",(dd,ww)->{
                        org.json.JSONArray remaining=new org.json.JSONArray();for(int i=0;i<reviews.length();i++)if(i!=w)remaining.put(reviews.optJSONObject(i));state.setText(remaining.toString());
                    }).show();
            }).setNegativeButton("Schliessen",null).show();
        }catch(Exception e){error(e.getMessage());}
    }
    private void chooseWine(EditText name,EditText producer,EditText country,EditText region,EditText grapes,EditText type){
        LinkedHashMap<List<String>,Bottle> unique=new LinkedHashMap<>();
        for(Bottle b:db.list()){
            List<String> key=Arrays.asList(Bottle.normalize(b.name),Bottle.normalize(b.producer),Bottle.normalize(b.country),Bottle.normalize(b.region),Bottle.normalize(b.grapes),Bottle.normalize(b.wineType));
            unique.putIfAbsent(key,b);
        }
        if(unique.isEmpty()){error("Noch keine Weine erfasst.");return;}
        ArrayList<Bottle> choices=new ArrayList<>(unique.values());ArrayList<String> labels=new ArrayList<>();
        for(Bottle b:choices)labels.add(b.name+(b.producer.isEmpty()?"":" · "+b.producer)+(b.region.isEmpty()?"":" · "+b.region)+(b.country.isEmpty()?"":" · "+b.country));
        LinearLayout body=vertical();body.setPadding(dp(16),dp(8),dp(16),dp(8));
        EditText find=new EditText(this);find.setSingleLine(true);find.setHint("Name oder Produzent suchen");body.addView(find);
        ListView list=new ListView(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_list_item_1,new ArrayList<String>());
        list.setAdapter(adapter);body.addView(list,new LinearLayout.LayoutParams(-1,dp(300)));
        ArrayList<Integer> filtered=new ArrayList<>();
        Runnable refresh=()->{filtered.clear();adapter.clear();String q=Bottle.normalize(val(find));for(int i=0;i<labels.size();i++)if(Bottle.normalize(labels.get(i)).contains(q)){filtered.add(i);adapter.add(labels.get(i));}adapter.notifyDataSetChanged();};
        find.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence c,int a,int b,int z){}public void onTextChanged(CharSequence c,int a,int b,int z){refresh.run();}public void afterTextChanged(Editable e){}});
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Wein-Stammdaten übernehmen").setView(body).setNegativeButton("Abbrechen",null).create();
        list.setOnItemClickListener((a,v,i,id)->{Bottle b=choices.get(filtered.get(i));
            name.setText(b.name);producer.setText(b.producer);country.setText(b.country);region.setText(b.region);grapes.setText(b.grapes);type.setText(b.wineType);dialog.dismiss();
            Toast.makeText(this,"Stammdaten übernommen. Jahrgang, Menge und Platz prüfen.",Toast.LENGTH_LONG).show();
        });refresh.run();dialog.show();
    }
    private void reusePhotoBeforeSave(EditText name,EditText producer,EditText vintage,EditText format,Runnable save){
        if(pendingPicture!=null||currentBottle!=null&&currentBottle.id!=0&&db.photo(currentBottle.id)!=null){save.run();return;}
        Bottle target=new Bottle();target.name=val(name);target.producer=val(producer);
        try{target.vintage=Bottle.year(val(vintage));target.bottleMl=Bottle.volume(val(format));}catch(IllegalArgumentException e){save.run();return;}
        if(scanFields!=null){target.country=val(scanFields[3]);target.region=val(scanFields[4]);}
        if(target.name.trim().isEmpty()||target.producer.trim().isEmpty()){save.run();return;}
        byte[] exact=null,alternative=null;Bottle alternativeBottle=null;HashSet<Long> pictures=db.photoIds();
        for(Bottle candidate:db.list()){
            if(!pictures.contains(candidate.id)||!Bottle.sameLabelWine(target,candidate))continue;
            byte[] picture=db.photo(candidate.id);if(picture==null)continue;
            if(Bottle.sameLabelVintage(target,candidate)){exact=picture;break;}
            if(alternative==null){alternative=picture;alternativeBottle=candidate;}
        }
        if(exact!=null){acceptReusedPhoto(exact);save.run();return;}
        if(alternative==null){save.run();return;}
        final byte[] picture=alternative;final Bottle source=alternativeBottle;
        LinearLayout body=vertical();body.setPadding(dp(18),dp(8),dp(18),dp(8));
        body.addView(label("Vorhandenes Etikett von "+source.name+" · "+(source.vintage==null?"NV/unbekannt":source.vintage)+". Prüfe, ob das Bild auch hier passt.",14,INK,false));
        ImageView preview=new ImageView(this);BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=2;preview.setImageBitmap(BitmapFactory.decodeByteArray(picture,0,picture.length,options));preview.setScaleType(ImageView.ScaleType.FIT_CENTER);body.addView(preview,new LinearLayout.LayoutParams(-1,dp(144)));
        new AlertDialog.Builder(this).setTitle("Etikettenfoto übernehmen?").setView(body).setNegativeButton("Ohne Foto",(d,w)->save.run()).setPositiveButton("Übernehmen",(d,w)->{acceptReusedPhoto(picture);save.run();}).show();
    }
    private void acceptReusedPhoto(byte[] picture){
        pendingPicture=picture;
        try(FileOutputStream out=new FileOutputStream(draftPhoto())){out.write(picture);}catch(IOException ignored){}
        refreshPhoto();
    }
    private void refreshPhoto(){
        byte[] data=pendingPicture!=null?pendingPicture:(currentBottle!=null&&currentBottle.id!=0?db.photo(currentBottle.id):null);
        BitmapFactory.Options previewOptions=new BitmapFactory.Options();previewOptions.inSampleSize=2;
        Bitmap bitmap=data==null?null:BitmapFactory.decodeByteArray(data,0,data.length,previewOptions);
        photoPreview.setImageBitmap(bitmap);photoPreview.setVisibility(bitmap==null?View.GONE:View.VISIBLE);
        if(readPhotoButton!=null)readPhotoButton.setVisibility(bitmap==null?View.GONE:View.VISIBLE);
        photoStatus.setText(bitmap==null?"Kein Etikettenfoto (optional)":pendingPicture!=null?
            serialCapture?"Foto bereit. Im Serienmodus vormerken oder auslesen.":"Foto bereit · Auslesen optional.":"Gespeichertes Etikettenfoto");
        updateSerialControl();
    }
    private void updateSerialControl(){
        if(serialButton==null||serialPlace==null||serialCellar==null)return;
        String where=val(serialRack).trim(),pos=val(serialSlot).trim();
        serialButton.setText(pendingPicture!=null?"Foto vormerken + nächste Flasche":"Serienmodus: Etikett fotografieren");
        serialPlace.setText((where.isEmpty()||pos.isEmpty()?"Zuerst freien Einzelplatz auswählen.":val(serialCellar)+" · "+where+" · "+pos)
            +(aiReady()?"\nKI-Treffer prüfen, dann speichern und zur nächsten Flasche.":"\nKI noch nicht eingerichtet; Foto-only bleibt möglich."));
    }
    private void serialAction(){
        if(!editing||currentBottle==null||currentBottle.id!=0||serialCellar==null)return;
        String cellar=val(serialCellar).trim(),rack=val(serialRack).trim(),slot=val(serialSlot).trim();
        RackLayout layout=findRack(cellar,rack);
        if(layout==null||layout.index(slot)<0||sharedBox==null||sharedBox.isChecked()){
            error("Für die Serienerfassung zuerst im eingerichteten Einzelplatzregal einen freien Platz antippen.");return;
        }
        int index=layout.index(slot);
        if(layout.occupied(db.list())[index]!=null){error("Dieser Platz ist belegt. Bitte freien Platz wählen.");return;}
        if(pendingPicture==null){
            serialCapture=true;takePhoto();return;
        }
        // Explicit photo-only fallback, never infer identity or vintage.
        try{commitSerial(Bottle.pendingLabel(cellar,rack,slot));}
        catch(Exception e){error(e.getMessage());}
    }
    private void commitSerial(Bottle b){
        RackLayout layout=findRack(b.cellar,b.rack);
        if(layout==null||layout.index(b.slot)<0||pendingPicture==null||sharedBox==null||sharedBox.isChecked()){
            error("Foto und freier Einzelplatz erforderlich.");return;
        }
        int index=layout.index(b.slot);
        if(layout.occupied(db.list())[index]!=null){error("Dieser Platz ist bereits belegt.");return;}
        try{db.saveBatch(b,1,pendingPicture);cancelThumbnails(true);}
        catch(Exception e){error("Flasche nicht gespeichert: "+e.getMessage());return;}
        String cellar=b.cellar,rack=b.rack;
        int next=layout.serialNext(db.list(),index);
        if(next<0){
            home();
            Toast.makeText(this,layout.hasReserved()&&!layout.reserved(index)?
                "Foto gespeichert. Keine weiteren normalen Plätze in dieser Reihenfolge; Grossflaschenplätze bleiben frei.":"Foto gespeichert. Keine weiteren freien Plätze in dieser Reihenfolge.",Toast.LENGTH_LONG).show();
            return;
        }
        Bottle fresh=new Bottle();fresh.cellar=cellar;fresh.rack=rack;fresh.slot=layout.slot(next);
        serialCapture=true;form(fresh);
        Toast.makeText(this,"Gespeichert · nächster Platz "+fresh.slot,Toast.LENGTH_SHORT).show();
        takePhoto();
    }
    private byte[] labelPhoto(){
        return pendingPicture!=null?pendingPicture:(currentBottle!=null&&currentBottle.id!=0?db.photo(currentBottle.id):null);
    }
    private boolean scanActive(int token){return !isFinishing()&&!isDestroyed()&&editing&&token==scanToken;}
    private android.content.SharedPreferences aiPrefs(){return getSharedPreferences("label_ai",MODE_PRIVATE);}
    private String aiMode(){return aiPrefs().getString("mode","local");}
    private boolean aiReady(){
        return "local".equals(aiMode())?VisionModelStore.ready(this):
            "cloud".equals(aiMode())&&!CloudVision.key(this).isEmpty();
    }
    private void aiSettings(){
        ScrollView scroll=new ScrollView(this);LinearLayout body=vertical();body.setPadding(dp(18),dp(10),dp(18),dp(10));scroll.addView(body);
        body.addView(label("Wähle die Fotoanalyse. Keine automatische Umschaltung zur Cloud.",14,INK,false));
        RadioGroup modes=new RadioGroup(this);modes.setOrientation(RadioGroup.VERTICAL);
        RadioButton local=new RadioButton(this),cloud=new RadioButton(this),ocr=new RadioButton(this);local.setId(View.generateViewId());cloud.setId(View.generateViewId());ocr.setId(View.generateViewId());
        local.setText("Lokal · Gemma 4 E2B (Standard)");cloud.setText("Cloud · OpenRouter/free");ocr.setText("KI aus · OCR / Foto");
        modes.addView(local);modes.addView(cloud);modes.addView(ocr);body.addView(modes);
        modes.check("cloud".equals(aiMode())?cloud.getId():"off".equals(aiMode())?ocr.getId():local.getId());
        body.addView(label(VisionModelStore.ready(this)?"Lokales Modell installiert.":"Lokales Modell: einmalig 2,59 GB laden (WLAN empfohlen). Mind. 8 GB RAM, ca. 3,2 GB freier Speicher. Ungetestete Geräte können langsam sein. Teildownloads bleiben gespeichert und werden beim nächsten Start fortgesetzt.",13,MUTED,false));
        CheckBox catalog=new CheckBox(this);catalog.setText("ELID-Abgleich automatisch (nur Weinname, Produzent, Jahrgang senden)");catalog.setChecked(aiPrefs().getBoolean("catalog",false));body.addView(catalog);
        EditText key=new EditText(this);key.setSingleLine(true);key.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setHint(CloudVision.key(this).isEmpty()?"OpenRouter API-Schlüssel":"Schlüssel gespeichert · neuen eingeben");body.addView(key);
        body.addView(label("Nur im Cloud-Modus wird das Etikettenfoto an OpenRouter und einen kostenlosen Modellanbieter gesendet. Anbieterregeln und Tageslimits gelten; keine kostenpflichtigen Modelle. Schlüssel bleibt verschlüsselt auf diesem Gerät.",13,MUTED,false));
        addButton(body,"Kostenlosen Cloud-Schlüssel erstellen",false,()->{
            try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://openrouter.ai/keys")));}
            catch(Exception ignored){error("Öffne openrouter.ai/keys im Browser.");}
        });
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("KI-Fotoanalyse").setView(scroll)
            .setNegativeButton("Abbrechen",null).setPositiveButton("Einstellungen speichern",null)
            .setNeutralButton("Cloud-Schlüssel löschen",null).create();
        if(!VisionModelStore.ready(this)){
        addButton(body,VisionModelStore.partial(this).length()>0?"Download fortsetzen ("+VisionModelStore.partialPercent(this)+" %)":"Lokales Modell herunterladen",true,()->{
            if(downloadingModel){error("Ein Download läuft bereits.");return;}
            aiPrefs().edit().putString("mode","local").putBoolean("catalog",catalog.isChecked()).apply();
            dialog.dismiss();downloadLocalModel();
        });
        addButton(body,"Modell aus Downloads importieren",false,()->{
            if(downloadingModel){error("Ein Modellvorgang läuft bereits.");return;}
            aiPrefs().edit().putString("mode","local").putBoolean("catalog",catalog.isChecked()).apply();
            dialog.dismiss();
            new AlertDialog.Builder(this).setTitle("Gemma-Modelldatei importieren")
                .setMessage("Wähle die vollständig heruntergeladene Datei gemma-4-E2B-it.litertlm. Sie wird lokal geprüft und kopiert (ca. 3,2 GB zusätzlicher Speicher). Ein bisheriger Teildownload wird dabei ersetzt.")
                .setNegativeButton("Abbrechen",null).setPositiveButton("Datei auswählen",(d,w)->{
                    try{Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT);pick.addCategory(Intent.CATEGORY_OPENABLE);pick.setType("*/*");startActivityForResult(pick,MODEL_IMPORT);}
                    catch(Exception e){error("Dateiauswahl nicht verfügbar.");}
                }).show();
        });
        }
        dialog.setOnShowListener(d->{
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                try{
                    if(!val(key).trim().isEmpty())CloudVision.setKey(this,val(key));
                    int id=modes.getCheckedRadioButtonId();String mode=id==cloud.getId()?"cloud":id==ocr.getId()?"off":"local";
                    if("cloud".equals(mode)&&CloudVision.key(this).isEmpty()){key.setError("API-Schlüssel erforderlich");return;}
                    aiPrefs().edit().putString("mode",mode).putBoolean("catalog",catalog.isChecked()).apply();
                    if(!"local".equals(mode)&&localVision!=null)localVision.cancel();
                    dialog.dismiss();Toast.makeText(this,"KI-Einstellungen gespeichert",Toast.LENGTH_SHORT).show();
                }catch(Exception e){key.setError("Schlüssel konnte nicht gespeichert werden.");}
            });
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{
                try{CloudVision.setKey(this,"");aiPrefs().edit().putString("mode","local").apply();dialog.dismiss();}
                catch(Exception e){error("Cloud-Schlüssel konnte nicht gelöscht werden.");}
            });
        });
        dialog.show();
    }
    private void downloadLocalModel(){
        if(downloadingModel||VisionModelStore.ready(this))return;
        android.app.ActivityManager am=(android.app.ActivityManager)getSystemService(ACTIVITY_SERVICE);
        android.app.ActivityManager.MemoryInfo mem=new android.app.ActivityManager.MemoryInfo();am.getMemoryInfo(mem);
        if(mem.totalMem<7L*1024*1024*1024){error("Dieses Gerät hat weniger als etwa 8 GB RAM. Nutze die Cloud-Option.");return;}
        new AlertDialog.Builder(this).setTitle("Gemma-Modell installieren")
            .setMessage("2,59 GB von Hugging Face herunterladen und auf deinem Gerät speichern. Nutze WLAN und lasse Kellerklar geöffnet. Unterbrochene Downloads können fortgesetzt werden. Es werden keine Etiketten hochgeladen.")
            .setNegativeButton("Abbrechen",null).setPositiveButton("Download starten / fortsetzen",(d,w)->runModelSetup(null)).show();
    }
    private void runModelSetup(Uri source){
        if(downloadingModel||VisionModelStore.ready(this))return;
        downloadingModel=true;modelCancel=new java.util.concurrent.atomic.AtomicBoolean(false);
        java.util.concurrent.atomic.AtomicBoolean cancel=modelCancel;
        ProgressDialog progress=new ProgressDialog(this);progress.setTitle("Lokales KI-Modell");
        progress.setMessage(source==null?"Download … bei Abbruch bleibt der Fortschritt erhalten.":"Modelldatei importieren …");
        progress.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);progress.setMax(100);
        progress.setCancelable(true);progress.setOnCancelListener(x->cancel.set(true));
        progress.setButton(ProgressDialog.BUTTON_NEGATIVE,"Abbrechen",(d,w)->cancel.set(true));
        progress.show();
        new Thread(()->{
            String fail=null;
            try{
                VisionModelStore.Progress update=n->runOnUiThread(()->{if(!isDestroyed()){
                    progress.setProgress(n);if(n==100)progress.setMessage("Modelldatei wird überprüft …");
                }});
                if(source==null)VisionModelStore.download(getApplicationContext(),cancel,update);
                else VisionModelStore.importModel(getApplicationContext(),source,cancel,update);
            }catch(Exception e){fail=e.getMessage()==null?"Modellinstallation fehlgeschlagen.":e.getMessage();}
            String result=fail;
            runOnUiThread(()->{
                downloadingModel=false;modelCancel=null;if(isFinishing()||isDestroyed())return;progress.dismiss();
                if(result==null)Toast.makeText(this,"Lokale KI installiert. Etikett fotografieren!",Toast.LENGTH_LONG).show();
                else if(!cancel.get())error(result);
            });
        },"model-setup").start();
    }
    private void startAiScan(){
        byte[] picture=labelPhoto();if(picture==null){error("Zuerst Etikett fotografieren.");return;}
        if(!aiReady()){aiSettings();return;}
        if(scanFields==null)return;
        byte[] hi=picture;
        try{File f=scanPhotoFile();if(pendingPicture!=null&&f.isFile()&&f.length()<=4000000)hi=java.nio.file.Files.readAllBytes(f.toPath());}
        catch(Exception ignored){}
        final byte[] photo=hi;final int token=++scanToken;final String mode=aiMode();final boolean catalog=aiPrefs().getBoolean("catalog",false);
        ProgressDialog busy=new ProgressDialog(this);busy.setTitle("Weinetikett erkennen");
        busy.setMessage("cloud".equals(mode)?"Kostenlose Cloud-KI analysiert das Etikett …":"Lokale KI analysiert das Etikett … Beim ersten Scan wird das Modell geladen.");
        busy.setCancelable(true);busy.setOnCancelListener(d->{scanToken++;if(localVision!=null)localVision.cancel();});busy.show();
        if("local".equals(mode)){
            if(localVision==null)localVision=new LocalVisionClient(this);
            localVision.infer(photo,(raw,err)->{
                if(!scanActive(token))return;
                if(err!=null){busy.dismiss();visionFailure(err);return;}
                new Thread(()->{
                    try{WineLabelProposal p=AiLabel.parse(raw,"Gemma 4 E2B · lokal auf dem Gerät");
                        finishAiScan(token,busy,catalog?AiLabel.enrich(p):p,null);
                    }catch(Exception e){finishAiScan(token,busy,null,"Lokale KI konnte das Etikett nicht eindeutig lesen.");}
                },"label-enrich").start();
            });
        }else{
            String key=CloudVision.key(this);
            new Thread(()->{
                try{WineLabelProposal p=CloudVision.analyze(photo,key);finishAiScan(token,busy,catalog?AiLabel.enrich(p):p,null);}
                catch(Exception e){finishAiScan(token,busy,null,e.getMessage());}
            },"cloud-label").start();
        }
    }
    private void finishAiScan(int token,ProgressDialog busy,WineLabelProposal p,String err){
        runOnUiThread(()->{
            if(!scanActive(token))return;busy.dismiss();refreshPhoto();
            if(p==null){visionFailure(err==null?"Keine verlässlichen Etikettdaten.":err);return;}
            if(serialCapture&&currentBottle!=null&&currentBottle.id==0&&pendingPicture!=null)reviewSerialAi(p);
            else reviewLabelProposal(p);
        });
    }
    private void visionFailure(String text){
        new AlertDialog.Builder(this).setTitle("Etikett nicht erkannt").setMessage(text+" Das Foto bleibt im Entwurf. Du kannst erneut versuchen, die KI wechseln oder nur das Foto vormerken.")
            .setNegativeButton("Foto behalten",null).setPositiveButton("KI-Einstellungen",(d,w)->aiSettings())
            .setNeutralButton("Erneut analysieren",(d,w)->startAiScan()).show();
    }
    private boolean applyReviewPlace(EditText place){
        RackLayout layout=findRack(val(serialCellar),val(serialRack));
        int pos=layout==null?-1:layout.index(val(place));
        if(pos<0){place.setError("Ungültiger Einzelplatz.");return false;}
        if(layout.occupied(db.list())[pos]!=null){place.setError("Dieser Platz ist belegt.");return false;}
        serialSlot.setText(layout.slot(pos));return true;
    }
    private void reviewSerialAi(WineLabelProposal p){
        if(serialCellar==null||serialRack==null||serialSlot==null)return;
        String[] titles={"Weinname","Produzent","Jahrgang","Land","Region","Rebsorten","Weintyp","Flaschengrösse (ml)"};
        ScrollView view=new ScrollView(this);LinearLayout body=vertical();body.setPadding(dp(18),dp(10),dp(18),dp(10));view.addView(body);
        body.addView(label(val(serialRack),16,WINE,true));
        EditText place=proposal(body,"Aktueller Flaschenplatz (änderbar)",val(serialSlot));
        place.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        body.addView(label(p.source,12,MUTED,false));
        if(!p.uncertainty.isEmpty())body.addView(label(p.uncertainty,12,MUTED,false));
        EditText[] values=new EditText[8];List<Bottle> stock=db.list();
        for(int i=0;i<8;i++)values[i]=wineProposalField(body,titles[i],p.fields[i],i,stock);
        bindWineMemory(body,stock,values);
        CheckBox window=new CheckBox(this);
        if(!p.drinkFrom.isEmpty()){window.setText("Katalog-Trinkfenster "+p.drinkFrom+" – "+p.drinkUntil+" übernehmen");window.setChecked(true);body.addView(window);}
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("KI-Treffer prüfen").setView(view)
            .setNegativeButton("Abbrechen",null).setNeutralButton("Nur Foto vormerken",null).setPositiveButton("Speichern + nächste",null).create();
        dialog.setOnShowListener(d->{
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{
                if(!applyReviewPlace(place))return;
                dialog.dismiss();serialAction();
            });
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->confirmGrapeTypos(values[5],null,()->{
                try{
                    if(!editing||currentBottle==null||currentBottle.id!=0||!serialCapture||pendingPicture==null)return;
                    if(!applyReviewPlace(place))return;
                    Bottle b=new Bottle();b.cellar=val(serialCellar);b.rack=val(serialRack);b.slot=val(serialSlot);
                    b.name=val(values[0]);b.producer=val(values[1]);b.vintage=Bottle.year(val(values[2]));
                    b.country=val(values[3]);b.region=val(values[4]);b.grapes=GrapeCatalog.clean(val(values[5]));b.wineType=val(values[6]);b.bottleMl=Bottle.volume(val(values[7]));
                    b.wineSource=p.source;
                    if(b.name.trim().isEmpty()){values[0].setError("Weinname prüfen oder nur Foto vormerken");return;}
                    boolean sameIdentity=p.fields[0].equals(b.name)&&p.fields[1].equals(b.producer)&&p.fields[2].equals(val(values[2]));
                    if(window.isChecked()&&sameIdentity&&!p.drinkFrom.isEmpty()){b.drinkFrom=Bottle.year(p.drinkFrom);b.drinkUntil=Bottle.year(p.drinkUntil);}
                    if(!sameIdentity&&(!p.fields[5].isEmpty()&&GrapeCatalog.identity(p.fields[5]).equals(GrapeCatalog.identity(b.grapes))||window.isChecked())){
                        error("Identität oder Jahrgang geändert: Rebsorten/Trinkfenster zuerst entfernen oder neu prüfen.");return;
                    }
                    b.validate();dialog.dismiss();commitSerial(b);
                }catch(Exception e){error(e.getMessage());}
            }));
        });dialog.show();
    }
    private void scanPhoto(byte[] picture) {
        if(scanFields==null)return;
        final int token=++scanToken;
        Bitmap hi=pendingPicture!=null?BitmapFactory.decodeFile(scanPhotoFile().getAbsolutePath()):null;
        final Bitmap bitmap=hi!=null?hi:BitmapFactory.decodeByteArray(picture,0,picture.length);
        if(bitmap==null){error("Foto nicht lesbar.");return;}
        photoStatus.setText("Etikett wird lokal in zwei Durchgängen gelesen …");
        TextRecognizer recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        recognizer.process(InputImage.fromBitmap(bitmap,0)).addOnCompleteListener(task->{
            final String first=task.isSuccessful()?task.getResult().getText():"";
            if(!scanActive(token)){recognizer.close();bitmap.recycle();return;}
            Bitmap contrast=null;
            try{
                float scale=Math.min(1f,2000f/Math.max(bitmap.getWidth(),bitmap.getHeight()));
                int w=Math.max(1,Math.round(bitmap.getWidth()*scale)),h=Math.max(1,Math.round(bitmap.getHeight()*scale));
                contrast=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
                android.graphics.Canvas canvas=new android.graphics.Canvas(contrast);
                android.graphics.ColorMatrix matrix=new android.graphics.ColorMatrix();matrix.setSaturation(0);
                matrix.postConcat(new android.graphics.ColorMatrix(new float[]{1.35f,0,0,0,-35,0,1.35f,0,0,-35,0,0,1.35f,0,-35,0,0,0,1,0}));
                android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);
                paint.setColorFilter(new android.graphics.ColorMatrixColorFilter(matrix));
                canvas.drawBitmap(bitmap,null,new android.graphics.Rect(0,0,w,h),paint);
            }catch(RuntimeException e){if(contrast!=null)contrast.recycle();contrast=null;}finally{bitmap.recycle();}
            if(contrast==null){recognizer.close();finishScan(token,first);return;}
            final Bitmap second=contrast;
            recognizer.process(InputImage.fromBitmap(second,0)).addOnCompleteListener(t->{
                String both=first+(t.isSuccessful()?"\n"+t.getResult().getText():"");
                recognizer.close();second.recycle();finishScan(token,both);
            });
        });
    }
    private void finishScan(int token,String raw){
        if(!scanActive(token))return;refreshPhoto();
        LabelScan scan=new LabelScan(raw,Calendar.getInstance().get(Calendar.YEAR));
        lastScanQuery=scan.query;
        if(scan.lines.isEmpty()){new AlertDialog.Builder(this).setTitle("Kein Text erkannt").setMessage("Versuche ein frontales Foto ohne Spiegelungen oder die ChatGPT-Fotoanalyse.").setNegativeButton("Schliessen",null).setPositiveButton("ChatGPT",(d,w)->shareLabelPhoto()).show();return;}
        reviewScan(scan);
    }
    private void copyText(String text){
        ((android.content.ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Kellerklar",text));
    }
    private void shareLabelPhoto(){
        byte[] picture=labelPhoto();if(picture==null){error("Zuerst ein Etikettenfoto aufnehmen oder auswählen.");return;}
        new AlertDialog.Builder(this).setTitle("Foto mit ChatGPT analysieren")
            .setMessage("Der Analyseauftrag wird kopiert. Wähle ChatGPT im Android-Teilen-Menü, füge den Auftrag bei Bedarf ein und kopiere die JSON-Antwort. Kehre danach zurück und tippe auf «ChatGPT-Ergebnis einfügen». Falls ChatGPT nicht angezeigt wird, öffne es selbst und hänge das Foto an. Das Foto geht nur an die von dir gewählte App, nicht an ELID. Keine kostenpflichtige API.")
            .setNegativeButton("Abbrechen",null).setPositiveButton("Auftrag kopieren & Foto teilen",(d,w)->{
                try{
                    copyText(WineLabelProposal.prompt());
                    File file=sharePhotoFile();
                    if(pendingPicture!=null&&scanPhotoFile().isFile())
                        java.nio.file.Files.copy(scanPhotoFile().toPath(),file.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    else try(FileOutputStream out=new FileOutputStream(file)){out.write(picture);}
                    Uri uri=CameraFileProvider.shareUri(getPackageName());
                    Intent send=new Intent(Intent.ACTION_SEND).setType("image/jpeg");
                    send.putExtra(Intent.EXTRA_STREAM,uri);send.putExtra(Intent.EXTRA_TEXT,WineLabelProposal.prompt());
                    send.setClipData(ClipData.newRawUri("Etikettenfoto",uri));send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    Intent chooser=Intent.createChooser(send,"Etikettenfoto teilen");chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);chooser.setClipData(send.getClipData());startActivity(chooser);
                }catch(Exception e){error("Foto konnte nicht geteilt werden. Der Auftrag ist kopiert; ChatGPT kann auch manuell geöffnet werden.");}
            }).show();
    }
    private void importChatGptLabel(){
        EditText input=new EditText(this);input.setHint("JSON-Antwort einfügen");input.setMinLines(5);input.setMaxLines(10);
        android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
        if(clipboard.hasPrimaryClip()){
            ClipData clip=clipboard.getPrimaryClip();
            if(clip!=null&&clip.getItemCount()>0){CharSequence value=clip.getItemAt(0).getText();if(value!=null&&value.length()<=18000&&value.toString().contains("kellerklar-label-v1"))input.setText(value);}
        }
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("ChatGPT-Weindaten importieren").setView(input)
            .setNegativeButton("Abbrechen",null).setPositiveButton("Prüfen",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{WineLabelProposal p=WineLabelProposal.parse(val(input));dialog.dismiss();reviewLabelProposal(p);}
            catch(Exception e){input.setError("Keine gültige Kellerklar-JSON-Antwort. "+e.getMessage());}
        }));dialog.show();
    }
    private void reviewLabelProposal(WineLabelProposal p){
        if(scanFields==null)return;final EditText[] target=scanFields;
        String[] titles={"Weinname","Produzent","Jahrgang (Etikett)","Land","Region","Rebsorten","Weintyp","Flaschengrösse (ml)"};
        ScrollView view=new ScrollView(this);LinearLayout body=vertical();body.setPadding(dp(20),dp(10),dp(20),dp(10));view.addView(body);
        body.addView(label(p.source,13,WINE,true));if(!p.uncertainty.isEmpty())body.addView(label("Unsicherheit: "+p.uncertainty,13,SOON,true));
        body.addView(label("Prüfe die Weinidentität. Leere Vorschläge verändern die bisherigen Angaben nicht.",14,MUTED,false));gap(body,8);
        EditText[] fields=new EditText[8];List<Bottle> stock=db.list();
        for(int i=0;i<fields.length;i++){fields[i]=wineProposalField(body,titles[i],p.fields[i],i,stock);fields[i].setHint("Bisher: "+val(target[i]));}
        bindWineMemory(body,stock,fields);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Weindaten prüfen").setView(view).setNegativeButton("Abbrechen",null).setPositiveButton("Übernehmen",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(target!=scanFields){dialog.dismiss();return;}
            try{Bottle.year(val(fields[2]));Bottle.volume(val(fields[7]));}catch(Exception e){error(e.getMessage());return;}
            if(!p.fields[2].isEmpty()&&!val(fields[2]).equals(p.fields[2])&&!val(fields[5]).isEmpty()){
                error("Jahrgang geändert. Bitte Rebsortenvorschlag zuerst entfernen und neu prüfen.");return;
            }
            for(int i=0;i<fields.length;i++)if(!val(fields[i]).isEmpty())target[i].setText(val(fields[i]));
            scanSource.setText(p.source);
            if(!p.drinkFrom.isEmpty()&&scanDrinkFrom!=null&&scanDrinkUntil!=null&&
                p.fields[0].equals(val(target[0]))&&p.fields[1].equals(val(target[1]))&&p.fields[2].equals(val(target[2]))&&
                val(scanDrinkFrom).isEmpty()&&val(scanDrinkUntil).isEmpty()){
                scanDrinkFrom.setText(p.drinkFrom);scanDrinkUntil.setText(p.drinkUntil);
            }
            dialog.dismiss();
        }));dialog.show();
    }
    private void catalogDialog(EditText[] target,String initialQuery,String year){
        if(target==null||target!=scanFields)return;
        String existing=(val(target[1])+" "+val(target[0])+" "+val(target[2])).trim();
        String q=!initialQuery.isEmpty()?initialQuery:!existing.isEmpty()?existing:lastScanQuery;
        EditText input=new EditText(this);input.setText(q);input.setHint("Produzent und Weinname");input.setSingleLine(false);
        LinearLayout body=vertical();body.setPadding(dp(16),dp(10),dp(16),dp(10));
        body.addView(label("Nur der Suchtext wird an die kostenlose öffentliche Weindatenbank gesendet, keine Fotos oder Kellerdaten.",14,MUTED,false));body.addView(input);
        TextView credit=label(ElidCatalog.ATTRIBUTION+" · https://elid.wine",13,MUTED,false);credit.setAutoLinkMask(android.text.util.Linkify.WEB_URLS);credit.setText(credit.getText());body.addView(credit);
        new AlertDialog.Builder(this).setTitle("Weindatenbank abgleichen").setView(body).setNegativeButton("Abbrechen",null)
            .setPositiveButton("Suchen",(d,w)->catalogSearch(target,val(input),year)).show();
    }
    private void catalogSearch(EditText[] target,String query,String year){
        if(query.isEmpty()){error("Bitte Weinname oder Produzent eingeben.");return;}
        final int token=++scanToken;
        ProgressDialog busy=new ProgressDialog(this);busy.setMessage("Suche in ELID.wine …");busy.setCancelable(true);busy.setOnCancelListener(d->scanToken++);busy.show();
        new Thread(()->{
            try{
                List<ElidCatalog.Candidate> candidates=ElidCatalog.search(query);
                runOnUiThread(()->{if(!scanActive(token)||target!=scanFields)return;busy.dismiss();
                    if(candidates.isEmpty()){error("Kein Katalogtreffer. Versuch es mit Produzent und Weinname oder ChatGPT.");return;}
                    String[] labels=new String[candidates.size()];for(int i=0;i<labels.length;i++)labels[i]=candidates.get(i).label();
                    new AlertDialog.Builder(this).setTitle("Passenden Wein auswählen").setItems(labels,(d,w)->catalogLoad(target,candidates.get(w),year))
                        .setNegativeButton("Keiner passt",null).show();
                });
            }catch(Exception e){runOnUiThread(()->{if(scanActive(token)){busy.dismiss();error("Weindatenbank: "+e.getMessage());}});}
        }).start();
    }
    private void catalogLoad(EditText[] target,ElidCatalog.Candidate item,String year){
        final int token=++scanToken;ProgressDialog busy=new ProgressDialog(this);busy.setMessage("Weindaten werden geladen …");busy.setCancelable(true);busy.setOnCancelListener(d->scanToken++);busy.show();
        new Thread(()->{
            try{WineLabelProposal p=ElidCatalog.wine(item.id,year);
                if(!year.isEmpty())p.fields[2]=year;
                runOnUiThread(()->{if(scanActive(token)&&target==scanFields){busy.dismiss();reviewLabelProposal(p);}});
            }catch(Exception e){runOnUiThread(()->{if(scanActive(token)){busy.dismiss();error("Weindatenbank: "+e.getMessage());}});}
        }).start();
    }
    private EditText proposal(LinearLayout parent,String title,String value){return mountProposal(parent,title,value,new EditText(this));}
    private <T extends EditText> T mountProposal(LinearLayout parent,String title,String value,T field){
        parent.addView(label(title,13,MUTED,true));gap(parent,5);
        field.setSingleLine(true);field.setText(value);field.setTextColor(INK);field.setTextSize(16);field.setPadding(dp(12),dp(8),dp(12),dp(8));field.setMinHeight(dp(48));field.setBackground(surface(WHITE,12,LINE));
        parent.addView(field,new LinearLayout.LayoutParams(-1,-2));gap(parent,8);return field;
    }
    private AutoCompleteTextView proposalSuggest(LinearLayout parent,String title,String value,List<String> suggestions){
        AutoCompleteTextView field=mountProposal(parent,title,value,new AutoCompleteTextView(this));setSuggestions(field,suggestions);return field;
    }
    private String[] fieldValues(EditText[] fields){
        String[] result=new String[fields.length];for(int i=0;i<fields.length;i++)result[i]=val(fields[i]);return result;
    }
    private void bindWineMemory(LinearLayout parent,List<Bottle> stock,EditText[] fields){
        WineMemory memory=new WineMemory(stock);
        Button use=button("Bekannte Weindaten ergänzen",false,()->{});
        LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(-1,dp(48));size.topMargin=dp(8);parent.addView(use,size);
        Runnable refresh=()->{String[] values=memory.missing(fieldValues(fields));use.setVisibility(WineMemory.hasSuggestions(values)?View.VISIBLE:View.GONE);};
        use.setOnClickListener(v->{
            String[] values=memory.missing(fieldValues(fields));
            if(!WineMemory.hasSuggestions(values)){refresh.run();return;}
            String[] labels={"Weinname","Produzent","Jahrgang","Land","Region","Rebsorten","Weintyp","Flaschengrösse"};
            StringBuilder summary=new StringBuilder();
            for(int i=0;i<values.length;i++)if(!values[i].isEmpty()){if(summary.length()>0)summary.append("\n");summary.append(labels[i]).append(": ").append(values[i]);}
            new AlertDialog.Builder(this).setTitle("Aus deinem Keller übernehmen?").setMessage(summary+"\n\nNur leere Felder ergänzen. Jahrgang und Zusammensetzung bitte prüfen.")
                .setNegativeButton("Abbrechen",null).setPositiveButton("Ergänzen",(d,w)->{
                    for(int i=0;i<values.length;i++)if(!values[i].isEmpty()&&val(fields[i]).trim().isEmpty())fields[i].setText(values[i]);refresh.run();
                }).show();
        });
        for(EditText field:fields)field.addTextChangedListener(onTextChanged(refresh));
        if(fields[0] instanceof AutoCompleteTextView)fields[1].addTextChangedListener(onTextChanged(()->setSuggestions((AutoCompleteTextView)fields[0],memory.names(val(fields[1])))));
        if(fields[1] instanceof AutoCompleteTextView)fields[0].addTextChangedListener(onTextChanged(()->setSuggestions((AutoCompleteTextView)fields[1],memory.producers(val(fields[0])))));
        refresh.run();
    }
    private EditText wineProposalField(LinearLayout parent,String title,String value,int index,List<Bottle> stock){
        if(index==6)return wineTypeField(parent,value,false);
        if(index==5){
            MultiAutoCompleteTextView field=mountProposal(parent,title,value,new MultiAutoCompleteTextView(this));field.setTokenizer(GRAPE_TOKENS);setSuggestions(field,StemSuggestions.grapes(stock),true);return field;
        }
        List<String> suggestions=index==0?StemSuggestions.of(stock,b->b.name):index==1?StemSuggestions.of(stock,b->b.producer):index==3?StemSuggestions.countries(stock):index==4?StemSuggestions.regions(stock,""):index==2?StemSuggestions.of(stock,b->str(b.vintage)):StemSuggestions.of(stock,b->str(b.bottleMl));
        EditText field=proposalSuggest(parent,title,value,suggestions);if(index==2||index==7)field.setInputType(InputType.TYPE_CLASS_NUMBER);return field;
    }
    private void reviewScan(LabelScan scan) {
        if(scanFields==null)return;
        final EditText[] target=scanFields;
        ScrollView view=new ScrollView(this);LinearLayout body=vertical();
        body.setPadding(dp(20),dp(10),dp(20),dp(10));view.addView(body);
        body.addView(label("Wähle die passenden Zeilen und prüfe alle Vorschläge. Bestehende Angaben bleiben erhalten, sofern du hier nichts Neues auswählst.",14,MUTED,false));gap(body,12);
        ArrayList<String> lines=new ArrayList<>();lines.add("Nicht übernehmen");for(String line:scan.lines)lines.add(Bottle.autofillTitle(line));
        Spinner wine=spinner(body,"Weinname – Textzeile",lines,0);
        Spinner producer=spinner(body,"Produzent – Textzeile",lines,0);
        EditText year=proposal(body,"Jahrgang (Vorschlag)",val(target[2]).trim().isEmpty()?scan.year:"");
        year.setInputType(InputType.TYPE_CLASS_NUMBER);
        EditText country=wineProposalField(body,"Land (Vorschlag)",val(target[3]).trim().isEmpty()?scan.country:"",3,db.list());
        EditText region=wineProposalField(body,"Region (Vorschlag)",val(target[4]).trim().isEmpty()?scan.region:"",4,db.list());
        EditText grapes=wineProposalField(body,"Rebsorten",val(target[5]).isEmpty()?scan.grapes:"",5,db.list());
        EditText type=wineTypeField(body,val(target[6]).isEmpty()?scan.wineType:"",false);
        EditText size=proposal(body,"Flaschengrösse (ml)",scan.bottleMl);size.setInputType(InputType.TYPE_CLASS_NUMBER);
        body.addView(label("Unbekannte Angaben leer lassen.",13,MUTED,false));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Etikett prüfen").setView(view)
            .setNegativeButton("Nur Foto behalten",null).setPositiveButton("Übernehmen",null).create();
        addButton(body,"Weindatenbank abgleichen",false,()->{dialog.dismiss();catalogDialog(target,scan.query,scan.year);});
        List<Bottle> local=scan.localCandidates(db.list());
        if(!local.isEmpty())addButton(body,"Passende Weine aus Bestand",false,()->{
            String[] labels=new String[local.size()];for(int i=0;i<labels.length;i++)labels[i]=local.get(i).producer+" · "+local.get(i).name;
            new AlertDialog.Builder(this).setTitle("Wein aus Bestand bestätigen").setItems(labels,(d,i)->{
                Bottle b=local.get(i);dialog.dismiss();
                reviewLabelProposal(new WineLabelProposal(new String[]{b.name,b.producer,scan.year,b.country,b.region,
                    scan.year.equals(String.valueOf(b.vintage))?b.grapes:"",b.wineType,scan.bottleMl},"Eigener Kellerbestand","Identität und Jahrgang am Etikett prüfen."));
            }).setNegativeButton("Keiner passt",null).show();
        });
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(target!=scanFields){dialog.dismiss();return;}
            try{Bottle.year(val(year));Bottle.volume(val(size));}catch(IllegalArgumentException e){error(e.getMessage());return;}
            int a=wine.getSelectedItemPosition(),b=producer.getSelectedItemPosition();
            if(a>0)target[0].setText(lines.get(a));if(b>0)target[1].setText(lines.get(b));
            EditText[] proposals={year,country,region,grapes,type,size};
            for(int i=0;i<proposals.length;i++)if(!val(proposals[i]).trim().isEmpty())target[i+2].setText(val(proposals[i]).trim());
            if(val(scanSource).isEmpty())scanSource.setText("Etikett (Offline-OCR)");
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
    private void confirmBack() {if(!formDirty()){finishForm();return;}new AlertDialog.Builder(this).setTitle("Erfassung verlassen?").setMessage("Nicht gespeicherte Änderungen werden verworfen.").setNegativeButton("Weiter bearbeiten",null).setPositiveButton("Verwerfen",(d,w)->finishForm()).show();}
    @Override public void onBackPressed() { if(editing)confirmBack();else if(bulkMode)exitBulk();else if(racksPage||morePage||!dashboard||statistics){rememberInventory();racksPage=false;dashboard=true;statistics=false;history=false;dashboardRack=null;home();}else super.onBackPressed(); }
    private void backupMenu() {
        new AlertDialog.Builder(this).setTitle("Lokale Datensicherung")
            .setItems(new String[]{"Recherchedatei ergänzen (JSON)","Vollständiges Backup (JSON)","Excel-Liste (CSV, ohne Fotos)","Backup wiederherstellen"},(d,w)->{
                if(w==0)pickResearchFile(defaultResearchCellar());
                else if(w<3)exportChoices(w==1?EXPORT:CSV);
                else{
                    Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("application/json");i.addCategory(Intent.CATEGORY_OPENABLE);
                    startActivityForResult(i,IMPORT);
                }
            }).setNegativeButton("Schliessen",null).show();
    }
    private void exportChoices(int request){
        boolean downloads=android.os.Build.VERSION.SDK_INT>=29;
        String title=request==EXPORT?"Backup mit Fotos":"Excel-Liste ohne Fotos";
        String[] options=downloads?new String[]{"In Downloads speichern (empfohlen)","Anderen Speicherort auswählen","Datei teilen"}:
            new String[]{"Speicherort auswählen","Datei teilen"};
        new AlertDialog.Builder(this).setTitle(title+" – unverschlüsselt").setItems(options,(d,w)->{
            if(downloads&&w==0)startExport(request,null,true,false);
            else if(w==(downloads?1:0)){
                Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType(request==EXPORT?"application/json":"text/csv");i.addCategory(Intent.CATEGORY_OPENABLE);
                String stamp=new SimpleDateFormat("yyyyMMdd-HHmmss",Locale.ROOT).format(new Date());
                i.putExtra(Intent.EXTRA_TITLE,"Kellerklar-"+stamp+(request==EXPORT?".json":".csv"));
                try{startActivityForResult(i,request);}catch(Exception e){error("Dateiauswahl nicht verfügbar. Nutze «Datei teilen».");}
            }else startExport(request,null,false,true);
        }).setNegativeButton("Abbrechen",null).show();
    }
    private String exportSummary(BackupExport.Prepared export){
        return export.records+" Flaschendatensätze (inkl. Archiv) · "+
            android.text.format.Formatter.formatFileSize(this,export.bytes);
    }
    private void shareExport(BackupExport.Prepared export){
        try{
            BackupExport.sharedFile(getCacheDir(),export.file.getName());
            Uri uri=BackupFileProvider.uri(getPackageName(),export.file);
            Intent intent=new Intent(Intent.ACTION_SEND);
            intent.setType(export.mime());
            intent.putExtra(Intent.EXTRA_STREAM,uri);
            intent.setClipData(ClipData.newUri(getContentResolver(),export.file.getName(),uri));
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent,"Export speichern oder teilen"));
        }catch(Exception e){error("Datei konnte nicht geteilt werden. "+e.getMessage());}
    }
    /** Write, close, read back and compare the actual bytes, not provider metadata. */
    private void writeVerifiedExport(Uri uri,BackupExport.Prepared export)throws Exception{
        if(uri==null)throw new IOException("Kein Speicherort ausgewählt.");
        OutputStream stream;
        try{stream=getContentResolver().openOutputStream(uri,"rwt");}
        catch(IOException|IllegalArgumentException e){stream=getContentResolver().openOutputStream(uri,"wt");}
        try(OutputStream out=stream){export.copyTo(out);}
        IOException failure=null;
        // Cloud and document providers may commit shortly after closing the output stream.
        for(int attempt=0;attempt<3;attempt++){
            try(InputStream in=getContentResolver().openInputStream(uri)){
                export.verify(in);return;
            }catch(IOException e){failure=e;}
            if(attempt<2)Thread.sleep(350);
        }
        throw failure==null?new IOException("Zieldatei nicht verifiziert."):failure;
    }
    private void saveExportToDownloads(BackupExport.Prepared export)throws Exception{
        if(android.os.Build.VERSION.SDK_INT<29)throw new IOException("Downloads-Speicher auf diesem Gerät nicht verfügbar.");
        android.content.ContentValues values=new android.content.ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME,export.file.getName());
        values.put(MediaStore.MediaColumns.MIME_TYPE,export.mime());
        values.put(MediaStore.MediaColumns.RELATIVE_PATH,android.os.Environment.DIRECTORY_DOWNLOADS+"/Kellerklar");
        values.put(MediaStore.MediaColumns.IS_PENDING,1);
        Uri destination=getContentResolver().insert(MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),values);
        if(destination==null)throw new IOException("Download-Datei konnte nicht angelegt werden.");
        boolean published=false;
        try{
            writeVerifiedExport(destination,export);
            android.content.ContentValues ready=new android.content.ContentValues();ready.put(MediaStore.MediaColumns.IS_PENDING,0);
            if(getContentResolver().update(destination,ready,null,null)!=1)throw new IOException("Download-Datei konnte nicht freigegeben werden.");
            published=true;
        }finally{
            // Remove only the new incomplete row we created, not any existing backup.
            if(!published)try{getContentResolver().delete(destination,null,null);}catch(Exception ignored){}
        }
    }
    private void startExport(int request,Uri destination,boolean downloads,boolean share){
        ProgressDialog progress=new ProgressDialog(this);
        progress.setMessage("Export wird erstellt und geprüft …");progress.setCancelable(false);progress.show();
        new Thread(()->{
            BackupExport.Prepared staged=null;
            String failure=null;
            try(CellarDb storage=new CellarDb(getApplicationContext())){
                staged=BackupExport.prepare(getCacheDir(),request==EXPORT,
                    request==EXPORT?storage::exportBackup:storage::exportCsv);
                if(!share){
                    if(downloads)saveExportToDownloads(staged);else writeVerifiedExport(destination,staged);
                }
            }catch(Exception e){failure=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();}
            final BackupExport.Prepared export=staged;final String problem=failure;
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed()){
                    if(export!=null&&problem==null&&!share)export.file.delete();
                    return;
                }
                progress.dismiss();
                if(problem!=null){
                    if(export==null){error("Export fehlgeschlagen. Der Bestand wurde nicht verändert. "+problem);return;}
                    new AlertDialog.Builder(this).setTitle("Speichern nicht bestätigt")
                        .setMessage(exportSummary(export)+" wurden intern erstellt, die Zieldatei konnte aber nicht verifiziert werden. "+
                            "Der Bestand wurde nicht verändert. Teile oder speichere die Exportdatei jetzt über die Teilen-Funktion.\n\n"+problem)
                        .setNegativeButton("Schliessen",null).setPositiveButton("Datei teilen",(d,w)->shareExport(export)).show();
                }else if(share){
                    new AlertDialog.Builder(this).setTitle("Export erstellt")
                        .setMessage(exportSummary(export)+"\nDie Datei ist noch nicht extern gesichert. Wähle im nächsten Schritt einen sicheren Speicherort.")
                        .setNegativeButton("Abbrechen",(d,w)->export.file.delete())
                        .setPositiveButton("Datei teilen",(d,w)->shareExport(export)).show();
                }else{
                    export.file.delete();
                    new AlertDialog.Builder(this).setTitle("Export geprüft und gespeichert")
                        .setMessage(exportSummary(export)+(downloads?"\nDownloads / Kellerklar":"\nAm gewählten Speicherort")+
                            "\nDatei und Inhalt wurden nach dem Schreiben geprüft.")
                        .setPositiveButton("OK",null).show();
                }
            });
        },"verified-export").start();
    }
    private void transfer(Uri uri,int request){
        if(request!=IMPORT){startExport(request,uri,false,false);return;}
        ProgressDialog progress=new ProgressDialog(this);progress.setMessage("Sicherung wird wiederhergestellt …");
        progress.setCancelable(false);progress.show();
        new Thread(()->{
            String message;boolean ok=false;
            try(CellarDb storage=new CellarDb(getApplicationContext())){
                InputStream in=getContentResolver().openInputStream(uri);
                if(in==null)throw new IOException("Datei nicht lesbar.");
                try(Reader reader=new BufferedReader(new InputStreamReader(in,StandardCharsets.UTF_8))){
                    message=storage.restoreBackup(reader)+" Flaschen wiederhergestellt.";
                }
                ok=true;
            }catch(Exception e){message="Wiederherstellung fehlgeschlagen. Alter Bestand bleibt erhalten. "+e.getMessage();}
            final String result=message;final boolean success=ok;
            runOnUiThread(()->{if(isFinishing()||isDestroyed())return;progress.dismiss();
                if(success){researchPrefs().edit().clear().apply();cancelThumbnails(true);inventorySessions.clear();history=false;query="";selectedCellar=null;uiPrefs().edit().remove("selectedCellar").remove("lastIntakeCellar").apply();Arrays.fill(filters,null);maturityFilter=0;home();Toast.makeText(this,result,Toast.LENGTH_LONG).show();}
                else error(result);
            });
        },"backup-restore").start();
    }
    private byte[] image(Uri uri,File highResolution) throws IOException {
        int orientation=ExifInterface.ORIENTATION_NORMAL;
        try(InputStream in=getContentResolver().openInputStream(uri)){
            if(in!=null)orientation=new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL);
        }catch(IOException ignored){}
        BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;
        try(InputStream in=getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,opt);}
        if(opt.outWidth<=0||opt.outHeight<=0) throw new IOException("Bild konnte nicht gelesen werden.");
        int sample=1;while((Math.max(opt.outWidth,opt.outHeight)+(long)sample-1)/sample>4000)sample*=2;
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
            try(FileOutputStream hi=new FileOutputStream(highResolution)){bmp.compress(Bitmap.CompressFormat.JPEG,90,hi);}
            catch(IOException e){highResolution.delete();}
            float scale=Math.min(1f,(float)Bottle.MAX_PHOTO_SIDE/Math.max(bmp.getWidth(),bmp.getHeight()));
            if(scale<1){Bitmap small=Bitmap.createScaledBitmap(bmp,Math.max(1,Math.round(bmp.getWidth()*scale)),Math.max(1,Math.round(bmp.getHeight()*scale)),true);if(small!=bmp){bmp.recycle();bmp=small;}}
            for(int quality=90;quality>=45;quality-=15) {
                ByteArrayOutputStream out=new ByteArrayOutputStream();bmp.compress(Bitmap.CompressFormat.JPEG,quality,out);
                if(out.size()<=Bottle.MAX_PHOTO_BYTES&&out.size()>0)return out.toByteArray();
            }
            // Prefer a still readable smaller picture to discarding a large or detailed label.
            if(Math.max(bmp.getWidth(),bmp.getHeight())>1600){
                float smaller=1600f/Math.max(bmp.getWidth(),bmp.getHeight());
                Bitmap reduced=Bitmap.createScaledBitmap(bmp,Math.max(1,Math.round(bmp.getWidth()*smaller)),Math.max(1,Math.round(bmp.getHeight()*smaller)),true);
                if(reduced!=bmp){bmp.recycle();bmp=reduced;}
            }
            for(int quality=85;quality>=25;quality-=15) {
                ByteArrayOutputStream out=new ByteArrayOutputStream();bmp.compress(Bitmap.CompressFormat.JPEG,quality,out);
                if(out.size()<=Bottle.MAX_PHOTO_BYTES&&out.size()>0)return out.toByteArray();
            }
            throw new IOException("Bild ist zu gross. Bitte ein kleineres Foto auswählen.");
        } finally {bmp.recycle();}
    }
    private void processPhoto(Uri uri,boolean fromCamera){
        if(!editing||uri==null){if(fromCamera)cameraFile().delete();error("Kein Foto oder kein Erfassungsentwurf verfügbar.");return;}
        int token=++scanToken;
        ProgressDialog progress=new ProgressDialog(this);progress.setMessage("Etikettenfoto wird vorbereitet …");progress.setCancelable(false);progress.show();
        new Thread(()->{
            byte[] picture=null;String failure=null;File high=null;
            try{high=File.createTempFile("label-working-",".jpg",getCacheDir());picture=image(uri,high);}
            catch(Exception ex){failure=ex.getMessage()==null?"Etikettenfoto konnte nicht vorbereitet werden.":ex.getMessage();}
            final byte[] result=picture;final String errorText=failure;final File temp=high;
            runOnUiThread(()->{
                if(!scanActive(token)){if(temp!=null)temp.delete();if(!isDestroyed()&&!isFinishing())progress.dismiss();return;}
                progress.dismiss();if(fromCamera)cameraFile().delete();
                try{
                    if(result==null){if(temp!=null)temp.delete();error(errorText);return;}
                    try(FileOutputStream out=new FileOutputStream(draftPhoto())){out.write(result);}
                    scanPhotoFile().delete();
                    if(temp!=null&&(!temp.isFile()||!temp.renameTo(scanPhotoFile())))temp.delete();
                    pendingPicture=result;refreshPhoto();
                    boolean autoScan=scanAfterPhoto;scanAfterPhoto=false;
                    if((serialCapture||autoScan)&&aiReady())startAiScan();else if(autoScan)scanPhoto(result);
                }catch(Exception ex){error(ex.getMessage());}
                finally{if(temp!=null)temp.delete();}
            });
        },"label-photo").start();
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request==CAMERA)revokeUriPermission(CameraFileProvider.uri(getPackageName()),Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        if(result!=RESULT_OK){if(request==RESEARCH_IMPORT)researchImportPending=false;if(request==CAMERA)cameraFile().delete();if(request==CAMERA||request==PHOTO)scanAfterPhoto=false;
            if(request==EXPORT||request==CSV)Toast.makeText(this,"Speichern abgebrochen. Alternativ «In Downloads speichern» verwenden.",Toast.LENGTH_LONG).show();return;}
        Uri uri=data==null?null:data.getData();
        if(request==PHOTO||request==CAMERA){
            processPhoto(request==CAMERA?CameraFileProvider.uri(getPackageName()):uri,request==CAMERA);return;
        }
        try {
            if(request==RESEARCH_IMPORT){
                String cellar=researchImportCellar;boolean pending=researchImportPending;researchImportPending=false;
                if(!pending||uri==null){error("Keine gültige Recherchedatei gewählt.");return;}readResearchFile(uri,cellar);
            }else if(uri!=null&&request==MODEL_IMPORT)runModelSetup(uri);
            else if(request==EXPORT||request==CSV){
                if(uri==null)error("Dateiauswahl hat keinen Speicherort zurückgegeben. Nutze «In Downloads speichern» oder «Datei teilen».");
                else transfer(uri,request);
            }
            else if(uri!=null&&request==IMPORT){
                final Uri backupUri=uri;
                new AlertDialog.Builder(this).setTitle("Bestand ersetzen?")
                    .setMessage("Alle aktuellen Flaschen, Notizen und Fotos werden durch die Datei ersetzt. Exportiere zuerst ein Backup deines jetzigen Bestands.")
                    .setNegativeButton("Abbrechen",null).setPositiveButton("Wiederherstellen",(d,w)->transfer(backupUri,IMPORT)).show();
            }
        }catch(Exception e){error(e.getMessage());}
    }
    private void error(String msg) {new AlertDialog.Builder(this).setTitle("Hinweis").setMessage(msg==null?"Vorgang fehlgeschlagen.":msg).setPositiveButton("OK",null).show();}
}



