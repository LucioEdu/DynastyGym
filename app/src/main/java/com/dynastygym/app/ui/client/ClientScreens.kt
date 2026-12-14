package com.dynastygym.app.ui.client

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dynastygym.app.data.model.Member
import com.dynastygym.app.data.model.Product
import com.dynastygym.app.data.model.TransactionRecord
import com.dynastygym.app.data.model.UserProfile
import com.dynastygym.app.data.repository.FirestoreRepository
import com.dynastygym.app.util.DateUtils
import com.dynastygym.app.util.QrCodeImage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClientMainScreen(
    profile: UserProfile,
    member: Member?,
    products: List<Product>,
    transactions: List<TransactionRecord>,
    repository: FirestoreRepository,
    onLogout: () -> Unit,
    onNotify: (String) -> Unit
) {
    var selectedTab by remember { mutableStateOf(0) }
    val clientTransactions = transactions.filter {
        it.clientUid == profile.uid ||
            (member != null && it.clientName.equals(member.name, ignoreCase = true))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("DYNASTY GYM", fontWeight = FontWeight.Bold)
                        Text(
                            "Socio: ${member?.name ?: profile.name}",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onLogout) {
                        Icon(Icons.Default.Logout, contentDescription = "Cerrar sesión")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.CreditCard, contentDescription = null) },
                    label = { Text("Membresía") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.QrCode2, contentDescription = null) },
                    label = { Text("Mi Acceso") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Storefront, contentDescription = null) },
                    label = { Text("Tienda") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.ReceiptLong, contentDescription = null) },
                    label = { Text("Mis Compras") }
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (selectedTab) {
                0 -> ClientMembershipTab(
                    profile = profile,
                    member = member,
                    onOpenQr = { selectedTab = 1 },
                    onOpenStore = { selectedTab = 2 }
                )
                1 -> ClientAccessQrTab(
                    profile = profile,
                    member = member
                )
                2 -> ClientStoreTab(
                    profile = profile,
                    member = member,
                    products = products,
                    repository = repository,
                    onNotify = onNotify
                )
                3 -> ClientPurchasesTab(
                    purchases = clientTransactions
                )
            }
        }
    }
}

