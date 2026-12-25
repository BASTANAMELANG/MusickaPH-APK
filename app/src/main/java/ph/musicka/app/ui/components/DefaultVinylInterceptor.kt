package ph.musicka.app.ui.components

import coil3.intercept.Interceptor
import coil3.request.ImageResult
import coil3.request.error
import coil3.request.fallback
import ph.musicka.app.R

/**
 * Allows original song/album cover art to load normally across Home, Search,
 * Playlists, Queue, and Mini Player, while providing the MusickaPH vinyl record
 * drawable strictly as a clean error/fallback image when artwork is missing or
 * fails to load.
 */
class DefaultVinylInterceptor : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val raw = chain.request.data.toString()
        val isExternalThumbnail = raw.startsWith("http://", ignoreCase = true) ||
            raw.startsWith("https://", ignoreCase = true)
        val request = if (isExternalThumbnail) {
            chain.request.newBuilder()
                .error(R.drawable.ic_default_vinyl)
                .fallback(R.drawable.ic_default_vinyl)
                .build()
        } else {
            chain.request
        }
        return chain.withRequest(request).proceed()
    }
}
