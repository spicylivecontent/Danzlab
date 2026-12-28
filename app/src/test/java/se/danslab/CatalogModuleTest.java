package se.danslab;
import org.junit.Test;
import static org.junit.Assert.*;
public class CatalogModuleTest {
    @Test public void mixedRatingMustBeExplicit(){
        assertTrue(CatalogModule.isSafeRating("general"));
        assertTrue(CatalogModule.isSafeRating("all_ages"));
        assertFalse(CatalogModule.isSafeRating("adult"));
        assertFalse(CatalogModule.isSafeRating(null));
        assertTrue(CatalogModule.isDanceCategory("music, salsa"));
        assertFalse(CatalogModule.isDanceCategory("sports, music"));
    }
    @Test public void restrictsMappingsToJsonPaths(){
        assertTrue(CatalogModule.validPath("$",true));
        assertTrue(CatalogModule.validPath("data.results",true));
        assertTrue(CatalogModule.validPath("media.url",false));
        assertFalse(CatalogModule.validPath("$",false));
        assertFalse(CatalogModule.validPath("name()",false));
        assertFalse(CatalogModule.validPath("https://example.com",false));
        assertFalse(CatalogModule.validPath("data..results",true));
    }
}
