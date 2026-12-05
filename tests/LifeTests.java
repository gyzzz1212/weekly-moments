package cn.weeklymoments.guard;

import java.time.*;
import java.util.*;

public final class LifeTests {
    static final ZoneId Z=ZoneId.of("Asia/Shanghai");static int checks;
    static long t(String value){return LocalDateTime.parse(value).atZone(Z).toInstant().toEpochMilli();}
    static void eq(long a,long b,String reason){checks++;if(a!=b)throw new AssertionError(reason+": "+a+" != "+b);}
    static void kind(LifeData d,String at,LifeEngine.Kind expected,String reason){checks++;LifeEngine.Kind got=LifeEngine.due(d,t(at),Z).kind;if(got!=expected)throw new AssertionError(reason+": "+got+" != "+expected);}
    static LifeData base(){LifeData d=new LifeData();d.planningEnabled=true;d.sleepEnabled=true;d.enabledAt=t("2026-10-26T06:00");LifeData.Window w=new LifeData.Window();w.start=7*60;w.end=23*60;d.windows.add(w);return d;}
    static void awake(LifeData d,String day){LifeData.Sleep s=d.sleep(day,true);s.wakeAt=t(day+"T07:00");}
    static LifeData.Course course(int day,int start,int end){LifeData.Course c=new LifeData.Course();c.id="course";c.name="数学";c.day=day;c.start=start;c.end=end;return c;}
    static LifeData.Plan plan(String day,String a,String b,int minutes,int percent){LifeData.Plan p=new LifeData.Plan();p.id="plan";p.day=day;p.start=t(day+"T"+a);p.end=t(day+"T"+b);LifeData.Task task=new LifeData.Task();task.name="读书";task.minutes=minutes;task.percent=percent;p.tasks.add(task);return p;}
    public static void main(String[] args){
        LifeData d=base();kind(d,"2026-10-26T06:30",LifeEngine.Kind.NONE,"no retroactive sleep reminder before activation bed");
        kind(d,"2026-10-26T07:00",LifeEngine.Kind.WAKE,"wake boundary");awake(d,"2026-10-26");
        kind(d,"2026-10-26T07:01",LifeEngine.Kind.PLAN,"plan after wake confirmation");
        d.courses.add(course(1,8*60,10*60));
        d.coursesConfirmed=true;
        eq(LifeEngine.availableNow(d,t("2026-10-26T07:30"),Z).end,t("2026-10-26T23:00"),"legacy timetable does not cap plans");
        kind(d,"2026-10-26T08:00",LifeEngine.Kind.PLAN,"legacy class does not suppress planning");
        kind(d,"2026-10-26T22:50",LifeEngine.Kind.NONE,"less than fifteen minutes not forced");
        kind(d,"2026-10-26T23:00",LifeEngine.Kind.BED,"bed confirmation independent of day review");d.sleep("2026-10-26",true).bedAt=t("2026-10-26T23:01");
        kind(d,"2026-10-27T02:00",LifeEngine.Kind.NONE,"no planning during confirmed sleep");
        kind(d,"2026-10-27T07:00",LifeEngine.Kind.WAKE,"next wake starts new day");
        LifeData p=base();awake(p,"2026-10-26");LifeData.Plan block=plan("2026-10-26","10:00","10:30",30,-1);p.plans.add(block);
        kind(p,"2026-10-26T10:29",LifeEngine.Kind.NONE,"no overlapping new plan");kind(p,"2026-10-26T10:30",LifeEngine.Kind.REVIEW,"review exact expiry");
        p.courses.add(course(1,10*60+30,11*60));kind(p,"2026-10-26T10:30",LifeEngine.Kind.REVIEW,"legacy class does not defer feedback");
        block.reviewedAt=t("2026-10-26T11:00");block.tasks.get(0).percent=50;
        kind(p,"2026-10-26T11:01",LifeEngine.Kind.PLAN,"replan after review");
        LifeStats.Day stats=LifeStats.day(p,LocalDate.parse("2026-10-26"),Z);eq(stats.percent(),50,"weighted completion");eq(stats.availableMinutes,960,"legacy courses no longer subtract from free time");
        eq(stats.coveredMinutes,30,"planned interval coverage");
        LifeData.Task extra=new LifeData.Task();extra.name="复习";extra.minutes=10;extra.percent=100;block.tasks.add(extra);eq(LifeStats.day(p,LocalDate.parse("2026-10-26"),Z).percent(),63,"unequal task weighting rounded");
        block.reviewedAt=0;extra.percent=-1;block.tasks.get(0).percent=-1;stats=LifeStats.day(p,LocalDate.parse("2026-10-26"),Z);eq(stats.percent(),0,"missing feedback conservatively zero");eq(stats.pending,1,"missing feedback separate count");
        LifeData empty=base();eq(LifeStats.day(empty,LocalDate.parse("2026-10-26"),Z).percent(),-1,"no denominator not 100 percent");
        LifeData n=base();n.bedMinute=60;awake(n,"2026-10-26");n.windows.get(0).end=2*60;
        eq(LifeEngine.day(n,t("2026-10-27T00:30"),Z).toEpochDay(),LocalDate.parse("2026-10-26").toEpochDay(),"midnight business day");
        eq(LifeEngine.availableNow(n,t("2026-10-27T00:30"),Z).end,t("2026-10-27T01:00"),"post-midnight bedtime cap");kind(n,"2026-10-27T01:00",LifeEngine.Kind.BED,"post-midnight bedtime remains on previous sleep day");
        kind(n,"2026-10-26T14:00",LifeEngine.Kind.PLAN,"no timetable confirmation needed for new plans");
        block.reviewedAt=t("2026-10-26T11:00");
        p.sleep("2026-10-26",true).bedAt=t("2026-10-26T23:00");
        kind(p,"2026-10-27T00:34",LifeEngine.Kind.NONE,"manual review window does not require follow-up");
        kind(p,"2026-10-27T00:35",LifeEngine.Kind.DAY_REVIEW,"short plan summary still follows up after bedtime was recorded");
        LifeData disabled=base();disabled.sleepEnabled=false;disabled.planningEnabled=false;kind(disabled,"2026-10-26T14:00",LifeEngine.Kind.NONE,"features opt-in");
        List<LifeEngine.Span> merged=LifeEngine.merge(Arrays.asList(new LifeEngine.Span(10,20),new LifeEngine.Span(15,30),new LifeEngine.Span(30,40)));eq(merged.size(),1,"merge overlapping windows");eq(merged.get(0).end,40,"merge exact adjacent windows");
        block.reviewedAt=0;
        eq(LifeEngine.nextBoundary(p,t("2026-10-26T10:29"),Z),t("2026-10-26T10:30"),"alarm at pending expiry");
        LifeData dst=base();dst.sleepEnabled=false;dst.wakeMinute=60;dst.bedMinute=240;dst.windows.get(0).start=60;dst.windows.get(0).end=240;
        long duration=0;for(LifeEngine.Span s:LifeEngine.free(dst,LocalDate.parse("2026-03-29"),ZoneId.of("Europe/Berlin")))duration+=s.end-s.start;eq(duration/60_000,120,"DST forward uses real elapsed duration");
        System.out.println("PASS: "+checks+" life-cycle, legacy timetable, weighting, cross-midnight and DST assertions");
    }
}
