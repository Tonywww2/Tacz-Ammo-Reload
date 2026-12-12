package com.tacz_caliber_ammo;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The dependency rules of ARCHITECTURE.md section 2 on this repository's {@code src/main/java}. The rules
 * themselves are in {@link ArchitectureCheck}, the layer table in {@code src/test/resources/architecture/layers.txt},
 * the known violations in {@code src/test/resources/architecture/baseline.txt}. This test only reads those files.
 */
class ArchitectureTest {
    private static ArchitectureCheck.Result result;
    private static List<String> baseline;

    @BeforeAll
    static void scan() {
        Path root = ArchitectureCheck.findRoot(Path.of(""));
        ArchitectureCheck.Layers layers = ArchitectureCheck.Layers.parse(ArchitectureCheck.readLines(root.resolve(ArchitectureCheck.LAYERS_FILE)));
        result = ArchitectureCheck.run(root, ArchitectureCheck.moves(root), layers);
        baseline = ArchitectureCheck.baselineLines(ArchitectureCheck.readLines(root.resolve(ArchitectureCheck.BASELINE_FILE)));
        System.out.print(ArchitectureCheck.report(result, layers));
    }

    private static void assertNone(List<String> failures, String what) {
        assertTrue(failures.isEmpty(), failures.size() + " " + what + ":\n" + String.join("\n", failures));
    }

    /** R1 and R3: no violation beyond the baseline, and no baseline line that has been fixed. */
    @Test
    void dependenciesStayWithinTheBaseline() {
        assertNone(ArchitectureCheck.compare(result, baseline), "dependency rule failures");
    }

    /** R2: only the outer layer uses the entry wiring (TaczCaliberAmmo, ModEntrypoint); no baseline. */
    @Test
    void entryWiringOnlyFromTheOuterLayer() {
        assertNone(result.errors.stream().filter(error -> error.startsWith("R2")).toList(), "uses of the entry wiring below the outer layer");
    }

    /** R4: no Stonecutter condition and no loader- or version-specific name outside platform (CONVENTIONS.md). */
    @Test
    void versionCodeOnlyInPlatform() {
        assertNone(result.errors.stream().filter(error -> error.startsWith("R4")).toList(), "version-specific lines outside platform");
    }

    /** R5: data generation (data packages) is used only by data generation and the content catalogue's generator table; no baseline. */
    @Test
    void dataGenerationOnlyFromItselfAndTheCatalogue() {
        assertNone(result.errors.stream().filter(error -> error.startsWith("R5")).toList(), "uses of data generation outside it");
    }

    /**
     * Every package line matches its folder, no class is declared twice, every package has a module in the layer table, and
     * every allowance and data-wiring class of the layer table is used.
     */
    @Test
    void sourceLayout() {
        assertNone(result.errors.stream().filter(error -> !error.startsWith("R2") && !error.startsWith("R4") && !error.startsWith("R5")).toList(),
            "layout problems");
    }
}
