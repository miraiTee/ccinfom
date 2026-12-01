package records.Point;

import java.util.List;
import java.util.Scanner;

/** Input and validation helpers shared by the point screens. Typing /cancel at a text prompt aborts the form. */
final class PointInput {
    static final String CANCEL = "/cancel";

    private PointInput() {
    }

    /** Trim and collapse internal whitespace. */
    static String clean(String raw) {
        return raw == null ? "" : raw.strip().replaceAll("\\s+", " ");
    }

    static int length(String text) {
        return text.codePointCount(0, text.length());
    }

    static String cut(String text, int max) {
        if (text == null) {
            return "-";
        }
        return length(text) <= max ? text : text.substring(0, text.offsetByCodePoints(0, max - 3)) + "...";
    }

    /** Returns null when the text breaks a rule, otherwise a message explaining the problem. */
    static String problemWith(String label, String value, int minLen, int maxLen) {
        if (value.isEmpty()) {
            return label + " cannot be empty.";
        }
        if (!value.matches(".*[\\p{L}\\p{N}].*")) {
            return label + " must contain real text, not only symbols.";
        }
        if (value.matches(".*\\p{Cntrl}.*")) {
            return label + " contains unsupported control characters.";
        }
        int len = length(value);
        if (len < minLen) {
            return label + " is too short: at least " + minLen + " characters are required.";
        }
        if (len > maxLen) {
            return label + " is too long: " + len + " characters typed, maximum " + maxLen + ".";
        }
        return null;
    }

    /** Ask until valid. Returns the cleaned value, or null if the operator typed /cancel. */
    static String ask(Scanner s, String label, int minLen, int maxLen) {
        while (true) {
            System.out.print(label + " (/cancel to abort): ");
            String value = clean(s.nextLine());
            if (value.equalsIgnoreCase(CANCEL)) {
                return null;
            }
            String problem = problemWith(label, value, minLen, maxLen);
            if (problem == null) {
                return value;
            }
            System.out.println(problem);
        }
    }

    /** Enter keeps the current value. Returns null only if the operator typed /cancel. */
    static String askKeep(Scanner s, String label, String current, int minLen, int maxLen) {
        System.out.println("\nCurrent " + label + ": " + current);
        while (true) {
            System.out.print("New " + label + " (Enter to keep, /cancel to abort): ");
            String value = clean(s.nextLine());
            if (value.isEmpty()) {
                return current;
            }
            if (value.equalsIgnoreCase(CANCEL)) {
                return null;
            }
            String problem = problemWith(label, value, minLen, maxLen);
            if (problem == null) {
                return value;
            }
            System.out.println(problem);
        }
    }

    static int askInt(Scanner s, String prompt) {
        while (true) {
            System.out.print(prompt);
            try {
                return Integer.parseInt(s.nextLine().trim());
            } catch (NumberFormatException e) {
                System.out.println("Enter a whole number.");
            }
        }
    }

    /** True only when the operator types exactly the keyword (for example SAVE or DELETE). */
    static boolean confirm(Scanner s, String prompt, String keyword) {
        System.out.print(prompt);
        return keyword.equals(s.nextLine().trim());
    }

    static boolean yes(Scanner s, String prompt) {
        System.out.print(prompt + " (Y/N): ");
        return s.nextLine().trim().equalsIgnoreCase("Y");
    }

    /**
     * Numbered barangay chooser. The number is mapped to the real brgycode, which is what gets saved.
     * Enter keeps {@code current} (when not null); 0 aborts and returns null.
     */
    static String chooseBarangay(Scanner s, List<String[]> barangays, String current) {
        System.out.println("\nRegistered barangays:");
        for (int i = 0; i < barangays.size(); i++) {
            System.out.println("[ " + (i + 1) + " ] " + barangays.get(i)[0] + " - " + barangays.get(i)[1]);
        }
        while (true) {
            System.out.print(current == null
                    ? "Choose barangay number (0 to abort): "
                    : "Choose barangay number (Enter to keep " + current + ", 0 to abort): ");
            String input = s.nextLine().trim();
            if (input.isEmpty() && current != null) {
                return current;
            }
            try {
                int n = Integer.parseInt(input);
                if (n == 0) {
                    return null;
                }
                if (n >= 1 && n <= barangays.size()) {
                    return barangays.get(n - 1)[0];
                }
            } catch (NumberFormatException e) {
                // fall through to the message below
            }
            System.out.println("Pick a number from the list.");
        }
    }
}
