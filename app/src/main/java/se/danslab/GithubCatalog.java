package se.danslab;

import org.json.*;
import java.io.IOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import android.util.Base64;

/** Imports data only. It never clones, builds, or executes repository code. */
final class GithubCatalog {
    private static final int MAX_BYTES=1_000_000;
    static final class Resolved {
        final String name,url,kind,repo;final JSONObject mapping;
        Resolved(String name,String url,String kind,String repo){this(name,url,kind,repo,null);}
        Resolved(String name,String url,String kind,String repo,JSONObject mapping){this.name=name;this.url=url;this.kind=kind;this.repo=repo;this.mapping=mapping;}
    }
    private static final class FileData {
        final String url;final Object doc;
        FileData(String url,Object doc){this.url=url;this.doc=doc;}
    }
    static Resolved resolve(String link) throws Exception {
        GithubRepoLink repo=GithubRepoLink.parse(link);
        final FileData config=file(repo,"danzlab.json");
        if(config!=null){
            if(!(config.doc instanceof JSONObject))throw new IOException("danzlab.json måste vara ett JSON-objekt.");
            JSONObject manifest=(JSONObject)config.doc;
            String schema=manifest.optString("schema");
            if(!"danzlab-source-v1".equals(schema)&&!"danzlab-adapter-v2".equals(schema))throw new IOException("Repots danzlab.json har ett okänt format.");
            String name=manifest.optString("name",repo.slug()).trim();
            if(name.isEmpty()||name.length()>100)name=repo.slug();
            String endpoint=manifest.optString("endpoint","").trim();
            String catalog=manifest.optString("catalog","").trim();
            if("danzlab-adapter-v2".equals(schema)){
                if(endpoint.isEmpty()||!catalog.isEmpty()||manifest.optJSONObject("mapping")==null)throw new IOException("Adaptermodulen kräver endpoint och mapping.");
                CatalogModule module=new CatalogModule(manifest.getJSONObject("mapping"));
                URL u=Catalog.secureUrl(endpoint);
                return new Resolved(name,u.toString(),"API-adaptermodul",repo.slug(),module.mapping);
            }
            if(!endpoint.isEmpty()&&!catalog.isEmpty())throw new IOException("Manifestet ska ange antingen endpoint eller catalog, inte båda.");
            if(!endpoint.isEmpty()){
                // The caller must show this address and ask before using it.
                URL u=Catalog.secureUrl(endpoint);
                return new Resolved(name,u.toString(),"API-konfiguration",repo.slug());
            }
            if(!catalog.isEmpty()){
                FileData data=file(repo,catalog);
                if(data==null)throw new IOException("Manifestets katalogfil hittades inte.");
                Catalog.videoArray(data.doc);
                return new Resolved(name,data.url,"JSON-katalog",repo.slug());
            }
            throw new IOException("Manifestet saknar katalogfil eller API-adress.");
        }
        for(String path:new String[]{"catalog.json","api/catalog.json"}){
            FileData data=file(repo,path);
            if(data!=null){
                try{Catalog.videoArray(data.doc);return new Resolved(repo.slug(),data.url,"JSON-katalog",repo.slug());}
                catch(IOException ignored){}
            }
        }
        throw new IOException("Repot saknar ett kompatibelt danzlab.json eller catalog.json. Källkodsprojekt behöver ett publicerat dansvideo-API.");
    }
    static boolean isContentsAddress(String endpoint) {
        try{
            java.net.URI u=new java.net.URI(endpoint);
            return "https".equalsIgnoreCase(u.getScheme())&&"api.github.com".equalsIgnoreCase(u.getHost())&&
                u.getRawPath()!=null&&u.getRawPath().startsWith("/repos/")&&u.getRawPath().contains("/contents/");
        }catch(Exception e){return false;}
    }
    static Object fetchPublicCatalog(String endpoint) throws Exception {
        java.net.URI u=Catalog.secureUrl(endpoint).toURI();
        if(u.getPort()!=-1||u.getRawQuery()!=null||!"api.github.com".equalsIgnoreCase(u.getHost()))
            throw new IOException("Ogiltig GitHub-katalogadress.");
        String[] parts=u.getRawPath().split("/",5);
        // /repos/{owner}/{repo}/contents/{path}; split the tail explicitly.
        if(parts.length!=5||!"repos".equals(parts[1])||!parts[4].startsWith("contents/"))
            throw new IOException("Ogiltig GitHub-katalogadress.");
        GithubRepoLink repo=GithubRepoLink.parse(parts[2]+"/"+parts[3]);
        String path=parts[4].substring("contents/".length());
        FileData data=file(repo,path);
        if(data==null)throw new IOException("GitHub-katalogen hittades inte.");
        return data.doc;
    }
    private static FileData file(GithubRepoLink repo,String path) throws Exception {
        if(!GithubRepoLink.safeJsonPath(path))throw new IOException("Ogiltig katalogfil i manifestet.");
        String endpoint="https://api.github.com/repos/"+repo.slug()+"/contents/"+path;
        JSONObject x;
        try{x=Catalog.fetchJson(endpoint);}
        catch(Catalog.HttpStatus e){
            if(e.code==404)return null;
            if(e.code==403||e.code==429)throw new IOException("GitHub begränsar API-anrop just nu. Försök igen senare.");
            throw e;
        }
        if(!"file".equals(x.optString("type"))||!path.equals(x.optString("path")))throw new IOException("GitHub-objektet är inte en vanlig katalogfil.");
        long size=x.optLong("size",-1);
        if(size<0||size>MAX_BYTES||!"base64".equals(x.optString("encoding")))throw new IOException("Katalogfilen måste vara läsbar JSON och högst 1 MB.");
        URL download=Catalog.secureUrl(x.getString("download_url"));
        if(!"raw.githubusercontent.com".equalsIgnoreCase(download.getHost())||
           !download.getPath().toLowerCase(java.util.Locale.ROOT).startsWith(("/"+repo.slug()+"/").toLowerCase(java.util.Locale.ROOT)))
            throw new IOException("Katalogens nedladdningsadress matchar inte repot.");
        byte[] bytes=Base64.decode(x.getString("content"),Base64.DEFAULT);
        if(bytes.length!=size||bytes.length>MAX_BYTES)throw new IOException("Ogiltig katalogfil.");
        Object doc=new JSONTokener(new String(bytes,StandardCharsets.UTF_8)).nextValue();
        // Persist the stable Contents API address, not the potentially temporary raw download URL.
        return new FileData(endpoint,doc);
    }
}
