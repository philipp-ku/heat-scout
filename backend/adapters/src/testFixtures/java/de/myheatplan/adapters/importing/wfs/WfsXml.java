package de.myheatplan.adapters.importing.wfs;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Test support: derives variants from recorded WFS 2.0 feature collections (Berlin, Hamburg) by
 * exchanging their {@code wfs:member} elements or single text passages. The recorded files indent each
 * member by two spaces and end it with a line feed. Not production code.
 */
public final class WfsXml {

    private static final String MEMBER_END = "</wfs:member>\n";
    private static final Pattern MEMBER = Pattern.compile("(?s)  <wfs:member>.*?" + MEMBER_END);

    private WfsXml() {}

    /** The {@code wfs:member} elements of a recorded feature collection, in document order. */
    public static List<String> members(String featureCollectionXml) {
        List<String> members = new ArrayList<>();
        Matcher matcher = MEMBER.matcher(featureCollectionXml);
        while (matcher.find()) {
            members.add(matcher.group());
        }
        return members;
    }

    /**
     * A feature collection derived from a recorded one: same prolog, root element and attributes, but the
     * given members instead of the recorded ones.
     */
    public static String withMembers(String templateXml, List<String> members) {
        Matcher first = MEMBER.matcher(templateXml);
        if (!first.find()) {
            throw new IllegalArgumentException("template without members");
        }
        int lastEnd = templateXml.lastIndexOf(MEMBER_END) + MEMBER_END.length();
        return templateXml.substring(0, first.start()) + String.join("", members) + templateXml.substring(lastEnd);
    }

    /** Replaces exactly one occurrence of {@code target}; fails if it occurs not exactly once. */
    public static String replaceOnce(String xml, String target, String replacement) {
        int index = xml.indexOf(target);
        if (index < 0 || xml.indexOf(target, index + 1) >= 0) {
            throw new IllegalArgumentException("expected exactly one occurrence of " + target);
        }
        return xml.substring(0, index) + replacement + xml.substring(index + target.length());
    }
}
