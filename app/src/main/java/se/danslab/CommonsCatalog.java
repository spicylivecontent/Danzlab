package se.danslab;
import org.json.*;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;

/** Small, curated collection. No automatic import of unreviewed media. */
final class CommonsCatalog {
    private static final class Reviewed {
        final String file,title,style,credit,license,licenseUrl;final long seconds;
        Reviewed(String file,String title,String style,long seconds,String credit,String license,String licenseUrl) {
            this.file=file;this.title=title;this.style=style;this.seconds=seconds;this.credit=credit;this.license=license;this.licenseUrl=licenseUrl;
        }
    }
    private static final Reviewed[] REVIEWED={
        new Reviewed("Persona dance rehearsal.webm","Persona – repetition av dansföreställning","Nutida dans / contemporary dance",1040,
            "SZERVÁC Attila · koreografi: Krisztina Varga","CC BY-SA 4.0","https://creativecommons.org/licenses/by-sa/4.0/"),
        new Reviewed("Okadama Lion Dance 2015.webm","Okadama – traditionell japansk lejondans","Folkdans / traditional dance",1384,
            "禁樹なずな","CC BY-SA 3.0","https://creativecommons.org/licenses/by-sa/3.0/")
    };
    static ArrayList<Catalog.Entry> fetch() throws Exception {
        StringBuilder names=new StringBuilder();for(Reviewed r:REVIEWED){if(names.length()>0)names.append('|');names.append("File:").append(r.file);}
        String url="https://commons.wikimedia.org/w/api.php?action=query&format=json&formatversion=2&prop=videoinfo&viprop=url%7Csize%7Cmime%7Cextmetadata&viextmetadatafilter=LicenseShortName&titles="+URLEncoder.encode(names.toString(),"UTF-8");
        JSONArray pages=Catalog.fetchJson(url).getJSONObject("query").getJSONArray("pages");
        ArrayList<Catalog.Entry> list=new ArrayList<>();
        for(int i=0;i<pages.length();i++){
            JSONObject page=pages.optJSONObject(i);if(page==null)continue;
            String title=page.optString("title");
            for(Reviewed r:REVIEWED){
                if(!title.replace('_',' ').equals("File:"+r.file))continue;
                JSONArray infos=page.optJSONArray("videoinfo");if(infos==null||infos.length()==0)continue;
                JSONObject info=infos.optJSONObject(0);if(info==null||!info.optString("mime").startsWith("video/"))continue;
                JSONObject meta=info.optJSONObject("extmetadata");if(meta==null)continue;
                JSONObject license=meta.optJSONObject("LicenseShortName");
                if(license==null||!r.license.equalsIgnoreCase(license.optString("value").trim()))continue;
                double duration=info.optDouble("duration",r.seconds);
                if(!Double.isFinite(duration)||duration<900||duration>864000)continue;
                try{
                    URL media=Catalog.secureUrl(info.getString("url"));
                    if(!"upload.wikimedia.org".equalsIgnoreCase(media.getHost()))continue;
                    String pageUrl="https://commons.wikimedia.org/wiki/File:"+URLEncoder.encode(r.file.replace(' ','_'),"UTF-8").replace("+","%20");
                    list.add(new Catalog.Entry(r.title,media.toString(),r.style,Math.round(duration),
                        r.credit+" · "+r.license+" · Wikimedia Commons",pageUrl,r.licenseUrl));
                }catch(Exception ignored){}
            }
        }
        Catalog.sort(list);return list;
    }
}
