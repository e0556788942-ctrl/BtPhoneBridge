package com.phonelink.m393;

import org.junit.Test;
import static org.junit.Assert.*;

public class HfpEvidenceSummaryTest {
    @Test public void missingSdpIsNotReportedAsUnsupported() {
        String result = HfpEvidenceSummary.format(false, false, null, null);
        assertTrue(result.contains("לא נצפה במכשירים המשויכים; אין להסיק מכך שאין תמיכה."));
        assertTrue(result.contains("UNKNOWN — לא התקבל מצב"));
        assertFalse(result.contains("אין תמיכה בטלפון"));
    }

    @Test public void aggregateSdpEvidenceDoesNotIdentifyWhichPeerAdvertisedIt() {
        String result = HfpEvidenceSummary.format(true, true, null, null);
        assertTrue(result.contains("לפחות מכשיר משויך אחד פרסם UUID מתאים"));
        assertTrue(result.contains("בדוק את שורות כל התקן בנפרד"));
        assertFalse(result.contains("תפקיד צפוי בטלפון"));
        assertFalse(result.contains("תפקיד צפוי באוזניות"));
    }

    @Test public void localHeadsetAndScoDoNotProveDualHfp() {
        String result = HfpEvidenceSummary.format(true, true, "מחובר", "SCO מחובר");
        assertTrue(result.contains("HFP HEADSET מקומי של M393 מול אוזניות: מחובר"));
        assertTrue(result.contains("SCO מקומי בצד M393 מול אוזניות: SCO מחובר"));
        assertTrue(result.contains("Dual-HFP: UNKNOWN"));
        assertTrue(result.contains("HFP Hands-Free Client מקומי מול הטלפון: UNKNOWN"));
    }

    @Test public void scoDoesNotProveCallBridge() {
        String result = HfpEvidenceSummary.format(false, true, "מחובר", "SCO מחובר");
        assertTrue(result.contains("גישור שיחה דו-כיווני: לא מומש ולא נבדק."));
    }
}
