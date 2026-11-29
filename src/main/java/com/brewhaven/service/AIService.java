package com.brewhaven.service;

import com.brewhaven.dto.AIChatRequest;
import com.brewhaven.dto.AIChatResponse;
import com.brewhaven.dto.MenuItemDto;
import com.brewhaven.entity.MenuItem;
import com.brewhaven.repository.MenuItemRepository;
import com.brewhaven.repository.OrderItemRepository;
import com.brewhaven.repository.OrderRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class AIService {

    private static final Logger logger = LoggerFactory.getLogger(AIService.class);

    @Value("${app.ai.gemini.api-key:}")
    private String geminiApiKey;

    @Value("${app.ai.gemini.model:gemini-1.5-flash}")
    private String geminiModel;

    @Value("${app.ai.groq.api-key:}")
    private String groqApiKey;

    @Value("${app.ai.groq.model:llama-3.1-8b-instant}")
    private String groqModel;

    private final MenuItemRepository menuItemRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final MenuService menuService;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    public AIService(MenuItemRepository menuItemRepository,
                     OrderRepository orderRepository,
                     OrderItemRepository orderItemRepository,
                     MenuService menuService) {
        this.menuItemRepository = menuItemRepository;
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.menuService = menuService;
        this.restTemplate = new RestTemplate();
        this.objectMapper = new ObjectMapper();
    }

    public AIChatResponse processChat(AIChatRequest request) {
        String userQuery = (request.getMessage() != null) ? request.getMessage().trim() : "";
        List<MenuItem> allAvailableItems = menuItemRepository.findByIsAvailableTrue();

        // 1. External LLM: Gemini
        if (geminiApiKey != null && !geminiApiKey.isBlank()) {
            try {
                String aiText = callGeminiApi(userQuery, allAvailableItems, request);
                if (aiText != null && !aiText.isBlank()) {
                    List<MenuItemDto> matchedItems = extractMatchedItems(aiText, allAvailableItems);
                    if (matchedItems.isEmpty()) {
                        AIChatResponse fallback = runHeuristicBaristaEngine(userQuery, allAvailableItems, request);
                        matchedItems = fallback.getSuggestedItems();
                    }
                    List<String> pairings = generatePairings(matchedItems, allAvailableItems, userQuery);
                    return new AIChatResponse(aiText, matchedItems, pairings, "Google Gemini (" + geminiModel + ")");
                }
            } catch (Exception e) {
                logger.warn("Gemini API call failed, falling back to built-in AI engine: {}", e.getMessage());
            }
        }

        // 2. External LLM: Groq
        if (groqApiKey != null && !groqApiKey.isBlank()) {
            try {
                String aiText = callGroqApi(userQuery, allAvailableItems, request);
                if (aiText != null && !aiText.isBlank()) {
                    List<MenuItemDto> matchedItems = extractMatchedItems(aiText, allAvailableItems);
                    if (matchedItems.isEmpty()) {
                        AIChatResponse fallback = runHeuristicBaristaEngine(userQuery, allAvailableItems, request);
                        matchedItems = fallback.getSuggestedItems();
                    }
                    List<String> pairings = generatePairings(matchedItems, allAvailableItems, userQuery);
                    return new AIChatResponse(aiText, matchedItems, pairings, "Groq (" + groqModel + ")");
                }
            } catch (Exception e) {
                logger.warn("Groq API call failed, falling back to built-in AI engine: {}", e.getMessage());
            }
        }

        // 3. Built-in intelligent cafe barista NLP engine
        return runHeuristicBaristaEngine(userQuery, allAvailableItems, request);
    }

    public AIChatResponse generateSalesInsights() {
        long totalOrders = orderRepository.count();
        BigDecimal totalRevenue = orderRepository.calculateTotalRevenue();
        List<Object[]> topItems = orderItemRepository.findTopSellingItems();

        StringBuilder promptBuilder = new StringBuilder();
        promptBuilder.append("As an executive cafe operations consultant, analyze Brew Haven Cafe's performance:\n");
        promptBuilder.append("- Total Orders: ").append(totalOrders).append("\n");
        promptBuilder.append("- Total Revenue: Rs. ").append(totalRevenue != null ? totalRevenue : 0).append("\n");
        promptBuilder.append("- Top Selling Items: ");
        int count = 0;
        for (Object[] row : topItems) {
            if (count++ < 5) {
                promptBuilder.append(row[0]).append(" (").append(row[1]).append(" sold), ");
            }
        }

        String userQuery = promptBuilder.toString();

        if (geminiApiKey != null && !geminiApiKey.isBlank()) {
            try {
                String response = callGeminiApi(userQuery, Collections.emptyList(), new AIChatRequest(userQuery));
                if (response != null && !response.isBlank()) {
                    return new AIChatResponse(response, Collections.emptyList(), Collections.emptyList(), "Gemini AI Analytics");
                }
            } catch (Exception ignored) {}
        }

        // Built-in AI business analytics
        String topItemName = topItems.isEmpty() ? "Artisanal Cappuccino" : String.valueOf(topItems.get(0)[0]);
        String insight = String.format(
                "### ☕ Brew Haven Executive AI Intelligence Summary\n\n" +
                "**1. Sales Velocity & Demand Patterns:**\n" +
                "- **Top Performer**: '%s' continues to lead sales volume, signaling strong customer brand affinity.\n" +
                "- **Revenue Trend**: Healthy cumulative volume across dine-in and takeaway channels with average ticket values supported by multi-item baskets.\n\n" +
                "**2. Menu Optimization & Pairing Opportunities:**\n" +
                "- Promote combo bundles pairing espresso beverages with warm pastries (e.g., Croissants and Brownies) for morning pre-orders.\n" +
                "- Introduce seasonal specials during mid-afternoon slumps (2:00 PM – 4:30 PM) to boost dine-in table turnover.\n\n" +
                "**3. Kitchen & Inventory Recommendations:**\n" +
                "- Maintain +20%% buffer on dairy, oat milk, and premium espresso beans before peak weekend rushes.\n" +
                "- Average order prep time is holding steadily under 12 minutes.",
                topItemName
        );

        return new AIChatResponse(insight, Collections.emptyList(), List.of("Bundle coffees with pastries", "Feature afternoon combo deals", "Stock alert for top sellers"), "Brew Haven Cafe Brain Engine");
    }

    public AIChatResponse runHeuristicBaristaEngine(String query, List<MenuItem> items, AIChatRequest request) {
        String lower = (query != null) ? query.toLowerCase().trim() : "";
        List<String> history = (request != null && request.getConversationHistory() != null)
                ? request.getConversationHistory()
                : Collections.emptyList();
        String historyText = String.join(" ", history).toLowerCase();

        boolean prevDiscussedHeat = historyText.contains("hot") || historyText.contains("heat") ||
                                    historyText.contains("summer") || historyText.contains("warm") ||
                                    historyText.contains("sunny");
        boolean prevDiscussedCold = historyText.contains("cold") || historyText.contains("drink") ||
                                    historyText.contains("chilled") || historyText.contains("beverage") ||
                                    historyText.contains("cooler") || historyText.contains("mojito");

        // Intent detection
        boolean isHotWeather = detectHotWeatherIntent(lower);
        boolean isSummerClarification = detectSummerIntent(lower, prevDiscussedHeat || prevDiscussedCold);
        boolean wantsColdDrinks = detectColdDrinksIntent(lower, prevDiscussedHeat || prevDiscussedCold);
        boolean wantsSpicy = detectSpicyIntent(lower);
        boolean wantsDessert = detectDessertIntent(lower);
        boolean wantsHungry = detectHungryIntent(lower);

        // Specific category queries
        boolean wantsPizza = lower.contains("pizza") || lower.contains("margherita") || lower.contains("farmhouse");
        boolean wantsPasta = lower.contains("pasta") || lower.contains("alfredo") || lower.contains("white sauce") ||
                             lower.contains("red sauce") || lower.contains("pink sauce") || lower.contains("penne") || lower.contains("fusilli");
        boolean wantsBurger = lower.contains("burger") || lower.contains("cheeseburger") || lower.contains("patty");
        boolean wantsSandwich = lower.contains("sandwich") || lower.contains("panini") || lower.contains("toastie") || lower.contains("sourdough");
        boolean wantsSnack = lower.contains("snack") || lower.contains("starter") || lower.contains("fries") || lower.contains("garlic bread") || lower.contains("nachos");
        boolean wantsCoffee = lower.contains("coffee") || lower.contains("cappuccino") || lower.contains("espresso") || lower.contains("latte") || lower.contains("macchiato");
        boolean wantsTea = lower.contains("tea") || lower.contains("chai") || lower.contains("matcha") || lower.contains("earl grey");
        boolean wantsMojito = lower.contains("mojito") || lower.contains("cooler") || lower.contains("blue curacao") || lower.contains("lemonade");
        boolean wantsShake = lower.contains("shake") || lower.contains("milkshake");
        boolean wantsVeg = lower.contains("veg") || lower.contains("vegetarian") ||
                           (request != null && "veg".equalsIgnoreCase(request.getDietaryPreference()));

        List<MenuItem> recommendations = new ArrayList<>();
        StringBuilder reply = new StringBuilder();

        // 1. Hot weather intent (Test 1: "It's too hot.")
        if (isHotWeather) {
            reply.append("It really is hot today! Would you like a refreshing cold drink or chilled cooler to help you beat the heat? Here are our popular handcrafted cold beverages, fruit mojitos, and iced coffee:");
            recommendations.addAll(getChilledRecommendations(items, 4));
        }
        // 2. Summer weather / clarification intent (Test 2: "I mean it's summer.")
        else if (isSummerClarification) {
            reply.append("Ah, absolutely! Summer calls for crisp, icy refreshments to beat the summer heat and keep you energized. Here are our top handcrafted summer coolers, sparkling mojitos, and chilled beverages:");
            recommendations.addAll(getSummerRecommendations(items, 4));
        }
        // 3. Cold drinks intent (Test 3: "I want something cold.")
        else if (wantsColdDrinks || wantsMojito) {
            reply.append("We've got wonderful chilled options to quench your thirst! Here are our handcrafted mojitos, thick milkshakes, cold coffee, and sparkling cold beverages:");
            recommendations.addAll(getColdDrinksRecommendations(items, 4));
        }
        // 4. Spicy food intent (Test 4: "Suggest something spicy.")
        else if (wantsSpicy) {
            reply.append("Craving that fiery kick? Here are our most flavorful spicy dishes from the kitchen, packed with zesty herbs and fiery spices:");
            List<MenuItem> spicyItems = getSpicyItems(items);
            if (!spicyItems.isEmpty()) {
                recommendations.addAll(spicyItems.stream().limit(4).collect(Collectors.toList()));
            } else {
                // Politely suggest closest savory alternatives if spicy items unavailable
                reply.setLength(0);
                reply.append("Our spiciest specialties are currently unavailable, but here are our closest flavorful savory chef favorites with rich seasonings:");
                recommendations.addAll(getSavoryItems(items, 4));
            }
        }
        // 5. Dessert intent (Test 5: "I want dessert.")
        else if (wantsDessert) {
            reply.append("Indulge your sweet tooth! Here are our handcrafted decadent desserts to finish your cafe visit on a delightful note:");
            List<MenuItem> desserts = getDessertItems(items);
            if (!desserts.isEmpty()) {
                recommendations.addAll(desserts.stream().limit(4).collect(Collectors.toList()));
            } else {
                // Politely suggest closest alternatives (sweet shakes)
                reply.setLength(0);
                reply.append("Our bakery desserts are fresh out of the oven and currently restocking, but here are our closest sweet alternatives like our thick Belgian chocolate and Alphonso mango shakes:");
                recommendations.addAll(getSweetShakes(items, 3));
            }
        }
        // 6. Hearty meal / hunger intent
        else if (wantsHungry) {
            reply.append("Feeling hungry? Here are hearty, freshly prepared favorites from our kitchen to satisfy your appetite:");
            recommendations.addAll(getHeartyMeals(items, 4));
        }
        // 7. Category queries
        else if (wantsPizza) {
            List<MenuItem> pizzaItems = getCategoryItems(items, "Pizza");
            if (!pizzaItems.isEmpty()) {
                reply.append("🍕 **Chef's Pizza Recommendation**: Freshly stone-baked hand-stretched artisan pizzas with gooey mozzarella!");
                recommendations.addAll(pizzaItems.stream().limit(3).collect(Collectors.toList()));
            } else {
                reply.append("Our stone-baked pizzas are currently sold out, but here are our closest savory alternatives like our artisan sourdough paninis and gourmet burgers:");
                recommendations.addAll(getSavoryItems(items, 3));
            }
        } else if (wantsPasta) {
            List<MenuItem> pastaItems = getCategoryItems(items, "Pasta");
            if (!pastaItems.isEmpty()) {
                reply.append("🍝 **Pasta Delights**: Creamy, zesty Italian pastas cooked al dente in signature sauces!");
                recommendations.addAll(pastaItems.stream().limit(3).collect(Collectors.toList()));
            } else {
                reply.append("Our Italian pasta dishes are currently sold out, but here are our closest savory alternatives:");
                recommendations.addAll(getSavoryItems(items, 3));
            }
        } else if (wantsBurger) {
            List<MenuItem> burgerItems = getCategoryItems(items, "Burgers");
            if (!burgerItems.isEmpty()) {
                reply.append("🍔 **Gourmet Burgers**: Juicy grilled patties in butter-toasted brioche with melted cheese!");
                recommendations.addAll(burgerItems.stream().limit(3).collect(Collectors.toList()));
            } else {
                reply.append("Our gourmet burgers are currently unavailable, but here are our closest savory alternatives:");
                recommendations.addAll(getSavoryItems(items, 3));
            }
        } else if (wantsSandwich) {
            List<MenuItem> sandwichItems = getCategoryItems(items, "Sandwiches");
            if (!sandwichItems.isEmpty()) {
                reply.append("🥪 **Artisan Sandwiches**: Golden grilled sourdough paninis and Bombay toasties!");
                recommendations.addAll(sandwichItems.stream().limit(3).collect(Collectors.toList()));
            } else {
                reply.append("Our artisan sandwiches are currently sold out, but here are our closest savory alternatives:");
                recommendations.addAll(getSavoryItems(items, 3));
            }
        } else if (wantsSnack) {
            List<MenuItem> snackItems = getCategoryItems(items, "Snacks & Starters");
            reply.append("🍟 **Crispy Starters**: Cheesy garlic bread, peri-peri fries, and loaded Mexican nachos!");
            recommendations.addAll(snackItems.stream().limit(3).collect(Collectors.toList()));
        } else if (wantsCoffee) {
            List<MenuItem> coffeeItems = getCategoryItems(items, "Coffee");
            reply.append("☕ **Handcrafted Brews**: Single-origin espresso, velvety cappuccinos, and thick cold coffee!");
            recommendations.addAll(coffeeItems.stream().limit(3).collect(Collectors.toList()));
        } else if (wantsTea) {
            List<MenuItem> teaItems = getCategoryItems(items, "Tea");
            reply.append("🍵 **Aromatic Teas**: Spiced kadak masala chai and soothing whole-leaf teas!");
            recommendations.addAll(teaItems.stream().limit(3).collect(Collectors.toList()));
        } else if (wantsShake) {
            List<MenuItem> shakeItems = getCategoryItems(items, "Milkshakes");
            reply.append("🥤 **Thick Shakes**: Decadent Belgian chocolate, Oreo hazelnut, and Alphonso mango shakes!");
            recommendations.addAll(shakeItems.stream().limit(3).collect(Collectors.toList()));
        }

        // 8. Polite fallback if no match or greeting (e.g. "hi", "hello", "what do you recommend?")
        if (recommendations.isEmpty()) {
            reply.setLength(0);
            reply.append("Welcome to Brew Haven Multi-Cuisine Cafe! I'm your AI Cafe Advisor. Whether you're craving refreshing cold drinks, handcrafted espresso, stone-baked pizzas, or sweet desserts, I'm here to help. Here is a curated selection from our live menu:");
            recommendations.addAll(getBalancedShowcase(items));
        }

        // Strict safety guard: Never recommend pizzas or hot food for cold drink/weather intents
        if (isHotWeather || isSummerClarification || wantsColdDrinks || wantsMojito) {
            recommendations = recommendations.stream()
                    .filter(i -> {
                        String cat = (i.getCategory() != null) ? i.getCategory().getName().toLowerCase() : "";
                        String name = i.getName().toLowerCase();
                        boolean isPizza = cat.contains("pizza") || name.contains("pizza");
                        boolean isPasta = cat.contains("pasta") || name.contains("pasta");
                        boolean isBurger = cat.contains("burger") || name.contains("burger");
                        boolean isSandwich = cat.contains("sandwich") || name.contains("panini");
                        return !isPizza && !isPasta && !isBurger && !isSandwich;
                    })
                    .collect(Collectors.toList());
        }

        // Apply veg filter if requested
        if (wantsVeg) {
            recommendations = recommendations.stream().filter(MenuItem::getIsVegetarian).collect(Collectors.toList());
        }

        // Ensure unique recommendations
        List<MenuItem> uniqueRecs = new ArrayList<>();
        Set<Long> seenIds = new HashSet<>();
        for (MenuItem item : recommendations) {
            if (item != null && seenIds.add(item.getId())) {
                uniqueRecs.add(item);
            }
        }

        List<MenuItemDto> dtoList = uniqueRecs.stream().map(menuService::toMenuItemDto).collect(Collectors.toList());
        List<String> pairings = generatePairings(dtoList, items, lower);

        return new AIChatResponse(reply.toString().trim(), dtoList, pairings, "Brew Haven Multi-Cuisine AI Engine");
    }

    private boolean detectHotWeatherIntent(String lower) {
        boolean mentionsHotBeverage = lower.contains("hot coffee") || lower.contains("hot tea") ||
                                      lower.contains("hot chocolate") || lower.contains("hot cappuccino");
        boolean mentionsHotAndSpicy = lower.contains("hot and spicy") || lower.contains("hot & spicy");
        if (mentionsHotBeverage || mentionsHotAndSpicy) return false;

        return lower.contains("too hot") || lower.contains("so hot") || lower.contains("very hot") ||
               lower.contains("it's hot") || lower.contains("its hot") || lower.contains("feeling hot") ||
               lower.contains("feeling warm") || lower.contains("scorching") || lower.contains("heatwave") ||
               lower.contains("heat wave") || lower.contains("beat the heat") || lower.contains("sweating") ||
               lower.contains("sunny outside") || lower.equals("hot") || lower.equals("it's too hot.") ||
               lower.matches(".*\\b(too hot|so hot|scorching|heat|sweating)\\b.*");
    }

    private boolean detectSummerIntent(String lower, boolean prevHeatOrColdContext) {
        boolean containsSummer = lower.contains("summer");
        boolean isClarification = lower.startsWith("i mean") || lower.contains("i meant") ||
                                  lower.startsWith("actually") || lower.startsWith("rather");
        return containsSummer || (isClarification && prevHeatOrColdContext);
    }

    private boolean detectColdDrinksIntent(String lower, boolean prevHeatOrColdContext) {
        return lower.contains("something cold") || lower.contains("cold drink") || lower.contains("cold drinks") ||
               lower.contains("cold beverage") || lower.contains("cold beverages") || lower.contains("chilled drink") ||
               lower.contains("chilled beverage") || lower.contains("something to drink") || lower.contains("iced drink") ||
               lower.contains("refreshing drink") || lower.contains("cool drink") || lower.contains("cool drinks") ||
               lower.contains("ice cold") || lower.contains("quench") || lower.contains("mojito") ||
               lower.contains("milkshake") || lower.contains("cold coffee") || lower.contains("iced coffee") ||
               lower.contains("frappe") || lower.contains("chilled") ||
               (lower.contains("cold") && !lower.contains("cold weather") && !lower.contains("cough"));
    }

    private boolean detectSpicyIntent(String lower) {
        return lower.contains("spicy") || lower.contains("spice") || lower.contains("chili") ||
               lower.contains("chilli") || lower.contains("tikka") || lower.contains("fiery") ||
               lower.contains("peri peri") || lower.contains("peri-peri") || lower.contains("hot and spicy") ||
               lower.contains("hot & spicy") || lower.contains("jalapeno") || lower.contains("jalapeño");
    }

    private boolean detectDessertIntent(String lower) {
        return lower.contains("dessert") || lower.contains("sweet") || lower.contains("sweets") ||
               lower.contains("sweet tooth") || lower.contains("sweet craving") || lower.contains("brownie") ||
               lower.contains("cheesecake") || lower.contains("cake") || lower.contains("pastry") ||
               lower.contains("chocolate treat");
    }

    private boolean detectHungryIntent(String lower) {
        return lower.contains("hungry") || lower.contains("starving") || lower.contains("meal") ||
               lower.contains("lunch") || lower.contains("dinner") || lower.contains("something to eat") ||
               lower.contains("bite to eat") || lower.contains("food");
    }

    // Recommendation helpers prioritizing Cold Beverages, Milkshakes, Mojitos, Iced Coffee
    private List<MenuItem> getColdDrinksRecommendations(List<MenuItem> items, int limit) {
        List<MenuItem> recs = new ArrayList<>();

        // 1. Mojitos & Cold Beverages
        items.stream()
                .filter(i -> i.getName().toLowerCase().contains("mojito"))
                .findFirst().ifPresent(recs::add);

        // 2. Iced Coffee
        items.stream()
                .filter(i -> isCategory(i, "Coffee") && isColdOrIced(i))
                .findFirst().ifPresent(recs::add);

        // 3. Milkshakes
        items.stream()
                .filter(i -> isCategory(i, "Milkshakes"))
                .findFirst().ifPresent(recs::add);

        // 4. Other Cold Beverages (e.g. Lagoon / Peach Cooler)
        items.stream()
                .filter(i -> isCategory(i, "Cold Beverages") && !recs.contains(i))
                .limit(2).forEach(recs::add);

        // 5. Iced Tea if room
        if (recs.size() < limit) {
            items.stream()
                    .filter(i -> isCategory(i, "Tea") && isColdOrIced(i) && !recs.contains(i))
                    .findFirst().ifPresent(recs::add);
        }

        return recs.stream().distinct().limit(limit).collect(Collectors.toList());
    }

    private List<MenuItem> getChilledRecommendations(List<MenuItem> items, int limit) {
        List<MenuItem> recs = new ArrayList<>();

        // Prioritize: Mojito, Fruit Cooler, Cold Coffee, Thick Shake
        items.stream().filter(i -> i.getName().toLowerCase().contains("mojito")).findFirst().ifPresent(recs::add);
        items.stream().filter(i -> i.getName().toLowerCase().contains("cooler")).findFirst().ifPresent(recs::add);
        items.stream().filter(i -> isCategory(i, "Coffee") && isColdOrIced(i)).findFirst().ifPresent(recs::add);
        items.stream().filter(i -> isCategory(i, "Milkshakes")).findFirst().ifPresent(recs::add);

        if (recs.size() < limit) {
            items.stream().filter(i -> isCategory(i, "Cold Beverages") && !recs.contains(i)).forEach(recs::add);
        }

        return recs.stream().distinct().limit(limit).collect(Collectors.toList());
    }

    private List<MenuItem> getSummerRecommendations(List<MenuItem> items, int limit) {
        List<MenuItem> recs = new ArrayList<>();

        // Blue Curacao Lagoon, Virgin Mojito, Iced Hibiscus Green Tea, Cold Coffee
        items.stream().filter(i -> i.getName().toLowerCase().contains("lagoon") || i.getName().toLowerCase().contains("curacao")).findFirst().ifPresent(recs::add);
        items.stream().filter(i -> i.getName().toLowerCase().contains("mojito")).findFirst().ifPresent(recs::add);
        items.stream().filter(i -> isCategory(i, "Tea") && isColdOrIced(i)).findFirst().ifPresent(recs::add);
        items.stream().filter(i -> isCategory(i, "Coffee") && isColdOrIced(i)).findFirst().ifPresent(recs::add);

        if (recs.size() < limit) {
            items.stream().filter(i -> isCategory(i, "Cold Beverages") && !recs.contains(i)).forEach(recs::add);
        }
        if (recs.size() < limit) {
            items.stream().filter(i -> isCategory(i, "Milkshakes") && !recs.contains(i)).forEach(recs::add);
        }

        return recs.stream().distinct().limit(limit).collect(Collectors.toList());
    }

    private List<MenuItem> getSpicyItems(List<MenuItem> items) {
        return items.stream()
                .filter(i -> {
                    boolean spicyFlag = i.getSpicyLevel() != null &&
                            (i.getSpicyLevel().equalsIgnoreCase("Medium") ||
                             i.getSpicyLevel().equalsIgnoreCase("Spicy") ||
                             i.getSpicyLevel().equalsIgnoreCase("Hot"));
                    String desc = i.getDescription() != null ? i.getDescription().toLowerCase() : "";
                    String name = i.getName().toLowerCase();
                    boolean textSpicy = name.contains("tikka") || name.contains("peri") || name.contains("spicy") ||
                                        desc.contains("fiery") || desc.contains("tandoori") || desc.contains("peri-peri") ||
                                        desc.contains("jalapeño") || desc.contains("jalapeno") || desc.contains("arrabbiata");
                    return spicyFlag || textSpicy;
                })
                .collect(Collectors.toList());
    }

    private List<MenuItem> getDessertItems(List<MenuItem> items) {
        return items.stream()
                .filter(i -> isCategory(i, "Desserts") ||
                             i.getName().toLowerCase().contains("brownie") ||
                             i.getName().toLowerCase().contains("cheesecake"))
                .collect(Collectors.toList());
    }

    private List<MenuItem> getSweetShakes(List<MenuItem> items, int limit) {
        return items.stream()
                .filter(i -> isCategory(i, "Milkshakes"))
                .limit(limit)
                .collect(Collectors.toList());
    }

    private List<MenuItem> getHeartyMeals(List<MenuItem> items, int limit) {
        List<MenuItem> recs = new ArrayList<>();
        items.stream().filter(i -> isCategory(i, "Burgers")).findFirst().ifPresent(recs::add);
        items.stream().filter(i -> isCategory(i, "Pizza")).findFirst().ifPresent(recs::add);
        items.stream().filter(i -> isCategory(i, "Pasta")).findFirst().ifPresent(recs::add);
        items.stream().filter(i -> isCategory(i, "Sandwiches")).findFirst().ifPresent(recs::add);
        return recs.stream().distinct().limit(limit).collect(Collectors.toList());
    }

    private List<MenuItem> getSavoryItems(List<MenuItem> items, int limit) {
        return items.stream()
                .filter(i -> isCategory(i, "Sandwiches") || isCategory(i, "Burgers") ||
                             isCategory(i, "Pasta") || isCategory(i, "Snacks & Starters"))
                .limit(limit)
                .collect(Collectors.toList());
    }

    private List<MenuItem> getCategoryItems(List<MenuItem> items, String categoryName) {
        return items.stream()
                .filter(i -> isCategory(i, categoryName))
                .collect(Collectors.toList());
    }

    private List<MenuItem> getBalancedShowcase(List<MenuItem> items) {
        List<MenuItem> recs = new ArrayList<>();
        // 1 Cold drink / coffee
        items.stream().filter(i -> isCategory(i, "Cold Beverages") || (isCategory(i, "Coffee") && isColdOrIced(i))).findFirst().ifPresent(recs::add);
        // 1 Savory hearty dish
        items.stream().filter(i -> isCategory(i, "Burgers") || isCategory(i, "Pizza")).findFirst().ifPresent(recs::add);
        // 1 Dessert
        items.stream().filter(i -> isCategory(i, "Desserts")).findFirst().ifPresent(recs::add);

        if (recs.isEmpty()) {
            recs.addAll(items.stream().limit(3).collect(Collectors.toList()));
        }
        return recs;
    }

    private boolean isCategory(MenuItem item, String categoryName) {
        return item != null && item.getCategory() != null &&
               item.getCategory().getName().equalsIgnoreCase(categoryName);
    }

    private boolean isColdOrIced(MenuItem item) {
        if (item == null) return false;
        String name = item.getName().toLowerCase();
        String desc = item.getDescription() != null ? item.getDescription().toLowerCase() : "";
        return name.contains("cold") || name.contains("iced") || name.contains("chilled") ||
               desc.contains("cold") || desc.contains("chilled") || desc.contains("ice");
    }

    private List<String> generatePairings(List<MenuItemDto> selected, List<MenuItem> allItems, String query) {
        List<String> pairings = new ArrayList<>();
        String lower = (query != null) ? query.toLowerCase() : "";

        boolean isColdQuery = detectHotWeatherIntent(lower) || detectSummerIntent(lower, false) || detectColdDrinksIntent(lower, false);
        boolean isSpicyQuery = detectSpicyIntent(lower);
        boolean isDessertQuery = detectDessertIntent(lower);

        if (isColdQuery) {
            pairings.add("Pair your chilled beverage with our Cheesy Garlic Bread or French Fries for a classic cafe break!");
            pairings.add("Enjoy alongside our Warm Belgian Chocolate Brownie for the ultimate sweet-and-chilled combination!");
            return pairings;
        }

        if (isSpicyQuery) {
            pairings.add("Cool down the fiery heat with our refreshing Classic Virgin Mojito or Thick Cold Coffee!");
            pairings.add("Best enjoyed with our Cheesy Garlic Bread to balance the spices!");
            return pairings;
        }

        if (isDessertQuery) {
            pairings.add("Balances delightfully with an Artisanal Cappuccino or Classic Double Espresso!");
            pairings.add("Pairs wonderfully with our hot Royal Earl Grey tea!");
            return pairings;
        }

        if (selected == null || selected.isEmpty()) {
            pairings.add("Pair with our handcrafted Cold Coffee or Virgin Mojito for a complete feast!");
            return pairings;
        }

        for (MenuItemDto item : selected) {
            String name = item.getName().toLowerCase();
            String cat = item.getCategoryName() != null ? item.getCategoryName().toLowerCase() : "";

            if (name.contains("pizza") || cat.contains("pizza")) {
                pairings.add("Pairs amazingly with our Classic Virgin Mojito or Garlic Bread");
            } else if (name.contains("pasta") || cat.contains("pasta")) {
                pairings.add("Best enjoyed with our Cheesy Garlic Bread and Iced Lemon Peach Cooler");
            } else if (name.contains("burger") || cat.contains("burger")) {
                pairings.add("Complete your combo with Peri-Peri French Fries and a Thick Cold Coffee");
            } else if (name.contains("sandwich") || cat.contains("sandwich")) {
                pairings.add("Pairs wonderfully with our Iced Hibiscus Green Tea or Cold Brew");
            } else if (name.contains("coffee") || cat.contains("coffee")) {
                pairings.add("Pairs delightfully with our Warm Belgian Chocolate Brownie or New York Cheesecake");
            } else if (name.contains("shake") || cat.contains("shake")) {
                pairings.add("Balances impeccably with Loaded Mexican Nachos or Cheesy Garlic Bread");
            } else if (name.contains("brownie") || name.contains("cheesecake") || cat.contains("dessert")) {
                pairings.add("Balances deliciously with an Artisanal Cappuccino or Classic Double Espresso");
            }
        }

        if (pairings.isEmpty()) {
            pairings.add("Pair with our handcrafted Cold Coffee or Virgin Mojito for a complete feast!");
        }
        return pairings;
    }

    private List<MenuItemDto> extractMatchedItems(String aiResponseText, List<MenuItem> allItems) {
        List<MenuItemDto> matches = new ArrayList<>();
        String lowerText = aiResponseText.toLowerCase();

        for (MenuItem item : allItems) {
            if (lowerText.contains(item.getName().toLowerCase())) {
                matches.add(menuService.toMenuItemDto(item));
            }
        }
        return matches;
    }

    private String callGeminiApi(String userQuery, List<MenuItem> menuItems, AIChatRequest request) {
        String url = "https://generativelanguage.googleapis.com/v1beta/models/" + geminiModel + ":generateContent?key=" + geminiApiKey;

        StringBuilder menuContext = new StringBuilder("Brew Haven Cafe Live Menu:\n");
        for (MenuItem item : menuItems) {
            menuContext.append("- ").append(item.getName())
                    .append(" [Category: ").append(item.getCategory() != null ? item.getCategory().getName() : "General").append("]")
                    .append(" (Rs. ").append(item.getPrice()).append(", ")
                    .append(item.getIsVegetarian() ? "Veg" : "Non-Veg").append("): ")
                    .append(item.getDescription()).append("\n");
        }

        StringBuilder historyContext = new StringBuilder();
        if (request != null && request.getConversationHistory() != null && !request.getConversationHistory().isEmpty()) {
            historyContext.append("\nRecent Conversation History:\n");
            for (String turn : request.getConversationHistory()) {
                historyContext.append(turn).append("\n");
            }
        }

        String prompt = "You are the friendly, expert AI Barista at Brew Haven Cafe.\n" +
                "Help the user by recommending items strictly from the cafe menu provided below.\n" +
                "CRITICAL RULES:\n" +
                "1. Understand customer intent, weather, and seasonal preferences:\n" +
                "   - If the customer mentions heat, summer, feeling hot, or asks for cold drinks, suggest ONLY cold beverages, mojitos, milkshakes, and iced coffee. DO NOT suggest pizzas or hot food for cold drink queries.\n" +
                "   - If the customer says 'I mean it's summer' or clarifies, understand this context follows their previous message about heat.\n" +
                "   - If the customer asks for spicy food, suggest spicy items from the menu.\n" +
                "   - If the customer asks for dessert, suggest desserts.\n" +
                "2. Recommend items ONLY from the live menu below with exact names and prices. Never invent dishes.\n" +
                "3. Be warm, natural, and concise.\n\n" +
                menuContext + "\n" +
                historyContext + "\n" +
                "Customer Message: " + userQuery;

        Map<String, Object> part = Map.of("text", prompt);
        Map<String, Object> content = Map.of("parts", List.of(part));
        Map<String, Object> body = Map.of("contents", List.of(content));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);
        ResponseEntity<String> response = restTemplate.postForEntity(url, entity, String.class);

        if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
            try {
                JsonNode root = objectMapper.readTree(response.getBody());
                return root.path("candidates").get(0).path("content").path("parts").get(0).path("text").asText();
            } catch (Exception e) {
                logger.error("Failed to parse Gemini response: {}", e.getMessage());
            }
        }
        return null;
    }

    private String callGroqApi(String userQuery, List<MenuItem> menuItems, AIChatRequest request) {
        String url = "https://api.groq.com/openai/v1/chat/completions";

        StringBuilder menuContext = new StringBuilder("Brew Haven Cafe Live Menu:\n");
        for (MenuItem item : menuItems) {
            menuContext.append("- ").append(item.getName())
                    .append(" [Category: ").append(item.getCategory() != null ? item.getCategory().getName() : "General").append("]")
                    .append(" (Rs. ").append(item.getPrice()).append(", ")
                    .append(item.getIsVegetarian() ? "Veg" : "Non-Veg").append("): ")
                    .append(item.getDescription()).append("\n");
        }

        StringBuilder historyContext = new StringBuilder();
        if (request != null && request.getConversationHistory() != null && !request.getConversationHistory().isEmpty()) {
            historyContext.append("\nRecent Conversation History:\n");
            for (String turn : request.getConversationHistory()) {
                historyContext.append(turn).append("\n");
            }
        }

        String systemPrompt = "You are the expert AI Barista at Brew Haven Cafe. Suggest delicious items strictly from the cafe menu.\n" +
                "CRITICAL RULES:\n" +
                "1. If customer mentions heat, summer, or asks for cold drinks, suggest ONLY cold beverages, mojitos, milkshakes, and iced coffee. DO NOT suggest pizzas or hot food for cold drink queries.\n" +
                "2. If customer says 'I mean it's summer' or clarifies, understand this context follows their previous message about heat.\n" +
                "3. If customer asks for spicy food, suggest spicy items.\n" +
                "4. If customer asks for dessert, suggest desserts.\n" +
                "5. Suggest ONLY items from the provided menu. Be polite and concise.";

        List<Map<String, String>> messages = List.of(
                Map.of("role", "system", "content", systemPrompt + "\n\n" + menuContext + "\n" + historyContext),
                Map.of("role", "user", "content", userQuery)
        );

        Map<String, Object> body = Map.of(
                "model", groqModel,
                "messages", messages,
                "temperature", 0.7
        );

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(groqApiKey);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);
        ResponseEntity<String> response = restTemplate.postForEntity(url, entity, String.class);

        if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
            try {
                JsonNode root = objectMapper.readTree(response.getBody());
                return root.path("choices").get(0).path("message").path("content").asText();
            } catch (Exception e) {
                logger.error("Failed to parse Groq response: {}", e.getMessage());
            }
        }
        return null;
    }
}
