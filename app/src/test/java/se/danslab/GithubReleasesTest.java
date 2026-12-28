package se.danslab;
import org.junit.Test;
import static org.junit.Assert.*;
public class GithubReleasesTest {
    @Test public void acceptsOnlyMatchingReleaseApk(){
        assertTrue(GithubReleases.validDownload("owner/repo","https://github.com/owner/repo/releases/download/v1/test.apk","test.apk"));
        for(String url:new String[]{
            "https://evil.example/owner/repo/releases/download/v1/test.apk",
            "https://github.com/other/repo/releases/download/v1/test.apk",
            "https://github.com/owner/repo/releases/download/v1/other.apk",
            "https://github.com/owner/repo/releases/download/v1/../test.apk",
            "https://github.com/owner/repo/releases/download/v1/test.apk?x=1",
            "http://github.com/owner/repo/releases/download/v1/test.apk"})
            assertFalse(url,GithubReleases.validDownload("owner/repo",url,"test.apk"));
    }
    @Test public void limitsRedirects(){
        assertTrue(GithubReleases.safeRedirect("https://release-assets.githubusercontent.com/assets/1?sig=x"));
        assertTrue(GithubReleases.safeRedirect("https://objects.githubusercontent.com/a"));
        assertFalse(GithubReleases.safeRedirect("https://release-assets.githubusercontent.com.evil.example/a"));
        assertFalse(GithubReleases.safeRedirect("https://evil@example.com/a"));
        assertFalse(GithubReleases.safeRedirect("http://github.com/a"));
    }
}
