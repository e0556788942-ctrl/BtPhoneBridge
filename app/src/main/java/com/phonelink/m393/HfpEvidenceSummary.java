package com.phonelink.m393;

/**
 * Summarizes HFP and HSP observations independently, without upgrading SDP
 * advertisements into proof of an active connection. Missing observations
 * are UNKNOWN, not evidence that a peer lacks support. Flags are aggregate
 * observations across paired peers and do not identify which peer advertised them.
 */
final class HfpEvidenceSummary {
    private HfpEvidenceSummary() {}

    static String format(boolean hfpAgAdvertised,
                         boolean hfpHfAdvertised,
                         boolean hspAgAdvertised,
                         boolean hspHsAdvertised,
                         String localHeadsetState,
                         String localScoState) {
        StringBuilder out = new StringBuilder();
        out.append("=== סיכום ראיות HFP/HSP (אבחוני בלבד) ===\n");
        appendObservation(out, "HFP Audio Gateway (UUID 0x111F)", hfpAgAdvertised);
        appendObservation(out, "HFP Hands-Free (UUID 0x111E)", hfpHfAdvertised);
        appendObservation(out, "HSP Audio Gateway (UUID 0x1112)", hspAgAdvertised);
        appendObservation(out, "HSP Headset - HS (UUID 0x1131)", hspHsAdvertised);
        out.append("• HFP HEADSET מקומי של M393 מול אוזניות: ")
            .append(valueOrUnknown(localHeadsetState)).append("\n");
        out.append("• SCO מקומי בצד M393 מול אוזניות: ")
            .append(valueOrUnknown(localScoState)).append("\n");
        out.append("• HFP Hands-Free Client מקומי מול הטלפון: UNKNOWN — אין API ציבורי רגיל שמאמת את מצב התפקיד הזה ב-ROM.\n");
        out.append("• Dual-HFP: UNKNOWN — נדרש להוכיח חיבור HFP Client לטלפון במקביל ל-HEADSET מול האוזניות.\n");
        out.append("• גישור שיחה דו-כיווני: לא מומש ולא נבדק.\n");
        out.append("הערת פירוש: HFP ו-HSP מוצגים בנפרד. UUID מציין שמכשיר משויך כלשהו פרסם שירות ב-SDP; בדוק את שורות כל התקן בנפרד כדי לזהות איזה מכשיר פרסם אותו. 'לא נצפה' אינו FAIL.");
        return out.toString();
    }

    private static void appendObservation(StringBuilder out, String label, boolean observed) {
        out.append("• ").append(label).append(": ")
            .append(observed
                ? "לפחות מכשיר משויך אחד פרסם UUID מתאים; זו הצהרת SDP ולא הוכחת חיבור."
                : "לא נצפה במכשירים המשויכים; אין להסיק מכך שאין תמיכה.")
            .append("\n");
    }

    private static String valueOrUnknown(String value) {
        return value == null || value.trim().isEmpty() ? "UNKNOWN — לא התקבל מצב" : value;
    }
}
