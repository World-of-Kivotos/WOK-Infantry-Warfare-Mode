package com.wok.commandersupport.cluster;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class ClusterFirePlanTest {
    @Test void continuousRainHasBoundedPerTickWork() {
        var plan=ClusterFirePlan.bomblets(new UUID(1,2),0,0);
        assertEquals(180,plan.size());
        Map<Integer,Integer> impacts=new HashMap<>();
        for(var p:plan) {
            assertEquals(20,(p.impactStep()-p.releaseStep())*ClusterBomb.STEP_INTERVAL_TICKS);
            impacts.merge(p.impactStep(),1,Integer::sum);
        }
        assertEquals(45,impacts.size());
        assertTrue(impacts.values().stream().allMatch(n->n<=4));
        int duration=(Collections.max(impacts.keySet())-Collections.min(impacts.keySet()))*ClusterBomb.STEP_INTERVAL_TICKS;
        assertTrue(duration>=80 && duration<=100,"4-5 second rain");
        assertTrue(ClusterBomb.STEP_COUNT<=64);
        assertTrue(ClusterBomb.STEP_COUNT>Collections.max(impacts.keySet()));
    }
    @Test void coverageReachesTheEdgeWithoutRandomLargeHoles() {
        for(int seed=0;seed<40;seed++) {
            var plan=ClusterFirePlan.bomblets(new UUID(seed,seed*93L+1),0,0);
            long outer=plan.stream().filter(p->Math.hypot(p.x(),p.z())>=40).count();
            assertEquals(90,outer,"half the impacts must reach the outer 40-60 annulus");
            int inside=0,hit=0;
            for(int x=-55;x<=55;x+=3) for(int z=-55;z<=55;z+=3) {
                if(Math.hypot(x,z)>55) continue;
                inside++; final int px=x,pz=z;
                if(plan.stream().anyMatch(p->Math.hypot(p.x()-px,p.z()-pz)<7)) hit++;
            }
            assertTrue((double)hit/inside>.98,"seed "+seed+" covered "+hit+"/"+inside);
            assertTrue(plan.stream().allMatch(p->Math.hypot(p.x(),p.z())<60));
        }
    }
    @Test void deterministicButNotIdenticalBetweenCalls() {
        UUID id=new UUID(3,4);
        assertEquals(ClusterFirePlan.bomblets(id,100,-200),ClusterFirePlan.bomblets(id,100,-200));
        assertNotEquals(ClusterFirePlan.bomblets(id,0,0),ClusterFirePlan.bomblets(new UUID(4,3),0,0));
        assertThrows(IllegalArgumentException.class,()->ClusterFirePlan.wave(id,Double.NaN,0,0));
        assertThrows(IllegalArgumentException.class,()->ClusterFirePlan.wave(id,0,0,45));
        assertEquals(318,ClusterFirePlan.releaseY(300,-64,320));
        assertEquals(64.25,ClusterFirePlan.impactY(64,-64,320));
    }
}
