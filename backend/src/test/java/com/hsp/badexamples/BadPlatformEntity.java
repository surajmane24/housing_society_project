package com.hsp.badexamples;

import com.hsp.common.entity.AuditedEntity;

/** Extends AuditedEntity without @SQLRestriction (no @Entity, so Hibernate never sees it). */
public class BadPlatformEntity extends AuditedEntity {}
