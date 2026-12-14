package com.dynastygym.app.ui.employee

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.dynastygym.app.data.model.AccessLog
import com.dynastygym.app.data.model.CashClosure
import com.dynastygym.app.data.model.Member
import com.dynastygym.app.data.model.MembershipPlan
import com.dynastygym.app.data.model.Product
import com.dynastygym.app.data.model.TransactionRecord
import com.dynastygym.app.data.repository.FirestoreRepository
import com.dynastygym.app.util.DateUtils
import androidx.compose.ui.platform.LocalContext
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

// =============================================================================
// 1. MÓDULO DE SOCIOS (HU-03, HU-08, HU-09, HU-10, HU-24)
// =============================================================================
@Composable
fun MembersModuleScreen(
    members: List<Member>,
    employeeName: String,
    repository: FirestoreRepository,
    onNotify: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("Todos") }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingMember by remember { mutableStateOf<Member?>(null) }
    var deletingMember by remember { mutableStateOf<Member?>(null) }

    val filteredMembers = members.filter { m ->
        val matchesQuery = searchQuery.isBlank() ||
            m.name.contains(searchQuery, ignoreCase = true) ||
            m.memberNumber.toString().contains(searchQuery.trim()) ||
            m.phone.contains(searchQuery.trim()) ||
            m.email.contains(searchQuery, ignoreCase = true)

        val matchesFilter = when (statusFilter) {
            "Activos" -> m.isActive()
            "Próximos a vencer" -> m.isExpiringSoon()
            "Inactivos / Vencidos" -> !m.isActive()
            else -> true
        }
        matchesQuery && matchesFilter
    }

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
                Text("Directorio de Socios", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("${members.size} socios registrados en Firebase", style = MaterialTheme.typography.bodySmall)
            }
            Button(onClick = { showAddDialog = true }) {
                Icon(Icons.Default.PersonAdd, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Nuevo")
            }
        }

        Spacer(Modifier.height(12.dp))

        // HU-03: Buscar por nombre o ID
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            label = { Text("Buscar socio por nombre, ID (#1001) o teléfono") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Default.Clear, contentDescription = "Limpiar")
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Spacer(Modifier.height(8.dp))

        // HU-09: Filtrar activos, inactivos o próximos a vencer
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("Todos", "Activos", "Próximos a vencer", "Inactivos / Vencidos").forEach { filter ->
                FilterChip(
                    selected = statusFilter == filter,
                    onClick = { statusFilter = filter },
                    label = { Text(filter, maxLines = 1) }
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        if (filteredMembers.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No se encontraron socios con ese filtro.")
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filteredMembers, key = { it.id }) { member ->
                    val statusLabel = member.computedStatusLabel()
                    val badgeColor = when (statusLabel) {
                        "Activa" -> MaterialTheme.colorScheme.primaryContainer
                        "Próxima a vencer" -> MaterialTheme.colorScheme.tertiaryContainer
                        else -> MaterialTheme.colorScheme.errorContainer
                    }
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${member.name}  •  #${member.memberNumber}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    color = badgeColor,
                                    shape = MaterialTheme.shapes.small
                                ) {
                                    Text(
                                        text = statusLabel,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            if (member.email.isNotBlank()) {
                                Text("Correo: ${member.email}", style = MaterialTheme.typography.bodySmall)
                            }
                            if (member.phone.isNotBlank()) {
                                Text("Teléfono: ${member.phone}", style = MaterialTheme.typography.bodySmall)
                            }
                            Text(
                                "Plan: ${member.planName} • Vence: ${member.formattedEndDate()} (${member.daysRemaining()} días)",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { editingMember = member }) {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Editar")
                                }
                                TextButton(onClick = { deletingMember = member }) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Eliminar", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // HU-08: Diálogo para registrar nuevo socio
    if (showAddDialog) {
        var newName by remember { mutableStateOf("") }
        var newEmail by remember { mutableStateOf("") }
        var newPhone by remember { mutableStateOf("") }
        var selectedPlan by remember { mutableStateOf(MembershipPlan.MENSUAL) }
        var registerPayment by remember { mutableStateOf(true) }
        var paymentMethod by remember { mutableStateOf("Efectivo") }
        var saving by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { if (!saving) showAddDialog = false },
            title = { Text("Registrar nuevo socio") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Nombre completo *") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newEmail,
                        onValueChange = { newEmail = it },
                        label = { Text("Correo electrónico (vincula cuenta)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newPhone,
                        onValueChange = { newPhone = it },
                        label = { Text("Teléfono") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("Plan inicial:", style = MaterialTheme.typography.labelLarge)
                    MembershipPlan.values().forEach { plan ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = selectedPlan == plan,
                                onClick = { selectedPlan = plan }
                            )
                            Text("${plan.title} (${plan.durationDays} días) - $${"%.0f".format(plan.defaultPrice)}")
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Registrar cobro en caja")
                        Switch(checked = registerPayment, onCheckedChange = { registerPayment = it })
                    }
                    if (registerPayment) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Efectivo", "Tarjeta", "Transferencia").forEach { method ->
                                FilterChip(
                                    selected = paymentMethod == method,
                                    onClick = { paymentMethod = method },
                                    label = { Text(method) }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !saving,
                    onClick = {
                        saving = true
                        repository.addMember(
                            name = newName,
                            email = newEmail,
                            phone = newPhone,
                            plan = selectedPlan,
                            registerInitialPayment = registerPayment,
                            paymentMethod = paymentMethod,
                            employeeName = employeeName
                        ) { res ->
                            saving = false
                            res.fold(
                                onSuccess = { created ->
                                    showAddDialog = false
                                    onNotify("Socio ${created.name} registrado con ID #${created.memberNumber}")
                                },
                                onFailure = { onNotify(it.localizedMessage ?: "Error al registrar socio") }
                            )
                        }
                    }
                ) {
                    Text(if (saving) "Guardando..." else "Registrar")
                }
            },
            dismissButton = {
                TextButton(enabled = !saving, onClick = { showAddDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // HU-10: Diálogo para editar socio
    editingMember?.let { target ->
        var editName by remember(target) { mutableStateOf(target.name) }
        var editEmail by remember(target) { mutableStateOf(target.email) }
        var editPhone by remember(target) { mutableStateOf(target.phone) }
        var saving by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { if (!saving) editingMember = null },
            title = { Text("Editar socio #${target.memberNumber}") },
            text = {
                Column {
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = { Text("Nombre completo") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = editEmail,
                        onValueChange = { editEmail = it },
                        label = { Text("Correo electrónico") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = editPhone,
                        onValueChange = { editPhone = it },
                        label = { Text("Teléfono") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !saving,
                    onClick = {
                        saving = true
                        repository.updateMember(target, editName, editEmail, editPhone) { res ->
                            saving = false
                            res.fold(
                                onSuccess = {
                                    editingMember = null
                                    onNotify("Datos de socio actualizados en Firebase")
                                },
                                onFailure = { onNotify(it.localizedMessage ?: "Error al actualizar") }
                            )
                        }
                    }
                ) {
                    Text("Guardar cambios")
                }
            },
            dismissButton = {
                TextButton(enabled = !saving, onClick = { editingMember = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // HU-10: Confirmación para eliminar socio
    deletingMember?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingMember = null },
            title = { Text("Eliminar socio") },
            text = { Text("¿Seguro que deseas eliminar a ${target.name} (#${target.memberNumber}) de la base de datos?") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        repository.deleteMember(target.id) { res ->
                            deletingMember = null
                            res.fold(
                                onSuccess = { onNotify("Socio eliminado correctamente") },
                                onFailure = { onNotify(it.localizedMessage ?: "Error al eliminar") }
                            )
                        }
                    }
                ) {
                    Text("Eliminar")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingMember = null }) { Text("Cancelar") }
            }
        )
    }
}

// =============================================================================
// 2. MÓDULO DE MEMBRESÍAS (HU-11, HU-24)
// =============================================================================
@Composable
fun MembershipsModuleScreen(
    members: List<Member>,
    employeeName: String,
    repository: FirestoreRepository,
    onNotify: (String) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var selectedMember by remember { mutableStateOf<Member?>(null) }

    val filtered = members.filter {
        search.isBlank() || it.name.contains(search, true) || it.memberNumber.toString().contains(search.trim())
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text("Administración de Membresías", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Renueva planes, actualiza fechas de vigencia y estados", style = MaterialTheme.typography.bodySmall)

        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            label = { Text("Buscar socio por nombre o ID") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Spacer(Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filtered, key = { it.id }) { m ->
                val statusLabel = m.computedStatusLabel()
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${m.name} (#${m.memberNumber})", fontWeight = FontWeight.Bold)
                            Text(
                                statusLabel,
                                color = if (m.isActive()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("Plan actual: ${m.planName}", style = MaterialTheme.typography.bodySmall)
                        Text("Inicio: ${m.formattedStartDate()}  •  Vencimiento: ${m.formattedEndDate()}", style = MaterialTheme.typography.bodySmall)
                        Text(
                            if (m.daysRemaining() >= 0) "Días restantes: ${m.daysRemaining()} días"
                            else "Vencida hace ${-m.daysRemaining()} días",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = { selectedMember = m },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Autorenew, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Renovar / Actualizar membresía")
                        }
                    }
                }
            }
        }
    }

    selectedMember?.let { member ->
        var selectedPlan by remember(member) {
            mutableStateOf(
                MembershipPlan.values().firstOrNull { it.title.equals(member.planName, true) }
                    ?: MembershipPlan.MENSUAL
            )
        }
        var customDaysText by remember(member) { mutableStateOf(selectedPlan.durationDays.toString()) }
        var priceText by remember(member) { mutableStateOf(selectedPlan.defaultPrice.toString()) }
        var paymentMethod by remember { mutableStateOf("Efectivo") }
        var isSuspended by remember(member) { mutableStateOf(member.status.equals("Suspendida", true)) }
        var extendFromCurrent by remember(member) { mutableStateOf(member.isActive()) }
        var saving by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { if (!saving) selectedMember = null },
            title = { Text("Membresía: ${member.name} (#${member.memberNumber})") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text("Selecciona plan de suscripción:", style = MaterialTheme.typography.labelLarge)
                    MembershipPlan.values().forEach { plan ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = selectedPlan == plan,
                                onClick = {
                                    selectedPlan = plan
                                    customDaysText = plan.durationDays.toString()
                                    priceText = plan.defaultPrice.toString()
                                }
                            )
                            Text("${plan.title} (${plan.durationDays}d) - $${"%.0f".format(plan.defaultPrice)}")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = customDaysText,
                        onValueChange = { customDaysText = it },
                        label = { Text("Duración (días)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it },
                        label = { Text("Monto cobrado ($ MXN)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Sumar días a vigencia actual")
                        Switch(checked = extendFromCurrent, onCheckedChange = { extendFromCurrent = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Suspender suscripción")
                        Switch(checked = isSuspended, onCheckedChange = { isSuspended = it })
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Método de pago:", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Efectivo", "Tarjeta", "Transferencia").forEach { method ->
                            FilterChip(
                                selected = paymentMethod == method,
                                onClick = { paymentMethod = method },
                                label = { Text(method) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !saving,
                    onClick = {
                        val days = customDaysText.toIntOrNull() ?: selectedPlan.durationDays
                        val amount = priceText.toDoubleOrNull() ?: 0.0
                        val today = DateUtils.startOfDayMillis()
                        val startMillis = if (extendFromCurrent && member.isActive()) member.startDateMillis else today
                        val baseEnd = if (extendFromCurrent && member.isActive()) member.endDateMillis else today
                        val newEndMillis = DateUtils.addDaysMillis(baseEnd, days)
                        val newStatus = if (isSuspended) "Suspendida" else "Activa"

                        saving = true
                        repository.updateMembership(
                            member = member,
                            planName = selectedPlan.title,
                            startDateMillis = startMillis,
                            endDateMillis = newEndMillis,
                            status = newStatus,
                            amountPaid = if (isSuspended) 0.0 else amount,
                            paymentMethod = paymentMethod,
                            employeeName = employeeName
                        ) { res ->
                            saving = false
                            res.fold(
                                onSuccess = {
                                    selectedMember = null
                                    onNotify("Membresía actualizada hasta ${DateUtils.formatDate(newEndMillis)}")
                                },
                                onFailure = { onNotify(it.localizedMessage ?: "Error al actualizar membresía") }
                            )
                        }
                    }
                ) {
                    Text(if (saving) "Guardando..." else "Aplicar cambios")
                }
            },
            dismissButton = {
                TextButton(enabled = !saving, onClick = { selectedMember = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

// =============================================================================
// 3. MÓDULO DE CONTROL DE ACCESOS (HU-04)
// =============================================================================
data class QrScanFeedback(
    val granted: Boolean,
    val title: String,
    val memberName: String,
    val memberNumber: Int,
    val detail: String
)

private fun findMemberFromQrPayload(rawPayload: String, members: List<Member>): Member? {
    val clean = rawPayload.trim()
    if (clean.isBlank()) return null

    val idMatch = Regex("ID:(\\d+)", RegexOption.IGNORE_CASE).find(clean)
    val parsedNumber = idMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
    if (parsedNumber != null) {
        members.firstOrNull { it.memberNumber == parsedNumber }?.let { return it }
    }

    members.firstOrNull {
        it.accessToken().equals(clean, ignoreCase = true) ||
                clean.contains(it.accessToken(), ignoreCase = true)
    }?.let { return it }

    clean.toIntOrNull()?.let { directNum ->
        members.firstOrNull { it.memberNumber == directNum }?.let { return it }
    }

    return null
}

@Composable
fun AccessModuleScreen(
    members: List<Member>,
    accessLogs: List<AccessLog>,
    employeeName: String,
    repository: FirestoreRepository,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    var search by remember { mutableStateOf("") }
    var autoRegisterOnScan by remember { mutableStateOf(true) }
    var scanFeedback by remember { mutableStateOf<QrScanFeedback?>(null) }

    val scanner = remember(context) {
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .build()
        GmsBarcodeScanning.getClient(context, options)
    }

    val launchQrScanner: () -> Unit = {
        scanner.startScan()
            .addOnSuccessListener { barcode ->
                val rawValue = barcode.rawValue ?: ""
                val matched = findMemberFromQrPayload(rawValue, members)
                if (matched == null) {
                    scanFeedback = QrScanFeedback(
                        granted = false,
                        title = "Código QR no reconocido",
                        memberName = "Usuario desconocido",
                        memberNumber = 0,
                        detail = "El código leído ($rawValue) no corresponde a ningún socio registrado."
                    )
                } else {
                    search = matched.memberNumber.toString()
                    if (!matched.isActive()) {
                        scanFeedback = QrScanFeedback(
                            granted = false,
                            title = "Acceso Denegado",
                            memberName = matched.name,
                            memberNumber = matched.memberNumber,
                            detail = "Membresía ${matched.computedStatusLabel()} (venció el ${matched.formattedEndDate()}). Solicita renovación en recepción."
                        )
                        onNotify("Acceso rechazado: membresía de ${matched.name} vencida")
                    } else if (autoRegisterOnScan) {
                        repository.registerAccess(matched, employeeName) { res ->
                            res.fold(
                                onSuccess = {
                                    scanFeedback = QrScanFeedback(
                                        granted = true,
                                        title = "Entrada Registrada",
                                        memberName = matched.name,
                                        memberNumber = matched.memberNumber,
                                        detail = "Plan ${matched.planName} activo • Quedan ${matched.daysRemaining()} día(s) (vence ${matched.formattedEndDate()})."
                                    )
                                    onNotify("Entrada registrada por QR: ${matched.name} (#${matched.memberNumber})")
                                },
                                onFailure = { err ->
                                    onNotify(err.localizedMessage ?: "Error al registrar entrada")
                                }
                            )
                        }
                    } else {
                        scanFeedback = QrScanFeedback(
                            granted = true,
                            title = "Socio Verificado",
                            memberName = matched.name,
                            memberNumber = matched.memberNumber,
                            detail = "Membresía ${matched.planName} activa (${matched.daysRemaining()} días restantes). Pulsa 'Registrar entrada' en su tarjeta."
                        )
                    }
                }
            }
            .addOnFailureListener { e ->
                onNotify("No se pudo abrir el escáner QR: ${e.localizedMessage ?: "verifica Google Play Services"}")
            }
    }

    val todayKey = DateUtils.todayDateKey()
    val todayLogs = accessLogs.filter { it.dateKey == todayKey }

    val matchingMembers = members.filter { m ->
        val q = search.trim()
        q.isBlank() ||
                m.name.contains(q, ignoreCase = true) ||
                m.memberNumber.toString().contains(q) ||
                m.accessToken().equals(q, ignoreCase = true) ||
                q.contains("ID:${m.memberNumber}", ignoreCase = true)
    }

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
            Column(modifier = Modifier.weight(1f)) {
                Text("Control de Acceso", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Entradas registradas hoy: ${todayLogs.size}", style = MaterialTheme.typography.bodySmall)
            }
            Button(onClick = launchQrScanner) {
                Icon(Icons.Default.QrCodeScanner, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Escanear QR")
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Registrar entrada automáticamente al leer QR",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = autoRegisterOnScan,
                onCheckedChange = { autoRegisterOnScan = it }
            )
        }

        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            label = { Text("Buscar por nombre, ID (#1001) o token") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (search.isNotEmpty()) {
                    IconButton(onClick = { search = "" }) {
                        Icon(Icons.Default.Clear, contentDescription = "Limpiar")
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Spacer(Modifier.height(12.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(matchingMembers, key = { it.id }) { m ->
                val active = m.isActive()
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${m.name} (#${m.memberNumber})", fontWeight = FontWeight.Bold)
                            Text(
                                "${m.computedStatusLabel()} • Vence: ${m.formattedEndDate()}",
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text("Token: ${m.accessToken()}", style = MaterialTheme.typography.labelSmall)
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                repository.registerAccess(m, employeeName) { res ->
                                    res.fold(
                                        onSuccess = {
                                            onNotify("Acceso permitido: ${m.name} (#${m.memberNumber})")
                                        },
                                        onFailure = {
                                            onNotify(it.localizedMessage ?: "Acceso rechazado")
                                        }
                                    )
                                }
                            },
                            enabled = active
                        ) {
                            Text(if (active) "Registrar entrada" else "Vencida")
                        }
                    }
                }
            }
        }
    }

    scanFeedback?.let { feedback ->
        AlertDialog(
            onDismissRequest = { scanFeedback = null },
            icon = {
                Icon(
                    imageVector = if (feedback.granted) Icons.Default.CheckCircle else Icons.Default.Cancel,
                    contentDescription = null,
                    tint = if (feedback.granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(40.dp)
                )
            },
            title = { Text(feedback.title, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (feedback.memberNumber > 0) {
                        Text(
                            "${feedback.memberName} (#${feedback.memberNumber})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(feedback.detail, style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                Button(onClick = {
                    scanFeedback = null
                    launchQrScanner()
                }) {
                    Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Escanear otro")
                }
            },
            dismissButton = {
                TextButton(onClick = { scanFeedback = null }) {
                    Text("Cerrar")
                }
            }
        )
    }
}

// =============================================================================
// 4. MÓDULO DE INVENTARIO (HU-15, HU-22)
// =============================================================================
@Composable
fun InventoryModuleScreen(
    products: List<Product>,
    repository: FirestoreRepository,
    onNotify: (String) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingProduct by remember { mutableStateOf<Product?>(null) }

    val filtered = products.filter {
        search.isBlank() ||
            it.name.contains(search, true) ||
            it.category.contains(search, true)
    }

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
                Text("Inventario de Productos", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Total unidades: ${products.sumOf { it.stock }} • Sincronizado", style = MaterialTheme.typography.bodySmall)
            }
            Button(onClick = { showAddDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Producto")
            }
        }

        Spacer(Modifier.height(10.dp))

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            label = { Text("Buscar bebida, suplemento o snack") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Spacer(Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filtered, key = { it.id }) { prod ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(prod.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                Text("${prod.category} • $${"%.2f".format(prod.price)}", style = MaterialTheme.typography.bodySmall)
                                if (prod.description.isNotBlank()) {
                                    Text(prod.description, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            Surface(
                                color = when {
                                    prod.stock == 0 -> MaterialTheme.colorScheme.errorContainer
                                    prod.stock <= 5 -> MaterialTheme.colorScheme.tertiaryContainer
                                    else -> MaterialTheme.colorScheme.primaryContainer
                                },
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    text = "Stock: ${prod.stock}",
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                repository.updateProduct(
                                    prod.id, prod.name, prod.category, prod.price, prod.stock + 5, prod.description
                                ) { onNotify("+5 unidades agregadas a ${prod.name}") }
                            }) {
                                Text("+5 Stock")
                            }
                            OutlinedButton(onClick = { editingProduct = prod }) {
                                Text("Editar")
                            }
                            TextButton(onClick = {
                                repository.deleteProduct(prod.id) { onNotify("Producto eliminado") }
                            }) {
                                Text("Eliminar", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        ProductEditorDialog(
            title = "Nuevo producto",
            initial = Product(),
            onDismiss = { showAddDialog = false },
            onSave = { name, cat, price, stock, desc ->
                repository.addProduct(name, cat, price, stock, desc) { res ->
                    res.fold(
                        onSuccess = {
                            showAddDialog = false
                            onNotify("Producto '$name' agregado al inventario")
                        },
                        onFailure = { onNotify(it.localizedMessage ?: "Error al guardar") }
                    )
                }
            }
        )
    }

    editingProduct?.let { prod ->
        ProductEditorDialog(
            title = "Editar ${prod.name}",
            initial = prod,
            onDismiss = { editingProduct = null },
            onSave = { name, cat, price, stock, desc ->
                repository.updateProduct(prod.id, name, cat, price, stock, desc) { res ->
                    res.fold(
                        onSuccess = {
                            editingProduct = null
                            onNotify("Inventario actualizado en Firebase")
                        },
                        onFailure = { onNotify(it.localizedMessage ?: "Error al actualizar") }
                    )
                }
            }
        )
    }
}

@Composable
private fun ProductEditorDialog(
    title: String,
    initial: Product,
    onDismiss: () -> Unit,
    onSave: (String, String, Double, Int, String) -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var category by remember { mutableStateOf(initial.category.ifBlank { "Bebidas" }) }
    var price by remember { mutableStateOf(if (initial.price > 0) initial.price.toString() else "") }
    var stock by remember { mutableStateOf(if (initial.stock > 0 || initial.id.isNotBlank()) initial.stock.toString() else "10") }
    var description by remember { mutableStateOf(initial.description) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nombre del producto") }, singleLine = true)
                Spacer(Modifier.height(8.dp))
                Text("Categoría:", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Bebidas", "Suplementos", "Snacks").forEach { cat ->
                        FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = price,
                    onValueChange = { price = it },
                    label = { Text("Precio ($ MXN)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = stock,
                    onValueChange = { stock = it },
                    label = { Text("Existencias (unidades)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Descripción") }
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    name,
                    category,
                    price.toDoubleOrNull() ?: 0.0,
                    stock.toIntOrNull() ?: 0,
                    description
                )
            }) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

// =============================================================================
// 5. MÓDULO DE VENTAS / PUNTO DE VENTA (HU-14, HU-16, HU-23, HU-25)
// =============================================================================
@Composable
fun PosSalesModuleScreen(
    products: List<Product>,
    employeeName: String,
    repository: FirestoreRepository,
    onNotify: (String) -> Unit
) {
    val cart = remember { mutableStateMapOf<String, Int>() }
    var paymentMethod by remember { mutableStateOf("Efectivo") }
    var clientNote by remember { mutableStateOf("") }
    var processing by remember { mutableStateOf(false) }

    val cartProducts = products.mapNotNull { prod ->
        val qty = cart[prod.id] ?: 0
        if (qty > 0) prod to qty else null
    }.toMap()
    val total = cartProducts.entries.sumOf { (prod, qty) -> prod.price * qty }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text("Punto de Venta (POS)", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Cobro rápido con descuento atómico de inventario", style = MaterialTheme.typography.bodySmall)

        Spacer(Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(products, key = { it.id }) { prod ->
                val inCart = cart[prod.id] ?: 0
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(prod.name, fontWeight = FontWeight.Bold)
                            Text("$${"%.2f".format(prod.price)} • Disponibles: ${prod.stock}", style = MaterialTheme.typography.bodySmall)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    if (inCart > 1) cart[prod.id] = inCart - 1
                                    else cart.remove(prod.id)
                                },
                                enabled = inCart > 0
                            ) {
                                Icon(Icons.Default.RemoveCircleOutline, contentDescription = "Quitar")
                            }
                            Text(
                                text = inCart.toString(),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )
                            IconButton(
                                onClick = {
                                    if (inCart < prod.stock) {
                                        cart[prod.id] = inCart + 1
                                    } else {
                                        onNotify("Stock máximo alcanzado (${prod.stock})")
                                    }
                                },
                                enabled = prod.stock > inCart
                            ) {
                                Icon(Icons.Default.AddCircleOutline, contentDescription = "Agregar")
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                OutlinedTextField(
                    value = clientNote,
                    onValueChange = { clientNote = it },
                    label = { Text("Cliente (opcional, ej. Mostrador)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Efectivo", "Tarjeta", "Transferencia").forEach { method ->
                        FilterChip(
                            selected = paymentMethod == method,
                            onClick = { paymentMethod = method },
                            label = { Text(method) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Total a cobrar:", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "$${"%.2f".format(total)}",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { cart.clear() },
                        enabled = cart.isNotEmpty() && !processing
                    ) {
                        Text("Limpiar")
                    }
                    Button(
                        onClick = {
                            processing = true
                            repository.processSaleTransaction(
                                cartItems = cartProducts,
                                saleType = "VENTA_POS",
                                paymentMethod = paymentMethod,
                                clientUid = "",
                                clientName = clientNote.trim().ifBlank { "Venta en mostrador" },
                                employeeName = employeeName
                            ) { res ->
                                processing = false
                                res.fold(
                                    onSuccess = {
                                        cart.clear()
                                        clientNote = ""
                                        onNotify("Venta registrada por $${"%.2f".format(it.amount)}. Inventario actualizado.")
                                    },
                                    onFailure = {
                                        onNotify(it.localizedMessage ?: "Error al procesar la venta")
                                    }
                                )
                            }
                        },
                        enabled = cartProducts.isNotEmpty() && !processing,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (processing) "Procesando..." else "Cobrar venta")
                    }
                }
            }
        }
    }
}

// =============================================================================
// 6. MÓDULO DE HISTORIAL DE ENTRADAS Y MOVIMIENTOS (HU-17)
// =============================================================================
@Composable
fun HistoryModuleScreen(
    accessLogs: List<AccessLog>,
    transactions: List<TransactionRecord>
) {
    var tab by remember { mutableStateOf("Financiero") }
    var onlyToday by remember { mutableStateOf(true) }
    val todayKey = DateUtils.todayDateKey()

    val shownTransactions = if (onlyToday) transactions.filter { it.dateKey == todayKey } else transactions
    val shownAccesses = if (onlyToday) accessLogs.filter { it.dateKey == todayKey } else accessLogs

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text("Historial Operativo", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = tab == "Financiero",
                    onClick = { tab = "Financiero" },
                    label = { Text("Movimientos (${shownTransactions.size})") }
                )
                FilterChip(
                    selected = tab == "Entradas",
                    onClick = { tab = "Entradas" },
                    label = { Text("Entradas (${shownAccesses.size})") }
                )
            }
            FilterChip(
                selected = onlyToday,
                onClick = { onlyToday = !onlyToday },
                label = { Text(if (onlyToday) "Hoy" else "Todo") }
            )
        }

        Spacer(Modifier.height(10.dp))

        if (tab == "Financiero") {
            if (shownTransactions.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No hay movimientos financieros en este periodo.")
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(shownTransactions, key = { it.id }) { tx ->
                        val typeLabel = when (tx.type) {
                            "VENTA_POS" -> "Venta POS"
                            "VENTA_TIENDA" -> "Tienda Virtual"
                            "MEMBRESIA" -> "Membresía"
                            else -> tx.type
                        }
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(typeLabel, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                    Text("$${"%.2f".format(tx.amount)}", fontWeight = FontWeight.Bold)
                                }
                                Text(tx.description, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "${DateUtils.formatDateTime(tx.timestamp)} • ${tx.paymentMethod} • ${tx.clientName}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        } else {
            if (shownAccesses.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No hay entradas registradas en este periodo.")
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(shownAccesses, key = { it.id }) { log ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("${log.memberName} (#${log.memberNumber})", fontWeight = FontWeight.Bold)
                                    Text(DateUtils.formatDateTime(log.timestamp), style = MaterialTheme.typography.bodySmall)
                                }
                                Text(log.note, style = MaterialTheme.typography.bodySmall)
                                if (log.registeredBy.isNotBlank()) {
                                    Text("Registró: ${log.registeredBy}", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// 7. MÓDULO DE CORTE DE CAJA DIARIO (HU-18)
// =============================================================================
@Composable
fun CashRegisterModuleScreen(
    transactions: List<TransactionRecord>,
    cashClosures: List<CashClosure>,
    employeeName: String,
    repository: FirestoreRepository,
    onNotify: (String) -> Unit
) {
    val todayKey = DateUtils.todayDateKey()
    val todayTxs = transactions.filter { it.dateKey == todayKey }

    val totalAmount = todayTxs.sumOf { it.amount }
    val posAmount = todayTxs.filter { it.type == "VENTA_POS" }.sumOf { it.amount }
    val storeAmount = todayTxs.filter { it.type == "VENTA_TIENDA" }.sumOf { it.amount }
    val membershipAmount = todayTxs.filter { it.type == "MEMBRESIA" }.sumOf { it.amount }

    val cashAmount = todayTxs.filter { it.paymentMethod.equals("Efectivo", true) }.sumOf { it.amount }
    val cardAmount = todayTxs.filter { it.paymentMethod.equals("Tarjeta", true) }.sumOf { it.amount }
    val transferAmount = todayTxs.filter { it.paymentMethod.equals("Transferencia", true) }.sumOf { it.amount }

    var saving by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text("Corte de Caja Diario", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Fecha operativa: $todayKey", style = MaterialTheme.typography.bodySmall)

        Spacer(Modifier.height(14.dp))

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text("Ingresos totales del día", style = MaterialTheme.typography.titleMedium)
                Text(
                    "$${"%.2f".format(totalAmount)}",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Black
                )
                Text("${todayTxs.size} operaciones registradas hoy", style = MaterialTheme.typography.bodySmall)
            }
        }

        Spacer(Modifier.height(12.dp))

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Desglose por concepto", fontWeight = FontWeight.Bold)
                HorizontalDivider()
                CashRow("Punto de venta (POS)", posAmount)
                CashRow("Tienda virtual (App)", storeAmount)
                CashRow("Membresías e inscripciones", membershipAmount)
            }
        }

        Spacer(Modifier.height(12.dp))

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Desglose por método de pago", fontWeight = FontWeight.Bold)
                HorizontalDivider()
                CashRow("Efectivo en caja", cashAmount)
                CashRow("Tarjeta", cardAmount)
                CashRow("Transferencia", transferAmount)
            }
        }

        Spacer(Modifier.height(14.dp))

        Button(
            onClick = {
                saving = true
                val closure = CashClosure(
                    dateKey = todayKey,
                    closedAt = System.currentTimeMillis(),
                    closedBy = employeeName,
                    totalAmount = totalAmount,
                    posAmount = posAmount,
                    storeAmount = storeAmount,
                    membershipAmount = membershipAmount,
                    cashAmount = cashAmount,
                    cardAmount = cardAmount,
                    transferAmount = transferAmount,
                    operationsCount = todayTxs.size
                )
                repository.saveCashClosure(closure) { res ->
                    saving = false
                    res.fold(
                        onSuccess = { onNotify("Corte de caja guardado en Firebase") },
                        onFailure = { onNotify(it.localizedMessage ?: "Error al guardar corte") }
                    )
                }
            },
            enabled = !saving,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Save, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (saving) "Guardando corte..." else "Registrar corte de caja del día")
        }

        if (cashClosures.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            Text("Cortes registrados recientemente", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            cashClosures.take(5).forEach { c ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Fecha: ${c.dateKey}", fontWeight = FontWeight.Bold)
                            Text("$${"%.2f".format(c.totalAmount)}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        }
                        Text("Cerró: ${c.closedBy} • ${DateUtils.formatDateTime(c.closedAt)} (${c.operationsCount} ops)", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun CashRow(label: String, amount: Double) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label)
        Text("$${"%.2f".format(amount)}", fontWeight = FontWeight.SemiBold)
    }
}

// =============================================================================
// 8. MÓDULO DE ESTADÍSTICAS DEL GIMNASIO (HU-19)
// =============================================================================
@Composable
fun StatisticsModuleScreen(
    members: List<Member>,
    products: List<Product>,
    accessLogs: List<AccessLog>,
    transactions: List<TransactionRecord>,
    onNavigateToMemberships: () -> Unit
) {
    val todayKey = DateUtils.todayDateKey()
    val todayIncome = transactions.filter { it.dateKey == todayKey }.sumOf { it.amount }
    val totalIncome = transactions.sumOf { it.amount }
    val todayAttendance = accessLogs.count { it.dateKey == todayKey && it.granted }
    val activeMembers = members.count { it.isActive() }
    val expiredMembers = members.count { !it.isActive() }
    val expiringSoonList = members.filter { it.isExpiringSoon() }
    val lowStockProducts = products.filter { it.stock <= 5 }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text("Estadísticas del Gimnasio", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Indicadores operativos en tiempo real", style = MaterialTheme.typography.bodySmall)

        Spacer(Modifier.height(14.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            StatKpiCard("Ingresos del día", "$${"%.2f".format(todayIncome)}", Modifier.weight(1f))
            StatKpiCard("Aforo / Entradas hoy", todayAttendance.toString(), Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            StatKpiCard("Membresías activas", activeMembers.toString(), Modifier.weight(1f))
            StatKpiCard("Membresías vencidas", expiredMembers.toString(), Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        StatKpiCard("Ingresos acumulados registrados", "$${"%.2f".format(totalIncome)}", Modifier.fillMaxWidth())

        Spacer(Modifier.height(18.dp))

        Text(
            "Membresías próximas a vencer (${expiringSoonList.size})",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))
        if (expiringSoonList.isEmpty()) {
            Text("No hay membresías próximas a vencer en los siguientes 5 días.", style = MaterialTheme.typography.bodySmall)
        } else {
            expiringSoonList.forEach { m ->
                Card(
                    onClick = onNavigateToMemberships,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("${m.name} (#${m.memberNumber})", fontWeight = FontWeight.Bold)
                            Text("Vence: ${m.formattedEndDate()} • Quedan ${m.daysRemaining()} días", style = MaterialTheme.typography.bodySmall)
                        }
                        Text("Renovar →", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        Text(
            "Alertas de stock bajo (${lowStockProducts.size})",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))
        if (lowStockProducts.isEmpty()) {
            Text("Todo el inventario cuenta con existencias suficientes.", style = MaterialTheme.typography.bodySmall)
        } else {
            lowStockProducts.forEach { p ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(p.name, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${p.stock} unidades",
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatKpiCard(title: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
    }
}
