package com.dongwon.sleeptimeline;

import android.app.job.*;
import android.content.*;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class CaptureJob extends JobService {
    private static final int SLEEP=200, USAGE=201;
    private final Set<JobParameters> running=ConcurrentHashMap.newKeySet();

    public static void schedule(Context c){
        JobScheduler scheduler=(JobScheduler)c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        ComponentName service=new ComponentName(c,CaptureJob.class);
        // Opening the app must not restart the clock on a pending periodic job.
        if(scheduler.getPendingJob(SLEEP)==null)
            scheduler.schedule(new JobInfo.Builder(SLEEP,service).setPeriodic(6L*3600000).setPersisted(true).build());
        if(scheduler.getPendingJob(USAGE)==null)
            scheduler.schedule(new JobInfo.Builder(USAGE,service).setPeriodic(30L*60000).setPersisted(true).build());
    }

    @Override public boolean onStartJob(final JobParameters job){
        running.add(job);
        new Thread(()->{
            try{
                if(!UsageReader.allowed(this))return;
                long today=TaskStore.dayStart(System.currentTimeMillis());
                UsageRepository repo=new UsageRepository(this,false);
                if(job.getJobId()==SLEEP){
                    UsageReader.capture(this,false);
                    repo.loadDay(TaskStore.dayStart(today-1));
                }
                if(running.contains(job))repo.loadDay(today);
            }catch(Exception e){
                android.util.Log.w("dayreport","백그라운드 기록 수집 실패",e);
            }finally{
                if(running.remove(job))jobFinished(job,false);
            }
        }).start();
        return true;
    }
    @Override public boolean onStopJob(JobParameters job){
        running.remove(job);
        return true;
    }
}
