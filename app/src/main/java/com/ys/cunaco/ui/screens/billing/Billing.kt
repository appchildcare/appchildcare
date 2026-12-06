package com.yas.cunaco.ui.screens.billing

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.util.Log
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.yas.cunaco.ui.main.MainActivity
import com.yas.cunaco.viewmodel.UserDataViewModel
import kotlinx.coroutines.delay

private const val TAG = "Billing"
private const val PREMIUM_PRODUCT_ID = "premium"

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun BillingScreen() {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val userViewModel: UserDataViewModel = viewModel()

    var products by remember { mutableStateOf<List<ProductDetails>>(emptyList()) }
    var purchaseStatus by remember { mutableStateOf("") }
    var debugMessage by remember { mutableStateOf("") }
    var selectedProduct by remember { mutableStateOf<ProductDetails?>(null) }
    var showMessage by remember { mutableStateOf(false) }

    val billingClientState = remember { mutableStateOf<BillingClient?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    // Grants the premium role first and only consumes the purchase once the role was saved,
    // so a failed update never leaves the user with a paid-but-burned purchase.
    fun grantPremium(purchase: Purchase) {
        userViewModel.updateUserRole(
            newRole = "born",
            onSuccess = {
                Log.d(TAG, "User role updated successfully")
                consumePurchase(purchase, billingClientState.value)
                showMessage = true
            },
            onFailure = { exception ->
                Log.e(TAG, "Failed to update user role: ${exception.message}")
            }
        )
    }

    fun handlePurchase(purchase: Purchase) {
        when (purchase.purchaseState) {
            Purchase.PurchaseState.PURCHASED -> {
                Log.d(TAG, "Purchase completed: ${purchase.orderId}")
                grantPremium(purchase)
            }
            Purchase.PurchaseState.PENDING -> Log.d(TAG, "Purchase is pending.")
            else -> Log.d(TAG, "Purchase state: ${purchase.purchaseState}")
        }
    }

    // Listener is created once, not on every recomposition
    val purchasesUpdatedListener = remember {
        PurchasesUpdatedListener { billingResult, purchases ->
            Log.d(TAG, "Billing Result Code: ${billingResult.responseCode}")

            when (billingResult.responseCode) {
                BillingClient.BillingResponseCode.OK -> {
                    purchases?.forEach { handlePurchase(it) }
                }
                BillingClient.BillingResponseCode.USER_CANCELED -> {
                    Log.d(TAG, "Purchase cancelled by user.")
                }
                else -> {
                    Log.e(TAG, "Purchase failed: ${billingResult.debugMessage}")
                    purchaseStatus = "Error en la compra: ${billingResult.debugMessage}"
                }
            }
        }
    }

    // Success message + redirect
    LaunchedEffect(showMessage) {
        if (showMessage) {
            snackbarHostState.showSnackbar("Pago exitoso! Redireccionando..")
        }
    }
    LaunchedEffect(showMessage) {
        if (showMessage) {
            delay(2000)
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            context.startActivity(intent)
        }
    }

    // Initialize Billing Client
    LaunchedEffect(Unit) {
        val billingClient = BillingClient.newBuilder(context)
            .setListener(purchasesUpdatedListener)
            .enablePendingPurchases(
                PendingPurchasesParams.newBuilder()
                    .enableOneTimeProducts() // "premium" is an INAPP product
                    .build()
            )
            .build()

        billingClientState.value = billingClient

        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                if (billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
                    debugMessage = "Billing setup failed: ${billingResult.debugMessage}"
                    return
                }

                // Handle purchases that were interrupted or completed outside the app
                queryExistingPurchases(billingClient) { purchase -> handlePurchase(purchase) }

                val queryProductParams = QueryProductDetailsParams.newBuilder()
                    .setProductList(
                        listOf(
                            QueryProductDetailsParams.Product.newBuilder()
                                .setProductId(PREMIUM_PRODUCT_ID)
                                .setProductType(BillingClient.ProductType.INAPP)
                                .build()
                        )
                    )
                    .build()

                // The callback now returns QueryProductDetailsResult, not a List
                billingClient.queryProductDetailsAsync(queryProductParams) { result, queryResult ->
                    if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                        products = queryResult.productDetailsList.orEmpty()

                        queryResult.unfetchedProductList.orEmpty().forEach {
                            Log.w(TAG, "Unfetched product: ${it.productId}, status=${it.statusCode}")
                        }
                    } else {
                        debugMessage = "Query failed: ${result.debugMessage}"
                    }
                }
            }

            override fun onBillingServiceDisconnected() {
                debugMessage = "Billing service disconnected"
            }
        })
    }

    // Release the connection when the screen leaves composition
    DisposableEffect(Unit) {
        onDispose {
            billingClientState.value?.endConnection()
            billingClientState.value = null
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (debugMessage.isNotEmpty()) {
                Text(text = debugMessage, color = MaterialTheme.colorScheme.error)
            }

            if (products.isEmpty()) {
                CircularProgressIndicator()
            } else {
                products.forEach { productDetails ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp)
                            .clickable { selectedProduct = productDetails }
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = productDetails.name,
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "Price: ${
                                    productDetails.oneTimePurchaseOfferDetails?.formattedPrice ?: "N/A"
                                }"
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    val product = selectedProduct
                    val client = billingClientState.value
                    if (product == null) {
                        purchaseStatus = "Por favor seleccione una opción"
                    } else if (client == null || activity == null) {
                        purchaseStatus = "El servicio de pagos no está disponible"
                    } else {
                        val productDetailsParamsList = listOf(
                            BillingFlowParams.ProductDetailsParams.newBuilder()
                                .setProductDetails(product)
                                .build()
                        )
                        val billingFlowParams = BillingFlowParams.newBuilder()
                            .setProductDetailsParamsList(productDetailsParamsList)
                            .build()

                        val result = client.launchBillingFlow(activity, billingFlowParams)
                        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                            purchaseStatus = "No se pudo iniciar el pago: ${result.debugMessage}"
                        }
                    }
                },
                enabled = selectedProduct != null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Pagar opción Premium")
            }

            if (purchaseStatus.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(text = purchaseStatus, color = MaterialTheme.colorScheme.error)
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

// Consume the purchase (allows buying it again). Call only after the benefit was granted.
fun consumePurchase(purchase: Purchase, billingClient: BillingClient?) {
    billingClient?.let { client ->
        val consumeParams = ConsumeParams.newBuilder()
            .setPurchaseToken(purchase.purchaseToken)
            .build()

        client.consumeAsync(consumeParams) { billingResult, purchaseToken ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                Log.d(TAG, "Purchase consumed: $purchaseToken")
            } else {
                Log.e(TAG, "Consume failed: ${billingResult.debugMessage}")
            }
        }
    }
}

// Query existing purchases and hand each one to the caller (grant, then consume).
// Pending purchases are passed through too; handlePurchase ignores them until PURCHASED.
fun queryExistingPurchases(
    billingClient: BillingClient,
    onPurchase: (Purchase) -> Unit
) {
    val params = QueryPurchasesParams.newBuilder()
        .setProductType(BillingClient.ProductType.INAPP)
        .build()

    billingClient.queryPurchasesAsync(params) { billingResult, purchases ->
        if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
            for (purchase in purchases) {
                Log.d(TAG, "Existing purchase: ${purchase.purchaseToken}")
                onPurchase(purchase)
            }
        } else {
            Log.e(TAG, "Query purchases failed: ${billingResult.debugMessage}")
        }
    }
}
