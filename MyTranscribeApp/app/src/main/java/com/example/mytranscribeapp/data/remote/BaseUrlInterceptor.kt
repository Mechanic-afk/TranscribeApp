package com.example.mytranscribeapp.data.remote

import com.example.mytranscribeapp.data.preferences.ServerSettings
import javax.inject.Inject
import javax.inject.Singleton
import okhttp3.Interceptor
import okhttp3.Response

// Подменяет хост и порт в каждом исходящем запросе значениями из настроек пользователя.
@Singleton
class BaseUrlInterceptor @Inject constructor(private val settings: ServerSettings) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val newUrl = original.url.newBuilder()
            .scheme("http")
            .host(settings.host)
            .port(ServerSettings.PORT)
            .build()
        val newRequest = original.newBuilder().url(newUrl).build()
        return chain.proceed(newRequest)
    }
}
