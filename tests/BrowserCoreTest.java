package com.altronics.browser;
import java.util.*;
public final class BrowserCoreTest {
    private static int count;
    private static void check(boolean result,String name){if(!result)throw new AssertionError(name);count++;}
    public static void main(String[] args){
        check(BrowserCore.resolveAddress(" ").equals(BrowserCore.HOME),"home");
        check(BrowserCore.resolveAddress("google.com").equals("https://google.com"),"domain");
        check(BrowserCore.resolveAddress("http://example.com").equals("https://example.com"),"upgrade cleartext");
        check(BrowserCore.resolveAddress("find electronics").equals("https://www.google.com/search?q=find+electronics"),"search query");
        check(BrowserCore.resolveAddress("javascript:alert(1)")==null,"block javascript");
        check(BrowserCore.resolveAddress("file:///sdcard/test")==null,"block file");
        check(BrowserCore.resolveAddress("content://settings")==null,"block content");
        check(BrowserCore.resolveAddress("https://user:secret@example.com")==null,"block credentials in URL");
        check(!BrowserCore.isSafeWebUrl("https://example.com:99999"),"block invalid port");
        check(!BrowserCore.isSafeWebUrl("https://example.com:0"),"block port zero");
        check(BrowserCore.sameOrigin("https://example.com","https://example.com:443/path"),"default port");
        check(!BrowserCore.sameOrigin("https://example.com","https://example.com.evil.com"),"origin spoof");
        check(!BrowserCore.sameOrigin("https://example.com:445","https://example.com"),"different port");
        check(BrowserCore.isGoogleAuth("https://accounts.google.com/o/oauth2/auth"),"google auth");
        check(!BrowserCore.isGoogleAuth("https://accounts.google.com.example.com"),"no spoof auth");
        check(BrowserCore.PERSONAS.length==6,"six profiles");
        Set<Float> pitches=new HashSet<>();Set<Float> rates=new HashSet<>();Set<String> prompts=new HashSet<>();
        for(BrowserCore.Persona p:BrowserCore.PERSONAS){
            pitches.add(p.pitch);rates.add(p.speed);prompts.add(BrowserCore.personaPrompt(p,false));
            check(BrowserCore.personaPrompt(p,true).contains("Bangla"),"Bangla prompt "+p.name);
            check(BrowserCore.demoReply(p,false,"hi").equals(p.greeting),"greeting "+p.name);
            check(BrowserCore.demoReply(p,true,"হ্যালো").equals(p.bangla),"Bangla greeting "+p.name);
        }
        check(pitches.size()==6&&rates.size()==6&&prompts.size()==6,"distinct voices and prompts");
        check(BrowserCore.reaction("Please stop now").equals("stop"),"stop reaction");
        check(BrowserCore.reaction("খুশি").equals("happy"),"Bangla positive reaction");
        check(BrowserCore.reaction("thinking").equals("think"),"word boundary");
        System.out.println("Passed "+count+" BrowserCore checks");
    }
}
