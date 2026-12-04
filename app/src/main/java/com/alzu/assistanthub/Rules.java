package com.alzu.assistanthub;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Free, on-phone sorting: keyword rules for priority and projects. No AI service, no cost. */
final class Rules {

    static final int NORMAL = 0;
    static final int IMPORTANT = 1;
    static final int URGENT = 2;

    private static final Map<String, Pattern> CACHE = new HashMap<>();

    private Rules() {}

    static int priority(Prefs p, String text) {
        String t = text == null ? "" : text.toLowerCase(Locale.US);
        if (anyMatch(t, p.urgentWords())) return URGENT;
        if (anyMatch(t, p.importantWords()) && !anyMatch(t, p.lowWords())) return IMPORTANT;
        return NORMAL;
    }

    static String priorityName(int p) {
        return p == URGENT ? "Urgent" : p == IMPORTANT ? "Important" : "Normal";
    }

    static int priorityColor(int p) {
        return p == URGENT ? 0xFFE0392B : p == IMPORTANT ? 0xFFF2A516 : 0xFF9AA3AE;
    }

    static final class Project {
        final String name;
        final List<String> words;

        Project(String name, List<String> words) {
            this.name = name;
            this.words = words;
        }
    }

    /** One project per line: "Name: word, word, word". The name itself also counts as a word. */
    static List<Project> parseProjects(String s) {
        List<Project> out = new ArrayList<>();
        if (s == null) return out;
        for (String line : s.split("\\n")) {
            line = line.trim();
            if (line.isEmpty()) continue;
            int i = line.indexOf(':');
            String name = (i > 0 ? line.substring(0, i) : line).trim();
            List<String> words = Prefs.splitWords(i > 0 ? line.substring(i + 1) : "");
            words.add(name.toLowerCase(Locale.US));
            out.add(new Project(name, words));
        }
        return out;
    }

    static String project(Prefs p, String text) {
        String t = text == null ? "" : text.toLowerCase(Locale.US);
        for (Project pr : parseProjects(p.projects())) {
            for (String w : pr.words) if (matches(t, w)) return pr.name;
        }
        return "";
    }

    private static boolean anyMatch(String lowerText, String wordList) {
        for (String w : Prefs.splitWords(wordList)) if (matches(lowerText, w)) return true;
        return false;
    }

    /** Whole-word match, so "sign" does not fire on "design". */
    private static boolean matches(String lowerText, String word) {
        Pattern pt;
        synchronized (CACHE) {
            pt = CACHE.get(word);
            if (pt == null) {
                pt = Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(word) + "(?![\\p{L}\\p{N}])");
                CACHE.put(word, pt);
            }
        }
        return pt.matcher(lowerText).find();
    }
}
