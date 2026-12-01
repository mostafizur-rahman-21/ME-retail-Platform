package com.example.core

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.squareup.moshi.FromJson
import com.squareup.moshi.JsonReader
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Locale
import java.util.concurrent.TimeUnit

private val Context.appConfigDataStore by preferencesDataStore(name = "me_platform_config")

data class RuntimeEndpoints(
    val apiBaseUrl: String = AppConfig.DEFAULT_API_BASE_URL,
    val paymentGatewayUrl: String = AppConfig.DEFAULT_PAYMENT_GATEWAY_URL
)

object AppConfig {
    const val DEFAULT_API_BASE_URL = "https://api.mostafizur-rahman.online/api"
    const val DEFAULT_PAYMENT_GATEWAY_URL = "https://pay.mostafizur-rahman.online"
    const val ADMIN_EMAIL = "admin@mostafizur-rahman.online"
    const val DEFAULT_ADMIN_PASSWORD = "Admin@123"
    const val DEFAULT_WORKSPACE_ID = "me_central_hub"
    const val DEFAULT_WORKSPACE_JOIN_CODE = "ME-RETAIL-SYNC"
    const val APP_VERSION = "1.0.0"

    private val KEY_API_BASE_URL = stringPreferencesKey("api_base_url")
    private val KEY_PAYMENT_GATEWAY_URL = stringPreferencesKey("payment_gateway_url")
    private val KEY_WORKSPACE_ID = stringPreferencesKey("workspace_id")
    private val KEY_WORKSPACE_JOIN_CODE = stringPreferencesKey("workspace_join_code")

    fun observeEndpoints(context: Context): Flow<RuntimeEndpoints> {
        return context.applicationContext.appConfigDataStore.data.map { prefs ->
            RuntimeEndpoints(
                apiBaseUrl = prefs[KEY_API_BASE_URL]?.takeIf { it.isNotBlank() } ?: DEFAULT_API_BASE_URL,
                paymentGatewayUrl = prefs[KEY_PAYMENT_GATEWAY_URL]?.takeIf { it.isNotBlank() } ?: DEFAULT_PAYMENT_GATEWAY_URL
            )
        }
    }

    fun observeWorkspaceConfig(context: Context): Flow<Pair<String, String>> {
        return context.applicationContext.appConfigDataStore.data.map { prefs ->
            val wsId = prefs[KEY_WORKSPACE_ID]?.takeIf { it.isNotBlank() } ?: DEFAULT_WORKSPACE_ID
            val joinCode = prefs[KEY_WORKSPACE_JOIN_CODE]?.takeIf { it.isNotBlank() } ?: DEFAULT_WORKSPACE_JOIN_CODE
            wsId to joinCode
        }
    }

    suspend fun saveWorkspaceConfig(context: Context, workspaceId: String, joinCode: String) {
        val cleanId = workspaceId.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { DEFAULT_WORKSPACE_ID }
        val cleanCode = joinCode.trim().ifBlank { DEFAULT_WORKSPACE_JOIN_CODE }
        context.applicationContext.appConfigDataStore.edit { prefs ->
            prefs[KEY_WORKSPACE_ID] = cleanId
            prefs[KEY_WORKSPACE_JOIN_CODE] = cleanCode
        }
    }

    suspend fun saveEndpoints(context: Context, apiBaseUrl: String, paymentGatewayUrl: String) {
        context.applicationContext.appConfigDataStore.edit { prefs ->
            prefs[KEY_API_BASE_URL] = apiBaseUrl.trim().trimEnd('/')
            prefs[KEY_PAYMENT_GATEWAY_URL] = paymentGatewayUrl.trim().trimEnd('/')
        }
    }
}

/**
 * PRD Section 7: MySQL Decimal String Resilience
 * Defensive helpers accepting Number, decimal String (e.g., "500.00"), or null without type cast exceptions.
 */
object DecimalParser {
    fun toDouble(value: Any?, fallback: Double = 0.0): Double {
        return toNullableDouble(value) ?: fallback
    }

    fun toNullableDouble(value: Any?): Double? {
        return when (value) {
            null -> null
            is Number -> value.toDouble()
            is String -> value.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()
            else -> null
        }
    }
}

class ResilientDoubleAdapter {
    @FromJson
    fun fromJson(reader: JsonReader): Double {
        return when (reader.peek()) {
            JsonReader.Token.NUMBER -> reader.nextDouble()
            JsonReader.Token.STRING -> reader.nextString().trim().toDoubleOrNull() ?: 0.0
            JsonReader.Token.NULL -> {
                reader.nextNull<Unit>()
                0.0
            }
            else -> {
                reader.skipValue()
                0.0
            }
        }
    }
}

fun formatInr(amount: Double): String {
    val format = NumberFormat.getNumberInstance(Locale("en", "IN")).apply {
        minimumFractionDigits = if (amount % 1.0 == 0.0) 0 else 2
        maximumFractionDigits = 2
    }
    return "₹${format.format(amount)}"
}

