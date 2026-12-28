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
    private static final int BG=0xff101314, PANEL=0xff1d2425, TEXT=0xfff0f3ed, MUTED=0xff9aa9a5, GREEN=0xffc6f36a, RED=0xffff7777;
    private static final int REQ_AUDIO=40, REQ_BT=41;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final ArrayList<Catalog.Entry> list=new ArrayList<>();
    private final ArrayList<Catalog.Entry> allEntries=new ArrayList<>();
    private final ArrayList<Source> sources=new ArrayList<>();
    private static final class Source {
        final String name,url; Source(String n,String u){name=n;url=u;}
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
        bt=ToyBridge.create(this); loadSources(); buildUI();
        if(endpoint.getText().toString().trim().isEmpty())fetchCommons();
    }
    private int dp(float x){return Math.round(x*getResources().getDisplayMetrics().density);}
    private GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);return t;}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);r.setOrientation(LinearLayout.HORIZONTAL);return r;}
    private void gap(LinearLayout l,int n){View v=new View(this);l.addView(v,new LinearLayout.LayoutParams(1,dp(n)));}
    private void card(LinearLayout parent,LinearLayout child){child.setBackground(shape(PANEL,18));child.setPadding(dp(16),dp(15),dp(16),dp(15));parent.addView(child,new LinearLayout.LayoutParams(-1,-2));}
    private Button button(String s,Runnable action,boolean primary){Button b=new Button(this);b.setAllCaps(false);b.setText(s);b.setTextSize(15);b.setTextColor(primary?BG:TEXT);b.setBackground(shape(primary?GREEN:0xff303939,12));b.setMinHeight(dp(44));b.setOnClickListener(v->action.run());return b;}
    private void weighted(LinearLayout r,View v){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(3),0,dp(3),0);r.addView(v,lp);}
    private EditText field(String hint){EditText e=new EditText(this);e.setSingleLine(true);e.setTextColor(TEXT);e.setHintTextColor(MUTED);e.setHint(hint);e.setTextSize(14);e.setPadding(dp(12),dp(10),dp(12),dp(10));e.setBackground(shape(BG,10));return e;}
    private ProgressBar meter(){ProgressBar p=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);p.setMax(100);p.setProgressTintList(android.content.res.ColorStateList.valueOf(GREEN));p.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff3d4646));return p;}
    private void buildUI(){
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);
        root=column(); root.setPadding(dp(18),dp(16),dp(18),dp(24)); root.setFitsSystemWindows(true); scroll.addView(root);setContentView(scroll);
        TextView heading=text("DansLab",31,TEXT);heading.setTypeface(null,Typeface.BOLD);root.addView(heading);
        root.addView(text("Lokalt analyslab för dansvideor",14,MUTED));gap(root,17);
        LinearLayout tabs=row();weighted(tabs,button("Videor",()->showPage(false),true));weighted(tabs,button("Bluetooth",()->showPage(true),false));root.addView(tabs);gap(root,16);
        videoPage=column();devicePage=column();root.addView(videoPage);root.addView(devicePage);
        devicePage.setVisibility(View.GONE);
        LinearLayout playerCard=column();card(videoPage,playerCard);
        currentTitle=text("Välj en dansvideo",19,TEXT);currentTitle.setTypeface(null,Typeface.BOLD);playerCard.addView(currentTitle);gap(playerCard,10);
        texture=new TextureView(this);playerCard.addView(texture,new LinearLayout.LayoutParams(-1,dp(280)));
        texture.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){
            public void onSurfaceTextureAvailable(SurfaceTexture t,int w,int h){surface=new Surface(t);if(selected>=0 && player==null && videoPage.getVisibility()==View.VISIBLE)loadSelected();}
            public void onSurfaceTextureSizeChanged(SurfaceTexture t,int w,int h){fitVideo();}
            public boolean onSurfaceTextureDestroyed(SurfaceTexture t){releasePlayer(); if(surface!=null){surface.release();surface=null;}return true;}
            public void onSurfaceTextureUpdated(SurfaceTexture t){}
        });
        gap(playerCard,8);mediaStatus=text("Klipp på minst 15 min • HTTPS",13,MUTED);playerCard.addView(mediaStatus);
        creditText=text("",12,MUTED);creditText.setVisibility(View.GONE);playerCard.addView(creditText);
        sourceInfo=button("Källa och licens",()->showCredits(),false);sourceInfo.setVisibility(View.GONE);playerCard.addView(sourceInfo);
        seek=new SeekBar(this);seek.setMax(1000);playerCard.addView(seek);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar s){dragging=true;}
            public void onProgressChanged(SeekBar s,int value,boolean user){}
            public void onStopTrackingTouch(SeekBar s){dragging=false;if(prepared&&player!=null){try{player.seekTo((int)((long)player.getDuration()*s.getProgress()/1000));resetMetrics();}catch(Exception ignored){}}}
        });
        LinearLayout controls=row();weighted(controls,button("‹ Föreg.",()->choose(selected-1),false));play=button("Spela",()->togglePlayback(),true);weighted(controls,play);weighted(controls,button("Nästa ›",()->choose(selected+1),false));playerCard.addView(controls);
        gap(playerCard,7);playerCard.addView(button("Välj dansvideo",()->chooseClipDialog(),false));
        gap(videoPage,12);
        LinearLayout analysis=column();card(videoPage,analysis);analysis.addView(text("Rörelse & ljud",20,TEXT));gap(analysis,10);
        motionText=text("Rörelsegrad  —",14,MUTED);analysis.addView(motionText);motionBar=meter();analysis.addView(motionBar);
        gap(analysis,7);soundText=text("Ljudnivå  —",14,MUTED);analysis.addView(soundText);soundBar=meter();analysis.addView(soundBar);gap(analysis,8);
        bpmText=text("Uppskattat tempo: —",15,TEXT);analysis.addView(bpmText);
        audioStatus=text("Ljudanalys kräver en separat Android-behörighet.",12,MUTED);analysis.addView(audioStatus);gap(analysis,9);
        analysis.addView(button("Aktivera / stäng av ljudanalys",()->toggleAudio(),false));
        gap(videoPage,12);LinearLayout catalog=column();card(videoPage,catalog);
        catalog.addView(text("Dansvideor · 15+ min",20,TEXT));gap(catalog,6);
        catalog.addView(button("Gratis dansvideor (Wikimedia)",()->fetchCommons(),true));
        catalog.addView(text("Ett litet, granskat urval. Ingen nyckel krävs.",12,MUTED));gap(catalog,12);
        endpoint=field("https://din-server.se/v1/videos");endpoint.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
        endpoint.setText(getPreferences(0).getString("endpoint",""));catalog.addView(endpoint);
        gap(catalog,8);
        LinearLayout sourceActions=row();
        weighted(sourceActions,button("Hämta",()->fetch(),true));
        weighted(sourceActions,button("Spara källa",()->saveSource(),false));
        catalog.addView(sourceActions);gap(catalog,6);
        catalog.addView(button("Importera GitHub-repo",()->importRepoDialog(),false));gap(catalog,6);
        LinearLayout savedActions=row();
        weighted(savedActions,button("Mina källor",()->chooseSource(false),false));
        weighted(savedActions,button("Hämta alla",()->fetchAll(),false));
        catalog.addView(savedActions);gap(catalog,6);
        catalog.addView(text("Klistra in en HTTPS-adress till ett kompatibelt dansvideo-API. Spara sedan källan.",12,MUTED));
        gap(catalog,8);
        category=field("Dansstil, t.ex. hiphop, salsa");
        category.setText(getPreferences(0).getString("category",""));catalog.addView(category);gap(catalog,6);
        catalog.addView(text("Skriv en eller flera dansstilar, separerade med komma.",12,MUTED));gap(catalog,8);
        feedStatus=text("Anslut ett kompatibelt, granskat dansvideo-API.",13,MUTED);catalog.addView(feedStatus);entries=column();catalog.addView(entries);
        category.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(android.text.Editable s){
                getPreferences(0).edit().putString("category",s.toString()).apply();
                if(!allEntries.isEmpty())applyCategory();
            }
        });
        LinearLayout deviceCard=column();card(devicePage,deviceCard);deviceCard.addView(text("Solace Pro • Bluetooth",20,TEXT));gap(deviceCard,8);
        deviceStatus=text(bt.available()?"Inte ansluten.":"SDK saknas – endast videoläge i denna version.",14,MUTED);deviceCard.addView(deviceStatus);gap(deviceCard,8);
        token=field("Lovense utvecklartoken");token.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);deviceCard.addView(token);gap(deviceCard,8);deviceCard.addView(button("Skaffa utvecklartoken",()->openLink("https://www.lovense.com/user/developer/info"),false));gap(deviceCard,9);
        deviceCard.addView(button("Sök Bluetooth-enhet",()->scan(),true));devices=column();deviceCard.addView(devices);
        gap(devicePage,12);LinearLayout control=column();card(devicePage,control);
        control.addView(text("Manuell styrning",20,TEXT));control.addView(text("Fristående från video- och ljudanalysen.",13,MUTED));gap(control,12);
        levelLabel=text("Nivå 0 / 20",16,TEXT);control.addView(levelLabel);intensity=new SeekBar(this);intensity.setMax(20);intensity.setProgress(0);control.addView(intensity);
        intensity.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int n,boolean user){levelLabel.setText("Nivå "+n+" / 20");}
            public void onStartTrackingTouch(SeekBar s){} public void onStopTrackingTouch(SeekBar s){}
        });
        send=button("Skicka vald nivå manuellt",()->{if(deviceReady&&foreground)bt.manual(intensity.getProgress());},true);
        stop=button("STOPP",()->{bt.stop();intensity.setProgress(0);},false);stop.setTextColor(RED);control.addView(send);gap(control,7);control.addView(stop);setDeviceReady(false);
        control.addView(text("Stopp försöks också när du lämnar sidan. Använd enhetens fysiska avstängning om anslutningen bryts.",12,MUTED));
    }
    private void showPage(boolean device){
        if(device){pauseVideo();videoPage.setVisibility(View.GONE);devicePage.setVisibility(View.VISIBLE);}
        else {bt.stop();intensity.setProgress(0);devicePage.setVisibility(View.GONE);videoPage.setVisibility(View.VISIBLE);}
    }
    private void loadSources(){
        try{
            org.json.JSONArray a=new org.json.JSONArray(getPreferences(0).getString("sources","[]"));
            for(int i=0;i<a.length();i++){
                org.json.JSONObject o=a.getJSONObject(i);
                sources.add(new Source(o.getString("name"),o.getString("url")));
            }
        }catch(Exception ignored){sources.clear();}
    }
    private void persistSources(){
        org.json.JSONArray a=new org.json.JSONArray();
        for(Source source:sources){org.json.JSONObject o=new org.json.JSONObject();try{o.put("name",source.name);o.put("url",source.url);a.put(o);}catch(Exception ignored){}}
        getPreferences(0).edit().putString("sources",a.toString()).apply();
    }
    private void importRepoDialog(){
        EditText link=field("https://github.com/ägare/repo.git");
        link.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
        LinearLayout content=column();content.setPadding(dp(20),dp(10),dp(20),0);content.addView(link);
        new android.app.AlertDialog.Builder(this).setTitle("Importera GitHub-repo")
            .setMessage("Fungerar med offentliga repor som erbjuder en kompatibel JSON-katalog eller API-konfiguration. Ingen kod installeras.")
            .setView(content).setNegativeButton("Avbryt",null).setPositiveButton("Undersök",(d,w)->resolveRepo(link.getText().toString())).show();
    }
    private void resolveRepo(String raw){
        final int epoch=++fetchEpoch;feedStatus.setText("Kontrollerar GitHub-repot…");
        worker.execute(()->{
            try{
                GithubCatalog.Resolved result=GithubCatalog.resolve(raw);
                ui.post(()->{if(closed||epoch!=fetchEpoch)return;feedStatus.setText("Kompatibel GitHub-källa hittad.");
                    new android.app.AlertDialog.Builder(this).setTitle("Lägg till "+result.name)
                        .setMessage(result.kind+" från "+result.repo+"\n\n"+result.url+"\n\nEndast granskad dansvideo på minst 15 minuter visas.")
                        .setNegativeButton("Avbryt",null).setPositiveButton("Spara och hämta",(d,w)->{
                            for(int i=sources.size()-1;i>=0;i--)if(sources.get(i).url.equals(result.url))sources.remove(i);
                            sources.add(new Source(result.name,result.url));persistSources();endpoint.setText(result.url);fetch();
                        }).show();
                });
            }catch(Exception e){ui.post(()->{if(!closed&&epoch==fetchEpoch){
                feedStatus.setText("GitHub: "+e.getMessage());
                new android.app.AlertDialog.Builder(this).setTitle("Kunde inte importera repot").setMessage(e.getMessage()).setPositiveButton("OK",null).show();
            }});}
        });
    }
    private void saveSource(){
        String raw=endpoint.getText().toString().trim();final String url;
        try{url=Catalog.secureUrl(raw).toString();}catch(Exception e){feedStatus.setText("Klistra först in en giltig HTTPS-adress.");return;}
        EditText name=field("Namn på källan");
        try{name.setText(new java.net.URL(url).getHost());}catch(Exception ignored){}
        LinearLayout content=column();content.setPadding(dp(20),dp(10),dp(20),0);content.addView(name);
        new android.app.AlertDialog.Builder(this).setTitle("Spara videokälla").setView(content)
            .setMessage("Källan måste vara ett granskat dansvideo-API i kompatibelt format.")
            .setNegativeButton("Avbryt",null).setPositiveButton("Spara",(d,w)->{
                String label=name.getText().toString().trim();if(label.isEmpty())label=url;
                for(int i=sources.size()-1;i>=0;i--)if(sources.get(i).url.equals(url))sources.remove(i);
                sources.add(new Source(label,url));persistSources();feedStatus.setText("Källan sparad: "+label);
            }).show();
    }
    private void chooseSource(boolean deleting){
        if(sources.isEmpty()){feedStatus.setText("Inga sparade källor. Klistra in en API-adress och tryck Spara källa.");return;}
        String[] labels=new String[sources.size()];for(int i=0;i<labels.length;i++)labels[i]=sources.get(i).name+"\n"+sources.get(i).url;
        android.app.AlertDialog.Builder dialog=new android.app.AlertDialog.Builder(this)
            .setTitle(deleting?"Ta bort videokälla":"Mina videokällor")
            .setItems(labels,(d,n)->{
                Source source=sources.get(n);
                if(deleting){new android.app.AlertDialog.Builder(this).setTitle("Ta bort "+source.name+"?")
                    .setMessage("Källan tas bara bort från din sparade lista.").setNegativeButton("Avbryt",null)
                    .setPositiveButton("Ta bort",(x,y)->{sources.remove(source);persistSources();feedStatus.setText("Källan borttagen.");}).show();}
                else {endpoint.setText(source.url);fetch();}
            }).setNegativeButton("Stäng",null);
        if(!deleting)dialog.setNeutralButton("Ta bort", (d,w)->chooseSource(true));
        dialog.show();
    }
    private void fetchAll(){
        final ArrayList<Source> saved=new ArrayList<>(sources);final int epoch=++fetchEpoch;
        feedStatus.setText("Hämtar Wikimedia och "+saved.size()+" sparade källor…");
        worker.execute(()->{
            LinkedHashMap<String,Catalog.Entry> merged=new LinkedHashMap<>();int failed=0;
            try{for(Catalog.Entry entry:CommonsCatalog.fetch())merged.putIfAbsent(entry.url,entry);}catch(Exception e){failed++;}
            for(Source source:saved){try{for(Catalog.Entry entry:Catalog.fetch(source.url))merged.putIfAbsent(entry.url,entry);}catch(Exception e){failed++;}}
            ArrayList<Catalog.Entry> result=new ArrayList<>(merged.values());
            result.sort(Comparator.comparingLong((Catalog.Entry entry)->entry.seconds).reversed().thenComparing(entry->entry.title,String.CASE_INSENSITIVE_ORDER));
            final int errors=failed;ui.post(()->{if(closed||epoch!=fetchEpoch)return;replaceCatalog(result);if(errors>0)feedStatus.append(" · "+errors+" källor misslyckades.");});
        });
    }
    private void fetchCommons(){
        final int epoch=++fetchEpoch;feedStatus.setText("Hämtar fria dansvideor från Wikimedia…");
        worker.execute(()->{
            try{ArrayList<Catalog.Entry> result=CommonsCatalog.fetch();ui.post(()->{if(!closed&&epoch==fetchEpoch)replaceCatalog(result);});}
            catch(Exception e){ui.post(()->{if(!closed&&epoch==fetchEpoch)feedStatus.setText("Wikimedia kunde inte nås. Tryck Gratis dansvideor för att försöka igen.");});}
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
        feedStatus.setText("Hämtar katalog…");
        worker.execute(()->{
            try{ArrayList<Catalog.Entry> results=Catalog.fetch(url);ui.post(()->{if(closed||epoch!=fetchEpoch)return;replaceCatalog(results);getPreferences(0).edit().putString("endpoint",url).apply();});}
            catch(Exception e){ui.post(()->{if(!closed&&epoch==fetchEpoch)feedStatus.setText("Kunde inte hämta katalogen: "+e.getMessage());});}
        });
    }
    private void replaceCatalog(ArrayList<Catalog.Entry> result){
        allEntries.clear();allEntries.addAll(result);applyCategory();
    }
    private void applyCategory(){
        releasePlayer();list.clear();String query=category.getText().toString();
        for(Catalog.Entry entry:allEntries)if(RustCore.category(entry.title,entry.style,query))list.add(entry);
        selected=-1;entries.removeAllViews();currentTitle.setText("Välj en dansvideo");creditText.setVisibility(View.GONE);sourceInfo.setVisibility(View.GONE);
        feedStatus.setText(allEntries.isEmpty()?"Inga granskade klipp på minst 15 minuter.":list.isEmpty()?"Inga videor matchar kategorin.":list.size()+" av "+allEntries.size()+" dansvideor");
        for(int i=0;i<list.size();i++){final int index=i;Catalog.Entry e=list.get(i);gap(entries,8);Button b=button(e.title+"   ·   "+e.duration()+(e.style.isEmpty()?"":"   ·   "+e.style),()->choose(index),false);b.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);entries.addView(b);}
    }
    private void chooseClipDialog(){
        if(list.isEmpty()){new android.app.AlertDialog.Builder(this).setTitle("Inga klipp i listan")
            .setMessage("Hämta gratis dansvideor eller ändra din kategori.").setPositiveButton("Hämta gratis", (d,w)->fetchCommons()).setNegativeButton("Stäng",null).show();return;}
        String[] clips=new String[list.size()];for(int i=0;i<clips.length;i++){Catalog.Entry e=list.get(i);clips[i]=e.title+" · "+e.duration();}
        new android.app.AlertDialog.Builder(this).setTitle("Välj dansvideo").setItems(clips,(d,n)->choose(n)).setNegativeButton("Stäng",null).show();
    }
    private void choose(int i){if(i<0||i>=list.size())return;selected=i;loadSelected();}
    private void loadSelected(){
        releasePlayer();if(selected<0||selected>=list.size())return;Catalog.Entry entry=list.get(selected);currentTitle.setText(entry.title);creditText.setText(entry.attribution);creditText.setVisibility(entry.attribution.isEmpty()?View.GONE:View.VISIBLE);sourceInfo.setVisibility(entry.sourceUrl.isEmpty()?View.GONE:View.VISIBLE);
        if(surface==null){mediaStatus.setText("Väntar på videoyta…");return;}
        MediaPlayer m=new MediaPlayer();player=m;prepared=false;mediaStatus.setText("Laddar video…");
        try{
            m.setDataSource(entry.url);m.setSurface(surface);
            m.setOnPreparedListener(p->{if(player!=p)return;
                if(p.getDuration()<15*60*1000){releasePlayer();mediaStatus.setText("Videon är kortare än 15 min eller saknar känd längd.");return;}
                prepared=true;fitVideo();mediaStatus.setText(entry.duration()+" • Klar att spela");play.setText("Spela");
            });
            m.setOnVideoSizeChangedListener((p,w,h)->{if(player==p)fitVideo();});
            m.setOnCompletionListener(p->{if(player==p){play.setText("Spela igen");disposeVisualizer();resetMetrics();}});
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
    private void releasePlayer(){disposeVisualizer();prepared=false;if(player!=null){try{player.reset();player.release();}catch(Exception ignored){}player=null;}resetMetrics();if(play!=null)play.setText("Spela");}
    private void resetMetrics(){previousFrame=null;motion=0;RustCore.resetAudio();
        if(motionBar!=null){motionBar.setProgress(0);soundBar.setProgress(0);motionText.setText("Rörelsegrad  —");soundText.setText("Ljudnivå  —");bpmText.setText("Uppskattat tempo: —");}}
    private void updateVideo(){
        if(player==null||!prepared||!player.isPlaying())return;
        if(!dragging&&player.getDuration()>0)seek.setProgress((int)(player.getCurrentPosition()*1000L/player.getDuration()));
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
    @Override public void onDestroy(){closed=true;ui.removeCallbacksAndMessages(null);bt.close();releasePlayer();worker.shutdownNow();super.onDestroy();}
}
