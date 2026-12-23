package com.hsp.common.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** F-007 design 2.2: no feature can ask for more than the hard limits of ADR-017. */
class FilePolicyTest {

    @Test
    void theLimitsOfABillPhotoAreTheStart() {
        FilePolicy p = FilePolicy.of("EXPENSE_BILL").kinds(FileKind.PDF).build();
        assertThat(p).isEqualTo(new FilePolicy("EXPENSE_BILL", java.util.Set.of(FileKind.PDF), 5_242_880, 5, 50_000_000, 2000, 20));
    }

    static Stream<UnaryOperator<FilePolicy.Builder>> tooMuch() {
        return Stream.of(b -> b.maxBytes(10 * 1024 * 1024 + 1), b -> b.maxBytes(0), b -> b.maxPerOwner(21), b -> b.maxPerOwner(0),
                b -> b.maxPixels(50_000_001), b -> b.maxSide(4001), b -> b.maxPendingPerUploader(0), b -> b.kinds());
    }

    @ParameterizedTest
    @MethodSource("tooMuch")
    void hardLimits(UnaryOperator<FilePolicy.Builder> change) {
        FilePolicy.Builder b = FilePolicy.of("EXPENSE_BILL").kinds(FileKind.PDF);
        assertThatIllegalArgumentException().isThrownBy(() -> change.apply(b).build());
    }

    @Test
    void aPurposeIsAConstantNotAPath() {
        for (String bad : new String[] {null, "", "ab", "expense", "A/B", "../X", "EXPENSE BILL", "A".repeat(31)}) {
            assertThatIllegalArgumentException().isThrownBy(() -> FilePolicy.of(bad).kinds(FileKind.PDF).build());
            assertThatIllegalArgumentException().isThrownBy(() -> OwnerRef.of(bad, java.util.UUID.randomUUID()));
        }
    }
}
