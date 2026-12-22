package com.hsp.notification.service;

/** Published inside the caller's transaction when a request was written; the worker listens after the commit only (D-1). */
public record NotificationsRequested(int count) {}
