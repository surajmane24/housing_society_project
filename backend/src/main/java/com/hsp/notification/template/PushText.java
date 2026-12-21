package com.hsp.notification.template;

/** AC-2.5: a push title has at most 65 and a body at most 240 characters (code points); a longer text is cut at a word end with "…". */
public final class PushText {

    public static final int TITLE_MAX = 65;
    public static final int BODY_MAX = 240;
    private static final String ELLIPSIS = "…";

    private PushText() {}

    public static String cut(String text, int max) {
        if (text.codePointCount(0, text.length()) <= max) {
            return text;
        }
        // keep at most max - 1 code points, then the ellipsis; cut at the last space inside that part when there is one
        int end = text.offsetByCodePoints(0, max - 1);
        String head = text.substring(0, end);
        int space = head.lastIndexOf(' ');
        if (space > 0) {
            head = head.substring(0, space);
        }
        return head.stripTrailing() + ELLIPSIS;
    }
}
