package com.dongwon.sleeptimeline;

import java.util.*;

public class SleepEraseTest {
    private static final long H = 3600000L;

    private static void check(boolean value,String message){
        if(!value)throw new AssertionError(message);
    }

    public static void main(String[] args){
        long[] morning = {8*H,15*H,0,91};
        long[] nap = {16*H,17*H,1,92};
        long[] overnight = {23*H,30*H,0,93};
        List<long[]> spans = Arrays.asList(overnight,nap,morning);
        check(DashboardView.selectedSleeps(spans,10*H,11*H).equals(Collections.singletonList(morning)),
                "Selecting an hour must retain the complete 08–15 record");
        check(DashboardView.selectedSleeps(spans,11*H,10*H).get(0)==morning,"Reverse drag");
        check(DashboardView.selectedSleeps(spans,11*H,11*H).get(0)==morning,"Initial preview");
        check(DashboardView.selectedSleeps(spans,16*H,17*H).isEmpty(),"Nap");
        check(DashboardView.selectedSleeps(spans,15*H,23*H).isEmpty(),"Touching edges");
        check(DashboardView.selectedSleeps(spans,11*H,24*H).equals(Arrays.asList(overnight,morning)),
                "Two whole records, without nap");
        check(DashboardView.selectedSleeps(spans,25*H,26*H).get(0)==overnight,"Previous day's start");
        check(DashboardView.selectedSleeps(spans,8*H,7*H).get(0)==morning,"Reverse from start");
        for(int columns:new int[]{1,2,24}){
            for(float density:new float[]{1,2.75f}){
                boolean across=columns==24;
                DashboardView.HourGrid g=new DashboardView.HourGrid(across,360*density,
                        (columns==2?310:500)*density,density);
                check(g.columns==columns,"Expected layout");
                for(int hour=0;hour<24;hour++){
                    float x=hour/g.rows*g.width,y=hour%g.rows*g.height;
                    for(int minute:new int[]{0,15,30,45,59}){
                        float dx=across?g.width/2:25*density+(g.width-33*density)*minute/60;
                        float dy=across?5*density+(g.height-28*density)*minute/60:g.height/2;
                        check(Math.abs(g.offsetAt(x+dx,y+dy,false)-(hour*H+minute*60000L))<=2,
                                "Wrong time at "+hour+":"+minute+" in "+columns+" columns");
                    }
                    check(g.offsetAt(x+density,y+density,false)==-1,"Ignore hour label or top padding");
                }
                check(g.offsetAt(-50,-50,false)==-1,"Start outside");
                check(g.offsetAt(-50,-50,true)==0,"Drag before first hour");
                check(g.offsetAt(5000,5000,true)==24*H,"Drag past last hour");
            }
        }
        System.out.println("PASS: whole sleep selection, reverse drag, nap exclusion, midnight and 720 chart positions");
    }
}
