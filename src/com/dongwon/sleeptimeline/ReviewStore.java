package com.dongwon.sleeptimeline;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.AtomicFile;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Daily device-only usage archive. User-entered activities and settings are stored separately. */
final class ReviewStore {
    private static final int DAYS=32;
    private static final String PREF="review-v1";
    // The 32-day limit applies only to the JS review window. Older files are still
    // available to the date picker. 3.11's files remain valid without conversion.
    private static File folder(Context ctx){
        return new File(ctx.getNoBackupFilesDir(),"review-usage");
    }
    private static long first(){
        Calendar c=Calendar.getInstance();
        c.add(Calendar.DATE,1-DAYS);
        return TaskStore.dayStart(c.getTimeInMillis());
    }

    private static byte[] readBytes(AtomicFile file)throws IOException{
        try{return file.readFully();}
        catch(FileNotFoundException missing){
            File f=file.getBaseFile();
            if(f.exists()||new File(f.getPath()+".bak").exists())throw missing;
            return null;
        }
    }

    // Foreground refresh and background captures may finish out of order. Read,
    // merge and replace a day under one lock so neither can drop the other's data.
    static synchronized Models.DayRecord withHistory(Context ctx,UsageRepository repo,
            long day,List<Models.Session> live,long until){
        File dir=folder(ctx);
        AtomicFile file=new AtomicFile(new File(dir,Long.toString(day)));
        List<Models.Session> combined=new ArrayList<>(live);
        byte[] prior;
        long covered=0;
        try{
            prior=readBytes(file);
            if(prior!=null){
                JSONObject row=new JSONObject(new String(prior,StandardCharsets.UTF_8));
                if(row.getLong("day")!=day)throw new IOException("Unexpected day");
                covered=row.optLong("until",0);
                JSONArray apps=row.getJSONArray("apps"),runs=row.getJSONArray("runs");
                Models.AppMeta[] meta=new Models.AppMeta[apps.length()];
                for(int i=0;i<meta.length;i++){
                    JSONArray app=apps.getJSONArray(i);
                    meta[i]=repo.archivedApp(app.getString(0),app.getString(1),app.optInt(2,-1));
                }
                for(int i=0;i<runs.length();i++){
                    JSONArray run=runs.getJSONArray(i);
                    long start=run.getLong(0),end=run.getLong(1);
                    if(start<day||end<=start)throw new IOException("Invalid interval");
                    combined.add(new Models.Session(meta[run.getInt(2)],start,end));
                }
            }
        }catch(Exception unreadable){
            // Never overwrite an unreadable day with an incomplete system response.
            android.util.Log.w("dayreport","사용 기록을 읽지 못해 기존 파일을 보존했어.",unreadable);
            return UsageRepository.summarize(day,live);
        }
        Models.DayRecord result=UsageRepository.summarize(day,combined);
        if(live.isEmpty())return result;
        FileOutputStream out=null;
        try{
            Map<String,Integer> ids=new HashMap<>();
            JSONArray apps=new JSONArray(),runs=new JSONArray();
            for(Models.Session s:result.sessions){
                String pkg=s.app.packageName;
                if(!ids.containsKey(pkg)){
                    ids.put(pkg,apps.length());
                    apps.put(new JSONArray().put(pkg).put(s.app.label).put(s.app.category));
                }
                runs.put(new JSONArray().put(s.start).put(s.end).put(ids.get(pkg)));
            }
            byte[] bytes=new JSONObject().put("day",day).put("apps",apps).put("runs",runs)
                .put("until",Math.max(covered,until)).toString().getBytes(StandardCharsets.UTF_8);
            if(Arrays.equals(prior,bytes))return result;
            if(!dir.exists()&&!dir.mkdirs())throw new IOException("Storage unavailable");
            out=file.startWrite();
            out.write(bytes);
            file.finishWrite(out);
        }catch(Exception e){
            if(out!=null)file.failWrite(out);
            android.util.Log.w("dayreport","앱 사용 기록을 저장하지 못했어.",e);
        }
        return result;
    }
    static synchronized JSONObject read(Context ctx)throws Exception{
        JSONArray usage=new JSONArray();
        long now=System.currentTimeMillis();
        boolean allowed=UsageReader.allowed(ctx);
        if(allowed)for(long day=first();day<=now;day=TaskStore.nextDay(day)){
            File f=new File(folder(ctx),Long.toString(day));
            try{
                byte[] bytes=readBytes(new AtomicFile(f));
                if(bytes!=null)usage.put(new JSONObject(new String(bytes,StandardCharsets.UTF_8)));
            }catch(Exception ignored){}
        }
        return new JSONObject().put("ok",true).put("usage",usage).put("permission",allowed)
            .put("state",state(ctx)).put("work",WorkHours.json(WorkHours.load(ctx)));
    }
    static synchronized JSONObject state(Context ctx)throws Exception{
        return new JSONObject(ctx.getSharedPreferences(PREF,0).getString("state","{}"));
    }
    static synchronized void save(Context ctx,String text)throws Exception{
        if(text.length()>1000000)throw new IOException("활동 기록 저장 용량을 초과했어.");
        JSONObject state=new JSONObject(text);
        if(state.optInt("version")!=1)throw new IOException("활동 기록 형식이 맞지 않아.");
        if(!ctx.getSharedPreferences(PREF,0).edit().putString("state",state.toString()).commit())
            throw new IOException("활동을 저장하지 못했어.");
    }
    static synchronized boolean restore(Context ctx,JSONObject data)throws Exception{
        SharedPreferences prefs=ctx.getSharedPreferences(PREF,0);
        if(data==null||data.optInt("version")!=1||prefs.contains("state"))return false;
        data.remove("running");
        save(ctx,data.toString());
        return true;
    }
}
