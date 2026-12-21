package com.yes.billing.data.repository

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.yes.billing.domain.model.ProductInfo
import com.yes.billing.domain.model.SubscriptionStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class BillingRepository(
    private val context: Context
) : PurchasesUpdatedListener {

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val _subscriptionStatus = MutableStateFlow(SubscriptionStatus(isActive = false))
    val subscriptionStatus: StateFlow<SubscriptionStatus> = _subscriptionStatus.asStateFlow()

    private val _products = MutableStateFlow<List<ProductInfo>>(emptyList())
    val products: StateFlow<List<ProductInfo>> = _products.asStateFlow()

    private val _purchaseEvents = MutableSharedFlow<Boolean>()
    val purchaseEvents: SharedFlow<Boolean> = _purchaseEvents.asSharedFlow()

    private var cachedProductDetails: List<ProductDetails> = emptyList()
    private var lastRequestedProductIds: List<String> = emptyList()

    private val billingClient = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .enablePrepaidPlans()
                .build()
        )
        .build()

    init {
        startConnection()
    }

    fun startConnection() {
        if (billingClient.isReady) {
            queryActiveSubscriptions()
            if (lastRequestedProductIds.isNotEmpty()) {
                queryProductDetails(lastRequestedProductIds)
            }
            return
        }
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    queryActiveSubscriptions()
                    if (lastRequestedProductIds.isNotEmpty()) {
                        queryProductDetails(lastRequestedProductIds)
                    }
                }
            }

            override fun onBillingServiceDisconnected() {
                scope.launch {
                    delay(3000)
                    startConnection()
                }
            }
        })
    }

    fun queryActiveSubscriptions() {
        if (!billingClient.isReady) {
            startConnection()
            return
        }
        val paramsSubs = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()

        billingClient.queryPurchasesAsync(paramsSubs) { billingResultSubs, purchasesListSubs ->
            val paramsInApp = QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.INAPP)
                .build()

            billingClient.queryPurchasesAsync(paramsInApp) { billingResultInApp, purchasesListInApp ->
                val allPurchases = mutableListOf<Purchase>()
                if (billingResultSubs.responseCode == BillingClient.BillingResponseCode.OK) {
                    allPurchases.addAll(purchasesListSubs)
                }
                if (billingResultInApp.responseCode == BillingClient.BillingResponseCode.OK) {
                    allPurchases.addAll(purchasesListInApp)
                }
                handlePurchases(allPurchases)
            }
        }
    }

    fun queryProductDetails(productIds: List<String>) {
        if (productIds.isNotEmpty()) {
            lastRequestedProductIds = productIds
        }
        if (!billingClient.isReady) {
            startConnection()
            return
        }
        val subsIds = productIds.filter { !it.contains("lifetime") }
        val inAppIds = productIds.filter { it.contains("lifetime") }

        val allDetails = mutableListOf<ProductDetails>()

        val checkComplete = {
            cachedProductDetails = allDetails
            val allProducts = mutableListOf<ProductInfo>()
            for (details in allDetails) {
                if (details.productType == BillingClient.ProductType.SUBS) {
                    val offerDetailsList = details.subscriptionOfferDetails
                    if (!offerDetailsList.isNullOrEmpty()) {
                        for (offerDetails in offerDetailsList) {
                            val basePlanId = offerDetails.basePlanId
                            val pricingPhase = offerDetails.pricingPhases.pricingPhaseList.lastOrNull()
                            val price = pricingPhase?.formattedPrice ?: ""

                            val derivedProductId = if (basePlanId.isNotEmpty() && !details.productId.contains(basePlanId, ignoreCase = true)) {
                                "${details.productId}:$basePlanId"
                            } else {
                                details.productId
                            }

                            val defaultTitle = when {
                                basePlanId.contains("month", ignoreCase = true) || derivedProductId.contains("month", ignoreCase = true) -> "Ежемесячная подписка"
                                basePlanId.contains("year", ignoreCase = true) || derivedProductId.contains("year", ignoreCase = true) -> "Годовая подписка"
                                else -> details.name
                            }

                            allProducts.add(
                                ProductInfo(
                                    productId = derivedProductId,
                                    title = details.name.ifEmpty { defaultTitle },
                                    description = details.description,
                                    price = price,
                                    formattedPrice = price,
                                    productType = details.productType
                                )
                            )
                        }
                    } else {
                        val price = ""
                        allProducts.add(
                            ProductInfo(
                                productId = details.productId,
                                title = details.name,
                                description = details.description,
                                price = price,
                                formattedPrice = price,
                                productType = details.productType
                            )
                        )
                    }
                } else if (details.productType == BillingClient.ProductType.INAPP) {
                    val oneTimeDetails = details.oneTimePurchaseOfferDetails
                    val price = oneTimeDetails?.formattedPrice ?: ""
                    allProducts.add(
                        ProductInfo(
                            productId = details.productId,
                            title = details.name,
                            description = details.description,
                            price = price,
                            formattedPrice = price,
                            productType = details.productType
                        )
                    )
                }
            }
            _products.value = allProducts
        }

        if (subsIds.isNotEmpty()) {
            val subsParams = QueryProductDetailsParams.newBuilder()
                .setProductList(
                    subsIds.map { id ->
                        QueryProductDetailsParams.Product.newBuilder()
                            .setProductId(id)
                            .setProductType(BillingClient.ProductType.SUBS)
                            .build()
                    }
                )
                .build()

            billingClient.queryProductDetailsAsync(subsParams) { billingResult, queryResult ->
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    allDetails.addAll(queryResult.productDetailsList)
                }
                if (inAppIds.isEmpty()) {
                    checkComplete()
                } else {
                    queryInApps(inAppIds, allDetails, checkComplete)
                }
            }
        } else if (inAppIds.isNotEmpty()) {
            queryInApps(inAppIds, allDetails, checkComplete)
        } else {
            checkComplete()
        }
    }

    private fun queryInApps(
        inAppIds: List<String>,
        allDetails: MutableList<ProductDetails>,
        onComplete: () -> Unit
    ) {
        val inAppParams = QueryProductDetailsParams.newBuilder()
            .setProductList(
                inAppIds.map { id ->
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(id)
                        .setProductType(BillingClient.ProductType.INAPP)
                        .build()
                }
            )
            .build()

        billingClient.queryProductDetailsAsync(inAppParams) { billingResult, queryResult ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                allDetails.addAll(queryResult.productDetailsList)
            }
            onComplete()
        }
    }

    fun launchBillingFlow(activity: Activity, productId: String): Boolean {
        val actualProductId = productId.substringBefore(":")
        val basePlanId = if (productId.contains(":")) productId.substringAfter(":") else null

        val productDetails = cachedProductDetails.find { it.productId == actualProductId } ?: return false

        val productDetailsParamsBuilder = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(productDetails)

        if (productDetails.productType == BillingClient.ProductType.SUBS) {
            val offerDetails = if (basePlanId != null) {
                productDetails.subscriptionOfferDetails?.find { it.basePlanId == basePlanId }
            } else {
                productDetails.subscriptionOfferDetails?.firstOrNull()
            }
            val offerToken = offerDetails?.offerToken
            if (offerToken != null) {
                productDetailsParamsBuilder.setOfferToken(offerToken)
            }
        }

        val productDetailsParamsList = listOf(productDetailsParamsBuilder.build())

        val billingFlowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(productDetailsParamsList)
            .build()

        val billingResult = billingClient.launchBillingFlow(activity, billingFlowParams)
        return billingResult.responseCode == BillingClient.BillingResponseCode.OK
    }

    override fun onPurchasesUpdated(
        billingResult: BillingResult,
        purchases: MutableList<Purchase>?
    ) {
        if (billingResult.responseCode == BillingClient.BillingResponseCode.OK && purchases != null) {
            handlePurchases(purchases)
            scope.launch {
                _purchaseEvents.emit(true)
            }
        } else if (billingResult.responseCode == BillingClient.BillingResponseCode.USER_CANCELED) {
            scope.launch {
                _purchaseEvents.emit(false)
            }
        } else {
            scope.launch {
                _purchaseEvents.emit(false)
            }
        }
    }

    private fun handlePurchases(purchases: List<Purchase>) {
        var hasActiveSub = false
        var activeProductId: String? = null
        var activeToken: String? = null

        for (purchase in purchases) {
            if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
                hasActiveSub = true
                activeProductId = purchase.products.firstOrNull()
                activeToken = purchase.purchaseToken
                if (!purchase.isAcknowledged) {
                    acknowledgePurchase(purchase)
                }
            }
        }
        _subscriptionStatus.value = SubscriptionStatus(
            isActive = hasActiveSub,
            productId = activeProductId,
            purchaseToken = activeToken
        )
    }

    private fun acknowledgePurchase(purchase: Purchase) {
        val params = AcknowledgePurchaseParams.newBuilder()
            .setPurchaseToken(purchase.purchaseToken)
            .build()

        billingClient.acknowledgePurchase(params) { _ -> }
    }
}
