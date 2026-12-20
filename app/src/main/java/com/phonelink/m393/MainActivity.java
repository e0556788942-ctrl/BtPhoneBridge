package com.phonelink.m393;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.pm.PackageInfo;
import android.media.*;
import android.os.Build;
import android.os.ParcelUuid;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

public class MainActivity extends Activity {
    private static final int REQ_BT = 42;
    private static final int REQ_MIC = 43;
    private static final int REQ_LEGACY_LOCATION = 44;
    private BluetoothAdapter adapter;
    private BluetoothHeadset headsetProxy;
    private BluetoothA2dp a2dpProxy;
    private AudioManager audioManager;
    private TextView output;
    private Spinner routeSpinner;
    private final StringBuilder report = new StringBuilder();
    private final Set<String> discovered = new LinkedHashSet<>();
    private final Set<String> uuidRequests = new HashSet<>();
    // SDP observations are retained per peer; raw addresses never enter exported reports.
    private final PeerUuidEvidence peerUuidEvidence = new PeerUuidEvidence();
    private final Map<String, String> peerDisplayNames = new LinkedHashMap<>();
    private final Map<String, Runnable> uuidTimeouts = new HashMap<>();
    // ACTION_UUID has no request id. Quarantine peers after timeout to avoid
    // confusing a delayed response with a later request in this process.
    private final Set<String> uuidQuarantinedPeers = new HashSet<>();
    // Local generation invalidates outstanding work when a new report starts.
    private long diagnosticsGeneration = 0L;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final List<AudioDeviceInfo> communicationDevices = new ArrayList<>();
    private boolean receiverRegistered;
    private boolean profilesRequested;
    private final ProfileProxyRequestTracker profileProxyRequests = new ProfileProxyRequestTracker();
    private boolean remoteHfpAgAdvertised;
    private boolean remoteHfpHfAdvertised;
    private boolean remoteHspAgAdvertised;
    private boolean remoteHspHsAdvertised;
    private String localHeadsetStateText;
    private String localScoStateText;
    private Runnable profileProxyTimeout;
    private boolean micTestRequested;
    private boolean discoveryPermissionFlow;
    private AudioTrack testTrack;
    private AudioRouting.OnRoutingChangedListener testTrackRouteListener;
    private AudioRecord audioRecord;
    private int previousAudioMode = -1;
    private boolean communicationModeChanged;
    private volatile boolean micRunning;
    private AudioDeviceCallback audioDeviceCallback;
    private AudioManager.OnCommunicationDeviceChangedListener communicationListener;

