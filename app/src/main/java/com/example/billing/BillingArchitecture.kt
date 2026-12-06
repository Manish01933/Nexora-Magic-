package com.example.billing

import com.example.model.PlanTier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Play Console subscription catalog identifiers.
 * These product IDs and base plans must be created in Google Play Console
 * under Monetize -> Products -> Subscriptions before live billing can be activated.
 */
data class SubscriptionProductSpec(
    val productId: String,
    val basePlanId: String,
    val tier: PlanTier,
    val yearly: Boolean,
    val displayPriceFallback: String,
    val entitlements: List<String>
)

object PlayBillingProductCatalog {
    const val SUB_PRO_MONTHLY = "nexora_pro_monthly"
    const val SUB_PRO_YEARLY = "nexora_pro_yearly"
    const val SUB_PREMIUM_MONTHLY = "nexora_premium_monthly"
    const val SUB_PREMIUM_YEARLY = "nexora_premium_yearly"

    val products: List<SubscriptionProductSpec> = listOf(
        SubscriptionProductSpec(
            productId = SUB_PRO_MONTHLY,
            basePlanId = "pro-monthly-base",
            tier = PlanTier.PRO,
            yearly = false,
            displayPriceFallback = "$9.99 / mo",
            entitlements = listOf("Unlimited Custom Effects", "Keyword Pairing", "Web Albums", "Delayed Replay")
        ),
        SubscriptionProductSpec(
            productId = SUB_PRO_YEARLY,
            basePlanId = "pro-yearly-base",
            tier = PlanTier.PRO,
            yearly = true,
            displayPriceFallback = "$79.99 / yr",
            entitlements = listOf("Unlimited Custom Effects", "Keyword Pairing", "Web Albums", "Delayed Replay")
        ),
        SubscriptionProductSpec(
            productId = SUB_PREMIUM_MONTHLY,
            basePlanId = "premium-monthly-base",
            tier = PlanTier.PREMIUM,
            yearly = false,
            displayPriceFallback = "$19.99 / mo",
            entitlements = listOf("All Pro Features", "One-Ahead Multi-Session", "64-Combo Gesture Packs", "Priority Sync")
        ),
        SubscriptionProductSpec(
            productId = SUB_PREMIUM_YEARLY,
            basePlanId = "premium-yearly-base",
            tier = PlanTier.PREMIUM,
            yearly = true,
            displayPriceFallback = "$149.99 / yr",
            entitlements = listOf("All Pro Features", "One-Ahead Multi-Session", "64-Combo Gesture Packs", "Priority Sync")
        )
    )

    fun findSpec(tier: PlanTier, yearly: Boolean): SubscriptionProductSpec? =
        products.firstOrNull { it.tier == tier && it.yearly == yearly }

    fun tierForProductId(productId: String): PlanTier =
        products.firstOrNull { it.productId == productId }?.tier ?: PlanTier.FREE
}

/**
 * Payload sent from Android client to a trusted backend server (e.g., Cloud Function / Cloud Run)
 * that calls the Google Play Developer API `purchases.subscriptionsv2.get` and acknowledges the purchase.
 * Payment verification MUST remain server-side; the Android client never trusts local purchase tokens alone.
 */
data class PurchaseVerificationRequest(
    val userId: String,
    val packageName: String,
    val productId: String,
    val purchaseToken: String,
    val obfuscatedAccountId: String
)

data class VerifiedSubscriptionEntitlement(
    val productId: String,
    val tier: PlanTier,
    val active: Boolean,
    val autoRenewing: Boolean,
    val expiryTimeEpochMs: Long,
    val acknowledged: Boolean
)

sealed interface PurchaseVerificationResult {
    data class Verified(val entitlement: VerifiedSubscriptionEntitlement) : PurchaseVerificationResult
    data class Rejected(val reason: String) : PurchaseVerificationResult
    data class PendingBackendConfiguration(val instructions: String) : PurchaseVerificationResult
}

interface BackendPurchaseVerifier {
    suspend fun verifySubscription(request: PurchaseVerificationRequest): PurchaseVerificationResult
    suspend fun fetchServerEntitlements(userId: String): List<VerifiedSubscriptionEntitlement>
}

/**
 * Default placeholder verifier used until a Play Console app listing and server-side
 * Google Play Developer API verification endpoint are deployed.
 */
class UnconfiguredPlayBillingVerifier : BackendPurchaseVerifier {
    override suspend fun verifySubscription(request: PurchaseVerificationRequest): PurchaseVerificationResult =
        PurchaseVerificationResult.PendingBackendConfiguration(
            "Backend purchase verification requires deploying a Google Play Developer API verifier endpoint and configuring '${request.productId}' in Google Play Console."
        )