// =============================================================================
// HU-05 & HU-06: CONSULTAR ESTADO Y DÍAS RESTANTES DE MEMBRESÍA
// =============================================================================
@Composable
private fun ClientMembershipTab(
    profile: UserProfile,
    member: Member?,
    onOpenQr: () -> Unit,
    onOpenStore: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text("Mi Membresía", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Estado sincronizado en tiempo real con recepción", style = MaterialTheme.typography.bodySmall)

        Spacer(Modifier.height(14.dp))

        if (member == null) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    Spacer(Modifier.height(8.dp))
                    Text("Sincronizando datos de membresía...")
                }
            }
            return@Column
        }

        val active = member.isActive()
        val statusLabel = member.computedStatusLabel()
        val remaining = member.daysRemaining()

        Card(
            colors = CardDefaults.cardColors(
                containerColor = if (active) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.errorContainer
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text("ESTADO DE SUSCRIPCIÓN", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    statusLabel.uppercase(),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Black
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = when {
                        remaining > 1 -> "Te quedan $remaining días de vigencia"
                        remaining == 1 -> "Te queda 1 día de vigencia (renueva pronto)"
                        remaining == 0 -> "Tu membresía vence hoy"
                        else -> "Tu membresía venció hace ${-remaining} día(s). Acude a recepción para renovar."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )

                if (active) {
                    Spacer(Modifier.height(10.dp))
                    val progress = (remaining.coerceIn(0, 30) / 30f)
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Detalles del Socio", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                HorizontalDivider()
                InfoRow("Nombre", member.name.ifBlank { profile.name })
                InfoRow("ID de Socio", "#${member.memberNumber}")
                InfoRow("Plan contratado", member.planName)
                InfoRow("Fecha de inicio", member.formattedStartDate())
                InfoRow("Fecha de vencimiento", member.formattedEndDate())
                InfoRow("Correo", member.email.ifBlank { profile.email })
            }
        }

        Spacer(Modifier.height(16.dp))

        Button(
            onClick = onOpenQr,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.QrCode2, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Mostrar mi código QR de acceso")
        }

        Spacer(Modifier.height(8.dp))

        OutlinedButton(
            onClick = onOpenStore,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Storefront, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Ir a la tienda de suplementos y bebidas")
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
    }
}

// =============================================================================
// HU-07: IDENTIFICADOR DE ACCESO CON CÓDIGO QR REAL
// =============================================================================
@Composable
private fun ClientAccessQrTab(
    profile: UserProfile,
    member: Member?
) {
    val memberNum = member?.memberNumber ?: 1001
    val memberName = member?.name?.ifBlank { profile.name } ?: profile.name
    val accessToken = member?.accessToken() ?: "DG-$memberNum-${profile.uid.take(6).uppercase()}"
    val qrPayload = "DYNASTY-GYM|ID:$memberNum|$accessToken"
    val isActive = member?.isActive() ?: false

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Identificador de Acceso", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Presenta este código QR en la recepción del gimnasio", style = MaterialTheme.typography.bodySmall)

        Spacer(Modifier.height(18.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("DYNASTY GYM", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
                Text(memberName, style = MaterialTheme.typography.titleMedium)
                Text("Socio #$memberNum", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)

                Spacer(Modifier.height(16.dp))

                QrCodeImage(
                    content = qrPayload,
                    modifier = Modifier.size(220.dp)
                )

                Spacer(Modifier.height(16.dp))

                Text(
                    text = accessToken,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Spacer(Modifier.height(8.dp))

                Surface(
                    color = if (isActive) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = if (isActive) "ACCESO HABILITADO • MEMBRESÍA ACTIVA" else "MEMBRESÍA VENCIDA • RENUEVA EN RECEPCIÓN",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

// =============================================================================
// HU-12 & HU-13: CATÁLOGO Y COMPRA EN TIENDA VIRTUAL CON DESCUENTO DE INVENTARIO
// =============================================================================
@Composable
private fun ClientStoreTab(
    profile: UserProfile,
    member: Member?,
    products: List<Product>,
    repository: FirestoreRepository,
    onNotify: (String) -> Unit
) {
    var selectedCategory by remember { mutableStateOf("Todos") }
    var searchQuery by remember { mutableStateOf("") }
    var showCartDialog by remember { mutableStateOf(false) }
    var paymentMethod by remember { mutableStateOf("Efectivo en recepción") }
    var purchasing by remember { mutableStateOf(false) }
    val cart = remember { mutableStateMapOf<String, Int>() }

    val categories = listOf("Todos") + products.map { it.category }.distinct()
    val filteredProducts = products.filter { p ->
        val matchesCat = selectedCategory == "Todos" || p.category.equals(selectedCategory, ignoreCase = true)
        val matchesSearch = searchQuery.isBlank() || p.name.contains(searchQuery, ignoreCase = true)
        matchesCat && matchesSearch
    }

    val cartProducts = products.mapNotNull { prod ->
        val qty = cart[prod.id] ?: 0
        if (qty > 0) prod to qty else null
    }.toMap()
    val totalItems = cartProducts.values.sum()
    val totalPrice = cartProducts.entries.sumOf { (prod, qty) -> prod.price * qty }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Tienda Dynasty", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Bebidas, suplementos y snacks disponibles", style = MaterialTheme.typography.bodySmall)
            }
            Button(
                onClick = { showCartDialog = true },
                enabled = totalItems > 0
            ) {
                Icon(Icons.Default.ShoppingCart, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Carrito ($totalItems)")
            }
        }

        Spacer(Modifier.height(10.dp))

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            label = { Text("Buscar producto...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Spacer(Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            categories.forEach { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat) }
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filteredProducts, key = { it.id }) { product ->
                val qtyInCart = cart[product.id] ?: 0
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(product.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(product.category, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                if (product.description.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(product.description, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    "$${"%.2f".format(product.price)}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    if (product.stock > 0) "Disponibles: ${product.stock}" else "Agotado",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (product.stock > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (qtyInCart > 0) {
                                IconButton(onClick = {
                                    if (qtyInCart > 1) cart[product.id] = qtyInCart - 1
                                    else cart.remove(product.id)
                                }) {
                                    Icon(Icons.Default.RemoveCircleOutline, contentDescription = "Quitar")
                                }
                                Text("$qtyInCart en carrito", fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    if (qtyInCart < product.stock) {
                                        cart[product.id] = qtyInCart + 1
                                    } else {
                                        onNotify("No hay más unidades disponibles")
                                    }
                                },
                                enabled = product.stock > qtyInCart
                            ) {
                                Text("Agregar")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCartDialog) {
        AlertDialog(
            onDismissRequest = { if (!purchasing) showCartDialog = false },
            title = { Text("Confirmar compra en tienda") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    cartProducts.forEach { (prod, qty) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${prod.name} x$qty")
                            Text("$${"%.2f".format(prod.price * qty)}", fontWeight = FontWeight.Bold)
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Total a pagar:", fontWeight = FontWeight.Bold)
                        Text(
                            "$${"%.2f".format(totalPrice)}",
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Forma de pago:", style = MaterialTheme.typography.labelMedium)
                    listOf("Efectivo en recepción", "Tarjeta", "Transferencia").forEach { method ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = paymentMethod == method,
                                onClick = { paymentMethod = method }
                            )
                            Text(method)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !purchasing && cartProducts.isNotEmpty(),
                    onClick = {
                        purchasing = true
                        repository.processSaleTransaction(
                            cartItems = cartProducts,
                            saleType = "VENTA_TIENDA",
                            paymentMethod = paymentMethod,
                            clientUid = profile.uid,
                            clientName = member?.name?.ifBlank { profile.name } ?: profile.name,
                            employeeName = "Tienda Virtual"
                        ) { res ->
                            purchasing = false
                            res.fold(
                                onSuccess = {
                                    cart.clear()
                                    showCartDialog = false
                                    onNotify("¡Compra realizada por $${"%.2f".format(it.amount)}! Recoge tus productos en barra.")
                                },
                                onFailure = {
                                    onNotify(it.localizedMessage ?: "No se pudo completar la compra")
                                }
                            )
                        }
                    }
                ) {
                    Text(if (purchasing) "Procesando..." else "Confirmar compra")
                }
            },
            dismissButton = {
                TextButton(enabled = !purchasing, onClick = { showCartDialog = false }) {
                    Text("Seguir comprando")
                }
            }
        )
    }
}

@Composable
private fun ClientPurchasesTab(
    purchases: List<TransactionRecord>
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text("Mis Compras y Pagos", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Historial sincronizado con Firebase", style = MaterialTheme.typography.bodySmall)

        Spacer(Modifier.height(12.dp))

        if (purchases.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Aún no tienes compras o pagos registrados.")
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(purchases, key = { it.id }) { tx ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    if (tx.type == "MEMBRESIA") "Pago de Membresía" else "Compra en Tienda",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text("$${"%.2f".format(tx.amount)}", fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(tx.description, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "${DateUtils.formatDateTime(tx.timestamp)} • ${tx.paymentMethod}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }
}
