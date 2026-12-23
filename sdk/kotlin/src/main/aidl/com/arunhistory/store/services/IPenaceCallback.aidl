// 15 §6.1：結果は callback で返す。
package com.arunhistory.store.services;

interface IPenaceCallback {
    oneway void onResult(int code, String json, in PendingIntent resolution);
}
