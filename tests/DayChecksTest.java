package com.dongwon.sleeptimeline;
import java.util.*;
public class DayChecksTest {
 static long day;
 static final long H=3600000L,M=60000L;
 static void ok(boolean b,String msg){if(!b)throw new AssertionError(msg);}
 static void app(List<SleepLogic.Event> ev,long a,long b,String pkg){
  ev.add(new SleepLogic.Event(day+a,1,pkg));
  ev.add(new SleepLogic.Event(day+b,2,pkg));
 }
 static List<SleepLogic.Gap> sleep(long from,long to,long... intervals){
  List<SleepLogic.Event> ev=new ArrayList<>();
  app(ev,from-30*M,from,"before");
  for(int i=0;i<intervals.length;i+=2)app(ev,intervals[i],intervals[i+1],"app"+i);
  app(ev,to,to+20*M,"after");
  return SleepLogic.awakeGaps(ev,day-H,day+to+20*M,false,Collections.<String>emptySet());
 }
 public static void main(String[] args){
  TimeZone.setDefault(TimeZone.getTimeZone("Asia/Seoul"));
  Calendar c=Calendar.getInstance();c.clear();c.set(2026,11,18);day=c.getTimeInMillis();
  List<SleepLogic.Gap> all=sleep(10*H,18*H,13*H,13*H+3*M,13*H+3*M,13*H+8*M);
  ok(all.size()==1,"Join two short pieces into one record");
  SleepLogic.Gap g=all.get(0);
  ok(g.start==day+10*H&&g.end==day+18*H&&g.sleepMs()==8*H-8*M,"7h52");
  ok(g.checks.size()==2&&g.checks.get(0).pkg.equals("app0")&&g.checks.get(1).pkg.equals("app2"),"App history retained");
  ok(sleep(10*H,17*H,13*H,13*H+15*M).get(0).sleepMs()==7*H-15*M,"Exactly 15m");
  ok(sleep(10*H,17*H,13*H,13*H+16*M).isEmpty(),"16m splits into two short pieces");
  ok(sleep(10*H,17*H,13*H,13*H+8*M,13*H+10*M,13*H+18*M).isEmpty(),"Multiple apps sum over 15m");
  ok(sleep(10*H,17*H,13*H,13*H+7*M,13*H+12*M,13*H+20*M).get(0).sleepMs()==7*H-15*M,"Exclude idle time from use");
  ok(sleep(10*H,17*H,15*H+45*M,16*H).get(0).end==day+17*H,"1h after");
  ok(sleep(10*H,17*H-M,15*H+45*M,16*H).get(0).end==day+15*H+45*M,"59m after");
  ok(sleep(7*H,14*H,10*H,10*H+13*M).get(0).checks.size()==1,"Start at 10");
  ok(sleep(7*H,14*H,10*H-M,10*H+11*M).isEmpty(),"Starts before 10");
  ok(sleep(16*H,23*H,20*H-10*M,20*H).get(0).checks.size()==1,"End at 20");
  ok(sleep(16*H,23*H,20*H,20*H+10*M).get(0).end==day+20*H,"Starts at 20");
  ok(sleep(10*H,14*H,12*H,12*H+3*M).isEmpty(),"Net below minimum");
  ok(sleep(10*H,18*H,12*H,12*H+5*M,15*H,15*H+8*M).get(0).checks.size()==2,"Two interruptions");
  SleepLogic.Gap other=new SleepLogic.Gap(day,day+8*H-5*M);
  ok(SleepLogic.longestPerDay(Arrays.asList(g,other),day+24*H).get(day)==other,"Longest net");
  System.out.println("PASS: 16 daytime checks, net sleep, multiple apps, 10:00/20:00, 15m and 1h limits");
 }
}
