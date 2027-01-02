package com.bolibazz.export;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Shared formatting helpers for export renderers. */
final class ExportLabels {

    static final DateTimeFormatter IST_FMT =
            DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm 'IST'", Locale.ENGLISH).withZone(ZoneId.of("Asia/Kolkata"));

    private ExportLabels() {
    }

    static String initials(String name) {
        if (name == null || name.isBlank()) {
            return "?";
        }
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase(Locale.ENGLISH);
        }
        return (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1)).toUpperCase(Locale.ENGLISH);
    }

    static String roleLabel(String role) {
        return switch (role) {
            case "BATSMAN" -> "Batsman";
            case "BOWLER" -> "Bowler";
            case "ALL_ROUNDER" -> "All-rounder";
            case "FIELDER" -> "Fielder";
            default -> role;
        };
    }

    static String acquiredLabel(String via) {
        return switch (via) {
            case "AUTOMATIC" -> "Automatic sale";
            case "REPLACEMENT" -> "Replacement";
            default -> "Bid";
        };
    }
}
