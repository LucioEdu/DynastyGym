package com.dynastygym.app.data.model

import com.dynastygym.app.util.DateUtils

enum class MembershipPlan(val title: String, val durationDays: Int, val defaultPrice: Double) {
    MENSUAL("Mensual", 30, 450.0),
    TRIMESTRAL("Trimestral", 90, 1200.0),
    SEMESTRAL("Semestral", 180, 2200.0),
    ANUAL("Anual", 365, 4000.0)
}

data class Member(
    val id: String = "",
    val memberNumber: Int = 1001,
    val uid: String = "",
    val name: String = "",
    val email: String = "",
    val phone: String = "",
    val planName: String = "Mensual",
    val startDateMillis: Long = System.currentTimeMillis(),
    val endDateMillis: Long = DateUtils.addDaysMillis(System.currentTimeMillis(), 30),
    val status: String = "Activa"
) {
    fun daysRemaining(): Int {
        return DateUtils.daysBetweenToday(endDateMillis)
    }

    fun isActive(): Boolean {
        if (status.equals("Suspendida", ignoreCase = true)) return false
        return daysRemaining() >= 0
    }

    fun isExpiringSoon(): Boolean {
        val rem = daysRemaining()
        return isActive() && rem in 0..5
    }

    fun computedStatusLabel(): String {
        return when {
            status.equals("Suspendida", ignoreCase = true) -> "Suspendida"
            daysRemaining() < 0 -> "Vencida"
            daysRemaining() in 0..5 -> "Próxima a vencer"
            else -> "Activa"
        }
    }

    fun formattedStartDate(): String = DateUtils.formatDate(startDateMillis)
    fun formattedEndDate(): String = DateUtils.formatDate(endDateMillis)

    fun accessToken(): String {
        val suffix = (uid.ifBlank { id }).take(6).uppercase().ifBlank { "GYM" }
        return "DG-$memberNumber-$suffix"
    }
}

data class Product(
    val id: String = "",
    val name: String = "",
    val category: String = "Bebidas",
    val price: Double = 0.0,
    val stock: Int = 0,
    val description: String = ""
)

data class AccessLog(
    val id: String = "",
    val memberId: String = "",
    val memberNumber: Int = 0,
    val memberName: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val dateKey: String = DateUtils.todayDateKey(),
    val registeredBy: String = "",
    val granted: Boolean = true,
    val note: String = ""
)

data class SaleItem(
    val productId: String = "",
    val productName: String = "",
    val quantity: Int = 0,
    val unitPrice: Double = 0.0,
    val subtotal: Double = 0.0
)

data class TransactionRecord(
    val id: String = "",
    val type: String = "VENTA_POS", // VENTA_POS, VENTA_TIENDA, MEMBRESIA
    val description: String = "",
    val amount: Double = 0.0,
    val paymentMethod: String = "Efectivo",
    val clientUid: String = "",
    val clientName: String = "",
    val employeeName: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val dateKey: String = DateUtils.todayDateKey(),
    val items: List<SaleItem> = emptyList()
)

data class CashClosure(
    val id: String = "",
    val dateKey: String = DateUtils.todayDateKey(),
    val closedAt: Long = System.currentTimeMillis(),
    val closedBy: String = "",
    val totalAmount: Double = 0.0,
    val posAmount: Double = 0.0,
    val storeAmount: Double = 0.0,
    val membershipAmount: Double = 0.0,
    val cashAmount: Double = 0.0,
    val cardAmount: Double = 0.0,
    val transferAmount: Double = 0.0,
    val operationsCount: Int = 0
)
