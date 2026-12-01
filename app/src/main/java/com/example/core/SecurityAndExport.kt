package com.example.core

import android.net.Uri
import com.example.model.LedgerEntry
import com.example.model.LedgerEntryType
import com.example.model.PlatformAccount
import com.example.model.RetailerKhataSummary
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PasswordHasher {
    private const val SALT = "ME_RETAIL_PLATFORM_V1_"

    fun hash(rawPassword: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest((SALT + rawPassword).toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun matches(rawPassword: String, storedHash: String?): Boolean {
        if (storedHash.isNullOrBlank()) return false
        return hash(rawPassword) == storedHash
    }
}

object UpiDeepLinkBuilder {
    fun buildUpiIntentUri(
        upiId: String,
        merchantName: String,
        transactionRef: String,
        amount: Double,
        note: String = "ME Retail Khata Settlement"
    ): Uri {
        val amtStr = String.format(Locale.US, "%.2f", amount)
        val encodedUri = "upi://pay" +
            "?pa=${Uri.encode(upiId.trim())}" +
            "&pn=${Uri.encode(merchantName.trim().ifBlank { "ME Wholesale" })}" +
            "&tr=${Uri.encode(transactionRef)}" +
            "&tn=${Uri.encode(note)}" +
            "&am=${Uri.encode(amtStr)}" +
            "&cu=INR"
        return Uri.parse(encodedUri)
    }
}

object LedgerExportFormatter {
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())

    fun buildTextStatement(
        retailer: PlatformAccount,
        summary: RetailerKhataSummary,
        entries: List<LedgerEntry>
    ): String {
        val sb = StringBuilder()
        sb.append("========================================\n")
        sb.append("ME RETAIL & DISTRIBUTION — KHATA LEDGER\n")
        sb.append("========================================\n")
        sb.append("Shop: ${retailer.shopName}\n")
        sb.append("Owner: ${retailer.name} (${retailer.phone})\n")
        sb.append("Email: ${retailer.email}\n")
        sb.append("Generated: ${dateFormat.format(Date())}\n")
        sb.append("----------------------------------------\n")
        sb.append("Balance Due: ${formatInr(summary.balanceDue)}\n")
        sb.append("Credit Limit: ${formatInr(summary.creditLimit)}\n")
        sb.append("Available Credit: ${formatInr(summary.availableCredit)}\n")
        sb.append("Total Paid / Credited: ${formatInr(summary.totalCreditedPaid)}\n")
        sb.append("----------------------------------------\n")
        sb.append("ENTRIES (${entries.size}):\n")
        entries.forEach { e ->
            val ts = e.createdAt?.toDate()?.let { dateFormat.format(it) } ?: "Pending"
            val type = LedgerEntryType.fromWire(e.entryType).label
            val deletedTag = if (e.deleted) " [DELETED]" else ""
            sb.append("• [$ts] $type$deletedTag | Amt: ${formatInr(e.amount)} | Effect: ${formatInr(e.balanceEffect)}\n")
            if (e.note.isNotBlank()) {
                sb.append("  Note: ${e.note}\n")
            }
        }
        return sb.toString()
    }

    fun buildCsvStatement(
        retailer: PlatformAccount,
        summary: RetailerKhataSummary,
        entries: List<LedgerEntry>
    ): String {
        val sb = StringBuilder()
        sb.append("Retailer,Shop,Phone,Balance Due,Credit Limit\n")
        sb.append("\"${escapeCsv(retailer.name)}\",\"${escapeCsv(retailer.shopName)}\",\"${escapeCsv(retailer.phone)}\",${summary.balanceDue},${summary.creditLimit}\n\n")
        sb.append("Date,Entry Type,Amount,Balance Effect,Deleted,By Admin,Note\n")
        entries.forEach { e ->
            val ts = e.createdAt?.toDate()?.let { dateFormat.format(it) } ?: "Pending"
            val type = LedgerEntryType.fromWire(e.entryType).label
            sb.append("\"$ts\",\"${escapeCsv(type)}\",${e.amount},${e.balanceEffect},${e.deleted},${e.byAdmin},\"${escapeCsv(e.note)}\"\n")
        }
        return sb.toString()
    }

    private fun escapeCsv(value: String): String = value.replace("\"", "\"\"")
}
