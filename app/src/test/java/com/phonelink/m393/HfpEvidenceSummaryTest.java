package com.phonelink.m393;

import org.junit.Test;
import static org.junit.Assert.*;

public class HfpEvidenceSummaryTest {
    @Test public void missingSdpIsNotReportedAsUnsupported() {
        String result = HfpEvidenceSummary.format(false, false, false, false, null, null);
        assertTrue(result.contains("HFP Audio Gateway (UUID 0x111F): לא נצפה"));
        assertTrue(result.contains("HSP Headset - HS (UUID 0x1131): לא נצפה"));
        assertTrue(result.contains("UNKNOWN — לא התקבל מצב"));
        assertFalse(result.contains("אין תמיכה במכשיר"));
    }

    @Test public void hfpAndHspAudioGatewayEvidenceAreNotConflated() {
        String hspOnly = HfpEvidenceSummary.format(false, false, true, false, null, null);
        assertTrue(hspOnly.contains("HFP Audio Gateway (UUID 0x111F): לא נצפה"));
        assertTrue(hspOnly.contains("HSP Audio Gateway (UUID 0x1112): לפחות מכשיר משויך אחד"));

        String hfpOnly = HfpEvidenceSummary.format(true, false, false, false, null, null);
        assertTrue(hfpOnly.contains("HFP Audio Gateway (UUID 0x111F): לפחות מכשיר משויך אחד"));
        assertTrue(hfpOnly.contains("HSP Audio Gateway (UUID 0x1112): לא נצפה"));
    }

    @Test public void hfpHandsFreeAndHspHeadsetEvidenceAreNotConflated() {
        String hspOnly = HfpEvidenceSummary.format(false, false, false, true, null, null);
        assertTrue(hspOnly.contains("HFP Hands-Free (UUID 0x111E): לא נצפה"));
        assertTrue(hspOnly.contains("HSP Headset - HS (UUID 0x1131): לפחות מכשיר משויך אחד"));

        String hfpOnly = HfpEvidenceSummary.format(false, true, false, false, null, null);
        assertTrue(hfpOnly.contains("HFP Hands-Free (UUID 0x111E): לפחות מכשיר משויך אחד"));
        assertTrue(hfpOnly.contains("HSP Headset - HS (UUID 0x1131): לא נצפה"));
    }

    @Test public void aggregateSdpEvidenceDoesNotIdentifyWhichPeerAdvertisedIt() {
        String result = HfpEvidenceSummary.format(true, true, true, true, null, null);
        assertTrue(result.contains("לפחות מכשיר משויך אחד פרסם UUID מתאים"));
        assertTrue(result.contains("בדוק את שורות כל התקן בנפרד"));
    }

    @Test public void localHeadsetAndScoDoNotProveDualHfp() {
        String result = HfpEvidenceSummary.format(true, false, false, true, "מחובר", "SCO מחובר");
        assertTrue(result.contains("HFP HEADSET מקומי של M393 מול אוזניות: מחובר"));
        assertTrue(result.contains("SCO מקומי בצד M393 מול אוזניות: SCO מחובר"));
        assertTrue(result.contains("Dual-HFP: UNKNOWN"));
        assertTrue(result.contains("HFP Hands-Free Client מקומי מול הטלפון: UNKNOWN"));
    }

    @Test public void scoDoesNotProveCallBridge() {
        String result = HfpEvidenceSummary.format(false, false, false, true, "מחובר", "SCO מחובר");
        assertTrue(result.contains("גישור שיחה דו-כיווני: לא מומש ולא נבדק."));
    }
}
