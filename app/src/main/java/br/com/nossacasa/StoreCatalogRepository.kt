package br.com.nossacasa

import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.Serializable

@Serializable
internal data class StoreProductIdDto(val id: String)

internal class StoreCatalogRepository {
    private val client get() = SupabaseProvider.client

    suspend fun loadActiveGooglePlayProductIds(): Set<String> {
        return client.postgrest["store_products"].select(
            columns = Columns.list("id")
        ) {
            filter {
                eq("store", "google_play")
                eq("active", true)
            }
        }.decodeList<StoreProductIdDto>().map { it.id }.toSet()
    }
}
