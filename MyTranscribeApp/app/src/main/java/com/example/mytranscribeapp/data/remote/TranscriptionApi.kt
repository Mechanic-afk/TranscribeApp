package com.example.mytranscribeapp.data.remote

import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.http.Body
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part

interface TranscriptionApi {

    @Multipart
    @POST("transcribe")
    suspend fun transcribeAudio(
        @Part file: MultipartBody.Part,
        @Part("separate_vocals") separateVocals: RequestBody,
    ): TranscriptionDto

    @POST("translate")
    suspend fun translate(@Body request: TranslateRequestDto): TranslateResponseDto
}
