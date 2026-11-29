package com.brewhaven;

import com.brewhaven.dto.AIChatRequest;
import com.brewhaven.dto.AIChatResponse;
import com.brewhaven.dto.MenuItemDto;
import com.brewhaven.entity.MenuItem;
import com.brewhaven.repository.MenuItemRepository;
import com.brewhaven.service.AIService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AICafeAdvisorTest {

    @Autowired
    private AIService aiService;

    @Autowired
    private MenuItemRepository menuItemRepository;

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("Test 1: 'It's too hot.' -> Asks whether they would like refreshing cold drinks or recommends available chilled beverages")
    void testHotWeatherIntent_asksForRefreshingColdDrinksOrRecommendsChilledBeverages() {
        AIChatRequest request = new AIChatRequest("It's too hot.");
        AIChatResponse response = aiService.processChat(request);

        assertNotNull(response);
        assertNotNull(response.getReply());
        String replyLower = response.getReply().toLowerCase();

        // Must ask or suggest cold/refreshing drinks
        assertTrue(replyLower.contains("cold drink") || replyLower.contains("refreshing") ||
                   replyLower.contains("chilled") || replyLower.contains("heat"),
                "Reply should ask about refreshing cold drinks or mention chilled beverages for hot weather");

        List<MenuItemDto> items = response.getSuggestedItems();
        assertNotNull(items);
        assertFalse(items.isEmpty(), "Should suggest chilled drinks");

        // Must NOT recommend pizzas or unrelated meals
        for (MenuItemDto item : items) {
            String cat = item.getCategoryName() != null ? item.getCategoryName().toLowerCase() : "";
            String name = item.getName().toLowerCase();
            assertFalse(cat.contains("pizza") || name.contains("pizza"),
                    "Should not recommend pizza when user says 'It's too hot.'");
            assertFalse(cat.contains("burger") || name.contains("burger"),
                    "Should not recommend burger when user says 'It's too hot.'");
        }

        // Verify items are cold beverages, mojitos, shakes, or iced coffee
        boolean hasChilledItem = items.stream().anyMatch(i -> {
            String n = i.getName().toLowerCase();
            String c = i.getCategoryName() != null ? i.getCategoryName().toLowerCase() : "";
            return c.contains("cold") || c.contains("shake") || n.contains("mojito") ||
                   n.contains("cooler") || n.contains("cold coffee") || n.contains("tea");
        });
        assertTrue(hasChilledItem, "Should recommend cold drinks from menu");
    }

    @Test
    @DisplayName("Test 2: 'I mean it's summer.' -> Understands context and suggests summer refreshments")
    void testSummerClarificationIntent_understandsContextAndSuggestsSummerRefreshments() {
        // Conversation Turn 1: "It's too hot."
        AIChatRequest turn1 = new AIChatRequest("It's too hot.");
        AIChatResponse resp1 = aiService.processChat(turn1);

        // Conversation Turn 2: Follow-up clarification "I mean it's summer."
        AIChatRequest turn2 = new AIChatRequest("I mean it's summer.");
        turn2.setConversationHistory(List.of(
                "user: It's too hot.",
                "assistant: " + resp1.getReply()
        ));

        AIChatResponse resp2 = aiService.processChat(turn2);
        assertNotNull(resp2);
        assertNotNull(resp2.getReply());
        String replyLower = resp2.getReply().toLowerCase();

        assertTrue(replyLower.contains("summer") && (replyLower.contains("refresh") || replyLower.contains("cooler") || replyLower.contains("chilled") || replyLower.contains("beverage")),
                "Should understand summer context and suggest summer refreshments");

        List<MenuItemDto> items = resp2.getSuggestedItems();
        assertNotNull(items);
        assertFalse(items.isEmpty(), "Should suggest summer refreshments");

        // Ensure no pizza recommendations
        for (MenuItemDto item : items) {
            String cat = item.getCategoryName() != null ? item.getCategoryName().toLowerCase() : "";
            String name = item.getName().toLowerCase();
            assertFalse(cat.contains("pizza") || name.contains("pizza"),
                    "Should not recommend pizza for summer refreshments query");
        }
    }

    @Test
    @DisplayName("Test 3: 'I want something cold.' -> Recommends available mojitos, milkshakes, cold coffee and cold beverages, not pizzas")
    void testSomethingColdIntent_recommendsMojitosMilkshakesColdCoffeeColdBeveragesNotPizzas() {
        AIChatRequest request = new AIChatRequest("I want something cold.");
        AIChatResponse response = aiService.processChat(request);

        assertNotNull(response);
        assertNotNull(response.getReply());
        List<MenuItemDto> items = response.getSuggestedItems();
        assertNotNull(items);
        assertFalse(items.isEmpty(), "Should suggest cold beverages");

        // Strictly verify no pizza or hot food
        for (MenuItemDto item : items) {
            String cat = item.getCategoryName() != null ? item.getCategoryName().toLowerCase() : "";
            String name = item.getName().toLowerCase();
            assertFalse(cat.contains("pizza") || name.contains("pizza"),
                    "Must NOT recommend pizza when customer asks for something cold!");
            assertFalse(cat.contains("pasta") || name.contains("pasta"),
                    "Must NOT recommend pasta when customer asks for something cold!");
            assertFalse(cat.contains("burger") || name.contains("burger"),
                    "Must NOT recommend burger when customer asks for something cold!");
        }

        // Verify mojitos, milkshakes, cold coffee, or cold beverages are present
        boolean hasMojito = items.stream().anyMatch(i -> i.getName().toLowerCase().contains("mojito"));
        boolean hasShake = items.stream().anyMatch(i -> i.getName().toLowerCase().contains("shake") ||
                (i.getCategoryName() != null && i.getCategoryName().equalsIgnoreCase("Milkshakes")));
        boolean hasColdCoffee = items.stream().anyMatch(i -> i.getName().toLowerCase().contains("cold coffee"));
        boolean hasColdBeverage = items.stream().anyMatch(i -> i.getCategoryName() != null &&
                i.getCategoryName().equalsIgnoreCase("Cold Beverages"));

        assertTrue(hasMojito || hasShake || hasColdCoffee || hasColdBeverage,
                "Recommendations must prioritize Mojitos, Milkshakes, Cold Coffee, or Cold Beverages");
    }

    @Test
    @DisplayName("Test 4: 'Suggest something spicy.' -> Recommends suitable spicy food from the actual menu")
    void testSpicyIntent_recommendsSuitableSpicyFoodFromActualMenu() {
        AIChatRequest request = new AIChatRequest("Suggest something spicy.");
        AIChatResponse response = aiService.processChat(request);

        assertNotNull(response);
        assertNotNull(response.getReply());
        List<MenuItemDto> items = response.getSuggestedItems();
        assertNotNull(items);
        assertFalse(items.isEmpty(), "Should suggest spicy items from menu");

        // Verify items have spicy attributes from database
        for (MenuItemDto item : items) {
            MenuItem dbItem = menuItemRepository.findById(item.getId()).orElse(null);
            assertNotNull(dbItem, "Item must exist in database");
            assertEquals(dbItem.getName(), item.getName());
            assertEquals(dbItem.getPrice(), item.getPrice());

            boolean isSpicy = (dbItem.getSpicyLevel() != null &&
                    (dbItem.getSpicyLevel().equalsIgnoreCase("Medium") || dbItem.getSpicyLevel().equalsIgnoreCase("Spicy"))) ||
                    dbItem.getName().toLowerCase().contains("tikka") ||
                    dbItem.getName().toLowerCase().contains("peri") ||
                    (dbItem.getDescription() != null && (
                            dbItem.getDescription().toLowerCase().contains("fiery") ||
                            dbItem.getDescription().toLowerCase().contains("arrabbiata") ||
                            dbItem.getDescription().toLowerCase().contains("jalapeño") ||
                            dbItem.getDescription().toLowerCase().contains("tandoori") ||
                            dbItem.getDescription().toLowerCase().contains("peri-peri")
                    ));
            assertTrue(isSpicy, "Recommended item '" + item.getName() + "' must be a spicy item from actual menu");
        }
    }

    @Test
    @DisplayName("Test 5: 'I want dessert.' -> Recommends available desserts")
    void testDessertIntent_recommendsAvailableDesserts() {
        AIChatRequest request = new AIChatRequest("I want dessert.");
        AIChatResponse response = aiService.processChat(request);

        assertNotNull(response);
        assertNotNull(response.getReply());
        List<MenuItemDto> items = response.getSuggestedItems();
        assertNotNull(items);
        assertFalse(items.isEmpty(), "Should suggest desserts");

        for (MenuItemDto item : items) {
            String cat = item.getCategoryName() != null ? item.getCategoryName().toLowerCase() : "";
            String name = item.getName().toLowerCase();
            assertTrue(cat.contains("dessert") || name.contains("brownie") || name.contains("cheesecake") || cat.contains("shake"),
                    "Recommended item '" + item.getName() + "' must be a dessert or sweet treat");
        }
    }

    @Test
    @DisplayName("Verifies menu items and prices in recommendations strictly match the database")
    void testRecommendationsUseActualDatabaseItemsAndPrices() {
        AIChatRequest request = new AIChatRequest("Recommend refreshing mojitos or thick shakes");
        AIChatResponse response = aiService.processChat(request);

        assertNotNull(response.getSuggestedItems());
        assertFalse(response.getSuggestedItems().isEmpty());

        for (MenuItemDto dto : response.getSuggestedItems()) {
            MenuItem entity = menuItemRepository.findById(dto.getId()).orElse(null);
            assertNotNull(entity, "Recommended item must exist in database");
            assertEquals(entity.getName(), dto.getName(), "Item name must match database");
            assertEquals(entity.getPrice(), dto.getPrice(), "Item price must match database exactly");
            assertEquals(entity.getIsVegetarian(), dto.getIsVegetarian(), "Vegetarian flag must match database");
        }
    }

    @Test
    @DisplayName("Test MockMvc HTTP POST /api/ai/chat with conversation history")
    void testChatEndpointViaMockMvc() throws Exception {
        String jsonPayload = """
                {
                    "message": "It's too hot.",
                    "conversationHistory": [],
                    "currentCartItems": [],
                    "dietaryPreference": "all"
                }
                """;

        mockMvc.perform(post("/api/ai/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reply").exists())
                .andExpect(jsonPath("$.suggestedItems").isArray())
                .andExpect(jsonPath("$.modelUsed").exists());
    }

    @Test
    @DisplayName("Test category unavailable fallback politely suggests closest alternatives")
    void testCategoryUnavailableFallback() {
        // Create an isolated list with only Pizza items to simulate cold beverages unavailable
        List<MenuItem> pizzaOnly = menuItemRepository.findByIsAvailableTrue().stream()
                .filter(i -> i.getCategory() != null && i.getCategory().getName().equalsIgnoreCase("Pizza"))
                .toList();

        AIChatRequest request = new AIChatRequest("I want dessert.");
        AIChatResponse response = aiService.runHeuristicBaristaEngine("I want dessert.", pizzaOnly, request);

        assertNotNull(response);
        assertNotNull(response.getReply());
        // Should politely acknowledge or fallback to available items
        assertFalse(response.getSuggestedItems().isEmpty(), "Should provide fallback recommendations");
    }
}
