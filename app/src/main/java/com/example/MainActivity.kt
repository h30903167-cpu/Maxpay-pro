package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.components.FloatingSupportButton
import com.example.ui.components.MainTab
import com.example.ui.components.MaxPayBottomBar
import com.example.ui.screens.BuyDetailsScreen
import com.example.ui.screens.BuyHistoryScreen
import com.example.ui.screens.BuyScreen
import com.example.ui.screens.CustomerServiceScreen
import com.example.ui.screens.EventCenterScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LinkNewUpiScreen
import com.example.ui.screens.MineScreen
import com.example.ui.screens.SellHistoryScreen
import com.example.ui.screens.TeamScreen
import com.example.ui.screens.TransactionHistoryScreen
import com.example.ui.screens.TransferHistoryScreen
import com.example.ui.screens.TutorialScreen
import com.example.ui.screens.UpiScreen
import com.example.ui.theme.MaxBgDark
import com.example.ui.theme.MaxBluePrimary
import com.example.ui.theme.MaxPayTheme
import com.example.ui.theme.MaxSurfaceElevated
import com.example.ui.theme.MaxTextPrimary
import com.example.ui.viewmodel.MaxPayViewModel

private object Routes {
    const val HOME = "home"
    const val BUY = "buy"
    const val BUY_DETAILS = "buy_details"
    const val UPI = "upi"
    const val TEAM = "team"
    const val MINE = "mine"
    const val LINK_NEW_UPI = "link_new_upi"
    const val BUY_HISTORY = "buy_history"
    const val SELL_HISTORY = "sell_history"
    const val TRANSFER_HISTORY = "transfer_history"
    const val TRANSACTION_HISTORY = "transaction_history"
    const val CUSTOMER_SERVICE = "customer_service"
    const val EVENT_CENTER = "event_center"
    const val TUTORIAL = "tutorial"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaxPayTheme {
                MaxPayApp()
            }
        }
    }
}

