package com.dongwon.sleeptimeline;
import java.util.*;
public final class SleepLogic {
 // 수면 후보 최소 길이: 휴대폰을 4시간 이상 쓰지 않은 구간. 낮·밤 구분 없음.
 public static final long MIN_CANDIDATE=4L*3600000;
 public static class Event { public long time; public int type; public String pkg; public Event(long t,int e,String p){time=t;type=e;pkg=p==null?"":p;} }
 public static class Gap {
  public long start,end;
  final List<Session> checks=new ArrayList<>();
  public Gap(long s,long e){start=s;end=e;}
  long sleepMs(){
   long ms=end-start;
   for(Session check:checks)ms-=check.end-check.start;
   return ms;
  }
 }
 // Both ends must be observed. An empty history never becomes a sleep record.
 public static List<Gap> candidates(List<Event> events,long min,long now){
  List<Gap> out=new ArrayList<Gap>(); long off=-1;
  for(Event e:events){
   if(e.type==16 && off<0) off=e.time;
   else if((e.type==18||e.type==1) && off>=0){long span=e.time-off;
    if(span>=min && span<=18L*3600000 && e.time<=now)out.add(new Gap(off,e.time)); off=-1;
   }else if(e.type==26){off=-1;} // Shutdown is not evidence of sleeping.
  } return out;
 }
 public static boolean overlaps(long a,long b,long c,long d){return a<d&&c<b;}
 // Only gaps between observed use sessions. No inferred gap before/after the history.
 public static List<Gap> unusedGaps(List<Gap> use,long dayStart,long dayEnd,long minimum){
  List<Gap> sorted=new ArrayList<Gap>();for(Gap p:use)if(p.end>p.start)sorted.add(new Gap(p.start,p.end));
  Collections.sort(sorted,new Comparator<Gap>(){public int compare(Gap a,Gap b){return Long.compare(a.start,b.start);}});
  List<Gap> out=new ArrayList<Gap>();long last=-1;
  for(Gap p:sorted){if(last<0){last=p.end;continue;}if(p.start>last){long span=p.start-last;if(span>=minimum&&span<=24L*3600000&&p.start>dayStart&&last<dayEnd)out.add(new Gap(last,p.start));}last=Math.max(last,p.end);}
  Collections.sort(out,new Comparator<Gap>(){public int compare(Gap a,Gap b){return Long.compare(b.end,a.end);}});return out;
 }
 static final long WAKE_JOIN=10L*60000,SHORT_WAKE=5L*60000;
 static final long DAY_CHECK=15L*60000,RETURN_TO_SLEEP=60L*60000;
 static boolean daytime(long start,long end){
  Calendar t=Calendar.getInstance();
  t.setTimeInMillis(start);
  if(t.get(Calendar.HOUR_OF_DAY)<10||t.get(Calendar.HOUR_OF_DAY)>=20)return false;
  t.set(Calendar.HOUR_OF_DAY,20);
  t.set(Calendar.MINUTE,0);
  t.set(Calendar.SECOND,0);
  t.set(Calendar.MILLISECOND,0);
  return end<=t.getTimeInMillis();
 }
 // 앱을 오간 경우 실제 사용한 구간의 합만 센다. 대기 시간은 포함하지 않는다.
 private static List<long[]> clusters(List<Gap> spans){
  List<Gap> sorted=new ArrayList<Gap>(spans);Collections.sort(sorted,new Comparator<Gap>(){public int compare(Gap a,Gap b){return Long.compare(a.start,b.start);}});
  List<long[]> clusters=new ArrayList<long[]>();// start, end, active
  long s=-1,e=-1,active=0,runS=-1,runE=-1;
  for(Gap g:sorted){
   if(s>=0&&g.start-e>WAKE_JOIN){active+=runE-runS;clusters.add(new long[]{s,e,active});s=-1;}
   if(s<0){s=g.start;e=g.end;active=0;runS=g.start;runE=g.end;continue;}
   if(g.start>runE){active+=runE-runS;runS=g.start;runE=g.end;}else runE=Math.max(runE,g.end);
   e=Math.max(e,g.end);
  }
  if(s>=0){active+=runE-runS;clusters.add(new long[]{s,e,active});}
  return clusters;
 }
 private static List<Gap> awakePeriods(List<Session> usage,long now,
                                      boolean awakeNow,List<Gap> work,List<Gap> interruptions){
  List<Gap> spans=new ArrayList<>();
  for(Session u:usage)if(u.start<u.end)spans.add(new Gap(u.start,u.end));
  List<long[]> blocks=clusters(spans);
  List<Gap> awake=new ArrayList<>();
  for(int i=0;i<blocks.size();i++){
   long[] b=blocks.get(i);
   long start=b[0],end=b[1],active=b[2];
   if(!daytime(start,end)){
    if(active>SHORT_WAKE)awake.add(new Gap(start,end));
    continue;
   }
   long next=i+1<blocks.size()?blocks.get(i+1)[0]:now;
   boolean duringWork=false;
   for(Gap w:work){
    if(overlaps(start,end,w.start,w.end))duringWork=true;
    if(w.start>=end)next=Math.min(next,w.start);
   }
   // 당일 첫 관측을 건너뛰어 수면 시작점이 사라지지 않게 한다.
   if(!duringWork && active<=DAY_CHECK && next-end>=RETURN_TO_SLEEP &&
      (!awake.isEmpty()||hasEarlierShift(work,start))){
    interruptions.add(new Gap(start,end));
   }else{
    awake.add(new Gap(start,end));
   }
  }
  if(awakeNow)awake.add(new Gap(now,now+1));
  return awake;
 }
 private static boolean hasEarlierShift(List<Gap> shifts,long t){
  for(Gap w:shifts)if(w.end<=t)return true;
  return false;
 }
 // 4시간 이상 휴대폰을 쓰지 않은 구간. 낮·밤, 날짜 경계와 상관없이 양쪽 끝이 관측된 것만.
 // awakeNow: 지금 이 앱을 보고 있으면 지금 이 순간은 짧아도 깨어 있는 시점(기상)으로 넣어 진행 중인 미사용 구간을 닫는다.
 // work: 근무 시간. 근무 중은 깨어 있는 것으로 보고 후보를 근무 경계에서 끊는다(남은 부분이 4시간 이상일 때만 후보).
 public static List<Gap> awakeGaps(List<Event> events,long from,long now,boolean awakeNow,Set<String> ignore){return awakeGaps(events,from,now,awakeNow,ignore,Collections.<Gap>emptyList());}
 public static List<Gap> awakeGaps(List<Event> events,long from,long now,boolean awakeNow,Set<String> ignore,List<Gap> work){
  List<Event> filtered=new ArrayList<>();
  for(Event e:events){
   if((e.type==1||e.type==2)&&ignore.contains(e.pkg)){
    if(e.type==1)filtered.add(new Event(e.time,16,""));
   }else filtered.add(e);
  }
  List<Session> usage=sessions(filtered,from,now);
  List<Gap> interruptions=new ArrayList<>();
  List<Gap> awake=awakePeriods(usage,now,awakeNow,work,interruptions);
  // 근무표만으로 관측 기간 앞뒤에 가짜 수면이 생기지 않게 한다.
  long first=now,last=from;
  for(Gap g:awake){first=Math.min(first,g.start);last=Math.max(last,g.end);}
  for(Gap w:work)if(w.start<last&&w.end>first)awake.add(w);
  List<Gap> out=new ArrayList<>();
  for(Gap g:unusedGaps(awake,0,Long.MAX_VALUE,MIN_CANDIDATE)){
   if(g.end>now||g.start<first||g.end>last)continue;
   boolean shutdown=false;
   for(Event e:events)if(e.type==26&&e.time>=g.start&&e.time<g.end){shutdown=true;break;}
   if(shutdown)continue;
   for(Gap block:interruptions){
    if(block.start<g.start||block.end>g.end)continue;
    for(Session u:usage){
     if(u.start>=block.end)break;
     if(u.start>=block.start&&u.end<=block.end&&u.end>u.start)
      g.checks.add(new Session(u.start,u.end,u.pkg));
    }
   }
   if(g.sleepMs()>=MIN_CANDIDATE)out.add(g);
  }
  return out;
 }
 // 근무 시간: 요일별(월=0 … 일=6) {켜짐 1/0, 시작 분, 끝 분}. 끝이 시작보다 이르면 다음 날 그 시각까지.
 // from–to와 겹치는 근무 구간을 현지 시각(서머타임 포함)으로 만든다.
 public static List<Gap> workSpans(int[][] week,long from,long to){
  List<Gap> out=new ArrayList<Gap>();Calendar day=Calendar.getInstance();day.setTimeInMillis(from);day.set(Calendar.HOUR_OF_DAY,0);day.set(Calendar.MINUTE,0);day.set(Calendar.SECOND,0);day.set(Calendar.MILLISECOND,0);day.add(Calendar.DATE,-1);// 전날 밤에서 이어지는 근무
  while(day.getTimeInMillis()<to){int[] w=week[(day.get(Calendar.DAY_OF_WEEK)+5)%7];
   if(w[0]==1&&w[1]!=w[2]){Calendar s=(Calendar)day.clone(),e=(Calendar)day.clone();s.set(Calendar.HOUR_OF_DAY,w[1]/60);s.set(Calendar.MINUTE,w[1]%60);if(w[2]<w[1])e.add(Calendar.DATE,1);e.set(Calendar.HOUR_OF_DAY,w[2]/60);e.set(Calendar.MINUTE,w[2]%60);
    long a=Math.max(from,s.getTimeInMillis()),b=Math.min(to,e.getTimeInMillis());if(b>a)out.add(new Gap(a,b));}
   day.add(Calendar.DATE,1);}
  return out;
 }
 // 자정을 넘는 수면도 기상한 날에 한 번만 집계한다.
 static long wakeDay(long end){
  Calendar c=Calendar.getInstance();
  c.setTimeInMillis(end);
  c.set(Calendar.HOUR_OF_DAY,0);
  c.set(Calendar.MINUTE,0);
  c.set(Calendar.SECOND,0);
  c.set(Calendar.MILLISECOND,0);
  return c.getTimeInMillis();
 }
 static long nextDay(long day){
  Calendar c=Calendar.getInstance();
  c.setTimeInMillis(day);
  c.add(Calendar.DATE,1);
  return c.getTimeInMillis();
 }
 static Map<Long,Gap> longestPerDay(List<Gap> gaps,long now){
  Map<Long,Gap> best=new TreeMap<>();
  for(Gap g:gaps){
   if(!valid(g.start,g.end,now)||g.end>now||g.sleepMs()<MIN_CANDIDATE)continue;
   long day=wakeDay(g.end);
   Gap prev=best.get(day);
   if(prev==null||g.sleepMs()>prev.sleepMs()||
      (g.sleepMs()==prev.sleepMs()&&g.end<prev.end))best.put(day,g);
  }
  return best;
 }
 public static boolean valid(long start,long end,long now){return start>0&&end>start&&end-start<=24L*3600000&&end<=now+60000;}
 public static class Session {public long start,end; public String pkg;public Session(long s,long e,String p){start=s;end=e;pkg=p;} }
 public static List<Session> sessions(List<Event> events,long start,long end){
  List<Session> out=new ArrayList<Session>();String active="";long since=0;
  for(Event e:events){if(e.time>end)break;
   if(e.type==1){if(active.equals(e.pkg))continue;if(!active.isEmpty()&&e.time>start)out.add(new Session(Math.max(start,since),Math.min(end,e.time),active));active=e.pkg;since=e.time;}
   else if(e.type==16||e.type==26||(e.type==2&&active.equals(e.pkg))){if(!active.isEmpty()&&e.time>start)out.add(new Session(Math.max(start,since),Math.min(end,e.time),active));active="";}
  }
  if(!active.isEmpty()&&since<end)out.add(new Session(Math.max(start,since),end,active));return out;
 }
}
