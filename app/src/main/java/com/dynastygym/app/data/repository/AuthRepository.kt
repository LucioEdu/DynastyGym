package com.dynastygym.app.data.repository

import com.dynastygym.app.data.model.UserProfile
import com.dynastygym.app.util.DateUtils
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class AuthRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    companion object {
        const val EMPLOYEE_ACCESS_CODE = "DYNASTY2026"
    }

    fun registerClient(
        name: String,
        email: String,
        password: String,
        onResult: (Result<UserProfile>) -> Unit
    ) {
        registerUser(
            name = name,
            email = email,
            password = password,
            isEmployee = false,
            employeeCode = "",
            onResult = onResult
        )
    }

    fun registerUser(
        name: String,
        email: String,
        password: String,
        isEmployee: Boolean,
        employeeCode: String,
        onResult: (Result<UserProfile>) -> Unit
    ) {
        val cleanName = name.trim()
        val cleanEmail = email.trim().lowercase()

        if (cleanName.isBlank() || cleanEmail.isBlank() || password.length < 6) {
            onResult(
                Result.failure(
                    IllegalArgumentException(
                        "Completa todos los campos. La contraseña debe tener al menos 6 caracteres."
                    )
                )
            )
            return
        }

        if (isEmployee && employeeCode.trim() != EMPLOYEE_ACCESS_CODE) {
            onResult(
                Result.failure(
                    IllegalArgumentException(
                        "Código de empleado inválido. Usa $EMPLOYEE_ACCESS_CODE o regístrate como cliente."
                    )
                )
            )
            return
        }

        val assignedRole = if (isEmployee) "empleado" else "cliente"

        auth.createUserWithEmailAndPassword(cleanEmail, password)
            .addOnSuccessListener { result ->
                val firebaseUser = result.user
                if (firebaseUser == null) {
                    onResult(Result.failure(Exception("No se pudo obtener el usuario de Firebase.")))
                    return@addOnSuccessListener
                }

                val profile = UserProfile(
                    uid = firebaseUser.uid,
                    name = cleanName,
                    email = cleanEmail,
                    role = assignedRole,
                    createdAt = System.currentTimeMillis()
                )

                val userMap = mapOf(
                    "uid" to profile.uid,
                    "name" to profile.name,
                    "email" to profile.email,
                    "role" to profile.role,
                    "createdAt" to profile.createdAt
                )

                db.collection("users")
                    .document(firebaseUser.uid)
                    .set(userMap)
                    .addOnSuccessListener {
                        if (assignedRole == "cliente") {
                            ensureMemberProfileForClient(firebaseUser.uid, cleanName, cleanEmail) {
                                onResult(Result.success(profile))
                            }
                        } else {
                            onResult(Result.success(profile))
                        }
                    }
                    .addOnFailureListener { error ->
                        onResult(Result.failure(error))
                    }
            }
            .addOnFailureListener { error ->
                onResult(Result.failure(error))
            }
    }

    private fun ensureMemberProfileForClient(
        uid: String,
        name: String,
        email: String,
        onDone: () -> Unit
    ) {
        db.collection("members")
            .whereEqualTo("email", email)
            .limit(1)
            .get()
            .addOnSuccessListener { existingSnap ->
                if (!existingSnap.isEmpty) {
                    val doc = existingSnap.documents.first()
                    doc.reference.update(
                        mapOf(
                            "uid" to uid,
                            "name" to name.ifBlank { doc.getString("name") ?: "Socio" }
                        )
                    ).addOnCompleteListener { onDone() }
                } else {
                    db.collection("members")
                        .get()
                        .addOnSuccessListener { allMembers ->
                            val maxNum = allMembers.documents.mapNotNull {
                                it.getLong("memberNumber")?.toInt()
                            }.maxOrNull() ?: 1000
                            val nextNumber = maxNum + 1
                            val now = DateUtils.startOfDayMillis()
                            val memberData = mapOf(
                                "memberNumber" to nextNumber,
                                "uid" to uid,
                                "name" to name,
                                "email" to email,
                                "phone" to "",
                                "planName" to "Sin plan asignado",
                                "startDateMillis" to now,
                                "endDateMillis" to DateUtils.addDaysMillis(now, -1),
                                "status" to "Vencida"
                            )
                            db.collection("members")
                                .document(uid)
                                .set(memberData)
                                .addOnCompleteListener { onDone() }
                        }
                        .addOnFailureListener { onDone() }
                }
            }
            .addOnFailureListener { onDone() }
    }

    fun login(
        email: String,
        password: String,
        onResult: (Result<UserProfile>) -> Unit
    ) {
        val cleanEmail = email.trim().lowercase()

        if (cleanEmail.isBlank() || password.isBlank()) {
            onResult(
                Result.failure(
                    IllegalArgumentException("Ingresa tu correo electrónico y contraseña.")
                )
            )
            return
        }

        auth.signInWithEmailAndPassword(cleanEmail, password)
            .addOnSuccessListener { result ->
                val uid = result.user?.uid
                if (uid == null) {
                    auth.signOut()
                    onResult(Result.failure(Exception("Usuario no válido.")))
                    return@addOnSuccessListener
                }
                fetchUserProfile(uid, cleanEmail, onResult)
            }
            .addOnFailureListener { error ->
                onResult(Result.failure(error))
            }
    }

    fun getCurrentUserProfile(onResult: (UserProfile?) -> Unit) {
        val currentUser = auth.currentUser
        if (currentUser == null) {
            onResult(null)
            return
        }
        fetchUserProfile(currentUser.uid, currentUser.email ?: "") { result ->
            onResult(result.getOrNull())
        }
    }

    private fun fetchUserProfile(
        uid: String,
        fallbackEmail: String,
        onResult: (Result<UserProfile>) -> Unit
    ) {
        db.collection("users")
            .document(uid)
            .get()
            .addOnSuccessListener { document ->
                if (!document.exists()) {
                    auth.signOut()
                    onResult(
                        Result.failure(
                            Exception("No existe el perfil del usuario en Firestore.")
                        )
                    )
                    return@addOnSuccessListener
                }

                val normalizedRole = (document.getString("role") ?: "").trim().lowercase()
                val profile = UserProfile(
                    uid = uid,
                    name = document.getString("name") ?: "Usuario",
                    email = document.getString("email") ?: fallbackEmail,
                    role = normalizedRole,
                    createdAt = document.getLong("createdAt") ?: 0L
                )

                if (profile.role !in listOf("cliente", "empleado")) {
                    auth.signOut()
                    onResult(
                        Result.failure(
                            Exception("El rol del usuario no es válido (debe ser 'cliente' o 'empleado').")
                        )
                    )
                } else {
                    if (profile.role == "cliente") {
                        ensureMemberProfileForClient(profile.uid, profile.name, profile.email) {
                            onResult(Result.success(profile))
                        }
                    } else {
                        onResult(Result.success(profile))
                    }
                }
            }
            .addOnFailureListener { error ->
                auth.signOut()
                onResult(Result.failure(error))
            }
    }

    fun sendPasswordReset(
        email: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank()) {
            onResult(
                Result.failure(
                    IllegalArgumentException("Ingresa tu correo electrónico para recuperar la contraseña.")
                )
            )
            return
        }

        auth.sendPasswordResetEmail(cleanEmail)
            .addOnSuccessListener { onResult(Result.success(Unit)) }
            .addOnFailureListener { error -> onResult(Result.failure(error)) }
    }

    fun logout() {
        auth.signOut()
    }

    fun currentUserUid(): String? = auth.currentUser?.uid
}
