package com.yuna.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.UUID

/**
 * Central policy for actions YUNA may perform.
 *
 * SAFE actions do not interrupt the user with an approval prompt.
 * SENSITIVE actions require an explicit, per-action approval.
 * FINANCIAL actions are never executed by YUNA itself: the user must finish
 * them in their bank's official app or another trusted provider surface.
 */
enum class YunaActionType {
    OPEN_APP,
    OPEN_SETTINGS,
    WEB_SEARCH,
    READ_DEVICE_INFO,
    CREATE_LOCAL_REMINDER,
    START_TIMER,
    SEND_MESSAGE,
    SEND_EMAIL,
    PUBLISH_CONTENT,
    DELETE_FILE,
    DELETE_ACCOUNT,
    CHANGE_SECURITY_SETTING,
    PURCHASE,
    SUBSCRIBE,
    TRANSFER_MONEY,
    MAKE_PAYMENT,
    UNKNOWN
}

enum class YunaActionRisk { SAFE, SENSITIVE, FINANCIAL_HANDOFF, BLOCKED }

data class YunaAction(
    val id: String = UUID.randomUUID().toString(),
    val type: YunaActionType,
    val title: String,
    val description: String,
    val destination: String? = null,
    val amountMinor: Long? = null,
    val currency: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis()
)

object YunaActionPolicy {
    private val sensitive = setOf(
        YunaActionType.SEND_MESSAGE,
        YunaActionType.SEND_EMAIL,
        YunaActionType.PUBLISH_CONTENT,
        YunaActionType.DELETE_FILE,
        YunaActionType.DELETE_ACCOUNT,
        YunaActionType.CHANGE_SECURITY_SETTING,
        YunaActionType.PURCHASE,
        YunaActionType.SUBSCRIBE
    )

    fun riskOf(action: YunaAction): YunaActionRisk = when (action.type) {
        YunaActionType.TRANSFER_MONEY,
        YunaActionType.MAKE_PAYMENT -> YunaActionRisk.FINANCIAL_HANDOFF
        in sensitive -> YunaActionRisk.SENSITIVE
        YunaActionType.UNKNOWN -> YunaActionRisk.BLOCKED
        else -> YunaActionRisk.SAFE
    }

    fun requiresApproval(action: YunaAction): Boolean =
        riskOf(action) == YunaActionRisk.SENSITIVE

    fun mayRunWithoutPrompt(action: YunaAction): Boolean =
        riskOf(action) == YunaActionRisk.SAFE
}

/**
 * Every executor must call this gate before carrying out an action.
 * Financial operations deliberately return a hand-off result instead of
 * calling a payment API, touching banking credentials, or submitting a transfer.
 */
sealed interface YunaGateResult {
    data object Allowed : YunaGateResult
    data object ApprovalRequired : YunaGateResult
    data object FinancialHandoffRequired : YunaGateResult
    data object Blocked : YunaGateResult
}

object YunaPermissionGate {
    fun evaluate(action: YunaAction): YunaGateResult = when (YunaActionPolicy.riskOf(action)) {
        YunaActionRisk.SAFE -> YunaGateResult.Allowed
        YunaActionRisk.SENSITIVE -> YunaGateResult.ApprovalRequired
        YunaActionRisk.FINANCIAL_HANDOFF -> YunaGateResult.FinancialHandoffRequired
        YunaActionRisk.BLOCKED -> YunaGateResult.Blocked
    }
}

/**
 * The dialog is intentionally action-specific. It shows the exact operation
 * and destination so a caller can bind approval to this immutable action object.
 * The caller must discard approval if any field changes and ask again.
 */
@Composable
fun YunaApprovalDialog(
    action: YunaAction,
    onApprove: (YunaAction) -> Unit,
    onReject: (YunaAction) -> Unit
) {
    var reviewed by remember(action.id) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { onReject(action) },
        shape = RoundedCornerShape(24.dp),
        title = {
            Text("YUNA ruxsat so‘rayapti", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(action.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(action.description, style = MaterialTheme.typography.bodyMedium)
                action.destination?.let {
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp)) {
                        Text("Qabul qiluvchi / manzil: $it", modifier = Modifier.padding(12.dp))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = reviewed, onCheckedChange = { reviewed = it })
                    Text("Amal va manzilni tekshirdim")
                }
                Text(
                    "Tasdiq faqat shu ko‘rsatilgan amal uchun amal qiladi. Tafsilotlar o‘zgarsa, YUNA qayta ruxsat so‘raydi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                enabled = reviewed,
                onClick = { onApprove(action) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF168BFF))
            ) { Text("Tasdiqlash") }
        },
        dismissButton = {
            OutlinedButton(onClick = { onReject(action) }) { Text("Bekor qilish") }
        }
    )
}

/**
 * Dedicated financial warning. YUNA does not initiate or complete a bank
 * transfer; it can only explain the steps and let the user continue manually
 * in the official bank application.
 */
@Composable
fun YunaFinancialHandoffDialog(
    action: YunaAction,
    onContinueManually: (YunaAction) -> Unit,
    onCancel: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onCancel,
        shape = RoundedCornerShape(24.dp),
        title = { Text("Bank ilovasida davom eting", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(action.title, fontWeight = FontWeight.SemiBold)
                Text(action.description)
                action.destination?.let { Text("Qabul qiluvchi: $it") }
                Text(
                    "Pul o‘tkazmasini YUNA avtomatik bajarmaydi. Bankning rasmiy ilovasida qabul qiluvchi, summa va rekvizitlarni o‘zingiz tekshirib, operatsiyani tasdiqlang.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            Button(onClick = { onContinueManually(action) }) { Text("Bank ilovasiga o‘tish") }
        },
        dismissButton = {
            OutlinedButton(onClick = onCancel) { Text("Bekor qilish") }
        }
    )
}
