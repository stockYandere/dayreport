package com.dongwon.sleeptimeline;
import java.util.*;
public class AutoConfirmTest {
 static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
 public static void main(String[]args){
  TimeZone.setDefault(TimeZone.getTimeZone("Asia/Seoul"));
  long h=3600000L,m=60000L;Calendar c=Calendar.getInstance();c.set(2026,Calendar.NOVEMBER,4,0,0,0);c.set(Calendar.MILLISECOND,0);long day=c.getTimeInMillis(),D=86400000L;
  SleepLogic.Gap night=new SleepLogic.Gap(day-2*h,day+6*h);
  SleepLogic.Gap later=new SleepLogic.Gap(day+10*h,day+19*h);
  SleepLogic.Gap equal=new SleepLogic.Gap(day+11*h,day+19*h);
  SleepLogic.Gap next=new SleepLogic.Gap(day+20*h,day+D);
  long now=day+D;
  Map<Long,SleepLogic.Gap> winners=SleepLogic.longestPerDay(Arrays.asList(later,night,next),now);
  check(winners.size()==2,"One result per wake day");
  check(winners.get(day)==later,"Later, longer daytime sleep replaces morning gap");
  check(winners.get(day+D)==next,"Midnight belongs to next date, 4h qualifies");
  check(SleepLogic.longestPerDay(Arrays.asList(equal,night),now).get(day)==night,"Earlier wake wins a tie");
  check(SleepLogic.longestPerDay(Arrays.asList(night),now).get(day)==night,"No training history required");
  check(SleepLogic.longestPerDay(Arrays.asList(new SleepLogic.Gap(day,day+4*h-1),new SleepLogic.Gap(day,day+D+1),new SleepLogic.Gap(day+17*h,now+1)),now).isEmpty(),"Reject short, overlong and future");
  check(SleepLogic.longestPerDay(Collections.<SleepLogic.Gap>emptyList(),now).isEmpty(),"No data");
  check(SleepLogic.nextDay(day)==day+D,"Next local day");
  List<SleepLogic.Gap> shifts=Arrays.asList(new SleepLogic.Gap(day,day+8*h),new SleepLogic.Gap(day+20*h,now));
  check(SleepLogic.awakeGaps(Collections.<SleepLogic.Event>emptyList(),day,now,true,Collections.<String>emptySet(),shifts).isEmpty(),"A schedule alone is not a sleep observation");
  List<SleepLogic.Event> shutdown=Arrays.asList(new SleepLogic.Event(day,1,"a"),new SleepLogic.Event(day+h,26,""));
  check(SleepLogic.awakeGaps(shutdown,day,now,true,Collections.<String>emptySet()).isEmpty(),"Ignore shutdown");
  for(int cols:new int[]{1,2,24}){
   DashboardView.HourGrid grid=new DashboardView.HourGrid(cols==24,336,cols==2?260:480,1);
   check(grid.columns==cols,"orientation");
   for(int i=0;i<24;i++){
    check(grid.hourAt((i/grid.rows+.5f)*grid.width,(i%grid.rows+.5f)*grid.height)==i,"Tap hour "+i+" columns "+cols);
   }
   check(grid.hourAt(-1,5)==-1&&grid.hourAt(20,-1)==-1,"Ignore scale");
  }
  // 막대에 칠할 수면 구간(시간 안으로 자름)
  List<long[]> spans=Arrays.asList(new long[]{day+10*h+30*m,day+17*h+30*m,0},new long[]{day+19*h,day+19*h+40*m,1});
  List<long[]> in=DashboardView.sleepIn(spans,day+10*h,day+11*h);check(in.size()==1&&in.get(0)[0]==day+10*h+30*m&&in.get(0)[1]==day+11*h,"10시 막대: 10:30–11:00 sleep");
  in=DashboardView.sleepIn(spans,day+12*h,day+13*h);check(in.size()==1&&in.get(0)[1]-in.get(0)[0]==h,"Full hour asleep fills the bar");
  in=DashboardView.sleepIn(spans,day+19*h,day+20*h);check(in.size()==1&&in.get(0)[2]==1,"Nap keeps its kind");
  check(DashboardView.sleepIn(spans,day+18*h,day+19*h).isEmpty(),"No sleep, nothing drawn");
  System.out.println("PASS: auto-confirm, sleep bars and 72 hour targets");
 }
}
