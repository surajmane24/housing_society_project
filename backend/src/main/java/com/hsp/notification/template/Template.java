package com.hsp.notification.template;

import java.util.List;

/**
 * Glossary "Template": the text of one type, Channel part and language, as lines. A one-line Template has one line; a body made of
 * line keys ({@code notification.<TYPE>.body.lines}) has one line per key, and a line whose Value is omitted is left out (design 5.5).
 */
public record Template(String key, List<String> lines) {

    public Template {
        lines = List.copyOf(lines);
    }

    public boolean isLines() {
        return lines.size() > 1;
    }
}
