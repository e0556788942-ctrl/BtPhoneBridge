package com.phonelink.m393;

/**
 * Summarizes observations without upgrading them into unsupported compatibility claims.
 * A missing SDP observation is UNKNOWN, not proof that the remote device lacks a profile.
 * The booleans are aggregate observations across all paired peers; they do not identify
 * which paired device advertised the UUID.
 */
final class HfpEvidenceSummary {
    private HfpEvidenceSummary() {}

    static String format(boolean remoteAgAdvertised,
                         boolean remoteHfAdvertised,
                         String localHeadsetState,
                         String localScoState) {
        StringBuilder out = new StringBuilder();
        out.append("=== סיכום ראיות HFP (אבחוני בלבד) ===\n");
        out.append("• UUID של HFP Audio Gateway: ")
            .append(remoteAgAdvertised
                ? "לפחות מכשיר משויך אחד פרסם UUID מתאים; זו הצהרת SDP ולא הוכחת חיבור."
                : "לא נצפה במכשירים המשויכים; אין להסיק מכך שאין תמיכה.")
            .append("\n");
        out.append("• UUID של HFP Hands-Free / HSP Headset: ")
            .append(remoteHfAdvertised
                ? "לפחות מכשיר משויך אחד פרסם UUID מתאים; זו הצהרת SDP ולא הוכחת חיבור."
                : "לא נצפה במכשירים המשויכים; אין להסיק מכך שאין תמיכה.")
            .append("\n");
        out.append("• HFP HEADSET מקומי של M393 מול אוזניות: ")
            .append(valueOrUnknown(localHeadsetState))
            .append("\n");
        out.append("• SCO מקומי בצד M393 מול אוזניות: ")
            .append(valueOrUnknown(localScoState))
            .append("\n");
        out.append("• HFP Hands-Free Client מקומי מול הטלפון: UNKNOWN — אין API ציבורי רגיל שמאמת את מצב התפקיד הזה ב-ROM.")
            .append("\n");
        out.append("• Dual-HFP: UNKNOWN — נדרש להוכיח חיבור HFP Client לטלפון במקביל ל-HEADSET מול האוזניות.")
            .append("\n");
        out.append("• גישור שיחה דו-כיווני: לא מומש ולא נבדק.")
            .append("\n");
        out.append("הערת פירוש: UUID מציין שמכשיר משויך כלשהו פרסם שירות ב-SDP; בדוק את שורות כל התקן בנפרד כדי לזהות איזה מכשיר פרסם אותו. 'לא נצפה' אינו FAIL.");
        return out.toString();
    }

    private static String valueOrUnknown(String value) {
        return value == null || value.trim().isEmpty() ? "UNKNOWN — לא התקבל מצב" : value;
    }
}