data class GatewayCheckoutResponse(
    val gatewayOrderId: String,
    val checkoutUrl: String,
    val upiIntentUri: String,
    val remoteCreated: Boolean,
    val statusNote: String
)

object UpiGatewayClient {
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    val moshi: Moshi by lazy {
        Moshi.Builder()
            .add(ResilientDoubleAdapter())
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    suspend fun createCheckoutOrder(
        gatewayBaseUrl: String,
        targetUpiId: String,
        merchantName: String,
        amount: Double,
        retailerName: String,
        phone: String,
        orderRef: String
    ): GatewayCheckoutResponse = withContext(Dispatchers.IO) {
        val cleanBase = gatewayBaseUrl.trim().trimEnd('/').ifBlank { AppConfig.DEFAULT_PAYMENT_GATEWAY_URL }
        val amtFormatted = String.format(Locale.US, "%.2f", amount)
        val upiDeepLink = UpiDeepLinkBuilder.buildUpiIntentUri(
            upiId = targetUpiId,
            merchantName = merchantName,
            transactionRef = orderRef,
            amount = amount,
            note = "ME Retail Payment $orderRef"
        ).toString()

        val fallbackCheckoutUrl =
            "$cleanBase/?order_id=$orderRef&pa=${android.net.Uri.encode(targetUpiId)}&am=$amtFormatted&pn=${android.net.Uri.encode(merchantName)}"

        val payload = JSONObject().apply {
            put("order_id", orderRef)
            put("amount", amtFormatted)
            put("upi_id", targetUpiId)
            put("pa", targetUpiId)
            put("pn", merchantName)
            put("customer_name", retailerName)
            put("customer_phone", phone)
            put("note", "ME Retail Khata Settlement")
        }.toString()

        val request = Request.Builder()
            .url("$cleanBase/api/orders")
            .header("Accept", "application/json")
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        return@withContext try {
            httpClient.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (response.isSuccessful && bodyStr.isNotBlank()) {
                    val json = runCatching { JSONObject(bodyStr) }.getOrNull()
                    val dataObj = json?.optJSONObject("data")
                    val checkoutUrl = listOfNotNull(
                        json?.optString("checkout_url")?.takeIf { it.isNotBlank() && it != "null" },
                        json?.optString("payment_url")?.takeIf { it.isNotBlank() && it != "null" },
                        json?.optString("url")?.takeIf { it.isNotBlank() && it != "null" },
                        json?.optString("redirect_url")?.takeIf { it.isNotBlank() && it != "null" },
                        dataObj?.optString("checkout_url")?.takeIf { it.isNotBlank() && it != "null" },
                        dataObj?.optString("payment_url")?.takeIf { it.isNotBlank() && it != "null" },
                        dataObj?.optString("url")?.takeIf { it.isNotBlank() && it != "null" }
                    ).firstOrNull() ?: fallbackCheckoutUrl

                    val intentFromServer = listOfNotNull(
                        json?.optString("upi_intent")?.takeIf { it.startsWith("upi://") },
                        json?.optString("upi_link")?.takeIf { it.startsWith("upi://") },
                        dataObj?.optString("upi_intent")?.takeIf { it.startsWith("upi://") },
                        dataObj?.optString("upi_link")?.takeIf { it.startsWith("upi://") }
                    ).firstOrNull() ?: upiDeepLink

                    val gatewayId = listOfNotNull(
                        json?.optString("gateway_order_id")?.takeIf { it.isNotBlank() && it != "null" },
                        json?.optString("order_id")?.takeIf { it.isNotBlank() && it != "null" },
                        dataObj?.optString("gateway_order_id")?.takeIf { it.isNotBlank() && it != "null" }
                    ).firstOrNull() ?: orderRef

                    GatewayCheckoutResponse(
                        gatewayOrderId = gatewayId,
                        checkoutUrl = checkoutUrl,
                        upiIntentUri = intentFromServer,
                        remoteCreated = true,
                        statusNote = "Gateway session created (Ref: $gatewayId)"
                    )
                } else {
                    GatewayCheckoutResponse(
                        gatewayOrderId = orderRef,
                        checkoutUrl = fallbackCheckoutUrl,
                        upiIntentUri = upiDeepLink,
                        remoteCreated = false,
                        statusNote = "Direct UPI & Gateway Fallback Ready (Server HTTP ${response.code})"
                    )
                }
            }
        } catch (e: Exception) {
            GatewayCheckoutResponse(
                gatewayOrderId = orderRef,
                checkoutUrl = fallbackCheckoutUrl,
                upiIntentUri = upiDeepLink,
                remoteCreated = false,
                statusNote = "Direct NPCI UPI Deep Link Ready (Gateway API: ${e.javaClass.simpleName})"
            )
        }
    }
}
