# PhoneLink M393 — אימות מצב הפרויקט 2026-12-31

## מקור האמת שנבדק
- Repository: e0556788942-ctrl/BtPhoneBridge
- commit הקוד האחרון שאותר: d0b7e7014df3c9f6bda17a0f0b231fd4ff1ebcd7
- תאריך commit: 2026-12-02
- הודעה: PhoneLink 1.7: separate HFP and HSP SDP evidence
- גרסת האבחון: 1.7 / versionCode 17

## אימות CI ותוצרים
נמצאה ריצת push המשויכת ל-commit הקוד:
- Run ID: 46875328886; Run number: 123
- מצב: completed / success
- Job build: success
- שלבים שעברו: בדיקות PowerShell, בדיקת ADB collector עם מכשיר מדומה, report analyzer אופליין, Gradle unit tests, בניית debug APK ואריזת מקור.
- Artifact APK: 32,813 bytes (ZIP של תוצר; בתוכו app-debug.apk).
- Artifact מקור: 102,147 bytes (ZIP של תוצר; בתוכו PhoneLink_M393_Source.zip).
- שני ה-artifacts לא היו פגי תוקף בזמן הבדיקה.

הורדתי את שני ה-artifacts מה-Run #123:
- בדיקת ZIP לשני ה-artifacts עברה.
- APK שחולץ: 35,865 bytes; ZIP פנימי תקין, AndroidManifest.xml ו-classes.dex/classes2.dex קיימים.
- SHA-256 של APK שחולץ: 814bfa187ce817d5eec1bd558fed8e5478e73b7a57b2d589ae0fa81ac94f4c6e
- קוד המקור שחולץ: 108,349 bytes; ZIP פנימי תקין, 46 entries.
- SHA-256 של ZIP המקור: 2d7854da1bf01e516fc68e4a3538d11815c771738ba07612f6b3cb673ca28a53
- app/build.gradle שבארכיון מציין versionCode 17 ו-versionName 1.7-diagnostic.

הבדיקות מאמתות את תוצרי CI ואת תקינות הארכיונים. לא בוצעה התקנה על M393, לא בוצעה בדיקת חתימה עצמאית באמצעות apksigner, ולא בוצעה בדיקת Bluetooth פיזית.

## תיקון דיוק חשוב בגרסה 1.7
הדוח מפריד בין ארבע ראיות SDP:
- HFP Audio Gateway: 0x111F
- HFP Hands-Free: 0x111E
- HSP Audio Gateway: 0x1112
- HSP Headset: 0x1131

הפרדה זו מונעת הצגה של HSP בלבד כאילו הוא HFP. UUID שנצפה ב-SDP הוא הצהרת שירות של peer; הוא אינו הוכחה לחיבור פעיל או לניתוב שמע. הסיכום המצטבר אינו מזהה לבדו איזה peer פרסם UUID — יש לבדוק את שורת ה-SDP לכל התקן בנפרד.

## הבהרת היסטוריית CI
בבדיקה זו לא נמצאה ראיה לריצות #138 או #139 שהוזכרו בעדכונים קודמים. הריצה המאומתת שמקושרת ל-commit הקוד האחרון היא #123. לכן אין להתייחס למספרי הריצות הקודמים כהוכחה לבנייה.

## מגבלות שעדיין פתוחות
- HFP Client פעיל ב-ROM של M393: לא אומת.
- HFP Client connection לטלפון הכשר: לא נבדק.
- HFP/HSP בפועל באוזניות המסוימות: לא נבדק.
- שני תפקידי HFP במקביל: לא הוכח.
- גישור שיחה דו-כיווני: לא מומש ולא נבדק.
- התקנה והרצה על M393 פיזי: לא בוצעה במסגרת האימות הזה.

## פרשנות Android
- AOSP כולל מימוש HFP Client, אך אין בכך הוכחה שהיצרן הפעיל אותו במכשיר מסוים.
- BluetoothHeadset הציבורי מתעד אוזניית Bluetooth מחוברת אחת דרך ממשק Headset המקומי. אין להשתמש בכך לבדו כדי לקבוע ש-Dual-HFP דרך תפקיד HFP Client נפרד בלתי אפשרי.
- Android 13 ממליץ לאפליקציות תקשורת להשתמש ב-AudioManager.setCommunicationDevice; API זה בוחר התקן תקשורת זמין ואת מקור הקלט התואם. הוא אינו API לגישור בין שתי שיחות HFP.
- Android 13 CDD מתייחס לתמיכה בפרופילים כגון HFP כהמלצה בהתאם לסוג המכשיר; אין להסיק תאימות M393 בלי נתוני ROM ובדיקת מכשיר.

## בדיקת קבלה נדרשת על M393
1. לאסוף Build Fingerprint וגרסת מערכת.
2. לתעד מצב/הצהרת HeadsetClientService והגדרת תמיכת HFP Client, אם זמינות.
3. לשייך ולבדוק כל peer בנפרד: הטלפון הכשר והאוזניות.
4. לתעד SDP UUIDs לכל peer, מצב פרופיל מקומי ו-SCO/audio state.
5. לבדוק HFP Client לטלפון במקביל ל-HEADSET המקומי מול האוזניות.
6. רק אם שני החיבורים פעילים, לבצע בדיקת שיחה וניתוב שמע דו-כיווני.

## מסקנה
גרסה 1.7 משפרת את דיוק האבחון ומונעת בלבול בין HFP ל-HSP. היא אינה מוסיפה HFP Client ואינה מוכיחה Dual-HFP. נדרשת בדיקת M393 פיזי עם הטלפון והאוזניות המיועדים.
