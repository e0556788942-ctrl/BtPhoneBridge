# PhoneLink — אימות CI ותוצרי בנייה (30.12.2026)

## מה אומת בריצה זו

נבדקו המאגר, הענף `docs/android13-runtime-audit-2026-12-05`, PR #17, Issue #18 וריצת GitHub Actions #138.

- HEAD של הענף: `6c832a4c19e5758e85a531f9564a6b132f59eef4`.
- ריצה #138: `pull_request`, הושלמה עם `success` בתאריך 2026-12-29.
- Job יחיד בשם `build` הסתיים בהצלחה.
- השלבים שעברו כוללים בדיקות PowerShell, בדיקת ADB collector מדומה, מנתח דוחות, בדיקות יחידה Gradle, קומפילציית debug APK ואריזת המקור.
- נוצרו שני Artifacts, שניהם עדיין זמינים בעת הבדיקה:
  - `phonelink-m393-diagnostic-apk`, מזהה `18140051641`, גודל 34,970 bytes, SHA-256: `47b0d09faa8418447d6a1a9f9555189c1136912a5179f2ed91de4e9e3933faf7`.
  - `phonelink-m393-source`, מזהה `18139457810`, גודל 104,681 bytes, SHA-256: `6ab1b427e1650b935db2bb1cd806ea444de657014e83bec8f2a84cd08039d723`.
- תוקף ה-artifacts לפי GitHub: עד 2027-03-29.

## בדיקת קוד ממוקדת

נבדקו הקבצים:
- `HfpClientServiceDetector.java`
- `BluetoothProfileState.java`
- `HfpEvidenceSummary.java`
- `AndroidManifest.xml`
- `.github/workflows/build-apk.yml`

הגלאי `HfpClientServiceDetector` מבצע התאמת שם בלבד למחרוזות `hfpclient` ו-`headsetclient`. אין להציג תוצאה זו כהוכחה שהשירות מותקן, מופעל או זמין. סיכום הראיות הקיים כבר מציג HFP Client, Dual-HFP וגישור שמע כ-UNKNOWN / לא מומש — זו מסקנה שמרנית ונכונה.

## משמעות טכנית

AOSP Android כולל מימוש של HFP Client, אך שירות הפרופיל נכלל/מופעל לפי הגדרת מוצר `profile_supported_hfpclient`. לכן קיום המחלקה בקוד AOSP אינו מאשר תמיכה ב-ROM של M393.

ה-Manifest של האבטיפוס מבקש הרשאות Bluetooth רגילות של Android 12+, מיקרופון ושינוי הגדרות שמע. הוא אינו מעניק הרשאות מערכת/privileged הנדרשות לשליטה ישירה בחלק מממשקי HFP Client. אין להניח שאפליקציה רגילה יכולה להפעיל את פרופיל HFP Client או לגשר שני ערוצי HFP.

## מה לא נבדק

- לא נאסף דוח runtime מה-M393.
- לא נבדק טלפון כשר מסוים או אוזניות מסוימות.
- לא בוצע חיבור HFP או שיחה.
- Dual-HFP וניתוב שמע דו-כיווני לא הוכחו.
- הצלחת CI מוכיחה בדיקות וקומפילציה בסביבת GitHub בלבד, לא התקנה או פעולה על M393.

## מקורות

- AOSP Android 13 HFP Client service: https://android.googlesource.com/platform/packages/modules/Bluetooth/+/refs/heads/android13-release/android/app/src/com/android/bluetooth/hfpclient/HeadsetClientService.java
- AOSP Bluetooth profile configuration: https://android.googlesource.com/platform/packages/apps/Bluetooth/+/refs/heads/android13-release/res/values/config.xml
- Android Bluetooth permissions: https://developer.android.com/develop/connectivity/bluetooth/bt-permissions
- Bluetooth privileged permission reference: https://developer.android.com/reference/android/Manifest.permission#BLUETOOTH_PRIVILEGED
- Android AudioManager: https://developer.android.com/reference/android/media/AudioManager
