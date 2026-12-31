package com.xgram.ui.settings

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import com.xgram.XgConfig
import com.xgram.SearchRegistry
import com.xgram.helpers.XgUtils
import com.xgram.helpers.pillstack.WeatherLocationHelper
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ImageLocation
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.messenger.WebFile
import org.telegram.tlgen.*
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BackupImageView
import org.telegram.ui.Components.ChatAttachAlertLocationLayout
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.LocationActivity

// xgram: where the weather pill reads from -- the device position or a fixed point picked on the map, which needs no location permission (ported from exteraless)
class WeatherLocationActivity : SettingsPageActivity() {

    private var previewContainer: FrameLayout? = null
    private var previewImage: BackupImageView? = null
    private var previewKey: String? = null

    override fun createView(context: Context): View {
        // views cached off the previous tree do not survive a theme/locale rebuild
        previewContainer = null
        previewImage = null
        previewKey = null
        return super.createView(context)
    }

    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgWeatherLocation)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        val useCurrent = WeatherLocationHelper.useCurrentLocation()
        items.add(UItem.asHeader(LocaleController.getString(R.string.XgWeatherLocation)))
        items.add(
            UItem.asRadio(ROW_USE_CURRENT, LocaleController.getString(R.string.XgWeatherUseCurrentLocation))
                .also { it.checked = useCurrent }
        )
        items.add(
            UItem.asRadio(ROW_SELECT_ON_MAP, LocaleController.getString(R.string.XgWeatherSelectOnMap), WeatherLocationHelper.label())
                .also { it.checked = !useCurrent && WeatherLocationHelper.hasPoint() }
        )
        if (!useCurrent && WeatherLocationHelper.hasPoint()) {
            items.add(UItem.asCustom(mapPreview(context ?: return)))
        }
        items.add(UItem.asShadow(LocaleController.getString(R.string.XgWeatherLocationInfo)))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        when (item.id) {
            ROW_USE_CURRENT -> {
                XgConfig.WEATHER_USE_CURRENT_LOCATION.value = true
                listView?.adapter?.update(true)
            }

            ROW_SELECT_ON_MAP -> openMapPicker()
        }
    }

    override fun onResume() {
        super.onResume()
        listView?.adapter?.update(true)
    }

    private fun openMapPicker() {
        val fragment = LocationActivity(ChatAttachAlertLocationLayout.LOCATION_TYPE_BIZ)
        if (WeatherLocationHelper.hasPoint()) {
            val initial = TLGen_ChannelLocation_channelLocation()
            val point = TLGen_GeoPoint_geoPoint()
            point.lat = WeatherLocationHelper.latitude()
            point._long = WeatherLocationHelper.longitude()
            initial.geo_point = point
            initial.address = WeatherLocationHelper.address()
            fragment.setInitialLocation(initial)
        }
        fragment.setDelegate { location, _, _, _, _ ->
            val geo = location?.geo ?: return@setDelegate
            val address = fragment.addressName?.takeIf { it.isNotEmpty() }
                ?: (location as? TLRPC.TL_messageMediaVenue)?.address
            WeatherLocationHelper.setPoint(geo.lat, geo._long, address)
            XgConfig.WEATHER_USE_CURRENT_LOCATION.value = false
            listView?.adapter?.update(true)
        }
        presentFragment(fragment)
    }

    // xgram: static map preview from the server, the same trick stock uses for story weather stickers
    @SuppressLint("ViewConstructor")
    private fun mapPreview(context: Context): View {
        // one instance per fragment: building the layout (and re-requesting the server image)
        // inside fillItems re-fired on every adapter update
        val key = "${WeatherLocationHelper.latitude()},${WeatherLocationHelper.longitude()}"
        val container = previewContainer
        val image = previewImage
        if (container != null && image != null) {
            if (previewKey != key) {
                previewKey = key
                requestMapImage(image)
            }
            return container
        }

        val built = FrameLayout(context)
        built.setPadding(AndroidUtilities.dp(16f), AndroidUtilities.dp(8f), AndroidUtilities.dp(16f), AndroidUtilities.dp(8f))

        val card = FrameLayout(context)
        card.clipToOutline = true
        card.background = Theme.createRoundRectDrawable(AndroidUtilities.dp(12f), Theme.getColor(Theme.key_windowBackgroundGray, resourceProvider))

        val builtImage = BackupImageView(context)
        card.addView(builtImage, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT.toFloat()))

        val marker = ImageView(context)
        marker.setImageResource(R.drawable.msg_location)
        card.addView(marker, LayoutHelper.createFrame(24f, 24f, Gravity.CENTER))
        built.addView(card, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, PREVIEW_HEIGHT_DP.toFloat()))
        built.setOnClickListener { openMapPicker() }

        previewContainer = built
        previewImage = builtImage
        previewKey = key
        requestMapImage(builtImage)
        return built
    }

    private fun requestMapImage(image: BackupImageView) {
        val widthDp = (AndroidUtilities.displaySize.x / AndroidUtilities.density).toInt() - 32
        val scale = minOf(2, kotlin.math.ceil(AndroidUtilities.density.toDouble()).toInt())
        runCatching {
            val file = WebFile.createWithGeoPoint(
                WeatherLocationHelper.latitude(), WeatherLocationHelper.longitude(), 0L,
                widthDp * scale, PREVIEW_HEIGHT_DP * scale, 15, scale
            )
            image.setImage(ImageLocation.getForWebFile(file), widthDp.toString() + "_" + PREVIEW_HEIGHT_DP, null, 0, null)
        }
    }

    companion object {
        private const val PREVIEW_HEIGHT_DP = 160

        private val ROW_USE_CURRENT = XgUtils.generateId()
        private val ROW_SELECT_ON_MAP = XgUtils.generateId()

        @JvmField
        val PAGE = SearchRegistry.Page(
            slug = "weather-location",
            titleRes = R.string.XgWeatherLocation,
            iconRes = R.drawable.xgram_cloud,
            factory = ::WeatherLocationActivity,
            entries = listOf(
                SearchRegistry.Entry("weather-use-current-location", R.string.XgWeatherUseCurrentLocation, ROW_USE_CURRENT),
                SearchRegistry.Entry("weather-select-on-map", R.string.XgWeatherSelectOnMap, ROW_SELECT_ON_MAP),
            ),
        )
    }
}
