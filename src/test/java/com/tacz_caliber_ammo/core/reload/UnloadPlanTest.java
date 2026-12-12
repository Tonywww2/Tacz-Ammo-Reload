package com.tacz_caliber_ammo.core.reload;

import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class UnloadPlanTest {
    private static final ResourceLocation A = ResourceLocation.tryParse("test:a");
    private static final ResourceLocation B = ResourceLocation.tryParse("test:b");
    private static final ResourceLocation C = ResourceLocation.tryParse("test:c");
    private static final List<Round> MIXED = List.of(new Round(A, 3), new Round(B, 2), new Round(A, 1));

    @Test void everyPartialBoundaryConservesVariantsAndOrder() {
        var all = expand(MIXED);
        for (int count = 0; count <= all.size(); count++) {
            for (boolean chamber : List.of(false, true)) {
                var result = UnloadPlan.split(MIXED, 6, count, chamber, C, B);
                var returned = expand(result.returned());
                assertEquals(count + (chamber ? 1 : 0), returned.size());
                assertEquals(all.subList(0, count), returned.subList(0, count));
                assertEquals(all.subList(count, all.size()), expand(result.remaining()));
                assertEquals(chamber, result.clearBarrel());
                if (chamber) assertEquals(C, returned.get(count));
            }
        }
    }

    @Test void clampStaleTailAndFillOnlyUntrackedRounds() {
        var shortGun = UnloadPlan.split(MIXED, 4, 4, false, C, B);
        assertEquals(List.of(A, A, A, B), expand(shortGun.returned()));
        assertTrue(shortGun.remaining().isEmpty());
        var longer = UnloadPlan.split(MIXED, 9, 7, true, null, B);
        assertEquals(List.of(A, A, A, B, B, A, B, B), expand(longer.returned()));
        assertEquals(List.of(B, B), expand(longer.remaining()));
    }

    @Test void chamberDoesNotCountAgainstMagazine() {
        var chamber = UnloadPlan.split(List.of(), 0, 0, true, C, A);
        assertEquals(List.of(new Round(C, 1)), chamber.returned());
        assertTrue(chamber.remaining().isEmpty());
        var empty = UnloadPlan.split(chamber.remaining(), 0, 0, false, null, A);
        assertTrue(empty.returned().isEmpty());
    }

    @Test void repeatedRequestsNeverReturnTheSameRoundTwice() {
        var first = UnloadPlan.split(MIXED, 6, 2, false, C, B);
        var second = UnloadPlan.split(first.remaining(), 4, 2, true, C, B);
        var last = UnloadPlan.split(second.remaining(), 2, 2, false, null, B);
        assertEquals(List.of(A, A), expand(first.returned()));
        assertEquals(List.of(A, B, C), expand(second.returned()));
        assertEquals(List.of(B, A), expand(last.returned()));
        assertTrue(last.remaining().isEmpty());
    }

    @Test void chamberOnlyLeavesMixedMagazineUntouched() {
        var plan = UnloadPlan.split(MIXED, 6, 0, true, C, A);
        assertEquals(List.of(new Round(C, 1)), plan.returned());
        assertEquals(MIXED, plan.remaining());
        assertTrue(plan.clearBarrel());
    }

    @Test void fallbackOnlyFillsMissingEntries() {
        var plan = UnloadPlan.split(List.of(), 3, 1, true, C, A);
        assertEquals(List.of(A, C), expand(plan.returned()));
        assertEquals(List.of(A, A), expand(plan.remaining()));
    }

    @Test void rejectInvalidCountsAndAvoidSummingCorruptRuns() {
        assertThrows(IllegalArgumentException.class, () -> UnloadPlan.split(MIXED, 3, 4, false, null, B));
        var corrupt = List.of(new Round(B, Integer.MAX_VALUE), new Round(A, Integer.MAX_VALUE));
        assertEquals(List.of(B, B), expand(UnloadPlan.split(corrupt, 2, 2, false, null, A).returned()));
    }

    private static List<ResourceLocation> expand(List<Round> segments) {
        return segments.stream().flatMap(r -> IntStream.range(0, r.count()).mapToObj(i -> r.ammoId())).toList();
    }
}
