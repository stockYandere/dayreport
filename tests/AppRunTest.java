package com.dongwon.sleeptimeline;

import java.util.*;

public class AppRunTest {
    static final long M=60000L;
    static final Models.AppMeta a=new Models.AppMeta("a","YouTube",0xffff5252,null);
    static final Models.AppMeta b=new Models.AppMeta("b","YouTube",0xffff5252,null);
    static Models.Session use(Models.AppMeta app,int start,int end){
        return new Models.Session(app,start*M,end*M);
    }
    static List<DashboardView.AppRun> runs(Models.Session... input){
        Models.DayRecord day=new Models.DayRecord(0,Arrays.asList(input),new ArrayList<>(),0,0,0);
        return DashboardView.appRuns(DashboardView.tenMinuteSlots(day,0),0);
    }
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        List<DashboardView.AppRun> full=runs(use(a,-5,65));
        check(full.size()==1 && Arrays.equals(full.get(0).span,new long[]{0,60*M}));
        List<DashboardView.AppRun> half=runs(use(a,30,60));
        check(half.size()==1 && half.get(0).span[0]==30*M);
        check(runs(use(a,2,10),use(b,10,19)).size()==2);
        check(runs(use(a,1,9),use(a,10,25)).size()==2);
        check(runs(use(a,2,10),use(a,10,25)).size()==1);
        check(runs(use(a,1,5),use(a,20,25)).size()==2);
        check(runs().isEmpty());
        check(DashboardView.shortAppName("YouTube",2).equals("YT"));
        check(DashboardView.shortAppName("아카라이브",2).equals("아카"));
        check(DashboardView.shortAppName("Brave",1).equals("B"));
        check(DashboardView.shortAppName("🎵뮤직",1).equals("🎵"));
        check(DashboardView.labelColor(a.color)==0xff000000);
        check(DashboardView.labelColor(0xff5c6bc0)==0xffffffff);
        System.out.println("PASS: app names, compact labels, contrast, continuous and separate usage");
    }
}
