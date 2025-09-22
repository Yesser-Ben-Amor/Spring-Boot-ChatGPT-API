// DOM Elemente
let analyzeButton, ingredientsInput, loadingElement, resultElement, resultContent;
console.log("test1 - Script geladen");

// ===== ALLE FUNKTIONEN ZUERST DEFINIEREN =====

async function analyzeIngredients() {
    console.log("test4 - analyzeIngredients gestartet");
    let ingredients = ingredientsInput.value.trim();
    console.log("Zutaten:", ingredients);

    if (!validateInput(ingredients)) {
        console.log("test4.1 - validateInput false");
        return;
    }
    console.log("test4.2 - validateInput true");

    try {
        setLoadingState(true);
        clearResult();
        console.log("test4.3 - Vor API Call");

        let responseData = await callAnalysisAPI(ingredients);
        console.log("test4.4 - API Call erfolgreich");

        displayResult(responseData);
    } catch (error) {
        console.error("test4.5 - Fehler:", error);
        displayError(error);
    } finally {
        setLoadingState(false);
        console.log("test4.6 - Finally Block");
    }
}

function validateInput(ingredients) {
    console.log("test6 - validateInput");
    if (!ingredients) {
        alert('Bitte gib mindestens eine Zutat ein!');
        return false;
    }
    if (ingredients.split(',').length > 10) {
        alert('Bitte beschränke dich auf maximal 10 Zutaten.');
        return false;
    }
    return true;
}

async function callAnalysisAPI(ingredients) {
    console.log("test8 - Vor fetch");

    try {
        const controller = new AbortController();
        const timeoutId = setTimeout(() => controller.abort(), 15000);

        let response = await fetch('/ingredients/analyze', {
            method: 'POST',
            headers: {
                'Content-Type': 'application/json',
            },
            body: JSON.stringify({
                ingredients: ingredients
            }),
            signal: controller.signal
        });

        clearTimeout(timeoutId);
        console.log("test8.1 - Response Status:", response.status);

        if (!response.ok) {
            let errorText = await response.text();
            throw new Error('Serverfehler: ' + response.status + ' - ' + errorText);
        }

        let responseData = await response.json();
        console.log("test8.2 - JSON geparsed:", responseData);
        return responseData;

    } catch (error) {
        console.error("test8.3 - Fetch Fehler:", error);

        if (error.name === 'AbortError') {
            throw new Error('Timeout: Server antwortet nicht innerhalb von 15 Sekunden');
        } else if (error.message.includes('Failed to fetch') || error.message.includes('NetworkError')) {
            throw new Error('Netzwerkfehler: Server nicht erreichbar. Bitte überprüfe deine Internetverbindung.');
        }
        throw error;
    }
}

function displayResult(data) {
    console.log("test9 - displayResult mit Daten:", data);

    let categoryClass = 'category-' + (data.category || 'vegan');
    let categoryText = capitalizeFirstLetter(data.category || 'vegan');
    let calories = data.calories || 'Kalorien nicht verfügbar';
    let recipeName = data.recipeName || 'Kreatives Gericht';
    let preparation = data.preparation || 'Keine Zubereitungsanleitung verfügbar';

    let resultHTML = `
        <div class="ingredients-list">
            <strong>🛒 Eingegebene Zutaten:</strong> ${data.ingredients || 'Keine Zutaten angegeben'}
        </div>
        
        <div class="category-tag ${categoryClass}">
            📋 Kategorie: ${categoryText}
        </div>
        
        <div class="recipe-header">
            <h3>🍽️ ${recipeName}</h3>
        </div>
        
        <div class="calories-info">
            <strong>🔥 Kalorien pro Portion:</strong> ${calories}
        </div>
        
        <div class="preparation-section">
            <h4>👨‍🍳 Zubereitung:</h4>
            <div class="preparation-text">${formatPreparation(preparation)}</div>
        </div>
    `;

    if (data.analysis) {
        resultHTML += `
            <div class="analysis-note">
                <strong>📊 Analyse:</strong> ${data.analysis}
            </div>
        `;
    }

    resultContent.innerHTML = resultHTML;
    resultElement.style.display = 'block';

    // Zum Ergebnis scrollen
    resultElement.scrollIntoView({
        behavior: 'smooth',
        block: 'start'
    });
}

