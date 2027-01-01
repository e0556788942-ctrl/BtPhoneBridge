# PhoneLink — בדיקת שירות HFP Client והפער בין זיהוי להפעלה (29.12.2026)

## מה נבדק בריצה זו

נבדקו מחדש:
- PR #17 וה-head הנוכחי שלו ב-GitHub.
- Issue #18.
- ריצות Actions המשויכות ל-commit `d7f59553db330ca96b88b46dc986592e16baa553` באירוע `push`.
- ארכיון המקור שסופק, קובץ ה-APK, ה-Manifest, קובץ Gradle, גלאי HFP Client וקובץ ה-workflow.

## ממצאים שאומתו

1. PR #17 פתוח, במצב Draft ולא מוזג. ה-head שנשלף הוא `d7f59553db330ca96b88b46dc986592e16baa553`.
2. בדיקת workflow runs עבור אותו SHA ואירוע `push` החזירה רשימה ריקה. אין להסיק מכך שלא הייתה ריצת `pull_request` או `workflow_dispatch`; יש לבדוק את אירועי ה-workflow בנפרד.
3. בארכיון המקור קיים `HfpClientServiceDetector` שבודק רק אם מחרוזת שם שירות מכילה `hfpclient` או `headsetclient`. זו התאמת שם בלבד — לא הוכחה שהשירות מותקן, enabled, registered ב-Bluetooth Adapter או זמין לאפליקציה.
4. ה-Manifest מכיל `BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN`, `RECORD_AUDIO`, `MODIFY_AUDIO_SETTINGS`; ה-targetSdk הוא 33. הוא אינו מקנה הרשאת HFP מערכתית/privileged.
5. ה-workflow מוגדר ל-`push` ל-`main`, ל-`pull_request` אל `main`, ול-`workflow_dispatch`. לכן עדכון בענף PR יכול להפעיל בדיקת PR, אך לא בהכרח אירוע push.
6. קובץ ה-APK שסופק הוא APK תקין מבנית: `file` זיהה Android package, ו-`unzip -t` עבר ללא שגיאות. בדיקות אלה אינן מוכיחות התקנה או פעולה על M393.
7. ארכיון המקור נפתח ונבדק. לא בוצעה קומפילציה מקומית בריצה זו.

## הבחנה חשובה ממקורות Android

AOSP כולל מימוש של `HeadsetClientService`, אך הפעלת פרופיל HFP Client תלויה גם בהגדרת המוצר `profile_supported_hfpclient`. לכן קיום המחלקה בקוד המקור הכללי אינו מעיד שהפרופיל מופעל ב-image של M393.

יש להפריד בין ארבעה מצבים:
- קוד השירות קיים ב-AOSP.
- השירות כלול ב-build של היצרן.
- הפרופיל מופעל ומדווח כתמוך על ידי Bluetooth Adapter.
- החיבור ל-AG מרוחק מצליח בפועל.

רק שני השלבים האחרונים, שנבדקים במכשיר, יכולים לקדם את שאלת התאימות.

## מקורות

- Android 13 Bluetooth module manifest: https://android.googlesource.com/platform/packages/modules/Bluetooth/+/refs/heads/android13-release/android/app/AndroidManifest.xml
- AOSP Bluetooth profile configuration: https://android.googlesource.com/platform/packages/apps/Bluetooth/+/refs/heads/android13-release/res/values/config.xml
- HFP Client service: https://android.googlesource.com/platform/packages/modules/Bluetooth/+/refs/heads/android13-release/android/app/src/com/android/bluetooth/hfpclient/HeadsetClientService.java
- Android 12+ Bluetooth permissions: https://developer.android.com/develop/connectivity/bluetooth/bt-permissions
- Bluetooth permissions reference: https://developer.android.com/reference/android/Manifest.permission

## שער ההנדסי הבא

להחליף את מסקנת "HFP Client נמצא" בדוח בשלוש תוצאות נפרדות: `service-name-match`, `profile-supported-by-adapter`, ו-`connection-state`. אם API ציבורי אינו מאפשר לבדוק מצב מסוים, הדוח יציג `not observable from ordinary app` ולא ינחש.

לאחר מכן לאסוף דוח M393 הכולל build fingerprint, גרסת Bluetooth module, תוצאות adapter profile discovery, ורשימת communication devices. רק אחרי כן לבצע בדיקה פיזית עם טלפון ואוזניות.

## גבולות המסקנה

לא נבדק מכשיר M393, לא נבדקו הטלפון הכשר או האוזניות, לא בוצעה שיחה, לא נבדק Dual-HFP ולא נוצר APK חדש בריצה זו.
