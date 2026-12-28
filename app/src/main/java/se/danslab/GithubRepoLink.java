package se.danslab;
import java.net.URI;
import java.util.regex.Pattern;

/** Strictly accepts a public GitHub repository root, not arbitrary URLs or code paths. */
final class GithubRepoLink {
    private static final Pattern OWNER=Pattern.compile("[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})");
    private static final Pattern REPO=Pattern.compile("[A-Za-z0-9_.-]{1,100}");
    final String owner,repo;
    private GithubRepoLink(String owner,String repo){this.owner=owner;this.repo=repo;}
    String slug(){return owner+"/"+repo;}
    static GithubRepoLink parse(String input) throws Exception {
        String raw=input.trim();
        if(raw.matches("[a-zA-Z0-9_.-]+/[a-zA-Z0-9_.-]+/?"))raw="https://github.com/"+raw;
        else if(raw.startsWith("github.com/"))raw="https://"+raw;
        URI uri=new URI(raw);
        if(!"https".equalsIgnoreCase(uri.getScheme())||!"github.com".equalsIgnoreCase(uri.getHost())||
            uri.getUserInfo()!=null||uri.getPort()!=-1||uri.getRawQuery()!=null||uri.getRawFragment()!=null)
            throw new IllegalArgumentException("Ange en offentlig GitHub-repolänk, t.ex. https://github.com/ägare/repo.");
        String path=uri.getRawPath();
        if(path==null||!path.matches("/[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+/?"))
            throw new IllegalArgumentException("Ange repots huvudadress, inte en länk till en fil eller mapp.");
        String[] parts=path.substring(1).split("/");
        String owner=parts[0],repo=parts[1];
        if(repo.endsWith(".git"))repo=repo.substring(0,repo.length()-4);
        if(!OWNER.matcher(owner).matches()||!REPO.matcher(repo).matches()||repo.equals(".")||repo.equals(".."))
            throw new IllegalArgumentException("Ogiltigt GitHub-reponamn.");
        return new GithubRepoLink(owner,repo);
    }
    static boolean safeJsonPath(String path){
        if(!path.matches("[A-Za-z0-9_.-]+(?:/[A-Za-z0-9_.-]+)*\\.json")||path.length()>200)return false;
        for(String part:path.split("/"))if(part.equals(".")||part.equals("..")||part.equalsIgnoreCase(".git"))return false;
        return true;
    }
}
