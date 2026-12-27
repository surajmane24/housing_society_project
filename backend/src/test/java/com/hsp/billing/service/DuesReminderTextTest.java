package com.hsp.billing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.NotificationTypeDefinition;
import com.hsp.notification.api.Value;
import com.hsp.notification.config.F010NotificationTypes;
import com.hsp.notification.service.NotificationCatalogue;
import com.hsp.notification.template.TemplateCatalogue;
import com.hsp.notification.template.TemplateRenderer;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * F-010 D-4: the text HSP sends as a dues reminder is exactly the copy-and-share text of F-005 US-17. Both this test and
 * {@code packages/shared/format/reminderText.test.ts} reproduce {@code test-fixtures/reminder-text.json} (5 cases x 3 languages). The
 * text goes through the real Templates and renderer (the same path as the Notifications).
 */
class DuesReminderTextTest {

    private static final BillingNotificationTypes MONEY = new BillingNotificationTypes();
    private static final F010NotificationTypes F010 = new F010NotificationTypes();

    static DuesReminderText text() {
        NotificationTypeDefinition reminder = MONEY.duesReminderType();
        NotificationCatalogue catalogue = new NotificationCatalogue(List.of(reminder), List.of(MONEY.billsPaymentsCategory(), F010.accountCategory(), F010.committeeAlertsCategory()));
        TemplateRenderer renderer = new TemplateRenderer(new TemplateCatalogue(catalogue, List.of("notifications"), List.of("en", "hi", "mr"), List.of()));
        NotificationService notifications = mock(NotificationService.class);
        when(notifications.previewText(anyString(), anyString(), any())).thenAnswer(inv -> {
            @SuppressWarnings("unchecked")
            Map<String, Value> values = inv.getArgument(2);
            return renderer.render(reminder, inv.getArgument(1), values).inAppBody();
        });
        return new DuesReminderText(notifications);
    }

    static Stream<Arguments> cases() throws Exception {
        JsonNode root = JsonMapper.builder().build().readTree(Files.readString(Path.of("../packages/shared/test-fixtures/reminder-text.json")));
        List<Arguments> out = new ArrayList<>();
        for (JsonNode c : root.get("cases")) {
            for (String language : List.of("en", "hi", "mr")) {
                out.add(Arguments.of(c.get("name").asString(), language, c.get("account"), c.get("expected").get(language).asString()));
            }
        }
        return out.stream();
    }

    private static String field(JsonNode account, String name) {
        JsonNode n = account.get(name);
        return n == null || n.isNull() ? null : n.asString();
    }

    @ParameterizedTest(name = "{0} in {1}")
    @MethodSource("cases")
    void reproducesTheSharedFixture(String name, String language, JsonNode account, String expected) {
        String date = field(account, "oldestDueDate");
        String text = text().build(language, field(account, "societyName"), field(account, "flatLabel"), new BigDecimal(field(account, "totalDues")),
                new BigDecimal(field(account, "overdueAmount")), date == null ? null : LocalDate.parse(date));
        assertThat(text).isEqualTo(expected);
    }
}
