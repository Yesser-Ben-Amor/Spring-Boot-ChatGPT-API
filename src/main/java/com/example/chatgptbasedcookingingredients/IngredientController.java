package com.example.chatgptbasedcookingingredients;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;
import java.util.*;

@RestController
@RequestMapping("/ingredients")
@CrossOrigin(origins = "http://localhost:8080")
public class IngredientController {

    @Value("${openai.api.key}")
    private String apiKey;

    private final RestTemplate restTemplate;

    public IngredientController(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    @GetMapping("/test")
    public String testEndpoint() {
        return "IngredientController funktioniert! Zeit: " + new Date();
    }

    @PostMapping("/analyze")
    public AnalysisResult analyzeIngredients(@RequestBody IngredientsRequest request) {
        System.out.println("=== 🎯 ANALYSE ENDPOINT AUFGERUFEN ===");
        System.out.println("Zutaten: " + request.getIngredients());

        // 1. Vereinfachten Prompt erstellen
        String prompt = "Analysiere diese Zutaten: " + request.getIngredients() + "\n\n" +
                "Gib eine kurze Antwort in diesem Format:\n" +
                "KATEGORIE: [vegan/vegetarisch/regular]\n" +
                "REZEPT: [Rezeptname]\n" +
                "KALORIEN: [Zahl] kcal\n" +
                "ZUBEREITUNG: [Schritt-für-Schritt Anleitung]\n" +
                "ANALYSE: [Kurze Begründung]";

        try {
            // 2. ChatGPT API aufrufen
            System.out.println("🤖 Sende Prompt an ChatGPT...");
            String chatGPTResponse = callChatGPTAPI(prompt);
            System.out.println("🤖 ChatGPT Antwort: " + chatGPTResponse);

            // 3. Response parsen
            AnalysisResult result = parseChatGPTResponse(chatGPTResponse, request.getIngredients());
            System.out.println("✅ Ergebnis: " + result);
            return result;

        } catch (Exception e) {
            System.err.println("❌ Fehler: " + e.getMessage());
            return createFallbackResponse(request.getIngredients());
        }
    }

    private String callChatGPTAPI(String prompt) {
        String apiUrl = "https://api.openai.com/v1/chat/completions";

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(apiKey);

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("model", "gpt-3.5-turbo");

        Map<String, String> message = new HashMap<>();
        message.put("role", "user");
        message.put("content", prompt);

        requestBody.put("messages", new Map[]{message});
        requestBody.put("max_tokens", 600);
        requestBody.put("temperature", 0.7);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);

        ResponseEntity<Map> response = restTemplate.exchange(apiUrl, HttpMethod.POST, entity, Map.class);

        Map<String, Object> responseBody = response.getBody();
        if (responseBody != null && responseBody.containsKey("choices")) {
            List<Map<String, Object>> choices = (List<Map<String, Object>>) responseBody.get("choices");
            if (!choices.isEmpty()) {
                Map<String, Object> firstChoice = choices.get(0);
                Map<String, String> messageResponse = (Map<String, String>) firstChoice.get("message");
                return messageResponse.get("content");
            }
        }
        throw new RuntimeException("Unerwartetes Antwortformat von der OpenAI API.");
    }

