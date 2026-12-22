package com.altronics.browser;

import java.net.URI;
import java.net.URLEncoder;
import java.io.UnsupportedEncodingException;
import java.util.Locale;
import java.util.regex.Pattern;

/** Pure Java browser and companion policy, tested independently of Android. */
public final class BrowserCore {
    public static final String HOME = "altronics:home";
    public static final String GPT = "https://chatgpt.com/";
    public static final String GEMINI = "https://gemini.google.com/";
    public static final int MAX_TABS = 8;
    public static final int MAX_HISTORY = 200;
    public static final int MAX_BOOKMARKS = 200;
    private static final Pattern HOST = Pattern.compile("(?i)(?:[a-z0-9-]+\\.)+[a-z0-9-]+(?::[0-9]+)?(?:[/?#].*)?");
    private BrowserCore() {}

    public static boolean isSafeWebUrl(String raw) {
        try {
            URI u = URI.create(raw);
            return "https".equalsIgnoreCase(u.getScheme()) && u.getHost() != null
                && u.getUserInfo() == null && !u.getHost().isEmpty()
                && (u.getPort() == -1 || (u.getPort() > 0 && u.getPort() <= 65535));
        } catch (RuntimeException ex) { return false; }
    }
    public static String resolveAddress(String raw) {
        String q = raw == null ? "" : raw.trim();
        if (q.isEmpty()) return HOME;
        if (q.equals(HOME)) return HOME;
        if (q.regionMatches(true, 0, "http://", 0, 7)) {
            String upgraded = "https://" + q.substring(7);
            return isSafeWebUrl(upgraded) ? upgraded : null;
        }
        if (q.regionMatches(true, 0, "https://", 0, 8)) return isSafeWebUrl(q) ? q : null;
        if (q.matches("(?i)^[a-z][a-z0-9+.-]*:.*") && !HOST.matcher(q).matches()) return null;
        if (!q.contains(" ") && HOST.matcher(q).matches()) {
            String url = "https://" + q;
            return isSafeWebUrl(url) ? url : null;
        }
        try { return "https://www.google.com/search?q=" + URLEncoder.encode(q, "UTF-8"); }
        catch (UnsupportedEncodingException impossible) { throw new AssertionError(impossible); }
    }
    public static boolean isGoogleAuth(String url) {
        try { return isSafeWebUrl(url) && "accounts.google.com".equalsIgnoreCase(URI.create(url).getHost()); }
        catch (RuntimeException e) { return false; }
    }
    public static boolean sameOrigin(String a, String b) {
        try {
            if (!isSafeWebUrl(a) || !isSafeWebUrl(b)) return false;
            URI x=URI.create(a), y=URI.create(b);
            return x.getHost().equalsIgnoreCase(y.getHost()) && (x.getPort()==-1?443:x.getPort())==(y.getPort()==-1?443:y.getPort());
        } catch (RuntimeException e) { return false; }
    }
    public static final class Persona {
        public final String name, role, style, greeting, bangla, reply;
        public final int age, color;
        public final float pitch, speed;
        Persona(String n,int a,String r,float p,float v,int c,String s,String g,String b,String response) {
            name=n; age=a; role=r; pitch=p; speed=v; color=c; style=s; greeting=g; bangla=b; reply=response;
        }
    }
    public static final Persona[] PERSONAS = {
        new Persona("Pip",10,"Curious explorer",1.42f,1.10f,0xffffcc70,"Playful, curious, imaginative; use simple language. Never claim to be a real child.","Hi! What should we discover today?","হ্যালো! আজ আমরা কী আবিষ্কার করব?","That sounds interesting! What do you want to discover next?"),
        new Persona("Nova",17,"Energetic creator",1.20f,1.14f,0xffb9a2ff,"Upbeat and creative; encourage ideas. Never claim to be a real teenager.","Hey! Ready to create something awesome?","হেই! চলো নতুন কিছু তৈরি করি।","Nice! Let’s turn that idea into something creative."),
        new Persona("Kai",24,"Tech-savvy partner",1.00f,1.06f,0xff57e1c5,"Practical, friendly, technically curious; offer concise and actionable help.","Hey, I’m Kai. What are we working on?","হ্যালো, আমি কাই। চলো একসাথে সমাধান করি।","Got it. Let’s break that down into one practical next step."),
        new Persona("Maya",38,"Calm mentor",.96f,.91f,0xfff5b6a7,"Warm, patient and supportive; encourage independent thinking.","Hello! Take your time. I’m here to help.","হ্যালো। আমরা ধীরে ধীরে একসাথে এগিয়ে যাব।","I hear you. Let’s take a moment and work through it together."),
        new Persona("Rohan",55,"Thoughtful guide",.80f,.89f,0xff8eb8f5,"Measured, pragmatic, reflective; explain tradeoffs.","Welcome. What would you like to discuss?","স্বাগতম। চলো বিকল্পগুলো ভেবে দেখি।","That is worth considering. What outcome would be most useful to you?"),
        new Persona("Sage",72,"Gentle storyteller",.73f,.78f,0xffd3dfa1,"Gentle, patient, wise in tone; use short analogies without claiming lived experience.","Hello, friend. Tell me what’s on your mind.","হ্যালো বন্ধু। বলো, তোমার মনে কী আছে?","Thank you for sharing that. Sometimes the simplest next step is the best one.")
    };
    public static String personaPrompt(Persona p, boolean bangla) {
        return "You are "+p.name+", a fictional Altronics AI companion with an age style of "+p.age+". "
            +p.style+" Speak naturally in "+(bangla?"Bangla":"English")+". "
            +"You may suggest a safe gesture from wave, nod, tilt, happy, sad, think, idle or stop. "
            +"Never claim to have moved a robot without confirmation. Respect stop commands. "
            +"The Altronics browser does not automatically read this chat or control motors yet. Be your own fictional character, not a real person.";
    }
    public static String reaction(String input) {
        String t=input.toLowerCase(Locale.ROOT);
        if (t.matches("(?s).*\\bstop\\b.*")||t.contains("থামো")||t.contains("বন্ধ কর")) return "stop";
        if (t.matches("(?s).*\\b(hi|hello|hey|wave)\\b.*")||t.contains("হ্যালো")||t.contains("সালাম")) return "wave";
        if (t.contains("sad")||t.contains("upset")||t.contains("sorry")||t.contains("দুঃখ")||t.contains("মন খারাপ")) return "sad";
        if (t.contains("happy")||t.contains("excited")||t.contains("great")||t.contains("joke")||t.contains("খুশি")||t.contains("মজা")) return "happy";
        if (t.matches("(?s).*\\b(yes|agree|nod)\\b.*")||t.contains("হ্যাঁ")) return "nod";
        if (t.contains("confused")||t.contains("tilt")||t.contains("কীভাবে")) return "tilt";
        return "think";
    }
    public static String demoReply(Persona p,boolean bangla,String input){
        switch(reaction(input)){
            case "stop": return bangla?"ঠিক আছে, থামছি।":"Okay. I’m stopping.";
            case "wave": return bangla?p.bangla:p.greeting;
            case "sad": return bangla?"শুনে খারাপ লাগলো। তুমি চাইলে আরও বলতে পারো।":"I’m sorry to hear that. I’m here if you want to talk.";
            case "happy": return bangla?"দারুণ! চলো আনন্দ করি।":"That’s wonderful! Let’s celebrate.";
            case "nod": return bangla?"বুঝেছি।":"I hear you.";
            default: return bangla?"বুঝলাম। আমরা একসাথে ভাবতে পারি।":p.reply;
        }
    }
}
