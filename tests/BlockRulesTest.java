package com.dongwon.sleeptimeline;

public class BlockRulesTest {
    static int checks;
    static void expect(boolean actual, boolean expected) {
        checks++;
        if (actual != expected) throw new AssertionError("Case " + checks);
    }
    static boolean page(String title, int y, String button, int buttonY) {
        BlockRules r = new BlockRules();
        r.add(title, y);
        r.add(button, buttonY);
        return r.matches();
    }
    public static void main(String[] args) {
        expect(BlockRules.blocked("com.coupang.mobile.eats"),true);
        expect(BlockRules.blocked("com.blizzard.wtcg.hearthstone"),true);
        expect(BlockRules.blocked("com.coupang.mobile"),false);
        expect(BlockRules.blocked("com.coupang.mobile.eats.driver"),false);
        expect(BlockRules.blocked("com.android.vending"),false);
        expect(BlockRules.blocked(null),false);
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
        System.out.println("PASS: " + checks + " app block checks");
    }
}