    private AnalysisResult parseChatGPTResponse(String response, String originalIngredients) {
        // Default-Werte
        String category = "vegan";
        String recipeName = "Leckeres Gericht";
        String preparation = createDefaultPreparation(originalIngredients);
        String calories = estimateCalories(originalIngredients);
        String analysis = "Basierend auf den Zutaten: " + originalIngredients;

        try {
            System.out.println("🔍 Starte Parsing der Antwort...");

            // Teile die Antwort in Zeilen auf
            String[] lines = response.split("\n");
            Map<String, String> sections = new HashMap<>();
            String currentSection = null;
            StringBuilder currentContent = new StringBuilder();

            for (String line : lines) {
                String trimmedLine = line.trim();
                if (trimmedLine.isEmpty()) continue;

                // Prüfe ob diese Zeile einen neuen Abschnitt startet
                String section = detectSection(trimmedLine);
                if (section != null) {
                    // Speichere vorherigen Abschnitt
                    if (currentSection != null) {
                        sections.put(currentSection, currentContent.toString().trim());
                    }
                    // Starte neuen Abschnitt
                    currentSection = section;
                    currentContent = new StringBuilder();
                    String content = extractSectionContent(trimmedLine, section);
                    if (!content.isEmpty()) {
                        currentContent.append(content);
                    }
                } else if (currentSection != null) {
                    // Füge zur aktuellen Sektion hinzu
                    currentContent.append(" ").append(trimmedLine);
                }
            }

            // Letzte Sektion speichern
            if (currentSection != null) {
                sections.put(currentSection, currentContent.toString().trim());
            }

            // Extrahiere Werte aus den Sektionen
            if (sections.containsKey("KATEGORIE")) {
                category = cleanCategory(sections.get("KATEGORIE"));
            }
            if (sections.containsKey("REZEPT")) {
                recipeName = sections.get("REZEPT");
            }
            if (sections.containsKey("ZUBEREITUNG")) {
                preparation = formatPreparation(sections.get("ZUBEREITUNG"));
            }
            if (sections.containsKey("KALORIEN")) {
                String caloriesText = sections.get("KALORIEN");
                calories = extractCaloriesFromText(caloriesText);
            }
            if (sections.containsKey("ANALYSE")) {
                analysis = sections.get("ANALYSE");
            }

            System.out.println("✅ Parsing erfolgreich:");
            System.out.println("  - Kategorie: " + category);
            System.out.println("  - Rezept: " + recipeName);
            System.out.println("  - Kalorien: " + calories);
            System.out.println("  - Zubereitung: " + (preparation.length() > 50 ? preparation.substring(0, 50) + "..." : preparation));

        } catch (Exception e) {
            System.err.println("❌ Fehler beim Parsen: " + e.getMessage());
        }

        return new AnalysisResult(category, recipeName, preparation, calories, analysis, originalIngredients);
    }

    private String detectSection(String line) {
        String lowerLine = line.toLowerCase();
        if (lowerLine.startsWith("kategorie:") || lowerLine.contains("kategorie:")) return "KATEGORIE";
        if (lowerLine.startsWith("rezept:") || lowerLine.contains("rezept:")) return "REZEPT";
        if (lowerLine.startsWith("zubereitung:") || lowerLine.contains("zubereitung:")) return "ZUBEREITUNG";
        if (lowerLine.startsWith("kalorien:") || lowerLine.contains("kalorien:") || lowerLine.contains("kcal")) return "KALORIEN";
        if (lowerLine.startsWith("analyse:") || lowerLine.contains("analyse:")) return "ANALYSE";
        return null;
    }

    private String extractSectionContent(String line, String section) {
        String lowerLine = line.toLowerCase();
        String lowerSection = section.toLowerCase() + ":";

        int index = lowerLine.indexOf(lowerSection);
        if (index != -1) {
            return line.substring(index + lowerSection.length()).trim();
        }
        return line.trim();
    }

    private String cleanCategory(String category) {
        String lower = category.toLowerCase();
        if (lower.contains("regular") || lower.contains("fleisch") || lower.contains("fish") || lower.contains("meat")) {
            return "regular";
        } else if (lower.contains("vegetarisch") || lower.contains("vegetarian")) {
            return "vegetarisch";
        } else {
            return "vegan";
        }
    }

    private String extractCaloriesFromText(String text) {
        // Versuche Zahlen aus dem Text zu extrahieren
        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile("\\d+");
        java.util.regex.Matcher matcher = pattern.matcher(text);

        if (matcher.find()) {
            int calories = Integer.parseInt(matcher.group());
            if (calories < 1000) { // Sinnvolle Kalorienzahl
                return calories + " kcal";
            }
        }
        return estimateCalories(text);
    }

