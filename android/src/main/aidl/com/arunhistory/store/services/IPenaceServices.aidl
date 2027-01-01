// 15 §6.1・20 §9.2・24 §6.2・29 §6：自社アプリから呼ぶ PenACE のサービス。apiVersion 4。
package com.arunhistory.store.services;

import com.arunhistory.store.services.IPenaceCallback;

interface IPenaceServices {
    int apiVersion();
    void getAccountToken(String scope, IPenaceCallback cb);
    void getLicense(IPenaceCallback cb);
    void checkUpdate(IPenaceCallback cb);
    void getServiceKeys(IPenaceCallback cb);
    // apiVersion 2 で追加（20 §9.2）
    void unlockAchievement(String key, IPenaceCallback cb);
    void listAchievements(IPenaceCallback cb);
    void submitScore(String boardKey, long score, IPenaceCallback cb);
    void getLeaderboard(String boardKey, String scope, IPenaceCallback cb);
    void reportCrash(String json, IPenaceCallback cb);
    // apiVersion 3 で追加（24 §6.2）
    void getProducts(String skusCsv, IPenaceCallback cb);
    void getOwned(IPenaceCallback cb);
    void getBalance(String currency, IPenaceCallback cb);
    void spend(String currency, long amount, String requestId, IPenaceCallback cb);
    void purchase(String sku, IPenaceCallback cb);
    // apiVersion 4 で追加（29 §6）
    void getPlans(IPenaceCallback cb);
    void getSubscriptions(IPenaceCallback cb);
    void subscribe(String sku, IPenaceCallback cb);
}
