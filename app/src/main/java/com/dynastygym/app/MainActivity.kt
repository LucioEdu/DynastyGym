package com.dynastygym.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dynastygym.app.data.model.AccessLog
import com.dynastygym.app.data.model.CashClosure
import com.dynastygym.app.data.model.Member
import com.dynastygym.app.data.model.Product
import com.dynastygym.app.data.model.TransactionRecord
import com.dynastygym.app.data.model.UserProfile
import com.dynastygym.app.data.repository.AuthRepository
import com.dynastygym.app.data.repository.FirestoreRepository
import com.dynastygym.app.ui.auth.AuthScreen
import com.dynastygym.app.ui.client.ClientMainScreen
import com.dynastygym.app.ui.employee.AccessModuleScreen
import com.dynastygym.app.ui.employee.CashRegisterModuleScreen
import com.dynastygym.app.ui.employee.HistoryModuleScreen
import com.dynastygym.app.ui.employee.InventoryModuleScreen
import com.dynastygym.app.ui.employee.MembersModuleScreen
import com.dynastygym.app.ui.employee.MembershipsModuleScreen
import com.dynastygym.app.ui.employee.PosSalesModuleScreen
import com.dynastygym.app.ui.employee.StatisticsModuleScreen
import com.dynastygym.app.ui.home.AdminDashboardScreen
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            DynastyGymApp()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DynastyGymApp() {
    val authRepository = remember { AuthRepository() }
    val firestoreRepository = remember { FirestoreRepository() }

    var checkingSession by remember { mutableStateOf(true) }
    var currentUser by remember { mutableStateOf<UserProfile?>(null) }
    var activeEmployeeModule by remember { mutableStateOf<String?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val notify: (String) -> Unit = { msg ->
        if (msg.isNotBlank()) {
            scope.launch {
                snackbarHostState.showSnackbar(msg)
            }
        }
    }

    // Restaurar sesión activa de Firebase Auth al abrir la app (HU-01 / HU-02)
    LaunchedEffect(Unit) {
        authRepository.getCurrentUserProfile { restoredProfile ->
            currentUser = restoredProfile
            checkingSession = false
        }
    }

    // Estados sincronizados en tiempo real con Cloud Firestore (HU-20 a HU-26)
    var members by remember { mutableStateOf<List<Member>>(emptyList()) }
    var clientMember by remember { mutableStateOf<Member?>(null) }
    var products by remember { mutableStateOf<List<Product>>(emptyList()) }
    var accessLogs by remember { mutableStateOf<List<AccessLog>>(emptyList()) }
    var transactions by remember { mutableStateOf<List<TransactionRecord>>(emptyList()) }
    var cashClosures by remember { mutableStateOf<List<CashClosure>>(emptyList()) }

    DisposableEffect(currentUser?.uid, currentUser?.role) {
        val user = currentUser
        if (user == null) {
            members = emptyList()
            clientMember = null
            products = emptyList()
            accessLogs = emptyList()
            transactions = emptyList()
            cashClosures = emptyList()
            onDispose { }
        } else {
            val prodListener = firestoreRepository.observeProducts(
                onUpdate = { products = it },
                onError = { notify(it) }
            )
            val txListener = firestoreRepository.observeTransactions(
                onUpdate = { transactions = it },
                onError = { notify(it) }
            )

            if (user.role.equals("empleado", ignoreCase = true)) {
                val membersListener = firestoreRepository.observeMembers(
                    onUpdate = { members = it },
                    onError = { notify(it) }
                )
                val accessListener = firestoreRepository.observeAccessLogs(
                    onUpdate = { accessLogs = it },
                    onError = { notify(it) }
                )
                val closuresListener = firestoreRepository.observeCashClosures(
                    onUpdate = { cashClosures = it },
                    onError = { notify(it) }
                )
                onDispose {
                    prodListener.remove()
                    txListener.remove()
                    membersListener.remove()
                    accessListener.remove()
                    closuresListener.remove()
                }
            } else {
                val clientMemberListener = firestoreRepository.observeClientMember(
                    uid = user.uid,
                    email = user.email,
                    name = user.name,
                    onUpdate = { clientMember = it },
                    onError = { notify(it) }
                )
                onDispose {
                    prodListener.remove()
                    txListener.remove()
                    clientMemberListener.remove()
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFFFF762E),
            secondary = Color(0xFFFFB27B),
            background = Color(0xFF101114),
            surface = Color(0xFF1B1D22)
        )
    ) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when {
                    checkingSession -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator()
                                Spacer(Modifier.height(12.dp))
                                Text("Conectando con Firebase...")
                            }
                        }
                    }

                    currentUser == null -> {
                        AuthScreen(
                            onAuthenticated = { profile ->
                                activeEmployeeModule = null
                                currentUser = profile
                                notify("Bienvenido, ${profile.name}")
                            }
                        )
                    }

                    currentUser!!.role.equals("empleado", ignoreCase = true) -> {
                        val employee = currentUser!!
                        val selectedModule = activeEmployeeModule

                        if (selectedModule == null) {
                            AdminDashboardScreen(
                                employeeName = employee.name,
                                members = members,
                                products = products,
                                accessLogs = accessLogs,
                                transactions = transactions,
                                onOpenModule = { module ->
                                    activeEmployeeModule = module
                                },
                                onLogout = {
                                    authRepository.logout()
                                    activeEmployeeModule = null
                                    currentUser = null
                                }
                            )
                        } else {
                            BackHandler {
                                activeEmployeeModule = null
                            }
                            Scaffold(
                                topBar = {
                                    TopAppBar(
                                        title = {
                                            Column {
                                                Text(selectedModule, fontWeight = FontWeight.Bold)
                                                Text(
                                                    "Dynasty Gym • ${employee.name}",
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                        },
                                        navigationIcon = {
                                            IconButton(onClick = { activeEmployeeModule = null }) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                                    contentDescription = "Volver al panel"
                                                )
                                            }
                                        },
                                        actions = {
                                            IconButton(onClick = {
                                                authRepository.logout()
                                                activeEmployeeModule = null
                                                currentUser = null
                                            }) {
                                                Icon(
                                                    imageVector = Icons.Default.Logout,
                                                    contentDescription = "Cerrar sesión"
                                                )
                                            }
                                        }
                                    )
                                }
                            ) { modPadding ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(modPadding)
                                ) {
                                    when (selectedModule) {
                                        "Socios" -> MembersModuleScreen(
                                            members = members,
                                            employeeName = employee.name,
                                            repository = firestoreRepository,
                                            onNotify = notify
                                        )
                                        "Membresías" -> MembershipsModuleScreen(
                                            members = members,
                                            employeeName = employee.name,
                                            repository = firestoreRepository,
                                            onNotify = notify
                                        )
                                        "Accesos" -> AccessModuleScreen(
                                            members = members,
                                            accessLogs = accessLogs,
                                            employeeName = employee.name,
                                            repository = firestoreRepository,
                                            onNotify = notify
                                        )
                                        "Inventario" -> InventoryModuleScreen(
                                            products = products,
                                            repository = firestoreRepository,
                                            onNotify = notify
                                        )
                                        "Ventas" -> PosSalesModuleScreen(
                                            products = products,
                                            employeeName = employee.name,
                                            repository = firestoreRepository,
                                            onNotify = notify
                                        )
                                        "Historial" -> HistoryModuleScreen(
                                            accessLogs = accessLogs,
                                            transactions = transactions
                                        )
                                        "Caja" -> CashRegisterModuleScreen(
                                            transactions = transactions,
                                            cashClosures = cashClosures,
                                            employeeName = employee.name,
                                            repository = firestoreRepository,
                                            onNotify = notify
                                        )
                                        "Estadísticas" -> StatisticsModuleScreen(
                                            members = members,
                                            products = products,
                                            accessLogs = accessLogs,
                                            transactions = transactions,
                                            onNavigateToMemberships = {
                                                activeEmployeeModule = "Membresías"
                                            }
                                        )
                                        else -> {
                                            activeEmployeeModule = null
                                        }
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        val client = currentUser!!
                        ClientMainScreen(
                            profile = client,
                            member = clientMember,
                            products = products,
                            transactions = transactions,
                            repository = firestoreRepository,
                            onLogout = {
                                authRepository.logout()
                                currentUser = null
                            },
                            onNotify = notify
                        )
                    }
                }
            }
        }
    }
}
