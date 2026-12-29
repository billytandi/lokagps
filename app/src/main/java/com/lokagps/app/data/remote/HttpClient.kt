package com.lokagps.app.data.remote

import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

internal const val LOKA_USER_AGENT = "LokaGPS/1.0 (Android; com.lokagps.app)"

/** Shared default HTTP client for the public routing and geocoding services. */
internal fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(25, TimeUnit.SECONDS)
    .callTimeout(35, TimeUnit.SECONDS)
    .build()
