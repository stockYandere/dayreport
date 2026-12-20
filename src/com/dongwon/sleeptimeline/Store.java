package com.dongwon.sleeptimeline;
import android.content.*;import android.database.*;import android.database.sqlite.*;import org.json.*;import java.util.*;
public class Store extends SQLiteOpenHelper {
 public Store(Context c){super(c,"sleep.db",null,2);}
 public void onCreate(SQLiteDatabase d){d.execSQL("CREATE TABLE records(id INTEGER PRIMARY KEY,start INTEGER NOT NULL,end INTEGER NOT NULL,state TEXT NOT NULL,kind TEXT NOT NULL,zone TEXT NOT NULL,note TEXT NOT NULL DEFAULT '',checks TEXT NOT NULL DEFAULT '[]',UNIQUE(start,end))");}
 public void onUpgrade(SQLiteDatabase d,int a,int b){
  if(a<2)d.execSQL("ALTER TABLE records ADD COLUMN checks TEXT NOT NULL DEFAULT '[]'");
 }
 // 앱 이름과 시각은 메모와 분리한다. 수정할 때 수면 밖의 사용 내역은 잘라낸다.
 static JSONArray checks(SleepLogic.Gap gap){
  JSONArray rows=new JSONArray();
  try{
   for(SleepLogic.Session u:gap.checks)
    rows.put(new JSONObject().put("start",u.start).put("end",u.end).put("app",u.pkg));
  }catch(JSONException impossible){throw new IllegalArgumentException(impossible);}
  return rows;
 }
 static JSONArray clipped(JSONArray input,long start,long end) throws JSONException{
  JSONArray out=new JSONArray();
  if(input==null)return out;
  long last=start;
  for(int i=0;i<input.length();i++){
   JSONObject item=input.getJSONObject(i);
   long s=Math.max(start,item.getLong("start")),e=Math.min(end,item.getLong("end"));
   if(e<=s)continue;
   String name=item.getString("app");
   if(s<last||name.length()>512)throw new JSONException("수면 중 앱 사용 내역을 확인해 줘.");
   out.put(new JSONObject().put("start",s).put("end",e).put("app",name));
   last=e;
  }
  return out;
 }
 public synchronized JSONArray all() throws Exception {JSONArray a=new JSONArray();Cursor c=getReadableDatabase().rawQuery("SELECT * FROM records WHERE (state='confirmed' OR state='candidate' AND end-start>="+SleepLogic.MIN_CANDIDATE+") ORDER BY end DESC",null);try{while(c.moveToNext())a.put(new JSONObject().put("id",c.getLong(0)).put("start",c.getLong(1)).put("end",c.getLong(2)).put("state",c.getString(3)).put("kind",c.getString(4)).put("zone",c.getString(5)).put("note",c.getString(6)).put("checks",new JSONArray(c.getString(7))));}finally{c.close();}return a;}
 private boolean conflict(SQLiteDatabase d,long s,long e,long id){Cursor c=d.rawQuery("SELECT id FROM records WHERE state='confirmed' AND id!=? AND start<? AND end>?",new String[]{""+id,""+e,""+s});try{return c.moveToFirst();}finally{c.close();}}
 // 앱과 백그라운드가 동시에 수집해도 선택과 교체는 한 트랜잭션에서 처리한다.
 public synchronized void collect(List<SleepLogic.Gap> gaps,long now,boolean allowAuto){
  SQLiteDatabase d=getWritableDatabase();
  d.beginTransaction();
  try{
   List<SleepLogic.Gap> eligible=new ArrayList<>();
   for(SleepLogic.Gap g:gaps)if(!erased(d,g.start,g.end))eligible.add(g);
   // 예전 근무 설정으로 만들어진 후보를 그대로 확정하지 않는다.
   if(allowAuto){
    for(Map.Entry<Long,SleepLogic.Gap> item:SleepLogic.longestPerDay(eligible,now).entrySet()){
     confirmLongest(d,item.getKey(),item.getValue());
    }
   }
   for(SleepLogic.Gap g:eligible){
    if(conflict(d,g.start,g.end,-1))continue;
    if(similar(d,g.start,g.end)){
     if(!g.checks.isEmpty()){
      try(Cursor c=d.rawQuery("SELECT id FROM records WHERE state='candidate' AND start=? AND end=?",new String[]{""+g.start,""+g.end})){
       if(c.moveToFirst())updateChecks(d,c.getLong(0),g);
      }
     }
     continue;
    }
    d.delete("records","state='candidate' AND start>=? AND end<=?",new String[]{""+g.start,""+g.end});
    ContentValues v=new ContentValues();
    v.put("checks",checks(g).toString());
    v.put("start",g.start);
    v.put("end",g.end);
    v.put("state","candidate");
    v.put("kind","sleep");
    v.put("zone",TimeZone.getDefault().getID());
    d.insertWithOnConflict("records",null,v,SQLiteDatabase.CONFLICT_IGNORE);
   }
   d.delete("records","state!='confirmed' AND end<?",new String[]{""+(now-30L*86400000)});
   d.setTransactionSuccessful();
  }finally{d.endTransaction();}
 }
 // 이미 있는 후보·삭제한 후보와 양방향 80% 이상 겹치면 같은 구간으로 보고 다시 만들지 않는다.
 private boolean similar(SQLiteDatabase d,long start,long end){Cursor c=d.rawQuery("SELECT start,end FROM records WHERE state!='confirmed' AND start<? AND end>?",new String[]{""+end,""+start});try{while(c.moveToNext()){long s=c.getLong(0),e=c.getLong(1),overlap=Math.min(end,e)-Math.max(start,s);if(overlap>0&&overlap>=.8*(end-start)&&overlap>=.8*(e-s))return true;}return false;}finally{c.close();}}
 public synchronized void save(JSONObject r) throws Exception {SQLiteDatabase d=getWritableDatabase();long s=r.getLong("start"),e=r.getLong("end"),id=r.optLong("id",-1);String kind=r.optString("kind","sleep"),note=r.optString("note","");if(!SleepLogic.valid(s,e,System.currentTimeMillis()))throw new Exception("시작·종료 시간을 확인해 줘. 미래 시간과 24시간 넘는 기록은 저장할 수 없어.");if(!kind.equals("sleep")&&!kind.equals("nap"))throw new Exception("기록 종류가 올바르지 않아.");if(note.length()>160)throw new Exception("메모는 160자까지 입력할 수 있어.");d.beginTransaction();try{if(id<=0){Cursor existing=d.rawQuery("SELECT id FROM records WHERE start=? AND end=? AND state!='confirmed'",new String[]{""+s,""+e});try{if(existing.moveToFirst())id=existing.getLong(0);}finally{existing.close();}}if(conflict(d,s,e,id))throw new Exception("이미 저장한 수면 시간과 겹쳐. 기존 기록을 수정해 줘.");ContentValues v=new ContentValues();v.put("start",s);v.put("end",e);v.put("state","confirmed");v.put("kind",kind);v.put("zone",r.optString("zone",TimeZone.getDefault().getID()));v.put("note",AUTO_NOTE.equals(note)?"":note);
  JSONArray detail=r.optJSONArray("checks");
  if(detail==null&&id>0){
   try(Cursor c=d.rawQuery("SELECT checks FROM records WHERE id=?",new String[]{""+id})){
    if(c.moveToFirst())detail=new JSONArray(c.getString(0));
   }
  }
  v.put("checks",clipped(detail,s,e).toString());
  if(id>0){if(d.update("records",v,"id=?",new String[]{""+id})!=1)throw new Exception("이 기록을 찾을 수 없어.");}else{if(d.insert("records",null,v)==-1)throw new Exception("동일한 기록이 있어.");}ContentValues dismissed=new ContentValues();dismissed.put("state","dismissed");d.update("records",dismissed,"state='candidate' AND start<? AND end>?",new String[]{""+e,""+s});d.setTransactionSuccessful();}finally{d.endTransaction();}}
 private void updateChecks(SQLiteDatabase d,long id,SleepLogic.Gap gap){
  if(gap.checks.isEmpty())return;
  String json=checks(gap).toString();
  ContentValues v=new ContentValues();
  v.put("checks",json);
  d.update("records",v,"id=? AND checks!=?",new String[]{""+id,json});
 }
 static final String AUTO_NOTE="자동 확정 · 하루 최장 미사용";
 private void confirmLongest(SQLiteDatabase d,long day,SleepLogic.Gap gap){
  long s=gap.start,e=gap.end;
  long previous=-1;
  // 이전 버전 확정 기록과 사용자가 저장한 수면은 유지한다.
  try(Cursor c=d.rawQuery("SELECT id,start,end,note,checks FROM records WHERE state='confirmed' AND kind='sleep' AND end>=? AND end<?",
      new String[]{""+day,""+SleepLogic.nextDay(day)})){
   while(c.moveToNext()){
    if(previous!=-1||!AUTO_NOTE.equals(c.getString(3)))return;
    if(c.getLong(1)==s&&c.getLong(2)==e){
     updateChecks(d,c.getLong(0),gap);
     return;
    }
    long recorded=c.getLong(2)-c.getLong(1);
    try{
     JSONArray old=new JSONArray(c.getString(4));
     for(int i=0;i<old.length();i++){
      JSONObject u=old.getJSONObject(i);
      recorded-=u.getLong("end")-u.getLong("start");
     }
    }catch(JSONException malformed){return;}
    if(recorded>=gap.sleepMs())return;
    previous=c.getLong(0);
   }
  }
  if(isDismissed(s,e)||conflict(d,s,e,previous))return;
  if(previous!=-1){
   ContentValues old=new ContentValues();
   old.put("state","candidate");
   old.put("note","");
   d.update("records",old,"id=?",new String[]{""+previous});
  }
  d.delete("records","state='candidate' AND start<? AND end>?",new String[]{""+e,""+s});
  ContentValues v=new ContentValues();
  v.put("start",s);
  v.put("end",e);
  v.put("state","confirmed");
  v.put("kind","sleep");
  v.put("zone",TimeZone.getDefault().getID());
  v.put("note",AUTO_NOTE);
  v.put("checks",checks(gap).toString());
  d.insertOrThrow("records",null,v);
 }
 // 지웠던 시각을 포함하는 미사용 구간은 길이가 바뀌어도 다시 수면으로 만들지 않는다.
 private boolean erased(SQLiteDatabase d,long start,long end){
  try(Cursor c=d.rawQuery("SELECT 1 FROM records WHERE state='erased' AND start<? AND end>? LIMIT 1",
      new String[]{""+end,""+start})){
   return c.moveToFirst();
  }
 }

