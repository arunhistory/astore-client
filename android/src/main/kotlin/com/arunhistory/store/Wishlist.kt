package com.arunhistory.store

import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString

// 20 §7.1：ほしいもの。発売前の製品は事前登録（§7.2・Preregistration.kt）を使う。

@Serializable
private data class WishApp(val slug: String)

@Serializable
private data class WishPage(val items: List<WishApp> = emptyList())

enum class ListButton { LOGIN, ADD, REMOVE, HIDDEN }

object ListPolicy {
    // ほしいものは公開中の製品だけ。発売前は事前登録のボタン、下書きは出さない。
    fun wish(
        status: String,
        loggedIn: Boolean,
        saved: Boolean?,
    ): ListButton =
        when {
            status != "published" -> ListButton.HIDDEN
            !loggedIn -> ListButton.LOGIN
            saved == null -> ListButton.HIDDEN
            saved -> ListButton.REMOVE
            else -> ListButton.ADD
        }

    fun preregistration(
        status: String,
        loggedIn: Boolean,
        registered: String?,
    ): ListButton =
        when {
            status != "coming_soon" -> ListButton.HIDDEN
            !loggedIn -> ListButton.LOGIN
            registered == null -> ListButton.ADD
            else -> ListButton.REMOVE
        }
}

internal fun StoreApi.wished(slug: String): Boolean = json.decodeFromString<WishPage>(call("/v1/wishlist")).items.any { it.slug == slug }

internal fun StoreApi.wish(
    slug: String,
    on: Boolean,
) {
    call("/v1/wishlist/$slug", method = if (on) "PUT" else "DELETE", allowAnySuccess = true)
}

@Composable
fun WishlistButton(
    activity: MainActivity,
    app: AppDetail,
) {
    val api = (activity.application as StoreApplication).api
    val owner = activity.state.me?.id
    var saved by remember(app.slug, owner) { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(app.slug, owner) {
        if (owner != null && app.status == "published") activity.task({ api.wished(app.slug) }) { saved = it }
    }
    if (!SupportPolicy.allowed(activity.state.me?.status, StoreAction.LISTS)) return
    when (ListPolicy.wish(app.status, owner != null, saved)) {
        ListButton.HIDDEN -> Unit
        ListButton.LOGIN ->
            OutlinedButton(onClick = { activity.requireLogin() }) { Text(stringResource(R.string.wish_add)) }
        ListButton.ADD ->
            OutlinedButton(enabled = !activity.state.busy, onClick = {
                activity.task({ api.wish(app.slug, true) }) { saved = true }
            }) { Text(stringResource(R.string.wish_add)) }
        ListButton.REMOVE ->
            OutlinedButton(enabled = !activity.state.busy, onClick = {
                activity.task({ api.wish(app.slug, false) }) { saved = false }
            }) { Text(stringResource(R.string.wish_remove)) }
    }
}
