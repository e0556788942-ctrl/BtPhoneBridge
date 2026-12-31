# PhoneLink M393 — אימות מצב הפרויקט 2026-12-31

## מקור האמת שנבדק
- Repository: e0556788942-ctrl/BtPhoneBridge
- Commit אחרון שאותר בבדיקת GitHub: d0b7e7014df3c9f6bda17a0f0b231fd4ff1ebcd7
- תאריך commit: 2026-12-02
- הודעה: PhoneLink 1.7: separate HFP and HSP SDP evidence
- גרסת האבחון המתועדת: 1.7 / versionCode 17

## אימות CI
נמצאה ריצת push אחת המשויכת ל-commit זה:
- Run ID: 46875328886
- Run number: 123
- תוצאה: completed / success
- Job build: success
- שלבי בדיקה: PowerShell scripts, ADB collector עם מכשיר מדומה, report analyzer אופליין, Gradle unit tests, בניית debug APK ואריזת מקור.
- Artifacts: phonelink-m393-diagnostic-apk (32,813 bytes), phonelink-m393-source (102,147 bytes).
- ה-artifacts דווחו כלא פגי תוקף בעת הבדיקה, עם תאריך יצירה 2026-12-02.

אין להסיק מכך ש-run #138 או #139, שהוזכרו בעדכונים קודמים, קיימים. בבדיקת GitHub הנוכחית לא התקבלה ראיה לריצות האלה.

## תיקון דיוק חשוב בגרסה 1.7
הדוח מפריד כעת בין ארבע ראיות SDP:
- HFP Audio Gateway: 0x111F
- HFP Hands-Free: 0x111E
- HSP Audio Gateway: 0x1112
- HSP Headset: 0x1131

הפרדה זו מונעת הצגה של HSP בלבד כאילו הוא HFP. UUID שנצפה ב-SDP הוא הצהרת שירות של peer; הוא אינו הוכחה לחיבור פעיל או לניתוב שמע. הסיכום המצטבר אינו מזהה לבדו איזה peer פרסם UUID — יש לבדוק את שורת ה-SDP לכל התקן בנפרד.

## מגבלות שעדיין פתוחות
- HFP Client פעיל ב-ROM של M393: לא אומת.
- HFP Client connection ל-טלפון כשר: לא נבדק.
- HFP/HSP בפועל באוזניות המסוימות: לא נבדק.
- שני תפקידי HFP במקביל: לא הוכח.
- גישור שיחה דו-כיווני: לא מומש ולא נבדק.
- התקנה והרצה על M393 פיזי: לא דווחה ראיה בבדיקה זו.

## פרשנות Android
- AOSP כולל מימוש HFP Client, אך אין בכך הוכחה שהיצרן הפעיל אותו במכשיר מסוים.
- BluetoothHeadset הציבורי מתאר את שירות Headset/HFP המקומי, ומתעד מגבלה של אוזניית Bluetooth מחוברת אחת דרך ממשק זה. אין להשתמש בכך לבדו כדי לקבוע ש-Dual-HFP דרך תפקיד HFP Client נפרד בלתי אפשרי.
- Android 13 ממליץ לאפליקציות תקשורת להשתמש ב-AudioManager.setCommunicationDevice; API זה בוחר התקן תקשורת זמין ומקביל לו מקור קלט. הוא אינו API לגישור בין שתי שיחות HFP.
- Android 13 CDD מתייחס לתמיכה בפרופילים כגון HFP כהמלצה בהתאם לסוג המכשיר; אין להסיק תאימות M393 בלי נתוני ROM ובדיקת מכשיר.

## בדיקת קבלה נדרשת על M393
1. לאסוף Build Fingerprint וגרסת מערכת.
2. לתעד מצב/הצהרת שירות HeadsetClientService ואת הגדרת תמיכת HFP Client, אם זמינות.
3. לשייך ולבדוק כל peer בנפרד: הטלפון הכשר והאוזניות.
4. לתעד SDP UUIDs לכל peer, מצב פרופיל מקומי ו-SCO/audio state.
5. לבדוק חיבור HFP Client לטלפון במקביל ל-HEADSET המקומי מול האוזניות.
6. רק אם שני החיבורים פעילים, לבצע בדיקת שיחה וניתוב שמע דו-כיווני.

## מסקנה
הגרסה 1.7 משפרת את דיוק האבחון ומונעת בלבול בין HFP ל-HSP. היא אינה מוסיפה HFP Client ואינה מוכיחה Dual-HFP. נדרשת בדיקת M393 פיזי עם הטלפון והאוזניות המיועדים.
