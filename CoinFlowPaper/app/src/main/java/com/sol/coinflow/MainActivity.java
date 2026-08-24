package com.sol.coinflow;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.text.*;
import java.util.*;

public class MainActivity extends Activity {
    LinearLayout root, topList; TextView heroCoin,heroScore,action,position,pnl,targets,cash,last;
    BroadcastReceiver receiver=new BroadcastReceiver(){public void onReceive(Context c,Intent i){render();}};
    int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);} TextView tv(String s,int sp,boolean bold){TextView v=new TextView(this);v.setText(s);v.setTextSize(sp);v.setTextColor(Color.rgb(17,24,39));v.setTypeface(null,bold?Typeface.BOLD:Typeface.NORMAL);return v;}
    GradientDrawable bg(int color,int radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;}
    LinearLayout card(){LinearLayout x=new LinearLayout(this);x.setOrientation(LinearLayout.VERTICAL);x.setPadding(dp(16),dp(14),dp(16),dp(14));x.setBackground(bg(Color.WHITE,18));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,0,0,dp(10));x.setLayoutParams(p);return x;}
    @Override public void onCreate(Bundle b){super.onCreate(b);if(Build.VERSION.SDK_INT>=33)requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},22);build();render();}
    void build(){
        ScrollView sv=new ScrollView(this); root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(16),dp(14),dp(16),dp(24));root.setBackgroundColor(Color.rgb(247,248,250));sv.addView(root);setContentView(sv);
        TextView title=tv("CoinFlow",28,true);root.addView(title);TextView sub=tv("당일 흐름 최고 1픽 · 초단기 모의투자",13,false);sub.setTextColor(Color.DKGRAY);root.addView(sub,new LinearLayout.LayoutParams(-1,dp(42)));
        LinearLayout hero=card();heroCoin=tv("스캔 대기",30,true);heroScore=tv("점수 -",16,true);action=tv("대기",18,true);hero.addView(tv("오늘의 최고 1픽",12,true));hero.addView(heroCoin);hero.addView(heroScore);hero.addView(action);root.addView(hero);
        LinearLayout pos=card();position=tv("보유 없음",17,true);targets=tv("예상저점 - · 예상고점 -",14,false);pnl=tv("평가손익 0원",20,true);cash=tv("현금 50,000원",14,false);pos.addView(tv("모의 포지션",12,true));pos.addView(position);pos.addView(targets);pos.addView(pnl);pos.addView(cash);root.addView(pos);
        LinearLayout btns=new LinearLayout(this);btns.setOrientation(LinearLayout.HORIZONTAL);Button start=new Button(this);start.setText("▶ 시작");Button stop=new Button(this);stop.setText("■ 정지");Button exp=new Button(this);exp.setText("CSV 저장");Button reset=new Button(this);reset.setText("초기화");for(Button q:new Button[]{start,stop,exp,reset}){btns.addView(q,new LinearLayout.LayoutParams(0,dp(52),1));}root.addView(btns);
        start.setOnClickListener(v->{Intent i=new Intent(this,EngineService.class);startForegroundService(i);Toast.makeText(this,"전체 KRW 코인 스캔 시작",Toast.LENGTH_SHORT).show();});
        stop.setOnClickListener(v->{Intent i=new Intent(this,EngineService.class);i.setAction("STOP");startService(i);});
        exp.setOnClickListener(v->Toast.makeText(this,Store.export(this)?"다운로드/CoinFlow에 저장됨":"저장할 기록이 없습니다",Toast.LENGTH_LONG).show());
        reset.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("모의투자 초기화").setMessage("잔고와 기록을 50,000원으로 초기화할까요?").setNegativeButton("취소",null).setPositiveButton("초기화",(d,w)->{stopService(new Intent(this,EngineService.class));Store.reset(this);EngineService.STATE.cash=50000;EngineService.STATE.initialCapital=50000;EngineService.STATE.realized=0;EngineService.STATE.pos=new Position();EngineService.STATE.top.clear();EngineService.STATE.best=null;render();}).show());
        TextView h=tv("후보 TOP 10",20,true);h.setPadding(0,dp(22),0,dp(10));root.addView(h);topList=new LinearLayout(this);topList.setOrientation(LinearLayout.VERTICAL);root.addView(topList);
        LinearLayout info=card();info.addView(tv("매매 규칙",15,true));info.addView(tv("원금 20% 진입 → 하락 시 HOLD → 예상저점 근처에서만 20% 추가매수(최대 2회) → 예상고점 근처 전량 익절 → 다시 전체 코인 탐색\n\n점수 = 차트 흐름 + 거래량 + RSI/변동성 + 상위 후보 뉴스 헤드라인 보정. BTC/ETH 별도 가산점 없음. 실제 주문은 절대 실행하지 않습니다.",13,false));root.addView(info);
        last=tv("",11,false);last.setTextColor(Color.GRAY);root.addView(last);
    }
    String won(double x){return String.format(Locale.KOREA,"%,.0f원",x);} String price(double x){if(x>=1000)return String.format(Locale.KOREA,"%,.0f",x); if(x>=1)return String.format(Locale.KOREA,"%,.3f",x); return String.format(Locale.KOREA,"%.6f",x);}
    void render(){ runOnUiThread(()->{
        EngineState s=EngineService.STATE;Candidate b=s.best;
        heroCoin.setText(b==null?"스캔 대기":b.symbol+"  "+price(b.price)+"원");heroScore.setText(b==null?"점수 -":String.format(Locale.KOREA,"종합 %.0f · 차트 %.0f · 뉴스 %+.0f",b.score,b.chartScore,b.newsScore));action.setText(s.action);
        double mark=(s.pos.open()&&b!=null&&b.market.equals(s.pos.market))?b.price:s.pos.avg;double ev=s.pos.open()?s.pos.qty*mark-s.pos.invested:0;
        position.setText(s.pos.open()?s.pos.symbol+" · 평단 "+price(s.pos.avg)+"원 · 투입 "+won(s.pos.invested):"보유 없음");targets.setText(s.pos.open()?"예상저점 "+price(s.pos.targetLow)+" · 예상고점 "+price(s.pos.targetHigh)+" · 추가매수 "+s.pos.addCount+"회":"예상저점 - · 예상고점 -");
        pnl.setText("평가손익 "+won(ev)+" · 실현 "+won(s.realized));cash.setText("현금 "+won(s.cash)+" / 시작원금 "+won(s.initialCapital));
        topList.removeAllViews();int rank=1;for(Candidate c:s.top){LinearLayout row=card();TextView t=tv(rank+". "+c.symbol+"   "+String.format(Locale.KOREA,"%.0f점",c.score),17,true);row.addView(t);row.addView(tv(price(c.price)+"원  · 저점 "+price(c.low)+" · 고점 "+price(c.high),13,false));row.addView(tv(c.reason+" · 뉴스 "+String.format(Locale.KOREA,"%+.0f",c.newsScore),12,false));topList.addView(row);rank++;}
        last.setText(s.lastUpdate==0?"엔진을 시작하면 약 20초 간격으로 시장을 다시 평가합니다.":"마지막 분석: "+new SimpleDateFormat("HH:mm:ss",Locale.KOREA).format(new Date(s.lastUpdate)));
    });}
    @Override protected void onResume(){super.onResume(); if(Build.VERSION.SDK_INT>=33) registerReceiver(receiver,new IntentFilter(EngineService.ACTION_UPDATE),RECEIVER_NOT_EXPORTED); else registerReceiver(receiver,new IntentFilter(EngineService.ACTION_UPDATE)); render();}
    @Override protected void onPause(){try{unregisterReceiver(receiver);}catch(Exception ignored){}super.onPause();}
}
