package com.example.pulseforge

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.pulseforge.providers.FreeQuotaCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProvidersCatalogTest {

    @Test
    fun `bundled catalog contains exact 15 approved free quota providers and disclaimer`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val catalog = FreeQuotaCatalog(context).load()

        assertEquals(15, catalog.providers.size)
        assertTrue(catalog.disclaimer.contains("limites indicatives, relevées fin 2026"))

        val names = catalog.providers.map { it.name.lowercase() }
        assertTrue(names.any { it.contains("google ai studio") })
        assertTrue(names.any { it.contains("groq") })
        assertTrue(names.any { it.contains("openrouter") })
        assertTrue(names.any { it.contains("cloudflare workers ai") })
        assertTrue(names.any { it.contains("ollama") })

        val forbidden = listOf("github models", "mistral", "together ai", "hugging face", "deepseek", "cerebras", "sambanova")
        for (bad in forbidden) {
            assertFalse("Forbidden provider must not be listed as free: $bad", names.any { it.contains(bad) })
        }
    }
}
