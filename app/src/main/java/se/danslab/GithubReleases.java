package se.danslab;

import org.json.*;
import java.io.*;
import java.net.*;
import java.security.*;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;

/** Downloads an explicitly selected published APK; never loads it in Danzlab's process. */
final class GithubReleases {
    static final long MAX_BYTES=100L*1024*1024;
    private static final Set<String> REDIRECT_HOSTS=new HashSet<>(Arrays.asList(
        "github.com","release-assets.githubusercontent.com","objects.githubusercontent.com","github-releases.githubusercontent.com"));
    static final class Asset {
        final String repo,tag,name,url,sha256;
        final long size;
        Asset(String repo,String tag,String name,String url,String sha256,long size){
            this.repo=repo;this.tag=tag;this.name=name;this.url=url;this.sha256=sha256;this.size=size;
        }
        String label(){return name+" · "+String.format(Locale.ROOT,"%.1f MB",size/1048576d);}
    }
    static boolean validDownload(String slug,String raw,String name) {
        try {
            URI u=new URI(raw);
            String path=u.getPath(),prefix="/"+slug+"/releases/download/";
            if(!"https".equalsIgnoreCase(u.getScheme())||!"github.com".equalsIgnoreCase(u.getHost())||
                u.getUserInfo()!=null||u.getPort()!=-1||u.getRawQuery()!=null||u.getRawFragment()!=null||
                path==null||!path.toLowerCase(Locale.ROOT).startsWith(prefix.toLowerCase(Locale.ROOT))||
                !path.endsWith("/"+name)||!name.matches("[A-Za-z0-9._+() -]{1,180}\\.apk"))return false;
            for(String part:path.split("/"))if(part.equals(".")||part.equals(".."))return false;
            return !u.getRawPath().toLowerCase(Locale.ROOT).contains("%2f");
        }catch(Exception e){return false;}
    }
    static ArrayList<Asset> latest(String raw) throws Exception {
        GithubRepoLink repo=GithubRepoLink.parse(raw);JSONObject release;
        try{release=Catalog.fetchJson("https://api.github.com/repos/"+repo.slug()+"/releases/latest");}
        catch(Catalog.HttpStatus e){if(e.code==404)throw new IOException("Repot saknar en publicerad Android-release. En källkods-ZIP kan inte installeras som APK.");
            if(e.code==403||e.code==429)throw new IOException("GitHub begränsar API-anrop. Försök igen senare.");throw e;}
        if(release.optBoolean("draft")||release.optBoolean("prerelease"))throw new IOException("Ingen stabil release hittades.");
        String tag=release.optString("tag_name","").trim();
        if(tag.isEmpty()||tag.length()>200)throw new IOException("GitHub-releasen saknar en giltig version.");
        JSONArray a=release.optJSONArray("assets");ArrayList<Asset> result=new ArrayList<>();
        if(a!=null)for(int i=0;i<a.length()&&result.size()<30;i++){
            JSONObject x=a.optJSONObject(i);if(x==null)continue;
            String name=x.optString("name"),url=x.optString("browser_download_url"),digest=x.optString("digest");
            long size=x.optLong("size",-1);
            if(!"uploaded".equals(x.optString("state"))||size<=0||size>MAX_BYTES||!validDownload(repo.slug(),url,name))continue;
            if(digest.equals("null"))digest="";
            if(!digest.isEmpty()&&!digest.matches("sha256:[a-fA-F0-9]{64}"))continue;
            result.add(new Asset(repo.slug(),tag,name,url,digest.isEmpty()?"":digest.substring(7).toLowerCase(Locale.ROOT),size));
        }
        if(result.isEmpty())throw new IOException("Releasen innehåller ingen kompatibel APK (max 100 MB).");
        return result;
    }
    static boolean safeRedirect(String raw){
        try{
            URI u=new URI(raw);
            return "https".equalsIgnoreCase(u.getScheme())&&u.getHost()!=null&&REDIRECT_HOSTS.contains(u.getHost().toLowerCase(Locale.ROOT))&&
                u.getUserInfo()==null&&u.getPort()==-1&&u.getRawFragment()==null;
        }catch(Exception e){return false;}
    }
    static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte x:b)s.append(String.format(Locale.ROOT,"%02x",x&255));return s.toString();}
    static String download(Asset asset,File dest) throws Exception {
        if(!validDownload(asset.repo,asset.url,asset.name)||asset.size<=0||asset.size>MAX_BYTES)throw new IOException("Ogiltig APK-adress.");
        URL next=new URL(asset.url);
        long deadline=System.nanoTime()+java.util.concurrent.TimeUnit.MINUTES.toNanos(3);
        boolean success=false;
        try{
            for(int redirects=0;redirects<6;redirects++){
                if(!safeRedirect(next.toString()))throw new IOException("Nedladdningen gick utanför GitHubs tillåtna servrar.");
                HttpsURLConnection c=(HttpsURLConnection)next.openConnection();
                c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(15000);
                c.setRequestProperty("User-Agent","Danzlab/0.4 Android release installer");
                c.setRequestProperty("Accept-Encoding","identity");
                try{
                    int status=c.getResponseCode();
                    if(status==301||status==302||status==303||status==307||status==308){
                        String location=c.getHeaderField("Location");if(location==null)throw new IOException("GitHub saknar nedladdningsadress.");
                        next=new URL(next,location);continue;
                    }
                    if(status!=200)throw new IOException("Nedladdningen svarade HTTP "+status);
                    long length=c.getContentLengthLong();if(length>=0&&length!=asset.size)throw new IOException("APK-filens storlek har ändrats.");
                    MessageDigest hash=MessageDigest.getInstance("SHA-256");long read=0;
                    try(InputStream in=c.getInputStream();FileOutputStream out=new FileOutputStream(dest)){
                        byte[] b=new byte[32768];int n;
                        while((n=in.read(b))!=-1){
                            if(Thread.currentThread().isInterrupted()||System.nanoTime()>deadline)throw new IOException("Nedladdningen avbröts.");
                            read+=n;if(read>asset.size||read>MAX_BYTES)throw new IOException("APK-filen är för stor.");
                            hash.update(b,0,n);out.write(b,0,n);
                        }
                    }
                    if(read!=asset.size)throw new IOException("APK-filen är ofullständig.");
                    String actual=hex(hash.digest());
                    if(!asset.sha256.isEmpty()&&!actual.equals(asset.sha256))throw new IOException("SHA-256 stämmer inte. Filen har tagits bort.");
                    success=true;return actual;
                }finally{c.disconnect();}
            }
            throw new IOException("För många omdirigeringar.");
        }finally{if(!success)dest.delete();}
    }
}
