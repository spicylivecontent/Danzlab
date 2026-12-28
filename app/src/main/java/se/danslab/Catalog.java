package se.danslab;
import org.json.*;
import java.util.ArrayList;
import java.io.*;
import java.net.*;
import javax.net.ssl.HttpsURLConnection;
final class Catalog {
    static final class Entry {
        final String title, url, style, attribution, sourceUrl, licenseUrl;
        final long seconds;
        Entry(String title, String url, String style, long seconds) {
            this(title,url,style,seconds,"","","");
        }
        Entry(String title,String url,String style,long seconds,String attribution,String sourceUrl,String licenseUrl) {
            this.title=title;this.url=url;this.style=style;this.seconds=seconds;
            this.attribution=attribution;this.sourceUrl=sourceUrl;this.licenseUrl=licenseUrl;
        }
        String duration() { return String.format(java.util.Locale.ROOT, "%d:%02d", seconds/60,seconds%60); }
    }
    static URL secureUrl(String raw) throws Exception {
        URI uri = new URI(raw);
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost()==null || uri.getUserInfo()!=null || uri.getFragment()!=null)
            throw new IOException("Ange en giltig HTTPS-adress.");
        return uri.toURL();
    }
    static JSONObject fetchJson(String endpoint) throws Exception {
        HttpsURLConnection c=(HttpsURLConnection)secureUrl(endpoint).openConnection();
        c.setConnectTimeout(10000);c.setReadTimeout(10000);
        c.setInstanceFollowRedirects(false);
        c.setRequestProperty("Accept","application/json");
        c.setRequestProperty("User-Agent","Danzlab/0.2 (https://github.com/spicylivecontent/Danzlab; Android catalog)");
        try {
            if(c.getResponseCode()!=200)throw new IOException("API svarade HTTP "+c.getResponseCode());
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] b=new byte[8192];int n;int size=0;
                while((n=in.read(b))!=-1){size+=n;if(size>2_000_000)throw new IOException("API-svaret är för stort.");out.write(b,0,n);}
                return new JSONObject(new String(out.toByteArray(),java.nio.charset.StandardCharsets.UTF_8));
            }
        }finally{c.disconnect();}
    }
    static void sort(ArrayList<Entry> entries) {
        entries.sort(java.util.Comparator.comparingLong((Entry entry)->entry.seconds).reversed().thenComparing(entry->entry.title,String.CASE_INSENSITIVE_ORDER));
    }
    static ArrayList<Entry> fetch(String endpoint) throws Exception {
        JSONArray items=fetchJson(endpoint).getJSONArray("videos");
        ArrayList<Entry> result=new ArrayList<>();
        for(int i=0;i<items.length()&&result.size()<500;i++){
            JSONObject v=items.optJSONObject(i);if(v==null)continue;
            long sec=v.optLong("duration_seconds",-1);
            if(sec<0||sec>864000||!RustCore.visible(sec*1000,15)||!"nonsexual_dance".equals(v.optString("content_class")))continue;
            String name=v.optString("title").trim();if(name.isEmpty())continue;
            try{result.add(new Entry(name,secureUrl(v.getString("stream_url")).toString(),v.optString("dance_style"),sec));}
            catch(Exception ignored){}
        }
        sort(result);return result;
    }
}
