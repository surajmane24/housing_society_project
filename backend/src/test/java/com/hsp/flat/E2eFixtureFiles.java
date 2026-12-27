package com.hsp.flat;

import static com.hsp.flat.ImportFiles.file;
import static com.hsp.flat.ImportFiles.flat;
import static com.hsp.flat.ImportFiles.resident;
import static com.hsp.flat.ImportFiles.rows;

import com.hsp.flat.service.FlatSheets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * Writes the files of the browser test {@code web/e2e/import.spec.ts} (invented data). It does nothing unless run with
 * {@code -Dhsp.writeE2eFixtures=true}: {@code mvn -o test -Dtest=E2eFixtureFiles -Dhsp.writeE2eFixtures=true}.
 */
class E2eFixtureFiles {

    @Test
    void writeFixtures() throws Exception {
        Assumptions.assumeTrue(Boolean.getBoolean("hsp.writeE2eFixtures"));
        Path dir = Path.of("..", "web", "e2e", "fixtures");
        Files.createDirectories(dir);
        Files.write(dir.resolve("flats-ok.xlsx"), file(
                rows(flat("E", "Emerald", "101", 1, "2BHK", "Residential", 850.5, "SC-101", "Y"), flat("E", null, "102", 1, "3BHK", "Residential", 1100, null, "N")),
                rows(resident("E", "101", "Owner", null, "Meera Joshi", "9000000301", "Y", "01-04-2020"), resident("E", "102", "Owner", null, "Kiran Rao", "9000000302", "Y", "15-08-2019"),
                        resident("E", "102", "Tenant", null, "Sunil Das", "9000000303", "Y", "01-02-2024"),
                        resident("E", "101", "Family of owner", "Spouse", "Anita Joshi", "9000000304", "N", null))));
        Files.write(dir.resolve("flats-errors.xlsx"), file(
                rows(flat("E", "Emerald", "101", 1, "2BHK", "Residential", 850.5, "SC-101", "Y"), flat("E", null, "102", 1, "Castle", "Residential", 1100, null, "N")),
                rows(resident("E", "101", "Owner", null, "=cmd|' /C calc'!A0", "9000000301", "Y", "01-04-2020"), resident("E", "102", "Owner", null, "Kiran Rao", "12345", "Y", "15-08-2019"))));
        // F-025 AC-6.4: new people without an address or with a wrong one
        List<Object> none = new ArrayList<>(resident("E", "101", "Owner", null, "Meera Joshi", "9000000301", "Y", "01-04-2020"));
        none.set(FlatSheets.R_EMAIL, null);
        List<Object> wrong = new ArrayList<>(resident("E", "102", "Owner", null, "Kiran Rao", "9000000302", "Y", "15-08-2019"));
        wrong.set(FlatSheets.R_EMAIL, "kiran(at)example.in");
        Files.write(dir.resolve("flats-no-address.xlsx"), file(
                rows(flat("E", "Emerald", "101", 1, "2BHK", "Residential", 850.5, "SC-101", "Y"), flat("E", null, "102", 1, "3BHK", "Residential", 1100, null, "N")),
                rows(none, wrong)));
    }
}
