package se.danslab;
import org.junit.Test;
import static org.junit.Assert.*;

public class GithubRepoLinkTest {
    @Test public void acceptsCommonRepoLinks() throws Exception {
        assertEquals("spicylivecontent/Danzlab", GithubRepoLink.parse("https://github.com/spicylivecontent/Danzlab.git").slug());
        assertEquals("owner/repo", GithubRepoLink.parse("owner/repo").slug());
        assertEquals("owner/repo", GithubRepoLink.parse("github.com/owner/repo/").slug());
    }
    @Test public void rejectsWrongHostAndFilePaths() {
        for(String x : new String[]{"https://example.com/o/r","http://github.com/o/r","https://github.com/o/r/blob/main/catalog.json","https://github.com/o/r?ref=main","https://github.com/o/%2e%2e","https://github.com:443/o/r"}){
            try{GithubRepoLink.parse(x);fail("Accepted "+x);}catch(Exception expected){}
        }
    }
    @Test public void acceptsOnlyRelativeJsonFiles() {
        assertTrue(GithubRepoLink.safeJsonPath("api/catalog.json"));
        assertTrue(GithubRepoLink.safeJsonPath("danzlab.json"));
        assertFalse(GithubRepoLink.safeJsonPath("../catalog.json"));
        assertFalse(GithubRepoLink.safeJsonPath("/catalog.json"));
        assertFalse(GithubRepoLink.safeJsonPath("api/catalog.json?x=1"));
        assertFalse(GithubRepoLink.safeJsonPath("file.sh"));
    }
}
