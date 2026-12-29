package com.hsp.flat.entity;

import com.hsp.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** A wing or block of the society (F-003 US-3): a short code such as A or B2, and an optional name. */
@Entity
@Table(name = "wing")
@SQLRestriction("deleted_at IS NULL")
public class Wing extends BaseEntity {

    @Column(name = "code", nullable = false, length = 10)
    private String code;

    /** Made by the database from the label: its natural order (V42, B-043). */
    @Column(name = "code_sort", insertable = false, updatable = false)
    private String codeSort;

    @Column(name = "name", length = 50)
    private String name;

    protected Wing() {}

    public Wing(String code, String name) {
        this.code = code;
        this.name = name;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }
}
