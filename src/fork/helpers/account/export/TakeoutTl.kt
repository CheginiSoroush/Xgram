package com.xgram.helpers.account.export

import org.telegram.tgnet.InputSerializedData
import org.telegram.tgnet.OutputSerializedData
import org.telegram.tgnet.TLMethod
import org.telegram.tgnet.TLEnumObject
import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC
import org.telegram.tgnet.Vector
import org.telegram.tlgen.*

/**
 * Stock Android never implemented account takeout, so `TLRPC.java` has no classes for these
 * constructors and the generated tables cannot name them. Duplicated from the plugins TL layer
 * on purpose: the pluginless build excludes the plugins TL sources while this helper is not.
 * Ids and layouts are the official ones (stable since layer 100).
 */
class TakeoutSessionInit : TLMethod<TLObject>() {
    @JvmField var contacts = false
    @JvmField var messageUsers = false
    @JvmField var messageChats = false
    @JvmField var messageMegagroups = false
    @JvmField var messageChannels = false
    @JvmField var files = false

    /** flags.5 gates both */
    @JvmField var fileMaxSize = 0L

    override fun serializeToStream(stream: OutputSerializedData) {
        stream.writeInt32(CONSTRUCTOR)
        var flags = 0
        if (contacts) flags = flags or (1 shl 0)
        if (messageUsers) flags = flags or (1 shl 1)
        if (messageChats) flags = flags or (1 shl 2)
        if (messageMegagroups) flags = flags or (1 shl 3)
        if (messageChannels) flags = flags or (1 shl 4)
        if (files) flags = flags or (1 shl 5)
        stream.writeInt32(flags)
        if (files) stream.writeInt64(fileMaxSize)
    }

    override fun deserializeResponseT(stream: InputSerializedData, constructor: Int, exception: Boolean): TLObject? {
        if (constructor != TakeoutSessionRef.CONSTRUCTOR) {
            if (exception) throw RuntimeException("unexpected response 0x${Integer.toHexString(constructor)} for account.initTakeoutSession")
            return null
        }
        return TakeoutSessionRef().apply { id = stream.readInt64(exception) }
    }

    override fun getName(): String = "account.initTakeoutSession"

    companion object {
        val CONSTRUCTOR = 0x8ef3eab0.toInt()
    }
}

/** `account.takeout#4dba4501 id:long = account.Takeout` */
class TakeoutSessionRef : TLObject() {
    @JvmField var id = 0L

    override fun serializeToStream(stream: OutputSerializedData) {
        stream.writeInt32(CONSTRUCTOR)
        stream.writeInt64(id)
    }

    override fun toString(): String = "account.takeout"

    companion object {
        const val CONSTRUCTOR = 0x4dba4501
    }
}

/** closes the takeout session; success=false marks the archive as incomplete */
class TakeoutSessionFinish(private val success: Boolean) : TLMethod<TLObject>() {
    override fun serializeToStream(stream: OutputSerializedData) {
        stream.writeInt32(CONSTRUCTOR)
        stream.writeInt32(if (success) 1 shl 0 else 0)
    }

    override fun deserializeResponseT(stream: InputSerializedData, constructor: Int, exception: Boolean): TLObject? =
        TLEnumObject.TLdeserialize(stream, constructor, exception, TLGen_Bool::TLdeserialize)

    override fun getName(): String = "account.finishTakeoutSession"

    companion object {
        const val CONSTRUCTOR = 0x1d2652ee
    }
}

/** `invokeWithTakeout#aca9fd2e {X:Type} takeout_id:long query:!X = X` */
@Suppress("UNCHECKED_CAST")
class TakeoutInvoke(private val takeoutId: Long, @JvmField val query: TLMethod<*>) : TLMethod<TLObject>() {
    override fun serializeToStream(stream: OutputSerializedData) {
        stream.writeInt32(CONSTRUCTOR)
        stream.writeInt64(takeoutId)
        query.serializeToStream(stream)
    }

    override fun deserializeResponseT(stream: InputSerializedData, constructor: Int, exception: Boolean): TLObject? =
        (query as TLMethod<TLObject>).deserializeResponseT(stream, constructor, exception)

    override fun freeResources() = query.freeResources()

    override fun getName(): String = "invokeWithTakeout($query)"

    companion object {
        val CONSTRUCTOR = 0xaca9fd2e.toInt()
    }
}

/**
 * `contacts.getSaved#82f1e39f = Vector<savedPhoneContact>`: the server-side contact list,
 * only reachable inside a takeout session.
 */
class TakeoutGetSavedContacts : TLMethod<TLObject>() {

    override fun deserializeResponseT(stream: InputSerializedData, constructor: Int, exception: Boolean): TLObject? {
        return Vector.TLDeserialize(stream, constructor, exception) { s, c, e ->
            TakeoutSavedPhoneContact.TLdeserialize(s, c, e)
        }
    }

    override fun serializeToStream(stream: OutputSerializedData) {
        stream.writeInt32(CONSTRUCTOR)
    }

    override fun getName(): String = "contacts.getSaved"

    companion object {
        val CONSTRUCTOR = 0x82f1e39f.toInt()
    }
}

/** `savedPhoneContact#1142bd56 phone:string first_name:string last_name:string date:int` */
class TakeoutSavedPhoneContact : TLObject() {
    @JvmField var phone: String? = null
    @JvmField var firstName: String? = null
    @JvmField var lastName: String? = null
    @JvmField var date = 0

    override fun readParams(stream: InputSerializedData, exception: Boolean) {
        phone = stream.readString(exception)
        firstName = stream.readString(exception)
        lastName = stream.readString(exception)
        date = stream.readInt32(exception)
    }

    override fun serializeToStream(stream: OutputSerializedData) {
        stream.writeInt32(CONSTRUCTOR)
        stream.writeString(phone)
        stream.writeString(firstName)
        stream.writeString(lastName)
        stream.writeInt32(date)
    }

    companion object {
        fun TLdeserialize(stream: InputSerializedData, constructor: Int, exception: Boolean): TakeoutSavedPhoneContact? {
            if (TakeoutSavedPhoneContact.CONSTRUCTOR != constructor) {
                if (exception) throw RuntimeException("unexpected response 0x${Integer.toHexString(constructor)} for savedPhoneContact")
                return null
            }
            val result = TakeoutSavedPhoneContact()
            result.readParams(stream, exception)
            return result
        }

        val CONSTRUCTOR = 0x1142bd56.toInt()
    }
}
