package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.example.core.security.CryptoVault
import com.example.data.database.AppDatabase
import com.example.data.database.PlatformEntity
import com.example.ui.theme.CashQuestRadarTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `app name matches CashQuest Radar`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("CashQuest Radar", context.getString(R.string.app_name))
    }

    @Test
    fun `room database persists platform across reads`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getInstance(context)
        val plat = PlatformEntity(
            id = "plat_test_1",
            brandName = "Test Vault Platform",
            officialWebsite = "https://vault.example",
            canonicalDomain = "vault.example"
        )
        db.platformDao().upsert(plat)
        val loaded = db.platformDao().getByDomain("vault.example")
        assertEquals("Test Vault Platform", loaded?.brandName)
        db.platformDao().deleteById("plat_test_1")
    }

    @Test
    fun `crypto vault round trips sensitive notes`() {
        val plain = "Personal payout note ref #12345"
        val enc = CryptoVault.encrypt(plain)
        val dec = CryptoVault.decrypt(enc)
        assertEquals(plain, dec)
    }

    @Test
    fun `app launches dashboard with navigation bar`() {
        composeTestRule.setContent {
            CashQuestRadarTheme {
                CashQuestRadarApp()
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_radar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_rankings").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_explorer").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_research").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_tracker").assertIsDisplayed()
    }
}
