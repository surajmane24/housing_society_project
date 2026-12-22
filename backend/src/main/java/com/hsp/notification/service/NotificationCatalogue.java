package com.hsp.notification.service;

import com.hsp.notification.api.NotificationCategory;
import com.hsp.notification.api.NotificationTypeDefinition;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Glossary "type catalogue" (D-9): every {@link NotificationTypeDefinition} and {@link NotificationCategory} bean of the application,
 * checked when the server starts (a duplicate code or a type of an unknown Category stops the start). The Templates are checked by
 * {@code TemplateCatalogue} against this list (AC-2.1, AC-2.4).
 */
@Component
public class NotificationCatalogue {

    private final Map<String, NotificationTypeDefinition> types;
    private final Map<String, NotificationCategory> categories;

    public NotificationCatalogue(List<NotificationTypeDefinition> typeBeans, List<NotificationCategory> categoryBeans) {
        Map<String, NotificationCategory> c = new LinkedHashMap<>();
        for (NotificationCategory category : categoryBeans) {
            if (c.put(category.code(), category) != null) {
                throw new IllegalStateException("Notification Category " + category.code() + " is defined twice");
            }
        }
        Map<String, NotificationTypeDefinition> t = new LinkedHashMap<>();
        for (NotificationTypeDefinition type : typeBeans) {
            if (t.put(type.code(), type) != null) {
                throw new IllegalStateException("Notification type " + type.code() + " is defined twice");
            }
            if (!c.containsKey(type.category())) {
                throw new IllegalStateException("Notification type " + type.code() + " names the unknown Category " + type.category());
            }
        }
        this.types = Collections.unmodifiableMap(t);
        this.categories = Collections.unmodifiableMap(c);
    }

    /** The type, or an error: an unknown type is a programming error of the calling feature. */
    public NotificationTypeDefinition type(String code) {
        NotificationTypeDefinition t = types.get(code);
        if (t == null) {
            throw new IllegalArgumentException("Unknown notification type " + code);
        }
        return t;
    }

    public boolean isType(String code) {
        return types.containsKey(code);
    }

    public NotificationCategory category(String code) {
        NotificationCategory c = categories.get(code);
        if (c == null) {
            throw new IllegalArgumentException("Unknown notification Category " + code);
        }
        return c;
    }

    public boolean isCategory(String code) {
        return categories.containsKey(code);
    }

    public NotificationCategory categoryOf(String typeCode) {
        return category(type(typeCode).category());
    }

    public Collection<NotificationTypeDefinition> types() {
        return types.values();
    }

    public Collection<NotificationCategory> categories() {
        return categories.values();
    }
}
