package com.dongwon.sleeptimeline;

import java.util.*;

public class UsageArchiveTest {
    static final long D=1700000000000L,M=60000;
    static Models.AppMeta game=new Models.AppMeta("kr.game","게임",0,null);
    static Models.AppMeta mail=new Models.AppMeta("kr.mail","메일",0,null);
    static Models.Session use(Models.AppMeta app,int start,int end){
        return new Models.Session(app,D+start*M,D+end*M);
    }
    static Models.DayRecord refresh(Models.DayRecord previous,Models.Session... fresh){
        List<Models.Session> input=new ArrayList<>(Arrays.asList(fresh));
        if(previous!=null)input.addAll(previous.sessions);
        return UsageRepository.summarize(D,input);
    }
    static void check(boolean condition,String message){
        if(!condition)throw new AssertionError(message);
    }
    public static void main(String[] args){
        Models.DayRecord first=refresh(null,use(game,5,65),use(mail,70,75));
        Models.DayRecord deleted=refresh(first,use(mail,70,80));
        check(deleted.totals.size()==2&&deleted.totals.get(0).duration==60*M,"Game missing in later query");
        check(deleted.totals.get(0).app.label.equals("게임"),"Archived name");
        check(deleted.firstUse==D+5*M&&deleted.lastUse==D+80*M,"First and last use");
        check(refresh(deleted).uniqueDuration==70*M,"No events available");
        Models.AppMeta reinstall=new Models.AppMeta("kr.game","게임",1,null);
        Models.DayRecord after=refresh(deleted,use(reinstall,100,110),use(reinstall,15,65),use(mail,70,73));
        for(int i=0;i<10;i++)after=refresh(after,use(mail,70,80),use(reinstall,100,110));
        check(after.totals.size()==2&&after.sessions.size()==3,"Repeated refresh / reinstall");
        check(after.totals.get(0).duration==70*M&&after.uniqueDuration==80*M,"No double counting");
        Models.DayRecord overlap=refresh(after,use(reinstall,60,75));
        check(overlap.totals.get(0).duration==80*M&&overlap.uniqueDuration==85*M,"Split screen counted once");
        check(refresh(null).sessions.isEmpty(),"No invented history");
        Random rng=new Random(3120);
        boolean[][] seen=new boolean[2][1440];
        Models.DayRecord running=null;
        for(int n=0;n<200;n++){
            int k=rng.nextInt(2),s=rng.nextInt(1439),e=Math.min(1440,s+1+rng.nextInt(30));
            Arrays.fill(seen[k],s,e,true);
            running=refresh(running,use(k==0?game:mail,s,e));
            int distinct=0,total=0;
            for(int m=0;m<1440;m++){
                if(seen[0][m]||seen[1][m])distinct++;
                if(seen[0][m])total++;
                if(seen[1][m])total++;
            }
            long appMs=0;
            for(Models.AppTotal a:running.totals)appMs+=a.duration;
            check(running.uniqueDuration==distinct*M&&appMs==total*M,"Random overlap at "+n);
        }
        System.out.println("PASS: usage archive, missing package, empty query, reinstall and 200 incremental unions");
    }
}
