package com.phonelink.m393;

/**
 * Summarizes observations without upgrading them into unsupported compatibility claims.
 * A missing SDP observation is UNKNOWN, not proof that the remote device lacks a profile.
 */
final class HfpEvidenceSummary {
    private HfpEvidenceSummary() {}

    static String format(boolean remoteAgAdvertised,
                         boolean remoteHfAdvertised,
                         String localHeadsetState,
                         String localScoState) {
        StringBuilder out = new StringBuilder();
        out.append("=== סיכום ראיות HFP (אבחוני בלבד) ===\n");
        out.append("• Audio Gateway במכשיר משויך (תפקיד צפוי בטלפון): ")
            .append(remoteAgAdvertised
                ? "נמצא UUID מתאים; זו הצהרת SDP ולא הוכחת חיבור."
                : "לא נצפה; אין להסיק מכך שאין תמיכה.")
            .append("\n");
        out.append("• Hands-Free/Headset במכשיר משויך (תפקיד צפוי באוזניות): ")
            .append(remoteHfAdvertised
                ? "נמצא UUID מתאים; זו הצהרת SDP ולא הוכחת חיבור."
                : "לא נצפה; אין להסיק מכך שאין תמיכה.")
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
        out.append("הערת פירוש: 'נמצא' מתאר ראיה שנצפתה בלבד; 'לא נצפה' אינו FAIL ואינו הוכחת אי-תמיכה.");
        return out.toString();
    }

    private static String valueOrUnknown(String value) {
        return value == null || value.trim().isEmpty() ? "UNKNOWN — לא התקבל מצב" : value;
    }
}
