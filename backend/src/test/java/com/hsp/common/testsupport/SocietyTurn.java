package com.hsp.common.testsupport;

import static org.assertj.core.api.Assertions.assertThat;

/** For tests that send more changes of one society at the same moment than may wait for its lock (B-120): they press again, as a person does. */
public final class SocietyTurn {

    private SocietyTurn() {}

    /** B-120 (design 16.1, bound 4): at most three requests of a society wait for each other; whoever is refused presses again. */
    public static int untilItsTurn(java.util.concurrent.Callable<org.springframework.mock.web.MockHttpServletResponse> press) throws Exception {
        for (int i = 0; ; i++) {
            var answer = press.call();
            if (answer.getStatus() != 429 || !answer.getContentAsString().contains("\"society-busy\"")) {
                return answer.getStatus();
            }
            assertThat(i).as("refused again and again").isLessThan(500);
            Thread.sleep(20);
        }
    }
}
