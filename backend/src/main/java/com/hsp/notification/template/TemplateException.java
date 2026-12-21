package com.hsp.notification.template;

/** A Template cannot be filled (a Placeholder without Value, an unknown label): the request is FAILED, nothing is sent (AC-2.4, AC-1.4). */
public class TemplateException extends RuntimeException {

    public TemplateException(String message) {
        super(message);
    }
}
