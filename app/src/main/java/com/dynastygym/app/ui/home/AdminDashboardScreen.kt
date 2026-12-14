package com.dynastygym.app.ui.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dynastygym.app.data.model.AccessLog
import com.dynastygym.app.data.model.Member
import com.dynastygym.app.data.model.Product
import com.dynastygym.app.data.model.TransactionRecord
import com.dynastygym.app.util.DateUtils

data class AdminModule(
    val title: String,
    val description: String,
    val icon: ImageVector
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(
    employeeName: String,
    members: List<Member>,
    products: List<Product>,
    accessLogs: List<AccessLog>,
    transactions: List<TransactionRecord>,
    onOpenModule: (String) -> Unit,
    onLogout: () -> Unit
) {
    val todayKey = DateUtils.todayDateKey()
    val todayIncome = transactions.filter { it.dateKey == todayKey }.sumOf { it.amount }
    val todayEntries = accessLogs.count { it.dateKey == todayKey && it.granted }
    val activeMembers = members.count { it.isActive() }
    val expiringSoon = members.count { it.isExpiringSoon() }

    val modules = listOf(
        AdminModule(
            "Socios",
            "Registrar, buscar y administrar socios",
            Icons.Default.People
        ),
        AdminModule(
            "Membresías",
            "Planes, pagos y vencimientos",
            Icons.Default.CreditCard
        ),
        AdminModule(
            "Accesos",
            "Registrar entradas al gimnasio",
            Icons.Default.QrCodeScanner
        ),
        AdminModule(
            "Inventario",
            "Consultar productos y existencias",
            Icons.Default.Inventory
        ),
        AdminModule(
            "Ventas",
            "Procesar ventas y cobros",
            Icons.Default.ShoppingCart
        ),
        AdminModule(
            "Historial",
            "Entradas y movimientos financieros",
            Icons.Default.History
        ),
        AdminModule(
            "Caja",
            "Consultar el corte de caja diario",
            Icons.Default.PointOfSale
        ),
        AdminModule(
            "Estadísticas",
            "Ingresos, aforo y membresías",
            Icons.Default.BarChart
        )
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("DYNASTY GYM", fontWeight = FontWeight.Bold)
                        Text(
                            "Panel administrativo • Firebase en vivo",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onLogout) {
                        Icon(
                            Icons.Default.Logout,
                            contentDescription = "Cerrar sesión"
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        "Bienvenido,",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        employeeName,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Administrador del gimnasio",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // Resumen rápido en tiempo real desde Firestore
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SummaryMiniCard(
                    label = "Ingresos hoy",
                    value = "$${"%.0f".format(todayIncome)}",
                    modifier = Modifier.weight(1f)
                )
                SummaryMiniCard(
                    label = "Entradas hoy",
                    value = todayEntries.toString(),
                    modifier = Modifier.weight(1f)
                )
                SummaryMiniCard(
                    label = "Activos",
                    value = "$activeMembers/${members.size}",
                    modifier = Modifier.weight(1f)
                )
            }

            if (expiringSoon > 0) {
                Spacer(Modifier.height(10.dp))
                Card(
                    onClick = { onOpenModule("Membresías") },
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "$expiringSoon membresía(s) próxima(s) a vencer (≤ 5 días). Toca para revisar.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            Text(
                "Módulos de Administración",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            Spacer(Modifier.height(12.dp))

            modules.chunked(2).forEach { rowModules ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    rowModules.forEach { module ->
                        Card(
                            onClick = { onOpenModule(module.title) },
                            modifier = Modifier
                                .weight(1f)
                                .padding(bottom = 12.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 145.dp)
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.Start
                            ) {
                                Icon(
                                    imageVector = module.icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(32.dp)
                                )
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    module.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    module.description,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }

                    if (rowModules.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            OutlinedButton(
                onClick = onLogout,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Cerrar sesión")
            }
        }
    }
}

@Composable
private fun SummaryMiniCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(modifier = modifier) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}
