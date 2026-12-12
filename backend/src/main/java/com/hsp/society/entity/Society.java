package com.hsp.society.entity;

import com.hsp.common.entity.AuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** A housing society. Platform-level (no {@code society_id}); F-003 adds the address, wings and flats. */
@Entity
@Table(name = "society")
@SQLRestriction("deleted_at IS NULL")
public class Society extends AuditedEntity {

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    protected Society() {}

    public Society(String name) {
        this.name = name;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }
}
