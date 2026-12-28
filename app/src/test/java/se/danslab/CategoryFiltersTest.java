package se.danslab;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.Arrays;
public class CategoryFiltersTest {
    @Test public void savesMultipleUniqueNames(){
        assertEquals(Arrays.asList("Salsa","Hiphop","Jazz"),CategoryFilters.parse(" Salsa, hiphop; JAZZ, salsa".replace("hiphop","Hiphop").replace("JAZZ","Jazz")));
    }
    @Test public void togglesWithoutDroppingOtherFilters(){
        assertEquals("Salsa, Jazz",CategoryFilters.toggle("Salsa","Jazz"));
        assertEquals("Jazz",CategoryFilters.toggle("Salsa, Jazz","salsa"));
    }
}
