package com.sol.coinflow;

import android.app.*;
import android.content.*;
import android.os.*;
import java.util.*;
import java.util.concurrent.*;

public class EngineService extends Service {
    static final String ACTION_UPDATE="com.sol.coinflow.UPDATE";
    static final EngineState STATE=new EngineState();
    final ExecutorService exec=Executors.newSingleThreadExecutor();
    Handler h;
    Runnable tick;

    @Override public void onCreate(){ super.onCreate(); Store.load(this,STATE); h=new Handler(Looper.getMainLooper()); createChannel(); }
    @Override public int onStartCommand(Intent intent,int flags,int id){
        if(intent!=null && "STOP".equals(intent.getAction())){ STATE.running=false; stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); broadcast(); return START_NOT_STICKY; }
        STATE.running=true; startForeground(7,notification("시장 스캔 시작"));
        tick=new Runnable(){ public void run(){ if(!STATE.running)return; exec.submit(()->cycle()); h.postDelayed(this,20000); }}; h.post(tick);
        return START_STICKY;
    }
    void cycle(){
        try{
            List<Candidate> list=MarketScanner.scan(); if(list.isEmpty())return;
            for(int i=0;i<Math.min(3,list.size());i++){
                Candidate c=list.get(i); c.newsScore=MarketScanner.newsScore(c.symbol); c.score=MarketScanner.clamp(c.chartScore + c.newsScore*2.0,0,100);
            }
            list.sort((a,b)->Double.compare(b.score,a.score)); STATE.top=list.subList(0,Math.min(10,list.size())); STATE.best=STATE.top.get(0); STATE.lastUpdate=System.currentTimeMillis();
            trade(STATE.best);
            Store.log(this,"STATE",STATE.best,STATE,STATE.best.reason); Store.save(this,STATE);
            updateNotification(); broadcast();
        }catch(Exception e){ STATE.action="네트워크 재시도"; broadcast(); }
    }
    void trade(Candidate best){
        final double fee=0.0007; final double stake=STATE.initialCapital*0.20;
        if(!STATE.pos.open()){
            if(best.score>=64 && STATE.cash>=stake){
                double net=stake*(1-fee); STATE.pos.market=best.market; STATE.pos.symbol=best.symbol; STATE.pos.qty=net/best.price; STATE.pos.avg=best.price; STATE.pos.invested=stake;
                STATE.pos.targetLow=best.low; STATE.pos.targetHigh=best.high; STATE.pos.addCount=0; STATE.cash-=stake; STATE.action="진입 20%";
                Store.log(this,"BUY",best,STATE,"최고 1픽 진입");
            } else STATE.action="현금 대기";
            return;
        }
        Candidate held=null; for(Candidate c:STATE.top) if(c.market.equals(STATE.pos.market)){held=c;break;}
        if(held==null){ try{ held=MarketScanner.analyzeMarket(STATE.pos.market); }catch(Exception ignored){} }
        if(held==null){STATE.action="HOLD";return;}
        STATE.pos.targetLow=0.7*STATE.pos.targetLow+0.3*held.low; STATE.pos.targetHigh=Math.max(STATE.pos.avg*1.001,0.7*STATE.pos.targetHigh+0.3*held.high);
        if(held.price>=STATE.pos.targetHigh*0.997){
            double gross=STATE.pos.qty*held.price, net=gross*(1-fee), pnl=net-STATE.pos.invested; STATE.cash+=net; STATE.realized+=pnl; STATE.action="익절 완료";
            Store.log(this,"TAKE_PROFIT",held,STATE,String.format(Locale.KOREA,"실현손익 %.1f원",pnl)); STATE.pos=new Position();
        } else if(held.price<=STATE.pos.targetLow*1.003 && STATE.pos.addCount<2 && STATE.cash>=stake && held.score>=55){
            double net=stake*(1-fee), q=net/held.price; double oldCost=STATE.pos.avg*STATE.pos.qty; STATE.pos.qty+=q; STATE.pos.avg=(oldCost+held.price*q)/STATE.pos.qty;
            STATE.pos.invested+=stake; STATE.pos.addCount++; STATE.cash-=stake; STATE.action="예상저점 추가매수 20%"; Store.log(this,"ADD_BUY",held,STATE,"예상저점 근처");
        } else STATE.action="HOLD";
    }
    void broadcast(){ sendBroadcast(new Intent(ACTION_UPDATE).setPackage(getPackageName())); }
    void createChannel(){ NotificationManager n=getSystemService(NotificationManager.class); n.createNotificationChannel(new NotificationChannel("engine","모의투자 엔진",NotificationManager.IMPORTANCE_LOW)); }
    Notification notification(String text){ return new Notification.Builder(this,"engine").setContentTitle("CoinFlow 모의투자").setContentText(text).setSmallIcon(android.R.drawable.ic_popup_sync).build(); }
    void updateNotification(){ String s=STATE.pos.open()?STATE.pos.symbol+" · "+STATE.action:"1픽 "+(STATE.best==null?"-":STATE.best.symbol)+" · "+STATE.action; getSystemService(NotificationManager.class).notify(7,notification(s)); }
    @Override public android.os.IBinder onBind(Intent i){return null;}
    @Override public void onDestroy(){STATE.running=false;if(h!=null&&tick!=null)h.removeCallbacks(tick);exec.shutdownNow();super.onDestroy();}
}
