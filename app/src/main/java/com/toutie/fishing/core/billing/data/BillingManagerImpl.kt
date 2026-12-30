package com.toutie.fishing.core.billing.data

import android.app.Activity
import com.android.billingclient.api.ProductDetails
import com.toutie.fishing.core.billing.domain.BillingManager
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Aucune facturation dans ToutieFishing: tout est toujours débloqué. */
@Singleton
class BillingManagerImpl @Inject constructor() : BillingManager {
    override val isPlus: StateFlow<Boolean> = MutableStateFlow(true).asStateFlow()
    override val planProductDetails: StateFlow<ProductDetails?> =
        MutableStateFlow<ProductDetails?>(null).asStateFlow()

    override suspend fun refreshEntitlement() {}

    override fun clearLocalEntitlement() {}

    override fun launchPurchaseFlow(activity: Activity) {}
}
