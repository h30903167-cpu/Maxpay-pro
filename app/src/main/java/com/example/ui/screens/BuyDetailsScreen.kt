package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.local.MarketOrderEntity
import com.example.data.local.UpiAccountEntity
import com.example.data.model.ReceivingBankAccount
import com.example.data.repository.MaxPayRepository
import com.example.ui.components.FloatingSupportButton
import com.example.ui.components.MaxPayTopBar
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MaxBgDark
import com.example.ui.theme.MaxBluePrimary
import com.example.ui.theme.MaxBorderDark
import com.example.ui.theme.MaxCyanAccent
import com.example.ui.theme.MaxDividerDark
import com.example.ui.theme.MaxGoldText
import com.example.ui.theme.MaxPriceRed
import com.example.ui.theme.MaxSuccessGreen
import com.example.ui.theme.MaxSurfaceDark
import com.example.ui.theme.MaxSurfaceElevated
import com.example.ui.theme.MaxTextMuted
import com.example.ui.theme.MaxTextPrimary
import com.example.ui.theme.MaxTextSecondary
import com.example.ui.theme.MaxWarningRed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun BuyDetailsScreen(
    order: MarketOrderEntity,
    upiAccounts: List<UpiAccountEntity>,
    onBack: () -> Unit,
    onOpenSupport: () -> Unit,
    onShowMessage: (String) -> Unit,
    onCompleteOrder: (utrNumber: String, bankLabel: String) -> Unit,
    onCancelOrder: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val banks = remember(order.priceInr) {
        MaxPayRepository.getBanksForOrderAmount(order.priceInr)
    }
    val initialBankIndex = remember(order.orderNo, banks) {
        kotlin.math.abs(order.orderNo.hashCode()) % banks.size
    }
    var selectedBankIndex by remember(order.orderNo, banks) { mutableIntStateOf(initialBankIndex) }
    val selectedBank = banks.getOrElse(selectedBankIndex) { banks.first() }

    val activeUpis = upiAccounts.filter { it.isActive }
    var selectedUpiIndex by remember { mutableIntStateOf(0) }
    val activeUpi = activeUpis.getOrNull(selectedUpiIndex)
    val activeUpiLabel = if (activeUpi != null) {
        "${activeUpi.partnerName.lowercase(Locale.US)}(${activeUpi.upiId})"
    } else {
        "UPI app"
    }

    // 30-minute live countdown timer matching "00 : 29 : 50 Please pay in time"
    var remainingSeconds by remember(order.orderNo) { mutableIntStateOf(29 * 60 + 50) }
    LaunchedEffect(order.orderNo) {
        while (remainingSeconds > 0) {
            delay(1000L)
            remainingSeconds--
        }
    }

    var currentStep by remember { mutableIntStateOf(1) } // 1 = Payment info, 2 = Payment prove, 3 = Audit
    var showProofModal by remember { mutableStateOf(false) }
    var showBankPickerDialog by remember { mutableStateOf(false) }
    var showOrderInfoDialog by remember { mutableStateOf(false) }
    var showCancelConfirmDialog by remember { mutableStateOf(false) }
    var showGoPayFallbackDialog by remember { mutableStateOf(false) }
    var isAuditing by remember { mutableStateOf(false) }

    var proofUri by remember { mutableStateOf<Uri?>(null) }
    var utrNumber by remember { mutableStateOf("") }

    val hrs = remainingSeconds / 3600
    val mins = (remainingSeconds % 3600) / 60
    val secs = remainingSeconds % 60
    val formattedTimer = String.format(Locale.US, "%02d : %02d : %02d", hrs, mins, secs)

    fun copyToClipboard(label: String, value: String) {
        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cb.setPrimaryClip(ClipData.newPlainText(label, value))
        onShowMessage("Copied $label: $value")
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaxBgDark)
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            MaxPayTopBar(
                title = "Buy Itoken details",
                showBack = true,
                onBack = onBack,
                trailing = {
                    IconButton(
                        onClick = { showOrderInfoDialog = true },
                        modifier = Modifier.testTag("buy_details_info_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Assignment,
                            contentDescription = "Order summary",
                            tint = MaxBluePrimary
                        )
                    }
                }
            )

            // Red Countdown Banner matching Screenshot 1
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFFFF1F2))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.AccessTime,
                        contentDescription = null,
                        tint = MaxPriceRed,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "$formattedTimer  Please pay in time",
                        color = MaxPriceRed,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = JetBrainsMonoFamily
                    )
                }
                IconButton(
                    onClick = { showOrderInfoDialog = true },
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = "Payment instructions",
                        tint = MaxGoldText,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            // 3-Step Progress Header: Payment info -> Payment prove -> Audit
            PaymentStepperBar(
                currentStep = currentStep,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaxBgDark)
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            )

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)
            ) {
                // Red UPI Choice Instruction Banner
                item {
                    Text(
                        text = "Please use the $activeUpiLabel of your choice to pay",
                        color = MaxPriceRed,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 22.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = activeUpis.size > 1) {
                                selectedUpiIndex = (selectedUpiIndex + 1) % activeUpis.size
                            }
                            .padding(vertical = 6.dp)
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    // Receiving Bank Switcher Pill (1/6 accounts)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Receiving Account (${selectedBankIndex + 1}/${banks.size})",
                            color = MaxTextSecondary,
                            fontSize = 12.sp
                        )
                        Surface(
                            onClick = { showBankPickerDialog = true },
                            color = MaxSurfaceElevated,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .border(1.dp, MaxBorderDark, RoundedCornerShape(8.dp))
                                .testTag("switch_bank_account_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SwapHoriz,
                                    contentDescription = null,
                                    tint = MaxCyanAccent,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "Change Bank",
                                    color = MaxCyanAccent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }

                // Bank Detail Copy Rows matching Screenshot 1
                item {
                    BankCopyFieldRow(
                        label = "Name",
                        value = selectedBank.accountHolderName,
                        onCopy = { copyToClipboard("Name", selectedBank.accountHolderName) },
                        testTag = "copy_bank_name"
                    )
                    BankCopyFieldRow(
                        label = "Account",
                        value = selectedBank.accountNumber,
                        onCopy = { copyToClipboard("Account", selectedBank.accountNumber) },
                        testTag = "copy_bank_account"
                    )
                    BankCopyFieldRow(
                        label = "IFSC",
                        value = selectedBank.ifscCode,
                        onCopy = { copyToClipboard("IFSC", selectedBank.ifscCode) },
                        testTag = "copy_bank_ifsc"
                    )
                    BankCopyFieldRow(
                        label = "Bank",
                        value = selectedBank.bankName,
                        onCopy = { copyToClipboard("Bank", selectedBank.bankName) },
                        testTag = "copy_bank_name_title"
                    )
                    BankCopyFieldRow(
                        label = "Amount",
                        value = "${order.priceInr.toInt()}",
                        onCopy = { copyToClipboard("Amount", "${order.priceInr.toInt()}") },
                        testTag = "copy_bank_amount"
                    )
                }

                // Red Notice Block + Inline Cancel Link
                item {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Notice: The remittance amount must be consistent, otherwise the transaction will not be completed.",
                        color = MaxPriceRed,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 20.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Notice: If you have already paid, please wait patiently for the transaction review, please do not cancel the order",
                        color = MaxPriceRed,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 20.sp
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    val cancelText = buildAnnotatedString {
                        withStyle(SpanStyle(color = MaxTextSecondary)) {
                            append("Unable to complete payment ")
                        }
                        withStyle(
                            SpanStyle(
                                color = MaxPriceRed,
                                fontWeight = FontWeight.SemiBold,
                                textDecoration = TextDecoration.Underline
                            )
                        ) {
                            append("Cancel")
                        }
                        withStyle(SpanStyle(color = MaxTextSecondary)) {
                            append(" my order.")
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showCancelConfirmDialog = true }
                            .padding(vertical = 8.dp)
                            .testTag("cancel_buy_order_inline"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = cancelText, fontSize = 14.sp)
                    }
                }
            }

            // Bottom Fixed Action Buttons: Go pay | Upload Proof
            HorizontalDivider(color = MaxDividerDark)
            Surface(
                color = Color.White,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val upiUri = Uri.parse(
                                "upi://pay?pa=${Uri.encode("${selectedBank.accountNumber}@${selectedBank.ifscCode.lowercase(Locale.US)}.ifsc.npci")}" +
                                    "&pn=${Uri.encode(selectedBank.accountHolderName)}" +
                                    "&am=${order.priceInr.toInt()}" +
                                    "&cu=INR" +
                                    "&tn=${Uri.encode("MaxPay${order.orderNo.takeLast(6)}")}"
                            )
                            val intent = Intent(Intent.ACTION_VIEW, upiUri)
                            try {
                                context.startActivity(Intent.createChooser(intent, "Pay ₹${order.priceInr.toInt()} via UPI"))
                            } catch (_: Exception) {
                                showGoPayFallbackDialog = true
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaxBluePrimary.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("go_pay_button")
                    ) {
                        Text(
                            text = "Go pay",
                            color = MaxBluePrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Button(
                        onClick = {
                            currentStep = 2
                            showProofModal = true
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaxBluePrimary),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("upload_proof_button")
                    ) {
                        Text(
                            text = "Upload Proof",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        FloatingSupportButton(
            onClick = onOpenSupport,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 142.dp)
        )
    }

    // Upload Payment Proof Modal matching Screenshot 2
    if (showProofModal) {
        UploadPaymentProofDialog(
            proofUri = proofUri,
            utrNumber = utrNumber,
            isAuditing = isAuditing,
            onPickScreenshot = { uri -> proofUri = uri },
            onUtrChange = { utrNumber = it },
            onShowMessage = onShowMessage,
            onDismiss = {
                if (!isAuditing) {
                    showProofModal = false
                    if (proofUri == null) currentStep = 1
                }
            },
            onSubmit = {
                when {
                    proofUri == null -> {
                        onShowMessage("Please upload payment screenshot first.")
                    }
                    utrNumber.trim().length < 10 -> {
                        onShowMessage("Please enter valid UTR number (at least 10 digits).")
                    }
                    else -> {
                        isAuditing = true
                        currentStep = 3
                        scope.launch {
                            delay(700L)
                            val bankSummary = "${selectedBank.bankName} • ${selectedBank.accountHolderName} (${selectedBank.accountNumber})"
                            onCompleteOrder(utrNumber.trim(), bankSummary)
                            isAuditing = false
                            showProofModal = false
                        }
                    }
                }
            }
        )
    }

    // Eligible Receiving Bank Accounts Switcher Dialog for this order tier
    if (showBankPickerDialog) {
        AlertDialog(
            onDismissRequest = { showBankPickerDialog = false },
            containerColor = MaxSurfaceElevated,
            title = { Text("Select Receiving Bank Account", color = MaxTextPrimary, fontSize = 17.sp) },
            text = {
                LazyColumn(
                    modifier = Modifier.height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(banks.size) { idx ->
                        val bank = banks[idx]
                        val isSelected = idx == selectedBankIndex
                        Surface(
                            onClick = {
                                selectedBankIndex = idx
                                showBankPickerDialog = false
                            },
                            color = if (isSelected) Color(0x220091FF) else MaxSurfaceDark,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, if (isSelected) MaxBluePrimary else MaxBorderDark, RoundedCornerShape(10.dp))
                                .testTag("select_bank_${bank.id}")
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(bank.bankName, color = MaxTextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    if (isSelected) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaxSuccessGreen, modifier = Modifier.size(18.dp))
                                    }
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Text("Name: ${bank.accountHolderName}", color = MaxTextSecondary, fontSize = 12.sp)
                                Text(
                                    text = "A/C: ${bank.accountNumber}  •  IFSC: ${bank.ifscCode}",
                                    color = MaxCyanAccent,
                                    fontSize = 11.sp,
                                    fontFamily = JetBrainsMonoFamily
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBankPickerDialog = false }) {
                    Text("Close", color = MaxBluePrimary)
                }
            }
        )
    }

    if (showOrderInfoDialog) {
        AlertDialog(
            onDismissRequest = { showOrderInfoDialog = false },
            containerColor = MaxSurfaceElevated,
            title = { Text("Order Summary", color = MaxTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Order No: ${order.orderNo}", color = MaxTextSecondary, fontFamily = JetBrainsMonoFamily, fontSize = 12.sp)
                    Text("Pay Amount: ₹ ${String.format(Locale.US, "%.2f", order.priceInr)}", color = MaxPriceRed, fontWeight = FontWeight.Bold, fontFamily = JetBrainsMonoFamily)
                    Text("Reward Rate: ${order.rewardLabel} (+${String.format(Locale.US, "%.2f", order.rewardAmount)})", color = MaxGoldText, fontSize = 13.sp)
                    Text("Credit IToken: ${String.format(Locale.US, "%.2f", order.itokenTotal)} IToken", color = MaxBluePrimary, fontWeight = FontWeight.Bold, fontFamily = JetBrainsMonoFamily)
                    HorizontalDivider(color = MaxDividerDark)
                    Text("Payee: ${selectedBank.accountHolderName}", color = MaxTextPrimary, fontSize = 13.sp)
                    Text("Bank: ${selectedBank.bankName}", color = MaxTextSecondary, fontSize = 12.sp)
                    Text("A/C: ${selectedBank.accountNumber} (${selectedBank.ifscCode})", color = MaxTextSecondary, fontSize = 12.sp, fontFamily = JetBrainsMonoFamily)
                }
            },
            confirmButton = {
                TextButton(onClick = { showOrderInfoDialog = false }) {
                    Text("OK", color = MaxBluePrimary)
                }
            }
        )
    }

    if (showCancelConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showCancelConfirmDialog = false },
            containerColor = MaxSurfaceElevated,
            title = { Text("Cancel this order?", color = MaxTextPrimary) },
            text = {
                Text(
                    "If you have already paid, do NOT cancel this order. Cancel only if no payment was sent.",
                    color = MaxTextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCancelConfirmDialog = false
                        onCancelOrder()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaxPriceRed)
                ) {
                    Text("Cancel Order", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelConfirmDialog = false }) {
                    Text("Keep Order", color = MaxTextSecondary)
                }
            }
        )
    }

    if (showGoPayFallbackDialog) {
        AlertDialog(
            onDismissRequest = { showGoPayFallbackDialog = false },
            containerColor = MaxSurfaceElevated,
            title = { Text("Transfer ₹${order.priceInr.toInt()} via UPI / IMPS", color = MaxTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Open your banking/UPI app and transfer exact amount ₹${order.priceInr.toInt()} to:",
                        color = MaxTextSecondary,
                        fontSize = 13.sp
                    )
                    Text("Name: ${selectedBank.accountHolderName}", color = MaxTextPrimary, fontWeight = FontWeight.SemiBold)
                    Text("A/C: ${selectedBank.accountNumber}", color = MaxCyanAccent, fontFamily = JetBrainsMonoFamily)
                    Text("IFSC: ${selectedBank.ifscCode}", color = MaxCyanAccent, fontFamily = JetBrainsMonoFamily)
                    Text("Bank: ${selectedBank.bankName}", color = MaxTextSecondary)
                    Text("After paying, tap 'Upload Proof' with screenshot & UTR.", color = MaxGoldText, fontSize = 12.sp)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showGoPayFallbackDialog = false
                        currentStep = 2
                        showProofModal = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaxBluePrimary)
                ) {
                    Text("Upload Proof", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showGoPayFallbackDialog = false }) {
                    Text("Close", color = MaxTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun PaymentStepperBar(
    currentStep: Int,
    modifier: Modifier = Modifier
) {
    val steps = listOf("Payment info", "Payment prove", "Audit")
    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            steps.indices.forEach { idx ->
                val stepNum = idx + 1
                val active = stepNum <= currentStep
                if (active && stepNum == currentStep) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = MaxBluePrimary,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(if (active) 12.dp else 7.dp)
                            .clip(CircleShape)
                            .background(if (active) MaxBluePrimary else MaxTextMuted)
                    )
                }
                if (idx < steps.lastIndex) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(1.5.dp)
                            .padding(horizontal = 6.dp)
                            .background(if (currentStep > stepNum) MaxBluePrimary else MaxDividerDark)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            steps.forEachIndexed { idx, label ->
                val active = (idx + 1) <= currentStep
                Text(
                    text = label,
                    color = if (active) MaxBluePrimary else MaxTextMuted,
                    fontSize = 13.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    textAlign = when (idx) {
                        0 -> TextAlign.Start
                        1 -> TextAlign.Center
                        else -> TextAlign.End
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun BankCopyFieldRow(
    label: String,
    value: String,
    onCopy: () -> Unit,
    testTag: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = MaxTextSecondary,
                fontSize = 15.sp,
                modifier = Modifier.width(86.dp)
            )
            Text(
                text = value,
                color = MaxTextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = if (label == "Account" || label == "IFSC" || label == "Amount") JetBrainsMonoFamily else null,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedButton(
                onClick = onCopy,
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, MaxBluePrimary.copy(alpha = 0.65f)),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                modifier = Modifier
                    .height(32.dp)
                    .testTag(testTag)
            ) {
                Text(
                    text = "Copy",
                    color = MaxBluePrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        HorizontalDivider(color = MaxDividerDark)
    }
}

@Composable
private fun UploadPaymentProofDialog(
    proofUri: Uri?,
    utrNumber: String,
    isAuditing: Boolean,
    onPickScreenshot: (Uri) -> Unit,
    onUtrChange: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit
) {
    val context = LocalContext.current
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onPickScreenshot(uri)
        }
    }

    val previewBitmap by produceState<ImageBitmap?>(initialValue = null, proofUri) {
        value = if (proofUri == null) null else withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openInputStream(proofUri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)?.asImageBitmap()
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = Color.White,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaxDividerDark, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp, start = 16.dp, end = 12.dp)
                ) {
                    Text(
                        text = "Upload payment proof",
                        color = MaxTextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.Center)
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = MaxTextSecondary
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Upload the payment screenshot with UTR (required)",
                        color = MaxTextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "Please be sure to upload the transfer proof (upload even in pending status) and complete the upload within 20 minutes. Otherwise this order will be cancelled!\nAdditionally, uploading fake proof may result in your account being banned!",
                        color = MaxPriceRed,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Dashed upload box matching Screenshot 2
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(124.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !isAuditing) {
                                try {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                } catch (_: Exception) {
                                    onShowMessage("Photo picker unavailable on this device.")
                                }
                            }
                            .testTag("pick_proof_screenshot_box"),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawRoundRect(
                                color = if (proofUri != null) MaxSuccessGreen else MaxTextMuted,
                                style = Stroke(
                                    width = 2.5f,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                                ),
                                cornerRadius = CornerRadius(16f, 16f)
                            )
                        }

                        if (previewBitmap != null) {
                            Box(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                                Image(
                                    bitmap = previewBitmap!!,
                                    contentDescription = "Payment Proof Screenshot",
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(6.dp)),
                                    contentScale = ContentScale.Crop
                                )
                                Surface(
                                    color = Color(0xE6059669),
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(6.dp)
                                ) {
                                    Text(
                                        text = "Screenshot Attached ✓ (Tap to change)",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        } else if (proofUri != null) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaxSuccessGreen, modifier = Modifier.size(28.dp))
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Payment screenshot selected ✓\nTap to change",
                                    color = MaxSuccessGreen,
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Default.AddPhotoAlternate,
                                    contentDescription = "Upload screenshot",
                                    tint = MaxBluePrimary,
                                    modifier = Modifier.size(28.dp)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Click to upload payment\nscreenshot",
                                    color = MaxBluePrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = utrNumber,
                        onValueChange = { if (it.length <= 16) onUtrChange(it.filter { c -> c.isDigit() }) },
                        label = { Text("Enter 12-Digit UTR Number (required)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        enabled = !isAuditing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("proof_utr_input")
                    )

                    if (isAuditing) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                color = MaxBluePrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Auditing UTR & payment screenshot...",
                                color = MaxCyanAccent,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaxDividerDark)

                // Cancel | Submit split footer matching Screenshot 2
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .clickable(enabled = !isAuditing, onClick = onDismiss)
                            .testTag("proof_modal_cancel"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Cancel",
                            color = MaxTextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    VerticalDivider(color = MaxDividerDark)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .clickable(enabled = !isAuditing, onClick = onSubmit)
                            .testTag("proof_modal_submit"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isAuditing) "Auditing..." else "Submit",
                            color = MaxBluePrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
