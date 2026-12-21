package com.hsp.notification.service;

import com.hsp.common.security.Role;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Value;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * The stored form of a Recipient rule ({@code recipient_rule}, always with {@code kind}) and of the Values
 * ({@code placeholder_values}, {@code {"name": {"t": "money", "v": "123.45"}}}). Secret Values are never written (trap 8).
 */
@Component
public class RequestCodec {

    private final JsonMapper json;

    public RequestCodec(JsonMapper json) {
        this.json = json;
    }

    public String ruleJson(RecipientRule rule) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("kind", rule.kind());
        switch (rule) {
            case RecipientRule.Persons p -> out.put("memberIds", p.memberIds().stream().map(UUID::toString).toList());
            case RecipientRule.FlatResidents f -> {
                out.put("flatId", f.flatId().toString());
                out.put("relations", f.relations().stream().map(Enum::name).sorted().toList());
            }
            case RecipientRule.SocietyRoles r -> out.put("roles", r.roles().stream().map(Enum::name).sorted().toList());
        }
        return json.writeValueAsString(out);
    }

    @SuppressWarnings("unchecked")
    public RecipientRule rule(String text) {
        Map<String, Object> in = json.readValue(text, Map.class);
        String kind = String.valueOf(in.get("kind"));
        return switch (kind) {
            case "PERSONS" -> new RecipientRule.Persons(((List<String>) in.get("memberIds")).stream().map(UUID::fromString).toList());
            case "FLAT_RESIDENTS" -> {
                Set<LinkRelation> relations = EnumSet.noneOf(LinkRelation.class);
                ((List<String>) in.get("relations")).forEach(r -> relations.add(known(LinkRelation.class, r)));
                yield new RecipientRule.FlatResidents(UUID.fromString((String) in.get("flatId")), relations);
            }
            case "SOCIETY_ROLES" -> {
                Set<Role> roles = EnumSet.noneOf(Role.class);
                ((List<String>) in.get("roles")).forEach(r -> roles.add(known(Role.class, r)));
                yield new RecipientRule.SocietyRoles(roles);
            }
            default -> throw new UnknownKindException("Unknown Recipient rule kind " + kind);
        };
    }

    /** An enum name of a newer version is an unknown kind (ruling 4b), not a broken request. */
    private static <E extends Enum<E>> E known(Class<E> type, String name) {
        try {
            return Enum.valueOf(type, name);
        } catch (IllegalArgumentException e) {
            throw new UnknownKindException("Unknown " + type.getSimpleName() + " " + name);
        }
    }

    /** The Values to store: every Value except secrets. */
    public String valuesJson(Map<String, Value> values) {
        Map<String, Object> out = new LinkedHashMap<>();
        values.forEach((name, value) -> {
            Map<String, Object> v = encode(value);
            if (v != null) {
                out.put(name, v);
            }
        });
        return json.writeValueAsString(out);
    }

    @SuppressWarnings("unchecked")
    public Map<String, Value> values(String text) {
        Map<String, Object> in = json.readValue(text, Map.class);
        Map<String, Value> out = new LinkedHashMap<>();
        in.forEach((name, raw) -> out.put(name, decode((Map<String, Object>) raw)));
        return out;
    }

    private static Map<String, Object> encode(Value value) {
        Map<String, Object> v = new LinkedHashMap<>();
        switch (value) {
            case Value.Text t -> put(v, "text", storable(t.text()));
            case Value.MultiLineText t -> put(v, "multiLineText", storable(t.text()));
            case Value.Money m -> put(v, "money", m.amount().toPlainString());
            case Value.Date d -> put(v, "date", d.date().toString());
            case Value.Month m -> put(v, "month", m.month().toString());
            case Value.Label l -> put(v, "label", l.key());
            case Value.Omit o -> v.put("t", "omit");
            case Value.Secret s -> {
                return null;
            }
        }
        return v;
    }

    /**
     * BUG-1 (AC-3.1): PostgreSQL refuses U+0000 in a jsonb text, and the error would abort the caller's transaction. A NUL becomes U+0001
     * (JSON-safe, a control character), which the Safe message text rule ({@code TextRules.neutralise}, in {@code SafeMessageText}) removes
     * when the text is rendered, with the AC-3.5 warning. Every other character is stored as given and cleaned at render time (D-5).
     */
    static String storable(String text) {
        return text.indexOf('\u0000') < 0 ? text : text.replace('\u0000', '\u0001');
    }

    private static void put(Map<String, Object> v, String type, String text) {
        v.put("t", type);
        v.put("v", text);
    }

    private static Value decode(Map<String, Object> raw) {
        String type = String.valueOf(raw.get("t"));
        String v = raw.get("v") == null ? null : String.valueOf(raw.get("v"));
        return switch (type) {
            case "text" -> Value.text(v);
            case "multiLineText" -> Value.multiLineText(v);
            case "money" -> Value.money(new BigDecimal(v));
            case "date" -> Value.date(LocalDate.parse(v));
            case "month" -> Value.month(YearMonth.parse(v));
            case "label" -> Value.label(v);
            case "omit" -> Value.omit();
            default -> throw new UnknownKindException("Unknown stored Value type " + type);
        };
    }

}
