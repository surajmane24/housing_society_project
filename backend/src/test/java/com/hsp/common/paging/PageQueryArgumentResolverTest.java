package com.hsp.common.paging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.ValidationFailedException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.core.MethodParameter;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.ServletWebRequest;

/** B-054, F-009 AC-1.6, AC-1.8: page x size is the number of rows that are skipped, and it must fit into an int. */
class PageQueryArgumentResolverTest {

    @SuppressWarnings("unused")
    private static void list(PageQuery page) {}

    private static PageQuery resolve(String page, String size) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setParameter("page", page);
        if (size != null) {
            request.setParameter("size", size);
        }
        MethodParameter parameter = new MethodParameter(PageQueryArgumentResolverTest.class.getDeclaredMethod("list", PageQuery.class), 0);
        return (PageQuery) new PageQueryArgumentResolver().resolveArgument(parameter, null, new ServletWebRequest(request), null);
    }

    @ParameterizedTest
    @CsvSource({"2147483647,1", "1073741823,2", "21474836,100", "107374182,20", "107374182,", "0,100"})
    void atOrBelowTheLimitIsAccepted(int page, String size) throws Exception {
        PageQuery q = resolve(String.valueOf(page), size);
        assertThat(q.page()).isEqualTo(page);
        assertThat(q.toPageable().getOffset()).isLessThanOrEqualTo(Integer.MAX_VALUE);
    }

    @ParameterizedTest
    @CsvSource({"2147483647,100", "2147483647,2", "1073741824,2", "21474837,100", "107374183,20", "107374183,", "2147483647,"})
    void aboveTheLimitIsAnErrorAtPage(String page, String size) {
        assertThatThrownBy(() -> resolve(page, size)).isInstanceOfSatisfying(ValidationFailedException.class,
                e -> assertThat(e.violations()).containsExactly(new FieldViolation("page", "validation.page.max")));
    }

    /** One message for one mistake: a wrong size, a negative page or a number that is no int does not also get this message. */
    @Test
    void otherMistakesKeepTheirOwnMessage() {
        for (String[] c : new String[][] {{"-1", "100", "validation.page.min"}, {"2147483648", "100", "validation.invalid"}, {"-2147483648", "100", "validation.page.min"},
                {"1", "0", "validation.size.range"}, {"2147483647", "-100", "validation.size.range"}}) {
            assertThatThrownBy(() -> resolve(c[0], c[1])).isInstanceOfSatisfying(ValidationFailedException.class,
                    e -> assertThat(e.violations()).extracting(FieldViolation::messageKey).containsExactly(c[2]));
        }
    }
}
