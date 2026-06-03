package com.example.mytranscribeapp.presentation

import java.io.EOFException
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import retrofit2.HttpException

fun Throwable.toUserMessage(): String = when (this) {
    is HttpException -> when (code()) {
        413 -> "Файл слишком большой. Максимальный размер — 30 МБ."
        415 -> "Формат файла не поддерживается."
        499 -> "Транскрибация отменена."
        503 -> "Сервер ещё не готов — идёт загрузка модели. Попробуйте через минуту."
        in 500..599 -> "Внутренняя ошибка сервера. Попробуйте позже."
        in 400..499 -> "Ошибка запроса к серверу (код ${code()})."
        else -> "Ошибка сервера (код ${code()})."
    }

    is ConnectException ->
        "Не удалось подключиться к серверу. Проверьте, что сервер запущен и доступен."
    is UnknownHostException ->
        "Сервер не найден. Проверьте подключение к сети."

    is SocketTimeoutException, is InterruptedIOException ->
        "Сервер не отвечает — превышено время ожидания. Попробуйте ещё раз."

    is SocketException, is EOFException ->
        "Соединение с сервером прервано. Проверьте сеть и попробуйте ещё раз."

    is SSLException ->
        "Ошибка защищённого соединения с сервером."

    is IOException ->
        "Проблема с сетью. Проверьте подключение и попробуйте ещё раз."

    else -> message?.takeIf { it.isNotBlank() } ?: "Непредвиденная ошибка."
}
