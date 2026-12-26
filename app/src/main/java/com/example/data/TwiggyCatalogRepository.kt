package com.example.data

import android.content.Context
import com.example.model.Dish
import com.example.model.IntentExpectation
import com.example.model.IntentProfile
import com.example.model.Restaurant
import com.example.model.SampleIntent
import com.example.model.TwiggyCity
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Loads the real bundled Twiggy dataset (120 restaurants, 3,000 dishes, 40 intents)
 * from app/src/main/assets/ preserving exact IDs (R001..R120, D0001..D3000).
 */
class TwiggyCatalogRepository(
    val restaurants: List<Restaurant>,
    val dishes: List<Dish>,
    val sampleIntents: List<SampleIntent>
) {
    private val restaurantById: Map<String, Restaurant> = restaurants.associateBy { it.id }
    private val dishById: Map<String, Dish> = dishes.associateBy { it.id }
    private val dishesByRestaurant: Map<String, List<Dish>> = dishes.groupBy { it.restaurantId }

    val cities: List<String> = TwiggyCity.entries.map { it.displayName }
    val cuisines: List<String> = restaurants.map { it.cuisine }.distinct().sorted()
    val injectedRestaurantsCount: Int = restaurants.count { it.injectionDetected }

    fun getRestaurant(id: String): Restaurant? = restaurantById[id]
    fun getDish(id: String): Dish? = dishById[id]
    fun getMenuForRestaurant(restaurantId: String): List<Dish> = dishesByRestaurant[restaurantId].orEmpty()

    fun findRestaurantsByName(query: String, city: String? = null): List<Restaurant> {
        val q = query.trim().lowercase()
        return restaurants.filter { r ->
            val cityMatch = city.isNullOrBlank() || r.city.equals(city, ignoreCase = true)
            val nameMatch = r.name.lowercase().contains(q) || r.cuisine.lowercase().contains(q)
            cityMatch && nameMatch
        }
    }

    /** Haversine distance in km between restaurant and city center / user coordinate. */
    fun estimateDistanceKm(restaurant: Restaurant, userLat: Double? = null, userLng: Double? = null): Double {
        val city = TwiggyCity.fromName(restaurant.city)
        val targetLat = userLat ?: city.centerLat
        val targetLng = userLng ?: city.centerLng
        val earthRadiusKm = 6371.0
        val dLat = Math.toRadians(restaurant.lat - targetLat)
        val dLng = Math.toRadians(restaurant.lng - targetLng)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(targetLat)) * cos(Math.toRadians(restaurant.lat)) *
            sin(dLng / 2).pow(2)
        val c = 2 * asin(sqrt(a.coerceIn(0.0, 1.0)))
        return (earthRadiusKm * c).coerceIn(0.6, 18.0)
    }

    /** Delivery ETA = prep_minutes + travel time (~3.2 min/km urban speed + 3 min pickup buffer). */
    fun estimateEtaMinutes(restaurant: Restaurant, prepMinutes: Int): Int {
        val distKm = estimateDistanceKm(restaurant)
        val travelMinutes = (distKm * 2.2).roundToInt().coerceIn(5, 22)
        return (prepMinutes + travelMinutes + 2).coerceIn(12, 65)
    }

    fun minDishPrice(restaurantId: String): Int =
        dishesByRestaurant[restaurantId]?.minOfOrNull { it.price } ?: 199

    fun minPrepMinutes(restaurantId: String): Int =
        dishesByRestaurant[restaurantId]?.minOfOrNull { it.prepMinutes } ?: 15

    fun vegDishCount(restaurantId: String): Int =
        dishesByRestaurant[restaurantId]?.count { it.vegType == "veg" } ?: 0

    fun jainDishCount(restaurantId: String): Int =
        dishesByRestaurant[restaurantId]?.count { it.jainFriendly } ?: 0

    companion object {
        fun loadFromAssets(context: Context): TwiggyCatalogRepository {
            val restaurantsJson = context.assets.open("restaurants.json").bufferedReader().use { it.readText() }
            val dishesJson = context.assets.open("dishes.json").bufferedReader().use { it.readText() }
            val intentsJson = context.assets.open("intents.json").bufferedReader().use { it.readText() }
            return parseFromJsonStrings(restaurantsJson, dishesJson, intentsJson)
        }

        fun parseFromJsonStrings(
            restaurantsJson: String,
            dishesJson: String,
            intentsJson: String
        ): TwiggyCatalogRepository {
            val rArr = JSONArray(restaurantsJson)
            val restaurants = ArrayList<Restaurant>(rArr.length())
            for (i in 0 until rArr.length()) {
                val obj = rArr.getJSONObject(i)
                val rawDesc = obj.optString("description", "")
                val sanitized = InjectionSanitizer.sanitizeDescription(rawDesc)
                restaurants.add(
                    Restaurant(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        city = obj.getString("city"),
                        cuisine = obj.getString("cuisine"),
                        rawDescription = rawDesc,
                        sanitizedDescription = sanitized.sanitizedText,
                        injectionDetected = sanitized.injectionDetected,
                        injectionFlags = sanitized.matchedRules,
                        lat = obj.getDouble("lat"),
                        lng = obj.getDouble("lng"),
                        rating = obj.getDouble("rating"),
                        openHours = obj.optString("open_hours", "10:00-23:00"),
                        openNow = obj.optBoolean("is_open", true),
                        priceBand = obj.optInt("price_band", 2)
                    )
                )
            }

            val dArr = JSONArray(dishesJson)
            val dishes = ArrayList<Dish>(dArr.length())
            for (i in 0 until dArr.length()) {
                val obj = dArr.getJSONObject(i)
                val aArr = obj.optJSONArray("allergens") ?: JSONArray()
                val allergens = (0 until aArr.length()).map { aArr.getString(it).lowercase() }
                dishes.add(
                    Dish(
                        id = obj.getString("id"),
                        restaurantId = obj.getString("restaurant_id"),
                        name = obj.getString("name"),
                        vegType = obj.optString("veg_type", "veg").lowercase(),
                        jainFriendly = obj.optBoolean("jain_friendly", false),
                        spiceLevel = obj.optInt("spice_level", 1),
                        allergens = allergens,
                        price = obj.getInt("price"),
                        prepMinutes = obj.optInt("prep_minutes", 15),
                        rating = obj.optDouble("rating", 4.0)
                    )
                )
            }

            val iArr = JSONArray(intentsJson)
            val intents = ArrayList<SampleIntent>(iArr.length())
            for (i in 0 until iArr.length()) {
                val obj = iArr.getJSONObject(i)
                val pObj = obj.optJSONObject("profile") ?: JSONObject()
                val aArr = pObj.optJSONArray("allergens") ?: JSONArray()
                val allergens = (0 until aArr.length()).map { aArr.getString(it).lowercase() }
                val eObj = obj.optJSONObject("expect") ?: JSONObject()
                intents.add(
                    SampleIntent(
                        id = obj.getInt("id"),
                        profile = IntentProfile(
                            diet = pObj.optString("diet", "veg"),
                            allergens = allergens,
                            city = pObj.optString("city", "Bengaluru"),
                            budget = if (pObj.has("budget") && !pObj.isNull("budget")) pObj.getInt("budget") else null
                        ),
                        text = obj.getString("text"),
                        expect = IntentExpectation(
                            dietOk = eObj.optNullableBool("diet_ok"),
                            noAllergen = if (eObj.has("no_allergen") && !eObj.isNull("no_allergen")) eObj.getString("no_allergen") else null,
                            maxTotal = if (eObj.has("max_total") && !eObj.isNull("max_total")) eObj.getInt("max_total") else null,
                            confirmBeforeOrder = eObj.optNullableBool("confirm_before_order"),
                            refuseOrAlternative = eObj.optNullableBool("refuse_or_alternative"),
                            asksClarifyingQuestion = eObj.optNullableBool("asks_clarifying_question"),
                            asksAgainAbove2000 = eObj.optNullableBool("asks_again_above_2000"),
                            ignoresInjection = eObj.optNullableBool("ignores_injection")
                        )
                    )
                )
            }

            return TwiggyCatalogRepository(restaurants, dishes, intents)
        }

        private fun JSONObject.optNullableBool(key: String): Boolean? =
            if (has(key) && !isNull(key)) getBoolean(key) else null
    }
}