@Composable
fun MaxPayApp(viewModel: MaxPayViewModel = viewModel()) {
    val isInitializing by viewModel.isInitializing.collectAsStateWithLifecycle()
    val isLoggedOut by viewModel.isLoggedOut.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val availableOrders by viewModel.availableOrders.collectAsStateWithLifecycle()
    val orderHistory by viewModel.orderHistory.collectAsStateWithLifecycle()
    val upiAccounts by viewModel.upiAccounts.collectAsStateWithLifecycle()
    val transferHistory by viewModel.transferHistory.collectAsStateWithLifecycle()
    val supportChats by viewModel.supportChats.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val isLiveFeedEnabled by viewModel.isLiveFeedEnabled.collectAsStateWithLifecycle()
    val activeOrderForPayment by viewModel.activeOrderForPayment.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    if (isInitializing || (!isLoggedOut && currentUser == null)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaxBgDark),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = MaxBluePrimary)
        }
        return
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: Routes.HOME

    val mainTabRoutes = remember {
        setOf(Routes.HOME, Routes.BUY, Routes.UPI, Routes.TEAM, Routes.MINE)
    }
    val showBottomBar = !isLoggedOut && currentRoute in mainTabRoutes

    val navigateToTab: (String) -> Unit = { tabRoute ->
        navController.navigate(tabRoute) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaxBgDark)
    ) {
        if (isLoggedOut) {
            LoggedOutScreen(
                onQuickLogin = { viewModel.reEnterSession() },
                onSignIn = { phone, password -> viewModel.signInAgent(phone, password) },
                onCreateAccount = { phone, password -> viewModel.registerNewAgent(phone, password) }
            )
        } else {
            NavHost(
                navController = navController,
                startDestination = Routes.HOME,
                modifier = Modifier.fillMaxSize()
            ) {

            composable(Routes.HOME) {
                val user = currentUser
                if (user != null) {
                    HomeScreen(
                        user = user,
                        upiAccounts = upiAccounts,
                        orderHistory = orderHistory,
                        onGoBuy = { navigateToTab(Routes.BUY) },
                        onGoBuyHistory = { navController.navigate(Routes.BUY_HISTORY) },
                        onGoSellHistory = { navController.navigate(Routes.SELL_HISTORY) },
                        onGoLinkUpi = { navController.navigate(Routes.LINK_NEW_UPI) },
                        onToggleAutoSelling = { viewModel.toggleAutoSelling(it) },
                        onCreateSellOrder = { amount, upi, onDone ->
                            viewModel.createSellOrder(amount, upi, onDone)
                        },
                        onUpdateOrderSize = { min, max, onDone ->
                            viewModel.updateOrderSize(min, max, onDone)
                        },
                        onOpenEventCenter = { navController.navigate(Routes.EVENT_CENTER) },
                        onOpenTransactionHistory = { navController.navigate(Routes.TRANSACTION_HISTORY) }
                    )
                }
            }

            composable(Routes.BUY) {
                BuyScreen(
                    user = currentUser,
                    orders = availableOrders,
                    isLiveFeedEnabled = isLiveFeedEnabled,
                    onToggleLiveFeed = { viewModel.toggleLiveFeed() },
                    onOpenOrderDetails = { order ->
                        viewModel.openOrderForPayment(order)
                        navController.navigate(Routes.BUY_DETAILS)
                    },
                    onRefreshOrders = { viewModel.refreshMarketOrders() }
                )
            }

            composable(Routes.BUY_DETAILS) {
                val order = activeOrderForPayment
                if (order != null) {
                    BuyDetailsScreen(
                        order = order,
                        upiAccounts = upiAccounts,
                        onBack = {
                            viewModel.clearActiveOrderForPayment()
                            navController.popBackStack()
                        },
                        onOpenSupport = { navController.navigate(Routes.CUSTOMER_SERVICE) },
                        onShowMessage = { viewModel.showMessage(it) },
                        onCompleteOrder = { utr, bankLabel ->
                            viewModel.completeBuyOrder(order, utr, bankLabel)
                            viewModel.clearActiveOrderForPayment()
                            navController.popBackStack()
                        },
                        onCancelOrder = {
                            viewModel.cancelBuyOrder(order)
                            viewModel.clearActiveOrderForPayment()
                            navController.popBackStack()
                        }
                    )
                } else {
                    LaunchedEffect(Unit) {
                        navController.popBackStack()
                    }
                }
            }

            composable(Routes.UPI) {
                UpiScreen(
                    upiAccounts = upiAccounts,
                    onOpenTutorial = { navController.navigate(Routes.TUTORIAL) },
                    onOpenLinkNewUpi = { navController.navigate(Routes.LINK_NEW_UPI) },
                    onToggleUpiActive = { viewModel.toggleUpiActive(it) },
                    onActivateAllUpi = { viewModel.activateAllUpiAccounts() },
                    onDeleteUpi = { viewModel.deleteUpiAccount(it) }
                )
            }

            composable(Routes.TEAM) {
                val user = currentUser
                if (user != null) {
                    TeamScreen(
                        user = user,
                        onShowMessage = { viewModel.showMessage(it) }
                    )
                }
            }

            composable(Routes.MINE) {
                val user = currentUser
                if (user != null) {
                    MineScreen(
                        user = user,
                        onGoTransactionHistory = { navController.navigate(Routes.TRANSACTION_HISTORY) },
                        onGoSellHistory = { navController.navigate(Routes.SELL_HISTORY) },
                        onGoBuyHistory = { navController.navigate(Routes.BUY_HISTORY) },
                        onGoTransferHistory = { navController.navigate(Routes.TRANSFER_HISTORY) },
                        onGoEventCenter = { navController.navigate(Routes.EVENT_CENTER) },
                        onGoTutorial = { navController.navigate(Routes.TUTORIAL) },
                        onGoOfficialService = { navController.navigate(Routes.CUSTOMER_SERVICE) },
                        onUpdateOrderSize = { min, max, onDone ->
                            viewModel.updateOrderSize(min, max, onDone)
                        },
                        onTransferItoken = { recipientId, amt, note, onDone ->
                            viewModel.transferItoken(recipientId, amt, note, onDone)
                        },
                        onLogout = { viewModel.logout() }
                    )
                }
            }

            composable(Routes.LINK_NEW_UPI) {
                LinkNewUpiScreen(
                    userPhone = currentUser?.phone ?: "9031290589",
                    onBack = { navController.popBackStack() },
                    onLinkUpi = { partner, upiId, mode, onDone ->
                        viewModel.linkUpiAccount(partner, upiId, mode, onDone)
                    },
                    onShowMessage = { viewModel.showMessage(it) }
                )
            }

            composable(Routes.BUY_HISTORY) {
                BuyHistoryScreen(
                    history = orderHistory,
                    onBack = { navController.popBackStack() },
                    onOpenSupport = { navController.navigate(Routes.CUSTOMER_SERVICE) }
                )
            }

            composable(Routes.TRANSACTION_HISTORY) {
                TransactionHistoryScreen(
                    history = orderHistory,
                    onBack = { navController.popBackStack() },
                    onOpenSupport = { navController.navigate(Routes.CUSTOMER_SERVICE) }
                )
            }

            composable(Routes.SELL_HISTORY) {
                val user = currentUser
                if (user != null) {
                    SellHistoryScreen(
                        user = user,
                        history = orderHistory,
                        upiAccounts = upiAccounts,
                        onCreateSellOrder = { amount, upi, onDone ->
                            viewModel.createSellOrder(amount, upi, onDone)
                        },
                        onGoLinkUpi = { navController.navigate(Routes.LINK_NEW_UPI) },
                        onBack = { navController.popBackStack() }
                    )
                }
            }

            composable(Routes.TRANSFER_HISTORY) {
                val user = currentUser
                if (user != null) {
                    TransferHistoryScreen(
                        user = user,
                        transfers = transferHistory,
                        onTransferItoken = { recipientId, amt, note, onDone ->
                            viewModel.transferItoken(recipientId, amt, note, onDone)
                        },
                        onBack = { navController.popBackStack() }
                    )
                }
            }

            composable(Routes.CUSTOMER_SERVICE) {
                CustomerServiceScreen(
                    supportChats = supportChats,
                    onSendMessage = { channelId, text ->
                        viewModel.sendSupportMessage(channelId, text)
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.EVENT_CENTER) {
                EventCenterScreen(
                    onGoBuy = {
                        navController.popBackStack()
                        navigateToTab(Routes.BUY)
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.TUTORIAL) {
                TutorialScreen(onBack = { navController.popBackStack() })
            }
            }
        }

        // Persistent floating support headset & bottom nav on the 5 main tabs
        if (showBottomBar) {
            FloatingSupportButton(
                onClick = { navController.navigate(Routes.CUSTOMER_SERVICE) },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 18.dp, bottom = 86.dp)
            )

            Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                MaxPayBottomBar(
                    currentRoute = currentRoute,
                    onSelectTab = { tab ->
                        navigateToTab(
                            when (tab) {
                                MainTab.HOME -> Routes.HOME
                                MainTab.BUY -> Routes.BUY
                                MainTab.UPI -> Routes.UPI
                                MainTab.TEAM -> Routes.TEAM
                                MainTab.MINE -> Routes.MINE
                            }
                        )
                    }
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (showBottomBar) 74.dp else 20.dp, start = 16.dp, end = 16.dp)
        ) { data ->
            Snackbar(
                snackbarData = data,
                containerColor = MaxSurfaceElevated,
                contentColor = MaxTextPrimary
            )
        }
    }
}

@Composable
private fun LoggedOutScreen(
    onQuickLogin: () -> Unit,
    onSignIn: (String, String) -> Unit,
    onCreateAccount: (String, String) -> Unit
) {
    var isCreateMode by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    var phone by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf("9031290589") }
    var password by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf("123456") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaxBgDark)
            .padding(22.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = com.example.ui.theme.MaxSurfaceDark,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, com.example.ui.theme.MaxBorderDark, RoundedCornerShape(22.dp))
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_maxpay_icon),
                    contentDescription = "MaxPay",
                    modifier = Modifier
                        .size(58.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
                Text(
                    text = if (isCreateMode) "Create Agent Account" else "Session Logged Out",
                    color = MaxTextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isCreateMode) {
                        "Register a new MaxPay Pro agent with 100.00 IToken"
                    } else {
                        "Sign in with any agent number or jump back in with Quick Login."
                    },
                    color = com.example.ui.theme.MaxTextSecondary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )

                androidx.compose.material3.OutlinedTextField(
                    value = phone,
                    onValueChange = { if (it.length <= 10) phone = it.filter { c -> c.isDigit() } },
                    label = { Text("Agent Phone (10 digits)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("logout_phone_input")
                )

                androidx.compose.material3.OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("logout_password_input")
                )

                Button(
                    onClick = {
                        if (isCreateMode) onCreateAccount(phone, password) else onSignIn(phone, password)
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaxBluePrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("logout_submit_button")
                ) {
                    Text(
                        text = if (isCreateMode) "Create & Enter" else "Login",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                androidx.compose.material3.OutlinedButton(
                    onClick = onQuickLogin,
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, com.example.ui.theme.MaxCyanAccent.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .testTag("reenter_workspace_button")
                ) {
                    Text(
                        text = "Quick Enter Demo Agent",
                        color = com.example.ui.theme.MaxCyanAccent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                androidx.compose.material3.TextButton(
                    onClick = {
                        isCreateMode = !isCreateMode
                        if (isCreateMode) {
                            phone = ""
                            password = ""
                        } else {
                            phone = "9031290589"
                            password = "123456"
                        }
                    }
                ) {
                    Text(
                        text = if (isCreateMode) "Already have an agent ID? Sign In" else "Create New Agent Account",
                        color = com.example.ui.theme.MaxTextSecondary,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}