    private String estimateCalories(String ingredients) {
        String lower = ingredients.toLowerCase();
        if (lower.matches(".*\\b(huhn|rind|schwein|fleisch|wurst|salami|fisch|lachs|thunfisch)\\b.*")) {
            return "450-600 kcal";
        } else if (lower.matches(".*\\b(käse|milch|butter|ei|joghurt|quark|sahne)\\b.*")) {
            return "350-500 kcal";
        } else {
            return "250-400 kcal";
        }
    }

    private String createDefaultPreparation(String ingredients) {
        return "1. Alle Zutaten waschen und vorbereiten\n" +
                "2. " + ingredients + " nach Belieben kombinieren\n" +
                "3. Bei mittlerer Hitze garen bis alles gar ist\n" +
                "4. Mit Gewürzen abschmecken und heiß servieren\n" +
                "5. Guten Appetit!";
    }

    private String formatPreparation(String preparation) {
        // Füge Zeilenumbrüche für bessere Lesbarkeit hinzu
        return preparation.replace(". ", ".\n")
                .replace("1.", "\n1.")
                .replace("2.", "\n2.")
                .replace("3.", "\n3.")
                .replace("4.", "\n4.")
                .replace("5.", "\n5.");
    }

    private AnalysisResult createFallbackResponse(String ingredients) {
        String lower = ingredients.toLowerCase();
        String category, recipeName, preparation, calories, analysis;

        if (lower.matches(".*\\b(huhn|rind|schwein|fleisch|wurst|salami|fisch|lachs|thunfisch)\\b.*")) {
            category = "regular";
            recipeName = "Herzhaftes Pfannengericht";
            preparation = createDefaultPreparation(ingredients);
            calories = "480 kcal";
            analysis = "Enthält Fleisch oder Fisch - proteinreiche Mahlzeit";
        } else if (lower.matches(".*\\b(käse|milch|butter|ei|joghurt|quark|sahne)\\b.*")) {
            category = "vegetarisch";
            recipeName = "Cremiges Vegetarisches Gericht";
            preparation = createDefaultPreparation(ingredients);
            calories = "380 kcal";
            analysis = "Vegetarisch mit tierischen Produkten - ausgewogene Mahlzeit";
        } else {
            category = "vegan";
            recipeName = "Pflanzliche Spezialität";
            preparation = createDefaultPreparation(ingredients);
            calories = "320 kcal";
            analysis = "Vegan - gesunde pflanzliche Ernährung";
        }

        return new AnalysisResult(category, recipeName, preparation, calories, analysis, ingredients);
    }

    // === INNERE KLASSEN ===

    public static class IngredientsRequest {
        private String ingredients;

        public String getIngredients() { return ingredients; }
        public void setIngredients(String ingredients) { this.ingredients = ingredients; }
    }

    public static class AnalysisResult {
        private String category;
        private String recipeName;
        private String preparation;
        private String calories;
        private String analysis;
        private String ingredients;

        public AnalysisResult() {}

        public AnalysisResult(String category, String recipeName, String preparation,
                              String calories, String analysis, String ingredients) {
            this.category = category;
            this.recipeName = recipeName;
            this.preparation = preparation;
            this.calories = calories;
            this.analysis = analysis;
            this.ingredients = ingredients;
        }

        // Getter und Setter
        public String getCategory() { return category; }
        public void setCategory(String category) { this.category = category; }
        public String getRecipeName() { return recipeName; }
        public void setRecipeName(String recipeName) { this.recipeName = recipeName; }
        public String getPreparation() { return preparation; }
        public void setPreparation(String preparation) { this.preparation = preparation; }
        public String getCalories() { return calories; }
        public void setCalories(String calories) { this.calories = calories; }
        public String getAnalysis() { return analysis; }
        public void setAnalysis(String analysis) { this.analysis = analysis; }
        public String getIngredients() { return ingredients; }
        public void setIngredients(String ingredients) { this.ingredients = ingredients; }

        @Override
        public String toString() {
            return String.format("AnalysisResult{category='%s', recipeName='%s', calories='%s'}",
                    category, recipeName, calories);
        }
    }
}