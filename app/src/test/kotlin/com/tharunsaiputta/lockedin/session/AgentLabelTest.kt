package com.tharunsaiputta.lockedin.session

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tharunsaiputta.lockedin.core.agent.AgentLabelProvider
import com.tharunsaiputta.lockedin.core.agent.AgentLabelSource
import com.tharunsaiputta.lockedin.demo.DemoModule
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import dagger.hilt.android.testing.UninstallModules
import javax.inject.Inject
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** An extension can add a label source without replacing anything. */
@HiltAndroidTest
@UninstallModules(DemoModule::class) // It adds a source of its own.
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class)
class AgentLabelTest {
    @get:Rule val hilt = HiltAndroidRule(this)

    private var label: String? = null

    @BindValue @JvmField
    val source: AgentLabelSource = AgentLabelSource { label }

    @Inject lateinit var labels: AgentLabelProvider

    @Test
    fun `an added source wins as soon as it has a label`() {
        hilt.inject()
        assertEquals("On-device assistant", labels.current())
        label = "Some agent"
        assertEquals("Some agent", labels.current())
    }
}
