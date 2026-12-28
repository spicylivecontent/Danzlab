package se.danslab;
import org.json.*;
import java.util.ArrayList;
import java.io.*;
import java.net.*;
import javax.net.ssl.HttpsURLConnection;
final class Catalog {
    static final class Entry {
        final String title, url, style;
        final long seconds;
        Entry(String title, String url, String style, long seconds) {
            this.title = title; this.url = url; this.style = style; this.seconds = seconds;
        }
        String duration() { return String.format(java.util.Locale.ROOT, "%d:%02d", seconds/60,seconds%60); }
    }
    static URL secureUrl(String raw) throws Exception {
        URI uri = new URI(raw);
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost()==null || uri.getUserInfo()!=null || uri.getFragment()!=null)
            throw new IOException("Ange en giltig HTTPS-adress.");
        return uri.toURL();
    }
    static ArrayList<Entry> fetch(String endpoint) throws Exception {
        HttpsURLConnection c = (HttpsURLConnection)secureUrl(endpoint).openConnection();
        c.setConnectTimeout(8000); c.setReadTimeout(8000);
        c.setInstanceFollowRedirects(false);
        c.setRequestProperty("Accept","application/json");
        try {
            if(c.getResponseCode()!=200) throw new IOException("API svarade HTTP "+c.getResponseCode());
            byte[] data;
            try(InputStream in = c.getInputStream(); ByteArrayOutputStream out=new ByteArrayOutputStream()) {
                byte[] b=new byte[8192]; int n; int size=0;
                while((n=in.read(b))!=-1) {
                    size+=n; if(size>2_000_000) throw new IOException("API-svaret är för stort.");
                    out.write(b,0,n);
                }
                data=out.toByteArray();
            }
            JSONArray items=new JSONObject(new String(data,java.nio.charset.StandardCharsets.UTF_8)).getJSONArray("videos");
            ArrayList<Entry> result=new ArrayList<>();
            for(int i=0;i<items.length() && result.size()<500;i++){
                JSONObject v=items.optJSONObject(i); if(v==null) continue;
                long sec=v.optLong("duration_seconds",-1);
                if(sec<0 || sec>864000 || !RustCore.visible(sec*1000,15) || !"nonsexual_dance".equals(v.optString("content_class"))) continue;
                String name=v.optString("title").trim(); if(name.isEmpty()) continue;
                try { result.add(new Entry(name,secureUrl(v.getString("stream_url")).toString(),v.optString("dance_style"),sec)); }
                catch(Exception ignored) {}
            }
            result.sort(java.util.Comparator.comparingLong((Entry entry)->entry.seconds).reversed().thenComparing(entry->entry.title, String.CASE_INSENSITIVE_ORDER));
            return result;
        } finally { c.disconnect(); }
    }
}
