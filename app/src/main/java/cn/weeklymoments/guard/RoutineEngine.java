package cn.weeklymoments.guard;

import java.time.*;
import java.time.temporal.*;
import java.util.*;

public final class RoutineEngine {
    static final int CURRICULUM_DAYS = 18;

    public static String week(LocalDate date){return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY)).toString();}
    public static boolean enabled(RoutineData r){return r.weeklyEnabled||r.dailyEnabled||r.knowledgeEnabled;}
    public static boolean learningDay(RoutineData r,LocalDate date){
        for(RoutineData.LearningPeriod p:r.learningPeriods)if(!date.isBefore(LocalDate.parse(p.start))&&(p.end.isEmpty()||date.isBefore(LocalDate.parse(p.end))))return true;
        return false;
    }
    public static LocalDate debt(RoutineData r,LocalDate today){
        LocalDate curriculumStart = curriculumStart(r);
        for (RoutineData.LearningPeriod period : r.learningPeriods) {
            LocalDate first = LocalDate.parse(period.start);
            if (curriculumStart != null && first.isBefore(curriculumStart)) first = curriculumStart;
            LocalDate end = period.end.isEmpty() ? today : LocalDate.parse(period.end);
            if (end.isAfter(today)) end = today;
            if (!first.isBefore(end)) continue;
            long ordinal = learningDaysBefore(r, first, curriculumStart);
            for (LocalDate date=first; date.isBefore(end); date=date.plusDays(1), ordinal++) {
                if (curriculumStart != null && ordinal >= CURRICULUM_DAYS) return null;
                for (int slot=0;slot<3;slot++) if (!r.readCards.contains(date+":"+slot)) return date;
            }
        }
        return null;
    }

    private static LocalDate curriculumStart(RoutineData r) {
        return r.curriculumStart.isEmpty() ? null : LocalDate.parse(r.curriculumStart);
    }

    static void startCurriculum(RoutineData r, LocalDate today) {
        if (!r.curriculumStart.isEmpty()) return;
        // Keep the original cards bound to today's reading marks if the user already started.
        for (int slot=0;slot<3;slot++) if (r.readCards.contains(today+":"+slot)) {
            r.curriculumStart = today.plusDays(1).toString();
            return;
        }
        r.curriculumStart = today.toString();
    }

    static int curriculumDay(RoutineData r, LocalDate date) {
        LocalDate start = curriculumStart(r);
        if (start == null || date.isBefore(start)) return -1;
        return (int)Math.min(CURRICULUM_DAYS, learningDaysBefore(r,date,start));
    }

    private static long learningDaysBefore(RoutineData r, LocalDate date, LocalDate earliest) {
        long days = 0;
        for (RoutineData.LearningPeriod period : r.learningPeriods) {
            LocalDate start = LocalDate.parse(period.start);
            if (earliest != null && start.isBefore(earliest)) start = earliest;
            LocalDate end = period.end.isEmpty() ? date : LocalDate.parse(period.end);
            if (end.isAfter(date)) end = date;
            if (end.isAfter(start)) days += ChronoUnit.DAYS.between(start,end);
        }
        return days;
    }

    public static int cardIndex(RoutineData r,LocalDate date,int slot,int size){
        return (int)Math.floorMod(learningDaysBefore(r,date,null)*3+slot,(long)size);
    }
    public static void learning(RoutineData r,boolean enabled,LocalDate date){
        if(enabled==r.knowledgeEnabled)return;
        if(enabled){startCurriculum(r,date);if(!r.learningPeriods.isEmpty()){RoutineData.LearningPeriod last=r.learningPeriods.get(r.learningPeriods.size()-1);if(last.end.equals(date.toString())){last.end="";r.knowledgeEnabled=true;return;}}
            RoutineData.LearningPeriod p=new RoutineData.LearningPeriod();p.start=date.toString();r.learningPeriods.add(p);
        }else if(!r.learningPeriods.isEmpty())r.learningPeriods.get(r.learningPeriods.size()-1).end=date.toString();
        r.knowledgeEnabled=enabled;
    }
    public static LifeEngine.Due priority(LifeData d,long now,ZoneId zone){
        RoutineData r=d.routine;LocalDate calendar=LifeEngine.date(now,zone);
        if(r.knowledgeEnabled){LocalDate debt=debt(r,calendar);if(debt!=null)return new LifeEngine.Due(LifeEngine.Kind.LEARN,"learn:"+debt,debt.toString(),"");}
        if(r.weeklyEnabled){
            // Saturday's bedtime can fall on Sunday. Finish that week's review before starting the new week.
            for(RoutineData.Week w:r.weeks){LocalDate start=LocalDate.parse(w.key);if(w.reviewedAt==0&&now>=LifeEngine.bedAt(d,start.plusDays(6),zone)){
                if(d.planningEnabled)for(LifeData.Plan plan:d.plans)if(plan.reviewedAt==0&&plan.end<=now)return new LifeEngine.Due(LifeEngine.Kind.REVIEW,"review:"+plan.id,plan.day,plan.id);
                LocalDate saturday = start.plusDays(6);
                if (needsDayReview(d, saturday, zone)) {
                    if (now < dayReviewReminderAt(saturday, zone)) return LifeEngine.NONE;
                    return dayReview(d, saturday, now, zone);
                }
                return new LifeEngine.Due(LifeEngine.Kind.WEEK_REVIEW,"week-review:"+w.key,w.key,"");
            }}
            String week=week(calendar);if(r.week(week)==null)return new LifeEngine.Due(LifeEngine.Kind.WEEK_PLAN,"week:"+week,week,"");
        }
        return LifeEngine.NONE;
    }
    public static LifeEngine.Due daily(LifeData d,long now,ZoneId zone){
        if (!d.routine.dailyEnabled) return LifeEngine.NONE;
        LocalDate day = LifeEngine.date(now, zone);
        if (now < LifeEngine.at(day, d.wakeMinute, zone)) return LifeEngine.NONE;
        String key = day.toString();
        return d.routine.day(key)==null?new LifeEngine.Due(LifeEngine.Kind.DAY_PLAN,"day:"+key,key,""):LifeEngine.NONE;
    }
    static boolean canReviewDay(LocalDate day, long now, ZoneId zone) {
        return day.isBefore(LifeEngine.date(now, zone));
    }

    static long dayReviewReminderAt(LocalDate day, ZoneId zone) {
        return LifeEngine.at(day.plusDays(1), 35, zone);
    }

    private static boolean needsDayReview(LifeData d, LocalDate day, ZoneId zone) {
        String key = day.toString();
        if (d.acknowledgedDays.contains(key)) return false;
        if (d.routine.dailyEnabled && (d.routine.day(key) != null
                || d.enabledAt < LifeEngine.at(day.plusDays(1), 0, zone))) return true;
        if (d.planningEnabled) for (LifeData.Plan plan : d.plans) if (plan.day.equals(key)) return true;
        return false;
    }

    static LifeEngine.Due dayReview(LifeData d, LocalDate day, long now, ZoneId zone) {
        if (now < dayReviewReminderAt(day, zone) || !needsDayReview(d, day, zone)) return LifeEngine.NONE;
        return new LifeEngine.Due(LifeEngine.Kind.DAY_REVIEW, "summary:" + day, day.toString(), "");
    }
    public static int percent(java.util.List<RoutineData.Item> items){if(items.isEmpty())return 0;int done=0;for(RoutineData.Item i:items)if(i.done)done++;return Math.round(done*100f/items.size());}

    static List<RoutineData.Item> prioritized(List<RoutineData.Item> items) {
        List<RoutineData.Item> sorted = new ArrayList<>(items);
        sorted.sort(Comparator.comparing(item -> item.quadrant));
        return sorted;
    }

    static final class DailyCompletion {
        int done, total, subtasks;
        int percent() { return total == 0 ? 0 : Math.round(done * 100f / total); }
    }

    static DailyCompletion dailyCompletion(List<RoutineData.Item> items) {
        DailyCompletion completion = new DailyCompletion();
        for (RoutineData.Item item : items) {
            completion.subtasks += item.subtasks.size();
            completion.total += 1 + item.subtasks.size();
            if (item.done) completion.done++;
            for (RoutineData.CheckItem subtask : item.subtasks) if (subtask.done) completion.done++;
        }
        return completion;
    }
    public static String habitResult(RoutineData.Habit h,String week){
        LocalDate start=LocalDate.parse(week);int total=0,logged=0,violations=0;
        for(int i=0;i<7;i++){LocalDate date=start.plusDays(i);Integer n=h.actual.get(date.toString());if(n==null)continue;logged++;total+=n;
            if((h.allowedDays&(1<<(date.getDayOfWeek().getValue()-1)))==0&&n>0)violations++;
            if(h.type==1&&n>h.goal)violations++;}
        if(h.type==0)return "累计 "+total+" / 目标 "+h.goal+" 次；已记录 "+logged+"/7 天";
        if(h.type==2&&total>h.goal)violations++;
        return "已记录 "+logged+"/7 天；已记录部分"+(violations==0?"符合限制":"有 "+violations+" 处超限")+(h.type==2?"；累计 "+total+"/"+h.goal+" 次":"");
    }
    private RoutineEngine(){}
}
