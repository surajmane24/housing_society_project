package com.hsp.common.testsupport;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.Callable;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * For tests that send more at the same moment than has a place (B-107, B-120): more changes of one society than may wait for its lock, or more files of one
 * person than may run. Whoever is refused for a moment presses again, as a person does. Only these two answers are pressed again; the test expects every other.
 */
public final class PressAgain {

    private static final List<String> FOR_A_MOMENT = List.of("\"society-busy\"", "\"file-transfers\"");

    private PressAgain() {}

    /** The status of the first answer that is not "wait a moment". */
    public static int status(Callable<MockHttpServletResponse> press) throws Exception {
        return answer(press).getStatus();
    }

    /** The same, with the whole answer. */
    public static MockHttpServletResponse answer(Callable<MockHttpServletResponse> press) throws Exception {
        for (int i = 0; ; i++) {
            var answer = press.call();
            String body = answer.getStatus() == 429 ? answer.getContentAsString() : "";
            if (FOR_A_MOMENT.stream().noneMatch(body::contains)) {
                return answer;
            }
            assertThat(i).as("refused again and again").isLessThan(500);
            Thread.sleep(20);
        }
    }
}
