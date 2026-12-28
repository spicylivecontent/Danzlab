package se.danslab;
import org.json.*;
import java.util.ArrayList;
import java.io.*;
import java.net.*;
import javax.net.ssl.HttpsURLConnection;
final class Catalog {
    static final class Entry {
        final String title, url, style, attribution, sourceUrl, licenseUrl, originId, originName, contentClass;
        final long seconds;
        Entry(String title, String url, String style, long seconds) {
            this(title,url,style,seconds,"","","");
        }
        Entry(String title,String url,String style,long seconds,String attribution,String sourceUrl,String licenseUrl) {
            this(title,url,style,seconds,attribution,sourceUrl,licenseUrl,"","","nonsexual_dance");
        }
        Entry(String title,String url,String style,long seconds,String attribution,String sourceUrl,String licenseUrl,String originId,String originName,String contentClass) {
            this.title=title;this.url=url;this.style=style;this.seconds=seconds;
            this.attribution=attribution;this.sourceUrl=sourceUrl;this.licenseUrl=licenseUrl;this.originId=originId;this.originName=originName;this.contentClass=contentClass;
        }
        Entry withOrigin(String id,String name){return new Entry(title,url,style,seconds,attribution,sourceUrl,licenseUrl,id,name,contentClass);}
        Entry withContentClass(String value){return new Entry(title,url,style,seconds,attribution,sourceUrl,licenseUrl,originId,originName,value);}
        String duration() { return String.format(java.util.Locale.ROOT, "%d:%02d", seconds/60,seconds%60); }
    }
    static URL secureUrl(String raw) throws Exception {
        URI uri = new URI(raw);
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost()==null || uri.getUserInfo()!=null || uri.getFragment()!=null)
            throw new IOException("Ange en giltig HTTPS-adress.");
        return uri.toURL();
    }
    static final class HttpStatus extends IOException {
        final int code;
        HttpStatus(int code){super("API svarade HTTP "+code);this.code=code;}
    }
    static Object fetchDocument(String endpoint) throws Exception {
        HttpsURLConnection c=(HttpsURLConnection)secureUrl(endpoint).openConnection();
        c.setConnectTimeout(10000);c.setReadTimeout(10000);
        c.setInstanceFollowRedirects(false);
        c.setRequestProperty("Accept","application/json");
        c.setRequestProperty("User-Agent","Danzlab/0.6 (https://github.com/spicylivecontent/Danzlab; Android catalog)");
        try {
            int status=c.getResponseCode();if(status!=200)throw new HttpStatus(status);
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] b=new byte[8192];int n;int size=0;
                while((n=in.read(b))!=-1){size+=n;if(size>2_000_000)throw new IOException("API-svaret är för stort.");out.write(b,0,n);}
                return new JSONTokener(new String(out.toByteArray(),java.nio.charset.StandardCharsets.UTF_8)).nextValue();
            }
        }finally{c.disconnect();}
    }
    static JSONObject fetchJson(String endpoint) throws Exception {
        Object doc=fetchDocument(endpoint);
        if(!(doc instanceof JSONObject))throw new IOException("API-svaret är inte ett JSON-objekt.");
        return (JSONObject)doc;
    }
    static JSONArray videoArray(Object doc) throws IOException {
        if(doc instanceof JSONArray)return (JSONArray)doc;
        if(doc instanceof JSONObject){
            JSONArray videos=((JSONObject)doc).optJSONArray("videos");
            if(videos!=null)return videos;
        }
        throw new IOException("Katalogen måste innehålla en videos-lista.");
    }
    static void sort(ArrayList<Entry> entries) {
        entries.sort(java.util.Comparator.comparingLong((Entry entry)->entry.seconds).reversed().thenComparing(entry->entry.title,String.CASE_INSENSITIVE_ORDER));
    }
    static ArrayList<Entry> fetch(String endpoint) throws Exception {
        Object data=GithubCatalog.isContentsAddress(endpoint)?GithubCatalog.fetchPublicCatalog(endpoint):fetchDocument(endpoint);
        return fromItems(videoArray(data));
    }
    static ArrayList<Entry> fetch(String endpoint,JSONObject mapping) throws Exception {
        if(mapping==null)return fetch(endpoint);
        return fromItems(new CatalogModule(mapping).normalize(fetchDocument(endpoint)));
    }
    static boolean isApprovedClass(String value){return "nonsexual_dance".equals(value)||"nonsexual_video".equals(value);}
    private static ArrayList<Entry> fromItems(JSONArray items) throws Exception {
        ArrayList<Entry> result=new ArrayList<>();
        for(int i=0;i<items.length()&&result.size()<500;i++){
            JSONObject v=items.optJSONObject(i);if(v==null)continue;
            long sec=v.optLong("duration_seconds",-1);
            String contentClass=v.optString("content_class");if(sec<1||sec>864000||!isApprovedClass(contentClass))continue;
            String name=v.optString("title").trim();if(name.isEmpty())continue;
            try{result.add(new Entry(name,secureUrl(v.getString("stream_url")).toString(),v.optString("dance_style"),sec).withContentClass(contentClass));}
            catch(Exception ignored){}
        }
        sort(result);return result;
    }
}
