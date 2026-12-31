package com.dongwon.sleeptimeline;

public class BlockRulesTest {
    static int checks;
    static final BlockCatalog defaults = new BlockCatalog(java.util.Collections.emptyMap());
    static void expect(boolean actual, boolean expected) {
        checks++;
        if (actual != expected) throw new AssertionError("Case " + checks);
    }
    static boolean page(String title, int y, String button, int buttonY) {
        BlockRules r = new BlockRules(defaults);
        r.add(title, y);
        r.add(button, buttonY);
        return r.matches();
    }
    public static void main(String[] args) {
        expect(defaults.contains("com.coupang.mobile.eats"),true);
        expect(defaults.contains("com.blizzard.wtcg.hearthstone"),true);
        expect(defaults.contains("com.coupang.mobile"),false);
        expect(defaults.contains("com.coupang.mobile.eats.driver"),false);
        expect(defaults.contains("com.android.vending"),false);
        expect(defaults.contains(null),false);
        expect(page("하스스톤",134,"설치",320),true);
        expect(page("쿠팡이츠 - 와우회원 배달비 0원",125,"설치",345),true);
        expect(page("Hearthstone®",92,"Install",260),true);
        expect(page("Coupang Eats - Food Delivery",142,"Install",360),true);
        expect(page("쿠팡 이츠\nCoupang Corp.",380,"다시 설치",397),true);
        expect(page("하스스톤, Blizzard Entertainment, 설치",260,null,0),true);
        expect(page("쿠팡이츠 배달파트너",120,"설치",310),false);
        expect(page("쿠팡이츠 사장님",120,"설치",310),false);
        expect(page("쿠팡",120,"설치",310),false);
        expect(page("Hearthstone Deck Tracker",120,"Install",310),false);
        expect(page("쿠팡이츠",120,"삭제",310),false);
        expect(page("하스스톤",120,"제거",310),false);
        expect(page("쿠팡이츠",118,"열기",310),false);
        expect(page("하스스톤",450,"설치",215),false);
        expect(page("하스스톤",122,"설치",660),false);
        expect(page("하스스톤",122,"설치됨",260),false);
        expect(page("쿠팡이츠를 추천합니다",100,"설치",295),false);
        expect(page("쿠팡이츠",130,null,290),false);
        expect(page(null,130,"설치",280),false);
        expect(defaults.contains("com.navercorp.game.android.community"),true);
        expect(page("치지직 – CHZZK",120,"설치",300),true);
        expect(page("CHZZK",120,"Install",300),true);
        expect(page("치지직 클립",120,"설치",300),false);
        String link="https://play.google.com/store/apps/details?";
        String sample="org.example.stream";
        expect(sample.equals(BlockCatalog.fromPlay("공유 "+link+"hl=ko&id="+sample+"&referrer=xx")),true);
        expect(sample.equals(BlockCatalog.fromPlay(link+"id=org.example%2Estream")),true);
        expect(BlockCatalog.fromPlay(link+"id=a.b&id=c.d")==null,true);
        expect(BlockCatalog.fromPlay(link+"id=bad/path")==null,true);
        expect(BlockCatalog.fromPlay(link+"id=a.b "+link+"id=c.d")==null,true);
        expect(BlockCatalog.fromPlay("https://example.com/store/apps/details?id=org.example")==null,true);
        expect(BlockCatalog.fromPlay("https://play.google.com.evil.org/store/apps/details?id=org.example")==null,true);
        for(String id : new String[]{"com.android.settings","com.android.systemui","com.dongwon.sleeptimeline",
             "com.android.vending","com.sec.android.app.launcher","com.samsung.android.dialer","com.android.phone"})
            expect(BlockCatalog.allowed(id),false);
        java.util.Map<String,String> saved=new java.util.HashMap<>();
        saved.put(sample,"그림 방송");saved.put("com.android.settings","설정");
        BlockCatalog reload=new BlockCatalog(saved);
        expect(reload.contains(sample),true);
        expect(reload.contains("com.android.settings"),false);
        expect(reload.contains("org.example.stream.beta"),false);
        expect(reload.entries().size()==4,true);
        expect(java.util.Arrays.asList(reload.packages()).contains(sample),true);
        expect(reload.packages().length==5,true);
        BlockRules rule=new BlockRules(reload);
        rule.add("그림 방송 - 라이브",110);rule.add("설치",280);
        expect(rule.matches(),true);
        expect(page("그림 방송",110,"설치",280),false);
        expect(BlockCatalog.validTitle("설치"),false);
        expect(BlockCatalog.validTitle("   "),false);
        System.out.println("PASS: " + checks + " app block checks");
    }
}
