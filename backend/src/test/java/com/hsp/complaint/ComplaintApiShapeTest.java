package com.hsp.complaint;

import static java.util.Map.entry;
import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.testsupport.AnswerTypes;
import com.hsp.complaint.controller.ComplaintController;
import com.hsp.complaint.controller.ComplaintPhotoController;
import com.hsp.complaint.controller.MyComplaintController;
import com.hsp.complaint.dto.UploadedComplaintPhoto;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

/** AC-6.6, AC-6.10, BR-9: what no address of complaints offers. */
class ComplaintApiShapeTest {

    @Test
    void noAnswerHasAMobileNumberOrAnEmailAddress() {
        Set<Class<?>> answers = new LinkedHashSet<>(AnswerTypes.answersOf(MyComplaintController.class));
        answers.addAll(AnswerTypes.answersOf(ComplaintController.class));
        answers.addAll(AnswerTypes.answersOf(ComplaintPhotoController.class));
        Set<Class<?>> types = AnswerTypes.recordsBehind(answers);
        assertThat(types).hasSizeGreaterThanOrEqualTo(14);
        for (Class<?> type : types) {
            assertThat(type.getPackageName()).as("a type of another module may hold anything: " + type).isEqualTo("com.hsp.complaint.dto");
            assertThat(Arrays.stream(type.getRecordComponents()).map(c -> c.getName().toLowerCase(Locale.ROOT))).as(type.getSimpleName())
                    .noneMatch(n -> n.contains("mobile") || n.contains("phone") || n.contains("mail") || n.contains("contact"));
        }
    }

    /** Design 0.7, trap 16: the raiser sends the number that only his own news move, a handler the one that every step moves; never both, never the other one. */
    @Test
    void twoNumbersForTwoFamilies() {
        Map<String, String> found = new TreeMap<>();
        for (Class<?> controller : List.of(MyComplaintController.class, ComplaintController.class)) {
            for (Method endpoint : AnswerTypes.endpoints(controller)) {
                for (Parameter p : endpoint.getParameters()) {
                    if (p.isAnnotationPresent(RequestBody.class)) {
                        found.put(endpoint.getName(), Arrays.stream(p.getType().getRecordComponents()).map(RecordComponent::getName).filter(n -> n.toLowerCase(Locale.ROOT).contains("version"))
                                .collect(Collectors.joining(",")));
                    }
                }
            }
        }
        assertThat(found).containsExactlyInAnyOrderEntriesOf(Map.ofEntries(entry("confirm", "statusVersion"), entry("notSolved", "statusVersion"), entry("withdraw", "statusVersion"),
                entry("assign", "stateVersion"), entry("giveWorkTo", "stateVersion"), entry("start", "stateVersion"), entry("resolve", "stateVersion"), entry("reopen", "stateVersion"),
                entry("changeCategory", "stateVersion"), entry("raise", ""), entry("rate", ""), entry("comment", ""), entry("noteOrReply", ""), entry("remove", "")));
    }

    /** The photos share one controller, so the permission belongs to the address: each family its own, the upload both. An answer is the bytes or an own upload, never a view. */
    @Test
    void thePermissionOfEachPhotoAddress() {
        Map<String, String> found = new TreeMap<>();
        for (Method endpoint : AnswerTypes.endpoints(ComplaintPhotoController.class)) {
            RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(endpoint, RequestMapping.class);
            found.put(mapping.method()[0] + " " + mapping.path()[0], endpoint.getAnnotation(PreAuthorize.class).value());
        }
        String either = "hasAuthority('PROFILE_OWN')"; // everybody with a login; the service asks for one of the two permissions, and the matrix proves it
        assertThat(found).containsExactlyInAnyOrderEntriesOf(Map.of("POST /complaint-photos", either, "DELETE /complaint-photos/{fileId}", either,
                "GET /my-complaints/{id}/photos/{photoId}", "hasAuthority('COMPLAINTS_OWN')",
                "DELETE /my-complaints/{id}/photos/{photoId}", "hasAuthority('COMPLAINTS_OWN')", "GET /complaints/{id}/photos/{photoId}", "hasAuthority('COMPLAINTS_MANAGE')"));
        assertThat(AnswerTypes.answersOf(ComplaintPhotoController.class)).containsExactlyInAnyOrder(byte[].class, UploadedComplaintPhoto.class);
    }

    /** Nothing that was written is changed later, and there is no export. */
    @Test
    void noExportAndNoChangeOfAnEntry() {
        for (Class<?> controller : List.of(MyComplaintController.class, ComplaintController.class)) {
            for (var endpoint : AnswerTypes.endpoints(controller)) {
                RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(endpoint, RequestMapping.class);
                String line = Arrays.toString(mapping.method()) + " " + Arrays.toString(mapping.path());
                assertThat(line).doesNotContainIgnoringCase("export").doesNotContainIgnoringCase("print");
                assertThat(line.contains("entries") && (line.contains("PUT") || line.contains("PATCH") || line.contains("DELETE"))).as(line).isFalse();
                String permission = controller == MyComplaintController.class ? "COMPLAINTS_OWN" : "COMPLAINTS_MANAGE";
                assertThat(endpoint.getAnnotation(PreAuthorize.class).value()).as(line).isEqualTo("hasAuthority('" + permission + "')");
            }
        }
    }
}
