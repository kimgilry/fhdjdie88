package com.sol.coinflow;

import android.content.*;
import android.provider.MediaStore;
import java.io.*;
import java.text.*;
import java.util.*;

class Store {
    static final String PREF="coinflow";
    static File logFile(Context c){ return new File(c.getFilesDir(), "coinflow_history.csv"); }
    static synchronized void log(Context c, String event, Candidate x, EngineState s, String note){
        File f=logFile(c); boolean header=!f.exists();
        try(FileWriter w=new FileWriter(f,true)){
            if(header) w.write("timestamp,event,coin,price,amount_krw,equity,cash,realized,score,chart_score,news_score,target_low,target_high,ret5,ret15,vol_ratio,rsi,atr_pct,action,note\n");
            double px=x==null?0:x.price;
            double equity=s.cash + (s.pos.open()?s.pos.qty*px:0);
            String ts=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.KOREA).format(new Date());
            String coin=x==null?"":x.symbol;
            w.write(String.format(Locale.US,"%s,%s,%s,%.8f,%.1f,%.1f,%.1f,%.1f,%.2f,%.2f,%.2f,%.8f,%.8f,%.6f,%.6f,%.3f,%.2f,%.6f,%s,%s\n",
                    ts,event,coin,px,s.pos.invested,equity,s.cash,s.realized,
                    x==null?0:x.score,x==null?0:x.chartScore,x==null?0:x.newsScore,
                    x==null?0:x.low,x==null?0:x.high,x==null?0:x.ret5,x==null?0:x.ret15,x==null?0:x.volRatio,x==null?0:x.rsi,x==null?0:x.atrPct,
                    safe(s.action), safe(note)));
        }catch(Exception ignored){}
    }
    static String safe(String s){ return s==null?"":s.replace(","," ").replace("\n"," "); }
    static void reset(Context c){ logFile(c).delete(); c.getSharedPreferences(PREF,0).edit().clear().apply(); }
    static void save(Context c, EngineState s){
        SharedPreferences.Editor e=c.getSharedPreferences(PREF,0).edit();
        e.putFloat("initial",(float)s.initialCapital).putFloat("cash",(float)s.cash).putFloat("realized",(float)s.realized)
         .putString("market",s.pos.market).putString("symbol",s.pos.symbol).putFloat("qty",(float)s.pos.qty).putFloat("avg",(float)s.pos.avg)
         .putFloat("invested",(float)s.pos.invested).putFloat("low",(float)s.pos.targetLow).putFloat("high",(float)s.pos.targetHigh).putInt("adds",s.pos.addCount).apply();
    }
    static void load(Context c, EngineState s){
        SharedPreferences p=c.getSharedPreferences(PREF,0);
        s.initialCapital=p.getFloat("initial",50000); s.cash=p.getFloat("cash",(float)s.initialCapital); s.realized=p.getFloat("realized",0);
        s.pos.market=p.getString("market",""); s.pos.symbol=p.getString("symbol",""); s.pos.qty=p.getFloat("qty",0); s.pos.avg=p.getFloat("avg",0);
        s.pos.invested=p.getFloat("invested",0); s.pos.targetLow=p.getFloat("low",0); s.pos.targetHigh=p.getFloat("high",0); s.pos.addCount=p.getInt("adds",0);
    }
    static boolean export(Context c){
        File src=logFile(c); if(!src.exists()) return false;
        try{
            String name="CoinFlow_Record_"+new SimpleDateFormat("yyyyMMdd_HHmmss",Locale.KOREA).format(new Date())+".csv";
            ContentValues v=new ContentValues(); v.put(MediaStore.Downloads.DISPLAY_NAME,name); v.put(MediaStore.Downloads.MIME_TYPE,"text/csv");
            v.put(MediaStore.Downloads.RELATIVE_PATH,"Download/CoinFlow");
            android.net.Uri uri=c.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);
            try(InputStream in=new FileInputStream(src); OutputStream out=c.getContentResolver().openOutputStream(uri)){
                byte[] b=new byte[8192]; int n; while((n=in.read(b))>0) out.write(b,0,n);
            }
            return true;
        }catch(Exception e){ return false; }
    }
}
