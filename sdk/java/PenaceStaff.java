package com.arunhistory.penace.staff;

import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Binder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.RemoteException;
import android.util.Base64;

import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * 運営用アカウントかどうかを PenACE.oc のストアアプリに聞く（サーバーの設計 23 §2.14・28）。
 * このファイル 1 つを各アプリに写して使う。外の部品は要らない。中身を変えるときは astore-client の sdk/java を直して写し直す。
 *
 * 答えは「本物のストアアプリ（署名を確かめる）」からだけ受け取り、宛先（自分のパッケージ名）・種類・期限を見る。
 * ストアが無い・ログインしていない・古い・通信できないときは false。前に確かめた答えは、券の期限までは使える。
 */
public final class PenaceStaff {
    public interface Listener {
        /** 画面のスレッドで 1 回だけ呼ぶ。 */
        void onResult(boolean staff);
    }

    static final String STORE = "com.arunhistory.store";
    static final String STORE_CERT = "fde9a3cd085bca333e048bd3d5c08509b383a4bd2c828523b72cdd1dce65033a";
    private static final String SERVICE = "com.arunhistory.store.services.IPenaceServices";
    private static final String CALLBACK = "com.arunhistory.store.services.IPenaceCallback";
    /** IPenaceServices の 3 番目の関数（getLicense）。AIDL は後ろに足すだけなので番号は変わらない。 */
    private static final int GET_LICENSE = IBinder.FIRST_CALL_TRANSACTION + 2;
    private static final long TIMEOUT_MS = 20_000;
    private static final String PREFS = "penace_staff";
    private static final int OK = 0;
    private static final int NOT_SIGNED_IN = 1;
    private static final int OFFLINE = 3;
    private static final int NOT_ENTITLED = 4;

    private PenaceStaff() {
    }

    /** 前に確かめた答え。起動してすぐの画面はこれで決め、続けて check を呼ぶ。 */
    public static boolean cached(Context context) {
        SharedPreferences prefs = prefs(context);
        return valid(prefs.getLong("checked", 0), prefs.getLong("until", 0), System.currentTimeMillis() / 1000);
    }

    static boolean valid(long checked, long until, long now) {
        // 端末の時計を戻して延ばすことはできない。
        return until > now && checked <= now + 300;
    }

    /** ストアに聞き直す。 */
    public static void check(final Context any, final Listener listener) {
        final Context context = any.getApplicationContext();
        final Handler main = new Handler(Looper.getMainLooper());
        if (Build.VERSION.SDK_INT < 26 || !genuineStore(context)) {
            save(context, 0);
            main.post(() -> listener.onResult(false));
            return;
        }
        final Call call = new Call(context, main, listener);
        Intent intent = new Intent("com.arunhistory.store.services.BIND").setPackage(STORE);
        boolean bound;
        try {
            bound = context.bindService(intent, call, Context.BIND_AUTO_CREATE);
        } catch (RuntimeException e) {
            bound = false;
        }
        call.bound = true; // 失敗のときも unbind が要る（Android の決まり）
        if (bound) {
            main.postDelayed(call.timeout, TIMEOUT_MS);
        } else {
            call.finish(OFFLINE, null);
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static void save(Context context, long until) {
        prefs(context).edit().putLong("until", until).putLong("checked", System.currentTimeMillis() / 1000).apply();
    }

    /** 券の期限（Unix 秒）。運営用でなければ 0。 */
    static long staffUntil(String payload, String pkg, long now) {
        try {
            JSONObject claims = new JSONObject(payload);
            boolean ok = "license".equals(claims.optString("typ")) && pkg.equals(claims.optString("aud"))
                    && Boolean.TRUE.equals(claims.opt("staff")) && claims.getLong("exp") > now;
            return ok ? claims.getLong("exp") : 0;
        } catch (org.json.JSONException e) {
            return 0;
        }
    }

    private static String payload(String json) {
        try {
            String[] parts = new JSONObject(json).getString("token").split("\\.");
            return parts.length == 3
                    ? new String(Base64.decode(parts[1], Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP), StandardCharsets.UTF_8)
                    : "";
        } catch (org.json.JSONException | IllegalArgumentException | NullPointerException e) {
            return "";
        }
    }

    @SuppressWarnings("deprecation")
    private static boolean genuineStore(Context context) {
        try {
            Signature[] signers;
            if (Build.VERSION.SDK_INT >= 28) {
                PackageInfo info = context.getPackageManager().getPackageInfo(STORE, PackageManager.GET_SIGNING_CERTIFICATES);
                signers = info.signingInfo == null ? null : info.signingInfo.getApkContentsSigners();
            } else {
                signers = context.getPackageManager().getPackageInfo(STORE, PackageManager.GET_SIGNATURES).signatures;
            }
            if (signers == null || signers.length != 1) {
                return false;
            }
            StringBuilder hex = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(signers[0].toByteArray())) {
                hex.append(String.format("%02x", b));
            }
            return STORE_CERT.contentEquals(hex);
        } catch (PackageManager.NameNotFoundException | java.security.NoSuchAlgorithmException | RuntimeException e) {
            return false;
        }
    }

    private static final class Call implements ServiceConnection {
        final Context context;
        final Handler main;
        final Listener listener;
        final Runnable timeout = () -> finish(OFFLINE, null);
        boolean bound;
        private boolean done;

        Call(Context context, Handler main, Listener listener) {
            this.context = context;
            this.main = main;
            this.listener = listener;
        }

        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            Binder callback = new Binder() {
                @Override
                protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
                    if (code != IBinder.FIRST_CALL_TRANSACTION) {
                        return super.onTransact(code, data, reply, flags);
                    }
                    data.enforceInterface(CALLBACK);
                    final int result = data.readInt();
                    final String json = data.readString();
                    if (data.readInt() != 0) {
                        PendingIntent.CREATOR.createFromParcel(data);
                    }
                    main.post(() -> finish(result, json));
                    return true;
                }
            };
            callback.attachInterface(null, CALLBACK);
            Parcel data = Parcel.obtain();
            Parcel reply = Parcel.obtain();
            try {
                data.writeInterfaceToken(SERVICE);
                data.writeStrongBinder(callback);
                service.transact(GET_LICENSE, data, reply, 0);
                reply.readException();
            } catch (RemoteException | RuntimeException e) {
                finish(OFFLINE, null);
            } finally {
                data.recycle();
                reply.recycle();
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            finish(OFFLINE, null);
        }

        @Override
        public void onNullBinding(ComponentName name) {
            finish(OFFLINE, null);
        }

        /** 画面のスレッドだけで動く。 */
        void finish(int code, String json) {
            if (done) {
                return;
            }
            done = true;
            main.removeCallbacks(timeout);
            if (bound) {
                try {
                    context.unbindService(this);
                } catch (RuntimeException ignored) {
                    // つながらなかったとき
                }
            }
            // 通信できないだけなら前の答えを期限まで残す。はっきり違うと分かったら消す。
            if (code == OK || code == NOT_SIGNED_IN || code == NOT_ENTITLED) {
                save(context, code == OK ? staffUntil(payload(json), context.getPackageName(), System.currentTimeMillis() / 1000) : 0);
            }
            listener.onResult(cached(context));
        }
    }
}
