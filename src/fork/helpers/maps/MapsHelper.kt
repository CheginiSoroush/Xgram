package com.xgram.helpers.maps

import com.xgram.XgConfig
import org.telegram.messenger.IMapsProvider
import org.telegram.messenger.MessagesController

object MapsHelper {
    // xgram: probe osmdroid presence at runtime so trimming it degrades to Google Maps without crashing
    @JvmField
    val hasOsmdroid: Boolean = try {
        val loader = MapsHelper::class.java.classLoader
        // xgram: microG ships its own org.osmdroid.views.MapView in a system jar - only trust ours, and don't initialize it
        Class.forName("org.osmdroid.views.MapView", false, loader).classLoader === loader
    } catch (e: Throwable) {
        false
    }

    @JvmStatic
    fun newOsmdroidProvider(): IMapsProvider =
        Class.forName("com.xgram.helpers.maps.osm.OsmdroidMapsProvider")
            .getDeclaredConstructor()
            .newInstance() as IMapsProvider

    @JvmStatic
    fun isHybridAvailable(): Boolean = XgConfig.MAP_PROVIDER.value != XgConfig.MapProviderItem.OSM_LITE

    @JvmStatic
    fun overrideMapProvider(stock: Int): Int = when (XgConfig.MAP_PREVIEW_PROVIDER.value) {
        XgConfig.MapPreviewProviderItem.DEFAULT -> stock
        XgConfig.MapPreviewProviderItem.TELEGRAM -> 2
        // xgram: 101 disambiguates manual Google override from server-pushed Google in syncMapProvider
        XgConfig.MapPreviewProviderItem.GOOGLE -> 101
        XgConfig.MapPreviewProviderItem.DISABLED -> -1
        else -> stock
    }

    fun syncMapProvider(messagesController: MessagesController) {
        messagesController.mapProvider = overrideMapProvider(messagesController.mainSettings.getInt("mapProvider", 0));
        if (messagesController.mapProvider == 101) {
            messagesController.mapKey = "AIzaSyA81BteNJiB2NZoAJzDV4A-dR4tAqWsYuU" // xgram google maps api key
        }
    }
}
