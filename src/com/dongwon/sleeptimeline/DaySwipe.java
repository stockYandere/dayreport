package com.dongwon.sleeptimeline;

import java.util.Calendar;

/** A drag starting inside the hourly grid can select at most one adjacent day. */
final class DaySwipe {
    private boolean active;

    void start(boolean inChart){ active=inChart; }
    void cancel(){ active=false; }

    void move(float dx,float dy,float slop){
        if(Math.abs(dy)>2*slop && Math.abs(dy)>Math.abs(dx))cancel();
    }

    int finish(float dx,float dy,float density,float slop){
        if(!active)return 0;
        cancel();
        if(Math.abs(dx)<Math.max(40*density,3*slop) || Math.abs(dx)<1.5f*Math.abs(dy))return 0;
        return dx>0 ? -1 : 1;
    }

    static long plusDays(long start,int count){
        Calendar c=Calendar.getInstance();
        c.setTimeInMillis(start);
        c.add(Calendar.DATE,count);
        return TaskStore.dayStart(c.getTimeInMillis());
    }

    static long adjacent(long start,int step,long today){
        return Math.min(today,plusDays(start,step));
    }

    // 첫 칸에서 뒤로 가면 이전 7일의 끝, 마지막 칸에서 앞으로 가면 다음 7일의 시작.
    static long windowEnd(long target,int step,long today){
        return step<0 ? target : Math.min(today,plusDays(target,6));
    }
}
