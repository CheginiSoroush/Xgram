@file:Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")

package com.xgram.helpers.icons

import android.content.res.AssetFileDescriptor
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.content.res.Resources
import android.content.res.TypedArray
import android.content.res.XmlResourceParser
import android.graphics.Movie
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.util.AttributeSet
import android.util.DisplayMetrics
import android.util.TypedValue
import java.io.InputStream
import org.telegram.messenger.FileLog

class IconsResources(private val resources: Resources) : Resources(resources.assets, resources.displayMetrics, resources.configuration) {
    fun wrapsResources(resources: Resources): Boolean {
        return this.resources === resources
    }

    override fun getAnimation(id: Int): XmlResourceParser = resources.getAnimation(id)
    override fun getBoolean(id: Int): Boolean = resources.getBoolean(id)
    override fun getColor(id: Int): Int = resources.getColor(id)
    override fun getColor(id: Int, theme: Theme?): Int = resources.getColor(id, theme)
    override fun getColorStateList(id: Int): ColorStateList = resources.getColorStateList(id)
    override fun getColorStateList(id: Int, theme: Theme?): ColorStateList = resources.getColorStateList(id, theme)
    override fun getConfiguration(): Configuration = resources.configuration
    override fun getDimension(id: Int): Float = resources.getDimension(id)
    override fun getDimensionPixelOffset(id: Int): Int = resources.getDimensionPixelOffset(id)
    override fun getDimensionPixelSize(id: Int): Int = resources.getDimensionPixelSize(id)
    override fun getDisplayMetrics(): DisplayMetrics = resources.displayMetrics

    override fun getDrawable(id: Int): Drawable = getDrawableForDensity(id, 0, null)
        ?: throw Resources.NotFoundException("xg icons: drawable 0x" + Integer.toHexString(id))

    override fun getDrawable(id: Int, theme: Theme?): Drawable = getDrawableForDensity(id, 0, theme)
        ?: throw Resources.NotFoundException("xg icons: drawable 0x" + Integer.toHexString(id))

    override fun getDrawableForDensity(id: Int, density: Int): Drawable? = getDrawableForDensity(id, density, null)
    override fun getDrawableForDensity(id: Int, density: Int, theme: Theme?): Drawable? {
        for (pack in IconPackHelper.getActivePacks()) {
            pack.loadDrawable(resources, id, density, theme)?.let { return it }
        }
        return try {
            resources.getDrawableForDensity(id, density, theme)
        } catch (e: Resources.NotFoundException) {
            // xgram: the host (e.g. MiuiResources on Xiaomi) can throw NotFound for a value our own
            // plain impl on the same AssetManager still resolves — retry there before giving up
            FileLog.e("xg icons: host drawable lookup failed for 0x" + Integer.toHexString(id), e)
            try { super.getDrawableForDensity(id, density, theme) } catch (e2: Resources.NotFoundException) { null }
        }
    }
    override fun getFloat(id: Int): Float = resources.getFloat(id)
    override fun getFont(id: Int): Typeface = resources.getFont(id)
    override fun getFraction(id: Int, base: Int, pbase: Int): Float = resources.getFraction(id, base, pbase)
    override fun getIdentifier(name: String?, defType: String?, defPackage: String?): Int = resources.getIdentifier(name, defType, defPackage)
    override fun getIntArray(id: Int): IntArray = resources.getIntArray(id)
    override fun getInteger(id: Int): Int = resources.getInteger(id)
    override fun getLayout(id: Int): XmlResourceParser = resources.getLayout(id)
    override fun getMovie(id: Int): Movie? = resources.getMovie(id)
    override fun getQuantityString(id: Int, quantity: Int): String = resources.getQuantityString(id, quantity)
    override fun getQuantityString(id: Int, quantity: Int, vararg formatArgs: Any): String = resources.getQuantityString(id, quantity, *formatArgs)
    override fun getQuantityText(id: Int, quantity: Int): CharSequence = resources.getQuantityText(id, quantity)
    override fun getResourceEntryName(resid: Int): String = resources.getResourceEntryName(resid)
    override fun getResourceName(resid: Int): String = resources.getResourceName(resid)
    override fun getResourcePackageName(resid: Int): String = resources.getResourcePackageName(resid)
    override fun getResourceTypeName(resid: Int): String = resources.getResourceTypeName(resid)
    // xgram: string lookups never kill the caller — the host Resources (MiuiResources on Xiaomi,
    // or the stripped fork table where upstream string values live only in the language pack) can
    // throw NotFound for an id the plain impl or the pack still knows; retry the plain impl once,
    // then degrade to the entry name so one bad lookup can't take down a UI interaction
    private fun plainString(id: Int): String = try {
        super.getString(id)
    } catch (e: Resources.NotFoundException) {
        FileLog.e("xg icons: plain impl lookup failed for string 0x" + Integer.toHexString(id), e)
        entryName(id)
    }

