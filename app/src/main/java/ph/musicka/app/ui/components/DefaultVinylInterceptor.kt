package ph.musicka.app.ui.components

import coil3.intercept.Interceptor
import coil3.request.ImageResult
import coil3.request.error
import coil3.request.fallback
import coil3.request.placeholder
import ph.musicka.app.R

/**
 * Globally replaces external artwork / video thumbnail URLs (and empty artwork
 * slots) with the local MusickaPH vinyl record drawable so no remote thumbnails
 * are fetched, shown, or flashed while loading across Home, Search, Mini Player,
 * Now Playing, History, Playlists, or Queue.
 *
 * Local drawable/resource requests (app logo, vector icons, and the vinyl
 * drawable itself) pass through untouched.
 */
class DefaultVinylInterceptor : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val raw = chain.request.data.toString()
        val isExternalThumbnail = raw.startsWith("http://", ignoreCase = true) ||
            raw.startsWith("https://", ignoreCase = true)
        val request = if (isExternalThumbnail) {
            chain.request.newBuilder()
                .data(R.drawable.ic_default_vinyl)
                .placeholder(R.drawable.ic_default_vinyl)
                .error(R.drawable.ic_default_vinyl)
                .fallback(R.drawable.ic_default_vinyl)
                .build()
        } else {
            chain.request
        }
        return chain.withRequest(request).proceed()
    }
}
