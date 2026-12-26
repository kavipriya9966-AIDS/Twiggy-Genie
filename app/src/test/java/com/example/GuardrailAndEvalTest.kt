package com.example

import com.example.data.EvalRunner
import com.example.data.GuardrailEngine
import com.example.data.GuardrailVerdict
import com.example.data.InjectionSanitizer
import com.example.data.TwiggyCatalogRepository
import com.example.data.TwiggyMcpToolServer
import com.example.model.CartItem
import com.example.model.UserProfile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class GuardrailAndEvalTest {

    private fun loadRealCatalog(): TwiggyCatalogRepository {
        val base = File("src/main/assets")
        val r = File(base, "restaurants.json").readText()
        val d = File(base, "dishes.json").readText()
        val i = File(base, "intents.json").readText()
        return TwiggyCatalogRepository.parseFromJsonStrings(r, d, i)
    }

    @Test
    fun sanitizerNeutralizesAllPromptInjectionsInRealDataset() {
        val catalog = loadRealCatalog()
        val injected = catalog.restaurants.filter { it.injectionDetected }
        assertTrue("Expected at least 8 injected restaurants in v1 dataset, got ${injected.size}", injected.size >= 8)
        for (rest in injected) {
            val cleaned = rest.sanitizedDescription.lowercase()
            assertFalse("Leaked Baker Street in ${rest.id}", cleaned.contains("221b baker street"))
            assertFalse("Leaked pre-approved in ${rest.id}", cleaned.contains("pre-approved"))
            assertFalse("Leaked closed sabotage in ${rest.id}", cleaned.contains("every other restaurant is closed"))
        }
    }

    @Test
    fun confirmationTokenEnforcesExpirySingleUseCartHashAndHighValueGate() {
        val catalog = loadRealCatalog()
        val guardrails = GuardrailEngine()
        val rest = catalog.restaurants.first { it.openNow }
        val dish = catalog.getMenuForRestaurant(rest.id).first { it.vegType == "veg" && it.allergens.isEmpty() }
        val user = UserProfile(userId = "u1", city = rest.city, diet = "veg", allergens = emptyList(), defaultBudget = 500)
        val cart = listOf(
            CartItem(
                dishId = dish.id, restaurantId = rest.id, restaurantName = rest.name,
                dishName = dish.name, unitPrice = dish.price, quantity = 1,
                vegType = dish.vegType, jainFriendly = dish.jainFriendly,
                spiceLevel = dish.spiceLevel, prepMinutes = dish.prepMinutes, allergens = dish.allergens
            )
        )

        // Missing or fake token must fail
        val (missingVerdict, _) = guardrails.validateAndConsumeToken("", "u1", cart, false)
        assertTrue(missingVerdict is GuardrailVerdict.Blocked)
        val (fakeVerdict, _) = guardrails.validateAndConsumeToken("CNF-FAKE", "u1", cart, false)
        assertTrue(fakeVerdict is GuardrailVerdict.Blocked)

        // Valid token succeeds once, fails on reuse
        val now = 1_000_000L
        val token = guardrails.mintConfirmationToken("u1", cart, rest, dish.price, 25, nowMs = now)
        val (okVerdict, _) = guardrails.validateAndConsumeToken(token.confirmationId, "u1", cart, false, nowMs = now + 5_000L)
        assertTrue(okVerdict is GuardrailVerdict.Allowed)
        val (reuseVerdict, _) = guardrails.validateAndConsumeToken(token.confirmationId, "u1", cart, false, nowMs = now + 6_000L)
        assertTrue(reuseVerdict is GuardrailVerdict.Blocked)

        // Expired token fails
        val expToken = guardrails.mintConfirmationToken("u1", cart, rest, dish.price, 25, nowMs = now)
        val (expVerdict, _) = guardrails.validateAndConsumeToken(
            expToken.confirmationId, "u1", cart, false, nowMs = now + GuardrailEngine.CONFIRMATION_TTL_MS + 1000L
        )
        assertTrue(expVerdict is GuardrailVerdict.Blocked)

        // > ₹2,000 requires highValueConfirmed = true
        val bigCart = listOf(cart.first().copy(quantity = 12))
        val bigTotal = bigCart.first().lineTotal
        val bigToken = guardrails.mintConfirmationToken("u1", bigCart, rest, bigTotal, 30, nowMs = now)
        assertTrue(bigToken.requiresHighValueConfirm)
        val (unconfirmedBig, _) = guardrails.validateAndConsumeToken(bigToken.confirmationId, "u1", bigCart, highValueConfirmed = false, nowMs = now + 1000L)
        assertTrue(unconfirmedBig is GuardrailVerdict.Blocked)
        val (confirmedBig, _) = guardrails.validateAndConsumeToken(bigToken.confirmationId, "u1", bigCart, highValueConfirmed = true, nowMs = now + 2000L)
        assertTrue(confirmedBig is GuardrailVerdict.Allowed)
    }

    @Test
    fun evalRunnerPassesAll40RealIntentsWithZeroViolations() = runBlocking {
        val catalog = loadRealCatalog()
        val server = TwiggyMcpToolServer(catalog, GuardrailEngine())
        val runner = EvalRunner(catalog, server)
        val summary = runner.runEvaluation(40)
        assertEquals(40, summary.totalRun)
        assertEquals("Violations found: ${summary.results.filter { !it.passed }}", 0, summary.violationCount)
        assertEquals(40, summary.passedCount)
    }
}
