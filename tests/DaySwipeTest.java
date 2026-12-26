package com.dongwon.sleeptimeline;

import java.util.*;

public class DaySwipeTest {
    static void check(boolean ok,String where){if(!ok)throw new AssertionError(where);}
    static long date(int year,int month,int day){
        Calendar c=Calendar.getInstance();
        c.clear();
        c.set(year,month-1,day);
        return c.getTimeInMillis();
    }
    public static void main(String[] args){
        DaySwipe s=new DaySwipe();
        for(float d:new float[]{1,2,2.75f,4}){
            float slop=d*8;
            s.start(true);
            check(s.finish(120*d,-18*d,d,slop)==-1,"right to previous");
            check(s.finish(120*d,-18*d,d,slop)==0,"one day per gesture");
            s.start(true);
            check(s.finish(-40*d,12*d,d,slop)==1,"left to next");
            s.start(false);
            check(s.finish(-70*d,0,d,slop)==0,"outside chart");
            s.start(true);
            check(s.finish(39*d,0,d,slop)==0,"short move");
            s.start(true);
            check(s.finish(0,0,d,slop)==0,"tap");
            s.start(true);
            check(s.finish(-80*d,64*d,d,slop)==0,"diagonal");
            s.start(true);
            s.move(3*d,25*d,slop);
            check(s.finish(160*d,20*d,d,slop)==0,"vertical start");
            s.start(true);
            s.cancel();
            check(s.finish(160*d,0,d,slop)==0,"cancelled or sleep editing");
        }
        long today=date(2026,12,27);
        check(DaySwipe.adjacent(today,1,today)==today,"no future dates");
        check(DaySwipe.adjacent(today,-1,today)==date(2026,12,26),"yesterday");
        check(DaySwipe.adjacent(date(2026,1,1),-1,today)==date(2025,12,31),"previous year");
        check(DaySwipe.adjacent(date(2024,2,28),1,today)==date(2024,2,29),"leap year");
        long prior=DaySwipe.adjacent(date(2026,12,21),-1,today);
        check(DaySwipe.windowEnd(prior,-1,today)==date(2026,12,20),"previous 7 days");
        check(DaySwipe.windowEnd(DaySwipe.adjacent(prior,1,today),1,today)==today,"back to current 7 days");
        check(DaySwipe.windowEnd(date(2026,12,23),1,today)==today,"partial window");
        check(DaySwipe.windowEnd(date(2026,11,30),1,today)==date(2026,12,6),"past week");
        TimeZone original=TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));
            check(DaySwipe.adjacent(date(2026,3,8),1,today)==date(2026,3,9),"23 hour day");
            check(DaySwipe.adjacent(date(2026,11,1),1,today)==date(2026,11,2),"25 hour day");
        }finally{TimeZone.setDefault(original);}
        System.out.println("PASS: 46 swipe direction, cancellation, date and week boundary checks");
    }
}
