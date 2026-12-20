package ru.familynet.tv;

import java.util.ArrayList;
import java.util.List;

public final class MediaKeyProbeTest {
    private static void check(boolean yes) {if(!yes) throw new AssertionError();}
    public static void main(String[] args) {
        List<Runnable> jobs=new ArrayList<>();
        List<Long> delays=new ArrayList<>();
        List<Boolean> sent=new ArrayList<>();
        List<String> reports=new ArrayList<>();
        MediaKeyProbe.Plan plan=new MediaKeyProbe.Plan((r,ms)->{jobs.add(r); delays.add(ms);},()->"01:02:03");
        String initial=plan.start("Player",sent::add,reports::add);
        check(initial.contains("Player") && initial.contains("01:02:03"));
        check(delays.get(0)==15000 && sent.isEmpty());
        check(plan.start("Other",sent::add,reports::add).contains("уже") && jobs.size()==1);
        plan.cancel(); jobs.remove(0).run();
        check(sent.isEmpty() && reports.isEmpty());
        plan.start("Player",sent::add,reports::add);
        jobs.remove(0).run();
        check(sent.size()==1 && sent.get(0) && delays.get(2)==3000);
        plan.cancel(); jobs.remove(0).run();
        check(sent.size()==1 && reports.isEmpty());
        sent.clear();
        plan.start("Player",sent::add,reports::add);
        jobs.remove(0).run(); jobs.remove(0).run();
        check(sent.size()==2 && sent.get(0) && !sent.get(1));
        check(reports.size()==1 && reports.get(0).contains("Проверьте реакцию плеера"));
        plan.start("Player",p->{throw new SecurityException();},reports::add);
        jobs.remove(0).run();
        check(jobs.isEmpty() && reports.get(1).contains("не отправлено"));
    }
}
