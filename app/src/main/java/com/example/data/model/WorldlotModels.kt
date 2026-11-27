package com.example.data.model

import androidx.annotation.Keep
import com.example.core.geo.ParcelGeometry
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val username: String = "",
    val avatarUrl: String = "",
    val preferredLanguage: String = "it",
    val role: String = "player",
    val onboardingCompleted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PlayerProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val username: String = "",
    val avatarUrl: String = "",
    val ownedParcelsCount: Long = 0L,
    val totalHourlyIncomeW: Double = 0.0,
    val lastOpOfferId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Wallet(
    @DocumentId val id: String = "",
    val userId: String = "",
    val balanceW: Double = 0.0,
    val lastOpOfferId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class TransactionType {
    INITIAL_GRANT,
    PARCEL_PURCHASE,
    PARCEL_SALE,
    UPGRADE_EXPENSE,
    PASSIVE_INCOME,
    ADMIN_ADJUSTMENT,
    UNKNOWN;

    companion object {
        fun fromRaw(raw: String?): TransactionType =
            entries.firstOrNull { it.name == raw } ?: UNKNOWN
    }
}

@Keep
@IgnoreExtraProperties
data class WalletTransaction(
    @DocumentId val transactionId: String = "",
    val userId: String = "",
    val parcelId: String = "",
    val relatedOfferId: String? = null,
    val type: String = TransactionType.UNKNOWN.name,
    val amountW: Double = 0.0,
    val description: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val parsedType: TransactionType
        get() = TransactionType.fromRaw(type)
}

@Keep
@IgnoreExtraProperties
data class Parcel(
    @DocumentId val parcelId: String = "",
    val ownerId: String = "",
    val ownerUsername: String = "",
    val northLat: Double = 0.0,
    val southLat: Double = 0.0,
    val eastLng: Double = 0.0,
    val westLng: Double = 0.0,
    val areaSqMeters: Double = 0.0,
    val locationName: String = "",
    val civilizationLevel: Long = 1L,
    val purchasePriceW: Double = 0.0,
    val currentGameValueW: Double = 0.0,
    val hourlyIncomeW: Double = 0.0,
    val marketplaceStatus: String = "NONE",
    @ServerTimestamp val lastIncomeCalculatedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toGeometry(): ParcelGeometry = ParcelGeometry(
        northLat = northLat,
        southLat = southLat,
        eastLng = eastLng,
        westLng = westLng
    )

    val listedForSale: Boolean
        get() = marketplaceStatus == "LISTED"
}

@Keep
@IgnoreExtraProperties
data class MarketplaceListing(
    @DocumentId val listingId: String = "",
    val parcelId: String = "",
    val sellerId: String = "",
    val sellerUsername: String = "",
    val locationName: String = "",
    val areaSqMeters: Double = 0.0,
    val civilizationLevel: Long = 1L,
    val hourlyIncomeW: Double = 0.0,
    val askingPriceW: Double = 0.0,
    val status: String = "ACTIVE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MarketplaceOffer(
    @DocumentId val offerId: String = "",
    val listingId: String = "",
    val parcelId: String = "",
    val sellerId: String = "",
    val buyerId: String = "",
    val buyerUsername: String = "",
    val offeredPriceW: Double = 0.0,
    val counterPriceW: Double? = null,
    val status: String = "PENDING",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CivilizationLevelConfig(
    @DocumentId val levelId: String = "",
    val level: Long = 1L,
    val nameIt: String = "",
    val nameEn: String = "",
    val colorHex: String = "#168BFF",
    val upgradeCostW: Double = 0.0,
    val hourlyIncomeW: Double = 0.0,
    val valueMultiplier: Double = 1.0,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GameNotification(
    @DocumentId val notificationId: String = "",
    val userId: String = "",
    val type: String = "",
    val title: String = "",
    val message: String = "",
    val read: Boolean = false,
    val relatedId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GameSetting(
    @DocumentId val settingKey: String = "",
    val key: String = "",
    val value: String = "",
    val description: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GeoZoneConfig(
    @DocumentId val zoneId: String = "",
    val name: String = "",
    val sourceAttribution: String = "",
    val provisional: Boolean = true,
    val populationWeight: Double = 0.25,
    val economicWeight: Double = 0.25,
    val accessibilityWeight: Double = 0.15,
    val tourismWeight: Double = 0.15,
    val infrastructureWeight: Double = 0.10,
    val terrainWeight: Double = 0.10,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
