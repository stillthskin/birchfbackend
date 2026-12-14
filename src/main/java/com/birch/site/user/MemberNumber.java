package com.birch.site.user;

import java.util.regex.Pattern;

/**
 * The member number shown to members and used as the paybill reference. It is stored on the user
 * (users.member_no) and is independent of the user id: member 12 is "BIR00012" whatever its id.
 */
public final class MemberNumber {
    public static final String PREFIX = "BIR";
    /** Finds a member number in free text, e.g. "BIR00012", "bir-12", "BIR 0012". Group 1 is the number. */
    public static final Pattern IN_TEXT = Pattern.compile("\\b" + PREFIX + "[\\s\\-/#:]?0*(\\d{1,9})\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern STORED = Pattern.compile(PREFIX + "0*(\\d{1,9})");

    private MemberNumber() {}

    /** Member 12 -> "BIR00012". */
    public static String format(long number) {
        return PREFIX + String.format("%05d", number);
    }

    /** "BIR00012" -> 12, or null when it is not a member number. */
    public static Long numberOf(String memberNo) {
        if (memberNo == null) return null;
        var m = STORED.matcher(memberNo.trim().toUpperCase());
        return m.matches() ? Long.valueOf(m.group(1)) : null;
    }

    /** The user's member number, or "" for an account that has none. */
    public static String of(User user) {
        return user == null || user.getMemberNo() == null ? "" : user.getMemberNo();
    }
}
