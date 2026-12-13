package com.mousa.recleagueapp.util;

import com.mousa.recleagueapp.exception.ApiException;

/**
 * Cleans short user-written text (names, comments) before it is stored: trimmed, length
 * checked, and refused if it carries control characters (other than newlines where
 * allowed). Stored and returned as plain text; the frontend never renders it as HTML.
 */
public final class PlainText {

    private PlainText() {}

    /** A single-line value such as a display name. */
    public static String line(String value, int max, String field) {
        return clean(value, max, field, false);
    }

    /** Multi-line text such as a comment; newlines and tabs are kept. */
    public static String block(String value, int max, String field) {
        return clean(value, max, field, true);
    }

    private static String clean(String value, int max, String field, boolean multiline) {
        String v = value == null ? "" : value.strip();
        if (v.isEmpty()) {
            throw ApiException.badRequest(field + " can't be empty");
        }
        if (v.codePointCount(0, v.length()) > max) {
            throw ApiException.badRequest(field + " must be " + max + " characters or fewer");
        }
        boolean bad = v.codePoints().anyMatch(c -> {
            if (multiline && (c == '\n' || c == '\r' || c == '\t')) return false;
            int type = Character.getType(c);
            return Character.isISOControl(c)
                    || type == Character.FORMAT && c != 0x200D   // bidi overrides etc.; keep emoji joiners
                    || type == Character.LINE_SEPARATOR
                    || type == Character.PARAGRAPH_SEPARATOR;
        });
        if (bad) {
            throw ApiException.badRequest(field + " contains characters that aren't allowed");
        }
        return v;
    }
}
