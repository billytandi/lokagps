package com.lokagps.app.ui

import android.content.Context
import com.lokagps.app.data.remote.PhotonGeocodingRepository
import com.lokagps.app.data.remote.ValhallaRoutingRepository
import com.lokagps.app.data.repository.FavoritesRepository
import com.lokagps.app.data.repository.GeocodingRepository
import com.lokagps.app.data.repository.RoomFavoritesRepository
import com.lokagps.app.data.repository.RoutingRepository
import com.lokagps.app.ui.ipc.MockControllerConnection

/**
 * Manual dependency container for the UI layer. Repositories own their own threads
 * (Room + OkHttp dispatchers), so the UI only ever calls suspending APIs from viewModelScope.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val routingRepository: RoutingRepository = ValhallaRoutingRepository()
    val geocodingRepository: GeocodingRepository = PhotonGeocodingRepository()
    val favoritesRepository: FavoritesRepository = RoomFavoritesRepository(appContext)
    val mockConnection: MockControllerConnection = MockControllerConnection(appContext)
}