    private final BroadcastReceiver discoveryReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (BluetoothDevice.ACTION_FOUND.equals(action)) {
                BluetoothDevice device;
                if (Build.VERSION.SDK_INT >= 33) {
                    device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice.class);
                } else {
                    //noinspection deprecation
                    device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                }
                if (device != null) {
                    String item = safeName(device);
                    if (discovered.add(item)) append("נמצא בסריקה: " + item);
                }
            } else if (BluetoothAdapter.ACTION_DISCOVERY_STARTED.equals(action)) {
                append("סריקת Bluetooth התחילה…");
            } else if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(action)) {
                append("סריקת Bluetooth הסתיימה.");
            } else if (BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED.equals(action)) {
                handleProfileConnectionEvent(intent, "HFP Headset/AG מול האוזניות");
            } else if (BluetoothHeadset.ACTION_AUDIO_STATE_CHANGED.equals(action)) {
                handleHfpAudioEvent(intent);
            } else if (BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED.equals(action)) {
                handleProfileConnectionEvent(intent, "A2DP");
            } else if (BluetoothDevice.ACTION_UUID.equals(action)) {
                BluetoothDevice device;
                ParcelUuid[] uuids;
                if (Build.VERSION.SDK_INT >= 33) {
                    device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice.class);
                    uuids = intent.getParcelableArrayExtra(BluetoothDevice.EXTRA_UUID, ParcelUuid.class);
                } else {
                    //noinspection deprecation
                    device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                    //noinspection deprecation
                    android.os.Parcelable[] raw = intent.getParcelableArrayExtra(BluetoothDevice.EXTRA_UUID);
                    uuids = null;
                    if (raw != null) {
                        uuids = new ParcelUuid[raw.length];
                        for (int i = 0; i < raw.length; i++) {
                            if (raw[i] instanceof ParcelUuid) uuids[i] = (ParcelUuid) raw[i];
                        }
                    }
                }
                if (device != null) {
                    try {
                        String address = device.getAddress();
                        if (uuidQuarantinedPeers.contains(address)) {
                            // ACTION_UUID has no request token. A broadcast cannot prove
                            // which overlapping/cached SDP operation produced it. Keep
                            // the peer quarantined for this process rather than allowing
                            // a duplicate late broadcast to satisfy a later request.
                            append("תשובת ACTION_UUID עבור " + safeName(device) +
                                " נפסלה: להתקן יש בקשת SDP קודמת שאינה ניתנת לשיוך ודאי. ההסגר נשאר עד להפעלה מחדש של האפליקציה.");
                        } else if (!uuidRequests.remove(address)) {
                            append("תוצאת ACTION_UUID לא משויכת לבקשת SDP פעילה; לא נכללה בדוח עבור " + safeName(device) + ".");
                        } else {
                            Runnable timeout = uuidTimeouts.remove(address);
                            if (timeout != null) mainHandler.removeCallbacks(timeout);
                            // ACTION_UUID has no request token and may be cached or duplicated.
                            // Retire this peer for the rest of the process after the first
                            // accepted broadcast, so a duplicate cannot satisfy a later run.
                            uuidQuarantinedPeers.add(address);
                            appendPeerUuidReport(device, uuids, "תוצאת ACTION_UUID (שיוך לפי בקשה יחידה)");
                        }
                    } catch (SecurityException ignored) {}
                }
            }
            showReport();
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        adapter = BluetoothAdapter.getDefaultAdapter();
        audioManager = (AudioManager)getSystemService(AUDIO_SERVICE);
        buildUi();
        registerDiscoveryReceiver();
        registerAudioCallbacks();
        requestBluetoothPermissions();
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(20, 24, 20, 24);
        root.setBackgroundColor(0xFF101827);
        scroll.addView(root);
        setContentView(scroll);

        TextView title = new TextView(this);
        title.setText("PhoneLink · M393");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(25);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("אבחון Bluetooth, פרופילים וניתוב שמע · Android 13");
        subtitle.setTextColor(0xFFB8C7DA);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setPadding(0, 4, 0, 14);
        root.addView(subtitle);

        addButton(root, "בדיקת מצב ועדכון דוח", v -> runDiagnostics());
        addButton(root, "סרוק מכשירי Bluetooth בסביבה", v -> startDiscovery());
        addButton(root, "פתח הגדרות Bluetooth לשיוך וחיבור", v -> {
            try { startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); }
            catch (Exception e) { append("לא ניתן לפתוח הגדרות: " + e.getMessage()); showReport(); }
        });

        TextView routeTitle = new TextView(this);
        routeTitle.setText("בדיקת נתיב שמע לשיחה");
        routeTitle.setTextColor(0xFFFFFFFF);
        routeTitle.setTextSize(18);
        routeTitle.setPadding(0, 18, 0, 4);
        root.addView(routeTitle);

        routeSpinner = new Spinner(this);
        root.addView(routeSpinner);
        addButton(root, "רענן התקני שמע לשיחה", v -> refreshCommunicationDevices());
        addButton(root, "בקש מעבר להתקן הנבחר", v -> selectCommunicationDevice());
        addButton(root, "נקה בחירת נתיב שמע", v -> clearCommunicationDevice());
        addButton(root, "השמע צליל בדיקה קצר", v -> playTestTone());
        addButton(root, "בדיקת מיקרופון ל-3 שניות (לא נשמר)", v -> requestMicPermissionAndTest());
        addButton(root, "העתק דוח אבחון", v -> copyReport());

        TextView note = new TextView(this);
        note.setText("חשוב: זהו אבטיפוס אבחוני. הוא אינו מחייג ואינו עונה לשיחות. גרסה 1.7 מפרידה בסיכום בין UUID של HFP לבין UUID של HSP; יש לבדוק את שורת כל התקן בנפרד. HEADSET המקומי הוא תפקיד Audio Gateway מול אוזניות, לא HFP Client מול הטלפון.");
        note.setTextColor(0xFFFFD58A);
        note.setTextSize(14);
        note.setPadding(0, 18, 0, 18);
        root.addView(note);

        output = new TextView(this);
        output.setTextColor(0xFFE7EDF5);
        output.setTextSize(13);
        output.setTextIsSelectable(true);
        root.addView(output);
    }

    private void addButton(LinearLayout root, String label, android.view.View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(label);
        b.setOnClickListener(click);
        root.addView(b);
    }

    private void registerDiscoveryReceiver() {
        IntentFilter filter = new IntentFilter();
        filter.addAction(BluetoothDevice.ACTION_FOUND);
        filter.addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED);
        filter.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
        filter.addAction(BluetoothDevice.ACTION_UUID);
        filter.addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED);
        filter.addAction(BluetoothHeadset.ACTION_AUDIO_STATE_CHANGED);
        filter.addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED);
        // Bluetooth broadcasts are sent by the privileged Bluetooth app UID,
        // not necessarily by Android's system UID. NOT_EXPORTED can block them.
        // Export only behind the signature/privileged sender permission.
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(discoveryReceiver, filter,
                Manifest.permission.BLUETOOTH_PRIVILEGED, null, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(discoveryReceiver, filter,
                Manifest.permission.BLUETOOTH_PRIVILEGED, null);
        }
        receiverRegistered = true;
    }

    private BluetoothDevice deviceFromProfileIntent(Intent intent) {
        if (Build.VERSION.SDK_INT >= 33) {
            return intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice.class);
        }
        //noinspection deprecation
        return intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
    }

    private void handleProfileConnectionEvent(Intent intent, String profileName) {
        BluetoothDevice device = deviceFromProfileIntent(intent);
        int current = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, BluetoothProfile.STATE_DISCONNECTED);
        int previous = intent.getIntExtra(BluetoothProfile.EXTRA_PREVIOUS_STATE, -1);
        if ("HFP Headset/AG מול האוזניות".equals(profileName)) {
            localHeadsetStateText = BluetoothProfileState.connection(current);
        }
        append(profileName + " — מצב חיבור: " + BluetoothProfileState.connection(current) +
            " · מצב קודם: " + (previous < 0 ? "לא נמסר" : BluetoothProfileState.connection(previous)) +
            " · התקן: " + (device == null ? "לא זוהה" : safeName(device)));
        showReport();
    }

    private void handleHfpAudioEvent(Intent intent) {
        BluetoothDevice device = deviceFromProfileIntent(intent);
        int current = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, BluetoothHeadset.STATE_AUDIO_DISCONNECTED);
        int previous = intent.getIntExtra(BluetoothProfile.EXTRA_PREVIOUS_STATE, -1);
        localScoStateText = BluetoothProfileState.hfpAudio(current);
        append("HFP Headset/AG SCO — מצב שמע: " + BluetoothProfileState.hfpAudio(current) +
            " · מצב קודם: " + (previous < 0 ? "לא נמסר" : BluetoothProfileState.hfpAudio(previous)) +
            " · התקן: " + (device == null ? "לא זוהה" : safeName(device)));
        if (current == BluetoothHeadset.STATE_AUDIO_CONNECTED) {
            append("נפתח ערוץ SCO בצד HFP Headset/AG המקומי (הנגן מול האוזניות). הדבר אינו בודק את ערוץ HFP Client מול הטלפון ואינו מוכיח גישור שיחה.");
        }
        showReport();
    }

    private void requestBluetoothPermissions() {
        // Paired-device diagnostics need CONNECT. Ask for SCAN only when the
        // user explicitly starts discovery; denying SCAN must not block diagnostics.
        if (Build.VERSION.SDK_INT >= 31 && !hasBtPermission()) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, REQ_BT);
            return;
        }
        runDiagnostics();
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code == REQ_BT) {
            boolean connectGranted = hasBtPermission();
            boolean scanGranted = hasScanPermission();
            BluetoothPermissionGate.Access access =
                BluetoothPermissionGate.evaluate(connectGranted, scanGranted);
            if (BluetoothPermissionGate.canRunDiagnostics(access)) {
                runDiagnostics();
            } else {
                append("נדרשת הרשאת BLUETOOTH_CONNECT כדי לבדוק התקנים משויכים ופרופילים.");
                showReport();
            }

            boolean connectWasRequested = Arrays.asList(permissions).contains(Manifest.permission.BLUETOOTH_CONNECT);
            boolean scanWasRequested = Arrays.asList(permissions).contains(Manifest.permission.BLUETOOTH_SCAN);
            if (discoveryPermissionFlow) {
                if (!connectGranted) {
                    discoveryPermissionFlow = false;
                } else if (scanWasRequested) {
                    discoveryPermissionFlow = false;
                    if (BluetoothPermissionGate.canDiscover(access)) performDiscovery();
                    else {
                        append("הרשאת BLUETOOTH_SCAN לא אושרה; בדיקת התקנים משויכים ממשיכה, אך סריקה חדשה לא תתבצע.");
                        showReport();
                    }
                } else if (connectWasRequested) {
                    requestScanPermissionForDiscovery();
                }
            } else if (scanWasRequested && !scanGranted && connectGranted) {
                append("הרשאת BLUETOOTH_SCAN לא אושרה; אפשר להמשיך לבדוק התקנים שכבר משויכים.");
                showReport();
            }
        } else if (code == REQ_LEGACY_LOCATION) {
            runDiagnostics();
            if (discoveryPermissionFlow) {
                discoveryPermissionFlow = false;
                if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
                    performDiscovery();
                } else {
                    append("הרשאת מיקום לא אושרה; ב-Android 8–11 לא ניתן לבצע סריקת Bluetooth חדשה. התקנים משויכים עדיין ניתנים לבדיקה.");
                    showReport();
                }
            }
        } else if (code == REQ_MIC) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) runMicTest();
            else { append("הרשאת מיקרופון לא אושרה; לא בוצעה בדיקת מיקרופון."); showReport(); }
        }
    }

    private boolean hasBtPermission() {
        return Build.VERSION.SDK_INT < 31 ||
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasScanPermission() {
        if (Build.VERSION.SDK_INT >= 31)
            return checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED;
        return Build.VERSION.SDK_INT < 23 ||
            checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void registerAudioCallbacks() {
        if (audioManager == null) return;
        audioDeviceCallback = new AudioDeviceCallback() {
            @Override public void onAudioDevicesAdded(AudioDeviceInfo[] added) {
                append("מערכת השמע דיווחה על התקן/ים שנוספו:");
                appendAudio(added, "נוסף");
                refreshCommunicationDevices();
            }
            @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] removed) {
                append("מערכת השמע דיווחה על התקן/ים שנותקו:");
                appendAudio(removed, "נותק");
                refreshCommunicationDevices();
            }
        };
        audioManager.registerAudioDeviceCallback(audioDeviceCallback, new android.os.Handler(getMainLooper()));
        if (Build.VERSION.SDK_INT >= 31) {
            communicationListener = device -> {
                append("Android דיווח על שינוי נתיב תקשורת: " +
                    (device == null ? "אין התקן תקשורת נבחר" : device.getProductName() + " · " + audioType(device.getType())));
                appendAudio(audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS), "כניסות לאחר שינוי נתיב");
                showReport();
            };
            audioManager.addOnCommunicationDeviceChangedListener(getMainExecutor(), communicationListener);
        }
    }

    private void runDiagnostics() {
        diagnosticsGeneration++;
        // Invalidate pending SDP requests from the previous report. Android's
        // ACTION_UUID has no app request token, so quarantine each peer until
        // its late broadcast is consumed; never pretend correlation is exact.
        for (String pendingPeer : uuidRequests) uuidQuarantinedPeers.add(pendingPeer);
        for (Runnable timeout : uuidTimeouts.values()) mainHandler.removeCallbacks(timeout);
        uuidTimeouts.clear();
        uuidRequests.clear();
        report.setLength(0);
        remoteHfpAgAdvertised = false;
        remoteHfpHfAdvertised = false;
        remoteHspAgAdvertised = false;
        remoteHspHsAdvertised = false;
        // Each report is a fresh snapshot: do not carry SDP evidence from a prior run.
        peerUuidEvidence.clear();
        peerDisplayNames.clear();
        localHeadsetStateText = null;
        localScoStateText = null;
        line("PHONE LINK · דוח אבחון");
        line("Android API: " + Build.VERSION.SDK_INT + " · דגם: " + Build.MODEL);
        PackageManager pm = getPackageManager();
        line("יכולות מערכת:");
        line("• Bluetooth Classic: " + pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH));
        line("• Bluetooth LE: " + pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE));
        line("• Telephony feature: " + pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY));
        line("• מיקרופון: " + pm.hasSystemFeature(PackageManager.FEATURE_MICROPHONE));
        appendHfpClientServiceProbe(pm);
        if (adapter == null) {
            line("לא נמצא מתאם Bluetooth.");
            showReport();
            return;
        }
        if (!hasBtPermission()) {
            line("חסרה הרשאת Nearby devices. אשר אותה ולחץ שוב.");
            showReport();
            return;
        }
        try {
            line("Bluetooth מופעל: " + adapter.isEnabled());
            line("שם מקומי: " + adapter.getName());
            Set<BluetoothDevice> bonded = adapter.getBondedDevices();
            line("");
            line("מכשירים משויכים (" + bonded.size() + "):");
            if (bonded.isEmpty()) line("אין מכשירים משויכים. שייך את הטלפון ואת האוזניות בהגדרות.");
            for (BluetoothDevice d : bonded) {
                line("• " + safeName(d) + " · סוג התקן: " + d.getType() + " · שיוך: " + d.getBondState());
                requestPeerUuidCheck(d);
            }
        } catch (SecurityException e) {
            line("גישה ל-Bluetooth נחסמה: " + e.getMessage());
        }

        line("");
        line("פרופילי Bluetooth של הנגן:");
        line("מצב פרופיל מקומי לפי BluetoothAdapter (המידע אינו בודק HFP Client מול הטלפון):");
        appendLocalProfileConnectionState(BluetoothProfile.HEADSET);
        appendLocalProfileConnectionState(BluetoothProfile.A2DP);
        line("מעקב אירועים פעיל: חיבור HFP Headset/AG של הנגן מול אוזניות, מצב SCO בצד זה וחיבור A2DP. השאר את המסך פתוח בזמן בדיקת חיבור/ניתוק.");
        line("BluetoothHeadset/Headset proxy מתאר את הנגן כ-Audio Gateway מול אוזניות HF; A2DP = שמע מדיה.");
        line("אירועי ACTION_CONNECTION_STATE_CHANGED ו-ACTION_AUDIO_STATE_CHANGED כאן שייכים לצד Headset/AG המקומי, ולא מוכיחים מצב HFP Client מול הטלפון.");
        line("הם אינם מוכיחים שהנגן תומך ב-HFP Client מול הטלפון.");
        line("HFP Client הוא תפקיד נפרד שנדרש כדי שהנגן יופיע לטלפון כדיבורית.");
        line("אין API ציבורי לאפליקציה רגילה שמאמת את מצב HFP Client המקומי של ה-ROM; UUID של הטלפון לבדו אינו מספיק.");
        requestProfileProxies();
        appendAudioInventory();
        refreshCommunicationDevices();
        line("");
        line("מגבלת Android: BluetoothHeadsetClient הוא System API מוסתר, ומוגן גם ב-BLUETOOTH_PRIVILEGED.");
        line("APK רגיל אינו מקבל הרשאה זו. נדרשת תמיכת ROM/יצרן או אפליקציית מערכת חתומה.");
        showReport();
    }


    /**
     * Passive PackageManager inspection only. It cannot determine the runtime
     * BluetoothProperties switch that actually enables the HFP HF profile.
     */
    private void appendHfpClientServiceProbe(PackageManager pm) {
        line("");
        line("בדיקת HFP Client במערכת (בדיקת PackageManager בלבד):");
        final String bluetoothPackage = "com.android.bluetooth";
        try {
            PackageInfo info;
            long flags = PackageManager.GET_SERVICES | PackageManager.MATCH_DISABLED_COMPONENTS;
            if (Build.VERSION.SDK_INT >= 33) {
                info = pm.getPackageInfo(bluetoothPackage, PackageManager.PackageInfoFlags.of(flags));
            } else {
                //noinspection deprecation
                info = pm.getPackageInfo(bluetoothPackage, (int) flags);
            }

            int appSetting = pm.getApplicationEnabledSetting(bluetoothPackage);
            boolean manifestAppEnabled = info.applicationInfo != null && info.applicationInfo.enabled;
            boolean appEnabled = isPackageManagerSettingEnabled(appSetting, manifestAppEnabled);
            line("חבילת Bluetooth: " + enabledSettingLabel(appSetting) +
                " · פעילה לפי PackageManager: " + appEnabled);

            boolean found = false;
            if (info.services != null) {
                for (android.content.pm.ServiceInfo service : info.services) {
                    String name = service.name == null ? "" : service.name;
                    if (!HfpClientServiceDetector.matches(name)) continue;
                    found = true;
                    ComponentName component = new ComponentName(bluetoothPackage, name);
                    int componentSetting = pm.getComponentEnabledSetting(component);
                    boolean componentEnabled =
                        isPackageManagerSettingEnabled(componentSetting, service.enabled);
                    boolean effective = appEnabled && componentEnabled;

                    line("נמצא רכיב: " + name);
                    line("מצב הרכיב: " + enabledSettingLabel(componentSetting) +
                        " · פעיל לפי PackageManager/מניפסט: " + effective);
                    line("זהו מצב הצהרה/הפעלה של רכיב בלבד — לא הוכחה ששירות HFP Client עלה או שהפרופיל זמין.");
                }
            }
            if (!found) {
                line("לא נמצא HeadsetClientService בחבילת com.android.bluetooth.");
                line("ייתכן שהיצרן משתמש בחבילה אחרת או במימוש Bluetooth שונה; אין להסיק מכך בוודאות שאין HFP Client.");
            }
        } catch (PackageManager.NameNotFoundException e) {
            line("חבילת com.android.bluetooth אינה גלויה/מותקנת בשם זה; ייתכן שם חבילה של היצרן.");
        } catch (SecurityException e) {
            line("Android חסם בדיקת רכיבי מערכת: " + e.getMessage());
        } catch (RuntimeException e) {
            line("בדיקת רכיב HFP Client לא הושלמה: " + e.getClass().getSimpleName());
        }
        line("חשוב: ב-AOSP Android 13, HeadsetClientService.isEnabled() בודק את BluetoothProperties.isProfileHfpHfEnabled().");
        line("המתג הזה הוא מצב מערכת פנימי שאפליקציה רגילה אינה יכולה לאמת דרך API ציבורי.");
        line("הגדרת hfp_client_connection_service_enabled היא מתג נפרד לשילוב ConnectionService עם Telecom; ב-AOSP Android 13 ברירת המחדל שלה false, והיא אינה הוכחה שהפרופיל עצמו כבוי.");
    }

    private boolean isPackageManagerSettingEnabled(int setting, boolean manifestEnabled) {
        switch (setting) {
            case PackageManager.COMPONENT_ENABLED_STATE_ENABLED:
                return true;
            case PackageManager.COMPONENT_ENABLED_STATE_DISABLED:
            case PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER:
            case PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED:
                return false;
            case PackageManager.COMPONENT_ENABLED_STATE_DEFAULT:
            default:
                return manifestEnabled;
        }
    }

    private String enabledSettingLabel(int setting) {
        switch (setting) {
            case PackageManager.COMPONENT_ENABLED_STATE_ENABLED: return "מופעל במפורש";
            case PackageManager.COMPONENT_ENABLED_STATE_DISABLED: return "מושבת במפורש";
            case PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER: return "הושבת על ידי משתמש/מערכת";
            case PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED: return "מושבת עד שימוש";
            case PackageManager.COMPONENT_ENABLED_STATE_DEFAULT: return "ברירת מחדל של המניפסט";
            default: return "מצב לא מוכר (" + setting + ")";
        }
    }

    private void requestProfileProxies() {
        if (adapter == null || !hasBtPermission()) return;
        if (headsetProxy != null) appendProfile("HFP Headset/AG (הנגן מול אוזניות)", headsetProxy);
        if (a2dpProxy != null) appendProfile("A2DP (מדיה)", a2dpProxy);
        if (profilesRequested) return;

        final boolean needHeadset = headsetProxy == null;
        final boolean needA2dp = a2dpProxy == null;
        if (!needHeadset && !needA2dp) return;

        profilesRequested = true;
        final long requestGeneration = profileProxyRequests.begin(needHeadset, needA2dp);
        BluetoothProfile.ServiceListener listener = new BluetoothProfile.ServiceListener() {
            @Override public void onServiceConnected(int profile, BluetoothProfile proxy) {
                if (!profileProxyRequests.isCurrent(requestGeneration)) {
                    // A callback from a timed-out/destroyed request must not
                    // mutate a newer batch. Release its stale proxy immediately.
                    try { adapter.closeProfileProxy(profile, proxy); } catch (Exception ignored) {}
                    return;
                }
                if (profile == BluetoothProfile.HEADSET) {
                    headsetProxy = (BluetoothHeadset)proxy;
                    appendProfile("HFP Headset (הנגן מול אוזניות)", headsetProxy);
                } else if (profile == BluetoothProfile.A2DP) {
                    a2dpProxy = (BluetoothA2dp)proxy;
                    appendProfile("A2DP (מדיה)", a2dpProxy);
                }
                profileProxyRequests.complete(requestGeneration, profile);
                finishProfileProxyRequestsIfIdle();
                showReport();
            }
            @Override public void onServiceDisconnected(int profile) {
                if (!profileProxyRequests.isCurrent(requestGeneration)) return;
                if (profile == BluetoothProfile.HEADSET) headsetProxy = null;
                if (profile == BluetoothProfile.A2DP) a2dpProxy = null;
                profileProxyRequests.complete(requestGeneration, profile);
                finishProfileProxyRequestsIfIdle();
                append("שירות Bluetooth נותק: " + profile);
                showReport();
            }
        };
        try {
            if (needHeadset) {
                boolean accepted = adapter.getProfileProxy(this, listener, BluetoothProfile.HEADSET);
                if (!accepted) {
                    profileProxyRequests.complete(requestGeneration, BluetoothProfile.HEADSET);
                    append("בקשת שירות HFP Headset לא התקבלה על ידי Android; אפשר לנסות שוב בבדיקת מצב הבאה.");
                }
            }
            if (needA2dp) {
                boolean accepted = adapter.getProfileProxy(this, listener, BluetoothProfile.A2DP);
                if (!accepted) {
                    profileProxyRequests.complete(requestGeneration, BluetoothProfile.A2DP);
                    append("בקשת שירות A2DP לא התקבלה על ידי Android; אפשר לנסות שוב בבדיקת מצב הבאה.");
                }
            }
        } catch (Exception e) {
            profileProxyRequests.reset(requestGeneration);
            finishProfileProxyRequestsIfIdle();
            append("שגיאה בבקשת שירותי Bluetooth: " + e.getClass().getSimpleName() + ": " + e.getMessage());
            return;
        }

        if (!profileProxyRequests.hasPending()) {
            finishProfileProxyRequestsIfIdle();
            append("Android לא קיבל אף בקשת Profile Proxy; ניסיון נוסף יתאפשר בבדיקת מצב הבאה.");
            return;
        }

        profileProxyTimeout = new Runnable() {
            @Override public void run() {
                if (profileProxyRequests.isCurrent(requestGeneration) && profileProxyRequests.hasPending()) {
                    Set<Integer> pending = profileProxyRequests.pendingProfiles();
                    profileProxyRequests.reset(requestGeneration);
                    profilesRequested = false;
                    append("לא התקבל callback עבור שירותי Bluetooth בתוך 15 שניות: " +
                        pending.stream().map(id -> id == BluetoothProfile.HEADSET ? "HFP Headset" :
                            id == BluetoothProfile.A2DP ? "A2DP" : "פרופיל " + id)
                            .collect(java.util.stream.Collectors.joining(", ")) +
                        ". אפשר ללחוץ שוב על בדיקת מצב.");
                    showReport();
                }
                // An older timeout must not clear a newer batch's timeout handle.
                if (profileProxyTimeout == this) profileProxyTimeout = null;
            }
        };
        mainHandler.postDelayed(profileProxyTimeout, 15000);
    }

    private void finishProfileProxyRequestsIfIdle() {
        if (profileProxyRequests.hasPending()) return;
        profilesRequested = false;
        if (profileProxyTimeout != null) {
            mainHandler.removeCallbacks(profileProxyTimeout);
            profileProxyTimeout = null;
        }
    }

    private void appendLocalProfileConnectionState(int profile) {
        String role = BluetoothProfileState.localProfileRole(profile);
        try {
            int state = adapter.getProfileConnectionState(profile);
            if (profile == BluetoothProfile.HEADSET) {
                localHeadsetStateText = BluetoothProfileState.connection(state);
            }
            line(role + " — מצב נוכחי לפי BluetoothAdapter: " + BluetoothProfileState.connection(state));
        } catch (SecurityException e) {
            line(role + " — לא ניתן לקרוא מצב: הרשאת Bluetooth חסרה.");
        } catch (RuntimeException e) {
            line(role + " — מצב לא זמין: " + e.getClass().getSimpleName());
        }
    }

    private void appendProfile(String label, BluetoothProfile proxy) {
        append("");
        append(label + " — מחוברים:");
        try {
            List<BluetoothDevice> devices = proxy.getConnectedDevices();
            if (devices.isEmpty()) append("אין התקן מחובר כרגע.");
            for (BluetoothDevice d : devices) append("• " + safeName(d));
        } catch (Exception e) {
            append("לא ניתן לקרוא מצב שירות: " + e.getMessage());
        }
    }

    private void startDiscovery() {
        if (adapter == null) {
            append("לא נמצא מתאם Bluetooth.");
            showReport();
            return;
        }
        discoveryPermissionFlow = true;
        if (Build.VERSION.SDK_INT >= 31) {
            BluetoothPermissionGate.Access access =
                BluetoothPermissionGate.evaluate(hasBtPermission(), hasScanPermission());
            if (access == BluetoothPermissionGate.Access.CONNECT_REQUIRED) {
                requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, REQ_BT);
                return;
            }
            if (access == BluetoothPermissionGate.Access.DIAGNOSTICS_ONLY) {
                requestPermissions(new String[]{Manifest.permission.BLUETOOTH_SCAN}, REQ_BT);
                return;
            }
            discoveryPermissionFlow = false;
            performDiscovery();
            return;
        }
        if (Build.VERSION.SDK_INT >= 23 && !hasScanPermission()) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, REQ_LEGACY_LOCATION);
            return;
        }
        discoveryPermissionFlow = false;
        performDiscovery();
    }

    private void requestScanPermissionForDiscovery() {
        if (Build.VERSION.SDK_INT >= 31 && !hasScanPermission()) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_SCAN}, REQ_BT);
        } else if (Build.VERSION.SDK_INT >= 23 && Build.VERSION.SDK_INT < 31 && !hasScanPermission()) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, REQ_LEGACY_LOCATION);
        } else {
            discoveryPermissionFlow = false;
            performDiscovery();
        }
    }

    private void performDiscovery() {
        if (adapter == null || !hasBtPermission() || !hasScanPermission()) {
            append("סריקה לא התחילה: חסרה הרשאת Bluetooth מתאימה.");
            showReport();
            return;
        }
        try {
            discovered.clear();
            if (adapter.isDiscovering()) adapter.cancelDiscovery();
            boolean started = adapter.startDiscovery();
            append(started ? "בקשת סריקה נשלחה." : "המערכת לא התחילה סריקה. בדוק Bluetooth והגדרות מערכת.");
        } catch (SecurityException e) {
            append("הסריקה נחסמה: " + e.getMessage());
        }
        showReport();
    }

    private void appendAudioInventory() {
        if (audioManager == null) return;
        line("");
        line("כל התקני שמע שמחוברים כעת:");
        appendAudio(audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS), "יציאה");
        appendAudio(audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS), "כניסה");
    }

    private void refreshCommunicationDevices() {
        if (audioManager == null || routeSpinner == null) return;
        communicationDevices.clear();
        List<String> labels = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 31) {
            communicationDevices.addAll(audioManager.getAvailableCommunicationDevices());
            for (AudioDeviceInfo d : communicationDevices) {
                labels.add(d.getProductName() + " · " + audioType(d.getType()) + " · ID " + d.getId());
            }
            AudioDeviceInfo current = audioManager.getCommunicationDevice();
            append("התקני תקשורת זמינים: " + communicationDevices.size() +
                (current == null ? " · אין נתיב תקשורת שנבחר כעת." : " · נבחר כעת: " + current.getProductName()));
        } else {
            labels.add("נדרש Android 12 ומעלה ל-API זה");
            append("setCommunicationDevice זמין מ-API 31.");
        }
        if (labels.isEmpty()) labels.add("לא נמצאו התקני תקשורת זמינים");
        routeSpinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, labels));
        showReport();
    }

    private void selectCommunicationDevice() {
        if (Build.VERSION.SDK_INT < 31 || audioManager == null) {
            append("בחירת נתיב תקשורת דורשת Android 12 ומעלה.");
            showReport();
            return;
        }
        int index = routeSpinner.getSelectedItemPosition();
        if (index < 0 || index >= communicationDevices.size()) {
            append("אין התקן תקשורת מתאים לבחירה.");
            showReport();
            return;
        }
        AudioDeviceInfo device = communicationDevices.get(index);
        try {
            if (!communicationModeChanged) {
                previousAudioMode = audioManager.getMode();
                communicationModeChanged = true;
            }
            audioManager.setMode(AudioManager.MODE_IN_COMMUNICATION);
            boolean accepted = audioManager.setCommunicationDevice(device);
            append("בקשת ניתוב ל-" + device.getProductName() + ": " + (accepted ? "התקבלה; יש לאמת בפועל." : "נדחתה."));
            new android.os.Handler(getMainLooper()).postDelayed(() -> {
                AudioDeviceInfo actual = audioManager.getCommunicationDevice();
                append("התקן תקשורת שנבחר לפי Android: " +
                    (actual == null ? "לא דווח התקן נבחר." : actual.getProductName() + " · " + audioType(actual.getType())));
                appendAudio(audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS), "כניסות שמע לאחר בחירת נתיב");
                showReport();
            }, 700);
        } catch (Exception e) {
            append("שגיאה בבחירת נתיב: " + e.getMessage());
        }
        showReport();
    }

    private void clearCommunicationDevice() {
        if (Build.VERSION.SDK_INT >= 31 && audioManager != null) {
            audioManager.clearCommunicationDevice();
            restorePreviousAudioMode();
            append("ניקיתי את בחירת נתיב התקשורת של האפליקציה.");
        }
        showReport();
    }

    private void playTestTone() {
        if (audioManager == null) return;
        try {
            int rate = 16000;
            int samples = rate;
            short[] data = new short[samples];
            for (int i = 0; i < samples; i++) {
                data[i] = (short)(Math.sin(2.0 * Math.PI * 440.0 * i / rate) * 3500);
            }
            AudioTrack track = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build())
                .setAudioFormat(new AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(rate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build())
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(data.length * 2)
                .build();
            track.write(data, 0, data.length);
            track.setVolume(0.18f);
            if (testTrack != null) {
                if (testTrackRouteListener != null) {
                    try { testTrack.removeOnRoutingChangedListener(testTrackRouteListener); } catch (Exception ignored) {}
                }
                try { testTrack.stop(); } catch (Exception ignored) {}
                try { testTrack.release(); } catch (Exception ignored) {}
            }
            AtomicReference<String> lastRoute = new AtomicReference<>();
            testTrackRouteListener = router -> appendRouteIfChanged(
                "שינוי נתיב יציאת AudioTrack", router.getRoutedDevice(), "יציאה", lastRoute);
            track.addOnRoutingChangedListener(testTrackRouteListener, mainHandler);
            testTrack = track;
            track.play();
            append("הושמע צליל בדיקה קצר. מעקב שינויי נתיב פעיל בזמן ההשמעה.");
            mainHandler.postDelayed(() -> {
                if (testTrack == track) {
                    appendRouteIfChanged("נתיב יציאת AudioTrack בפועל בזמן השמעה",
                        track.getRoutedDevice(), "יציאה", lastRoute);
                }
            }, 250);
            mainHandler.postDelayed(() -> {
                if (testTrack == track) {
                    testTrack = null;
                    if (testTrackRouteListener != null) {
                        try { track.removeOnRoutingChangedListener(testTrackRouteListener); } catch (Exception ignored) {}
                        testTrackRouteListener = null;
                    }
                    try { track.stop(); } catch (Exception ignored) {}
                    track.release();
                }
            }, 1200);
        } catch (Exception e) {
            append("לא ניתן להשמיע צליל בדיקה: " + e.getMessage());
        }
        showReport();
    }

    private void requestMicPermissionAndTest() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
        } else runMicTest();
    }

    private void runMicTest() {
        if (micRunning) return;
        micRunning = true;
        new Thread(() -> {
            int rate = 16000;
            int min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            if (min <= 0) {
                runOnUiThread(() -> { append("לא ניתן ליצור חוצץ להקלטת בדיקה."); showReport(); micRunning = false; });
                return;
            }
            AudioRecord recorder = null;
            AudioRouting.OnRoutingChangedListener routeListener = null;
            try {
                recorder = new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, rate,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(min, 4096));
                if (recorder.getState() != AudioRecord.STATE_INITIALIZED) throw new IllegalStateException("AudioRecord לא אותחל");
                audioRecord = recorder;
                AtomicReference<String> lastRoute = new AtomicReference<>();
                routeListener = router -> {
                    AudioDeviceInfo routed = router.getRoutedDevice();
                    runOnUiThread(() -> appendRouteIfChanged(
                        "שינוי נתיב כניסת AudioRecord", routed, "כניסה", lastRoute));
                };
                recorder.addOnRoutingChangedListener(routeListener, new Handler(getMainLooper()));
                short[] buffer = new short[1024];
                long sumSquares = 0;
                long count = 0;
                recorder.startRecording();
                long end = System.currentTimeMillis() + 3000;
                long routeDeadline = System.currentTimeMillis() + 750;
                boolean routeReported = false;
                while (System.currentTimeMillis() < end && micRunning) {
                    int n = recorder.read(buffer, 0, buffer.length);
                    if (!routeReported) {
                        AudioDeviceInfo routedInput = recorder.getRoutedDevice();
                        if (routedInput != null || System.currentTimeMillis() >= routeDeadline) {
                            runOnUiThread(() -> appendRouteIfChanged(
                                "נתיב כניסת AudioRecord בפועל בזמן הקלטה",
                                routedInput, "כניסה", lastRoute));
                            routeReported = true;
                        }
                    }
                    if (n > 0) {
                        for (int i = 0; i < n; i++) {
                            long x = buffer[i];
                            sumSquares += x * x;
                        }
                        count += n;
                    }
                }
                final double rms = count == 0 ? 0 : Math.sqrt((double)sumSquares / count);
                runOnUiThread(() -> {
                    append("בדיקת מיקרופון הסתיימה. רמת RMS: " + String.format(Locale.US, "%.1f", rms) +
                        " (נמדד מקומית בלבד; לא נשמרה הקלטה).");
                    showReport();
                });
            } catch (Exception e) {
                runOnUiThread(() -> { append("בדיקת מיקרופון נכשלה: " + e.getMessage()); showReport(); });
            } finally {
                micRunning = false;
                if (recorder != null) {
                    if (routeListener != null) {
                        try { recorder.removeOnRoutingChangedListener(routeListener); } catch (Exception ignored) {}
                    }
                    try { recorder.stop(); } catch (Exception ignored) {}
                    recorder.release();
                }
                audioRecord = null;
            }
        }, "PhoneLink-Mic-Test").start();
    }

    private void appendRouteIfChanged(String label, AudioDeviceInfo device, String direction,
                                      AtomicReference<String> lastRoute) {
        String description = describeRoutedDevice(device, direction);
        String previous = lastRoute.getAndSet(description);
        if (!description.equals(previous)) {
            append(label + ": " + description);
            showReport();
        }
    }

    private void restorePreviousAudioMode() {
        if (!communicationModeChanged || audioManager == null) return;
        try {
            if (audioManager.getMode() == AudioManager.MODE_IN_COMMUNICATION && previousAudioMode >= 0) {
                audioManager.setMode(previousAudioMode);
                append("מצב השמע הקודם שוחזר: " + previousAudioMode + ".");
            } else {
                append("מצב השמע לא שוחזר אוטומטית כי מצב Android השתנה מאז בקשת הניתוב.");
            }
        } catch (Exception e) {
            append("לא ניתן לשחזר את מצב השמע הקודם: " + e.getMessage());
        } finally {
            communicationModeChanged = false;
            previousAudioMode = -1;
        }
    }

    private void appendAudio(AudioDeviceInfo[] devices, String direction) {
        line(direction + " (" + devices.length + "):");
        for (AudioDeviceInfo d : devices) {
            line("• " + d.getProductName() + " · " + audioType(d.getType()) +
                " · מקור: " + d.isSource() + " · יעד: " + d.isSink());
        }
    }

    private String describeRoutedDevice(AudioDeviceInfo device, String direction) {
        if (device == null) return AudioRouteDescription.unavailable(direction);
        return AudioRouteDescription.describe(
            String.valueOf(device.getProductName()),
            audioType(device.getType()),
            device.isSource(),
            device.isSink());
    }

    private String audioType(int type) {
        switch (type) {
            case AudioDeviceInfo.TYPE_BLUETOOTH_SCO: return "Bluetooth SCO/HFP (שיחות)";
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP: return "Bluetooth A2DP (מדיה)";
            case AudioDeviceInfo.TYPE_BUILTIN_MIC: return "מיקרופון מובנה";
            case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER: return "רמקול מובנה";
            case AudioDeviceInfo.TYPE_BUILTIN_EARPIECE: return "אפרכסת";
            case AudioDeviceInfo.TYPE_WIRED_HEADSET: return "אוזניות חוטיות עם מיקרופון";
            default: return "סוג שמע " + type;
        }
    }

    private void requestPeerUuidCheck(BluetoothDevice device) {
        String key = null;
        try {
            ParcelUuid[] cached = device.getUuids();
            if (cached != null && cached.length > 0) appendPeerUuidReport(device, cached, "UUID שמורים");
            else append("UUID של " + safeName(device) + ": אין מידע שמור עדיין; נשלחת בקשת SDP.");
            key = device.getAddress();
            if (uuidQuarantinedPeers.contains(key)) {
                append("בקשת SDP עבור " + safeName(device) + " נדחתה: כבר התקבלה או בוטלה בקשת SDP עבור התקן זה בתהליך הנוכחי, ולא ניתן לזהות תשובות כפולות. הפעלה מחדש מאפסת את ההסגר.");
                return;
            }
            if (uuidRequests.add(key)) {
                boolean started = device.fetchUuidsWithSdp();
                if (started) {
                    final String requestKey = key;
                    final long requestGeneration = diagnosticsGeneration;
                    Runnable timeout = () -> {
                        if (requestGeneration != diagnosticsGeneration) return;
                        uuidRequests.remove(requestKey);
                        uuidTimeouts.remove(requestKey);
                        uuidQuarantinedPeers.add(requestKey);
                        append("לא התקבלה תשובת SDP עבור " + safeName(device) +
                            " בתוך 15 שניות. אין להסיק מכך שאין תמיכה; ההתקן נכנס להסגר עד להפעלה מחדש של האפליקציה.");
                        showReport();
                    };
                    uuidTimeouts.put(key, timeout);
                    mainHandler.postDelayed(timeout, 15000);
                    append("בקשת גילוי שירותי SDP עבור " + safeName(device) + ": נשלחה; ממתין עד 15 שניות.");
                } else {
                    uuidRequests.remove(key);
                    append("בקשת גילוי שירותי SDP עבור " + safeName(device) + " לא התחילה; ניתן לנסות שוב.");
                }
            } else {
                append("בקשת SDP עבור " + safeName(device) + " כבר ממתינה לתוצאה.");
            }
        } catch (SecurityException e) {
            if (key != null) uuidRequests.remove(key);
            append("אין הרשאה לקרוא UUID של " + safeName(device) + ": " + e.getMessage());
        }
    }

    private void appendPeerUuidReport(BluetoothDevice device, ParcelUuid[] uuids, String source) {
        append("");
        append(source + " של " + safeName(device) + ":");
        if (uuids == null) {
            append("לא התקבלה רשימת UUID (ייתכן timeout או כשל SDP). אין להסיק מכך שאין תמיכה.");
            return;
        }
        if (uuids.length == 0) {
            append("גילוי SDP הסתיים ללא UUID. גם זו אינה הוכחה מוחלטת שאין תמיכה.");
            return;
        }
        boolean hfpAg = false, hfpHf = false, hspAg = false, hspHs = false, headsetClass = false, a2dpSink = false;
        List<String> observedUuids = new ArrayList<>();
        for (ParcelUuid parcelUuid : uuids) {
            String id = parcelUuid.toString().toLowerCase(Locale.US);
            observedUuids.add(id);
            String label = BluetoothServiceUuid.label(id);
            hfpAg |= BluetoothServiceUuid.isHfpAudioGateway(id);
            hfpHf |= BluetoothServiceUuid.isHfpHandsFree(id);
            hspAg |= BluetoothServiceUuid.isHspAudioGateway(id);
            hspHs |= BluetoothServiceUuid.isHspHeadset(id);
            headsetClass |= BluetoothServiceUuid.isHeadsetServiceClass(id);
            a2dpSink |= BluetoothServiceUuid.isA2dpSink(id);
            append("• " + id + " — " + label);
        }
        try {
            String peerKey = device.getAddress();
            peerUuidEvidence.record(peerKey, observedUuids);
            peerDisplayNames.put(peerKey, safeName(device));
        } catch (SecurityException ignored) {
            append("לא ניתן לשמור שיוך UUID להתקן: חסרה הרשאת גישה לכתובת Bluetooth.");
        }
        remoteHfpAgAdvertised |= hfpAg;
        remoteHfpHfAdvertised |= hfpHf;
        remoteHspAgAdvertised |= hspAg;
        remoteHspHsAdvertised |= hspHs;
        if (hfpAg || hspAg) append("ממצא: ההתקן מפרסם תפקיד Audio Gateway; זה סימן חיובי לטלפון שמולו הנגן אמור להיות Hands-Free.");
        if (hfpHf) append("ממצא: ההתקן מפרסם HFP Hands-Free (0x111E); זה סימן חיובי לאוזניות HFP.");
        if (hspHs) append("ממצא: ההתקן מפרסם HSP Headset - HS (0x1131).");
        if (headsetClass) append("ממצא: ההתקן מפרסם Headset service class (0x1108); UUID זה לבדו אינו מזהה בוודאות את תפקיד HSP HS.");
        if (a2dpSink) append("ממצא: ההתקן מפרסם A2DP Sink, תפקיד נפוץ באוזניות מדיה.");
        append("הערה: UUID מסייע לזהות תפקידים שההתקן מפרסם, אך אינו מוכיח שחיבור, שמע דו-כיווני או עבודה בו-זמנית יתאפשרו.");
    }

    private void copyReport() {
        android.content.ClipboardManager clipboard = (android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
        if (clipboard == null) return;
        clipboard.setPrimaryClip(ClipData.newPlainText("PhoneLink diagnostic report", buildReportText()));
        Toast.makeText(this, "דוח האבחון הועתק", Toast.LENGTH_SHORT).show();
    }

    private String safeName(BluetoothDevice d) {
        try {
            String name = d.getName();
            return name == null || name.trim().isEmpty() ? "מכשיר Bluetooth" : name;
        } catch (Exception e) { return "מכשיר Bluetooth"; }
    }
    private void line(String s) { report.append(s).append('\n'); }
    private void append(String s) { report.append(s).append('\n'); }
    private String buildReportText() {
        StringBuilder peerSummary = new StringBuilder();
        peerSummary.append("\nראיות SDP לפי התקן (כתובות מוסתרות):\n");
        if (peerUuidEvidence.peerCount() == 0) {
            peerSummary.append("עדיין אין תוצאות SDP שנקשרו להתקן.\n");
        } else {
            for (Map.Entry<String, String> entry : peerDisplayNames.entrySet()) {
                Set<String> ids = peerUuidEvidence.snapshot(entry.getKey());
                if (ids.isEmpty()) continue;
                peerSummary.append("• ").append(entry.getValue()).append(": ");
                boolean first = true;
                for (String id : ids) {
                    if (!first) peerSummary.append(", ");
                    peerSummary.append(BluetoothServiceUuid.label(id));
                    first = false;
                }
                peerSummary.append('\n');
            }
        }
        return report.toString() + peerSummary.toString() + "\n" + HfpEvidenceSummary.format(
            remoteHfpAgAdvertised,
            remoteHfpHfAdvertised,
            remoteHspAgAdvertised,
            remoteHspHsAdvertised,
            localHeadsetStateText,
            localScoStateText
        );
    }
    private void showReport() { if (output != null) output.setText(buildReportText()); }

    @Override protected void onDestroy() {
        super.onDestroy();
        micRunning = false;
        if (testTrack != null) {
            AudioTrack activeTrack = testTrack;
            testTrack = null;
            if (testTrackRouteListener != null) {
                try { activeTrack.removeOnRoutingChangedListener(testTrackRouteListener); } catch (Exception ignored) {}
                testTrackRouteListener = null;
            }
            try { activeTrack.stop(); } catch (Exception ignored) {}
            try { activeTrack.release(); } catch (Exception ignored) {}
        }
        for (Runnable timeout : uuidTimeouts.values()) mainHandler.removeCallbacks(timeout);
        uuidTimeouts.clear();
        if (profileProxyTimeout != null) mainHandler.removeCallbacks(profileProxyTimeout);
        profileProxyTimeout = null;
        profileProxyRequests.reset();
        profilesRequested = false;
        uuidRequests.clear();
        try { if (adapter != null && adapter.isDiscovering()) adapter.cancelDiscovery(); } catch (Exception ignored) {}
        if (receiverRegistered) {
            try { unregisterReceiver(discoveryReceiver); } catch (Exception ignored) {}
        }
        if (audioManager != null && audioDeviceCallback != null) {
            try { audioManager.unregisterAudioDeviceCallback(audioDeviceCallback); } catch (Exception ignored) {}
        }
        if (Build.VERSION.SDK_INT >= 31 && audioManager != null) {
            if (communicationListener != null) {
                try { audioManager.removeOnCommunicationDeviceChangedListener(communicationListener); } catch (Exception ignored) {}
            }
            try { audioManager.clearCommunicationDevice(); } catch (Exception ignored) {}
            restorePreviousAudioMode();
        }
        try {
            if (adapter != null && headsetProxy != null) adapter.closeProfileProxy(BluetoothProfile.HEADSET, headsetProxy);
            if (adapter != null && a2dpProxy != null) adapter.closeProfileProxy(BluetoothProfile.A2DP, a2dpProxy);
        } catch (Exception ignored) {}
    }
}