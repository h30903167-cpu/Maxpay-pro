package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.MarketOrderEntity
import com.example.data.local.MaxPayDatabase
import com.example.data.local.OrderHistoryEntity
import com.example.data.local.TransferHistoryEntity
import com.example.data.local.UpiAccountEntity
import com.example.data.local.UserAccountEntity
import com.example.data.model.SupportChatMessage
import com.example.data.repository.MaxPayRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class MaxPayViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: MaxPayRepository
    private val prefs = application.getSharedPreferences("maxpay_prefs", Context.MODE_PRIVATE)

    private val _isInitializing = MutableStateFlow(true)
    val isInitializing: StateFlow<Boolean> = _isInitializing.asStateFlow()

    private val _isLoggedOut = MutableStateFlow(false)
    val isLoggedOut: StateFlow<Boolean> = _isLoggedOut.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _isLiveFeedEnabled = MutableStateFlow(true)
    val isLiveFeedEnabled: StateFlow<Boolean> = _isLiveFeedEnabled.asStateFlow()

    private val _activeOrderForPayment = MutableStateFlow<MarketOrderEntity?>(null)
    val activeOrderForPayment: StateFlow<MarketOrderEntity?> = _activeOrderForPayment.asStateFlow()

    private val _supportChats = MutableStateFlow<Map<String, List<SupportChatMessage>>>(emptyMap())
    val supportChats: StateFlow<Map<String, List<SupportChatMessage>>> = _supportChats.asStateFlow()

    val currentUser: StateFlow<UserAccountEntity?>
    val availableOrders: StateFlow<List<MarketOrderEntity>>
    val orderHistory: StateFlow<List<OrderHistoryEntity>>
    val upiAccounts: StateFlow<List<UpiAccountEntity>>
    val transferHistory: StateFlow<List<TransferHistoryEntity>>

    init {
        val dao = MaxPayDatabase.getInstance(application).maxPayDao()
        repository = MaxPayRepository(dao)

        currentUser = repository.loggedInUser.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

        availableOrders = repository.availableOrders.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

        orderHistory = currentUser.flatMapLatest { user ->
            if (user == null) flowOf(emptyList()) else repository.observeOrderHistory(user.phone)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

        upiAccounts = currentUser.flatMapLatest { user ->
            if (user == null) flowOf(emptyList()) else repository.observeUpiAccounts(user.phone)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

        transferHistory = currentUser.flatMapLatest { user ->
            if (user == null) flowOf(emptyList()) else repository.observeTransferHistory(user.phone)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

        // Seed initial database & auto-enter workspace unless user explicitly logged out
        viewModelScope.launch {
            val explicitlyLoggedOut = prefs.getBoolean("explicitly_logged_out", false)
            repository.ensureSeededData(allowAutoLogin = !explicitlyLoggedOut)
            if (!explicitlyLoggedOut) {
                repository.loggedInUser.first { it != null }
            }
            _isLoggedOut.value = explicitlyLoggedOut
            initSupportChats()
            _isInitializing.value = false
        }

        // Live auto-rotating market order book every 3 seconds (max 2 orders per price)
        viewModelScope.launch {
            while (isActive) {
                delay(3000L)
                if (_isLiveFeedEnabled.value && currentUser.value != null) {
                    repository.rotateLiveMarketOrders(forceReset = true)
                }
            }
        }
    }

    fun toggleLiveFeed() {
        _isLiveFeedEnabled.value = !_isLiveFeedEnabled.value
    }

    private fun initSupportChats() {
        val now = timeNow()
        val initial = MaxPayRepository.supportChannels.associate { channel ->
            channel.id to listOf(
                SupportChatMessage(
                    id = System.currentTimeMillis() + channel.id.hashCode(),
                    channelId = channel.id,
                    text = channel.welcomeReply,
                    isFromUser = false,
                    timestamp = now
                )
            )
        }
        _supportChats.value = initial
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun logout() {
        viewModelScope.launch {
            prefs.edit().putBoolean("explicitly_logged_out", true).apply()
            repository.logoutUser()
            _isLoggedOut.value = true
            _snackbarMessage.value = "Logged out successfully."
        }
    }

    fun reEnterSession() {
        viewModelScope.launch {
            prefs.edit().putBoolean("explicitly_logged_out", false).apply()
            repository.quickEnterDefaultAgent()
            repository.loggedInUser.first { it != null }
            _isLoggedOut.value = false
            _snackbarMessage.value = "Welcome back to MaxPay Pro!"
        }
    }

    fun signInAgent(phone: String, password: String) {
        viewModelScope.launch {
            repository.signInAgent(phone, password)
                .onSuccess {
                    prefs.edit().putBoolean("explicitly_logged_out", false).apply()
                    repository.loggedInUser.first { it != null }
                    _isLoggedOut.value = false
                    _snackbarMessage.value = "Signed in as Agent ${it.agentId}"
                }
                .onFailure {
                    _snackbarMessage.value = it.message ?: "Sign in failed"
                }
        }
    }

    fun registerNewAgent(phone: String, password: String) {
        viewModelScope.launch {
            repository.registerAgent(phone, password)
                .onSuccess {
                    prefs.edit().putBoolean("explicitly_logged_out", false).apply()
                    repository.loggedInUser.first { it != null }
                    _isLoggedOut.value = false
                    _snackbarMessage.value = "New Agent account created! +100 IToken"
                }
                .onFailure {
                    _snackbarMessage.value = it.message ?: "Account creation failed"
                }
        }
    }

    fun openOrderForPayment(order: MarketOrderEntity) {
        _activeOrderForPayment.value = order
    }

    fun clearActiveOrderForPayment() {
        _activeOrderForPayment.value = null
    }

    fun refreshMarketOrders() {
        viewModelScope.launch {
            repository.rotateLiveMarketOrders(forceReset = true)
            _snackbarMessage.value = "Buy orders refreshed (₹500–₹5,000)."
        }
    }

    fun completeBuyOrder(order: MarketOrderEntity, utrNumber: String, walletUsed: String) {
        viewModelScope.launch {
            repository.completeBuyOrder(order, utrNumber, walletUsed)
                .onSuccess { res ->
                    val bonusMsg = if (res.milestoneBonusEarned > 0.0) {
                        " +${res.milestoneBonusEarned.toInt()} Milestone Bonus for ₹5,000 Buy!"
                    } else ""
                    _snackbarMessage.value =
                        "Order completed! +${String.format(Locale.US, "%.2f", res.orderHistory.itokenAmount)} IToken.$bonusMsg"
                }
                .onFailure {
                    _snackbarMessage.value = it.message ?: "Order failed"
                }
        }
    }

    fun cancelBuyOrder(order: MarketOrderEntity) {
        viewModelScope.launch {
            repository.cancelBuyOrder(order)
                .onSuccess {
                    _snackbarMessage.value = "Order ${order.orderNo.takeLast(6)} cancelled and moved to INR(Cancel)."
                }
        }
    }

    fun createSellOrder(amountItoken: Double, upiAccount: UpiAccountEntity, onSuccess: () -> Unit) {
        viewModelScope.launch {
            repository.createSellOrder(amountItoken, upiAccount)
                .onSuccess {
                    _snackbarMessage.value =
                        "Sell order settled! ₹${String.format(Locale.US, "%.2f", it.priceInr)} sent to ${upiAccount.upiId}."
                    onSuccess()
                }
                .onFailure {
                    _snackbarMessage.value = it.message ?: "Sell order failed"
                }
        }
    }

    fun transferItoken(recipientId: String, amount: Double, note: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            repository.transferItoken(recipientId, amount, note)
                .onSuccess {
                    _snackbarMessage.value =
                        "Transferred ${String.format(Locale.US, "%.2f", it.amount)} IToken to ID ${it.recipientAgentId}."
                    onSuccess()
                }
                .onFailure {
                    _snackbarMessage.value = it.message ?: "Transfer failed"
                }
        }
    }

    fun linkUpiAccount(partnerName: String, upiId: String, mode: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            repository.linkUpiAccount(partnerName, upiId, mode)
                .onSuccess {
                    _snackbarMessage.value = "$partnerName UPI linked successfully!"
                    onSuccess()
                }
                .onFailure {
                    _snackbarMessage.value = it.message ?: "Failed to link UPI"
                }
        }
    }

    fun toggleUpiActive(account: UpiAccountEntity) {
        viewModelScope.launch {
            repository.toggleUpiActive(account)
            val status = if (!account.isActive) "Active" else "Paused"
            _snackbarMessage.value = "${account.upiId} is now $status."
        }
    }

    fun deleteUpiAccount(account: UpiAccountEntity) {
        viewModelScope.launch {
            repository.deleteUpiAccount(account.id)
            _snackbarMessage.value = "Removed ${account.upiId}."
        }
    }

    fun activateAllUpiAccounts() {
        viewModelScope.launch {
            repository.activateAllUpiAccounts()
            _snackbarMessage.value = "All linked UPI accounts are now Active."
        }
    }

    fun toggleAutoSelling(enabled: Boolean) {
        viewModelScope.launch {
            repository.toggleAutoSelling(enabled)
            _snackbarMessage.value = if (enabled) "Auto Selling enabled." else "Auto Selling paused."
        }
    }

    fun updateOrderSize(minSize: Int, maxSize: Int, onSuccess: () -> Unit) {
        viewModelScope.launch {
            repository.updateOrderSize(minSize, maxSize)
                .onSuccess {
                    _snackbarMessage.value = "Order size updated to $minSize~$maxSize."
                    onSuccess()
                }
                .onFailure {
                    _snackbarMessage.value = it.message ?: "Invalid order range"
                }
        }
    }

    fun sendSupportMessage(channelId: String, text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val currentMap = _supportChats.value.toMutableMap()
        val list = (currentMap[channelId] ?: emptyList()).toMutableList()
        list.add(
            SupportChatMessage(
                id = System.currentTimeMillis(),
                channelId = channelId,
                text = clean,
                isFromUser = true,
                timestamp = timeNow()
            )
        )
        val autoReply = when {
            clean.contains("upi", ignoreCase = true) ->
                "To update your UPI, go to UPI -> Link New UPI, select an active partner like Phonepe or Mobikwik, and link your handle."
            clean.contains("order", ignoreCase = true) || clean.contains("buy", ignoreCase = true) ->
                "Buy orders credit IToken immediately after UTR confirmation. Check Mine -> Buy History for status."
            else ->
                "Ticket received! Our MaxPay support specialist has logged your request (Ref #MX${System.currentTimeMillis() % 10000})."
        }
        list.add(
            SupportChatMessage(
                id = System.currentTimeMillis() + 1,
                channelId = channelId,
                text = autoReply,
                isFromUser = false,
                timestamp = timeNow()
            )
        )
        currentMap[channelId] = list
        _supportChats.value = currentMap
    }

    private fun timeNow(): String =
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
}
