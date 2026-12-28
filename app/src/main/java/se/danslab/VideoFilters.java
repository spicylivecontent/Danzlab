package se.danslab;

import java.util.*;
import java.util.function.Predicate;

/** User-selectable filters, separate from the catalog's content and transport validation. */
final class VideoFilters {
    static final int DEFAULT_MIN=15, MAX_MINUTES=14400;
    static final String[] SORT_LABELS={"Längst först","Kortast först","Titel A–Ö","Titel Ö–A","Slumpmässigt"};
    final int minimumMinutes,maximumMinutes,order;
    final String include,exclude;
    final boolean requireAllWords,requireAllCategories,allSources,danceOnly;
    final Set<String> sources;
    final long seed;
    VideoFilters(int minimumMinutes,int maximumMinutes,String include,String exclude,boolean requireAllWords,
                 boolean requireAllCategories,boolean allSources,Collection<String> sources,int order,long seed){
        this(minimumMinutes,maximumMinutes,include,exclude,requireAllWords,requireAllCategories,allSources,sources,order,seed,true);
    }
    VideoFilters(int minimumMinutes,int maximumMinutes,String include,String exclude,boolean requireAllWords,
                 boolean requireAllCategories,boolean allSources,Collection<String> sources,int order,long seed,boolean danceOnly){
        if(minimumMinutes<0||maximumMinutes<0||minimumMinutes>MAX_MINUTES||maximumMinutes>MAX_MINUTES||
                (maximumMinutes>0&&maximumMinutes<minimumMinutes))throw new IllegalArgumentException("Längdintervallet är ogiltigt.");
        if(order<0||order>=SORT_LABELS.length)throw new IllegalArgumentException("Ogiltig sortering.");
        this.minimumMinutes=minimumMinutes;this.maximumMinutes=maximumMinutes;this.include=include;this.exclude=exclude;
        this.requireAllWords=requireAllWords;this.requireAllCategories=requireAllCategories;
        this.allSources=allSources;this.sources=Collections.unmodifiableSet(new LinkedHashSet<>(sources));this.order=order;this.seed=seed;this.danceOnly=danceOnly;
    }
    static VideoFilters defaults(){return new VideoFilters(DEFAULT_MIN,0,"","",true,false,true,Collections.emptySet(),0,0);}
    boolean allowsMillis(long millis){
        return millis>0&&millis<=864_000_000L&&millis>=minimumMinutes*60_000L&&(maximumMinutes==0||millis<=maximumMinutes*60_000L);
    }
    boolean allowsSource(String id){return allSources||sources.contains(id);}
    static String normalized(String text){return text.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+"," ").trim().replaceAll("\\s+"," ");}
    static ArrayList<String> terms(String raw){
        ArrayList<String> result=new ArrayList<>();
        for(String term:CategoryFilters.parse(raw)){String n=normalized(term);if(!n.isEmpty()&&!result.contains(n))result.add(n);}
        return result;
    }
    private static boolean containsPhrase(String normalizedText,String normalizedTerm){
        return (" "+normalizedText+" ").contains(" "+normalizedTerm+" ");
    }
    boolean allowsWords(String title,String style){
        String haystack=normalized(title+" "+style);
        for(String term:terms(exclude))if(containsPhrase(haystack,term))return false;
        ArrayList<String> included=terms(include);
        return matches(included,requireAllWords,t->containsPhrase(haystack,t));
    }
    static boolean matches(Collection<String> terms,boolean all,Predicate<String> predicate){
        if(terms.isEmpty())return true;
        for(String term:terms){boolean match=predicate.test(term);if(all&&!match)return false;if(!all&&match)return true;}
        return all;
    }
    boolean allows(Catalog.Entry entry){return Catalog.isApprovedClass(entry.contentClass)&&(!danceOnly||"nonsexual_dance".equals(entry.contentClass))&&allowsMillis(entry.seconds*1000L)&&allowsSource(entry.originId)&&allowsWords(entry.title,entry.style);}
    void sort(List<Catalog.Entry> list){
        java.text.Collator swedish=java.text.Collator.getInstance(new Locale("sv","SE"));swedish.setStrength(java.text.Collator.SECONDARY);
        Comparator<Catalog.Entry> title=Comparator.comparing((Catalog.Entry e)->e.title,swedish).thenComparing(e->e.url);
        switch(order){
            case 1:list.sort(Comparator.comparingLong((Catalog.Entry e)->e.seconds).thenComparing(title));break;
            case 2:list.sort(title);break;
            case 3:list.sort(title.reversed());break;
            case 4:list.sort(Comparator.comparing(e->e.url));Collections.shuffle(list,new Random(seed));break;
            default:list.sort(Comparator.comparingLong((Catalog.Entry e)->e.seconds).reversed().thenComparing(title));break;
        }
    }
    String durationLabel(){
        if(minimumMinutes==0&&maximumMinutes==0)return "Alla längder";
        if(maximumMinutes==0)return minimumMinutes+"+ min";
        if(minimumMinutes==0)return "Högst "+maximumMinutes+" min";
        return minimumMinutes+"–"+maximumMinutes+" min";
    }
    String sourceLabel(){return allSources?"Alla källor":sources.size()+" valda källor";}
}
