package cn.wxllq.tv;

import org.junit.Test;
import static org.junit.Assert.*;

public class AddressTest {
    @Test public void addresses() {
        assertEquals("https://example.com",Address.resolve(" example.com ",0));
        assertEquals("https://example.com/a%20b",Address.resolve("HTTPS://example.com/a b",0));
        assertEquals("http://192.168.0.4:8080/home",Address.resolve("http://192.168.0.4:8080/home",0));
        assertEquals("https://example.org:444/path?q=2",Address.resolve("example.org:444/path?q=2",0));
        assertEquals("https://[::1]:443",Address.resolve("[::1]:443",0));
        assertEquals("https://例子.中国",Address.resolve("例子.中国",0));
    }
    @Test public void searches() {
        assertEquals("https://www.baidu.com/s?wd=%E7%94%B5%E8%A7%86+4K",Address.resolve("电视 4K",0));
        assertEquals("https://cn.bing.com/search?q=x%2By",Address.resolve("x+y",1));
        assertTrue(Address.resolve("Android 4.0",2).contains("sogou.com"));
        assertTrue(Address.resolve("weather",3).contains("google.com"));
    }
    @Test public void invalidInput() {
        assertNull(Address.resolve(" ",0));
        for(String s : new String[]{"data:text/html,unwanted","javascript:void(0)","file:///tmp/example","http://","https://a@b.test", "https://example.com:99999","content://example"}) {
            assertFalse(s,Address.web(s));assertNull(s,Address.resolve(s,0));
        }
    }
}
