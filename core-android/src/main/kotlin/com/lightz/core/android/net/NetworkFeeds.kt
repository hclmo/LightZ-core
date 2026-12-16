package com.lightz.core.android.net

import android.content.Context
import com.lightz.core.android.storage.DataStoreKeyValueStore
import com.lightz.core.overview.CalendarFeeds

fun calendarFeeds(context: Context): CalendarFeeds =
    CalendarFeeds(OkHttpNetworkClient(), DataStoreKeyValueStore(context.applicationContext))
