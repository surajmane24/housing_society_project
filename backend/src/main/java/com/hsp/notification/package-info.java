/**
 * F-010 notification service (ADR-016, design 02-design.md). Other modules use only {@code com.hsp.notification.api}
 * (ArchUnit rule {@code ONLY_THE_NOTIFICATION_API_IS_USED}). This module never reads {@code Person} or {@code FlatLink}: it
 * uses the ports {@code com.hsp.people.service.NotificationContacts} and {@code com.hsp.flat.service.FlatRecipients}.
 */
package com.hsp.notification;
