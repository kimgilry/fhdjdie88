package com.sol.coinflow;

import java.util.*;

class Candidate {
    String market, symbol;
    double price, score, chartScore, newsScore, low, high, turnover, ret5, ret15, volRatio, rsi, atrPct;
    String reason = "";
}

class Position {
    String market="";
    String symbol="";
    double qty=0, avg=0, invested=0, targetLow=0, targetHigh=0;
    int addCount=0;
    boolean open(){ return qty>0; }
}

class EngineState {
    double initialCapital=50000, cash=50000, realized=0;
    boolean running=false;
    String action="대기";
    long lastUpdate=0;
    Candidate best;
    Position pos=new Position();
    List<Candidate> top=new ArrayList<>();
}
