package com.tacz_caliber_ammo.core.reload;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/** A read-only partition of the active RLE sequence. TaCZ counts the chamber separately. */
public record UnloadPlan(List<Round> returned, List<Round> remaining, boolean clearBarrel) {
    public UnloadPlan {
        returned = List.copyOf(returned);
        remaining = List.copyOf(remaining);
    }

    /** Take from the same end as popNextRound. Split only at the requested boundary. */
    public static UnloadPlan split(List<Round> sequence, int current, int magazine, boolean chambered,
            ResourceLocation barrel, ResourceLocation fallback) {
        if (magazine < 0 || magazine > current) {
            throw new IllegalArgumentException("Invalid magazine quantity");
        }
        var removed = new ArrayList<Round>();
        var kept = new ArrayList<Round>();
        int available = current;
        int needed = magazine;
        for (Round segment : sequence) {
            if (available == 0) break;
            int used = Math.min(available, segment.count());
            if (used <= 0 || segment.ammoId() == null) continue;
            int take = Math.min(needed, used);
            if (take > 0) removed.add(new Round(segment.ammoId(), take));
            if (used > take) kept.add(new Round(segment.ammoId(), used - take));
            needed -= take;
            available -= used;
        }
        // Old saves or externally loaded rounds can have no entry in the tracked tail.
        if (needed > 0) removed.add(new Round(fallback, needed));
        if (available > needed) kept.add(new Round(fallback, available - needed));
        if (chambered) removed.add(new Round(barrel != null ? barrel : fallback, 1));
        return new UnloadPlan(removed, kept, chambered);
    }
}
