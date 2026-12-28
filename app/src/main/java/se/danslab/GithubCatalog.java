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
        final String name,url,kind,repo;
        Resolved(String name,String url,String kind,String repo){this.name=name;this.url=url;this.kind=kind;this.repo=repo;}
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
            if(!"danzlab-source-v1".equals(manifest.optString("schema")))throw new IOException("Repots danzlab.json har ett okänt format.");
            String name=manifest.optString("name",repo.slug()).trim();
            if(name.isEmpty()||name.length()>100)name=repo.slug();
            String endpoint=manifest.optString("endpoint","").trim();
            String catalog=manifest.optString("catalog","").trim();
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
        return new FileData(download.toString(),doc);
    }
}
