package com.hsp.common.text;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Constructor;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/**
 * B-055 (AC-B055.1): every form that carries a reason of a person is known and follows the one rule. A new form with a reason fails here until it
 * uses {@link ReasonText}, or its service {@link ReasonRules}, and is written into one of the two lists.
 */
class ReasonFieldsTest {

    private static final List<String> WITH_THE_ANNOTATION = List.of("CancelBillRequest", "CancelChargeRequest", "CancelMonthRequest", "PaymentReverseRequest", "WaiveLateFeeRequest");
    /** The service checks the reason together with something else: 03-dev-notes.md of the fix round, batch 10, names the test of each. */
    private static final List<String> IN_THE_SERVICE = List.of("ComplaintRemovalForm", "ComplaintReopenForm", "ExpenseReasonRequest", "MyComplaintNotSolvedForm", "MyComplaintWithdrawForm",
            "NoticeWithdrawRequest");

    @Test
    void everyFormWithAReasonFollowsTheRule() throws Exception {
        TreeSet<String> annotated = new TreeSet<>();
        TreeSet<String> plain = new TreeSet<>();
        for (Class<?> type : forms()) {
            RecordComponent[] parts = type.getRecordComponents();
            for (int i = 0; i < parts.length; i++) {
                if (parts[i].getType() != String.class || !parts[i].getName().toLowerCase(java.util.Locale.ROOT).endsWith("reason")) {
                    continue;
                }
                if (parts[i].isAnnotationPresent(ReasonText.class)) {
                    annotated.add(type.getSimpleName());
                    assertThat(parts[i].getAccessor().invoke(with(type, parts, i))).as("%s cleans what it carries", type.getSimpleName()).isEqualTo("wrong date");
                } else {
                    plain.add(type.getSimpleName());
                }
            }
        }
        assertThat(annotated).containsExactlyElementsOf(WITH_THE_ANNOTATION);
        assertThat(plain).containsExactlyElementsOf(IN_THE_SERVICE);
    }

    private static List<Class<?>> forms() throws Exception {
        List<Class<?>> out = new ArrayList<>();
        for (String name : List.of("Request", "Form")) {
            for (Resource file : new PathMatchingResourcePatternResolver().getResources("classpath*:com/hsp/**/dto/**/*" + name + ".class")) {
                String path = file.getURL().getPath().replace('\\', '/');
                Class<?> type = Class.forName(path.substring(path.lastIndexOf("com/hsp/"), path.length() - ".class".length()).replace('/', '.'));
                if (type.isRecord()) {
                    out.add(type);
                }
            }
        }
        assertThat(out).as("the forms of the application").hasSizeGreaterThan(30);
        return out;
    }

    private static Object with(Class<?> type, RecordComponent[] parts, int reason) throws Exception {
        Constructor<?> all = type.getDeclaredConstructor(Arrays.stream(parts).map(RecordComponent::getType).toArray(Class<?>[]::new));
        List<Object> values = new ArrayList<>();
        for (int i = 0; i < parts.length; i++) {
            values.add(i == reason ? "\u00a0\u200bwrong date \u3000" : null);
        }
        return all.newInstance(values.toArray());
    }
}
