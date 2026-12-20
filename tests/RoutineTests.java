package cn.weeklymoments.guard;

import java.time.*;

public final class RoutineTests {
    static int n;static final ZoneId Z=ZoneId.of("Asia/Hong_Kong");
    static void eq(Object a,Object b,String message){n++;if(!a.equals(b))throw new AssertionError(message+": "+a+" != "+b);}
    static long time(String s){return LocalDateTime.parse(s).atZone(Z).toInstant().toEpochMilli();}
    static LifeData base(){LifeData d=new LifeData();d.enabledAt=time("2026-10-18T08:00");return d;}
    static void due(LifeData d,String time,LifeEngine.Kind expected,String message){eq(LifeEngine.due(d,time(time),Z).kind,expected,message);}
    public static void main(String[] args){
        long wall=1800000000000L,elapsed=5000000;int boot=5;AccessPolicy cycle=new AccessPolicy(wall,elapsed,boot,false);
        SessionPolicy running=new SessionPolicy(cycle,0,elapsed,boot,0,false);
        eq(running.remaining(wall+120000,elapsed+120000,boot),780000L,"two active minutes deducted");
        eq(running.canPause(wall,elapsed,boot),true,"first pause allowed");
        SessionPolicy paused=new SessionPolicy(cycle,120000,elapsed+120000,boot,1,true);
        eq(paused.remaining(wall+3600000,elapsed+3600000,boot),780000L,"paused time never charged");
        eq(paused.remaining(wall+3600000,100,boot+1),780000L,"paused balance survives reboot");
        eq(paused.canPause(wall,elapsed,boot),false,"cannot pause twice without resume");
        SessionPolicy resumed=new SessionPolicy(cycle,120000,elapsed+3600000,boot,1,false);
        eq(resumed.remaining(wall+3660000,elapsed+3660000,boot),720000L,"resume spends only active time");
        SessionPolicy third=new SessionPolicy(cycle,180000,elapsed+3660000,boot,3,false);
        eq(third.canPause(wall+3660000,elapsed+3660000,boot),false,"fourth pause forbidden");
        eq(third.remaining(wall+3660000,elapsed+3660000,boot),720000L,"third resume still usable");
        eq(third.remaining(wall+100,10,boot+1),0L,"running reboot conservatively ends balance");
        eq(paused.remaining(wall+AccessPolicy.COOLDOWN_MS,elapsed+AccessPolicy.COOLDOWN_MS,boot),0L,"paused quota expires at next weekly allowance");
        eq(resumed.remaining(wall+4380000,elapsed+4380000,boot),0L,"exact cumulative fifteen minutes");
        eq(RoutineEngine.week(LocalDate.parse("2026-10-24")),"2026-10-18","Saturday belongs to prior Sunday");
        eq(RoutineEngine.week(LocalDate.parse("2026-10-25")),"2026-10-25","Sunday week boundary");
        LifeData d=base();d.routine.weeklyEnabled=true;
        due(d,"2026-10-25T00:00",LifeEngine.Kind.WEEK_PLAN,"weekly gate begins exactly at Sunday midnight");
        RoutineData.Week w=new RoutineData.Week();w.key="2026-10-18";w.createdAt=d.enabledAt;d.routine.weeks.add(w);
        due(d,"2026-10-24T22:59",LifeEngine.Kind.NONE,"no premature Saturday review");
        due(d,"2026-10-24T23:00",LifeEngine.Kind.WEEK_REVIEW,"Saturday bedtime week review");
        d.routine.dailyEnabled=true;
        d.acknowledgedDays.add("2026-10-23");
        due(d,"2026-10-24T23:00",LifeEngine.Kind.NONE,"weekly reminder waits when Saturday must be reviewed first");
        due(d,"2026-10-25T00:35",LifeEngine.Kind.DAY_REVIEW,"Saturday review precedes week review from 00:35");
        d.acknowledgedDays.add("2026-10-24");
        due(d,"2026-10-25T00:00",LifeEngine.Kind.WEEK_REVIEW,"old week review retained after rollover");w.reviewedAt=time("2026-10-24T23:05");
        due(d,"2026-10-25T00:00",LifeEngine.Kind.WEEK_PLAN,"new week after completing old review");
        d=base();d.routine.weeklyEnabled=true;d.bedMinute=60;w=new RoutineData.Week();w.key="2026-10-18";w.createdAt=d.enabledAt;d.routine.weeks.add(w);
        due(d,"2026-10-25T00:30",LifeEngine.Kind.WEEK_PLAN,"Sunday first use may plan next week before Saturday's late bedtime");
        RoutineData.Week next=new RoutineData.Week();next.key="2026-10-25";next.createdAt=time("2026-10-25T00:30");d.routine.weeks.add(next);
        due(d,"2026-10-25T00:59",LifeEngine.Kind.NONE,"late Saturday review not premature");
        due(d,"2026-10-25T01:00",LifeEngine.Kind.WEEK_REVIEW,"cross-midnight bedtime still reviews Saturday week");
        d=base();d.routine.dailyEnabled=true;d.enabledAt=time("2026-10-26T00:00");
        due(d,"2026-10-26T07:00",LifeEngine.Kind.DAY_PLAN,"daily plan at wake target");RoutineData.Day day=new RoutineData.Day();day.key="2026-10-26";d.routine.days.add(day);
        due(d,"2026-10-26T07:01",LifeEngine.Kind.NONE,"saved daily plan releases gate");
        LocalDate reviewed=LocalDate.parse(day.key);
        eq(RoutineEngine.canReviewDay(reviewed,time("2026-10-26T23:59:59"),Z),false,"cannot confirm today's review before midnight");
        eq(RoutineEngine.canReviewDay(reviewed,time("2026-10-27T00:00"),Z),true,"can confirm yesterday at midnight");
        due(d,"2026-10-27T00:00",LifeEngine.Kind.NONE,"midnight opens manual review without forcing");
        due(d,"2026-10-27T00:34:59",LifeEngine.Kind.NONE,"00:34:59 still manual only");
        due(d,"2026-10-27T00:35",LifeEngine.Kind.DAY_REVIEW,"00:35 starts reminder");
        eq(LifeEngine.nextBoundary(d,time("2026-10-27T00:00"),Z),time("2026-10-27T00:35"),"alarm scheduled for 00:35");
        eq(LifeEngine.due(d,time("2026-10-27T00:35"),Z).day,day.key,"reminder targets yesterday's date");
        due(d,"2026-10-27T07:00",LifeEngine.Kind.DAY_REVIEW,"missed report carried to morning");
        d.acknowledgedDays.add(day.key);
        due(d,"2026-10-27T00:35",LifeEngine.Kind.NONE,"manual midnight completion suppresses 00:35 reminder");
        due(d,"2026-10-27T07:00",LifeEngine.Kind.DAY_PLAN,"new day plan after previous date's review");
        RoutineData r=new RoutineData();LocalDate start=LocalDate.parse("2026-10-25");RoutineEngine.learning(r,true,start);
        eq(RoutineEngine.debt(r,start)==null,true,"enrollment never creates prior-day debt");eq(RoutineEngine.debt(r,start.plusDays(1)),start,"unfinished first day blocks next day");
        for(int i=0;i<3;i++)r.readCards.add(start+":"+i);
        eq(RoutineEngine.debt(r,start.plusDays(1))==null,true,"all three confirmations clear debt");
        eq(RoutineEngine.curriculumDay(r,start),0,"first course day");eq(RoutineEngine.curriculumDay(r,start.plusDays(1)),1,"three new cards daily");
        eq(RoutineEngine.curriculumDay(r,start.plusDays(14)),14,"progression passes the old 14-day loop");
        eq(RoutineEngine.curriculumDay(r,start.plusDays(18)),18,"course stops after eighteen days");
        RoutineEngine.learning(r,false,start.plusDays(1));eq(RoutineEngine.learningDay(r,start.plusDays(1)),false,"disabled day receives no new cards");RoutineEngine.learning(r,true,start.plusDays(4));eq(RoutineEngine.cardIndex(r,start.plusDays(4),0,42),3,"disabled gap does not skip curriculum");eq(RoutineEngine.debt(r,start.plusDays(4))==null,true,"disabled gap has no debt");eq(RoutineEngine.debt(r,start.plusDays(5)),start.plusDays(4),"resumed learning creates new debt correctly");
        d=base();d.routine=r;due(d,"2026-10-30T08:00",LifeEngine.Kind.LEARN,"learning can gate independently of sleep and hourly planning");
        eq(RoutineEngine.curriculumDay(r,start.plusDays(4)),1,"course pauses across disabled dates");
        for(int i=4;i<=20;i++)for(int slot=0;slot<3;slot++)r.readCards.add(start.plusDays(i)+":"+slot);
        eq(RoutineEngine.debt(r,start.plusDays(25))==null,true,"finished curriculum never imposes extra reading debt");
        r.readCards.remove(start.plusDays(20)+":2");
        eq(RoutineEngine.debt(r,start.plusDays(25)),start.plusDays(20),"last course day can still be caught up");
        RoutineData legacy=new RoutineData();RoutineData.LearningPeriod oldPeriod=new RoutineData.LearningPeriod();
        oldPeriod.start=start.minusDays(63).toString();legacy.learningPeriods.add(oldPeriod);
        legacy.readCards.add(start+":1");RoutineEngine.startCurriculum(legacy,start);
        eq(RoutineEngine.curriculumDay(legacy,start),-1,"upgrade retains cards already started on install day");
        eq(RoutineEngine.curriculumDay(legacy,start.plusDays(1)),0,"next day begins new material from the first topic");
        eq(RoutineEngine.cardIndex(legacy,start,1,42),22,"an old date still maps to the original card");
        eq(RoutineEngine.debt(legacy,start.plusDays(1))==null,true,"old backlog can be reviewed without blocking new course");
        RoutineData.Item a=new RoutineData.Item(),b=new RoutineData.Item();a.done=true;java.util.List<RoutineData.Item> is=java.util.Arrays.asList(a,b);eq(RoutineEngine.percent(is),50,"done-list completion proportion");
        RoutineData.CheckItem child=new RoutineData.CheckItem();child.done=true;b.subtasks.add(child);
        b.subtasks.add(new RoutineData.CheckItem());
        eq(RoutineEngine.dailyCompletion(is).percent(),50,"parents and children each contribute one unit");
        child.done=false;
        eq(RoutineEngine.dailyCompletion(is).percent(),25,"updating a subtask changes daily completion");
        eq(RoutineEngine.percent(is),50,"weekly percentage still counts only weekly items");
        b.quadrant=RoutineData.Quadrant.IMPORTANT_URGENT;
        eq(RoutineEngine.prioritized(is).get(0),b,"urgent important tasks precede unassigned tasks");
        a.quadrant=b.quadrant;
        eq(RoutineEngine.prioritized(is).get(0),a,"ties keep input order");
        RoutineData.Habit h=new RoutineData.Habit();h.type=1;h.goal=40;h.actual.put("2026-10-25",0);h.actual.put("2026-10-26",41);eq(RoutineEngine.habitResult(h,"2026-10-25").contains("有 1 处超限"),true,"manual minutes over target reported");eq(RoutineEngine.habitResult(h,"2026-10-25").contains("2/7"),true,"missing records are not presumed successful");
        System.out.println("PASS: "+n+" pause/resume, Sunday rollover, Saturday/cross-midnight review, daily and learning-debt assertions");
    }
}
