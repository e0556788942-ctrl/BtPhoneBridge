# PhoneLink — בדיקת HFP וניתוב שמע, 24.12.2026

## מטרת הבדיקה
בדיקה ממוקדת של מגבלות Android 13 עבור הטופולוגיה המבוקשת: M393 כ-HFP Hands-Free מול טלפון, ובמקביל כ-HFP Audio Gateway מול אוזניות.

## ממצאים ממקורות ציבוריים שנבדקו ב-24.12.2026

1. **הרשאות Bluetooth:** עבור אפליקציה שמכוונת ל-Android 12 ומעלה, גילוי התקנים דורש `BLUETOOTH_SCAN` וחיבור/גישה להתקנים מצומדים דורשים `BLUETOOTH_CONNECT`; אלו הרשאות runtime מסוג dangerous. `BLUETOOTH_PRIVILEGED` אינה מיועדת לאפליקציות צד שלישי רגילות.
   - https://developer.android.com/develop/connectivity/bluetooth/bt-permissions
   - https://developer.android.com/reference/android/Manifest.permission

2. **קיום HFP Client ב-AOSP אינו הוכחת מוצר:** קוד AOSP כולל `HeadsetClientService` לתפקיד HF, אך יש לבדוק אם תמונת המערכת של M393 כוללת ומפעילה אותו ואם מדיניות המוצר מאפשרת שימוש בו.
   - https://android.googlesource.com/platform/packages/modules/Bluetooth/+/refs/heads/android13-release/android/app/src/com/android/bluetooth/hfpclient/HeadsetClientService.java

3. **ניתוב HFP Client הוא מערכתִי:** מימוש HFP Client ב-AOSP מנתב את SCO דרך Bluetooth stack ו-Audio HAL, ומציין במפורש שקיימות מגבלות ניתוב/עוצמת שמע בתפקיד HF. לכן אין להניח שאפליקציה רגילה יכולה לתפוס את זרם השיחה ולגשר אותו לחיבור HFP שני.
   - https://android.googlesource.com/platform/packages/modules/Bluetooth/+/refs/heads/master/android/app/src/com/android/bluetooth/hfpclient/HeadsetClientStateMachine.java

4. **בחירת התקן תקשורת אינה גישור:** `AudioManager.setCommunicationDevice()` בוחר התקן תקשורת אחד זמין; הוא אינו API להעברת אודיו דו-כיוונית בין שתי רגלי HFP.
   - https://developer.android.com/reference/android/media/AudioManager#setCommunicationDevice(android.media.AudioDeviceInfo)

5. **Combined audio routing:** תיעוד AOSP מתאר בחירת כמה התקני יעד עבור אסטרטגיית שמע באמצעות APIs מערכתיים ואפליקציות privileged. אין להתייחס לכך כפתרון זמין ל-APK רגיל.
   - https://source.android.com/docs/core/audio/combined-audio-routing

6. **LE Audio אינו פתרון אוטומטי ל-Dual-HFP:** Android 13 כולל תמיכה ב-Bluetooth LE Audio, אך זהו מסלול/פרופילים אחרים; אין בכך הוכחה ליכולת לגשר HFP קלאסי מהטלפון לאוזניות HFP.
   - https://developer.android.com/develop/connectivity/bluetooth/ble-audio/overview

## מסקנת היתכנות
- אבטיפוס APK רגיל יכול לבצע גילוי Bluetooth ודיווח על מידע ציבורי בהתאם להרשאות ולמימוש היצרן.
- אין בסיס להבטיח שאפליקציה רגילה תוכל להפעיל HFP Client, לשלוט בשירות HFP המערכתי או להעביר שיחה בין שני קישורי HFP.
- התכנון המבוקש כנראה דורש תמיכה מפורשת בקושחת M393 ובשכבת Bluetooth/Telecom/Audio של היצרן. ייתכן שיידרש שינוי system image או אפליקציית מערכת חתומה.
- גם שני חיבורי פרופיל מוצלחים אינם מוכיחים ששני נתיבי SCO/eSCO פעילים בו-זמנית או שמיקרופון האוזניות נבחר נכון.

## בדיקות שעדיין נדרשות במכשירים
**M393:** Build fingerprint, גרסת Android ומודול Bluetooth, chipset/controller, נוכחות/הפעלה של HFP Client, יכולת להקים במקביל HFP Client ו-HFP AG, רשימת communication devices לפני/אחרי חיבור, ובדיקת שיחה דו-כיוונית בפועל.

**טלפון:** דגם וקושחה, פרסום HFP Audio Gateway, קבלת חיבור HFP Hands-Free ותמיכה בפקודות בקרת שיחה.

**אוזניות:** אימות HFP (ולא A2DP בלבד), גרסת HFP וקודקים נתמכים.

## אימות בנייה
לא בוצעה בבדיקה זו קומפילציה, בדיקת מכשיר או יצירת APK. מסמך זה הוא ביקורת מקורות ציבוריים בלבד.
