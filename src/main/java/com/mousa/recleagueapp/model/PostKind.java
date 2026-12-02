package com.mousa.recleagueapp.model;

/** COMMENT: the match's discussion thread. MOMENT: a short highlight for the honours board. */
public enum PostKind {
    COMMENT(1000),
    MOMENT(280);

    private final int maxLength;

    PostKind(int maxLength) { this.maxLength = maxLength; }

    public int maxLength() { return maxLength; }
}