/**
 * Formatiert die Zubereitungsanleitung für bessere Lesbarkeit
 */
function formatPreparation(preparation) {
    // Ersetze Aufzählungszeichen und nummerierte Schritte
    let formatted = preparation
        .replace(/\d+\./g, '<br><strong>$&</strong>') // Nummerierte Schritte
        .replace(/•/g, '<br>•') // Aufzählungspunkte
        .replace(/\n/g, '<br>'); // Zeilenumbrüche

    return formatted || preparation;
}
function displayError(error) {
    let errorMessage = error.message || 'Unbekannter Fehler ist aufgetreten';

    resultContent.innerHTML = `
        <div class="error-message">
            <strong>❌ Fehler:</strong> ${errorMessage}
        </div>
        <div class="error-help">
            <p>Mögliche Lösungen:</p>
            <ul>
                <li>Überprüfe deine Internetverbindung</li>
                <li>Stelle sicher dass der Server läuft</li>
                <li>Versuche es in einigen Minuten erneut</li>
            </ul>
        </div>
    `;
    resultElement.style.display = 'block';
}

function setLoadingState(isLoading) {
    if (isLoading) {
        analyzeButton.disabled = true;
        analyzeButton.textContent = 'Analysiere... ⏳';
        loadingElement.style.display = 'block';
        resultElement.style.display = 'none';
    } else {
        analyzeButton.disabled = false;
        analyzeButton.textContent = 'Rezept generieren ♨️';
        loadingElement.style.display = 'none';
    }
}

function clearResult() {
    resultContent.innerHTML = '';
    resultElement.style.display = 'none';
}

function capitalizeFirstLetter(string) {
    if (!string) return '';
    return string.charAt(0).toUpperCase() + string.slice(1);
}

function handleEnterKey(event, callback) {
    if (event.key === 'Enter' && !event.shiftKey) {
        event.preventDefault();
        callback();
    }
}

function loadExampleIngredients() {
    let examples = [
        "Tomaten, Mozzarella, Basilikum, Olivenöl",
        "Hähnchenbrust, Reis, Paprika, Zwiebeln",
        "Lachs, Brokkoli, Kartoffeln, Zitrone",
        "Avocado, Kidneybohnen, Mais, Tortilla-Chips",
        "Tofu, Sojasauce, Ingwer, Reis",
        "Rindfleisch, Nudeln, Tomatensauce, Käse"
    ];
    let randomExample = examples[Math.floor(Math.random() * examples.length)];
    if (ingredientsInput) {
        ingredientsInput.placeholder = "z.B. " + randomExample + "...";
    }
}

// ===== EVENT LISTENER REGISTRIEREN =====

function initializeApp() {
    console.log("test3 - initializeApp");

    // Elemente selektieren
    analyzeButton = document.getElementById('analyzeButton');
    ingredientsInput = document.getElementById('ingredients');
    loadingElement = document.getElementById('loading');
    resultElement = document.getElementById('result');
    resultContent = document.getElementById('resultContent');

    console.log("Button gefunden:", !!analyzeButton);
    console.log("Input gefunden:", !!ingredientsInput);

    if (!analyzeButton || !ingredientsInput) {
        console.error("❌ Wichtige Elemente nicht gefunden!");
        setTimeout(initializeApp, 100); // Retry after 100ms
        return;
    }

    // Event Listener
    analyzeButton.addEventListener('click', function() {
        console.log("🎯 BUTTON CLICK!");
        analyzeIngredients();
    });

    ingredientsInput.addEventListener('keypress', function(event) {
        handleEnterKey(event, analyzeIngredients);
    });

    // Ctrl+Enter Unterstützung
    ingredientsInput.addEventListener('keydown', function(event) {
        if (event.ctrlKey && event.key === 'Enter') {
            console.log("Ctrl+Enter erkannt!");
            event.preventDefault();
            analyzeIngredients();
        }
    });

    // Focus auf Input field
    ingredientsInput.focus();

    loadExampleIngredients();
    console.log("test3.1 - App initialisiert");
}

// ===== EVENT LISTENER FÜR DOM READY =====

document.addEventListener('DOMContentLoaded', function() {
    console.log("test2 - DOM ready");
    initializeApp();
});

console.log("test5 - Script Ende");