    override suspend fun fetchServerEntitlements(userId: String): List<VerifiedSubscriptionEntitlement> =
        emptyList()
}

object SubscriptionEntitlementResolver {
    /**
     * Resolves the highest active non-expired tier from backend-verified subscription entitlements.
     */
    fun resolveActiveTier(
        entitlements: List<VerifiedSubscriptionEntitlement>,
        nowEpochMs: Long = System.currentTimeMillis()
    ): PlanTier {
        val valid = entitlements.filter { ent ->
            ent.active && ent.acknowledged && ent.expiryTimeEpochMs > nowEpochMs
        }
        return when {
            valid.any { it.tier == PlanTier.PREMIUM } -> PlanTier.PREMIUM
            valid.any { it.tier == PlanTier.PRO } -> PlanTier.PRO
            else -> PlanTier.FREE
        }
    }

    fun isFeatureAllowed(currentTier: PlanTier, requiredTier: PlanTier): Boolean =
        currentTier.ordinal >= requiredTier.ordinal
}

data class BillingUiState(
    val activeTier: PlanTier = PlanTier.FREE,
    val playBillingConfigured: Boolean = false,
    val isBusy: Boolean = false,
    val statusDetail: String = "Play Console billing not yet linked (client architecture ready).",
    val lastRestoredCount: Int = 0
)

class NexoraBillingController(
    private val verifier: BackendPurchaseVerifier = UnconfiguredPlayBillingVerifier()
) {
    private val _state = MutableStateFlow(BillingUiState())
    val state: StateFlow<BillingUiState> = _state.asStateFlow()

    suspend fun requestSubscriptionPurchase(
        userId: String,
        packageName: String,
        tier: PlanTier,
        yearly: Boolean
    ): PurchaseVerificationResult {
        if (tier == PlanTier.FREE) {
            _state.value = _state.value.copy(
                activeTier = PlanTier.FREE,
                statusDetail = "Free tier active."
            )
            return PurchaseVerificationResult.Verified(
                VerifiedSubscriptionEntitlement(
                    productId = "free_tier",
                    tier = PlanTier.FREE,
                    active = true,
                    autoRenewing = false,
                    expiryTimeEpochMs = Long.MAX_VALUE,
                    acknowledged = true
                )
            )
        }
        val spec = PlayBillingProductCatalog.findSpec(tier, yearly)
            ?: return PurchaseVerificationResult.Rejected("Unknown subscription plan.")

        _state.value = _state.value.copy(isBusy = true)
        val result = verifier.verifySubscription(
            PurchaseVerificationRequest(
                userId = userId,
                packageName = packageName,
                productId = spec.productId,
                purchaseToken = "",
                obfuscatedAccountId = userId
            )
        )
        when (result) {
            is PurchaseVerificationResult.Verified -> {
                val resolved = SubscriptionEntitlementResolver.resolveActiveTier(listOf(result.entitlement))
                _state.value = _state.value.copy(
                    activeTier = resolved,
                    playBillingConfigured = true,
                    isBusy = false,
                    statusDetail = "Verified active subscription: ${resolved.displayName}"
                )
            }
            is PurchaseVerificationResult.Rejected -> {
                _state.value = _state.value.copy(
                    isBusy = false,
                    statusDetail = "Purchase verification rejected: ${result.reason}"
                )
            }
            is PurchaseVerificationResult.PendingBackendConfiguration -> {
                _state.value = _state.value.copy(
                    isBusy = false,
                    playBillingConfigured = false,
                    statusDetail = result.instructions
                )
            }
        }
        return result
    }

    suspend fun restorePurchases(userId: String): PlanTier {
        _state.value = _state.value.copy(isBusy = true)
        val serverEntitlements = verifier.fetchServerEntitlements(userId)
        val resolvedTier = SubscriptionEntitlementResolver.resolveActiveTier(serverEntitlements)
        val activeCount = serverEntitlements.count { it.active && it.acknowledged && it.expiryTimeEpochMs > System.currentTimeMillis() }
        _state.value = _state.value.copy(
            activeTier = resolvedTier,
            isBusy = false,
            lastRestoredCount = activeCount,
            statusDetail = if (activeCount > 0) {
                "Restored $activeCount verified entitlement(s): ${resolvedTier.displayName}."
            } else {
                "No active Play Store subscriptions found for this account (awaiting Play Console setup)."
            }
        )
        return resolvedTier
    }
}
