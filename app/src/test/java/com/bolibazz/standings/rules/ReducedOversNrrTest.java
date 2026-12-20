package com.bolibazz.standings.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.scoring.rules.OfficialMatchResult;
import java.util.UUID;
import org.testng.annotations.Test;

/** AC-INT-01 (BR-MAT-06, BR-STD-04): with 5 overs reduced to 4, an innings closing early counts as 4.0 overs. */
public class ReducedOversNrrTest {

    @Test
    public void AC_INT_01_reducedOvers_allOutInningsCountsAsFullReducedQuota() {
        // Overs allotted is the reduced 4 for both sides; team A is all out after only 2.3 overs (15 balls).
        OfficialMatchResult r = new OfficialMatchResult(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                null, "NORMAL", false, 30, 15, true, 4, 40, 20, false, 4);

        assertThat(r.nrrBalls(true)).isEqualTo(24.0);  // 4.0 overs, not 2.3
        assertThat(r.nrrBalls(false)).isEqualTo(20.0); // chase not all out: balls actually faced
    }
}
