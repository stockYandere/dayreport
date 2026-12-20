package com.dongwon.sleeptimeline;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.util.AtomicFile;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Daily device-only usage cache. User-entered activities and settings are stored separately. */
final class ReviewStore {
    private static final int DAYS=32;
    private static final String PREF="review-v1";
    private static final Map<String,Integer> categories=new HashMap<>();

    private static int category(Context ctx,String pkg){
        Integer known=categories.get(pkg);
        if(known!=null)return known;
        int result=-1;
        try{
            ApplicationInfo info=ctx.getPackageManager().getApplicationInfo(pkg,0);
            result=(info.flags & ApplicationInfo.FLAG_IS_GAME)!=0 ? ApplicationInfo.CATEGORY_GAME : info.category;
        }catch(Exception ignored){}
        categories.put(pkg,result);
        return result;
    }
    private static File folder(Context ctx){
        return new File(ctx.getNoBackupFilesDir(),"review-usage");
    }
    private static long first(){
        Calendar c=Calendar.getInstance();
        c.add(Calendar.DATE,1-DAYS);
        return TaskStore.dayStart(c.getTimeInMillis());
    }
    static synchronized void prune(Context ctx){
        File[] files=folder(ctx).listFiles();
        if(files==null)return;
        long cutoff=first();
        for(File f:files){
            try{
                if(Long.parseLong(f.getName().split("[.]")[0])<cutoff)f.delete();
            }catch(NumberFormatException ignored){}
        }
    }
    static synchronized void capture(Context ctx,List<Models.DayRecord> days){
        prune(ctx);
        if(!UsageReader.allowed(ctx))return;
        File dir=folder(ctx);
        if(!dir.exists()&&!dir.mkdirs())return;
        for(Models.DayRecord day:days){
            // Missing system events cannot establish that there was no usage.
            if(day.sessions.isEmpty())continue;
            AtomicFile file=new AtomicFile(new File(dir,Long.toString(day.dayStart)));
            FileOutputStream out=null;
            try{
                Map<String,Integer> ids=new HashMap<>();
                JSONArray apps=new JSONArray(),runs=new JSONArray();
                for(Models.Session s:day.sessions){
                    String pkg=s.app.packageName;
                    if(!ids.containsKey(pkg)){
                        ids.put(pkg,apps.length());
                        apps.put(new JSONArray().put(pkg).put(s.app.label).put(category(ctx,pkg)));
                    }
                    runs.put(new JSONArray().put(s.start).put(s.end).put(ids.get(pkg)));
                }
                JSONObject row=new JSONObject().put("day",day.dayStart).put("apps",apps)
                    .put("runs",runs).put("until",Math.min(System.currentTimeMillis(),TaskStore.nextDay(day.dayStart)));
                out=file.startWrite();
                out.write(row.toString().getBytes(StandardCharsets.UTF_8));
                file.finishWrite(out);
            }catch(Exception e){if(out!=null)file.failWrite(out);}
        }
    }
    static synchronized JSONObject read(Context ctx)throws Exception{
        prune(ctx);
        JSONArray usage=new JSONArray();
        long now=System.currentTimeMillis();
        boolean allowed=UsageReader.allowed(ctx);
        if(allowed)for(long day=first();day<=now;day=TaskStore.nextDay(day)){
            File f=new File(folder(ctx),Long.toString(day));
            if(!f.exists())continue;
            try{
                usage.put(new JSONObject(new String(new AtomicFile(f).readFully(),StandardCharsets.UTF_8)));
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
