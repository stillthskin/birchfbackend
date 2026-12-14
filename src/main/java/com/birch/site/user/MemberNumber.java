package com.birch.site.user;

import java.util.regex.Pattern;

/**
 * The member number shown to members and used as the paybill reference, derived from the user id:
 * id 12 -> BIR00012. Keep in step with memberNo() in the front end (src/lib.js).
 */
public final class MemberNumber {
    public static final String PREFIX = "BIR";
    /** Finds a member number in free text, e.g. "BIR00012", "bir-12", "BIR 0012". Group 1 is the id. */
    public static final Pattern IN_TEXT = Pattern.compile("\\b" + PREFIX + "[\\s\\-/#:]?0*(\\d{1,9})\\b", Pattern.CASE_INSENSITIVE);

    private MemberNumber() {}

    public static String of(Long userId) {
        return userId == null ? "" : PREFIX + String.format("%05d", userId);
    }
}
