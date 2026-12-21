package com.hsp.notification.entity;

import com.hsp.common.entity.BaseEntity;
import com.hsp.notification.api.Channel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;
import org.hibernate.annotations.SQLRestriction;

/** Glossary "Preference": a person's switch per Category and external Channel in this society. No row = the Category's default (AC-9.4). */
@Entity
@Table(name = "notification_preference")
@SQLRestriction("deleted_at IS NULL")
public class Preference extends BaseEntity {

    @Column(name = "member_id", nullable = false, updatable = false)
    private UUID memberId;

    @Column(name = "category", length = 40, nullable = false, updatable = false)
    private String category;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel", length = 10, nullable = false, updatable = false)
    private Channel channel;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    protected Preference() {}

    public Preference(UUID memberId, String category, Channel channel, boolean enabled) {
        this.memberId = memberId;
        this.category = category;
        this.channel = channel;
        this.enabled = enabled;
    }

    public UUID getMemberId() {
        return memberId;
    }

    public String getCategory() {
        return category;
    }

    public Channel getChannel() {
        return channel;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
}