    private fun entryName(id: Int): String = try {
        resources.getResourceEntryName(id) ?: ""
    } catch (t: Throwable) {
        ""
    }

    override fun getString(id: Int): String = try {
        resources.getString(id)
    } catch (e: Resources.NotFoundException) {
        FileLog.e("xg icons: host string lookup failed for 0x" + Integer.toHexString(id), e)
        plainString(id)
    }
    override fun getString(id: Int, vararg formatArgs: Any): String = try {
        resources.getString(id, *formatArgs)
    } catch (e: Resources.NotFoundException) {
        FileLog.e("xg icons: host string lookup failed for 0x" + Integer.toHexString(id), e)
        try { super.getString(id, *formatArgs) } catch (e2: Resources.NotFoundException) { entryName(id) }
    }
    override fun getStringArray(id: Int): Array<String> = try {
        resources.getStringArray(id)
    } catch (e: Resources.NotFoundException) {
        FileLog.e("xg icons: host string-array lookup failed for 0x" + Integer.toHexString(id), e)
        try { super.getStringArray(id) } catch (e2: Resources.NotFoundException) { emptyArray() }
    }
    override fun getText(id: Int): CharSequence = try {
        resources.getText(id)
    } catch (e: Resources.NotFoundException) {
        FileLog.e("xg icons: host text lookup failed for 0x" + Integer.toHexString(id), e)
        try { super.getText(id) } catch (e2: Resources.NotFoundException) { entryName(id) }
    }
    override fun getText(id: Int, def: CharSequence?): CharSequence = try {
        resources.getText(id, def)
    } catch (e: Resources.NotFoundException) {
        def ?: entryName(id)
    }
    override fun getQuantityString(id: Int, quantity: Int): String = try {
        resources.getQuantityString(id, quantity)
    } catch (e: Resources.NotFoundException) {
        FileLog.e("xg icons: host plural lookup failed for 0x" + Integer.toHexString(id), e)
        try { super.getQuantityString(id, quantity) } catch (e2: Resources.NotFoundException) { entryName(id) }
    }
    override fun getQuantityString(id: Int, quantity: Int, vararg formatArgs: Any): String = try {
        resources.getQuantityString(id, quantity, *formatArgs)
    } catch (e: Resources.NotFoundException) {
        FileLog.e("xg icons: host plural lookup failed for 0x" + Integer.toHexString(id), e)
        try { super.getQuantityString(id, quantity, *formatArgs) } catch (e2: Resources.NotFoundException) { entryName(id) }
    }
    override fun getQuantityText(id: Int, quantity: Int): CharSequence = try {
        resources.getQuantityText(id, quantity)
    } catch (e: Resources.NotFoundException) {
        FileLog.e("xg icons: host plural-text lookup failed for 0x" + Integer.toHexString(id), e)
        try { super.getQuantityText(id, quantity) } catch (e2: Resources.NotFoundException) { entryName(id) }
    }
    override fun getTextArray(id: Int): Array<CharSequence> = try {
        resources.getTextArray(id)
    } catch (e: Resources.NotFoundException) {
        try { super.getTextArray(id) } catch (e2: Resources.NotFoundException) { emptyArray() }
    }
    override fun getValue(id: Int, outValue: TypedValue, resolveRefs: Boolean) = resources.getValue(id, outValue, resolveRefs)
    override fun getValue(name: String?, outValue: TypedValue, resolveRefs: Boolean) = resources.getValue(name, outValue, resolveRefs)
    override fun getValueForDensity(id: Int, density: Int, outValue: TypedValue, resolveRefs: Boolean) = resources.getValueForDensity(id, density, outValue, resolveRefs)
    override fun getXml(id: Int): XmlResourceParser = resources.getXml(id)
    override fun obtainAttributes(set: AttributeSet, attrs: IntArray): TypedArray = resources.obtainAttributes(set, attrs)
    override fun obtainTypedArray(id: Int): TypedArray = resources.obtainTypedArray(id)
    override fun openRawResource(id: Int): InputStream = resources.openRawResource(id)
    override fun openRawResource(id: Int, value: TypedValue): InputStream = resources.openRawResource(id, value)
    override fun openRawResourceFd(id: Int): AssetFileDescriptor? = resources.openRawResourceFd(id)
    override fun parseBundleExtra(tagName: String, attrs: AttributeSet, outBundle: Bundle) = resources.parseBundleExtra(tagName, attrs, outBundle)
    override fun parseBundleExtras(parser: XmlResourceParser, outBundle: Bundle) = resources.parseBundleExtras(parser, outBundle)
    override fun updateConfiguration(config: Configuration?, metrics: DisplayMetrics?) = resources.updateConfiguration(config, metrics)
}
