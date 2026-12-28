package se.danslab;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class VideoFiltersTest {
    private static Catalog.Entry clip(String title,long seconds,String id){
        return new Catalog.Entry(title,"https://example.org/"+id+".mp4","Salsa",seconds).withOrigin(id,id);
    }
    @Test public void danceOnlyCanBeSwitchedOffWithoutChangingCatalogValidation(){
        Catalog.Entry general=clip("Workshop",1200,"a").withContentClass("nonsexual_video");
        assertFalse(VideoFilters.defaults().allows(general));
        assertTrue(new VideoFilters(0,0,"","",true,false,true,Collections.emptySet(),0,1,false).allows(general));
        assertTrue(Catalog.isApprovedClass("nonsexual_video"));assertFalse(Catalog.isApprovedClass("unknown"));
    }
    @Test public void durationIsConfigurableAndDefaultRemainsFifteen(){
        VideoFilters defaultFilters=VideoFilters.defaults();
        assertFalse(defaultFilters.allowsMillis(899999));
        assertTrue(defaultFilters.allowsMillis(900000));
        VideoFilters f=new VideoFilters(2,20,"","",true,false,true,Collections.emptySet(),0,1);
        assertFalse(f.allowsMillis(119999));assertTrue(f.allowsMillis(120000));assertTrue(f.allowsMillis(1200000));assertFalse(f.allowsMillis(1200001));
        assertFalse(new VideoFilters(0,0,"","",true,false,true,Collections.emptySet(),0,1).allowsMillis(0));
    }
    @Test public void includeExcludeAndSourceAreCombined(){
        VideoFilters f=new VideoFilters(0,0,"salsa, lesson","advanced",true,false,false,Arrays.asList("a"),0,1);
        assertTrue(f.allows(clip("Beginner lesson",90,"a")));
        assertFalse(f.allows(clip("Advanced lesson",90,"a")));
        assertFalse(f.allows(clip("Beginner lesson",90,"b")));
        assertFalse(f.allows(clip("Lessoning",90,"a")));
    }
    @Test public void anyAllAndStableOrdering(){
        assertFalse(VideoFilters.matches(Arrays.asList("one","two"),true,s->s.equals("one")));
        assertTrue(VideoFilters.matches(Arrays.asList("one","two"),false,s->s.equals("one")));
        List<Catalog.Entry> items=new ArrayList<>(Arrays.asList(clip("Zebra",100,"a"),clip("Apple",10,"b")));
        new VideoFilters(0,0,"","",true,false,true,Collections.emptySet(),1,1).sort(items);
        assertEquals("Apple",items.get(0).title);
        VideoFilters.defaults().sort(items);assertEquals("Zebra",items.get(0).title);
    }
    @Test(expected=IllegalArgumentException.class) public void rejectsReversedRange(){
        new VideoFilters(20,10,"","",true,false,true,Collections.emptySet(),0,1);
    }
}
