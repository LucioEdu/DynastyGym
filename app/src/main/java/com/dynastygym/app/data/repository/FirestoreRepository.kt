package com.dynastygym.app.data.repository

import com.dynastygym.app.data.model.AccessLog
import com.dynastygym.app.data.model.CashClosure
import com.dynastygym.app.data.model.Member
import com.dynastygym.app.data.model.MembershipPlan
import com.dynastygym.app.data.model.Product
import com.dynastygym.app.data.model.SaleItem
import com.dynastygym.app.data.model.TransactionRecord
import com.dynastygym.app.util.DateUtils
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query

class FirestoreRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    private var seededProductsThisSession = false

    // =========================================================================
    // LECTURA EN TIEMPO REAL DE SOCIOS Y MEMBRESÍAS (HU-03, HU-05, HU-06, HU-09, HU-24)
    // =========================================================================
    fun observeMembers(
        onUpdate: (List<Member>) -> Unit,
        onError: (String) -> Unit
    ): ListenerRegistration {
        return db.collection("members")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    onError(error.localizedMessage ?: "Error al sincronizar socios.")
                    return@addSnapshotListener
                }
                val list = snapshot?.documents
                    ?.mapNotNull { docToMember(it) }
                    ?.sortedBy { it.memberNumber }
                    ?: emptyList()
                onUpdate(list)
            }
    }

    fun observeClientMember(
        uid: String,
        email: String,
        name: String,
        onUpdate: (Member?) -> Unit,
        onError: (String) -> Unit
    ): ListenerRegistration {
        return db.collection("members")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    onError(error.localizedMessage ?: "Error al consultar membresía.")
                    return@addSnapshotListener
                }
                val docs = snapshot?.documents ?: emptyList()
                val matchedDoc = docs.firstOrNull { it.getString("uid") == uid }
                    ?: docs.firstOrNull {
                        email.isNotBlank() &&
                            (it.getString("email") ?: "").equals(email.trim(), ignoreCase = true)
                    }

                if (matchedDoc != null) {
                    if ((matchedDoc.getString("uid") ?: "").isBlank() && uid.isNotBlank()) {
                        matchedDoc.reference.update("uid", uid)
                    }
                    onUpdate(docToMember(matchedDoc))
                } else if (uid.isNotBlank()) {
                    // Crea automáticamente el registro de socio si no existía aún
                    val maxNum = docs.mapNotNull { it.getLong("memberNumber")?.toInt() }.maxOrNull() ?: 1000
                    val now = DateUtils.startOfDayMillis()
                    val newMember = mapOf(
                        "memberNumber" to (maxNum + 1),
                        "uid" to uid,
                        "name" to name.ifBlank { "Socio Dynasty" },
                        "email" to email.trim().lowercase(),
                        "phone" to "",
                        "planName" to "Sin plan asignado",
                        "startDateMillis" to now,
                        "endDateMillis" to DateUtils.addDaysMillis(now, -1),
                        "status" to "Vencida"
                    )
                    db.collection("members").document(uid).set(newMember)
                } else {
                    onUpdate(null)
                }
            }
    }

    private fun docToMember(doc: DocumentSnapshot): Member? {
        if (!doc.exists()) return null
        return Member(
            id = doc.id,
            memberNumber = (doc.getLong("memberNumber") ?: 1001L).toInt(),
            uid = doc.getString("uid") ?: "",
            name = doc.getString("name") ?: "",
            email = doc.getString("email") ?: "",
            phone = doc.getString("phone") ?: "",
            planName = doc.getString("planName") ?: "Mensual",
            startDateMillis = doc.getLong("startDateMillis") ?: DateUtils.startOfDayMillis(),
            endDateMillis = doc.getLong("endDateMillis") ?: DateUtils.startOfDayMillis(),
            status = doc.getString("status") ?: "Activa"
        )
    }

    // =========================================================================
    // ALTA, EDICIÓN Y ELIMINACIÓN DE SOCIOS (HU-08, HU-10, HU-24)
    // =========================================================================
    fun addMember(
        name: String,
        email: String,
        phone: String,
        plan: MembershipPlan,
        registerInitialPayment: Boolean,
        paymentMethod: String,
        employeeName: String,
        onResult: (Result<Member>) -> Unit
    ) {
        val cleanName = name.trim()
        val cleanEmail = email.trim().lowercase()
        val cleanPhone = phone.trim()

        if (cleanName.isBlank()) {
            onResult(Result.failure(IllegalArgumentException("El nombre del socio es obligatorio.")))
            return
        }

        db.collection("members")
            .get()
            .addOnSuccessListener { snap ->
                val maxNum = snap.documents
                    .mapNotNull { it.getLong("memberNumber")?.toInt() }
                    .maxOrNull() ?: 1000
                val nextNum = maxNum + 1
                val startMillis = DateUtils.startOfDayMillis()
                val endMillis = DateUtils.addDaysMillis(startMillis, plan.durationDays)

                val docRef = db.collection("members").document()
                val member = Member(
                    id = docRef.id,
                    memberNumber = nextNum,
                    uid = "",
                    name = cleanName,
                    email = cleanEmail,
                    phone = cleanPhone,
                    planName = plan.title,
                    startDateMillis = startMillis,
                    endDateMillis = endMillis,
                    status = "Activa"
                )

                val data = mapOf(
                    "memberNumber" to member.memberNumber,
                    "uid" to member.uid,
                    "name" to member.name,
                    "email" to member.email,
                    "phone" to member.phone,
                    "planName" to member.planName,
                    "startDateMillis" to member.startDateMillis,
                    "endDateMillis" to member.endDateMillis,
                    "status" to member.status
                )

                docRef.set(data)
                    .addOnSuccessListener {
                        if (registerInitialPayment && plan.defaultPrice > 0.0) {
                            recordTransaction(
                                type = "MEMBRESIA",
                                description = "Inscripción ${plan.title} - ${member.name} (#${member.memberNumber})",
                                amount = plan.defaultPrice,
                                paymentMethod = paymentMethod,
                                clientUid = "",
                                clientName = member.name,
                                employeeName = employeeName,
                                items = emptyList()
                            ) {
                                onResult(Result.success(member))
                            }
                        } else {
                            onResult(Result.success(member))
                        }
                    }
                    .addOnFailureListener { onResult(Result.failure(it)) }
            }
            .addOnFailureListener { onResult(Result.failure(it)) }
    }

    fun updateMember(
        member: Member,
        name: String,
        email: String,
        phone: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) {
            onResult(Result.failure(IllegalArgumentException("El nombre no puede estar vacío.")))
            return
        }
        db.collection("members")
            .document(member.id)
            .update(
                mapOf(
                    "name" to cleanName,
                    "email" to email.trim().lowercase(),
                    "phone" to phone.trim()
                )
            )
            .addOnSuccessListener { onResult(Result.success(Unit)) }
            .addOnFailureListener { onResult(Result.failure(it)) }
    }

    fun deleteMember(
        memberId: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        db.collection("members")
            .document(memberId)
            .delete()
            .addOnSuccessListener { onResult(Result.success(Unit)) }
            .addOnFailureListener { onResult(Result.failure(it)) }
    }

    // =========================================================================
    // ADMINISTRACIÓN Y RENOVACIÓN DE MEMBRESÍAS (HU-11, HU-24)
    // =========================================================================
    fun updateMembership(
        member: Member,
        planName: String,
        startDateMillis: Long,
        endDateMillis: Long,
        status: String,
        amountPaid: Double,
        paymentMethod: String,
        employeeName: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        db.collection("members")
            .document(member.id)
            .update(
                mapOf(
                    "planName" to planName,
                    "startDateMillis" to startDateMillis,
                    "endDateMillis" to endDateMillis,
                    "status" to status
                )
            )
            .addOnSuccessListener {
                if (amountPaid > 0.0) {
                    recordTransaction(
                        type = "MEMBRESIA",
                        description = "Membresía $planName - ${member.name} (#${member.memberNumber})",
                        amount = amountPaid,
                        paymentMethod = paymentMethod,
                        clientUid = member.uid,
                        clientName = member.name,
                        employeeName = employeeName,
                        items = emptyList()
                    ) {
                        onResult(Result.success(Unit))
                    }
                } else {
                    onResult(Result.success(Unit))
                }
            }
            .addOnFailureListener { onResult(Result.failure(it)) }
    }

    // =========================================================================
    // CONTROL DE ACCESO AL GIMNASIO (HU-04, HU-17, HU-19)
    // =========================================================================
    fun registerAccess(
        member: Member,
        employeeName: String,
        onResult: (Result<AccessLog>) -> Unit
    ) {
        if (!member.isActive()) {
            onResult(
                Result.failure(
                    IllegalStateException(
                        "Acceso rechazado: la membresía de ${member.name} (#${member.memberNumber}) está ${member.computedStatusLabel()}."
                    )
                )
            )
            return
        }

        val now = System.currentTimeMillis()
        val docRef = db.collection("access_logs").document()
        val log = AccessLog(
            id = docRef.id,
            memberId = member.id,
            memberNumber = member.memberNumber,
            memberName = member.name,
            timestamp = now,
            dateKey = DateUtils.dateKeyFromMillis(now),
            registeredBy = employeeName,
            granted = true,
            note = "Membresía ${member.planName} vigente (${member.daysRemaining()} días restantes)"
        )

        val map = mapOf(
            "memberId" to log.memberId,
            "memberNumber" to log.memberNumber,
            "memberName" to log.memberName,
            "timestamp" to log.timestamp,
            "dateKey" to log.dateKey,
            "registeredBy" to log.registeredBy,
            "granted" to log.granted,
            "note" to log.note
        )

        docRef.set(map)
            .addOnSuccessListener { onResult(Result.success(log)) }
            .addOnFailureListener { onResult(Result.failure(it)) }
    }

    fun observeAccessLogs(
        onUpdate: (List<AccessLog>) -> Unit,
        onError: (String) -> Unit
    ): ListenerRegistration {
        return db.collection("access_logs")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(200)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    onError(error.localizedMessage ?: "Error al cargar historial de accesos.")
                    return@addSnapshotListener
                }
                val logs = snapshot?.documents?.map { doc ->
                    AccessLog(
                        id = doc.id,
                        memberId = doc.getString("memberId") ?: "",
                        memberNumber = (doc.getLong("memberNumber") ?: 0L).toInt(),
                        memberName = doc.getString("memberName") ?: "",
                        timestamp = doc.getLong("timestamp") ?: 0L,
                        dateKey = doc.getString("dateKey") ?: "",
                        registeredBy = doc.getString("registeredBy") ?: "",
                        granted = doc.getBoolean("granted") ?: true,
                        note = doc.getString("note") ?: ""
                    )
                } ?: emptyList()
                onUpdate(logs)
            }
    }

    // =========================================================================
    // INVENTARIO DE PRODUCTOS EN TIEMPO REAL (HU-12, HU-15, HU-22)
    // =========================================================================
    fun observeProducts(
        onUpdate: (List<Product>) -> Unit,
        onError: (String) -> Unit
    ): ListenerRegistration {
        return db.collection("products")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    onError(error.localizedMessage ?: "Error al sincronizar inventario.")
                    return@addSnapshotListener
                }
                val docs = snapshot?.documents ?: emptyList()
                if (docs.isEmpty() && !seededProductsThisSession) {
                    seededProductsThisSession = true
                    seedDefaultProducts()
                }
                val products = docs.map { doc ->
                    Product(
                        id = doc.id,
                        name = doc.getString("name") ?: "",
                        category = doc.getString("category") ?: "General",
                        price = doc.getDouble("price") ?: (doc.getLong("price")?.toDouble() ?: 0.0),
                        stock = (doc.getLong("stock") ?: 0L).toInt(),
                        description = doc.getString("description") ?: ""
                    )
                }.sortedBy { it.name.lowercase() }
                onUpdate(products)
            }
    }

    fun seedDefaultProducts() {
        val defaults = listOf(
            "prod_agua" to mapOf(
                "name" to "Agua natural 1L",
                "category" to "Bebidas",
                "price" to 15.0,
                "stock" to 30,
                "description" to "Agua purificada fría ideal para entrenamiento"
            ),
            "prod_proteina" to mapOf(
                "name" to "Proteína Whey 1kg",
                "category" to "Suplementos",
                "price" to 450.0,
                "stock" to 12,
                "description" to "Suplemento proteico sabor chocolate (24g por porción)"
            ),
            "prod_energetica" to mapOf(
                "name" to "Bebida energética",
                "category" to "Bebidas",
                "price" to 35.0,
                "stock" to 20,
                "description" to "Bebida isotónica con electrolitos y cafeína"
            ),
            "prod_barra" to mapOf(
                "name" to "Barra de proteína",
                "category" to "Snacks",
                "price" to 28.0,
                "stock" to 15,
                "description" to "Barra energética alta en proteína y baja en azúcar"
            )
        )
        for ((id, data) in defaults) {
            db.collection("products").document(id).set(data)
        }
    }

    fun addProduct(
        name: String,
        category: String,
        price: Double,
        stock: Int,
        description: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        if (name.isBlank() || price <= 0.0 || stock < 0) {
            onResult(Result.failure(IllegalArgumentException("Verifica nombre, precio (> 0) y existencias (>= 0).")))
            return
        }
        val data = mapOf(
            "name" to name.trim(),
            "category" to category.trim().ifBlank { "General" },
            "price" to price,
            "stock" to stock,
            "description" to description.trim()
        )
        db.collection("products")
            .add(data)
            .addOnSuccessListener { onResult(Result.success(Unit)) }
            .addOnFailureListener { onResult(Result.failure(it)) }
    }

    fun updateProduct(
        productId: String,
        name: String,
        category: String,
        price: Double,
        stock: Int,
        description: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        if (name.isBlank() || price <= 0.0 || stock < 0) {
            onResult(Result.failure(IllegalArgumentException("Datos inválidos del producto.")))
            return
        }
        db.collection("products")
            .document(productId)
            .update(
                mapOf(
                    "name" to name.trim(),
                    "category" to category.trim().ifBlank { "General" },
                    "price" to price,
                    "stock" to stock,
                    "description" to description.trim()
                )
            )
            .addOnSuccessListener { onResult(Result.success(Unit)) }
            .addOnFailureListener { onResult(Result.failure(it)) }
    }

    fun deleteProduct(
        productId: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        db.collection("products")
            .document(productId)
            .delete()
            .addOnSuccessListener { onResult(Result.success(Unit)) }
            .addOnFailureListener { onResult(Result.failure(it)) }
    }

    // =========================================================================
    // COMPRAS Y VENTAS ATÓMICAS CON DESCUENTO DE STOCK (HU-13, HU-14, HU-16, HU-23, HU-25)
    // =========================================================================
    fun processSaleTransaction(
        cartItems: Map<Product, Int>,
        saleType: String, // "VENTA_POS" o "VENTA_TIENDA"
        paymentMethod: String,
        clientUid: String,
        clientName: String,
        employeeName: String,
        onResult: (Result<TransactionRecord>) -> Unit
    ) {
        val validItems = cartItems.filter { it.value > 0 }
        if (validItems.isEmpty()) {
            onResult(Result.failure(IllegalArgumentException("El carrito está vacío.")))
            return
        }

        val txDocRef = db.collection("transactions").document()
        val now = System.currentTimeMillis()
        val dateKey = DateUtils.dateKeyFromMillis(now)

        db.runTransaction { transaction ->
            // 1. Leer primero todas las existencias actuales dentro de la transacción atómica
            val stockUpdates = ArrayList<Pair<String, Int>>()
            val saleItems = ArrayList<SaleItem>()
            var totalAmount = 0.0

            for ((product, qty) in validItems) {
                val prodRef = db.collection("products").document(product.id)
                val snap = transaction.get(prodRef)
                if (!snap.exists()) {
                    throw IllegalStateException("El producto '${product.name}' ya no existe.")
                }
                val currentStock = (snap.getLong("stock") ?: 0L).toInt()
                val livePrice = snap.getDouble("price") ?: (snap.getLong("price")?.toDouble() ?: product.price)
                val liveName = snap.getString("name") ?: product.name

                if (currentStock < qty) {
                    throw IllegalStateException(
                        "Existencias insuficientes para '$liveName' (disponibles: $currentStock, solicitadas: $qty)."
                    )
                }

                val newStock = currentStock - qty
                stockUpdates.add(product.id to newStock)

                val subtotal = livePrice * qty
                totalAmount += subtotal
                saleItems.add(
                    SaleItem(
                        productId = product.id,
                        productName = liveName,
                        quantity = qty,
                        unitPrice = livePrice,
                        subtotal = subtotal
                    )
                )
            }

            // 2. Descontar automáticamente el inventario
            for ((prodId, newStock) in stockUpdates) {
                val prodRef = db.collection("products").document(prodId)
                transaction.update(prodRef, "stock", newStock)
            }

            // 3. Registrar el movimiento financiero
            val summaryDesc = saleItems.joinToString(", ") { "${it.productName} x${it.quantity}" }
            val record = TransactionRecord(
                id = txDocRef.id,
                type = saleType,
                description = summaryDesc,
                amount = totalAmount,
                paymentMethod = paymentMethod,
                clientUid = clientUid,
                clientName = clientName,
                employeeName = employeeName,
                timestamp = now,
                dateKey = dateKey,
                items = saleItems
            )

            val txMap = mapOf(
                "type" to record.type,
                "description" to record.description,
                "amount" to record.amount,
                "paymentMethod" to record.paymentMethod,
                "clientUid" to record.clientUid,
                "clientName" to record.clientName,
                "employeeName" to record.employeeName,
                "timestamp" to record.timestamp,
                "dateKey" to record.dateKey,
                "items" to saleItems.map { item ->
                    mapOf(
                        "productId" to item.productId,
                        "productName" to item.productName,
                        "quantity" to item.quantity,
                        "unitPrice" to item.unitPrice,
                        "subtotal" to item.subtotal
                    )
                }
            )
            transaction.set(txDocRef, txMap)
            record
        }.addOnSuccessListener { record ->
            onResult(Result.success(record))
        }.addOnFailureListener { error ->
            onResult(Result.failure(error))
        }
    }

    private fun recordTransaction(
        type: String,
        description: String,
        amount: Double,
        paymentMethod: String,
        clientUid: String,
        clientName: String,
        employeeName: String,
        items: List<SaleItem>,
        onComplete: () -> Unit
    ) {
        val now = System.currentTimeMillis()
        val data = mapOf(
            "type" to type,
            "description" to description,
            "amount" to amount,
            "paymentMethod" to paymentMethod,
            "clientUid" to clientUid,
            "clientName" to clientName,
            "employeeName" to employeeName,
            "timestamp" to now,
            "dateKey" to DateUtils.dateKeyFromMillis(now),
            "items" to items.map {
                mapOf(
                    "productId" to it.productId,
                    "productName" to it.productName,
                    "quantity" to it.quantity,
                    "unitPrice" to it.unitPrice,
                    "subtotal" to it.subtotal
                )
            }
        )
        db.collection("transactions")
            .add(data)
            .addOnCompleteListener { onComplete() }
    }

    // =========================================================================
    // HISTORIAL FINANCIERO, CORTE DE CAJA Y ESTADÍSTICAS (HU-17, HU-18, HU-19)
    // =========================================================================
    fun observeTransactions(
        onUpdate: (List<TransactionRecord>) -> Unit,
        onError: (String) -> Unit
    ): ListenerRegistration {
        return db.collection("transactions")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(300)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    onError(error.localizedMessage ?: "Error al cargar movimientos financieros.")
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.map { doc ->
                    val rawItems = doc.get("items") as? List<*> ?: emptyList<Any>()
                    val parsedItems = rawItems.mapNotNull { entry ->
                        val map = entry as? Map<*, *> ?: return@mapNotNull null
                        SaleItem(
                            productId = map["productId"] as? String ?: "",
                            productName = map["productName"] as? String ?: "",
                            quantity = (map["quantity"] as? Number)?.toInt() ?: 0,
                            unitPrice = (map["unitPrice"] as? Number)?.toDouble() ?: 0.0,
                            subtotal = (map["subtotal"] as? Number)?.toDouble() ?: 0.0
                        )
                    }
                    TransactionRecord(
                        id = doc.id,
                        type = doc.getString("type") ?: "VENTA_POS",
                        description = doc.getString("description") ?: "",
                        amount = doc.getDouble("amount") ?: (doc.getLong("amount")?.toDouble() ?: 0.0),
                        paymentMethod = doc.getString("paymentMethod") ?: "Efectivo",
                        clientUid = doc.getString("clientUid") ?: "",
                        clientName = doc.getString("clientName") ?: "",
                        employeeName = doc.getString("employeeName") ?: "",
                        timestamp = doc.getLong("timestamp") ?: 0L,
                        dateKey = doc.getString("dateKey") ?: "",
                        items = parsedItems
                    )
                } ?: emptyList()
                onUpdate(list)
            }
    }

    fun saveCashClosure(
        closure: CashClosure,
        onResult: (Result<Unit>) -> Unit
    ) {
        val docRef = db.collection("cash_closures").document()
        val data = mapOf(
            "dateKey" to closure.dateKey,
            "closedAt" to closure.closedAt,
            "closedBy" to closure.closedBy,
            "totalAmount" to closure.totalAmount,
            "posAmount" to closure.posAmount,
            "storeAmount" to closure.storeAmount,
            "membershipAmount" to closure.membershipAmount,
            "cashAmount" to closure.cashAmount,
            "cardAmount" to closure.cardAmount,
            "transferAmount" to closure.transferAmount,
            "operationsCount" to closure.operationsCount
        )
        docRef.set(data)
            .addOnSuccessListener { onResult(Result.success(Unit)) }
            .addOnFailureListener { onResult(Result.failure(it)) }
    }

    fun observeCashClosures(
        onUpdate: (List<CashClosure>) -> Unit,
        onError: (String) -> Unit
    ): ListenerRegistration {
        return db.collection("cash_closures")
            .orderBy("closedAt", Query.Direction.DESCENDING)
            .limit(30)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    onError(error.localizedMessage ?: "Error al cargar cortes de caja.")
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.map { doc ->
                    CashClosure(
                        id = doc.id,
                        dateKey = doc.getString("dateKey") ?: "",
                        closedAt = doc.getLong("closedAt") ?: 0L,
                        closedBy = doc.getString("closedBy") ?: "",
                        totalAmount = doc.getDouble("totalAmount") ?: 0.0,
                        posAmount = doc.getDouble("posAmount") ?: 0.0,
                        storeAmount = doc.getDouble("storeAmount") ?: 0.0,
                        membershipAmount = doc.getDouble("membershipAmount") ?: 0.0,
                        cashAmount = doc.getDouble("cashAmount") ?: 0.0,
                        cardAmount = doc.getDouble("cardAmount") ?: 0.0,
                        transferAmount = doc.getDouble("transferAmount") ?: 0.0,
                        operationsCount = (doc.getLong("operationsCount") ?: 0L).toInt()
                    )
                } ?: emptyList()
                onUpdate(list)
            }
    }
}
