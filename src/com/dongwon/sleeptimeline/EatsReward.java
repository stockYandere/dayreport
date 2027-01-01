package com.dongwon.sleeptimeline;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.provider.Settings;
import java.io.IOException;
import java.time.LocalDate;
import java.util.HashSet;
import org.json.JSONArray;
import org.json.JSONObject;

/** Separate from user backups and from the permanent block list. */
final class EatsReward {
    static final int MINUTES = 120;
    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("eats_reward", Context.MODE_PRIVATE);
    }

    static long remaining(long end, long monotonicEnd, int boot, long now, long elapsed, int currentBoot) {
        long wall = end-now;
        if (wall <= 0 || wall > MINUTES*60000L) return 0;
        return boot == currentBoot ? Math.max(0, Math.min(wall, monotonicEnd-elapsed)) : wall;
    }
    private static int boot(Context c) {
        return Settings.Global.getInt(c.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
    }
    static synchronized long left(Context c) {
        SharedPreferences p = prefs(c);
        long end = p.getLong("end",0);
        if (end == 0) return 0;
        long ms = remaining(end,p.getLong("elapsed",0),p.getInt("boot",-1),
                System.currentTimeMillis(),SystemClock.elapsedRealtime(),boot(c));
        if (ms == 0) p.edit().remove("end").remove("elapsed").remove("boot").apply();
        return ms;
    }

    // Advance once per report day. Keep unfinished today open for later checks.
    static final class Progress {
        long closed, last;
        int passes;
        Progress(long closed, long last, int passes) {
            this.closed=closed; this.last=last; this.passes=passes;
        }
        boolean credit(long day, boolean today, HashSet<Long> required, HashSet<Long> done) {
            if (day<=closed) return false;
            if (!today) closed=day;
            if (required.isEmpty() || !done.containsAll(required)) return false;
            closed=last=day;
            passes++;
            return true;
        }
        boolean spend(boolean connected,long left) {
            if (!connected || left>0 || passes<=0) return false;
            passes--;
            return true;
        }
    }

    private static HashSet<Long> ids(JSONArray array) throws Exception {
        HashSet<Long> result=new HashSet<>();
        for(int i=0;i<array.length();i++) {
            long id=array.getLong(i);
            if(id<=0) throw new IOException("목표를 확인해 줘.");
            result.add(id);
        }
        return result;
    }

    static synchronized JSONObject update(Context c, String action, JSONObject input) throws Exception {
        SharedPreferences p=prefs(c);
        String old=p.getString("state","{}");
        JSONObject state=new JSONObject(old);
        JSONArray targets=state.optJSONArray("ids");
        if (targets==null) targets=new JSONArray();
        long today=LocalDate.now().toEpochDay();
        long current=input.getLong("day");
        if (current<today-1 || current>today) throw new IOException("하루를 새로고침해 줘.");
        Progress progress=new Progress(state.optLong("closed"),state.optLong("last"),state.optInt("passes"));
        long left=left(c);
        SharedPreferences.Editor edit=p.edit();
        int earned=0;
        if ("set".equals(action)) {
            targets=input.getJSONArray("ids");
            if (ids(targets).isEmpty()) throw new IOException("목표를 한 개 이상 골라 줘.");
            progress.closed=Math.max(progress.closed,current-1);
        } else if ("use".equals(action)) {
            if (!AppBlockService.connected) throw new IOException("먼저 앱 차단을 켜 줘.");
            if (!progress.spend(AppBlockService.connected,left)) throw new IOException("지금 쓸 수 있는 이용권이 없어.");
            left=MINUTES*60000L;
            edit.putLong("end",System.currentTimeMillis()+left)
                .putLong("elapsed",SystemClock.elapsedRealtime()+left).putInt("boot",boot(c));
        } else if ("sync".equals(action) && targets.length()>0) {
            JSONArray rows=input.getJSONArray("rows");
            HashSet<Long> required=ids(targets);
            for(int i=0;i<rows.length();i++) {
                JSONObject row=rows.getJSONObject(i);
                long d=row.getLong("d");
                if (d>current || d<current-29 || d<=progress.closed) continue;
                if (progress.credit(d,d==current,required,ids(row.getJSONArray("done")))) earned++;
            }
        }
        state.put("closed",progress.closed).put("last",progress.last)
            .put("ids",targets).put("passes",progress.passes);
        String value=state.toString();
        if (!old.equals(value) && !edit.putString("state",value).commit())
            throw new IOException("보상을 저장하지 못했어.");
        return state.put("ok",true).put("earned",earned).put("left",left)
            .put("minutes",MINUTES).put("connected",AppBlockService.connected);
    }
}
