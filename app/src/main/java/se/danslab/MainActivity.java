package se.danslab;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.media.audiofx.Visualizer;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

public final class MainActivity extends Activity {
    private static final int BG=0xff10121d, PANEL=0xff1a1e2d, TEXT=0xfff0f2ff, MUTED=0xffa0a9c2, GREEN=0xffafa0ff, RED=0xffff8996, LINE=0xff2e3449, TILE=0xff252a3d;
    private static final String[] NAV={"Bibliotek","Spelare","Källor","Enhet","Filter"};
    private static final String COMMONS_ID="builtin:commons";
    private VideoFilters filters=VideoFilters.defaults();
    private LinearLayout filterPage;
    private EditText filterMin,filterMax,filterInclude,filterExclude,filterCategories;
    private CheckBox filterWordsAll,filterCategoriesAll,filterDanceOnly;
    private Spinner filterOrder;
    private Button pickSourcesButton;
    private TextView filterSummary,filterDraftSourcesLabel;
    private boolean draftAllSources=true;
    private Set<String> draftSources=new LinkedHashSet<>();
    private final ArrayList<String> savedCategories=new ArrayList<>();
    private LinearLayout libraryPage,sourcePage,categoryChips;
    private final LinearLayout[] navItems=new LinearLayout[NAV.length];private final TextView[] navLabels=new TextView[NAV.length];private final NavGlyph[] glyphs=new NavGlyph[NAV.length];
    private ScrollView scroll;
    private TextView pageTitle,libraryStatus,timeLabel,videoPlaceholder,releaseStatus;
    private int page=0, releaseEpoch=0;
    private java.io.File stagedApk;
    private String stagedDetails;
    private final ExecutorService releaseWorker=Executors.newSingleThreadExecutor();
    private static final int REQ_INSTALL_SETTINGS=42;
    private static final int REQ_AUDIO=40, REQ_BT=41;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final ArrayList<Catalog.Entry> list=new ArrayList<>();
    private final ArrayList<Catalog.Entry> allEntries=new ArrayList<>();
    private final ArrayList<Source> sources=new ArrayList<>();
    private static final class Source {
        final String name,url;final org.json.JSONObject mapping;
        Source(String n,String u){this(n,u,null);}Source(String n,String u,org.json.JSONObject m){name=n;url=u;mapping=m;}
    }
    private LinearLayout root, videoPage, devicePage, entries, devices;
    private EditText endpoint, token, category;
    private TextView feedStatus, currentTitle, mediaStatus, audioStatus, deviceStatus, levelLabel, motionText, soundText, bpmText, creditText;
    private ProgressBar motionBar, soundBar; private SeekBar seek, intensity;
    private TextureView texture; private MediaPlayer player;
    private Surface surface; private Visualizer visualizer;
    private Button play, send, stop, sourceInfo;
    private ToyBridge bt;
    private int selected=-1, motion=0;
    private int[] previousFrame; private boolean prepared=false, audioEnabled=false, foreground=false, deviceReady=false, dragging=false;
    private boolean closed=false; private int fetchEpoch=0;
    private final Runnable tick=new Runnable() { public void run() { if(foreground && !closed){ updateVideo(); ui.postDelayed(this,180); } } };
    @Override public void onCreate(Bundle b) {
        super.onCreate(b); getWindow().setStatusBarColor(BG); getWindow().setNavigationBarColor(BG);
        bt=ToyBridge.create(this); loadSources(); loadCategories(); loadFilters(); buildUI();
        if(!sources.isEmpty())fetchAll();else if(endpoint.getText().toString().trim().isEmpty())fetchCommons();else fetch();
    }
    private int dp(float x){return Math.round(x*getResources().getDisplayMetrics().density);}
    private GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private GradientDrawable bordered(int color,int radius){GradientDrawable d=shape(color,radius);d.setStroke(dp(1),LINE);return d;}
    private android.graphics.drawable.RippleDrawable ripple(int c,int radius){return new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x33ffffff),shape(c,radius),null);}
    private TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setLineSpacing(dp(2),1);return t;}
    private TextView title(String s,int size){TextView t=text(s,size,TEXT);t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return t;}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);r.setOrientation(LinearLayout.HORIZONTAL);return r;}
    private void gap(LinearLayout l,int n){View v=new View(this);l.addView(v,new LinearLayout.LayoutParams(1,dp(n)));}
    private void card(LinearLayout parent,LinearLayout child){child.setBackground(bordered(PANEL,20));child.setPadding(dp(16),dp(16),dp(16),dp(16));parent.addView(child,new LinearLayout.LayoutParams(-1,-2));}
    private Button button(String s,Runnable action,boolean primary){Button b=new Button(this);b.setAllCaps(false);b.setText(s);b.setTextSize(14);b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));b.setTextColor(new android.content.res.ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{MUTED,primary?BG:TEXT}));b.setBackground(ripple(primary?GREEN:TILE,14));b.setMinHeight(dp(48));b.setPadding(dp(12),dp(8),dp(12),dp(8));b.setOnClickListener(v->action.run());return b;}
    private void weighted(LinearLayout r,View v){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(3),0,dp(3),0);r.addView(v,lp);}
    private EditText field(String hint){EditText e=new EditText(this);e.setSingleLine(true);e.setTextColor(TEXT);e.setHintTextColor(MUTED);e.setHint(hint);e.setTextSize(15);e.setMinHeight(dp(50));e.setPadding(dp(13),dp(10),dp(13),dp(10));e.setBackground(bordered(BG,13));return e;}
    private ProgressBar meter(){ProgressBar p=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);p.setMax(100);p.setProgressTintList(android.content.res.ColorStateList.valueOf(GREEN));p.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(LINE));return p;}
    private final class NavGlyph extends View {
        final int index;final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);boolean active;
        NavGlyph(int index){super(MainActivity.this);this.index=index;}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);canvas.save();float scale=Math.min(getWidth(),getHeight())/24f;canvas.translate((getWidth()-24*scale)/2,(getHeight()-24*scale)/2);canvas.scale(scale,scale);
            paint.setColor(active?GREEN:MUTED);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.7f);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
            if(index==0){for(int y=3;y<=13;y+=10)for(int x=3;x<=13;x+=10)canvas.drawRoundRect(x,y,x+8,y+8,1.5f,1.5f,paint);}
            if(index==1){canvas.drawRoundRect(2.5f,4.5f,21.5f,19.5f,3,3,paint);Path t=new Path();t.moveTo(10,9);t.lineTo(15,12);t.lineTo(10,15);t.close();canvas.drawPath(t,paint);}
            if(index==2){canvas.drawLine(4,7,10,7,paint);canvas.drawLine(4,12,10,12,paint);canvas.drawLine(4,17,10,17,paint);canvas.drawLine(14,12,21,12,paint);canvas.drawLine(17.5f,8.5f,17.5f,15.5f,paint);}
            if(index==3){Path p=new Path();p.moveTo(7,7);p.lineTo(17,17);p.lineTo(12,21);p.lineTo(12,3);p.lineTo(17,7);p.lineTo(7,17);canvas.drawPath(p,paint);}
            if(index==4){canvas.drawLine(4,6,20,6,paint);canvas.drawLine(4,12,20,12,paint);canvas.drawLine(4,18,20,18,paint);paint.setStyle(Paint.Style.FILL);canvas.drawCircle(9,6,2.4f,paint);canvas.drawCircle(15,12,2.4f,paint);canvas.drawCircle(8,18,2.4f,paint);}
            canvas.restore();
        }
    }
    private void buildUI(){
        root=column();root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v,insets)->{v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());return insets.consumeSystemWindowInsets();});
        setContentView(root);root.requestApplyInsets();
        LinearLayout header=column();header.setPadding(dp(20),dp(12),dp(20),dp(8));root.addView(header);
        LinearLayout brand=row();TextView logo=text("◈",23,GREEN);brand.addView(logo);TextView word=title(" Danzlab",21);brand.addView(word);header.addView(brand);
        gap(header,7);pageTitle=title("Bibliotek",29);header.addView(pageTitle);
        scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);scroll.setVerticalScrollBarEnabled(false);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout content=column();content.setPadding(dp(18),dp(9),dp(18),dp(24));scroll.addView(content);
        libraryPage=column();videoPage=column();sourcePage=column();devicePage=column();filterPage=column();
        for(LinearLayout v:new LinearLayout[]{libraryPage,videoPage,sourcePage,devicePage,filterPage})content.addView(v,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout filter=column();card(libraryPage,filter);
        LinearLayout filterHead=row();TextView quick=title("Dina filter",18);filterHead.addView(quick,new LinearLayout.LayoutParams(0,-2,1));filterHead.addView(button("Alla filter",()->showPage(4),false));filter.addView(filterHead);gap(filter,4);
        filterSummary=text("",13,MUTED);filter.addView(filterSummary);updateFilterSummary();gap(filter,12);filter.addView(title("Kategorier",15));gap(filter,8);
        category=field("Salsa, hiphop, jazz …");category.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(1500)});
        category.setText(getPreferences(0).getString("category",""));filter.addView(category);
        gap(filter,9);LinearLayout categoryActions=row();weighted(categoryActions,button("Spara kategorier",()->saveCategories(),true));weighted(categoryActions,button("Rensa kategorier",()->category.setText(""),false));filter.addView(categoryActions);
        gap(filter,9);filter.addView(text("Tryck på sparade kategorier för att välja flera. Håll inne för att ta bort.",12,MUTED));gap(filter,7);
        HorizontalScrollView chipScroll=new HorizontalScrollView(this);chipScroll.setHorizontalScrollBarEnabled(false);categoryChips=row();chipScroll.addView(categoryChips);filter.addView(chipScroll);
        category.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(android.text.Editable s){
                getPreferences(0).edit().putString("category",s.toString()).apply();
                renderCategoryChips();if(!allEntries.isEmpty())applyCategory();
            }
        });
        renderCategoryChips();gap(libraryPage,18);
        LinearLayout listHead=row();TextView listing=title("Videor",21);listHead.addView(listing,new LinearLayout.LayoutParams(0,-2,1));
        listHead.addView(button("Uppdatera",()->fetchAll(),false));libraryPage.addView(listHead);gap(libraryPage,5);
        libraryStatus=text("Hämtar videor…",13,MUTED);libraryPage.addView(libraryStatus);gap(libraryPage,5);
        entries=column();libraryPage.addView(entries);
        gap(libraryPage,10);libraryPage.addView(button("Hantera videokällor",()->showPage(2),false));

        LinearLayout playerCard=column();card(videoPage,playerCard);
        currentTitle=title("Välj en video",20);playerCard.addView(currentTitle);gap(playerCard,12);
        FrameLayout screen=new FrameLayout(this);screen.setBackground(shape(0xff080910,15));screen.setClipToOutline(true);
        texture=new TextureView(this);screen.addView(texture,new FrameLayout.LayoutParams(-1,-1));
        videoPlaceholder=text("▶",42,GREEN);videoPlaceholder.setGravity(Gravity.CENTER);screen.addView(videoPlaceholder,new FrameLayout.LayoutParams(-1,-1));playerCard.addView(screen,new LinearLayout.LayoutParams(-1,dp(220)));
        texture.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){
            public void onSurfaceTextureAvailable(SurfaceTexture t,int w,int h){surface=new Surface(t);if(selected>=0 && player==null && videoPage.getVisibility()==View.VISIBLE)loadSelected();}
            public void onSurfaceTextureSizeChanged(SurfaceTexture t,int w,int h){fitVideo();}
            public boolean onSurfaceTextureDestroyed(SurfaceTexture t){releasePlayer(); if(surface!=null){surface.release();surface=null;}return true;}
            public void onSurfaceTextureUpdated(SurfaceTexture t){}
        });
        gap(playerCard,10);mediaStatus=text("Spela en video från biblioteket",13,MUTED);playerCard.addView(mediaStatus);
        seek=new SeekBar(this);seek.setMax(1000);playerCard.addView(seek);timeLabel=text("0:00 / 0:00",12,MUTED);timeLabel.setGravity(Gravity.END);playerCard.addView(timeLabel);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar s){dragging=true;}
            public void onProgressChanged(SeekBar s,int value,boolean user){if(user&&prepared&&player!=null)timeLabel.setText(clock((int)((long)player.getDuration()*value/1000))+" / "+clock(player.getDuration()));}
            public void onStopTrackingTouch(SeekBar s){dragging=false;if(prepared&&player!=null){try{player.seekTo((int)((long)player.getDuration()*s.getProgress()/1000));resetMetrics();}catch(Exception ignored){}}}
        });
        LinearLayout controls=row();weighted(controls,button("−10 s",()->seekBy(-10000),false));play=button("Spela",()->togglePlayback(),true);weighted(controls,play);weighted(controls,button("+10 s",()->seekBy(10000),false));playerCard.addView(controls);
        gap(playerCard,8);LinearLayout browse=row();weighted(browse,button("‹ Föregående",()->choose(selected-1),false));weighted(browse,button("Nästa ›",()->choose(selected+1),false));playerCard.addView(browse);
        gap(playerCard,8);playerCard.addView(button("Välj video i biblioteket",()->showPage(0),false));
        creditText=text("",12,MUTED);creditText.setVisibility(View.GONE);playerCard.addView(creditText);
        sourceInfo=button("Källa och licens",()->showCredits(),false);sourceInfo.setVisibility(View.GONE);playerCard.addView(sourceInfo);
        gap(videoPage,14);LinearLayout analysis=column();card(videoPage,analysis);analysis.addView(title("Rörelse & ljud",20));gap(analysis,11);
        motionText=text("Rörelsegrad  —",14,MUTED);analysis.addView(motionText);motionBar=meter();analysis.addView(motionBar);
        gap(analysis,7);soundText=text("Ljudnivå  —",14,MUTED);analysis.addView(soundText);soundBar=meter();analysis.addView(soundBar);gap(analysis,10);
        bpmText=title("Uppskattat tempo: —",16);analysis.addView(bpmText);
        audioStatus=text("Ljudanalys kräver Android-behörighet.",12,MUTED);analysis.addView(audioStatus);gap(analysis,10);
        analysis.addView(button("Aktivera / stäng av ljudanalys",()->toggleAudio(),false));

        LinearLayout catalog=column();card(sourcePage,catalog);catalog.addView(title("Videokataloger",20));gap(catalog,5);
        catalog.addView(text("Blandade videokällor och kataloger. Du väljer längd, kategori och andra visningsfilter på Filter-sidan.",13,MUTED));gap(catalog,12);
        catalog.addView(button("Gratis Wikimedia-katalog",()->fetchCommons(),true));gap(catalog,7);
        catalog.addView(button("Installera GitHub-källa / modul",()->importRepoDialog(),false));gap(catalog,7);
        LinearLayout savedActions=row();weighted(savedActions,button("Mina källor",()->chooseSource(false),false));weighted(savedActions,button("Hämta alla",()->fetchAll(),false));catalog.addView(savedActions);
        gap(catalog,14);catalog.addView(title("Befintligt video-API",16));gap(catalog,7);
        endpoint=field("https://din-server.se/v1/videos");endpoint.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
        endpoint.setText(getPreferences(0).getString("endpoint",""));catalog.addView(endpoint);
        gap(catalog,7);catalog.addView(button("Anslut färdigt API",()->apiWizardStart(),true));
        gap(catalog,7);LinearLayout sourceActions=row();weighted(sourceActions,button("Hämta sparad",()->fetch(),false));weighted(sourceActions,button("Spara källa",()->saveSource(),false));catalog.addView(sourceActions);gap(catalog,10);
        feedStatus=text("Välj en videokälla.",13,MUTED);catalog.addView(feedStatus);
        gap(sourcePage,14);LinearLayout install=column();card(sourcePage,install);
        install.addView(title("Installera GitHub-app",20));gap(install,5);install.addView(text("Installera en publicerad Android-release som en separat app. Godkänn både här och i Android.",13,MUTED));gap(install,12);
        install.addView(button("Lägg till repo",()->releaseRepoDialog(),true));gap(install,6);
        install.addView(button("Fortsätt förberedd installation",()->showStagedApproval(),false));gap(install,10);
        releaseStatus=text("Ingen installation pågår.",13,MUTED);install.addView(releaseStatus);
        gap(sourcePage,10);sourcePage.addView(text("Källkod som inte har byggts till APK kan inte installeras direkt. Installerade appar får inte tillgång till Danzlabs analys eller Bluetooth.",12,MUTED));

        LinearLayout deviceCard=column();card(devicePage,deviceCard);deviceCard.addView(title("Solace Pro",22));gap(deviceCard,5);
        deviceStatus=text(bt.available()?"Inte ansluten.":"SDK saknas – endast videoläge i denna version.",14,MUTED);deviceCard.addView(deviceStatus);gap(deviceCard,14);
        token=field("Lovense utvecklartoken");token.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);deviceCard.addView(token);gap(deviceCard,8);deviceCard.addView(button("Skaffa utvecklartoken",()->openLink("https://www.lovense.com/user/developer/info"),false));gap(deviceCard,9);
        deviceCard.addView(button("Sök Bluetooth-enhet",()->scan(),true));devices=column();deviceCard.addView(devices);
        gap(devicePage,14);LinearLayout control=column();card(devicePage,control);
        control.addView(title("Manuell styrning",20));control.addView(text("Fristående från video- och ljudanalysen.",13,MUTED));gap(control,12);
        levelLabel=title("Nivå 0 / 20",18);control.addView(levelLabel);intensity=new SeekBar(this);intensity.setMax(20);intensity.setProgress(0);control.addView(intensity);
        intensity.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int n,boolean user){levelLabel.setText("Nivå "+n+" / 20");}
            public void onStartTrackingTouch(SeekBar s){} public void onStopTrackingTouch(SeekBar s){}
        });
        send=button("Skicka vald nivå manuellt",()->{if(deviceReady&&foreground)bt.manual(intensity.getProgress());},true);
        stop=button("STOPP",()->{bt.stop();intensity.setProgress(0);},false);stop.setTextColor(RED);control.addView(send);gap(control,8);control.addView(stop);setDeviceReady(false);gap(control,8);
        control.addView(text("Stopp försöks när du lämnar sidan. Använd enhetens fysiska avstängning om anslutningen bryts.",12,MUTED));

        buildFiltersPage();
        View divider=new View(this);divider.setBackgroundColor(LINE);root.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));
        LinearLayout nav=row();nav.setBackgroundColor(BG);nav.setPadding(dp(6),dp(7),dp(6),dp(5));root.addView(nav,new LinearLayout.LayoutParams(-1,dp(66)));
        for(int i=0;i<NAV.length;i++){final int index=i;LinearLayout item=column();item.setGravity(Gravity.CENTER);item.setPadding(0,dp(4),0,dp(4));item.setContentDescription(NAV[i]);item.setFocusable(true);
            NavGlyph glyph=new NavGlyph(i);item.addView(glyph,new LinearLayout.LayoutParams(dp(24),dp(24)));
            TextView label=text(NAV[i],11,MUTED);label.setGravity(Gravity.CENTER);item.addView(label);item.setOnClickListener(v->showPage(index));
            navItems[i]=item;navLabels[i]=label;glyphs[i]=glyph;weighted(nav,item);}
        showPage(0);
    }
    private void showPage(int next){
        if(page==1&&next!=1)pauseVideo();
        if(page==3&&next!=3){bt.stop();intensity.setProgress(0);}
        if(next!=page){View focused=getCurrentFocus();if(focused!=null){((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(focused.getWindowToken(),0);focused.clearFocus();}}
        if(next==4&&page!=4)loadFilterDraft();
        page=next;pageTitle.setText(NAV[next]);
        LinearLayout[] pages={libraryPage,videoPage,sourcePage,devicePage,filterPage};
        for(int i=0;i<pages.length;i++){boolean active=i==next;pages[i].setVisibility(active?View.VISIBLE:View.GONE);navItems[i].setBackground(ripple(active?TILE:BG,14));navItems[i].setSelected(active);navLabels[i].setTextColor(active?GREEN:MUTED);glyphs[i].active=active;glyphs[i].invalidate();}
        scroll.post(()->scroll.scrollTo(0,0));
    }
    private void loadFilters(){
        android.content.SharedPreferences prefs=getPreferences(0);
        try{
            filters=new VideoFilters(prefs.getInt("filterMin",VideoFilters.DEFAULT_MIN),prefs.getInt("filterMax",0),
                prefs.getString("filterInclude",""),prefs.getString("filterExclude",""),prefs.getBoolean("filterWordsAll",true),
                prefs.getBoolean("filterCategoriesAll",false),prefs.getBoolean("filterAllSources",true),
                prefs.getStringSet("filterSources",Collections.emptySet()),prefs.getInt("filterOrder",0),prefs.getLong("filterSeed",0),prefs.getBoolean("filterDanceOnly",true));
        }catch(Exception e){filters=VideoFilters.defaults();}
    }
    private void persistFilters(){
        getPreferences(0).edit().putInt("filterMin",filters.minimumMinutes).putInt("filterMax",filters.maximumMinutes)
            .putString("filterInclude",filters.include).putString("filterExclude",filters.exclude)
            .putBoolean("filterWordsAll",filters.requireAllWords).putBoolean("filterCategoriesAll",filters.requireAllCategories)
            .putBoolean("filterAllSources",filters.allSources).putStringSet("filterSources",new HashSet<>(filters.sources))
            .putInt("filterOrder",filters.order).putLong("filterSeed",filters.seed).putBoolean("filterDanceOnly",filters.danceOnly).apply();
    }
    private void updateFilterSummary(){
        if(filterSummary==null)return;
        String suffix=filters.include.isEmpty()&&filters.exclude.isEmpty()?"":" · Sökord aktiva";
        filterSummary.setText((filters.danceOnly?"Dans":"Alla kategorier")+" · "+filters.durationLabel()+" · "+filters.sourceLabel()+" · "+VideoFilters.SORT_LABELS[filters.order]+suffix);
    }
    private CheckBox check(String label){CheckBox c=new CheckBox(this);c.setText(label);c.setTextColor(TEXT);c.setTextSize(14);c.setMinHeight(dp(44));c.setButtonTintList(android.content.res.ColorStateList.valueOf(GREEN));return c;}
    private void buildFiltersPage(){
        LinearLayout length=column();card(filterPage,length);length.addView(title("Videolängd",20));gap(length,5);
        length.addView(text("Min och max i minuter. 0 eller tomt innebär ingen gräns.",13,MUTED));gap(length,12);
        LinearLayout bounds=row();LinearLayout minBox=column();minBox.addView(title("Minsta",13));filterMin=field("15");filterMin.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);filterMin.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(5)});minBox.addView(filterMin);
        LinearLayout maxBox=column();maxBox.addView(title("Högsta",13));filterMax=field("Ingen gräns");filterMax.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);filterMax.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(5)});maxBox.addView(filterMax);weighted(bounds,minBox);weighted(bounds,maxBox);length.addView(bounds);gap(length,9);
        LinearLayout presets=row();weighted(presets,button("Alla",()->{filterMin.setText("0");filterMax.setText("0");},false));weighted(presets,button("15+",()->{filterMin.setText("15");filterMax.setText("0");},false));weighted(presets,button("30+",()->{filterMin.setText("30");filterMax.setText("0");},false));length.addView(presets);

        gap(filterPage,13);LinearLayout words=column();card(filterPage,words);words.addView(title("Kategorier och sökord",20));gap(words,8);
        filterDanceOnly=check("Visa bara dansvideor");words.addView(filterDanceOnly);gap(words,5);words.addView(title("Kategorier",14));filterCategories=field("Salsa, hiphop, träning …");filterCategories.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(1500)});words.addView(filterCategories);
        filterCategoriesAll=check("Alla valda kategorier ska matcha");words.addView(filterCategoriesAll);gap(words,9);
        words.addView(title("Inkludera ord eller fraser",14));filterInclude=field("Till exempel nybörjare, lektion");filterInclude.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(1500)});words.addView(filterInclude);
        filterWordsAll=check("Alla inkluderade sökord ska matcha");words.addView(filterWordsAll);gap(words,9);
        words.addView(title("Uteslut ord eller fraser",14));filterExclude=field("Till exempel reklam, trailer");filterExclude.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(1500)});words.addView(filterExclude);gap(words,6);
        words.addView(text("Separera med komma. Uteslutna ord går alltid före inkluderade. Matchningen använder titel och dansstil från API:t.",12,MUTED));

        gap(filterPage,13);LinearLayout sourceCard=column();card(filterPage,sourceCard);sourceCard.addView(title("Visa från källor",20));gap(sourceCard,6);
        filterDraftSourcesLabel=text("Alla källor",14,MUTED);sourceCard.addView(filterDraftSourcesLabel);gap(sourceCard,8);
        LinearLayout sourceActions=row();pickSourcesButton=button("Välj källor",()->chooseFilterSources(),true);weighted(sourceActions,pickSourcesButton);weighted(sourceActions,button("Alla källor",()->{draftAllSources=true;draftSources.clear();updateDraftSources();},false));sourceCard.addView(sourceActions);
        gap(sourceCard,6);sourceCard.addView(text("Välj vilka redan hämtade kataloger som får visas. Uppdatera biblioteket för att hämta nya poster.",12,MUTED));

        gap(filterPage,13);LinearLayout ordering=column();card(filterPage,ordering);ordering.addView(title("Sortera resultat",20));gap(ordering,8);
        filterOrder=new Spinner(this);ArrayAdapter<String> sortAdapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,VideoFilters.SORT_LABELS);
        sortAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);filterOrder.setAdapter(sortAdapter);filterOrder.setMinimumHeight(dp(48));filterOrder.setBackground(bordered(TILE,12));ordering.addView(filterOrder);
        gap(filterPage,14);filterPage.addView(button("Spara och visa resultat",()->saveFilterDraft(),true));gap(filterPage,7);filterPage.addView(button("Återställ till standard",()->resetFilters(),false));
        gap(filterPage,11);filterPage.addView(text("Katalogen måste fortfarande innehålla kompatibelt, klassificerat icke-sexuellt innehåll och en giltig videolänk. Filtren kan inte ändra den grundkontrollen.",12,MUTED));
    }
    private void loadFilterDraft(){
        filterMin.setText(String.valueOf(filters.minimumMinutes));filterMax.setText(filters.maximumMinutes==0?"":String.valueOf(filters.maximumMinutes));
        filterCategories.setText(category.getText().toString());filterInclude.setText(filters.include);filterExclude.setText(filters.exclude);
        filterWordsAll.setChecked(filters.requireAllWords);filterCategoriesAll.setChecked(filters.requireAllCategories);filterDanceOnly.setChecked(filters.danceOnly);
        filterOrder.setSelection(filters.order);draftAllSources=filters.allSources;draftSources=new LinkedHashSet<>(filters.sources);updateDraftSources();
    }
    private void updateDraftSources(){filterDraftSourcesLabel.setText(draftAllSources?"Alla källor":draftSources.isEmpty()?"Inga valda källor":draftSources.size()+" källor valda");}
    private String sourceName(String id){
        if(COMMONS_ID.equals(id))return "Wikimedia Commons";
        for(Source source:sources)if(source.url.equals(id))return source.name;
        try{return new java.net.URL(id).getHost();}catch(Exception e){return "Videokälla";}
    }
    private void chooseFilterSources(){
        LinkedHashMap<String,String> available=new LinkedHashMap<>();available.put(COMMONS_ID,"Wikimedia Commons");
        for(Source source:sources)available.put(source.url,source.name);
        for(Catalog.Entry entry:allEntries)if(!entry.originId.isEmpty())available.putIfAbsent(entry.originId,entry.originName);
        for(String id:draftSources)available.putIfAbsent(id,sourceName(id));
        if(!endpoint.getText().toString().trim().isEmpty()){String id=endpoint.getText().toString().trim();try{Catalog.secureUrl(id);available.putIfAbsent(id,sourceName(id));}catch(Exception ignored){}}
        ArrayList<String> ids=new ArrayList<>(available.keySet());String[] labels=available.values().toArray(new String[0]);boolean[] checked=new boolean[ids.size()];
        for(int i=0;i<ids.size();i++)checked[i]=draftAllSources||draftSources.contains(ids.get(i));
        new android.app.AlertDialog.Builder(this).setTitle("Välj videokällor").setMultiChoiceItems(labels,checked,(d,which,selected)->checked[which]=selected)
            .setNegativeButton("Avbryt",null).setPositiveButton("Använd",(d,w)->{
                draftAllSources=false;draftSources.clear();for(int i=0;i<ids.size();i++)if(checked[i])draftSources.add(ids.get(i));updateDraftSources();
            }).show();
    }
    private static int parseMinutes(EditText field){
        String value=field.getText().toString().trim();if(value.isEmpty())return 0;
        try{return Integer.parseInt(value);}catch(NumberFormatException e){throw new IllegalArgumentException("Ange minuter som heltal mellan 0 och 14400.");}
    }
    private void saveFilterDraft(){
        try{
            filters=new VideoFilters(parseMinutes(filterMin),parseMinutes(filterMax),filterInclude.getText().toString().trim(),filterExclude.getText().toString().trim(),
                filterWordsAll.isChecked(),filterCategoriesAll.isChecked(),draftAllSources,draftSources,filterOrder.getSelectedItemPosition(),new Random().nextLong(),filterDanceOnly.isChecked());
            persistFilters();updateFilterSummary();String active=String.join(", ",CategoryFilters.parse(filterCategories.getText().toString()));
            // The library field and advanced form share one saved category filter.
            category.setText(active);if(allEntries.isEmpty())applyCategory();showPage(0);
        }catch(Exception e){Toast.makeText(this,message(e),Toast.LENGTH_LONG).show();}
    }
    private void resetFilters(){
        filters=VideoFilters.defaults();persistFilters();updateFilterSummary();category.setText("");if(allEntries.isEmpty())applyCategory();loadFilterDraft();
        Toast.makeText(this,"Standardfilter återställda. Sparade kategorier finns kvar.",Toast.LENGTH_SHORT).show();
    }
    private void loadCategories(){
        try{org.json.JSONArray a=new org.json.JSONArray(getPreferences(0).getString("savedCategories","[]"));for(int i=0;i<a.length()&&savedCategories.size()<CategoryFilters.MAX;i++){String value=a.getString(i);if(!value.isEmpty()&&!CategoryFilters.has(savedCategories,value))savedCategories.add(value);}}
        catch(Exception ignored){}
    }
    private void persistCategories(){getPreferences(0).edit().putString("savedCategories",new org.json.JSONArray(savedCategories).toString()).apply();}
    private void saveCategories(){
        ArrayList<String> entered=CategoryFilters.parse(category.getText().toString());
        if(entered.isEmpty()){Toast.makeText(this,"Skriv minst en kategori först.",Toast.LENGTH_SHORT).show();return;}
        int added=0;for(String c:entered)if(!CategoryFilters.has(savedCategories,c)&&savedCategories.size()<CategoryFilters.MAX){savedCategories.add(c);added++;}
        persistCategories();category.setText(String.join(", ",entered));renderCategoryChips();
        Toast.makeText(this,added>0?added+" kategorier sparade":savedCategories.size()>=CategoryFilters.MAX?"Högst 40 sparade kategorier.":"Kategorierna är redan sparade.",Toast.LENGTH_SHORT).show();
    }
    private void renderCategoryChips(){
        categoryChips.removeAllViews();ArrayList<String> active=CategoryFilters.parse(category.getText().toString());
        if(savedCategories.isEmpty()){categoryChips.addView(text("Inga sparade kategorier ännu.",12,MUTED));return;}
        for(String c:savedCategories){boolean selected=CategoryFilters.has(active,c);Button chip=button((selected?"✓  ":"")+c,()->category.setText(CategoryFilters.toggle(category.getText().toString(),c)),selected);
            chip.setContentDescription(c+(selected?", valt":", ej valt"));chip.setMinHeight(dp(44));chip.setOnLongClickListener(v->{new android.app.AlertDialog.Builder(this).setTitle("Ta bort "+c+"?").setMessage("Kategorin tas bort från dina sparade filter.").setNegativeButton("Avbryt",null).setPositiveButton("Ta bort",(d,w)->{
                savedCategories.remove(c);persistCategories();ArrayList<String> chosen=CategoryFilters.parse(category.getText().toString());chosen.removeIf(value->value.equalsIgnoreCase(c));category.setText(String.join(", ",chosen));renderCategoryChips();}).show();return true;});
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);lp.setMargins(0,0,dp(7),0);categoryChips.addView(chip,lp);}
    }
    private static String clock(int ms){int s=Math.max(0,ms/1000);return String.format(Locale.ROOT,"%d:%02d",s/60,s%60);}
    private void seekBy(int amount){if(prepared&&player!=null){try{int pos=Math.max(0,Math.min(player.getDuration(),player.getCurrentPosition()+amount));player.seekTo(pos);resetMetrics();timeLabel.setText(clock(pos)+" / "+clock(player.getDuration()));seek.setProgress((int)(pos*1000L/player.getDuration()));}catch(Exception ignored){}}}
    private void setFeedStatus(String status){feedStatus.setText(status);libraryStatus.setText(status);}
    private void loadSources(){
        try{
            org.json.JSONArray a=new org.json.JSONArray(getPreferences(0).getString("sources","[]"));
            for(int i=0;i<a.length();i++){
                org.json.JSONObject o=a.getJSONObject(i);
                sources.add(new Source(o.getString("name"),o.getString("url"),o.optJSONObject("mapping")));
            }
        }catch(Exception ignored){sources.clear();}
    }
    private void persistSources(){
        org.json.JSONArray a=new org.json.JSONArray();
        for(Source source:sources){org.json.JSONObject o=new org.json.JSONObject();try{o.put("name",source.name);o.put("url",source.url);if(source.mapping!=null)o.put("mapping",source.mapping);a.put(o);}catch(Exception ignored){}}
        getPreferences(0).edit().putString("sources",a.toString()).apply();
    }
    private void importRepoDialog(){
        EditText link=field("https://github.com/ägare/repo.git");
        link.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
        LinearLayout content=column();content.setPadding(dp(20),dp(10),dp(20),0);content.addView(link);
        new android.app.AlertDialog.Builder(this).setTitle("Installera GitHub-källa")
            .setMessage("Danzlab kan installera kompatibla API-adaptermoduler och katalogkonfigurationer inuti appen. För en separat APK använder du Installera GitHub-app.")
            .setView(content).setNegativeButton("Avbryt",null).setPositiveButton("Undersök",(d,w)->resolveRepo(link.getText().toString())).show();
    }
    private void resolveRepo(String raw){
        final int epoch=++fetchEpoch;setFeedStatus("Kontrollerar GitHub-repot…");
        worker.execute(()->{
            try{
                GithubCatalog.Resolved result=GithubCatalog.resolve(raw);
                ui.post(()->{if(closed||epoch!=fetchEpoch)return;setFeedStatus("Kompatibel GitHub-källa hittad.");
                    new android.app.AlertDialog.Builder(this).setTitle((result.mapping!=null?"Installera modul: ":"Lägg till ")+result.name)
                        .setMessage(result.kind+" från "+result.repo+"\n\n"+result.url+(result.mapping==null?"":"\n\nModulens fältmappning:\n"+result.mapping.toString())+"\n\nKlassificerat icke-sexuellt innehåll visas enligt dina filter. Ingen extern kod körs.")
                        .setNegativeButton("Avbryt",null).setPositiveButton(result.mapping==null?"Spara och hämta":"Godkänn modul",(d,w)->{
                            for(int i=sources.size()-1;i>=0;i--)if(sources.get(i).url.equals(result.url))sources.remove(i);
                            sources.add(new Source(result.name,result.url,result.mapping));persistSources();endpoint.setText(result.url);fetch();
                        }).show();
                });
            }catch(Exception e){ui.post(()->{if(!closed&&epoch==fetchEpoch){
                setFeedStatus("GitHub: "+e.getMessage());
                new android.app.AlertDialog.Builder(this).setTitle("Kunde inte importera repot").setMessage(e.getMessage()).setPositiveButton("OK",null).show();
            }});}
        });
    }
    private void apiWizardStart(){
        EditText urlField=field("https://exempel.se/api/videos");
        urlField.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
        urlField.setText(endpoint.getText().toString());
        LinearLayout content=column();content.setPadding(dp(20),dp(10),dp(20),0);content.addView(urlField);
        new android.app.AlertDialog.Builder(this).setTitle("Anslut ett befintligt API")
            .setMessage("Ange en HTTPS-adress som returnerar videodata i JSON. Danzlab föreslår en fältmappning, även för API:er med många olika kategorier. Du behöver inte skapa ett nytt repo.")
            .setView(content).setNegativeButton("Avbryt",null).setPositiveButton("Undersök",(d,w)->inspectApi(urlField.getText().toString().trim())).show();
    }
    private void inspectApi(String raw){
        final String url;try{url=Catalog.secureUrl(raw).toString();}catch(Exception e){setFeedStatus("Ange en giltig HTTPS-adress.");return;}
        int epoch=++fetchEpoch;setFeedStatus("Undersöker API-strukturen…");
        worker.execute(()->{
            try{Object doc=Catalog.fetchDocument(url);org.json.JSONObject guess=CatalogModule.suggest(doc);
                ui.post(()->{if(!closed&&epoch==fetchEpoch){setFeedStatus("API läst. Granska föreslagna fält.");editApiMapping(url,guess,doc);}});
            }catch(Exception e){ui.post(()->{if(!closed&&epoch==fetchEpoch){setFeedStatus("API kunde inte läsas: "+message(e));new android.app.AlertDialog.Builder(this).setTitle("API kunde inte läsas").setMessage(message(e)+"\n\nAdressen behöver returnera JSON och vara åtkomlig utan inloggning.").setPositiveButton("OK",null).show();}});}
        });
    }
    private void editApiMapping(String url,org.json.JSONObject guess,Object doc){
        LinearLayout content=column();content.setPadding(dp(20),dp(8),dp(20),dp(12));
        ScrollView editor=new ScrollView(this);editor.addView(content);
        EditText name=field("Källnamn");try{name.setText(new java.net.URL(url).getHost());}catch(Exception ignored){}
        content.addView(title("Namn",14));content.addView(name);gap(content,8);
        content.addView(text("Kontrollera fältnamnen som API:et använder. Punktnotation är tillåten, t.ex. media.url. För en JSON-lista i roten används $.",13,MUTED));gap(content,10);
        String[] keys={"items","title","stream_url","duration_seconds","content_class","category","safety_rating","dance_style"};
        String[] labels={"Lista med videor","Titel","Direkt videolänk","Videolängd","Klassificering (alternativ 1)","Kategori (alternativ 2)","Innehålls-/åldersklassning (alternativ 2)","Dansstil (valfritt)"};
        EditText[] fields=new EditText[keys.length];
        for(int i=0;i<keys.length;i++){content.addView(title(labels[i],14));fields[i]=field(keys[i]);fields[i].setText(guess.optString(keys[i],""));content.addView(fields[i]);gap(content,9);}
        content.addView(title("Längdenhet",14));Spinner units=new Spinner(this);String[] unitLabels={"Sekunder","Millisekunder","Minuter"},unitKeys={"seconds","milliseconds","minutes"};
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,unitLabels);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);units.setAdapter(adapter);
        int selectedUnit=Arrays.asList(unitKeys).indexOf(guess.optString("duration_unit","seconds"));units.setSelection(Math.max(0,selectedUnit));content.addView(units);
        gap(content,10);content.addView(text("Välj antingen klassificeringsfält med explicit nonsexual_dance eller nonsexual_video, eller både kategori och allmän innehållsklassning. Okänd klassning visas inte. Ingen åtkomst till API:ets kod eller lösenord behövs.",12,MUTED));
        android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this).setTitle("Granska API-mappning").setView(editor).setNegativeButton("Avbryt",null).setPositiveButton("Testa och spara",null).create();
        dialog.setOnShowListener(d->dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{
                org.json.JSONObject mapping=new org.json.JSONObject();for(int i=0;i<keys.length;i++){String value=fields[i].getText().toString().trim();if(!value.isEmpty())mapping.put(keys[i],value);}
                mapping.put("duration_unit",unitKeys[units.getSelectedItemPosition()]);CatalogModule module=new CatalogModule(mapping);org.json.JSONArray normalized=module.normalize(doc);
                String label=name.getText().toString().trim();final String labelFinal=label.isEmpty()?"Video-API":label;
                new android.app.AlertDialog.Builder(this).setTitle("Spara API-adapter")
                    .setMessage("API:et innehåller "+normalized.length()+" klassificerade videoposter med känd längd i det hämtade svaret. Endast direkta HTTPS-videolänkar kan spelas. Spara modulen i Danzlab?")
                    .setNegativeButton("Tillbaka",null).setPositiveButton("Godkänn och spara",(x,y)->{
                        for(int i=sources.size()-1;i>=0;i--)if(sources.get(i).url.equals(url))sources.remove(i);
                        sources.add(new Source(labelFinal,url,module.mapping));persistSources();endpoint.setText(url);dialog.dismiss();fetch();
                    }).show();
            }catch(Exception e){Toast.makeText(this,message(e),Toast.LENGTH_LONG).show();}
        }));dialog.show();
    }
    private boolean releaseBusy=false;
    private void releaseRepoDialog(){
        if(releaseBusy){Toast.makeText(this,"En GitHub-förfrågan pågår.",Toast.LENGTH_SHORT).show();return;}
        EditText link=field("https://github.com/ägare/repo");
        link.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
        LinearLayout content=column();content.setPadding(dp(20),dp(10),dp(20),0);content.addView(link);
        new android.app.AlertDialog.Builder(this).setTitle("Installera från GitHub")
            .setMessage("Ange en offentlig repo-adress. Appen letar efter APK-filer i den senaste stabila releasen. Ingen källkod körs i Danzlab.")
            .setView(content).setNegativeButton("Avbryt",null).setPositiveButton("Undersök",(d,w)->findRelease(link.getText().toString())).show();
    }
    private void findRelease(String link){
        if(releaseBusy)return;releaseBusy=true;final int epoch=++releaseEpoch;
        releaseStatus.setText("Letar efter en publicerad Android-release…");
        releaseWorker.execute(()->{
            try{
                ArrayList<GithubReleases.Asset> assets=GithubReleases.latest(link);
                ui.post(()->{if(closed||epoch!=releaseEpoch)return;releaseBusy=false;releaseStatus.setText(assets.size()+" APK-filer hittades · "+assets.get(0).tag);
                    String[] labels=new String[assets.size()];for(int i=0;i<labels.length;i++)labels[i]=assets.get(i).label();
                    new android.app.AlertDialog.Builder(this).setTitle(assets.get(0).repo+" · "+assets.get(0).tag)
                        .setItems(labels,(d,n)->confirmDownload(assets.get(n))).setNegativeButton("Avbryt",null).show();
                });
            }catch(Exception e){ui.post(()->{if(!closed&&epoch==releaseEpoch){releaseBusy=false;releaseStatus.setText("GitHub: "+message(e));new android.app.AlertDialog.Builder(this).setTitle("Ingen installerbar release").setMessage(message(e)).setPositiveButton("OK",null).show();}});}
        });
    }
    private static String message(Exception e){return e.getMessage()==null?"Åtgärden misslyckades.":e.getMessage();}
    private void confirmDownload(GithubReleases.Asset asset){
        new android.app.AlertDialog.Builder(this).setTitle("Förbered APK")
            .setMessage(asset.repo+"\nVersion: "+asset.tag+"\nFil: "+asset.label()+"\n\n"+(asset.sha256.isEmpty()?"Ingen SHA-256 publicerad av GitHub.": "GitHubs publicerade SHA-256 kontrolleras.")+"\n\nFilen hämtas till appens privata cache. Installera endast kod från en utgivare du litar på.")
            .setNegativeButton("Avbryt",null).setNeutralButton("Granska repot",(d,w)->openLink("https://github.com/"+asset.repo))
            .setPositiveButton("Godkänn hämtning",(d,w)->downloadRelease(asset)).show();
    }
    private void downloadRelease(GithubReleases.Asset asset){
        if(releaseBusy)return;
        releaseBusy=true;final int epoch=++releaseEpoch;releaseStatus.setText("Hämtar och kontrollerar "+asset.name+"…");
        releaseWorker.execute(()->{
            java.io.File file=null;
            try{
                java.io.File dir=new java.io.File(getCacheDir(),"approved-apks");
                if(!dir.isDirectory()&&!dir.mkdirs())throw new java.io.IOException("Kan inte skapa nedladdningsmapp.");
                file=java.io.File.createTempFile("release-",".apk",dir);
                String hash=GithubReleases.download(asset,file);
                android.content.pm.PackageInfo info=getPackageManager().getPackageArchiveInfo(file.getAbsolutePath(),
                    Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES);
                if(info==null||info.packageName==null)throw new java.io.IOException("Filen är inte en läsbar Android-APK.");
                if(getPackageName().equals(info.packageName))throw new java.io.IOException("Danzlab kan inte ersättas via denna funktion.");
                android.content.pm.Signature[] signers=Build.VERSION.SDK_INT>=28?(info.signingInfo==null?null:info.signingInfo.getApkContentsSigners()):info.signatures;
                if(signers==null||signers.length==0)throw new java.io.IOException("APK-filen saknar läsbar signaturinformation.");
                String signer=GithubReleases.hex(java.security.MessageDigest.getInstance("SHA-256").digest(signers[0].toByteArray()));
                String display=asset.repo+"\nRelease: "+asset.tag+"\nFil: "+asset.name+"\nApp-ID: "+info.packageName+"\nAppversion: "+(info.versionName==null?"Okänd":info.versionName)+
                    "\n\nAPK SHA-256: "+hash+"\n"+(asset.sha256.isEmpty()?"Ingen publicerad jämförelsesumma.":"Stämmer med GitHubs SHA-256.")+
                    "\n\nSigneringscertifikat SHA-256 (första): "+signer+
                    "\n\nIngen säkerhetsgranskning av kod har gjorts. Android kontrollerar paketets signatur och ber om en separat bekräftelse. Appen installeras fristående från Danzlab.";
                final java.io.File downloaded=file;
                ui.post(()->{if(closed||epoch!=releaseEpoch){downloaded.delete();return;}releaseBusy=false;discardStaged();stagedApk=downloaded;stagedDetails=display;releaseStatus.setText("APK kontrollerad. Väntar på ditt godkännande.");showStagedApproval();});
            }catch(Exception e){if(file!=null)file.delete();ui.post(()->{if(!closed&&epoch==releaseEpoch){releaseBusy=false;releaseStatus.setText("Nedladdning misslyckades: "+message(e));
                new android.app.AlertDialog.Builder(this).setTitle("APK kunde inte förberedas").setMessage(message(e)).setPositiveButton("OK",null).show();}});}
        });
    }
    private void discardStaged(){if(stagedApk!=null)stagedApk.delete();stagedApk=null;stagedDetails=null;}
    private void showStagedApproval(){
        if(releaseBusy){Toast.makeText(this,"Vänta tills hämtningen är klar.",Toast.LENGTH_SHORT).show();return;}
        if(stagedApk==null||!stagedApk.isFile()){releaseStatus.setText("Ingen förberedd APK. Välj först ett GitHub-repo.");return;}
        boolean allowed=getPackageManager().canRequestPackageInstalls();
        new android.app.AlertDialog.Builder(this).setTitle("Godkänn installation")
            .setMessage(stagedDetails+(allowed?"":"\n\nAndroid kräver att du först tillåter installation från Danzlab i systeminställningarna. Du kan stänga av tillståndet efteråt."))
            .setNegativeButton("Avbryt",null)
            .setNeutralButton("Ta bort fil",(d,w)->{discardStaged();releaseStatus.setText("Den hämtade APK-filen har tagits bort.");})
            .setPositiveButton(allowed?"Öppna Android-installation":"Öppna inställning",(d,w)->{
                if(allowed)launchSystemInstaller();
                else try{startActivityForResult(new android.content.Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,android.net.Uri.parse("package:"+getPackageName())),REQ_INSTALL_SETTINGS);}
                catch(Exception e){releaseStatus.setText("Tillståndet kunde inte öppnas. Kontrollera Androids systeminställningar.");}
            }).show();
    }
    private void launchSystemInstaller(){
        if(stagedApk==null||!stagedApk.isFile())return;
        if(!getPackageManager().canRequestPackageInstalls()){showStagedApproval();return;}
        try{
            android.net.Uri uri=androidx.core.content.FileProvider.getUriForFile(this,getPackageName()+".release-files",stagedApk);
            android.content.Intent intent=new android.content.Intent(android.content.Intent.ACTION_VIEW);
            intent.setDataAndType(uri,"application/vnd.android.package-archive");
            intent.setClipData(android.content.ClipData.newRawUri("APK",uri));
            intent.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(intent);releaseStatus.setText("APK skickad till Android. Bekräfta eller avbryt i systemets installationsruta.");
        }catch(Exception e){releaseStatus.setText("Android kunde inte öppna APK-installationen: "+message(e));}
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,android.content.Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(!closed&&requestCode==REQ_INSTALL_SETTINGS&&stagedApk!=null){
            if(getPackageManager().canRequestPackageInstalls())showStagedApproval();
            else releaseStatus.setText("Tillstånd nekades. Ingen installation har startats.");
        }
    }
    private void saveSource(){
        String raw=endpoint.getText().toString().trim();final String url;
        try{url=Catalog.secureUrl(raw).toString();}catch(Exception e){setFeedStatus("Klistra först in en giltig HTTPS-adress.");return;}
        EditText name=field("Namn på källan");
        try{name.setText(new java.net.URL(url).getHost());}catch(Exception ignored){}
        LinearLayout content=column();content.setPadding(dp(20),dp(10),dp(20),0);content.addView(name);
        new android.app.AlertDialog.Builder(this).setTitle("Spara videokälla").setView(content)
            .setMessage("Källan måste ge ett kompatibelt videoformat. För API:er med annan JSON-struktur välj Anslut färdigt API.")
            .setNegativeButton("Avbryt",null).setPositiveButton("Spara",(d,w)->{
                String label=name.getText().toString().trim();if(label.isEmpty())label=url;
                org.json.JSONObject existingMapping=null;for(Source source:sources)if(source.url.equals(url)){existingMapping=source.mapping;break;}
                for(int i=sources.size()-1;i>=0;i--)if(sources.get(i).url.equals(url))sources.remove(i);
                sources.add(new Source(label,url,existingMapping));persistSources();setFeedStatus("Källan sparad: "+label);
            }).show();
    }
    private void chooseSource(boolean deleting){
        if(sources.isEmpty()){setFeedStatus("Inga sparade källor. Klistra in en API-adress och tryck Spara källa.");return;}
        String[] labels=new String[sources.size()];for(int i=0;i<labels.length;i++)labels[i]=sources.get(i).name+(sources.get(i).mapping==null?"":" · Modul")+"\n"+sources.get(i).url;
        android.app.AlertDialog.Builder dialog=new android.app.AlertDialog.Builder(this)
            .setTitle(deleting?"Ta bort videokälla":"Mina videokällor")
            .setItems(labels,(d,n)->{
                Source source=sources.get(n);
                if(deleting){new android.app.AlertDialog.Builder(this).setTitle("Ta bort "+source.name+"?")
                    .setMessage("Källan tas bara bort från din sparade lista.").setNegativeButton("Avbryt",null)
                    .setPositiveButton("Ta bort",(x,y)->{sources.remove(source);persistSources();++fetchEpoch;allEntries.removeIf(entry->source.url.equals(entry.originId));
                        if(endpoint.getText().toString().trim().equals(source.url)){endpoint.setText("");getPreferences(0).edit().remove("endpoint").apply();}
                        if(filters.sources.contains(source.url)){Set<String> remaining=new LinkedHashSet<>(filters.sources);remaining.remove(source.url);
                            filters=new VideoFilters(filters.minimumMinutes,filters.maximumMinutes,filters.include,filters.exclude,filters.requireAllWords,filters.requireAllCategories,filters.allSources,remaining,filters.order,filters.seed,filters.danceOnly);persistFilters();updateFilterSummary();}
                        applyCategory();setFeedStatus("Källan borttagen.");}).show();}
                else {endpoint.setText(source.url);fetch();}
            }).setNegativeButton("Stäng",null);
        if(!deleting)dialog.setNeutralButton("Ta bort", (d,w)->chooseSource(true));
        dialog.show();
    }
    private void fetchAll(){
        final ArrayList<Source> saved=new ArrayList<>(sources);final int epoch=++fetchEpoch;
        setFeedStatus("Hämtar Wikimedia och "+saved.size()+" sparade källor…");
        worker.execute(()->{
            ArrayList<Catalog.Entry> result=new ArrayList<>();int failed=0;
            try{for(Catalog.Entry entry:CommonsCatalog.fetch())result.add(entry.withOrigin(COMMONS_ID,"Wikimedia Commons"));}catch(Exception e){failed++;}
            for(Source source:saved){try{for(Catalog.Entry entry:Catalog.fetch(source.url,source.mapping))result.add(entry.withOrigin(source.url,source.name));}catch(Exception e){failed++;}}
            final int errors=failed;ui.post(()->{if(closed||epoch!=fetchEpoch)return;replaceCatalog(result);if(errors>0)setFeedStatus(feedStatus.getText()+" · "+errors+" källor misslyckades.");});
        });
    }
    private void fetchCommons(){
        final int epoch=++fetchEpoch;setFeedStatus("Hämtar fria dansvideor från Wikimedia…");
        worker.execute(()->{
            try{ArrayList<Catalog.Entry> result=tagOrigin(CommonsCatalog.fetch(),COMMONS_ID,"Wikimedia Commons");ui.post(()->{if(!closed&&epoch==fetchEpoch)replaceCatalog(result);});}
            catch(Exception e){ui.post(()->{if(!closed&&epoch==fetchEpoch)setFeedStatus("Wikimedia kunde inte nås. Tryck Gratis dansvideor för att försöka igen.");});}
        });
    }
    private void showCredits(){
        if(selected<0||selected>=list.size())return;
        Catalog.Entry e=list.get(selected);if(e.attribution.isEmpty())return;
        new android.app.AlertDialog.Builder(this).setTitle("Källa och licens").setMessage(e.title+"\n"+e.attribution+"\nOförändrad video från originalkällan.")
            .setPositiveButton("Öppna källa",(d,w)->openLink(e.sourceUrl))
            .setNeutralButton("Licens",(d,w)->openLink(e.licenseUrl)).setNegativeButton("Stäng",null).show();
    }
    private void openLink(String url){
        try{startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(Catalog.secureUrl(url).toString())));}catch(Exception ignored){}
    }
    private void fetch(){
        String url=endpoint.getText().toString().trim(); final int epoch=++fetchEpoch;
        org.json.JSONObject selectedMapping=null;for(Source source:sources)if(source.url.equals(url)){selectedMapping=source.mapping;break;}
        final org.json.JSONObject mapping=selectedMapping;final String originName=sourceName(url);
        setFeedStatus("Hämtar katalog…");
        worker.execute(()->{
            try{ArrayList<Catalog.Entry> results=tagOrigin(Catalog.fetch(url,mapping),url,originName);ui.post(()->{if(closed||epoch!=fetchEpoch)return;replaceCatalog(results);getPreferences(0).edit().putString("endpoint",url).apply();});}
            catch(Exception e){ui.post(()->{if(!closed&&epoch==fetchEpoch)setFeedStatus("Kunde inte hämta katalogen: "+e.getMessage());});}
        });
    }
    private static ArrayList<Catalog.Entry> tagOrigin(ArrayList<Catalog.Entry> entries,String id,String name){
        ArrayList<Catalog.Entry> out=new ArrayList<>(entries.size());for(Catalog.Entry entry:entries)out.add(entry.withOrigin(id,name));return out;
    }
    private void replaceCatalog(ArrayList<Catalog.Entry> result){
        allEntries.clear();allEntries.addAll(result);applyCategory();
    }
    private static boolean matchesCategory(Catalog.Entry entry,String query){
        String normalized=VideoFilters.normalized(query);
        if("dans".equals(normalized)||"dance".equals(normalized)||"dancing".equals(normalized))return "nonsexual_dance".equals(entry.contentClass);
        return RustCore.category(entry.title,entry.style,query);
    }
    private void applyCategory(){
        String prior=selected>=0&&selected<list.size()?list.get(selected).url:null;
        list.clear();ArrayList<String> categories=CategoryFilters.parse(category.getText().toString());
        LinkedHashSet<String> seen=new LinkedHashSet<>(),unique=new LinkedHashSet<>();
        for(Catalog.Entry entry:allEntries){unique.add(entry.url);
            if(!filters.allows(entry))continue;
            if(!VideoFilters.matches(categories,filters.requireAllCategories,q->matchesCategory(entry,q)))continue;
            if(seen.add(entry.url))list.add(entry);
        }
        filters.sort(list);
        selected=-1;entries.removeAllViews();
        for(int i=0;i<list.size();i++)if(list.get(i).url.equals(prior)){selected=i;break;}
        if(selected<0){releasePlayer();currentTitle.setText("Välj en video");creditText.setVisibility(View.GONE);sourceInfo.setVisibility(View.GONE);mediaStatus.setText("Spela en video från biblioteket");}
        if(selected>=0&&prepared&&player!=null&&!filters.allowsMillis(player.getDuration())){releasePlayer();mediaStatus.setText("Videons faktiska längd matchar inte ditt längdfilter.");}
        String status=allEntries.isEmpty()?"Inga klassificerade videor i hämtade källor.":list.isEmpty()?"Inga videor matchar dina filter.":list.size()+" av "+unique.size()+" videor · "+filters.durationLabel();
        libraryStatus.setText(status);setFeedStatus(status);
        for(int i=0;i<list.size();i++){final int index=i;Catalog.Entry e=list.get(i);gap(entries,9);
            LinearLayout item=row();item.setBackground(ripple(TILE,16));item.setPadding(dp(12),dp(12),dp(12),dp(12));item.setMinimumHeight(dp(78));item.setFocusable(true);item.setOnClickListener(v->choose(index));
            TextView icon=text("▶",19,GREEN);icon.setGravity(Gravity.CENTER);icon.setBackground(shape(BG,12));item.addView(icon,new LinearLayout.LayoutParams(dp(48),dp(48)));
            LinearLayout info=column();LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(12),0,dp(8),0);item.addView(info,lp);
            TextView name=title(e.title,15);name.setMaxLines(3);name.setEllipsize(android.text.TextUtils.TruncateAt.END);info.addView(name);
            info.addView(text(e.duration()+(e.style.isEmpty()?"":"  ·  "+e.style)+(e.originName.isEmpty()?"":"\n"+e.originName),12,MUTED));item.addView(text("›",24,MUTED));entries.addView(item,new LinearLayout.LayoutParams(-1,-2));}
    }
    private void chooseClipDialog(){
        if(list.isEmpty()){new android.app.AlertDialog.Builder(this).setTitle("Inga klipp i listan")
            .setMessage("Hämta gratis dansvideor eller ändra dina filter.").setPositiveButton("Hämta gratis", (d,w)->fetchCommons()).setNegativeButton("Stäng",null).show();return;}
        String[] clips=new String[list.size()];for(int i=0;i<clips.length;i++){Catalog.Entry e=list.get(i);clips[i]=e.title+" · "+e.duration();}
        new android.app.AlertDialog.Builder(this).setTitle("Välj dansvideo").setItems(clips,(d,n)->choose(n)).setNegativeButton("Stäng",null).show();
    }
    private void choose(int i){if(i<0||i>=list.size())return;selected=i;if(page!=1)showPage(1);loadSelected();}
    private void loadSelected(){
        releasePlayer();if(selected<0||selected>=list.size())return;Catalog.Entry entry=list.get(selected);currentTitle.setText(entry.title);creditText.setText(entry.attribution);creditText.setVisibility(entry.attribution.isEmpty()?View.GONE:View.VISIBLE);sourceInfo.setVisibility(entry.sourceUrl.isEmpty()?View.GONE:View.VISIBLE);
        if(surface==null){mediaStatus.setText("Väntar på videoyta…");return;}
        MediaPlayer m=new MediaPlayer();player=m;prepared=false;mediaStatus.setText("Laddar video…");
        try{
            m.setDataSource(entry.url);m.setSurface(surface);
            m.setOnPreparedListener(p->{if(player!=p)return;
                if(!filters.allowsMillis(p.getDuration())){releasePlayer();mediaStatus.setText("Videons faktiska längd matchar inte ditt längdfilter eller är okänd.");return;}
                prepared=true;fitVideo();videoPlaceholder.setVisibility(View.GONE);timeLabel.setText("0:00 / "+clock(p.getDuration()));seek.setProgress(0);mediaStatus.setText(entry.duration()+" · Klar att spela");play.setText("Spela");
            });
            m.setOnVideoSizeChangedListener((p,w,h)->{if(player==p)fitVideo();});
            m.setOnCompletionListener(p->{if(player==p){play.setText("Spela igen");seek.setProgress(1000);timeLabel.setText(clock(p.getDuration())+" / "+clock(p.getDuration()));disposeVisualizer();resetMetrics();}});
            m.setOnErrorListener((p,w,e)->{if(player==p){releasePlayer();mediaStatus.setText("Video kunde inte spelas. Kontrollera direktlänken.");}return true;});
            m.prepareAsync();
        }catch(Exception e){releasePlayer();mediaStatus.setText("Video kunde inte öppnas.");}
    }
    private void fitVideo(){if(!prepared||player==null||texture.getWidth()==0||texture.getHeight()==0)return;
        int vw=player.getVideoWidth(),vh=player.getVideoHeight();if(vw<=0||vh<=0)return;
        float w=texture.getWidth(),h=texture.getHeight(),scale=Math.min(w/vw,h/vh);
        Matrix matrix=new Matrix();matrix.setScale(scale*vw/w,scale*vh/h,w/2,h/2);texture.setTransform(matrix);
    }
    private void togglePlayback(){if(!prepared||player==null){if(selected>=0)loadSelected();return;}
        try{if(player.isPlaying()){pauseVideo();}else{player.start();play.setText("Paus");if(audioEnabled)startVisualizer();}}catch(Exception e){mediaStatus.setText("Spelaren är inte redo.");}}
    private void pauseVideo(){if(player!=null&&prepared){try{player.pause();}catch(Exception ignored){}}if(play!=null)play.setText("Spela");disposeVisualizer();resetMetrics();}
    private void releasePlayer(){disposeVisualizer();prepared=false;if(player!=null){try{player.reset();player.release();}catch(Exception ignored){}player=null;}resetMetrics();if(play!=null)play.setText("Spela");if(videoPlaceholder!=null)videoPlaceholder.setVisibility(View.VISIBLE);if(timeLabel!=null)timeLabel.setText("0:00 / 0:00");if(seek!=null)seek.setProgress(0);}
    private void resetMetrics(){previousFrame=null;motion=0;RustCore.resetAudio();
        if(motionBar!=null){motionBar.setProgress(0);soundBar.setProgress(0);motionText.setText("Rörelsegrad  —");soundText.setText("Ljudnivå  —");bpmText.setText("Uppskattat tempo: —");}}
    private void updateVideo(){
        if(player==null||!prepared||!player.isPlaying())return;
        if(!dragging&&player.getDuration()>0){seek.setProgress((int)(player.getCurrentPosition()*1000L/player.getDuration()));timeLabel.setText(clock(player.getCurrentPosition())+" / "+clock(player.getDuration()));}
        if(texture.isAvailable()&&videoPage.getVisibility()==View.VISIBLE){
            Bitmap bmp=texture.getBitmap(48,27); if(bmp!=null){int[] pixels=new int[48*27];bmp.getPixels(pixels,0,48,0,0,48,27);bmp.recycle();
                if(previousFrame!=null){motion=RustCore.movement(previousFrame,pixels,motion);motionBar.setProgress(motion);motionText.setText("Rörelsegrad  "+motion+" %");}previousFrame=pixels;}
        }
    }
    private void toggleAudio(){
        if(audioEnabled){audioEnabled=false;disposeVisualizer();RustCore.resetAudio();audioStatus.setText("Ljudanalys av.");soundBar.setProgress(0);soundText.setText("Ljudnivå  —");bpmText.setText("Uppskattat tempo: —");return;}
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},REQ_AUDIO);return;}
        audioEnabled=true;audioStatus.setText("Ljudanalys aktiverad för aktuell spelare.");if(prepared&&player!=null&&player.isPlaying())startVisualizer();
    }
    private void startVisualizer(){
        disposeVisualizer();if(!audioEnabled||!prepared||player==null)return;RustCore.resetAudio();
        try{Visualizer v=new Visualizer(player.getAudioSessionId());visualizer=v;v.setScalingMode(Visualizer.SCALING_MODE_AS_PLAYED);int[] range=Visualizer.getCaptureSizeRange();v.setCaptureSize(Math.min(range[1],Math.max(range[0],1024)));
            int rate=Math.min(Visualizer.getMaxCaptureRate(),20_000);
            v.setDataCaptureListener(new Visualizer.OnDataCaptureListener(){
                public void onWaveFormDataCapture(Visualizer source,byte[] waveform,int samplingRate){
                    int[] scores=RustCore.audio(waveform,SystemClock.elapsedRealtime());
                    ui.post(()->{if(source!=visualizer||scores==null||scores.length<3)return;soundBar.setProgress(scores[0]);soundText.setText("Ljudnivå  "+scores[0]+" %");bpmText.setText(scores[2]>0?"Uppskattat tempo: "+scores[2]+" BPM":"Uppskattat tempo: —");});
                }
                public void onFftDataCapture(Visualizer source,byte[] fft,int samplingRate){}
            },rate,true,false);v.setEnabled(true);
        }catch(Exception e){disposeVisualizer();audioStatus.setText("Ljudanalys stöds inte för denna ljudsession.");}
    }
    private void disposeVisualizer(){if(visualizer!=null){try{visualizer.setEnabled(false);visualizer.release();}catch(Exception ignored){}visualizer=null;}}
    private void scan(){
        if(!bt.available()){deviceStatus.setText("Bygg versionen med Lovenses AAR enligt README för direkt Bluetooth.");return;}
        if(Build.VERSION.SDK_INT>=31&&(checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN)!=PackageManager.PERMISSION_GRANTED||checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)!=PackageManager.PERMISSION_GRANTED)){
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_SCAN,Manifest.permission.BLUETOOTH_CONNECT},REQ_BT);return;}
        if(Build.VERSION.SDK_INT<=30&&checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION},REQ_BT);return;}
        String key=token.getText().toString().trim();if(key.isEmpty()){deviceStatus.setText("Ange din egen utvecklartoken.");return;}
        devices.removeAllViews();setDeviceReady(false);bt.scan(key,new ToyBridge.Events(){
            public void status(String msg){ui.post(()->{if(!closed)deviceStatus.setText(msg);});}
            public void device(String id,String label){ui.post(()->{if(!closed){gap(devices,8);devices.addView(button(label,()->bt.connect(id),false));}});}
            public void ready(boolean ready){ui.post(()->{if(!closed)setDeviceReady(ready&&foreground);});}
        });
    }
    private void setDeviceReady(boolean ready){deviceReady=ready;send.setEnabled(ready);stop.setEnabled(ready);intensity.setEnabled(ready);if(!ready)intensity.setProgress(0);}
    @Override public void onRequestPermissionsResult(int code,String[] p,int[] grants){super.onRequestPermissionsResult(code,p,grants);
        if(grants.length==0)return;for(int g:grants){if(g!=PackageManager.PERMISSION_GRANTED){if(code==REQ_AUDIO)audioStatus.setText("Ljudbehörighet nekad.");else deviceStatus.setText("Bluetooth-behörighet nekad.");return;}}
        if(code==REQ_AUDIO)toggleAudio();else if(code==REQ_BT)scan();}
    @Override public void onResume(){super.onResume();foreground=true;ui.removeCallbacks(tick);ui.post(tick);}
    @Override public void onPause(){foreground=false;ui.removeCallbacks(tick);pauseVideo();bt.stop();super.onPause();}
    @Override public void onDestroy(){closed=true;ui.removeCallbacksAndMessages(null);bt.close();releasePlayer();worker.shutdownNow();releaseWorker.shutdownNow();super.onDestroy();}
}
