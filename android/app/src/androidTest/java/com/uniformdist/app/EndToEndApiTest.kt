package com.uniformdist.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniformdist.app.data.api.ApiConfig
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

/**
 * End-to-end test that calls the real backend.
 *
 * Requirements:
 * - Real Cloud Function URLs configured in ApiConfig
 * - Internet access from the test device/emulator
 * - Backend functions deployed and running
 */
@RunWith(AndroidJUnit4::class)
class EndToEndApiTest {

    private lateinit var client: OkHttpClient

    @Before
    fun setUp() {
        client = OkHttpClient.Builder()
            .connectTimeout(60, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    @Test
    fun testConfirmMatchEndpointReachable() {
        val body = """{}""".toRequestBody("application/json".toMediaType())
        val request = Request.Builder()
            .url(ApiConfig.CONFIRM_MATCH_URL)
            .post(body)
            .build()

        val response = client.newCall(request).execute()
        val responseBody = response.body?.string() ?: ""

        assertEquals("Should return 400 for missing fields", 400, response.code)
        assertTrue("Error should mention missing fields", responseBody.contains("Missing"))
    }

    @Test
    fun testAddNewItemEndpointReachable() {
        val body = """{}""".toRequestBody("application/json".toMediaType())
        val request = Request.Builder()
            .url(ApiConfig.ADD_NEW_ITEM_URL)
            .post(body)
            .build()

        val response = client.newCall(request).execute()
        val responseBody = response.body?.string() ?: ""

        assertEquals("Should return 400 for missing fields", 400, response.code)
        assertTrue("Error should mention missing fields", responseBody.contains("Missing"))
    }
}
