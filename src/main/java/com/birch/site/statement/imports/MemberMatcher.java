package com.birch.site.statement.imports;

import com.birch.site.user.MemberNumber;
import com.birch.site.user.User;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds which member a statement line belongs to, using regular expressions on the line's text.
 * Signals, strongest first; the first one that points to exactly one active member wins:
 * 1. member number (BIR00012), 2. member number written as "ID 12", "MEM 12", "#12",
 * 3. phone number (full, or masked as M-Pesa shows it: 0722***123), 4. first and last name.
 * If a signal points to more than one member, the line is ambiguous and the admin picks.
 */
public final class MemberMatcher {

    public record Match(Long userId, String by, List<Long> candidates) {
        static Match none() { return new Match(null, null, List.of()); }
    }

    private static final Pattern MEMBER_ID = Pattern.compile(
            "(?:\\b(?:MEMBER|MEM|MBR|ID)\\s*(?:NO\\.?|NUMBER)?\\s*[:#.\\-]?\\s*|#\\s*)0*(\\d{1,7})\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern PHONE = Pattern.compile("(?:\\+?254|\\b0)\\s?([17]\\d{2})\\s?(\\d{3})\\s?(\\d{3})\\b");
    private static final Pattern MASKED_PHONE = Pattern.compile("(?:\\+?254|\\b0)([17]\\d{1,2})[*xX•]{3,}(\\d{2,3})\\b");

    private final Map<Long, User> byId = new HashMap<>();
    /** Member number (12 for "BIR00012") -> user id. */
    private final Map<Long, Long> byMemberNumber = new HashMap<>();
    private final Map<Long, String> phone9 = new HashMap<>();
    private final Map<Long, List<Pattern>> nameParts = new HashMap<>();

    public MemberMatcher(Collection<User> activeMembers) {
        for (User u : activeMembers) {
            byId.put(u.getUsrId(), u);
            Long no = MemberNumber.numberOf(u.getMemberNo());
            if (no != null) byMemberNumber.put(no, u.getUsrId());
            String p = last9(u.getPhoneNumber());
            if (p != null) phone9.put(u.getUsrId(), p);
            List<Pattern> parts = new ArrayList<>();
            for (String part : (nz(u.getFirstname()) + " " + nz(u.getLastname())).trim().split("\\s+")) {
                if (part.length() >= 2) parts.add(Pattern.compile("\\b" + Pattern.quote(part.toUpperCase(Locale.ROOT)) + "\\b"));
            }
            if (parts.size() >= 2) nameParts.put(u.getUsrId(), parts);
        }
    }

    public Match match(String text) {
        if (text == null || text.isBlank()) return Match.none();
        String up = text.toUpperCase(Locale.ROOT);

        Match m = decide(usersFrom(MemberNumber.IN_TEXT.matcher(up)), "member number");
        if (m != null) return m;
        m = decide(usersFrom(MEMBER_ID.matcher(up)), "member number");
        if (m != null) return m;

        Set<Long> phones = new LinkedHashSet<>();
        Matcher pm = PHONE.matcher(up);
        while (pm.find()) {
            String p = pm.group(1) + pm.group(2) + pm.group(3);
            phone9.forEach((id, v) -> { if (v.equals(p)) phones.add(id); });
        }
        Matcher mm = MASKED_PHONE.matcher(up);
        while (mm.find()) {
            String start = mm.group(1), end = mm.group(2);
            phone9.forEach((id, v) -> { if (v.startsWith(start) && v.endsWith(end)) phones.add(id); });
        }
        m = decide(phones, "phone");
        if (m != null) return m;

        Set<Long> names = new LinkedHashSet<>();
        nameParts.forEach((id, parts) -> { if (parts.stream().allMatch(p -> p.matcher(up).find())) names.add(id); });
        m = decide(names, "name");
        return m != null ? m : Match.none();
    }

    /** Null when the signal found nobody, so the next signal is tried. */
    private Match decide(Set<Long> ids, String by) {
        ids.retainAll(byId.keySet());
        if (ids.isEmpty()) return null;
        if (ids.size() == 1) return new Match(ids.iterator().next(), by, List.of());
        return new Match(null, by, List.copyOf(ids));
    }

    /** The users whose member numbers appear in the text. */
    private Set<Long> usersFrom(Matcher m) {
        Set<Long> ids = new LinkedHashSet<>();
        while (m.find()) {
            try {
                Long id = byMemberNumber.get(Long.parseLong(m.group(1)));
                if (id != null) ids.add(id);
            } catch (NumberFormatException ignored) { }
        }
        return ids;
    }

    static String last9(String phone) {
        if (phone == null) return null;
        String d = phone.replaceAll("\\D", "");
        return d.length() >= 9 ? d.substring(d.length() - 9) : null;
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
