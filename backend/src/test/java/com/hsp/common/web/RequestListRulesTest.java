package com.hsp.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.billing.dto.HeadFlatsUpdate;
import com.hsp.billing.dto.OneTimeChargeForm;
import com.hsp.billing.dto.OpeningBalancesUpdate;
import com.hsp.expense.dto.ExpenseChange;
import com.hsp.expense.dto.ExpenseForm;
import com.hsp.flat.dto.ConfirmLinksRequest;
import com.hsp.flat.dto.TenancyRequest;
import com.hsp.flat.dto.TransferRequest;
import com.hsp.notification.dto.MyNotificationSettingsUpdate;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedParameterizedType;
import java.lang.reflect.AnnotatedType;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * B-051, F-008 AC-1.12: the build rule for every list in every request body, today's and tomorrow's. See {@link RequestListGuard} for the why.
 * A list has a {@code @Size(max)}; its elements are not marked as required one by one (use {@code @NoNullElements}); and a list that may be
 * longer than {@value RequestListGuard#MAX_WITHOUT_SIZE} has no {@code @Valid} on its elements (the guard checks them).
 */
class RequestListRulesTest {

    private static final List<Class<? extends Annotation>> REQUIRED = List.of(NotNull.class, NotBlank.class, NotEmpty.class);

    /** Every class reachable from the type, and what is wrong with its lists. */
    private static final class Visit {
        final Set<String> classes = new TreeSet<>();
        final List<String> problems = new ArrayList<>();

        void type(Class<?> type) {
            if (type.isArray() || type == Object.class || Collection.class.isAssignableFrom(type) || Map.class.isAssignableFrom(type)) {
                problems.add(type.getSimpleName() + " as a whole body, or inside a list, has no size limit");
                return;
            }
            if (!type.getName().startsWith("com.hsp.") || type.isEnum() || !classes.add(type.getName())) {
                return;
            }
            for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    if (!Modifier.isStatic(f.getModifiers())) {
                        field(type.getSimpleName() + "." + f.getName(), f);
                    }
                }
            }
        }

        private void field(String name, Field f) {
            if (!Collection.class.isAssignableFrom(f.getType()) && !Map.class.isAssignableFrom(f.getType())) {
                if (f.getType().isArray() || f.getType() == Object.class || f.getType().getName().contains("jackson")) {
                    problems.add(name + ": use a List with @Size(max)");
                } else {
                    type(f.getType());
                }
                return;
            }
            Size size = f.getAnnotation(Size.class);
            if (size == null || size.max() == Integer.MAX_VALUE) {
                problems.add(name + ": no @Size(max)");
            }
            if (!(f.getAnnotatedType() instanceof AnnotatedParameterizedType typed)) {
                problems.add(name + ": say what is in the list");
                return;
            }
            for (AnnotatedType element : typed.getAnnotatedActualTypeArguments()) {
                for (Class<? extends Annotation> mark : REQUIRED) {
                    if (element.isAnnotationPresent(mark)) {
                        problems.add(name + ": @" + mark.getSimpleName() + " on the elements, use @NoNullElements on the list");
                    }
                }
                if (element.isAnnotationPresent(Valid.class) && size != null && size.max() > RequestListGuard.MAX_WITHOUT_SIZE) {
                    problems.add(name + ": @Valid on the elements of a large list, RequestListGuard checks them");
                }
                type(element.getType() instanceof Class<?> c ? c : Object.class);
            }
        }
    }

    private static Visit everyRequest() throws ClassNotFoundException {
        var scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(Controller.class)); // also @RestController
        Visit visit = new Visit();
        for (var bean : scanner.findCandidateComponents("com.hsp")) {
            for (Method m : Class.forName(bean.getBeanClassName()).getDeclaredMethods()) {
                for (Parameter p : m.getParameters()) {
                    if (p.isAnnotationPresent(RequestBody.class)) {
                        visit.type(p.getType());
                    }
                }
            }
        }
        return visit;
    }

    @Test
    void everyListOfEveryRequestKeepsTheRules() throws ClassNotFoundException {
        Visit visit = everyRequest();
        System.out.println("RequestListRulesTest checked " + visit.classes.size() + " classes: " + visit.classes);
        assertThat(visit.problems).isEmpty();
        assertThat(visit.classes).as("the scan finds the requests").hasSizeGreaterThan(50)
                .contains(names(OneTimeChargeForm.class, MyNotificationSettingsUpdate.class, HeadFlatsUpdate.class, ConfirmLinksRequest.class, TransferRequest.class,
                        TenancyRequest.class, OpeningBalancesUpdate.class, ExpenseForm.class, ExpenseChange.class));
    }

    private static String[] names(Class<?>... types) {
        return java.util.Arrays.stream(types).map(Class::getName).toArray(String[]::new);
    }

    // ---- the rule itself finds each mistake

    record NoSize(List<UUID> ids) {}

    record OnlyMin(@Size(min = 1) List<UUID> ids) {}

    record RequiredElements(@Size(max = 5) List<@NotNull UUID> ids, @Size(max = 5) Set<@NotBlank String> texts) {}

    record LargeAndValid(@Size(max = 201) List<@Valid NoSize> rows) {}

    record ListInAList(@Size(max = 5) List<List<UUID>> ids) {}

    record Hidden(NoSize inner) {}

    record AnArray(UUID[] ids) {}

    record Good(@Size(max = 200) List<@Valid Row> rows, @Size(max = 5000) List<Row> many) {
        record Row(UUID id) {}
    }

    private static List<String> problems(Class<?> type) {
        Visit v = new Visit();
        v.type(type);
        return v.problems;
    }

    @Test
    void theRuleFindsEveryMistake() {
        assertThat(problems(NoSize.class)).containsExactly("NoSize.ids: no @Size(max)");
        assertThat(problems(OnlyMin.class)).containsExactly("OnlyMin.ids: no @Size(max)");
        assertThat(problems(RequiredElements.class)).hasSize(2).allMatch(p -> p.contains("use @NoNullElements"));
        assertThat(problems(LargeAndValid.class)).hasSize(2).first().asString().contains("@Valid on the elements of a large list");
        assertThat(problems(ListInAList.class)).hasSize(1);
        assertThat(problems(Hidden.class)).hasSize(1);
        assertThat(problems(AnArray.class)).hasSize(1);
        assertThat(problems(UUID[].class)).hasSize(1);
        assertThat(problems(List.class)).hasSize(1);
        assertThat(problems(Good.class)).isEmpty();
    }
}
