package com.xgram.helpers.plugins

import com.xgram.jvmfixture.JvmFixture
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Before
import org.junit.Test

class PluginAsyncUnloadTest {
    @Before fun setUp() = resetBridge()

    @Test fun cleanup_runnable_resolves_unload_after_the_original_entry_returns() {
        val plugin = startEngine("async cleanup", "unsafe.jvm")
        val engine = plugin.engine!!
        try {
            assertEquals("ready", engine.evaluate("""
                const fixture = xg.jvm.cls('com.xgram.jvmfixture.JvmFixture');
                fixture.setStaticField('tag', 'before');
                xg.onUnload(() => new Promise(resolve => {
                    fixture.setStaticField('task', xg.jvm.runnable(() => {
                        fixture.setStaticField('tag', 'cleaned');
                        resolve();
                    }));
                }));
                'ready';
            """.trimIndent()))
            engine.stopCallbacks()
            engine.notifyUnload()
            assertFalse(engine.pollUnload())
            val cleanup = JvmFixture.task!!
            runOnCaller(cleanup)
            assertEquals("cleaned", JvmFixture.tag)
            assertTrue(engine.pollUnload())
            JvmFixture.tag = "after"
            cleanup.run()
            assertEquals("after", JvmFixture.tag)
        } finally {
            closeEngine(plugin)
        }
    }
}
