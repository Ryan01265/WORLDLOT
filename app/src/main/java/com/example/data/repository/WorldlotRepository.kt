package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.bots.BotSimulation
import com.example.core.economy.EconomyConfig
import com.example.core.geo.DynamicGeoPricing
import com.example.core.geo.GeoMath
import com.example.core.geo.OsmPlaceSignal
import com.example.core.geo.ParcelGeometry
import com.example.core.i18n.AppLanguage
import com.example.data.model.CivilizationLevelConfig
import com.example.data.model.GameNotification
import com.example.data.model.GameSetting
import com.example.data.model.GeoZoneConfig
import com.example.data.model.MarketplaceListing
import com.example.data.model.MarketplaceOffer
import com.example.data.model.Parcel
import com.example.data.model.PlayerProfile
import com.example.data.model.UserProfile
import com.example.data.model.Wallet
import com.example.data.model.WalletTransaction
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class WorldlotRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val settingsRepository: SettingsRepository? = null
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        Firebase.auth,
        SettingsRepository(context.applicationContext)
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun <T> Flow<T>.withFirestoreLogging(
        op: OperationType,
        path: String,
        uid: String
    ): Flow<T> = this.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
        throw error
    }

    /**
     * Initializes user profile, public player stats, and 1,000 W initial wallet if absent.
     * Strictly honors firestore.rules constraints (role='player', balanceW=1000 on first create).
     */
    suspend fun ensurePlayerInitialized(defaultLanguageCode: String): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Unauthenticated"))
        val uid = user.uid
        val rawName = user.displayName?.trim()?.takeIf { it.isNotBlank() }?.take(40)
            ?: user.email?.substringBefore("@")?.trim()?.take(40)?.ifBlank { "Player" }
            ?: "Player"
        val displayName = if (rawName.length < 2) "${rawName}_".padEnd(2, '0') else rawName
        val safeLang = if (defaultLanguageCode in listOf("it", "en")) defaultLanguageCode else AppLanguage.DEFAULT.code
        val photoUrl = user.photoUrl?.toString()?.take(500).orEmpty()

        return try {
            try {
                user.getIdToken(false).await()
            } catch (_: Exception) {
            }
            val userRef = db.collection("users").document(uid)
            val userSnap = userRef.get().await()
            if (!userSnap.exists()) {
                val userPayload = mapOf(
                    "uid" to uid,
                    "username" to displayName,
                    "avatarUrl" to photoUrl,
                    "preferredLanguage" to safeLang,
                    "role" to "player",
                    "onboardingCompleted" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                userRef.set(userPayload).await()
            }

            val profileRef = db.collection("playerProfiles").document(uid)
            if (!profileRef.get().await().exists()) {
                val profilePayload = mapOf(
                    "uid" to uid,
                    "username" to displayName,
                    "avatarUrl" to photoUrl,
                    "ownedParcelsCount" to 0L,
                    "totalHourlyIncomeW" to 0.0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                profileRef.set(profilePayload).await()
            }

            val walletRef = db.collection("wallets").document(uid)
            if (!walletRef.get().await().exists()) {
                val walletPayload = mapOf(
                    "userId" to uid,
                    "balanceW" to EconomyConfig.NEW_PLAYER_STARTING_BALANCE_W,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                walletRef.set(walletPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid")
            Result.failure(e)
        }
    }

    fun observeCurrentUser(uid: String): Flow<UserProfile?> = flow {
        val current = requireUserId()
        check(current == uid) { "Session mismatch" }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid).snapshots()
                .map { snap -> snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .withFirestoreLogging(OperationType.GET, path, uid)
        )
    }

    fun observeWallet(uid: String): Flow<Wallet?> = flow {
        val current = requireUserId()
        check(current == uid)
        val path = "wallets/$uid"
        emitAll(
            db.collection("wallets").document(uid).snapshots()
                .map { snap -> snap.toObject(Wallet::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .withFirestoreLogging(OperationType.GET, path, uid)
        )
    }

    fun observeUserTransactions(uid: String): Flow<List<WalletTransaction>> = flow {
        val current = requireUserId()
        check(current == uid)
        val path = "transactions"
        emitAll(
            db.collection(path)
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(WalletTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .withFirestoreLogging(OperationType.LIST, path, uid)
        )
    }

    fun observeAllParcels(uid: String): Flow<List<Parcel>> = flow {
        requireUserId()
        val path = "parcels"
        emitAll(
            db.collection(path).snapshots()
                .map { snap -> snap.toObjects(Parcel::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .withFirestoreLogging(OperationType.LIST, path, uid)
        )
    }

    fun observeAllListings(uid: String): Flow<List<MarketplaceListing>> = flow {
        requireUserId()
        val path = "listings"
        emitAll(
            db.collection(path).snapshots()
                .map { snap ->
                    snap.toObjects(MarketplaceListing::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .withFirestoreLogging(OperationType.LIST, path, uid)
        )
    }

    fun observeBuyerOffers(uid: String): Flow<List<MarketplaceOffer>> = flow {
        val current = requireUserId()
        check(current == uid)
        val path = "offers"
        emitAll(
            db.collection(path)
                .whereEqualTo("buyerId", uid)
                .snapshots()
                .map { snap -> snap.toObjects(MarketplaceOffer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .withFirestoreLogging(OperationType.LIST, path, uid)
        )
    }

    fun observeSellerOffers(uid: String): Flow<List<MarketplaceOffer>> = flow {
        val current = requireUserId()
        check(current == uid)
        val path = "offers"
        emitAll(
            db.collection(path)
                .whereEqualTo("sellerId", uid)
                .snapshots()
                .map { snap -> snap.toObjects(MarketplaceOffer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .withFirestoreLogging(OperationType.LIST, path, uid)
        )
    }

    fun observeNotifications(uid: String): Flow<List<GameNotification>> = flow {
        val current = requireUserId()
        check(current == uid)
        val path = "notifications"
        emitAll(
            db.collection(path)
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(GameNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .withFirestoreLogging(OperationType.LIST, path, uid)
        )
    }

    fun observePublicPlayerProfiles(uid: String): Flow<List<PlayerProfile>> = flow {
        requireUserId()
        val path = "playerProfiles"
        emitAll(
            db.collection(path).snapshots()
                .map { snap ->
                    snap.toObjects(PlayerProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.totalHourlyIncomeW }
                }
                .withFirestoreLogging(OperationType.LIST, path, uid)
        )
    }

    fun observeCivilizationLevels(uid: String): Flow<List<CivilizationLevelConfig>> = flow {
        requireUserId()
        val path = "civilizationLevels"
        emitAll(
            db.collection(path).snapshots()
                .map { snap ->
                    snap.toObjects(CivilizationLevelConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.level }
                }
                .withFirestoreLogging(OperationType.LIST, path, uid)
        )
    }

    fun observeGameSettings(uid: String): Flow<List<GameSetting>> = flow {
        requireUserId()
        val path = "gameSettings"
        emitAll(
            db.collection(path).snapshots()
                .map { snap -> snap.toObjects(GameSetting::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .withFirestoreLogging(OperationType.LIST, path, uid)
        )
    }

    fun observeGeoZones(uid: String): Flow<List<GeoZoneConfig>> = flow {
        requireUserId()
        val path = "geoZones"
        emitAll(
            db.collection(path).snapshots()
                .map { snap -> snap.toObjects(GeoZoneConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .withFirestoreLogging(OperationType.LIST, path, uid)
        )
    }

    // Server-verified admin check against verified admin email claim or Firestore admins/{uid}
    suspend fun checkIsServerAdmin(uid: String): Boolean {
        val user = auth.currentUser
        if (user != null &&
            user.isEmailVerified &&
            user.email?.equals("ryanlabidi5@gmail.com", ignoreCase = true) == true
        ) {
            try {
                user.getIdToken(true).await()
            } catch (_: Exception) {
            }
            return true
        }
        return try {
            db.collection("admins").document(uid).get().await().exists()
        } catch (_: Exception) {
            false
        }
    }

    suspend fun updateUserProfile(username: String, preferredLanguage: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Unauthenticated"))
        val cleanName = username.trim()
        if (cleanName.length !in 2..40) {
            return Result.failure(IllegalArgumentException("Username must be between 2 and 40 characters"))
        }
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "username" to cleanName,
                    "preferredLanguage" to preferredLanguage,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            db.collection("playerProfiles").document(uid).update(
                mapOf(
                    "username" to cleanName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun setPreferredLanguage(languageCode: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Unauthenticated"))
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "preferredLanguage" to languageCode,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun markOnboardingCompleted(completed: Boolean = true): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Unauthenticated"))
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "onboardingCompleted" to completed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Unauthenticated"))
        if (notificationId.isBlank()) return Result.failure(IllegalArgumentException("Blank notification ID"))
        return try {
            db.collection("notifications").document(notificationId).update(
                mapOf(
                    "read" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "notifications/$notificationId")
            Result.failure(e)
        }
    }

    // --- ADMIN OPERATIONS (Enforced server-side by firestore.rules isAdmin()) ---

    suspend fun adminObserveAllUsers(): Result<List<UserProfile>> = try {
        requireUserId()
        val snap = db.collection("users").get().await()
        Result.success(snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.LIST, "users")
        Result.failure(e)
    }

    suspend fun adminObserveAllTransactions(): Result<List<WalletTransaction>> = try {
        requireUserId()
        val snap = db.collection("transactions").get().await()
        Result.success(
            snap.toObjects(WalletTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.LIST, "transactions")
        Result.failure(e)
    }

    suspend fun adminSeedDefaultConfig(): Result<Unit> {
        return try {
            requireUserId()
            val batch = db.batch()
            EconomyConfig.defaultCivilizationLevels.forEach { lvl ->
                val ref = db.collection("civilizationLevels").document(lvl.level.toString())
                batch.set(
                    ref,
                    mapOf(
                        "level" to lvl.level,
                        "nameIt" to lvl.nameIt,
                        "nameEn" to lvl.nameEn,
                        "colorHex" to lvl.colorHex,
                        "upgradeCostW" to lvl.upgradeCostW,
                        "hourlyIncomeW" to lvl.hourlyIncomeW,
                        "valueMultiplier" to lvl.valueMultiplier,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            EconomyConfig.defaultGameSettings.forEach { setting ->
                val ref = db.collection("gameSettings").document(setting.key)
                batch.set(
                    ref,
                    mapOf(
                        "key" to setting.key,
                        "value" to setting.value,
                        "description" to setting.description,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            EconomyConfig.defaultGeoZones.forEach { zone ->
                val ref = db.collection("geoZones").document(zone.zoneId)
                batch.set(
                    ref,
                    mapOf(
                        "name" to zone.name,
                        "sourceAttribution" to zone.sourceAttribution,
                        "provisional" to zone.provisional,
                        "populationWeight" to zone.populationWeight,
                        "economicWeight" to zone.economicWeight,
                        "accessibilityWeight" to zone.accessibilityWeight,
                        "tourismWeight" to zone.tourismWeight,
                        "infrastructureWeight" to zone.infrastructureWeight,
                        "terrainWeight" to zone.terrainWeight,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "adminSeedDefaultConfig")
            Result.failure(e)
        }
    }

    suspend fun adminHardResetAllData(): Result<Unit> {
        return try {
            val uid = requireUserId()
            val isAdmin = checkIsServerAdmin(uid)
            if (!isAdmin) {
                return Result.failure(IllegalStateException("Only server admins can perform a hard reset."))
            }

            // 1. Wipe collections that accumulate state
            val collectionsToWipe = listOf("parcels", "listings", "offers", "transactions", "notifications", "playerProfiles")
            for (col in collectionsToWipe) {
                val snap = db.collection(col).get().await()
                snap.documents.chunked(350).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { doc -> batch.delete(doc.reference) }
                    batch.commit().await()
                }
            }

            // 2. Clear other users and bots, reset current user
            val usersSnap = db.collection("users").get().await()
            usersSnap.documents.chunked(350).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { doc ->
                    if (doc.id == uid) {
                        batch.update(
                            doc.reference,
                            mapOf(
                                "onboardingCompleted" to false,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        batch.delete(doc.reference)
                    }
                }
                batch.commit().await()
            }

            val walletsSnap = db.collection("wallets").get().await()
            walletsSnap.documents.chunked(350).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { doc ->
                    if (doc.id == uid) {
                        batch.update(
                            doc.reference,
                            mapOf(
                                "balanceW" to EconomyConfig.NEW_PLAYER_STARTING_BALANCE_W,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        batch.delete(doc.reference)
                    }
                }
                batch.commit().await()
            }

            // 3. Reset profile for current user
            val currentUser = auth.currentUser
            val rawName = currentUser?.displayName?.trim()?.takeIf { it.isNotBlank() }?.take(40)
                ?: currentUser?.email?.substringBefore("@")?.trim()?.take(40)?.ifBlank { "Player" }
                ?: "Player"
            db.collection("playerProfiles").document(uid).set(
                mapOf(
                    "uid" to uid,
                    "username" to rawName,
                    "avatarUrl" to (currentUser?.photoUrl?.toString().orEmpty()),
                    "ownedParcelsCount" to 0L,
                    "totalHourlyIncomeW" to 0.0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // 4. Seed clean 20 civilization levels and geo zones
            adminSeedDefaultConfig().getOrThrow()

            // 5. Game epoch and timing settings
            val nowMs = System.currentTimeMillis()
            val now = FieldValue.serverTimestamp()
            val sBatch = db.batch()
            sBatch.set(
                db.collection("gameSettings").document(EconomyConfig.KEY_GAME_EPOCH),
                mapOf(
                    "key" to EconomyConfig.KEY_GAME_EPOCH,
                    "value" to EconomyConfig.GAME_EPOCH_VERSION,
                    "description" to "Versione epoch stato globale di gioco e reset pulito",
                    "updatedAt" to now
                )
            )
            sBatch.set(
                db.collection("gameSettings").document(EconomyConfig.KEY_BOTS_LAST_TICK_MS),
                mapOf(
                    "key" to EconomyConfig.KEY_BOTS_LAST_TICK_MS,
                    "value" to nowMs.toString(),
                    "description" to "Ultimo tick simulazione bot",
                    "updatedAt" to now
                )
            )
            sBatch.set(
                db.collection("gameSettings").document(EconomyConfig.KEY_BOTS_LAST_DAILY_ADDITION_MS),
                mapOf(
                    "key" to EconomyConfig.KEY_BOTS_LAST_DAILY_ADDITION_MS,
                    "value" to nowMs.toString(),
                    "description" to "Ultima aggiunta giornaliera nuovo bot",
                    "updatedAt" to now
                )
            )
            sBatch.set(
                db.collection("gameSettings").document(EconomyConfig.KEY_BOTS_LAST_MONTHLY_PRUNE_MS),
                mapOf(
                    "key" to EconomyConfig.KEY_BOTS_LAST_MONTHLY_PRUNE_MS,
                    "value" to nowMs.toString(),
                    "description" to "Ultimo pruning mensile bot inattivi",
                    "updatedAt" to now
                )
            )
            sBatch.commit().await()

            // 6. Seed starter bots and listings cleanly
            ensureStarterBotsSeededIfMissing(isAdmin = true).getOrThrow()

            // 7. Clear local device preferences
            settingsRepository?.resetForCleanStart()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "adminHardResetAllData")
            Result.failure(e)
        }
    }

    suspend fun adminAddNewDailyBotIfDue(language: AppLanguage): Result<Boolean> {
        return try {
            val uid = requireUserId()
            val isAdmin = checkIsServerAdmin(uid)
            if (!isAdmin) return Result.success(false)

            val nowMs = System.currentTimeMillis()
            val settingsSnap = db.collection("gameSettings").get().await()
            val lastDailyMs = settingsSnap.documents.firstOrNull { it.id == EconomyConfig.KEY_BOTS_LAST_DAILY_ADDITION_MS }
                ?.getString("value")?.toLongOrNull() ?: 0L

            val dayIntervalMs = 86_400_000L // 24 hours
            if (lastDailyMs > 0L && (nowMs - lastDailyMs) < dayIntervalMs) {
                return Result.success(false)
            }

            val profilesSnap = db.collection("playerProfiles").get().await()
            val parcelsSnap = db.collection("parcels").get().await()
            val existingUids = profilesSnap.documents.map { it.id }.toSet()
            val existingUsernames = profilesSnap.toObjects(PlayerProfile::class.java).map { it.username }.toSet()
            val existingParcels = parcelsSnap.toObjects(Parcel::class.java)

            val random = kotlin.random.Random(nowMs)
            val newBotPair = BotSimulation.generateNextDailyBot(
                existingUids = existingUids,
                existingUsernames = existingUsernames,
                existingGeoms = existingParcels.map { it.toGeometry() },
                random = random
            ) ?: return Result.success(false)

            val (botProfile, spot) = newBotPair
            val starterParcel = botProfile.parcels.first()
            val geom = starterParcel.buildGeometry()
            val areaSqM = round2(GeoMath.computeGeodesicAreaSqMeters(geom))

            val levelsSnap = db.collection("civilizationLevels").get().await()
            val geoZonesSnap = db.collection("geoZones").get().await()
            val levels = levelsSnap.toObjects(CivilizationLevelConfig::class.java).takeIf { it.size == 20 } ?: EconomyConfig.defaultCivilizationLevels
            val geoZones = geoZonesSnap.toObjects(GeoZoneConfig::class.java).takeIf { it.isNotEmpty() } ?: EconomyConfig.defaultGeoZones
            val lvlCfg = levels.firstOrNull { it.level == starterParcel.civilizationLevel } ?: levels.first()

            val marketTrend = EconomyConfig.computeMarketEconomicTrend(nowMs, existingParcels.size, 10)
            val eval = DynamicGeoPricing.evaluate(
                geometry = geom,
                basePricePerKm2W = EconomyConfig.BASE_REFERENCE_PRICE_W,
                standardAreaSqM = EconomyConfig.DEFAULT_STANDARD_PARCEL_AREA_SQM,
                placeSignal = starterParcel.toPlaceSignal(),
                geoZones = geoZones,
                fallbackLocationName = starterParcel.locationName,
                baseHourlyIncomeW = lvlCfg.hourlyIncomeW,
                marketTrend = marketTrend
            )
            val purchasePriceW = eval.priceW
            val currentValueW = round2(eval.estimatedValueW * lvlCfg.valueMultiplier).coerceAtLeast(EconomyConfig.MIN_PARCEL_PRICE_W)
            val hourlyIncomeW = eval.hourlyIncomeW.coerceIn(0.50, 200.0)

            val batch = db.batch()
            val now = FieldValue.serverTimestamp()

            batch.set(
                db.collection("users").document(botProfile.uid),
                mapOf(
                    "uid" to botProfile.uid,
                    "username" to botProfile.username,
                    "avatarUrl" to "",
                    "preferredLanguage" to "it",
                    "role" to "player",
                    "onboardingCompleted" to true,
                    "createdAt" to now,
                    "updatedAt" to now
                )
            )
            batch.set(
                db.collection("wallets").document(botProfile.uid),
                mapOf(
                    "userId" to botProfile.uid,
                    "balanceW" to botProfile.startingBalanceW,
                    "createdAt" to now,
                    "updatedAt" to now
                )
            )
            batch.set(
                db.collection("playerProfiles").document(botProfile.uid),
                mapOf(
                    "uid" to botProfile.uid,
                    "username" to botProfile.username,
                    "avatarUrl" to "",
                    "ownedParcelsCount" to 1L,
                    "totalHourlyIncomeW" to hourlyIncomeW,
                    "createdAt" to now,
                    "updatedAt" to now
                )
            )
            val pStatus = if (starterParcel.listForSale && starterParcel.listingId != null) "LISTED" else "NONE"
            batch.set(
                db.collection("parcels").document(starterParcel.parcelId),
                mapOf(
                    "ownerId" to botProfile.uid,
                    "ownerUsername" to botProfile.username,
                    "northLat" to geom.northLat,
                    "southLat" to geom.southLat,
                    "eastLng" to geom.eastLng,
                    "westLng" to geom.westLng,
                    "areaSqMeters" to areaSqM,
                    "locationName" to starterParcel.locationName,
                    "civilizationLevel" to starterParcel.civilizationLevel,
                    "purchasePriceW" to purchasePriceW,
                    "currentGameValueW" to currentValueW,
                    "hourlyIncomeW" to hourlyIncomeW,
                    "marketplaceStatus" to pStatus,
                    "lastIncomeCalculatedAt" to now,
                    "createdAt" to now,
                    "updatedAt" to now
                )
            )
            if (pStatus == "LISTED" && starterParcel.listingId != null) {
                val askingW = round2(currentValueW * starterParcel.listingPriceMultiplier).coerceAtLeast(EconomyConfig.MIN_PARCEL_PRICE_W)
                batch.set(
                    db.collection("listings").document(starterParcel.listingId),
                    mapOf(
                        "parcelId" to starterParcel.parcelId,
                        "sellerId" to botProfile.uid,
                        "sellerUsername" to botProfile.username,
                        "locationName" to starterParcel.locationName,
                        "areaSqMeters" to areaSqM,
                        "civilizationLevel" to starterParcel.civilizationLevel,
                        "hourlyIncomeW" to hourlyIncomeW,
                        "askingPriceW" to askingW,
                        "status" to "ACTIVE",
                        "createdAt" to now,
                        "updatedAt" to now
                    )
                )
            }
            batch.set(
                db.collection("gameSettings").document(EconomyConfig.KEY_BOTS_LAST_DAILY_ADDITION_MS),
                mapOf(
                    "key" to EconomyConfig.KEY_BOTS_LAST_DAILY_ADDITION_MS,
                    "value" to nowMs.toString(),
                    "description" to "Ultima aggiunta giornaliera nuovo bot",
                    "updatedAt" to now
                )
            )

            batch.commit().await()
            Result.success(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "adminAddNewDailyBotIfDue")
            Result.failure(e)
        }
    }

    suspend fun adminPruneExcessBotsIfDue(): Result<Boolean> {
        return try {
            val uid = requireUserId()
            val isAdmin = checkIsServerAdmin(uid)
            if (!isAdmin) return Result.success(false)

            val nowMs = System.currentTimeMillis()
            val settingsSnap = db.collection("gameSettings").get().await()
            val lastMonthlyMs = settingsSnap.documents.firstOrNull { it.id == EconomyConfig.KEY_BOTS_LAST_MONTHLY_PRUNE_MS }
                ?.getString("value")?.toLongOrNull() ?: 0L

            val monthIntervalMs = 30L * 86_400_000L // 30 days
            if (lastMonthlyMs > 0L && (nowMs - lastMonthlyMs) < monthIntervalMs) {
                return Result.success(false)
            }

            val profilesSnap = db.collection("playerProfiles").get().await()
            val parcelsSnap = db.collection("parcels").get().await()
            val listingsSnap = db.collection("listings").get().await()

            val allProfiles = profilesSnap.toObjects(PlayerProfile::class.java)
            val allParcels = parcelsSnap.toObjects(Parcel::class.java)
            val allListings = listingsSnap.toObjects(MarketplaceListing::class.java)

            val botProfiles = allProfiles.filter { it.uid.startsWith("bot_") }
            if (botProfiles.size <= 24) {
                return Result.success(false)
            }

            val botParcelCounts = allParcels.filter { it.ownerId.startsWith("bot_") }.groupingBy { it.ownerId }.eachCount()
            val botParcelsOnMarket = allListings.filter { it.status == "ACTIVE" }.map { "${it.sellerId}:${it.parcelId}" }.toSet()

            val botUidToPrune = BotSimulation.selectBotToPrune(
                allBotUids = botProfiles.map { it.uid },
                botParcelCounts = botParcelCounts,
                botParcelsOnMarket = botParcelsOnMarket
            ) ?: return Result.success(false)

            val batch = db.batch()
            batch.delete(db.collection("playerProfiles").document(botUidToPrune))
            batch.delete(db.collection("users").document(botUidToPrune))
            batch.delete(db.collection("wallets").document(botUidToPrune))

            allListings.filter { it.sellerId == botUidToPrune && it.status == "ACTIVE" }.forEach { l ->
                batch.delete(db.collection("listings").document(l.listingId))
            }
            allParcels.filter { it.ownerId == botUidToPrune }.forEach { p ->
                batch.delete(db.collection("parcels").document(p.parcelId))
            }

            val now = FieldValue.serverTimestamp()
            batch.set(
                db.collection("gameSettings").document(EconomyConfig.KEY_BOTS_LAST_MONTHLY_PRUNE_MS),
                mapOf(
                    "key" to EconomyConfig.KEY_BOTS_LAST_MONTHLY_PRUNE_MS,
                    "value" to nowMs.toString(),
                    "description" to "Ultimo pruning mensile bot inattivi",
                    "updatedAt" to now
                )
            )

            batch.commit().await()
            Result.success(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "adminPruneExcessBotsIfDue")
            Result.failure(e)
        }
    }

    suspend fun adminEnsureSeededIfMissing(): Result<Boolean> {
        return try {
            requireUserId()
            val settingsSnap = db.collection("gameSettings").get().await()
            val epochDoc = settingsSnap.documents.firstOrNull { it.id == EconomyConfig.KEY_GAME_EPOCH }
            val currentEpoch = epochDoc?.getString("value")
            if (currentEpoch != EconomyConfig.GAME_EPOCH_VERSION) {
                adminHardResetAllData().getOrThrow()
                return Result.success(true)
            }

            val levelsSnap = db.collection("civilizationLevels").get().await()
            val geoZonesSnap = db.collection("geoZones").get().await()
            val standardAreaDoc = settingsSnap.documents.firstOrNull { it.id == EconomyConfig.KEY_STANDARD_AREA_SQM }
            val currentArea = standardAreaDoc?.getString("value")?.toDoubleOrNull()
            val currentMapStyle = settingsSnap.documents.firstOrNull { it.id == EconomyConfig.KEY_MAP_STYLE_URL }?.getString("value")
            val needsSeed = levelsSnap.size() < 20 ||
                geoZonesSnap.size() < EconomyConfig.defaultGeoZones.size ||
                currentArea != EconomyConfig.DEFAULT_STANDARD_PARCEL_AREA_SQM ||
                currentMapStyle == "https://tiles.openfreemap.org/styles/dark"
            if (needsSeed) {
                adminSeedDefaultConfig().getOrThrow()
            }

            val seededBotsCount = adminSeedBotsIfMissing().getOrThrow()
            val addedDailyBot = adminAddNewDailyBotIfDue(AppLanguage.DEFAULT).getOrDefault(false)
            val prunedMonthlyBot = adminPruneExcessBotsIfDue().getOrDefault(false)

            // Auto-advance bot world simulation if > 5 minutes since last bot tick or bots were just seeded
            val lastTickMs = settingsSnap.documents.firstOrNull { it.id == EconomyConfig.KEY_BOTS_LAST_TICK_MS }
                ?.getString("value")?.toLongOrNull() ?: 0L
            val nowMs = System.currentTimeMillis()
            if (seededBotsCount > 0 || addedDailyBot || prunedMonthlyBot || (nowMs - lastTickMs) > 300_000L) {
                adminRunBotTurn(AppLanguage.DEFAULT).getOrThrow()
            }

            Result.success(needsSeed || seededBotsCount > 0 || addedDailyBot)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "adminEnsureSeededIfMissing")
            Result.failure(e)
        }
    }

    suspend fun adminSeedBotsIfMissing(): Result<Int> = ensureStarterBotsSeededIfMissing(isAdmin = true)

    suspend fun ensureStarterBotsSeededIfMissing(isAdmin: Boolean = false): Result<Int> {
        return try {
            requireUserId()
            val existingParcelsSnap = db.collection("parcels").get().await()
            val existingProfilesSnap = db.collection("playerProfiles").get().await()
            val existingListingsSnap = db.collection("listings").get().await()
            val existingUsersSnap = if (isAdmin) db.collection("users").get().await() else null
            val existingWalletsSnap = if (isAdmin) db.collection("wallets").get().await() else null
            val levelsSnap = runCatching { db.collection("civilizationLevels").get().await() }.getOrNull()
            val geoZonesSnap = runCatching { db.collection("geoZones").get().await() }.getOrNull()

            val levels = levelsSnap?.toObjects(CivilizationLevelConfig::class.java)
                ?.takeIf { it.size == 20 } ?: EconomyConfig.defaultCivilizationLevels
            val geoZones = geoZonesSnap?.toObjects(GeoZoneConfig::class.java)
                ?.takeIf { it.isNotEmpty() } ?: EconomyConfig.defaultGeoZones

            val existingParcelIds = existingParcelsSnap.documents.map { it.id }.toMutableSet()
            val allParcelsList = existingParcelsSnap.toObjects(Parcel::class.java).toMutableList()
            val existingProfilesById = existingProfilesSnap.toObjects(PlayerProfile::class.java).associateBy { it.uid }
            val existingUserIds = existingUsersSnap?.documents?.map { it.id }?.toSet().orEmpty()
            val existingWalletIds = existingWalletsSnap?.documents?.map { it.id }?.toSet().orEmpty()
            val existingListingIds = existingListingsSnap.documents.map { it.id }.toMutableSet()

            var totalWriteOps = 0
            var lastError: Exception? = null
            val now = FieldValue.serverTimestamp()

            for (bot in BotSimulation.bots) {
                val botParcelsNow = allParcelsList.filter { it.ownerId == bot.uid }.toMutableList()
                var botParcelsChanged = false
                var botBatchOps = 0
                val batch = db.batch()

                val userPayload = mapOf(
                    "uid" to bot.uid,
                    "username" to bot.username,
                    "avatarUrl" to "",
                    "preferredLanguage" to "it",
                    "role" to "player",
                    "onboardingCompleted" to true,
                    "createdAt" to now,
                    "updatedAt" to now
                )
                val walletPayload = mapOf(
                    "userId" to bot.uid,
                    "balanceW" to bot.startingBalanceW,
                    "createdAt" to now,
                    "updatedAt" to now
                )

                // Non-admins cannot read private users/wallets docs, so create them idempotently individually
                // without risking batch failure if one already exists from an earlier session.
                if (isAdmin) {
                    if (bot.uid !in existingUserIds) {
                        batch.set(db.collection("users").document(bot.uid), userPayload)
                        botBatchOps++
                    }
                    if (bot.uid !in existingWalletIds) {
                        batch.set(db.collection("wallets").document(bot.uid), walletPayload)
                        botBatchOps++
                    }
                } else {
                    val missingProfile = existingProfilesById[bot.uid] == null
                    val hasMissingStarterListing = bot.parcels.any { seed ->
                        seed.listForSale && seed.listingId != null && seed.listingId !in existingListingIds
                    }
                    val hasMissingStarterParcel = bot.parcels.any { it.parcelId !in existingParcelIds }
                    if (missingProfile || hasMissingStarterParcel || hasMissingStarterListing) {
                        try {
                            db.collection("users").document(bot.uid).set(userPayload).await()
                            totalWriteOps++
                        } catch (_: Exception) {
                            // Already exists or cannot overwrite; safe to continue
                        }
                        try {
                            db.collection("wallets").document(bot.uid).set(walletPayload).await()
                            totalWriteOps++
                        } catch (_: Exception) {
                            // Already exists; safe to continue
                        }
                    }
                }

                for (seed in bot.parcels) {
                    if (seed.parcelId in existingParcelIds) {
                        if (isAdmin && seed.listForSale && seed.listingId != null && seed.listingId !in existingListingIds) {
                            val existingParcel = allParcelsList.firstOrNull { it.parcelId == seed.parcelId }
                            if (existingParcel != null && existingParcel.ownerId == bot.uid) {
                                val askingW = round2(existingParcel.currentGameValueW * seed.listingPriceMultiplier)
                                    .coerceAtLeast(EconomyConfig.MIN_PARCEL_PRICE_W)
                                if (!existingParcel.listedForSale) {
                                    batch.update(
                                        db.collection("parcels").document(seed.parcelId),
                                        mapOf("marketplaceStatus" to "LISTED", "updatedAt" to now)
                                    )
                                    botBatchOps++
                                }
                                batch.set(
                                    db.collection("listings").document(seed.listingId),
                                    mapOf(
                                        "parcelId" to seed.parcelId,
                                        "sellerId" to bot.uid,
                                        "sellerUsername" to bot.username,
                                        "locationName" to existingParcel.locationName,
                                        "areaSqMeters" to existingParcel.areaSqMeters,
                                        "civilizationLevel" to existingParcel.civilizationLevel,
                                        "hourlyIncomeW" to existingParcel.hourlyIncomeW,
                                        "askingPriceW" to askingW,
                                        "status" to "ACTIVE",
                                        "createdAt" to now,
                                        "updatedAt" to now
                                    )
                                )
                                existingListingIds += seed.listingId
                                botBatchOps++
                            }
                        }
                        continue
                    }

                    val geom = seed.buildGeometry()
                    if (allParcelsList.any { GeoMath.overlaps(geom, it.toGeometry()) }) continue

                    val areaSqM = round2(GeoMath.computeGeodesicAreaSqMeters(geom))
                    val lvlCfg = levels.firstOrNull { it.level == seed.civilizationLevel }
                        ?: levels.first()
                    val eval = DynamicGeoPricing.evaluate(
                        geometry = geom,
                        basePricePerKm2W = EconomyConfig.BASE_REFERENCE_PRICE_W,
                        standardAreaSqM = EconomyConfig.DEFAULT_STANDARD_PARCEL_AREA_SQM,
                        placeSignal = seed.toPlaceSignal(),
                        geoZones = geoZones,
                        fallbackLocationName = seed.locationName,
                        baseHourlyIncomeW = lvlCfg.hourlyIncomeW,
                        marketTrend = EconomyConfig.computeMarketEconomicTrend()
                    )
                    val basePurchaseW = eval.priceW.coerceAtLeast(EconomyConfig.MIN_PARCEL_PRICE_W)
                    val currentValueW = round2(eval.estimatedValueW * lvlCfg.valueMultiplier)
                        .coerceAtLeast(EconomyConfig.MIN_PARCEL_PRICE_W)
                    val dynamicHourlyIncomeW = eval.hourlyIncomeW.coerceIn(0.50, 200.0)
                    val shouldList = seed.listForSale && seed.listingId != null && seed.listingId !in existingListingIds
                    val status = if (shouldList) "LISTED" else "NONE"

                    val parcelRef = db.collection("parcels").document(seed.parcelId)
                    batch.set(
                        parcelRef,
                        mapOf(
                            "ownerId" to bot.uid,
                            "ownerUsername" to bot.username,
                            "northLat" to geom.northLat,
                            "southLat" to geom.southLat,
                            "eastLng" to geom.eastLng,
                            "westLng" to geom.westLng,
                            "areaSqMeters" to areaSqM,
                            "locationName" to seed.locationName,
                            "civilizationLevel" to seed.civilizationLevel,
                            "purchasePriceW" to basePurchaseW,
                            "currentGameValueW" to currentValueW,
                            "hourlyIncomeW" to dynamicHourlyIncomeW,
                            "marketplaceStatus" to status,
                            "lastIncomeCalculatedAt" to now,
                            "createdAt" to now,
                            "updatedAt" to now
                        )
                    )
                    existingParcelIds += seed.parcelId
                    val createdModel = Parcel(
                        parcelId = seed.parcelId,
                        ownerId = bot.uid,
                        ownerUsername = bot.username,
                        northLat = geom.northLat,
                        southLat = geom.southLat,
                        eastLng = geom.eastLng,
                        westLng = geom.westLng,
                        areaSqMeters = areaSqM,
                        locationName = seed.locationName,
                        civilizationLevel = seed.civilizationLevel,
                        purchasePriceW = basePurchaseW,
                        currentGameValueW = currentValueW,
                        hourlyIncomeW = dynamicHourlyIncomeW,
                        marketplaceStatus = status
                    )
                    allParcelsList += createdModel
                    botParcelsNow += createdModel
                    botParcelsChanged = true
                    botBatchOps++

                    if (shouldList && seed.listingId != null) {
                        val askingW = round2(currentValueW * seed.listingPriceMultiplier)
                            .coerceAtLeast(EconomyConfig.MIN_PARCEL_PRICE_W)
                        batch.set(
                            db.collection("listings").document(seed.listingId),
                            mapOf(
                                "parcelId" to seed.parcelId,
                                "sellerId" to bot.uid,
                                "sellerUsername" to bot.username,
                                "locationName" to seed.locationName,
                                "areaSqMeters" to areaSqM,
                                "civilizationLevel" to seed.civilizationLevel,
                                "hourlyIncomeW" to dynamicHourlyIncomeW,
                                "askingPriceW" to askingW,
                                "status" to "ACTIVE",
                                "createdAt" to now,
                                "updatedAt" to now
                            )
                        )
                        existingListingIds += seed.listingId
                        botBatchOps++
                    }
                }

                val count = botParcelsNow.size.toLong()
                val totalIncome = round2(botParcelsNow.sumOf { it.hourlyIncomeW })
                val existingProfile = existingProfilesById[bot.uid]
                if (existingProfile == null) {
                    batch.set(
                        db.collection("playerProfiles").document(bot.uid),
                        mapOf(
                            "uid" to bot.uid,
                            "username" to bot.username,
                            "avatarUrl" to "",
                            "ownedParcelsCount" to count,
                            "totalHourlyIncomeW" to totalIncome,
                            "createdAt" to now,
                            "updatedAt" to now
                        )
                    )
                    botBatchOps++
                } else if (
                    isAdmin && (
                        botParcelsChanged ||
                            existingProfile.ownedParcelsCount != count ||
                            kotlin.math.abs(existingProfile.totalHourlyIncomeW - totalIncome) > 0.01
                        )
                ) {
                    batch.update(
                        db.collection("playerProfiles").document(bot.uid),
                        mapOf(
                            "ownedParcelsCount" to count,
                            "totalHourlyIncomeW" to totalIncome,
                            "updatedAt" to now
                        )
                    )
                    botBatchOps++
                }

                if (botBatchOps > 0) {
                    try {
                        batch.commit().await()
                        totalWriteOps += botBatchOps
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        lastError = e
                        handleFirestoreError(e, OperationType.WRITE, "seedBot/${bot.uid}")
                    }
                }
            }

            if (totalWriteOps == 0 && lastError != null) {
                Result.failure(lastError)
            } else {
                Result.success(totalWriteOps)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "ensureStarterBotsSeededIfMissing")
            Result.failure(e)
        }
    }

    suspend fun adminMigrateDynamicZoneYieldsIfMissing(): Result<Int> {
        return try {
            requireUserId()
            val markerSnap = db.collection("gameSettings").document("dynamic_zone_income_v3").get().await()
            if (markerSnap.exists() && markerSnap.getString("value") == "true") {
                return Result.success(0)
            }

            val settingsSnap = db.collection("gameSettings").get().await()
            val levelsSnap = db.collection("civilizationLevels").get().await()
            val geoZonesSnap = db.collection("geoZones").get().await()
            val parcelsSnap = db.collection("parcels").get().await()
            val listingsSnap = db.collection("listings").get().await()
            val profilesSnap = db.collection("playerProfiles").get().await()

            val basePriceW = settingsSnap.documents.firstOrNull { it.id == EconomyConfig.KEY_BASE_PRICE_W }
                ?.getString("value")?.toDoubleOrNull() ?: EconomyConfig.BASE_REFERENCE_PRICE_W
            val standardAreaSqM = settingsSnap.documents.firstOrNull { it.id == EconomyConfig.KEY_STANDARD_AREA_SQM }
                ?.getString("value")?.toDoubleOrNull() ?: EconomyConfig.DEFAULT_STANDARD_PARCEL_AREA_SQM
            val levels = levelsSnap.toObjects(CivilizationLevelConfig::class.java)
                .takeIf { it.size == 20 } ?: EconomyConfig.defaultCivilizationLevels
            val geoZones = geoZonesSnap.toObjects(GeoZoneConfig::class.java)
                .takeIf { it.isNotEmpty() } ?: EconomyConfig.defaultGeoZones

            val botParcelSeeds = BotSimulation.bots.flatMap { it.parcels }.associateBy { it.parcelId }
            val botSpotSeeds = BotSimulation.expansionSpots.associateBy { "bot_p_${it.spotId}" }

            val parcels = parcelsSnap.toObjects(Parcel::class.java).toMutableList()
            val listings = listingsSnap.toObjects(MarketplaceListing::class.java)
            val profiles = profilesSnap.toObjects(PlayerProfile::class.java)

            val now = FieldValue.serverTimestamp()
            val pendingOps = mutableListOf<Triple<com.google.firebase.firestore.DocumentReference, Map<String, Any>, Boolean>>()

            for (i in parcels.indices) {
                val p = parcels[i]
                val lvlCfg = levels.firstOrNull { it.level == p.civilizationLevel } ?: levels.first()
                val geom = p.toGeometry()
                val signal = botParcelSeeds[p.parcelId]?.toPlaceSignal()
                    ?: botSpotSeeds[p.parcelId]?.toPlaceSignal()
                val eval = DynamicGeoPricing.evaluate(
                    geometry = geom,
                    basePricePerKm2W = basePriceW,
                    standardAreaSqM = standardAreaSqM,
                    placeSignal = signal,
                    geoZones = geoZones,
                    fallbackLocationName = p.locationName,
                    baseHourlyIncomeW = lvlCfg.hourlyIncomeW
                )
                val dynamicIncomeW = eval.hourlyIncomeW.coerceIn(0.50, 1400.0)
                val dynamicGameValueW = round2(eval.estimatedValueW * lvlCfg.valueMultiplier)
                    .coerceAtLeast(EconomyConfig.MIN_PARCEL_PRICE_W)
                if (
                    kotlin.math.abs(p.hourlyIncomeW - dynamicIncomeW) > 0.01 ||
                    kotlin.math.abs(p.currentGameValueW - dynamicGameValueW) > 0.01
                ) {
                    parcels[i] = p.copy(
                        hourlyIncomeW = dynamicIncomeW,
                        currentGameValueW = dynamicGameValueW
                    )
                    pendingOps += Triple(
                        db.collection("parcels").document(p.parcelId),
                        mapOf(
                            "hourlyIncomeW" to dynamicIncomeW,
                            "currentGameValueW" to dynamicGameValueW,
                            "updatedAt" to now
                        ),
                        false
                    )
                }
            }

            val parcelsById = parcels.associateBy { it.parcelId }
            for (listing in listings) {
                if (listing.status != "ACTIVE") continue
                val p = parcelsById[listing.parcelId] ?: continue
                if (kotlin.math.abs(listing.hourlyIncomeW - p.hourlyIncomeW) > 0.01) {
                    pendingOps += Triple(
                        db.collection("listings").document(listing.listingId),
                        mapOf(
                            "hourlyIncomeW" to p.hourlyIncomeW,
                            "updatedAt" to now
                        ),
                        false
                    )
                }
            }

            val parcelsByOwner = parcels.groupBy { it.ownerId }
            for (profile in profiles) {
                val ownerParcels = parcelsByOwner[profile.uid].orEmpty()
                val count = ownerParcels.size.toLong()
                val totalIncome = round2(ownerParcels.sumOf { it.hourlyIncomeW })
                if (
                    profile.ownedParcelsCount != count ||
                    kotlin.math.abs(profile.totalHourlyIncomeW - totalIncome) > 0.01
                ) {
                    pendingOps += Triple(
                        db.collection("playerProfiles").document(profile.uid),
                        mapOf(
                            "ownedParcelsCount" to count,
                            "totalHourlyIncomeW" to totalIncome,
                            "updatedAt" to now
                        ),
                        false
                    )
                }
            }

            pendingOps += Triple(
                db.collection("gameSettings").document("dynamic_zone_income_v3"),
                mapOf(
                    "key" to "dynamic_zone_income_v3",
                    "value" to "true",
                    "description" to "Ricalibrazione rendite, valore e prezzi con dati Google Maps POI/altitudine",
                    "updatedAt" to now
                ),
                true
            )

            pendingOps.chunked(350).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (ref, payload, isSet) ->
                    if (isSet) batch.set(ref, payload) else batch.update(ref, payload)
                }
                batch.commit().await()
            }

            Result.success(pendingOps.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "adminMigrateDynamicZoneYieldsIfMissing")
            Result.failure(e)
        }
    }

    suspend fun adminRunBotTurn(language: AppLanguage): Result<Int> {
        return try {
            requireUserId()
            adminSeedBotsIfMissing().getOrThrow()

            val parcelsSnap = db.collection("parcels").get().await()
            val listingsSnap = db.collection("listings").get().await()
            val walletsSnap = db.collection("wallets").get().await()
            val profilesSnap = db.collection("playerProfiles").get().await()
            val levelsSnap = db.collection("civilizationLevels").get().await()
            val geoZonesSnap = db.collection("geoZones").get().await()

            val levels = levelsSnap.toObjects(CivilizationLevelConfig::class.java)
                .takeIf { it.size == 20 } ?: EconomyConfig.defaultCivilizationLevels
            val geoZones = geoZonesSnap.toObjects(GeoZoneConfig::class.java)
                .takeIf { it.isNotEmpty() } ?: EconomyConfig.defaultGeoZones
            val parcels = parcelsSnap.toObjects(Parcel::class.java).toMutableList()
            val listings = listingsSnap.toObjects(MarketplaceListing::class.java)
            val walletBalances = walletsSnap.documents.associate {
                it.id to (it.getDouble("balanceW") ?: 0.0)
            }.toMutableMap()
            val profilesById = profilesSnap.toObjects(PlayerProfile::class.java).associateBy { it.uid }

            val batch = db.batch()
            val now = FieldValue.serverTimestamp()
            val nowMs = System.currentTimeMillis()
            var actions = 0
            val isIt = language == AppLanguage.ITALIAN
            val allBotProfiles = profilesSnap.toObjects(PlayerProfile::class.java).filter { it.uid.startsWith("bot_") }
            val botIds = allBotProfiles.map { it.uid }.toSet()
            val marketTrend = EconomyConfig.computeMarketEconomicTrend(nowMs, parcels.size, listings.size)
            val touchedParcelIds = mutableSetOf<String>()
            val dirtyBotWallets = mutableSetOf<String>()
            val dirtyBotProfiles = mutableSetOf<String>()
            val parcelUpdates = mutableMapOf<String, MutableMap<String, Any>>()
            val mutableListings = listings.toMutableList()
            val random = kotlin.random.Random(nowMs)
            val perBotCooldownMs = 900_000L // 15 minutes cooldown per individual bot
            val claimIntervalMs = 14_400_000L // Claim passive income after >= 4 hours accrued
            val actedBotsThisTurn = mutableSetOf<String>()

            fun isBotReady(botUid: String): Boolean {
                if (botUid in actedBotsThisTurn) return false
                val updatedAtMs = profilesById[botUid]?.updatedAt?.toDate()?.time ?: 0L
                return (nowMs - updatedAtMs) >= perBotCooldownMs
            }

            // 1. Calm passive income claims: max 3 bots per turn, only parcels uncollected for >= 4 hours
            var claimingBotsCount = 0
            for (bot in allBotProfiles.shuffled(random)) {
                if (claimingBotsCount >= 3) break
                val botParcels = parcels.filter { it.ownerId == bot.uid }
                if (botParcels.isEmpty()) continue
                var botAccrued = 0.0
                val claimedIds = mutableListOf<String>()
                for (parcel in botParcels) {
                    val lastMs = (parcel.lastIncomeCalculatedAt ?: parcel.createdAt)?.toDate()?.time
                        ?: (nowMs - claimIntervalMs)
                    val elapsedMs = (nowMs - lastMs).coerceIn(0L, 720L * 3_600_000L)
                    if (elapsedMs < claimIntervalMs) continue
                    val accrued = (elapsedMs / 3_600_000.0) * parcel.hourlyIncomeW
                    if (accrued >= 0.05) {
                        botAccrued += accrued
                        claimedIds += parcel.parcelId
                    }
                }
                val roundedClaim = round2(botAccrued)
                if (roundedClaim >= 0.05 && claimedIds.isNotEmpty()) {
                    walletBalances[bot.uid] = round2((walletBalances[bot.uid] ?: 0.0) + roundedClaim)
                    dirtyBotWallets += bot.uid
                    claimedIds.forEach { pId ->
                        parcelUpdates.getOrPut(pId) { mutableMapOf() }["lastIncomeCalculatedAt"] = now
                    }
                    batch.set(
                        db.collection("transactions").document(),
                        mapOf(
                            "userId" to bot.uid,
                            "type" to "PASSIVE_INCOME",
                            "amountW" to roundedClaim,
                            "description" to (if (isIt) "Riscossione rendita passiva" else "Passive hourly income claim"),
                            "createdAt" to now
                        )
                    )
                    claimingBotsCount++
                    actions++
                }
            }

            // 2. Acquire at most 1 fresh territory dynamically (55% chance/turn), favoring bots with < 4 lands
            val existingParcelIds = parcels.map { it.parcelId }.toMutableSet()
            if (random.nextDouble() < 0.55) {
                val spot = BotSimulation.findAvailableNewSpot(
                    existingGeoms = parcels.map { it.toGeometry() },
                    claimedSpotIds = existingParcelIds,
                    random = random
                )
                if (spot != null) {
                    val geom = spot.buildGeometry()
                    val areaSqM = round2(GeoMath.computeGeodesicAreaSqMeters(geom))
                    val lvl1 = levels.first()
                    val eval = DynamicGeoPricing.evaluate(
                        geometry = geom,
                        basePricePerKm2W = EconomyConfig.BASE_REFERENCE_PRICE_W,
                        standardAreaSqM = EconomyConfig.DEFAULT_STANDARD_PARCEL_AREA_SQM,
                        placeSignal = spot.toPlaceSignal(),
                        geoZones = geoZones,
                        fallbackLocationName = spot.locationName,
                        baseHourlyIncomeW = lvl1.hourlyIncomeW,
                        marketTrend = marketTrend
                    )
                    val priceW = eval.priceW
                    val estimatedValW = eval.estimatedValueW
                    val lvl1DynamicIncomeW = eval.hourlyIncomeW
                    val buyerBot = allBotProfiles.shuffled(random).firstOrNull { bot ->
                        isBotReady(bot.uid) &&
                            parcels.count { it.ownerId == bot.uid } < 4 &&
                            (walletBalances[bot.uid] ?: 0.0) >= priceW * 1.15
                    }
                    if (buyerBot != null) {
                        walletBalances[buyerBot.uid] = round2((walletBalances[buyerBot.uid] ?: 0.0) - priceW)
                        dirtyBotWallets += buyerBot.uid
                        dirtyBotProfiles += buyerBot.uid
                        actedBotsThisTurn += buyerBot.uid
                        val pId = "bot_p_${spot.spotId}"
                        existingParcelIds += pId
                        touchedParcelIds += pId

                        batch.set(
                            db.collection("parcels").document(pId),
                            mapOf(
                                "ownerId" to buyerBot.uid,
                                "ownerUsername" to buyerBot.username,
                                "northLat" to geom.northLat,
                                "southLat" to geom.southLat,
                                "eastLng" to geom.eastLng,
                                "westLng" to geom.westLng,
                                "areaSqMeters" to areaSqM,
                                "locationName" to spot.locationName,
                                "civilizationLevel" to 1L,
                                "purchasePriceW" to priceW,
                                "currentGameValueW" to estimatedValW,
                                "hourlyIncomeW" to lvl1DynamicIncomeW,
                                "marketplaceStatus" to "NONE",
                                "lastIncomeCalculatedAt" to now,
                                "createdAt" to now,
                                "updatedAt" to now
                            )
                        )
                        batch.set(
                            db.collection("transactions").document(),
                            mapOf(
                                "userId" to buyerBot.uid,
                                "parcelId" to pId,
                                "type" to "PARCEL_PURCHASE",
                                "amountW" to -priceW,
                                "description" to (if (isIt) "Acquisto parcella: ${spot.locationName}" else "Parcel purchase: ${spot.locationName}").take(190),
                                "createdAt" to now
                            )
                        )
                        parcels += Parcel(
                            parcelId = pId,
                            ownerId = buyerBot.uid,
                            ownerUsername = buyerBot.username,
                            northLat = geom.northLat,
                            southLat = geom.southLat,
                            eastLng = geom.eastLng,
                            westLng = geom.westLng,
                            areaSqMeters = areaSqM,
                            locationName = spot.locationName,
                            civilizationLevel = 1L,
                            purchasePriceW = priceW,
                            currentGameValueW = estimatedValW,
                            hourlyIncomeW = lvl1DynamicIncomeW,
                            marketplaceStatus = "NONE"
                        )
                        actions++
                    }
                }
            }

            // 3. Upgrade civilization level on at most 1 parcel by a cooled-down bot (65% chance/turn)
            if (random.nextDouble() < 0.65) {
                val upgradableBotParcels = parcels
                    .filter {
                        it.ownerId in botIds &&
                            isBotReady(it.ownerId) &&
                            !it.listedForSale &&
                            it.parcelId !in touchedParcelIds &&
                            it.civilizationLevel < 12L
                    }
                    .sortedBy { it.civilizationLevel }
                    .take(8)
                    .shuffled(random)
                for (parcel in upgradableBotParcels) {
                    val nextLvl = parcel.civilizationLevel + 1L
                    val curCfg = levels.firstOrNull { it.level == parcel.civilizationLevel } ?: levels.first()
                    val nextCfg = levels.firstOrNull { it.level == nextLvl } ?: continue
                    val botBal = walletBalances[parcel.ownerId] ?: 0.0
                    if (botBal < nextCfg.upgradeCostW * 1.15) continue

                    walletBalances[parcel.ownerId] = round2(botBal - nextCfg.upgradeCostW)
                    dirtyBotWallets += parcel.ownerId
                    dirtyBotProfiles += parcel.ownerId
                    actedBotsThisTurn += parcel.ownerId
                    touchedParcelIds += parcel.parcelId
                    val newValue = maxOf(parcel.currentGameValueW, round2(parcel.purchasePriceW * nextCfg.valueMultiplier))
                    val nextDynamicIncomeW = DynamicGeoPricing.resolveUpgradeIncomeW(
                        geometry = parcel.toGeometry(),
                        areaSqMeters = parcel.areaSqMeters,
                        currentHourlyIncomeW = parcel.hourlyIncomeW,
                        currentLevelBaseIncomeW = curCfg.hourlyIncomeW,
                        nextLevelBaseIncomeW = nextCfg.hourlyIncomeW,
                        geoZones = geoZones,
                        marketTrend = marketTrend
                    )

                    parcelUpdates.getOrPut(parcel.parcelId) { mutableMapOf() }.apply {
                        put("civilizationLevel", nextLvl)
                        put("hourlyIncomeW", nextDynamicIncomeW)
                        put("currentGameValueW", newValue)
                    }
                    batch.set(
                        db.collection("transactions").document(),
                        mapOf(
                            "userId" to parcel.ownerId,
                            "parcelId" to parcel.parcelId,
                            "type" to "UPGRADE_EXPENSE",
                            "amountW" to -round2(nextCfg.upgradeCostW),
                            "description" to "Lv.$nextLvl: ${parcel.locationName}".take(190),
                            "createdAt" to now
                        )
                    )
                    val idx = parcels.indexOfFirst { it.parcelId == parcel.parcelId }
                    if (idx >= 0) {
                        parcels[idx] = parcel.copy(
                            civilizationLevel = nextLvl,
                            hourlyIncomeW = nextDynamicIncomeW,
                            currentGameValueW = newValue
                        )
                    }
                    actions++
                    break
                }
            }

            // 4a. Buy at most 1 fairly-priced human player listing (anti-exploit capped at 1.20x value & <= 2000 W)
            val fairHumanListing = mutableListings.firstOrNull { listing ->
                if (listing.status != "ACTIVE" || listing.sellerId in botIds) return@firstOrNull false
                val targetParcel = parcels.firstOrNull { it.parcelId == listing.parcelId } ?: return@firstOrNull false
                targetParcel.parcelId !in touchedParcelIds &&
                    listing.askingPriceW <= targetParcel.currentGameValueW * 1.20 &&
                    listing.askingPriceW <= 2000.0
            }
            if (fairHumanListing != null) {
                val targetParcel = parcels.first { it.parcelId == fairHumanListing.parcelId }
                val buyerBot = allBotProfiles.shuffled(random).firstOrNull {
                    isBotReady(it.uid) && (walletBalances[it.uid] ?: 0.0) >= fairHumanListing.askingPriceW
                }
                if (buyerBot != null) {
                    val price = round2(fairHumanListing.askingPriceW)
                    walletBalances[buyerBot.uid] = round2((walletBalances[buyerBot.uid] ?: 0.0) - price)
                    dirtyBotWallets += buyerBot.uid
                    dirtyBotProfiles += buyerBot.uid
                    actedBotsThisTurn += buyerBot.uid
                    touchedParcelIds += targetParcel.parcelId

                    val lIdx = mutableListings.indexOfFirst { it.listingId == fairHumanListing.listingId }
                    if (lIdx >= 0) mutableListings[lIdx] = fairHumanListing.copy(status = "SOLD")

                    batch.update(
                        db.collection("listings").document(fairHumanListing.listingId),
                        mapOf("status" to "SOLD", "updatedAt" to now)
                    )
                    parcelUpdates.getOrPut(targetParcel.parcelId) { mutableMapOf() }.apply {
                        put("ownerId", buyerBot.uid)
                        put("ownerUsername", buyerBot.username)
                        put("marketplaceStatus", "NONE")
                        put("purchasePriceW", price)
                        put("lastIncomeCalculatedAt", now)
                    }
                    val pIdx = parcels.indexOfFirst { it.parcelId == targetParcel.parcelId }
                    if (pIdx >= 0) {
                        parcels[pIdx] = targetParcel.copy(
                            ownerId = buyerBot.uid,
                            ownerUsername = buyerBot.username,
                            marketplaceStatus = "NONE",
                            purchasePriceW = price
                        )
                    }
                    batch.update(
                        db.collection("wallets").document(fairHumanListing.sellerId),
                        mapOf(
                            "balanceW" to FieldValue.increment(price),
                            "lastOpListingId" to fairHumanListing.listingId,
                            "updatedAt" to now
                        )
                    )
                    val sellerProfile = profilesById[fairHumanListing.sellerId]
                    batch.update(
                        db.collection("playerProfiles").document(fairHumanListing.sellerId),
                        mapOf(
                            "ownedParcelsCount" to ((sellerProfile?.ownedParcelsCount ?: 1L) - 1L).coerceAtLeast(0L),
                            "totalHourlyIncomeW" to round2(((sellerProfile?.totalHourlyIncomeW ?: 0.0) - targetParcel.hourlyIncomeW).coerceAtLeast(0.0)),
                            "updatedAt" to now
                        )
                    )
                    batch.set(
                        db.collection("transactions").document(),
                        mapOf(
                            "userId" to buyerBot.uid,
                            "parcelId" to targetParcel.parcelId,
                            "relatedListingId" to fairHumanListing.listingId,
                            "type" to "PARCEL_PURCHASE",
                            "amountW" to -price,
                            "description" to (if (isIt) "Acquisto mercato: ${targetParcel.locationName}" else "Marketplace purchase: ${targetParcel.locationName}").take(190),
                            "createdAt" to now
                        )
                    )
                    batch.set(
                        db.collection("transactions").document(),
                        mapOf(
                            "userId" to fairHumanListing.sellerId,
                            "parcelId" to targetParcel.parcelId,
                            "relatedListingId" to fairHumanListing.listingId,
                            "type" to "PARCEL_SALE",
                            "amountW" to price,
                            "description" to (if (isIt) "Vendita mercato: ${targetParcel.locationName}" else "Marketplace sale: ${targetParcel.locationName}").take(190),
                            "createdAt" to now
                        )
                    )
                    batch.set(
                        db.collection("notifications").document(),
                        mapOf(
                            "userId" to fairHumanListing.sellerId,
                            "type" to "SALE_CONFIRMED",
                            "title" to (if (isIt) "Territorio venduto" else "Territory Sold"),
                            "message" to "${targetParcel.locationName} (+${EconomyConfig.formatW(price)}) • ${buyerBot.username}".take(480),
                            "read" to false,
                            "relatedId" to fairHumanListing.listingId,
                            "createdAt" to now,
                            "updatedAt" to now
                        )
                    )
                    actions++
                }
            }

            // 4b. Calm bot-to-bot marketplace trade (max 1 trade with 45% probability when >= 10 active listings exist)
            val botActiveListings = mutableListings.filter { it.status == "ACTIVE" && it.sellerId in botIds }
            if (botActiveListings.size >= 10 && random.nextDouble() < 0.45) {
                val targetListing = botActiveListings.shuffled(random).firstOrNull { l ->
                    val targetParcel = parcels.firstOrNull { it.parcelId == l.parcelId }
                    targetParcel != null && targetParcel.parcelId !in touchedParcelIds
                }
                if (targetListing != null) {
                    val targetParcel = parcels.first { it.parcelId == targetListing.parcelId }
                    val buyerBot = allBotProfiles.shuffled(random).firstOrNull { bot ->
                        bot.uid != targetListing.sellerId &&
                            isBotReady(bot.uid) &&
                            (walletBalances[bot.uid] ?: 0.0) >= targetListing.askingPriceW * 1.15
                    }
                    if (buyerBot != null) {
                        val price = round2(targetListing.askingPriceW)
                        walletBalances[buyerBot.uid] = round2((walletBalances[buyerBot.uid] ?: 0.0) - price)
                        walletBalances[targetListing.sellerId] = round2((walletBalances[targetListing.sellerId] ?: 0.0) + price)
                        dirtyBotWallets += buyerBot.uid
                        dirtyBotWallets += targetListing.sellerId
                        dirtyBotProfiles += buyerBot.uid
                        dirtyBotProfiles += targetListing.sellerId
                        actedBotsThisTurn += buyerBot.uid
                        touchedParcelIds += targetParcel.parcelId

                        val lIdx = mutableListings.indexOfFirst { it.listingId == targetListing.listingId }
                        if (lIdx >= 0) mutableListings[lIdx] = targetListing.copy(status = "SOLD")

                        batch.update(
                            db.collection("listings").document(targetListing.listingId),
                            mapOf("status" to "SOLD", "updatedAt" to now)
                        )
                        parcelUpdates.getOrPut(targetParcel.parcelId) { mutableMapOf() }.apply {
                            put("ownerId", buyerBot.uid)
                            put("ownerUsername", buyerBot.username)
                            put("marketplaceStatus", "NONE")
                            put("purchasePriceW", price)
                            put("lastIncomeCalculatedAt", now)
                        }
                        val pIdx = parcels.indexOfFirst { it.parcelId == targetParcel.parcelId }
                        if (pIdx >= 0) {
                            parcels[pIdx] = targetParcel.copy(
                                ownerId = buyerBot.uid,
                                ownerUsername = buyerBot.username,
                                marketplaceStatus = "NONE",
                                purchasePriceW = price
                            )
                        }
                        batch.set(
                            db.collection("transactions").document(),
                            mapOf(
                                "userId" to buyerBot.uid,
                                "parcelId" to targetParcel.parcelId,
                                "relatedListingId" to targetListing.listingId,
                                "type" to "PARCEL_PURCHASE",
                                "amountW" to -price,
                                "description" to (if (isIt) "Acquisto mercato: ${targetParcel.locationName}" else "Marketplace purchase: ${targetParcel.locationName}").take(190),
                                "createdAt" to now
                            )
                        )
                        batch.set(
                            db.collection("transactions").document(),
                            mapOf(
                                "userId" to targetListing.sellerId,
                                "parcelId" to targetParcel.parcelId,
                                "relatedListingId" to targetListing.listingId,
                                "type" to "PARCEL_SALE",
                                "amountW" to price,
                                "description" to (if (isIt) "Vendita mercato: ${targetParcel.locationName}" else "Marketplace sale: ${targetParcel.locationName}").take(190),
                                "createdAt" to now
                            )
                        )
                        actions++
                    }
                }
            }

            // 5. Keep Marketplace steady without flooding: up to 1-2 new bot listings when active < 15
            var activeBotListingsCount = mutableListings.count { it.status == "ACTIVE" && it.sellerId in botIds }
            val botParcelCounts = parcels.filter { it.ownerId in botIds }.groupingBy { it.ownerId }.eachCount()
            val targetPerTurn = if (activeBotListingsCount < 10) 2 else 1
            val listCandidates = parcels.filter { p ->
                p.ownerId in botIds &&
                    isBotReady(p.ownerId) &&
                    !p.listedForSale &&
                    p.parcelId !in touchedParcelIds &&
                    p.civilizationLevel in 1L..15L &&
                    (activeBotListingsCount < 10 || (botParcelCounts[p.ownerId] ?: 0) >= 2)
            }.shuffled(random)
            var listedNow = 0
            for (candidate in listCandidates) {
                if (listedNow >= targetPerTurn || activeBotListingsCount >= 15) break
                val factor = (0.96 + random.nextDouble(0.0, 0.22)) * marketTrend.combinedFactor
                val askingW = round2(candidate.currentGameValueW * factor).coerceAtLeast(EconomyConfig.MIN_PARCEL_PRICE_W)
                touchedParcelIds += candidate.parcelId
                actedBotsThisTurn += candidate.ownerId
                dirtyBotProfiles += candidate.ownerId
                parcelUpdates.getOrPut(candidate.parcelId) { mutableMapOf() }["marketplaceStatus"] = "LISTED"
                batch.set(
                    db.collection("listings").document(),
                    mapOf(
                        "parcelId" to candidate.parcelId,
                        "sellerId" to candidate.ownerId,
                        "sellerUsername" to candidate.ownerUsername,
                        "locationName" to candidate.locationName,
                        "areaSqMeters" to candidate.areaSqMeters,
                        "civilizationLevel" to candidate.civilizationLevel,
                        "hourlyIncomeW" to candidate.hourlyIncomeW,
                        "askingPriceW" to askingW,
                        "status" to "ACTIVE",
                        "createdAt" to now,
                        "updatedAt" to now
                    )
                )
                activeBotListingsCount++
                listedNow++
                actions++
            }

            // 6. Flush merged per-parcel updates & consolidated per-bot wallet/profile writes (single write per doc)
            parcelUpdates.forEach { (parcelId, updates) ->
                updates["updatedAt"] = now
                batch.update(db.collection("parcels").document(parcelId), updates)
            }
            dirtyBotWallets.forEach { botUid ->
                batch.update(
                    db.collection("wallets").document(botUid),
                    mapOf(
                        "balanceW" to round2((walletBalances[botUid] ?: 0.0).coerceAtLeast(0.0)),
                        "updatedAt" to now
                    )
                )
            }
            dirtyBotProfiles.forEach { botUid ->
                val botParcels = parcels.filter { it.ownerId == botUid }
                batch.update(
                    db.collection("playerProfiles").document(botUid),
                    mapOf(
                        "ownedParcelsCount" to botParcels.size.toLong(),
                        "totalHourlyIncomeW" to round2(botParcels.sumOf { it.hourlyIncomeW }),
                        "updatedAt" to now
                    )
                )
            }

            batch.set(
                db.collection("gameSettings").document("bots_last_tick_ms"),
                mapOf(
                    "key" to "bots_last_tick_ms",
                    "value" to nowMs.toString(),
                    "description" to "Ultimo aggiornamento simulazione giocatori bot",
                    "updatedAt" to now
                )
            )

            batch.commit().await()
            Result.success(actions)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "adminRunBotTurn")
            Result.failure(e)
        }
    }

    suspend fun adminUpdateSetting(key: String, value: String, description: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("gameSettings").document(key).set(
                mapOf(
                    "key" to key,
                    "value" to value,
                    "description" to description,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "gameSettings/$key")
            Result.failure(e)
        }
    }

    suspend fun adminUpdateCivilizationLevel(config: CivilizationLevelConfig): Result<Unit> {
        return try {
            requireUserId()
            db.collection("civilizationLevels").document(config.level.toString()).set(
                mapOf(
                    "level" to config.level,
                    "nameIt" to config.nameIt,
                    "nameEn" to config.nameEn,
                    "colorHex" to config.colorHex,
                    "upgradeCostW" to config.upgradeCostW,
                    "hourlyIncomeW" to config.hourlyIncomeW,
                    "valueMultiplier" to config.valueMultiplier,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "civilizationLevels/${config.level}")
            Result.failure(e)
        }
    }

    suspend fun adminAdjustUserWallet(
        targetUserId: String,
        deltaW: Double,
        reason: String,
        language: AppLanguage
    ): Result<Unit> {
        return try {
            requireUserId()
            if (targetUserId.isBlank() || deltaW == 0.0) {
                return Result.failure(IllegalArgumentException("INVALID_ADJUSTMENT"))
            }
            val cleanReason = reason.trim().ifBlank {
                if (language == AppLanguage.ITALIAN) "Rettifica amministratore" else "Administrator adjustment"
            }.take(190)
            val roundedDelta = round2(deltaW)
            val walletRef = db.collection("wallets").document(targetUserId)
            val txRef = db.collection("transactions").document()
            val notifRef = db.collection("notifications").document()
            val isIt = language == AppLanguage.ITALIAN

            db.runTransaction { tx ->
                val wSnap = tx.get(walletRef)
                if (!wSnap.exists()) throw IllegalStateException("WALLET_NOT_FOUND")
                val curBalance = wSnap.getDouble("balanceW") ?: 0.0
                val nextBalance = round2((curBalance + roundedDelta).coerceAtLeast(0.0))
                val actualDelta = round2(nextBalance - curBalance)
                val now = FieldValue.serverTimestamp()

                tx.update(
                    walletRef,
                    mapOf(
                        "balanceW" to nextBalance,
                        "updatedAt" to now
                    )
                )
                tx.set(
                    txRef,
                    mapOf(
                        "userId" to targetUserId,
                        "type" to "ADMIN_ADJUSTMENT",
                        "amountW" to actualDelta,
                        "description" to cleanReason,
                        "createdAt" to now
                    )
                )
                val prefix = if (actualDelta >= 0) "+" else ""
                tx.set(
                    notifRef,
                    mapOf(
                        "userId" to targetUserId,
                        "type" to "ADMIN_ADJUSTMENT",
                        "title" to (if (isIt) "Aggiornamento Tesoro W" else "Treasury W Update"),
                        "message" to "$prefix${EconomyConfig.formatW(actualDelta)} • $cleanReason".take(480),
                        "read" to false,
                        "createdAt" to now,
                        "updatedAt" to now
                    )
                )
                Unit
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "wallets/$targetUserId/adminAdjust")
            Result.failure(e)
        }
    }

    suspend fun adminUpdateGeoZone(zone: GeoZoneConfig): Result<Unit> {
        return try {
            requireUserId()
            if (zone.zoneId.isBlank()) return Result.failure(IllegalArgumentException("MISSING_ZONE_ID"))
            db.collection("geoZones").document(zone.zoneId).set(
                mapOf(
                    "name" to zone.name.take(120),
                    "sourceAttribution" to zone.sourceAttribution.ifBlank { "OpenStreetMap / Natural Earth" }.take(300),
                    "provisional" to false,
                    "populationWeight" to zone.populationWeight.coerceAtLeast(0.0),
                    "economicWeight" to zone.economicWeight.coerceAtLeast(0.0),
                    "accessibilityWeight" to zone.accessibilityWeight.coerceAtLeast(0.0),
                    "tourismWeight" to zone.tourismWeight.coerceAtLeast(0.0),
                    "infrastructureWeight" to zone.infrastructureWeight.coerceAtLeast(0.0),
                    "terrainWeight" to zone.terrainWeight.coerceAtLeast(0.0),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "geoZones/${zone.zoneId}")
            Result.failure(e)
        }
    }

    // --- ATOMIC GAMEPLAY TRANSACTIONS (Validated by firestore.rules when Cloud Functions are undeployed) ---

    private fun round2(value: Double): Double = kotlin.math.round(value * 100.0) / 100.0

    suspend fun purchaseParcelDirect(
        geometry: ParcelGeometry,
        locationName: String,
        basePriceW: Double,
        standardAreaSqM: Double,
        geoMultiplier: Double = 1.0,
        level1IncomeW: Double,
        language: AppLanguage,
        placeSignal: OsmPlaceSignal? = null,
        geoZones: List<GeoZoneConfig> = EconomyConfig.defaultGeoZones
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Unauthenticated"))
        val areaSqM = round2(GeoMath.computeGeodesicAreaSqMeters(geometry))
        if (areaSqM < EconomyConfig.MIN_PARCEL_AREA_SQM || areaSqM > EconomyConfig.MAX_PARCEL_AREA_SQM) {
            return Result.failure(IllegalArgumentException("INVALID_AREA"))
        }
        val valuation = DynamicGeoPricing.evaluate(
            geometry = geometry,
            basePricePerKm2W = basePriceW,
            standardAreaSqM = standardAreaSqM,
            placeSignal = placeSignal,
            geoZones = geoZones,
            fallbackLocationName = locationName,
            baseHourlyIncomeW = level1IncomeW,
            marketTrend = EconomyConfig.computeMarketEconomicTrend(System.currentTimeMillis())
        )
        val priceW = if (placeSignal != null) {
            valuation.priceW
        } else {
            round2(EconomyConfig.estimateParcelPriceW(areaSqM, basePriceW, standardAreaSqM, maxOf(valuation.multiplier, geoMultiplier)))
                .coerceAtLeast(EconomyConfig.MIN_PARCEL_PRICE_W)
        }
        val estimatedValueW = valuation.estimatedValueW
        val initialHourlyIncomeW = valuation.hourlyIncomeW

        return try {
            val existingSnap = db.collection("parcels")
                .whereLessThan("southLat", geometry.northLat)
                .get()
                .await()
            val existingParcels = existingSnap.toObjects(Parcel::class.java)
            if (existingParcels.any { GeoMath.overlaps(geometry, it.toGeometry()) }) {
                return Result.failure(IllegalStateException("OVERLAP"))
            }

            val parcelRef = db.collection("parcels").document()
            val walletRef = db.collection("wallets").document(uid)
            val profileRef = db.collection("playerProfiles").document(uid)
            val userRef = db.collection("users").document(uid)
            val txRef = db.collection("transactions").document()
            val notifRef = db.collection("notifications").document()
            val cleanLocation = locationName.trim().ifBlank { "Terra" }.take(100)
            val isIt = language == AppLanguage.ITALIAN

            db.runTransaction { tx ->
                val walletSnap = tx.get(walletRef)
                val profileSnap = tx.get(profileRef)
                val userSnap = tx.get(userRef)
                if (!walletSnap.exists() || !profileSnap.exists()) {
                    throw IllegalStateException("WALLET_NOT_FOUND")
                }
                val balance = walletSnap.getDouble("balanceW") ?: 0.0
                if (balance < priceW) throw IllegalStateException("INSUFFICIENT_FUNDS")
                val username = userSnap.getString("username")?.takeIf { it.isNotBlank() }?.take(40) ?: "Player"
                val curCount = profileSnap.getLong("ownedParcelsCount") ?: 0L
                val curIncome = profileSnap.getDouble("totalHourlyIncomeW") ?: 0.0
                val now = FieldValue.serverTimestamp()

                tx.update(
                    walletRef,
                    mapOf(
                        "balanceW" to round2(balance - priceW),
                        "updatedAt" to now
                    )
                )
                tx.set(
                    parcelRef,
                    mapOf(
                        "ownerId" to uid,
                        "ownerUsername" to username,
                        "northLat" to geometry.northLat,
                        "southLat" to geometry.southLat,
                        "eastLng" to geometry.eastLng,
                        "westLng" to geometry.westLng,
                        "areaSqMeters" to areaSqM,
                        "locationName" to cleanLocation,
                        "civilizationLevel" to 1L,
                        "purchasePriceW" to priceW,
                        "currentGameValueW" to estimatedValueW,
                        "hourlyIncomeW" to initialHourlyIncomeW,
                        "marketplaceStatus" to "NONE",
                        "lastIncomeCalculatedAt" to now,
                        "createdAt" to now,
                        "updatedAt" to now
                    )
                )
                tx.update(
                    profileRef,
                    mapOf(
                        "ownedParcelsCount" to (curCount + 1L),
                        "totalHourlyIncomeW" to round2(curIncome + initialHourlyIncomeW),
                        "updatedAt" to now
                    )
                )
                tx.set(
                    txRef,
                    mapOf(
                        "userId" to uid,
                        "parcelId" to parcelRef.id,
                        "type" to "PARCEL_PURCHASE",
                        "amountW" to -priceW,
                        "description" to (if (isIt) "Acquisto parcella: $cleanLocation" else "Parcel purchase: $cleanLocation").take(190),
                        "createdAt" to now
                    )
                )
                tx.set(
                    notifRef,
                    mapOf(
                        "userId" to uid,
                        "type" to "PURCHASE_CONFIRMED",
                        "title" to (if (isIt) "Parcella acquisita" else "Parcel Acquired"),
                        "message" to "$cleanLocation (-${EconomyConfig.formatW(priceW)})",
                        "read" to false,
                        "relatedId" to parcelRef.id,
                        "createdAt" to now,
                        "updatedAt" to now
                    )
                )
                parcelRef.id
            }.await()
            Result.success(parcelRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "parcels/purchase")
            Result.failure(e)
        }
    }

    suspend fun upgradeParcelDirect(
        parcelId: String,
        levels: List<CivilizationLevelConfig>,
        language: AppLanguage,
        geoZones: List<GeoZoneConfig> = EconomyConfig.defaultGeoZones,
        standardAreaSqM: Double = EconomyConfig.DEFAULT_STANDARD_PARCEL_AREA_SQM
    ): Result<Int> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Unauthenticated"))
        if (parcelId.isBlank()) return Result.failure(IllegalArgumentException("MISSING_PARCEL_ID"))
        return try {
            val parcelRef = db.collection("parcels").document(parcelId)
            val walletRef = db.collection("wallets").document(uid)
            val profileRef = db.collection("playerProfiles").document(uid)
            val txRef = db.collection("transactions").document()
            val notifRef = db.collection("notifications").document()
            val isIt = language == AppLanguage.ITALIAN

            val nextLvl = db.runTransaction { tx ->
                val pSnap = tx.get(parcelRef)
                val wSnap = tx.get(walletRef)
                val prSnap = tx.get(profileRef)
                if (!pSnap.exists()) throw IllegalStateException("PARCEL_NOT_FOUND")
                if (!wSnap.exists() || !prSnap.exists()) throw IllegalStateException("WALLET_NOT_FOUND")
                val ownerId = pSnap.getString("ownerId").orEmpty()
                if (ownerId != uid) throw IllegalStateException("NOT_OWNER")
                val curLevel = pSnap.getLong("civilizationLevel") ?: 1L
                if (curLevel >= 20L) throw IllegalStateException("MAX_LEVEL")

                val targetLevel = curLevel + 1L
                val curCfg = levels.firstOrNull { it.level == curLevel }
                    ?: EconomyConfig.defaultCivilizationLevels.firstOrNull { it.level == curLevel }
                    ?: EconomyConfig.defaultCivilizationLevels.first()
                val nextCfg = levels.firstOrNull { it.level == targetLevel }
                    ?: EconomyConfig.defaultCivilizationLevels.first { it.level == targetLevel }
                val costW = nextCfg.upgradeCostW
                val balance = wSnap.getDouble("balanceW") ?: 0.0
                if (balance < costW) throw IllegalStateException("INSUFFICIENT_FUNDS")

                val geom = ParcelGeometry(
                    northLat = pSnap.getDouble("northLat") ?: 0.0,
                    southLat = pSnap.getDouble("southLat") ?: 0.0,
                    eastLng = pSnap.getDouble("eastLng") ?: 0.0,
                    westLng = pSnap.getDouble("westLng") ?: 0.0
                )
                val areaSqM = pSnap.getDouble("areaSqMeters") ?: GeoMath.computeGeodesicAreaSqMeters(geom)
                val curParcelIncome = pSnap.getDouble("hourlyIncomeW") ?: 0.0
                val curPurchasePrice = pSnap.getDouble("purchasePriceW") ?: 200.0
                val curGameValue = pSnap.getDouble("currentGameValueW") ?: curPurchasePrice
                val locationName = pSnap.getString("locationName") ?: "Terra"
                val curTotalIncome = prSnap.getDouble("totalHourlyIncomeW") ?: 0.0
                val nextDynamicIncomeW = DynamicGeoPricing.resolveUpgradeIncomeW(
                    geometry = geom,
                    areaSqMeters = areaSqM,
                    currentHourlyIncomeW = curParcelIncome,
                    currentLevelBaseIncomeW = curCfg.hourlyIncomeW,
                    nextLevelBaseIncomeW = nextCfg.hourlyIncomeW,
                    geoZones = geoZones,
                    standardAreaSqM = standardAreaSqM,
                    marketTrend = EconomyConfig.computeMarketEconomicTrend(System.currentTimeMillis())
                )
                val incomeDelta = nextDynamicIncomeW - curParcelIncome
                val newValue = maxOf(curGameValue, round2(curPurchasePrice * nextCfg.valueMultiplier))
                val now = FieldValue.serverTimestamp()

                tx.update(
                    walletRef,
                    mapOf(
                        "balanceW" to round2(balance - costW),
                        "updatedAt" to now
                    )
                )
                tx.update(
                    parcelRef,
                    mapOf(
                        "civilizationLevel" to targetLevel,
                        "hourlyIncomeW" to nextDynamicIncomeW,
                        "currentGameValueW" to newValue,
                        "updatedAt" to now
                    )
                )
                tx.update(
                    profileRef,
                    mapOf(
                        "totalHourlyIncomeW" to round2((curTotalIncome + incomeDelta).coerceAtLeast(0.0)),
                        "updatedAt" to now
                    )
                )
                tx.set(
                    txRef,
                    mapOf(
                        "userId" to uid,
                        "parcelId" to parcelId,
                        "type" to "UPGRADE_EXPENSE",
                        "amountW" to -costW,
                        "description" to "Lv.$targetLevel: $locationName".take(190),
                        "createdAt" to now
                    )
                )
                tx.set(
                    notifRef,
                    mapOf(
                        "userId" to uid,
                        "type" to "UPGRADE_COMPLETED",
                        "title" to (if (isIt) "Civiltà Livello $targetLevel" else "Civilization Level $targetLevel"),
                        "message" to "$locationName (-${EconomyConfig.formatW(costW)})",
                        "read" to false,
                        "relatedId" to parcelId,
                        "createdAt" to now,
                        "updatedAt" to now
                    )
                )
                targetLevel.toInt()
            }.await()
            Result.success(nextLvl)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "parcels/$parcelId")
            Result.failure(e)
        }
    }

    suspend fun claimPassiveIncomeDirect(language: AppLanguage): Result<Double> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Unauthenticated"))
        return try {
            val parcelsSnap = db.collection("parcels").whereEqualTo("ownerId", uid).get().await()
            if (parcelsSnap.isEmpty) {
                return Result.failure(IllegalStateException("NOTHING_TO_CLAIM"))
            }
            val walletRef = db.collection("wallets").document(uid)
            val txRef = db.collection("transactions").document()
            val notifRef = db.collection("notifications").document()
            val nowMs = System.currentTimeMillis()
            val isIt = language == AppLanguage.ITALIAN

            val claimed = db.runTransaction { tx ->
                val wSnap = tx.get(walletRef)
                if (!wSnap.exists()) throw IllegalStateException("WALLET_NOT_FOUND")
                val parcelSnaps = parcelsSnap.documents.map { doc -> tx.get(doc.reference) }
                var totalAccrued = 0.0
                val refsToUpdate = mutableListOf<com.google.firebase.firestore.DocumentReference>()

                parcelSnaps.forEach { snap ->
                    if (snap.exists() && snap.getString("ownerId") == uid) {
                        val lastTs = snap.getTimestamp("lastIncomeCalculatedAt")
                            ?: snap.getTimestamp("createdAt")
                            ?: Timestamp.now()
                        val elapsedMs = (nowMs - lastTs.toDate().time).coerceIn(0L, 720L * 3_600_000L)
                        val hourly = snap.getDouble("hourlyIncomeW") ?: 0.0
                        val accrued = (elapsedMs / 3_600_000.0) * hourly
                        if (accrued >= 0.01) {
                            totalAccrued += accrued
                            refsToUpdate.add(snap.reference)
                        }
                    }
                }

                val roundedClaim = round2(totalAccrued)
                if (roundedClaim < 0.01 || refsToUpdate.isEmpty()) {
                    return@runTransaction 0.0
                }
                val balance = wSnap.getDouble("balanceW") ?: 0.0
                val serverNow = FieldValue.serverTimestamp()

                refsToUpdate.forEach { ref ->
                    tx.update(
                        ref,
                        mapOf(
                            "lastIncomeCalculatedAt" to serverNow,
                            "updatedAt" to serverNow
                        )
                    )
                }
                tx.update(
                    walletRef,
                    mapOf(
                        "balanceW" to round2(balance + roundedClaim),
                        "updatedAt" to serverNow
                    )
                )
                tx.set(
                    txRef,
                    mapOf(
                        "userId" to uid,
                        "type" to "PASSIVE_INCOME",
                        "amountW" to roundedClaim,
                        "description" to (if (isIt) "Riscossione rendita passiva" else "Passive hourly income claim"),
                        "createdAt" to serverNow
                    )
                )
                tx.set(
                    notifRef,
                    mapOf(
                        "userId" to uid,
                        "type" to "PASSIVE_INCOME",
                        "title" to (if (isIt) "Rendita accreditata" else "Passive Income Credited"),
                        "message" to "+${EconomyConfig.formatW(roundedClaim)}",
                        "read" to false,
                        "createdAt" to serverNow,
                        "updatedAt" to serverNow
                    )
                )
                roundedClaim
            }.await()

            if (claimed < 0.01) {
                Result.failure(IllegalStateException("NOTHING_TO_CLAIM"))
            } else {
                Result.success(claimed)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "wallets/$uid/claim")
            Result.failure(e)
        }
    }

    suspend fun createListingDirect(parcelId: String, askingPriceW: Double): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Unauthenticated"))
        if (parcelId.isBlank() || askingPriceW <= 0.0) {
            return Result.failure(IllegalArgumentException("INVALID_LISTING"))
        }
        return try {
            val parcelRef = db.collection("parcels").document(parcelId)
            val listingRef = db.collection("listings").document()
            val roundedPrice = round2(askingPriceW)

            db.runTransaction { tx ->
                val pSnap = tx.get(parcelRef)
                if (!pSnap.exists()) throw IllegalStateException("PARCEL_NOT_FOUND")
                if (pSnap.getString("ownerId") != uid) throw IllegalStateException("NOT_OWNER")
                if (pSnap.getString("marketplaceStatus") == "LISTED") throw IllegalStateException("ALREADY_LISTED")
                val now = FieldValue.serverTimestamp()

                tx.update(parcelRef, mapOf("marketplaceStatus" to "LISTED", "updatedAt" to now))
                tx.set(
                    listingRef,
                    mapOf(
                        "parcelId" to parcelId,
                        "sellerId" to uid,
                        "sellerUsername" to (pSnap.getString("ownerUsername") ?: "Player").take(40),
                        "locationName" to (pSnap.getString("locationName") ?: "Terra").take(120),
                        "areaSqMeters" to (pSnap.getDouble("areaSqMeters") ?: 100.0),
                        "civilizationLevel" to (pSnap.getLong("civilizationLevel") ?: 1L),
                        "hourlyIncomeW" to (pSnap.getDouble("hourlyIncomeW") ?: 1.0),
                        "askingPriceW" to roundedPrice,
                        "status" to "ACTIVE",
                        "createdAt" to now,
                        "updatedAt" to now
                    )
                )
                listingRef.id
            }.await()
            Result.success(listingRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "listings/create")
            Result.failure(e)
        }
    }

    suspend fun cancelListingDirect(listingId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Unauthenticated"))
        if (listingId.isBlank()) return Result.failure(IllegalArgumentException("MISSING_LISTING_ID"))
        return try {
            val listingRef = db.collection("listings").document(listingId)
            db.runTransaction { tx ->
                val lSnap = tx.get(listingRef)
                if (!lSnap.exists()) throw IllegalStateException("LISTING_NOT_FOUND")
                if (lSnap.getString("sellerId") != uid) throw IllegalStateException("NOT_SELLER")
                if (lSnap.getString("status") != "ACTIVE") throw IllegalStateException("NOT_ACTIVE")
                val parcelId = lSnap.getString("parcelId").orEmpty()
                val parcelRef = db.collection("parcels").document(parcelId)
                val now = FieldValue.serverTimestamp()

                tx.update(listingRef, mapOf("status" to "CANCELLED", "updatedAt" to now))
                tx.update(parcelRef, mapOf("marketplaceStatus" to "NONE", "updatedAt" to now))
                Unit
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "listings/$listingId")
            Result.failure(e)
        }
    }

    suspend fun submitOfferDirect(
        listingId: String,
        offeredPriceW: Double,
        language: AppLanguage
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Unauthenticated"))
        if (listingId.isBlank() || offeredPriceW <= 0.0) {
            return Result.failure(IllegalArgumentException("INVALID_OFFER"))
        }
        return try {
            val listingRef = db.collection("listings").document(listingId)
            val walletRef = db.collection("wallets").document(uid)
            val userRef = db.collection("users").document(uid)
            val offerRef = db.collection("offers").document()
            val notifRef = db.collection("notifications").document()
            val roundedOffer = round2(offeredPriceW)
            val isIt = language == AppLanguage.ITALIAN

            db.runTransaction { tx ->
                val lSnap = tx.get(listingRef)
                val wSnap = tx.get(walletRef)
                val uSnap = tx.get(userRef)
                if (!lSnap.exists()) throw IllegalStateException("LISTING_NOT_FOUND")
                if (lSnap.getString("status") != "ACTIVE") throw IllegalStateException("LISTING_INACTIVE")
                val sellerId = lSnap.getString("sellerId").orEmpty()
                if (sellerId == uid) throw IllegalStateException("CANNOT_OFFER_OWN")
                val balance = wSnap.getDouble("balanceW") ?: 0.0
                if (!wSnap.exists() || balance < roundedOffer) throw IllegalStateException("INSUFFICIENT_FUNDS")

                val parcelId = lSnap.getString("parcelId").orEmpty()
                val locationName = lSnap.getString("locationName") ?: "Terra"
                val buyerName = uSnap.getString("username")?.takeIf { it.isNotBlank() }?.take(40) ?: "Player"
                val now = FieldValue.serverTimestamp()

                tx.set(
                    offerRef,
                    mapOf(
                        "listingId" to listingId,
                        "parcelId" to parcelId,
                        "sellerId" to sellerId,
                        "buyerId" to uid,
                        "buyerUsername" to buyerName,
                        "offeredPriceW" to roundedOffer,
                        "status" to "PENDING",
                        "createdAt" to now,
                        "updatedAt" to now
                    )
                )
                tx.set(
                    notifRef,
                    mapOf(
                        "userId" to sellerId,
                        "type" to "NEW_OFFER",
                        "title" to (if (isIt) "Nuova offerta ricevuta" else "New Marketplace Offer"),
                        "message" to "$buyerName: ${EconomyConfig.formatW(roundedOffer)} ($locationName)".take(480),
                        "read" to false,
                        "relatedId" to offerRef.id,
                        "createdAt" to now,
                        "updatedAt" to now
                    )
                )
                offerRef.id
            }.await()
            Result.success(offerRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "offers/create")
            Result.failure(e)
        }
    }

    suspend fun respondToOfferDirect(
        offerId: String,
        action: String,
        counterPriceW: Double?,
        language: AppLanguage
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Unauthenticated"))
        if (offerId.isBlank() || action !in listOf("ACCEPT", "REJECT", "COUNTER")) {
            return Result.failure(IllegalArgumentException("INVALID_ACTION"))
        }
        return try {
            val offerRef = db.collection("offers").document(offerId)
            val isIt = language == AppLanguage.ITALIAN

            db.runTransaction { tx ->
                val oSnap = tx.get(offerRef)
                if (!oSnap.exists()) throw IllegalStateException("OFFER_NOT_FOUND")
                val sellerId = oSnap.getString("sellerId").orEmpty()
                val buyerId = oSnap.getString("buyerId").orEmpty()
                val buyerUsername = oSnap.getString("buyerUsername")?.takeIf { it.isNotBlank() }?.take(40) ?: "Player"
                val status = oSnap.getString("status").orEmpty()
                val listingId = oSnap.getString("listingId").orEmpty()
                val parcelId = oSnap.getString("parcelId").orEmpty()
                val offeredPrice = oSnap.getDouble("offeredPriceW") ?: 0.0
                val counterPrice = oSnap.getDouble("counterPriceW")
                val now = FieldValue.serverTimestamp()

                when (action) {
                    "REJECT" -> {
                        if (uid != sellerId && uid != buyerId) throw IllegalStateException("FORBIDDEN")
                        if (status !in listOf("PENDING", "COUNTERED")) throw IllegalStateException("TERMINAL_OFFER")
                        val targetUid = if (uid == sellerId) buyerId else sellerId
                        tx.update(offerRef, mapOf("status" to "REJECTED", "updatedAt" to now))
                        tx.set(
                            db.collection("notifications").document(),
                            mapOf(
                                "userId" to targetUid,
                                "type" to "OFFER_REJECTED",
                                "title" to (if (isIt) "Offerta rifiutata" else "Offer Rejected"),
                                "message" to (if (isIt) "Offerta per parcella $parcelId rifiutata." else "Offer for parcel $parcelId rejected.").take(480),
                                "read" to false,
                                "relatedId" to offerId,
                                "createdAt" to now,
                                "updatedAt" to now
                            )
                        )
                    }
                    "COUNTER" -> {
                        if (uid != sellerId) throw IllegalStateException("NOT_SELLER")
                        if (status != "PENDING") throw IllegalStateException("INVALID_STATE")
                        val cPrice = counterPriceW?.let { round2(it) } ?: 0.0
                        if (cPrice <= 0.0) throw IllegalStateException("INVALID_COUNTER")
                        tx.update(
                            offerRef,
                            mapOf(
                                "status" to "COUNTERED",
                                "counterPriceW" to cPrice,
                                "updatedAt" to now
                            )
                        )
                        tx.set(
                            db.collection("notifications").document(),
                            mapOf(
                                "userId" to buyerId,
                                "type" to "COUNTEROFFER",
                                "title" to (if (isIt) "Controfferta ricevuta" else "Counteroffer Received"),
                                "message" to (if (isIt) "Nuova controfferta: ${EconomyConfig.formatW(cPrice)}" else "New counteroffer: ${EconomyConfig.formatW(cPrice)}"),
                                "read" to false,
                                "relatedId" to offerId,
                                "createdAt" to now,
                                "updatedAt" to now
                            )
                        )
                    }
                    "ACCEPT" -> {
                        val canAccept = (status == "PENDING" && uid == sellerId) ||
                            (status == "COUNTERED" && uid == buyerId)
                        if (!canAccept) throw IllegalStateException("FORBIDDEN_ACCEPT")

                        val agreedPrice = if (status == "COUNTERED") (counterPrice ?: offeredPrice) else offeredPrice
                        val listingRef = db.collection("listings").document(listingId)
                        val parcelRef = db.collection("parcels").document(parcelId)
                        val buyerWalletRef = db.collection("wallets").document(buyerId)
                        val sellerWalletRef = db.collection("wallets").document(sellerId)
                        val buyerProfileRef = db.collection("playerProfiles").document(buyerId)
                        val sellerProfileRef = db.collection("playerProfiles").document(sellerId)

                        // Read ALL docs before any writes
                        val lSnap = tx.get(listingRef)
                        val pSnap = tx.get(parcelRef)
                        val bwSnap = tx.get(buyerWalletRef)
                        val swSnap = tx.get(sellerWalletRef)
                        val bpSnap = tx.get(buyerProfileRef)
                        val spSnap = tx.get(sellerProfileRef)

                        if (!lSnap.exists() || lSnap.getString("status") != "ACTIVE") {
                            throw IllegalStateException("LISTING_INACTIVE")
                        }
                        if (!pSnap.exists() || pSnap.getString("ownerId") != sellerId) {
                            throw IllegalStateException("OWNERSHIP_CHANGED")
                        }
                        val buyerBalance = bwSnap.getDouble("balanceW") ?: 0.0
                        val sellerBalance = swSnap.getDouble("balanceW") ?: 0.0
                        if (buyerBalance < agreedPrice) throw IllegalStateException("BUYER_INSUFFICIENT_FUNDS")

                        val locationName = pSnap.getString("locationName") ?: "Terra"
                        val incomeW = pSnap.getDouble("hourlyIncomeW") ?: 0.0
                        val buyerCount = bpSnap.getLong("ownedParcelsCount") ?: 0L
                        val buyerIncome = bpSnap.getDouble("totalHourlyIncomeW") ?: 0.0
                        val sellerCount = spSnap.getLong("ownedParcelsCount") ?: 0L
                        val sellerIncome = spSnap.getDouble("totalHourlyIncomeW") ?: 0.0

                        tx.update(offerRef, mapOf("status" to "ACCEPTED", "updatedAt" to now))
                        tx.update(listingRef, mapOf("status" to "SOLD", "updatedAt" to now))
                        // Preserve civilizationLevel on ownership transfer!
                        tx.update(
                            parcelRef,
                            mapOf(
                                "ownerId" to buyerId,
                                "ownerUsername" to buyerUsername,
                                "marketplaceStatus" to "NONE",
                                "purchasePriceW" to agreedPrice,
                                "updatedAt" to now
                            )
                        )
                        tx.update(
                            buyerWalletRef,
                            mapOf(
                                "balanceW" to round2(buyerBalance - agreedPrice),
                                "lastOpOfferId" to offerId,
                                "updatedAt" to now
                            )
                        )
                        tx.update(
                            sellerWalletRef,
                            mapOf(
                                "balanceW" to round2(sellerBalance + agreedPrice),
                                "lastOpOfferId" to offerId,
                                "updatedAt" to now
                            )
                        )
                        tx.update(
                            buyerProfileRef,
                            mapOf(
                                "ownedParcelsCount" to (buyerCount + 1L),
                                "totalHourlyIncomeW" to round2(buyerIncome + incomeW),
                                "lastOpOfferId" to offerId,
                                "updatedAt" to now
                            )
                        )
                        tx.update(
                            sellerProfileRef,
                            mapOf(
                                "ownedParcelsCount" to (sellerCount - 1L).coerceAtLeast(0L),
                                "totalHourlyIncomeW" to round2((sellerIncome - incomeW).coerceAtLeast(0.0)),
                                "lastOpOfferId" to offerId,
                                "updatedAt" to now
                            )
                        )
                        tx.set(
                            db.collection("transactions").document(),
                            mapOf(
                                "userId" to buyerId,
                                "parcelId" to parcelId,
                                "relatedOfferId" to offerId,
                                "type" to "PARCEL_PURCHASE",
                                "amountW" to -agreedPrice,
                                "description" to (if (isIt) "Acquisto mercato: $locationName" else "Marketplace purchase: $locationName").take(190),
                                "createdAt" to now
                            )
                        )
                        tx.set(
                            db.collection("transactions").document(),
                            mapOf(
                                "userId" to sellerId,
                                "parcelId" to parcelId,
                                "relatedOfferId" to offerId,
                                "type" to "PARCEL_SALE",
                                "amountW" to agreedPrice,
                                "description" to (if (isIt) "Vendita mercato: $locationName" else "Marketplace sale: $locationName").take(190),
                                "createdAt" to now
                            )
                        )
                        tx.set(
                            db.collection("notifications").document(),
                            mapOf(
                                "userId" to buyerId,
                                "type" to "OFFER_ACCEPTED",
                                "title" to (if (isIt) "Parcella acquistata" else "Parcel Purchased"),
                                "message" to "$locationName (${EconomyConfig.formatW(agreedPrice)})",
                                "read" to false,
                                "relatedId" to offerId,
                                "createdAt" to now,
                                "updatedAt" to now
                            )
                        )
                        tx.set(
                            db.collection("notifications").document(),
                            mapOf(
                                "userId" to sellerId,
                                "type" to "SALE_CONFIRMED",
                                "title" to (if (isIt) "Parcella venduta" else "Parcel Sold"),
                                "message" to "$locationName (+${EconomyConfig.formatW(agreedPrice)})",
                                "read" to false,
                                "relatedId" to offerId,
                                "createdAt" to now,
                                "updatedAt" to now
                            )
                        )
                    }
                }
                Unit
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "offers/$offerId")
            Result.failure(e)
        }
    }

    suspend fun buyListedParcelDirect(
        listingId: String,
        language: AppLanguage
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Unauthenticated"))
        if (listingId.isBlank()) return Result.failure(IllegalArgumentException("MISSING_LISTING_ID"))
        return try {
            val listingRef = db.collection("listings").document(listingId)
            val buyerWalletRef = db.collection("wallets").document(uid)
            val buyerProfileRef = db.collection("playerProfiles").document(uid)
            val buyerUserRef = db.collection("users").document(uid)
            val isIt = language == AppLanguage.ITALIAN

            db.runTransaction { tx ->
                val lSnap = tx.get(listingRef)
                if (!lSnap.exists()) throw IllegalStateException("LISTING_NOT_FOUND")
                if (lSnap.getString("status") != "ACTIVE") throw IllegalStateException("LISTING_INACTIVE")
                val sellerId = lSnap.getString("sellerId").orEmpty()
                if (sellerId == uid) throw IllegalStateException("CANNOT_BUY_OWN")
                val parcelId = lSnap.getString("parcelId").orEmpty()
                val askingPrice = round2(lSnap.getDouble("askingPriceW") ?: 0.0)
                if (askingPrice <= 0.0) throw IllegalStateException("INVALID_PRICE")

                val parcelRef = db.collection("parcels").document(parcelId)
                val sellerWalletRef = db.collection("wallets").document(sellerId)
                val sellerProfileRef = db.collection("playerProfiles").document(sellerId)

                // Read ALL remaining docs before writes (do NOT read sellerWalletRef since wallets/{sellerId} is private)
                val pSnap = tx.get(parcelRef)
                val bwSnap = tx.get(buyerWalletRef)
                val bpSnap = tx.get(buyerProfileRef)
                val spSnap = tx.get(sellerProfileRef)
                val buSnap = tx.get(buyerUserRef)

                if (!pSnap.exists() || pSnap.getString("ownerId") != sellerId || pSnap.getString("marketplaceStatus") != "LISTED") {
                    throw IllegalStateException("PARCEL_UNAVAILABLE")
                }
                val buyerBalance = bwSnap.getDouble("balanceW") ?: 0.0
                if (buyerBalance < askingPrice) throw IllegalStateException("INSUFFICIENT_FUNDS")

                val buyerUsername = buSnap.getString("username")?.takeIf { it.isNotBlank() }?.take(40) ?: "Player"
                val locationName = pSnap.getString("locationName") ?: "Terra"
                val incomeW = pSnap.getDouble("hourlyIncomeW") ?: 0.0
                val buyerCount = bpSnap.getLong("ownedParcelsCount") ?: 0L
                val buyerIncome = bpSnap.getDouble("totalHourlyIncomeW") ?: 0.0
                val sellerCount = spSnap.getLong("ownedParcelsCount") ?: 0L
                val sellerIncome = spSnap.getDouble("totalHourlyIncomeW") ?: 0.0
                val now = FieldValue.serverTimestamp()

                tx.update(listingRef, mapOf("status" to "SOLD", "updatedAt" to now))
                tx.update(
                    parcelRef,
                    mapOf(
                        "ownerId" to uid,
                        "ownerUsername" to buyerUsername,
                        "marketplaceStatus" to "NONE",
                        "purchasePriceW" to askingPrice,
                        "updatedAt" to now
                    )
                )
                tx.update(
                    buyerWalletRef,
                    mapOf(
                        "balanceW" to round2(buyerBalance - askingPrice),
                        "lastOpListingId" to listingId,
                        "updatedAt" to now
                    )
                )
                tx.update(
                    sellerWalletRef,
                    mapOf(
                        "balanceW" to FieldValue.increment(askingPrice),
                        "lastOpListingId" to listingId,
                        "updatedAt" to now
                    )
                )
                tx.update(
                    buyerProfileRef,
                    mapOf(
                        "ownedParcelsCount" to (buyerCount + 1L),
                        "totalHourlyIncomeW" to round2(buyerIncome + incomeW),
                        "lastOpListingId" to listingId,
                        "updatedAt" to now
                    )
                )
                tx.update(
                    sellerProfileRef,
                    mapOf(
                        "ownedParcelsCount" to (sellerCount - 1L).coerceAtLeast(0L),
                        "totalHourlyIncomeW" to round2((sellerIncome - incomeW).coerceAtLeast(0.0)),
                        "lastOpListingId" to listingId,
                        "updatedAt" to now
                    )
                )
                tx.set(
                    db.collection("transactions").document(),
                    mapOf(
                        "userId" to uid,
                        "parcelId" to parcelId,
                        "relatedListingId" to listingId,
                        "type" to "PARCEL_PURCHASE",
                        "amountW" to -askingPrice,
                        "description" to (if (isIt) "Acquisto mercato: $locationName" else "Marketplace purchase: $locationName").take(190),
                        "createdAt" to now
                    )
                )
                tx.set(
                    db.collection("transactions").document(),
                    mapOf(
                        "userId" to sellerId,
                        "parcelId" to parcelId,
                        "relatedListingId" to listingId,
                        "type" to "PARCEL_SALE",
                        "amountW" to askingPrice,
                        "description" to (if (isIt) "Vendita mercato: $locationName" else "Marketplace sale: $locationName").take(190),
                        "createdAt" to now
                    )
                )
                tx.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "userId" to uid,
                        "type" to "PURCHASE_CONFIRMED",
                        "title" to (if (isIt) "Territorio acquistato" else "Territory Purchased"),
                        "message" to "$locationName (-${EconomyConfig.formatW(askingPrice)})".take(480),
                        "read" to false,
                        "relatedId" to listingId,
                        "createdAt" to now,
                        "updatedAt" to now
                    )
                )
                tx.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "userId" to sellerId,
                        "type" to "SALE_CONFIRMED",
                        "title" to (if (isIt) "Territorio venduto" else "Territory Sold"),
                        "message" to "$locationName (+${EconomyConfig.formatW(askingPrice)})".take(480),
                        "read" to false,
                        "relatedId" to listingId,
                        "createdAt" to now,
                        "updatedAt" to now
                    )
                )
                Unit
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "listings/$listingId/buy")
            Result.failure(e)
        }
    }
}