 // 확인창에 표시했던 ID와 양 끝 시각이 모두 일치할 때만 일괄 처리한다.
 public synchronized void eraseSleeps(List<long[]> selected){
  SQLiteDatabase d=getWritableDatabase();
  d.beginTransaction();
  try{
   ContentValues v=new ContentValues();
   v.put("state","erased");
   for(long[] span:selected){
    String[] args={""+span[3],""+span[0],""+span[1]};
    if(span[2]!=0 || d.update("records",v,
        "id=? AND start=? AND end=? AND state='confirmed' AND kind='sleep'",args)!=1)
     throw new IllegalStateException("수면 기록이 변경됐어.");
   }
   d.setTransactionSuccessful();
  }finally{d.endTransaction();}
 }
 public synchronized void remove(long id){ContentValues v=new ContentValues();v.put("state","dismissed");getWritableDatabase().update("records",v,"id=?",new String[]{""+id});}
 public synchronized boolean isDismissed(long start,long end){
  if(erased(getReadableDatabase(),start,end))return true;
  Cursor c=getReadableDatabase().rawQuery("SELECT start,end FROM records WHERE state='dismissed' AND start<? AND end>?",new String[]{""+end,""+start});
  try{while(c.moveToNext()){long s=c.getLong(0),e=c.getLong(1),overlap=Math.min(end,e)-Math.max(start,s);if(overlap>0&&overlap>=.8*(end-start)&&overlap>=.8*(e-s))return true;}return false;}finally{c.close();}
 }
 public synchronized JSONObject backup()throws Exception{JSONArray out=new JSONArray(),rows=all();for(int i=0;i<rows.length();i++){JSONObject r=rows.getJSONObject(i);if(r.getString("state").equals("confirmed"))out.put(r);}return new JSONObject().put("schema",1).put("app","SleepTimeline").put("exportedAt",System.currentTimeMillis()).put("records",out);}
 public synchronized int restore(String input)throws Exception{JSONObject obj=new JSONObject(input);if(obj.optInt("schema")!=1||!obj.optString("app").equals("SleepTimeline"))throw new Exception("수면 타임라인 백업 파일이 아니야.");JSONArray rows=obj.getJSONArray("records");if(rows.length()>10000)throw new Exception("백업 기록이 너무 많아.");List<JSONObject> clean=new ArrayList<JSONObject>();for(int i=0;i<rows.length();i++){JSONObject r=rows.getJSONObject(i);if(!SleepLogic.valid(r.getLong("start"),r.getLong("end"),System.currentTimeMillis())||!r.optString("state").equals("confirmed")||(!r.optString("kind").equals("sleep")&&!r.optString("kind").equals("nap"))||r.optString("note").length()>160)throw new Exception("백업 안에 올바르지 않은 기록이 있어.");clean.add(r);}Collections.sort(clean,new Comparator<JSONObject>(){public int compare(JSONObject a,JSONObject b){return Long.compare(a.optLong("start"),b.optLong("start"));}});for(int i=1;i<clean.size();i++)if(clean.get(i).optLong("start")<clean.get(i-1).optLong("end"))throw new Exception("백업 안에 겹치는 기록이 있어.");SQLiteDatabase d=getWritableDatabase();int count=0;d.beginTransaction();try{for(JSONObject r:clean){long s=r.getLong("start"),e=r.getLong("end");Cursor c=d.rawQuery("SELECT id,state FROM records WHERE start=? AND end=?",new String[]{""+s,""+e});long id=-1;boolean done=false;try{if(c.moveToFirst()){id=c.getLong(0);done=c.getString(1).equals("confirmed");}}finally{c.close();}if(done)continue;JSONObject v=new JSONObject(r.toString());v.put("id",id);save(v);count++;}d.setTransactionSuccessful();}finally{d.endTransaction();}return count;}
}
