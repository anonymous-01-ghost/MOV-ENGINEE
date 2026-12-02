package com.vmox.enginee.source

import com.vmox.enginee.model.CatalogItem
import com.vmox.enginee.model.CatalogPage
import com.vmox.enginee.model.CatalogQuery
import com.vmox.enginee.model.MediaDetails

/** Provider adapter for catalog access explicitly permitted by the provider. */
interface MediaSource {
    val id: String
    val displayName: String
    suspend fun search(query: CatalogQuery): CatalogPage
    suspend fun getDetails(item: CatalogItem): MediaDetails?
}
