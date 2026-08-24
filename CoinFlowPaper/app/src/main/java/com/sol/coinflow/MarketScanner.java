package com.sol.coinflow;

import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

class MarketScanner {
    private static final String UA="CoinFlowPaper/1.0";

    static List<Candidate> scan() throws Exception {
        JSONArray markets=new JSONArray(get("https://api.upbit.com/v1/market/all?is_details=false"));
        List<String> krw=new ArrayList<>();
        for(int i=0;i<markets.length();i++){
            String m=markets.getJSONObject(i).getString("market");
            if(m.startsWith("KRW-")) krw.add(m);
        }
        List<JSONObject> tickers=new ArrayList<>();
        for(int start=0;start<krw.size();start+=80){
            List<String> sub=krw.subList(start,Math.min(start+80,krw.size()));
            JSONArray arr=new JSONArray(get("https://api.upbit.com/v1/ticker?markets="+URLEncoder.encode(String.join(",",sub),"UTF-8")));
            for(int i=0;i<arr.length();i++) tickers.add(arr.getJSONObject(i));
            Thread.sleep(120);
        }
        tickers.sort((a,b)->Double.compare(b.optDouble("acc_trade_price_24h"),a.optDouble("acc_trade_price_24h")));
        List<Candidate> out=new ArrayList<>();
        int n=Math.min(20,tickers.size());
        for(int i=0;i<n;i++){
            JSONObject t=tickers.get(i);
            Candidate c=analyze(t);
            if(c!=null) out.add(c);
            Thread.sleep(130);
        }
        out.sort((a,b)->Double.compare(b.score,a.score));
        return out;
    }

    static Candidate analyzeMarket(String market) throws Exception {
        JSONArray arr=new JSONArray(get("https://api.upbit.com/v1/ticker?markets="+URLEncoder.encode(market,"UTF-8")));
        if(arr.length()==0) return null;
        return analyze(arr.getJSONObject(0));
    }

    static Candidate analyze(JSONObject t) throws Exception {
        String market=t.getString("market");
        JSONArray a=new JSONArray(get("https://api.upbit.com/v1/candles/minutes/1?market="+market+"&count=30"));
        if(a.length()<20) return null;
        Candidate c=new Candidate(); c.market=market; c.symbol=market.substring(4); c.price=t.getDouble("trade_price"); c.turnover=t.optDouble("acc_trade_price_24h");
        double p5=a.getJSONObject(Math.min(5,a.length()-1)).getDouble("trade_price");
        double p15=a.getJSONObject(Math.min(15,a.length()-1)).getDouble("trade_price");
        c.ret5=c.price/p5-1; c.ret15=c.price/p15-1;
        double v0=0,v1=0; for(int i=0;i<5;i++)v0+=a.getJSONObject(i).optDouble("candle_acc_trade_volume");
        for(int i=5;i<20;i++)v1+=a.getJSONObject(i).optDouble("candle_acc_trade_volume");
        c.volRatio=(v0/5.0)/Math.max(1e-12,v1/15.0);
        double high=-1e99,low=1e99,tr=0, gains=0, losses=0;
        for(int i=0;i<15;i++){
            JSONObject o=a.getJSONObject(i); high=Math.max(high,o.getDouble("high_price")); low=Math.min(low,o.getDouble("low_price"));
            tr += o.getDouble("high_price")-o.getDouble("low_price");
            if(i<14){ double p=o.getDouble("trade_price"), q=a.getJSONObject(i+1).getDouble("trade_price"); double d=p-q; if(d>0)gains+=d; else losses-=d; }
        }
        c.atrPct=(tr/15.0)/Math.max(c.price,1e-12);
        c.rsi=losses==0?100:100-(100/(1+(gains/14.0)/(losses/14.0)));
        double pos=(c.price-low)/Math.max(high-low,1e-12);
        double momentum=clamp(c.ret5*1200 + c.ret15*650,-28,32);
        double volume=clamp(Math.log(Math.max(c.volRatio,0.15))*8,-12,14);
        double structure=clamp((pos-.48)*20,-10,10);
        double rsiAdj=(c.rsi>78)?-(c.rsi-78)*0.7:(c.rsi<35)?-4:clamp((c.rsi-50)*0.15,-3,3);
        double overheat=Math.max(0,c.ret5-0.025)*900 + Math.max(0,c.ret15-0.06)*400;
        double volPenalty=Math.max(0,c.atrPct-0.018)*500;
        c.chartScore=clamp(50+momentum+volume+structure+rsiAdj-overheat-volPenalty,0,100);
        c.newsScore=0; // 빠른 스캔 단계에서는 0. EngineService가 상위 후보에 뉴스점수를 보강.
        c.score=c.chartScore;
        double support=Math.min(low,c.price*(1-Math.max(0.0025,c.atrPct*0.8)));
        double upside=Math.max(0.004,c.atrPct*1.5 + Math.max(c.ret5,0)*0.35);
        c.low=support; c.high=Math.max(high,c.price*(1+upside));
        c.reason=String.format(Locale.KOREA,"5분 %+.2f%% · 15분 %+.2f%% · 거래량 x%.1f · RSI %.0f",c.ret5*100,c.ret15*100,c.volRatio,c.rsi);
        return c;
    }

    static double newsScore(String symbol){
        try{
            String q=URLEncoder.encode(symbol+" 코인 암호화폐","UTF-8");
            String xml=get("https://news.google.com/rss/search?q="+q+"&hl=ko&gl=KR&ceid=KR:ko").toLowerCase(Locale.ROOT);
            String[] pos={"승인","상승","급등","호재","파트너십","채택","출시","돌파","유입","매수"};
            String[] neg={"해킹","소송","하락","급락","악재","상장폐지","유출","매도","규제","경고"};
            int s=0; for(String w:pos) s+=count(xml,w); for(String w:neg) s-=count(xml,w);
            return clamp(s/3.0,-5,5);
        }catch(Exception e){ return 0; }
    }
    static int count(String s,String q){ int n=0,p=0; while((p=s.indexOf(q,p))>=0){n++;p+=q.length();} return n; }
    static double clamp(double x,double a,double b){return Math.max(a,Math.min(b,x));}
    static String get(String url) throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection(); c.setConnectTimeout(7000); c.setReadTimeout(7000); c.setRequestProperty("User-Agent",UA);
        try(InputStream in=c.getInputStream(); ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[8192]; int n; while((n=in.read(b))>0) out.write(b,0,n); return out.toString(StandardCharsets.UTF_8.name());
        }finally{c.disconnect();}
    }
}
