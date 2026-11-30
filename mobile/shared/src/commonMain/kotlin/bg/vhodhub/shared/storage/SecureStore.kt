package bg.vhodhub.shared.storage

import bg.vhodhub.shared.api.TokenPair
import com.liftric.kvault.KVault
import kotlinx.serialization.json.Json

/** Keychain (iOS) / encrypted prefs (Android). Nothing sensitive may be stored anywhere else. */
interface SecureStore {
    fun get(key: String): String?
    fun put(key: String, value: String)
    fun remove(key: String)
}

/** Verify the KVault call names against the pinned version (they are stable since 1.x). */
class KVaultSecureStore(private val vault: KVault) : SecureStore {
    override fun get(key: String): String? = vault.string(forKey = key)
    override fun put(key: String, value: String) { vault.set(key, value) }
    override fun remove(key: String) { vault.deleteObject(forKey = key) }
}

class TokenStore(private val store: SecureStore, private val json: Json) {
    fun load(): TokenPair? = store.get(K_TOKENS)?.let { runCatching { json.decodeFromString(TokenPair.serializer(), it) }.getOrNull() }
    fun save(p: TokenPair) = store.put(K_TOKENS, json.encodeToString(TokenPair.serializer(), p))

    /** Last selected membership, restored on next launch. Cleared on sign-out so another user never inherits it. */
    var activeMembershipId: String?
        get() = store.get(K_CTX)
        set(v) { if (v == null) store.remove(K_CTX) else store.put(K_CTX, v) }

    fun clear() { store.remove(K_TOKENS); store.remove(K_CTX) }

    private companion object { const val K_TOKENS = "tokens"; const val K_CTX = "active_membership" }
}
