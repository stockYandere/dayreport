package com.dongwon.sleeptimeline;

import java.util.Arrays;
import java.util.HashSet;

public class EatsRewardTest {
    static void check(boolean result) {
        if (!result) throw new AssertionError();
    }
    static HashSet<Long> set(Long... ids) {return new HashSet<>(Arrays.asList(ids));}
    public static void main(String[] args) {
        EatsReward.Progress p=new EatsReward.Progress(100,0,0);
        HashSet<Long> goals=set(1L,3L);
        check(!p.credit(100,false,goals,goals));
        check(!p.credit(101,true,set(),set()));
        check(!p.credit(101,true,goals,set(1L,2L)));
        check(p.credit(101,true,goals,set(1L,3L)));
        check(!p.credit(101,true,set(1L),set(1L)));
        check(!p.credit(102,false,goals,set(1L)));
        check(!p.credit(102,false,goals,goals));
        check(p.credit(103,true,goals,set(1L,2L,3L)));
        check(p.passes==2);
        check(!p.spend(false,0));
        check(p.spend(true,0));
        check(!p.spend(true,1));
        check(p.passes==1);
        check(p.spend(true,0));
        check(!p.spend(true,0));
        long d=EatsReward.MINUTES*60000L;
        check(d==7200000);
        check(EatsReward.remaining(d+100,d+50,1,100,50,1)==d);
        check(EatsReward.remaining(d+100,d+50,1,d+99,d+49,1)==1);
        check(EatsReward.remaining(d+100,d+50,1,d+100,d+50,1)==0);
        check(EatsReward.remaining(d+100,d+50,1,100,d+51,1)==0);
        check(EatsReward.remaining(d+100,d+50,1,d,53,2)==100);
        check(EatsReward.remaining(d+100,d+50,1,5,0,2)==0);
        BlockCatalog catalog=new BlockCatalog(java.util.Collections.singletonMap("test.pkg","테스트"));
        check(!BlockRules.blocks(catalog,BlockRules.EATS,true));
        check(BlockRules.blocks(catalog,BlockRules.EATS,false));
        for (String id:new String[]{BlockRules.GAME,BlockCatalog.CHZZK,"test.pkg"})
            check(BlockRules.blocks(catalog,id,true));
        for (String title:new String[]{"쿠팡이츠","쿠팡 이츠\nCoupang","쿠팡이츠 - 와우회원 배달비 0원","Coupang Eats - Food Delivery","쿠팡이츠, 설치"}) {
            BlockRules rules=new BlockRules(catalog,true);
            rules.add(title,100); rules.add("설치",180);
            check(!rules.matches());
            rules.add("하스스톤",100);
            check(rules.matches());
        }
        System.out.println("PASS: selected goals, one credit per day, stored passes, 2h expiry, reboot, app and Play exceptions");
    }
}
