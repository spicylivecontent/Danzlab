package se.danslab;
import org.json.*;
import java.io.IOException;
import java.util.*;

/** Declarative API adapter installed as data. It grants no executable code or additional permissions. */
final class CatalogModule {
    final JSONObject mapping;
    private static final String[] REQUIRED={"items","title","stream_url","duration_seconds"};
    private static final Set<String> DANCE=new HashSet<>(Arrays.asList("dance","dans","dancing","dance tutorial","dance performance","dance class","dance choreography","dance fitness","traditional dance","contemporary dance","modern dance","ballroom dance","salsa","bachata","tango","ballet","balett","jazz dance","jazzdans","hip hop","hiphop","street dance","streetdance","folkdans","folk dance","folklore dance","line dance","linedance","breakdance","break dance","bhangra","flamenco","swing dance","kpop dance","k pop dance","nutida dans"));
    private static final Set<String> SAFE=new HashSet<>(Arrays.asList("g","pg","safe","general","general audiences","all ages","family","family friendly","nonsexual","non sexual","icke sexuell","alla åldrar"));
    CatalogModule(JSONObject input) throws Exception {
        mapping=new JSONObject();
        for(String key:REQUIRED){
            String path=input.optString(key,"");
            if(!validPath(path,"items".equals(key)))throw new IOException("Ange en giltig fältväg: "+key);
            mapping.put(key,path);
        }
        for(String key:new String[]{"content_class","dance_style","category","safety_rating"}){
            String path=input.optString(key,"");
            if(!path.isEmpty()){if(!validPath(path,false))throw new IOException("Ogiltig fältväg: "+key);mapping.put(key,path);}
        }
        if(!mapping.has("content_class")&&!(mapping.has("category")&&mapping.has("safety_rating")))
            throw new IOException("Ange antingen klassificeringsfält eller både kategori och ålders-/innehållsklassning.");
        if(mapping.has("category")!=mapping.has("safety_rating"))
            throw new IOException("Kategori och ålders-/innehållsklassning behövs tillsammans.");
        String unit=input.optString("duration_unit","seconds");
        if(!Arrays.asList("seconds","milliseconds","minutes").contains(unit))throw new IOException("Ogiltig längdenhet.");
        mapping.put("duration_unit",unit);
    }
    static boolean validPath(String path,boolean rootAllowed){
        return (rootAllowed&&"$".equals(path))||(path!=null&&path.length()<=180&&path.matches("[A-Za-z0-9_-]+(?:\\.[A-Za-z0-9_-]+){0,7}"));
    }
    static String label(Object v){return v instanceof String?((String)v).toLowerCase(Locale.ROOT).replaceAll("[_-]+"," ").trim().replaceAll("\\s+"," "):"";}
    static boolean isSafeRating(Object v){return SAFE.contains(label(v));}
    static boolean isDanceCategory(Object v){
        if(v instanceof JSONArray){JSONArray a=(JSONArray)v;for(int i=0;i<a.length()&&i<100;i++)if(DANCE.contains(label(a.opt(i))))return true;return false;}
        if(v instanceof String){for(String part:((String)v).split("[,;|]"))if(DANCE.contains(label(part)))return true;}
        return false;
    }
    private static Object read(Object root,String path){
        if("$".equals(path))return root;
        Object value=root;
        for(String field:path.split("\\.")){if(!(value instanceof JSONObject))return null;value=((JSONObject)value).opt(field);}
        return value;
    }
    private Object field(Object row,String key){String path=mapping.optString(key,"");return path.isEmpty()?null:read(row,path);}
    private static String categoryText(Object value){
        if(value instanceof String)return (String)value;
        if(value instanceof JSONArray){ArrayList<String> tags=new ArrayList<>();JSONArray a=(JSONArray)value;for(int i=0;i<a.length()&&i<30;i++)if(a.opt(i) instanceof String)tags.add(a.optString(i));return String.join(", ",tags);}
        return "";
    }
    JSONArray normalize(Object doc) throws Exception {
        Object source=read(doc,mapping.getString("items"));
        if(!(source instanceof JSONArray))throw new IOException("Modulen hittade ingen videolista i API-svaret.");
        JSONArray a=(JSONArray)source,result=new JSONArray();
        for(int i=0;i<a.length()&&i<5000;i++){
            JSONObject row=a.optJSONObject(i);if(row==null)continue;
            // General-audience metadata is required even if no user category filter is active.
            // When both explicit classification and a rating are supplied, neither may be unknown.
            Object cls=field(row,"content_class"),cat=field(row,"category");
            boolean classified=!mapping.has("content_class")||(cls instanceof String&&Catalog.isApprovedClass((String)cls));
            boolean safe=!mapping.has("safety_rating")||isSafeRating(field(row,"safety_rating"));
            if(!classified||!safe)continue;
            boolean dance=mapping.has("category")?isDanceCategory(cat):"nonsexual_dance".equals(cls);
            Object title=field(row,"title"),url=field(row,"stream_url"),duration=field(row,"duration_seconds");
            if(!(title instanceof String)||!(url instanceof String)||duration==null||duration==JSONObject.NULL)continue;
            double seconds;try{seconds=Double.parseDouble(duration.toString());}catch(Exception e){continue;}
            if("milliseconds".equals(mapping.getString("duration_unit")))seconds/=1000d;
            if("minutes".equals(mapping.getString("duration_unit")))seconds*=60d;
            if(!Double.isFinite(seconds)||seconds<1||seconds>864000)continue;
            JSONObject item=new JSONObject().put("title",title).put("stream_url",url).put("duration_seconds",(long)seconds).put("content_class",dance?"nonsexual_dance":"nonsexual_video");
            String style=categoryText(field(row,"dance_style"));if(style.isEmpty())style=categoryText(field(row,"category"));item.put("dance_style",style);
            result.put(item);if(result.length()>=1000)break;
        }
        return result;
    }
    private static String findArray(Object doc,String path,int depth){
        if(doc instanceof JSONArray){JSONArray a=(JSONArray)doc;if(a.length()==0||a.optJSONObject(0)!=null)return path.isEmpty()?"$":path;return null;}
        if(!(doc instanceof JSONObject)||depth>5)return null;
        JSONObject obj=(JSONObject)doc;
        for(String key:new String[]{"videos","results","items","data","entries","response","catalog"}){
            Object v=obj.opt(key);if(v==null)continue;
            String candidate=findArray(v,path.isEmpty()?key:path+"."+key,depth+1);
            if(candidate!=null)return candidate;
        }
        return null;
    }
    private static String firstField(JSONObject sample,String... fields){
        for(String f:fields){Object v=read(sample,f);if(v!=null&&v!=JSONObject.NULL)return f;}return "";
    }
    /** Guesses only field names, never a rating or classification value. User approves the mapping. */
    static JSONObject suggest(Object doc) throws Exception {
        String path=findArray(doc,"",0);if(path==null)path="videos";
        Object arr=read(doc,path);JSONObject sample=arr instanceof JSONArray?((JSONArray)arr).optJSONObject(0):null;if(sample==null)sample=new JSONObject();
        JSONObject hint=new JSONObject().put("items",path);
        String duration=firstField(sample,"duration_seconds","durationSeconds","duration_ms","durationMs","duration_minutes","durationMinutes","duration","length_seconds","length");
        hint.put("title",firstField(sample,"title","name","video_title","snippet.title"));
        hint.put("stream_url",firstField(sample,"stream_url","video_url","playback_url","media.url","video.url","url"));
        hint.put("duration_seconds",duration);
        hint.put("duration_unit",duration.endsWith("_ms")||duration.endsWith("Ms")?"milliseconds":duration.toLowerCase(Locale.ROOT).endsWith("minutes")?"minutes":"seconds");
        hint.put("content_class",firstField(sample,"content_class","classification"));
        hint.put("category",firstField(sample,"category","categories","genre","genres","tags"));
        hint.put("safety_rating",firstField(sample,"safety_rating","content_rating","age_rating","rating","audience"));
        hint.put("dance_style",firstField(sample,"dance_style","style"));
        // Unpaired suggestion cannot enforce a mixed-provider classification; leave it editable.
        if(hint.optString("category").isEmpty()||hint.optString("safety_rating").isEmpty()){
            if(!hint.optString("content_class").isEmpty()){hint.put("category","");hint.put("safety_rating","");}
        }
        return hint;
    }
}
