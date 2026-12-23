package com.altronics.browser;
import org.json.*;
import java.io.*;
import java.util.*;
final class FreeChatClientTest {
    static void check(boolean b){if(!b)throw new AssertionError();}
    static JSONObject key(boolean free,int remaining)throws Exception{return new JSONObject().put("data",new JSONObject().put("is_free_tier",free).put("free_model_daily_requests",new JSONObject().put("remaining",remaining)));}
    static JSONObject reply(Object cost,String text)throws Exception{
        return new JSONObject().put("usage",new JSONObject().put("cost",cost)).put("choices",new JSONArray().put(new JSONObject().put("finish_reason","stop").put("message",new JSONObject().put("content",text))));
    }
    static class Fixture implements FreeChatClient.Transport {
        JSONObject metadata,answer,last;int chats=0,checks=0;boolean closed=false;
        Fixture(JSONObject m,JSONObject a){metadata=m;answer=a;}
        public JSONObject request(String path,JSONObject body)throws Exception{
            if(path.equals("/key")){checks++;check(body==null);return metadata;}
            check(path.equals("/chat/completions"));chats++;last=body;return answer;
        }
        public void close(){closed=true;}
    }
    public static void main(String[] args)throws Exception{
        Fixture f=new Fixture(key(true,49),reply(0,"Hello"));
        try(FreeChatClient c=new FreeChatClient(f)){
            check(c.chat("first").equals("Hello"));
            check(f.last.getString("model").equals("openrouter/free")&&!f.last.has("models")&&!f.last.has("tools"));
            JSONObject price=f.last.getJSONObject("provider").getJSONObject("max_price");
            check(price.getInt("prompt")==0&&price.getInt("completion")==0&&price.getInt("request")==0);
            for(int i=0;i<6;i++)c.chat("next");
            check(f.last.getJSONArray("messages").length()==10&&f.checks==7&&f.chats==7);
            f.metadata=key(true,0);
            try{c.chat("blocked");throw new AssertionError();}catch(FreeChatClient.Failure e){check(e.code==429&&f.chats==7);}
        }
        check(f.closed);
        Fixture paid=new Fixture(key(false,40),reply(0,"bad"));
        try(FreeChatClient c=new FreeChatClient(paid)){try{c.chat("secret");throw new AssertionError();}catch(FreeChatClient.Failure e){check(paid.chats==0);}}
        Fixture cost=new Fixture(key(true,2),reply(0.001,"bad"));
        try(FreeChatClient c=new FreeChatClient(cost)){try{c.chat("x");throw new AssertionError();}catch(FreeChatClient.Failure e){check(e.code==402);}try{c.chat("again");throw new AssertionError();}catch(FreeChatClient.Failure e){check(cost.chats==1);}}
        Fixture missing=new Fixture(new JSONObject(),reply(0,"bad"));
        try(FreeChatClient c=new FreeChatClient(missing)){try{c.chat("x");throw new AssertionError();}catch(Exception e){check(missing.chats==0);}}
        System.out.println("PASS: free-tier preflight, zero-price-only payload, capped history, quota stop, paid account/refund-metadata fail closed, no retries");
    }
}
