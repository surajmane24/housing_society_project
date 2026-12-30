package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.testsupport.AnswerTypes;
import com.hsp.complaint.controller.ComplaintController;
import com.hsp.complaint.controller.MyComplaintController;
import com.hsp.complaint.dto.ResidentActions;
import com.hsp.complaint.dto.ResidentComplaintListItem;
import com.hsp.complaint.dto.ResidentComplaintView;
import com.hsp.complaint.dto.ResidentEntry;
import com.hsp.complaint.dto.ResidentPhoto;
import com.hsp.complaint.dto.ResidentRating;
import com.hsp.complaint.entity.EntryAudience;
import com.hsp.complaint.entity.EntryKind;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * AC-4.4: what the server sends to a raiser, field by field. A new field fails here until somebody has decided that a resident may see it. The type of an
 * answer is fixed by its address (design R-5, 5.5).
 */
class ResidentViewShapeTest {

    private static final Map<Class<?>, List<String>> FIELDS = Map.of(
            ResidentComplaintListItem.class, List.of("id", "number", "category", "title", "about", "flatLabel", "place", "status", "closedHow", "raisedAt", "lastUpdateAt"),
            ResidentComplaintView.class, List.of("id", "number", "category", "about", "flatId", "flatLabel", "place", "placeRemovedAt", "title", "titleRemovedAt", "description", "descriptionRemovedAt", "status",
                    "closedHow", "closedAt", "raisedAt", "lastUpdateAt", "statusVersion", "reopenedTimes", "confirmUntil", "photos", "timeline", "rating", "actions"),
            ResidentEntry.class, List.of("id", "kind", "at", "by", "text", "textRemovedAt", "photos"),
            ResidentPhoto.class, List.of("id", "place", "kind", "width", "height", "state", "mine"),
            ResidentRating.class, List.of("stars", "text", "textRemovedAt", "ratedAt"),
            ResidentActions.class, List.of("comment", "confirm", "notSolved", "withdraw", "rate"));

    @Test
    void exactlyTheseFields() {
        FIELDS.forEach((type, fields) -> assertThat(Arrays.stream(type.getRecordComponents()).map(RecordComponent::getName)).as(type.getSimpleName()).containsExactlyElementsOf(fields));
    }

    @Test
    void everyAnswerOfTheResidentAddressesIsAResidentType() {
        Set<Class<?>> found = AnswerTypes.answersOf(MyComplaintController.class);
        assertThat(found).isNotEmpty();
        assertThat(AnswerTypes.recordsBehind(found)).allSatisfy(t -> assertThat(FIELDS).as("a type that is not pinned above").containsKey(t));
        assertThat(AnswerTypes.recordsBehind(AnswerTypes.answersOf(ComplaintController.class))).as("the walk sees through lists and pages").anyMatch(t -> t.getSimpleName().equals("HandlerEntry"));
        assertThat(AnswerTypes.answersOf(ComplaintController.class)).allSatisfy(t -> assertThat(t.getSimpleName()).startsWith("Handler"));
    }

    /** The kinds a raiser reads are exactly those that are for everybody. */
    @Test
    void theKindsOfTheRaiserAreThePublicOnes() {
        assertThat(Arrays.stream(ResidentEntry.Kind.values()).map(Enum::name))
                .containsExactlyInAnyOrderElementsOf(Arrays.stream(EntryKind.values()).filter(k -> k.audience() == EntryAudience.ALL).map(Enum::name).toList());
    }
}
