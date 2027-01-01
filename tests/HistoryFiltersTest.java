package cz.mysync.app;
import java.time.LocalDate;
public final class HistoryFiltersTest {
    static int n;
    static void expect(boolean ok,String name){if(!ok)throw new AssertionError(name);n++;System.out.println("PASS "+name);}
    public static void main(String[] args){
        LocalDate today=LocalDate.of(2027,1,1);
        ActivityFilters f=new ActivityFilters(30,2,1,"","",today);
        expect(f.days==30&&f.sport==2&&f.state==1,"selected filters retained");
        expect(f.from(today).equals(today.minusDays(29))&&f.to(today).equals(today),"relative 30 days");
        expect(f.from(today.plusDays(2)).equals(today.minusDays(27)),"relative period moves");
        ActivityFilters custom=new ActivityFilters(0,15,2,"2026-12-10","2026-12-20",today);
        expect(custom.days==0&&custom.from(today.plusDays(1)).equals(LocalDate.of(2026,12,10))&&custom.to(today.plusDays(1)).equals(LocalDate.of(2026,12,20)),"absolute dates retained");
        ActivityFilters invalid=new ActivityFilters(0,3,-1,"2027-01-02","2027-01-01",today);
        expect(invalid.days==7&&invalid.sport==0&&invalid.state==0,"invalid saved filters reset safely");
        expect(PrivacyRules.retainOnAccountChange("activity_days")&&PrivacyRules.retainOnAccountChange("activity_state"),"filter retained on account change");
        expect(!PrivacyRules.retainOnAccountChange("history")&&!PrivacyRules.retainOnAccountChange("hideId"),"history cleared on account change");
        expect(HistoryRules.deleteSwipe(-100,10,300,8),"left swipe deletes");
        expect(!HistoryRules.deleteSwipe(-70,10,300,8),"short swipe does not delete");
        expect(!HistoryRules.deleteSwipe(-120,110,300,8),"vertical/diagonal scroll does not delete");
        expect(!HistoryRules.deleteSwipe(120,1,300,8),"right swipe does not delete");
        expect(HistoryRules.UNDO_MS==2000&&HistoryRules.canUndo(1999,2000)&&!HistoryRules.canUndo(2000,2000),"undo exactly 2 seconds");
        expect(ActivityFilters.sportMask(0,5)==5,"shared home and activity selection uses enabled sports");
        expect(ActivityFilters.sportMask(2,5)==2&&ActivityFilters.sportMask(15,1)==15,"explicit sport selection overrides enabled sports only for display");
        expect(ActivityFilters.sportMask(0,0)==0,"empty enabled sport selection");
        expect(HistoryRules.revealWidth(20,300)==0&&HistoryRules.revealWidth(0,300)==0,"right/rest drag reveals nothing");
        expect(HistoryRules.revealWidth(-40,300)==40,"red reveal follows drag");
        expect(HistoryRules.revealWidth(-500,300)==150,"reveal constrained to half card width");
        expect(HistoryRules.revealWidth(-90,300)>=75&&HistoryRules.deleteSwipe(-90,5,300,8),"revealed action visible at deletion threshold");
        expect(HistoryRules.revealWidth(-10,300)==10&&!HistoryRules.deleteSwipe(-10,0,300,8),"short drag reveals without deleting");
        expect(custom.sport==31,"previous all-sports selection migrates to include walking");
        expect(new ActivityFilters(7,16,0,"","",today).sport==16,"walking filter retained");
        expect(PrivacyRules.retainOnAccountChange("sport_walk"),"walking switch survives account change");
        System.out.println("History/filter tests passed: "+n);
    }
}
