package org.berrymappemonde.harborspatial.data

import android.content.Context
import java.io.FileNotFoundException

sealed interface BundleLoadResult {
    data class Ok(val data: LoadedBundle) : BundleLoadResult
    data class Failed(val message: String) : BundleLoadResult
}

/** Reads assets/harbor_spatial_bundle.json (copied by scripts/sync_shared.py). Never touches the network. */
object LocalBundleLoader {
    const val ASSET_NAME = "harbor_spatial_bundle.json"

    fun load(context: Context): BundleLoadResult = try {
        val raw = try {
            context.assets.open(ASSET_NAME).bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (e: FileNotFoundException) {
            null
        }
        BundleLoadResult.Ok(BundleParser.parse(raw))
    } catch (e: BundleException) {
        BundleLoadResult.Failed(e.message ?: "Bundle could not be loaded")
    }
}
