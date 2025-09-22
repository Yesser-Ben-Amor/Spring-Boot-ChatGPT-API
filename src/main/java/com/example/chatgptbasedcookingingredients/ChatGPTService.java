package com.example.chatgptbasedcookingingredients;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.*;

@Slf4j
@Service
public class ChatGPTService {

    @Value("${openai.api.key}")
    private String apiKey;

    @Value("${openai.api.url:https://api.openai.com/v1/chat/completions}")
    private String apiUrl;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    public ChatGPTService(RestTemplate restTemplate, ObjectMapper objectMapper) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
    }

    public AnalysisResult analyzeIngredients(String ingredients) {
        log.info("Analysiere Zutaten: {}", ingredients);

        String prompt = createAnalysisPrompt(ingredients);

        try {
            String chatGPTResponse = callChatGPTAPI(prompt);
            return parseChatGPTResponse(chatGPTResponse, ingredients);

        } catch (Exception e) {
            log.error("Fehler bei ChatGPT API Aufruf: {}", e.getMessage());
            return createFallbackResponse(ingredients);
        }
    }

    private String createAnalysisPrompt(String ingredients) {
        return "Du bist ein erfahrener Koch und Ernährungsexperte. " +
                "Analysiere folgende Zutaten und bestimme ob das Gericht vegan, vegetarisch oder regular (mit Fleisch/Fisch) ist.\n\n" +
                "ZUTATEN: " + ingredients + "\n\n" +
                "Antworte NUR in diesem exakten JSON Format:\n" +
                "{\n" +
                "  \"category\": \"vegan|vegetarisch|regular\",\n" +
                "  \"recipe\": \"Ein kreatives Rezept das diese Zutaten verwendet\",\n" +
                "  \"analysis\": \"Kurze Begründung der Kategorie\"\n" +
                "}";
    }

    private String callChatGPTAPI(String prompt) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(apiKey);

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("model", "gpt-3.5-turbo");
        requestBody.put("temperature", 0.7);
        requestBody.put("max_tokens", 1000);

        List<Map<String, String>> messages = new ArrayList<>();
        Map<String, String> message = new HashMap<>();
        message.put("role", "user");
        message.put("content", prompt);
        messages.add(message);

        requestBody.put("messages", messages);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);

        log.debug("Sende Request an ChatGPT API");
        ResponseEntity<String> response = restTemplate.exchange(apiUrl, HttpMethod.POST, entity, String.class);

        if (response.getStatusCode() != HttpStatus.OK) {
            throw new RuntimeException("ChatGPT API returned status: " + response.getStatusCode());
        }

        return response.getBody();
    }

    private AnalysisResult parseChatGPTResponse(String responseBody, String ingredients) {
        try {
            JsonNode root = objectMapper.readTree(responseBody);
            JsonNode choices = root.path("choices");

            if (choices.isEmpty()) {
                throw new RuntimeException("Keine Choices in der Response");
            }

            String content = choices.get(0).path("message").path("content").asText();
            log.debug("ChatGPT Response: {}", content);

            // Versuche JSON zu parsen
            try {
                JsonNode responseJson = objectMapper.readTree(content);
                String category = responseJson.path("category").asText("vegan");
                String recipe = responseJson.path("recipe").asText();
                String analysis = responseJson.path("analysis").asText();

                return new AnalysisResult(category, recipe, analysis, ingredients);

            } catch (Exception e) {
                // Fallback: Manuelles Parsing falls JSON ungültig
                return parseTextResponse(content, ingredients);
            }

        } catch (Exception e) {
            log.error("Fehler beim Parsen der ChatGPT Response: {}", e.getMessage());
            throw new RuntimeException("Konnte ChatGPT Response nicht parsen", e);
        }
    }

    private AnalysisResult parseTextResponse(String text, String ingredients) {
        String category = "vegan";
        String recipe = text;
        String analysis = "Automatische Analyse";

        String[] lines = text.split("\n");
        for (String line : lines) {
            String lowerLine = line.toLowerCase();
            if (lowerLine.contains("kategorie:") || lowerLine.contains("category:")) {
                category = extractCategoryFromLine(line);
            }
        }

        return new AnalysisResult(category, recipe, analysis, ingredients);
    }

    private String extractCategoryFromLine(String line) {
        if (line.toLowerCase().contains("regular") || line.toLowerCase().contains("fleisch") || line.toLowerCase().contains("fish")) {
            return "regular";
        } else if (line.toLowerCase().contains("vegetarisch") || line.toLowerCase().contains("vegetarian")) {
            return "vegetarisch";
        } else {
            return "vegan";
        }
    }

    private AnalysisResult createFallbackResponse(String ingredients) {
        String lowerIngredients = ingredients.toLowerCase();
        String category = determineCategory(lowerIngredients);
        String analysis = createFallbackAnalysis(category, lowerIngredients);
        String recipe = createFallbackRecipe(ingredients, category);

        return new AnalysisResult(category, recipe, analysis, ingredients);
    }

    private String determineCategory(String ingredients) {
        if (ingredients.matches(".*\\b(huhn|rind|schwein|fleisch|wurst|salami|speck|fisch|lachs|thunfisch|meeresfrüchte)\\b.*")) {
            return "regular";
        } else if (ingredients.matches(".*\\b(käse|milch|butter|joghurt|quark|sahne|ei|eier|honig|gelatine)\\b.*")) {
            return "vegetarisch";
        } else {
            return "vegan";
        }
    }

    private String createFallbackAnalysis(String category, String ingredients) {
        switch (category) {
            case "regular":
                return "Enthält Fleisch oder Fisch";
            case "vegetarisch":
                return "Enthält tierische Produkte aber kein Fleisch";
            default:
                return "Rein pflanzliche Zutaten";
        }
    }

    private String createFallbackRecipe(String ingredients, String category) {
        String base = "Einfaches " + getCategoryName(category) + " Gericht mit " + ingredients + ":\n\n";

        switch (category) {
            case "regular":
                return base + "1. Fleisch/Fisch würzen und anbraten\n" +
                        "2. Gemüse hinzufügen und mitdünsten\n" +
                        "3. Mit Gewürzen abschmecken\n" +
                        "4. Heiß servieren - Guten Appetit!";
            case "vegetarisch":
                return base + "1. Alle Zutaten vorbereiten und schneiden\n" +
                        "2. In einer Pfanne oder im Ofen garen\n" +
                        "3. Mit Kräutern und Gewürzen verfeinern\n" +
                        "4. Warm servieren - Guten Appetit!";
            default:
                return base + "1. Pflanzliche Zutaten waschen und schneiden\n" +
                        "2. Schonend zubereiten um Nährstoffe zu erhalten\n" +
                        "3. Mit frischen Kräutern abschmecken\n" +
                        "4. Genießen - Guten Appetit!";
        }
    }

    private String getCategoryName(String category) {
        switch (category) {
            case "regular": return "herzhaftes";
            case "vegetarisch": return "vegetarisches";
            default: return "veganes";
        }
    }

    public static class AnalysisResult {
        private final String category;
        private final String recipe;
        private final String analysis;
        private final String ingredients;

        public AnalysisResult(String category, String recipe, String analysis, String ingredients) {
            this.category = category;
            this.recipe = recipe;
            this.analysis = analysis;
            this.ingredients = ingredients;
        }

        // Getter
        public String getCategory() { return category; }
        public String getRecipe() { return recipe; }
        public String getAnalysis() { return analysis; }
        public String getIngredients() { return ingredients; }
    }
}