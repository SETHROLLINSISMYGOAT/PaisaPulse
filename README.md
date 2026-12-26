# PaisaPulse Ledger <img width="266" height="255" alt="Screenshot (674)" src="https://github.com/user-attachments/assets/f219d7a8-6d0f-4ec0-829d-13f0caf62f06" />


PaisaPulse Ledger is a modern, privacy-focused automated expense tracker for Android. It listens for financial transaction SMS messages and notifications, categorizes spending using an AI-powered Spring Boot backend service, and maintains a clean local ledger with an offline-first fallback.

---

## 🚀 Features

- **Automated Expense Tracking:** Intercepts transaction SMS messages and banking notifications in the background using `WorkManager`.
- **AI Categorization (Spring Boot Backend):** Uses a Spring Boot service integrated with Gemini AI to parse merchant details, amounts, and categories.
- **Offline Heuristic Fallback:** If the network is unavailable or the backend fails, an on-device regex engine parses expenses locally so no transaction is ever lost.
- **Budgeting & Visual Analytics:** Monthly budget progress bars, category breakdown charts, and spending breakdown mix.
- **Biometric Security:** Fingerprint / Face unlock protection using Android Biometrics.
- **CSV Data Export:** Export full transaction history anytime.

App ScreenShots

<img width="388" height="868" alt="Screenshot (675)" src="https://github.com/user-attachments/assets/68f13536-7f99-412c-8199-f6ff9adad54d" />
<img width="380" height="836" alt="Screenshot (677)" src="https://github.com/user-attachments/assets/0c1cd76f-ff49-489a-b929-f5cc0efaab9f" />

<img width="384" height="884" alt="Screenshot (678)" src="https://github.com/user-attachments/assets/3b801799-65f4-4342-b7c9-c472b3c322f3" />
<img width="394" height="865" alt="Screenshot (679)" src="https://github.com/user-attachments/assets/1579c813-dee1-47b5-b8e4-a0fd16ad45ee" />
---

## 🛠️ Tech Stack

### Android App
- **Language:** Kotlin
- **UI:** Jetpack Compose (Material 3)
- **Database:** Room DB (SQLite)
- **Concurrency & Async:** Kotlin Coroutines & Flow
- **Background Tasks:** Android WorkManager
- **Dependency Injection:** Dagger Hilt
- **Networking:** Retrofit2 & OkHttp3

### Backend Service (Spring Boot 3)
- **Framework:** Java 17 / 21, Spring Boot 3.x (Spring Web)
- **AI Integration:** Google Gemini AI API
- **Deployment:** Docker & Render 

---

## 🔌 API Specification

### Endpoint: `POST /api/v1/process`

**Headers:**
```http
X-Device-Token: <YOUR_SECURE_DEVICE_TOKEN>
Content-Type: application/json
```

**Request Body:**
```json
{
  "raw_sms": "HDFC Bank: Rs 500.00 debited for UPI payment to Zomato on 26-Dec-26.",
  "device_id": "a1b2c3d4e5f6",
  "source": "sms",
  "received_date": "2026-12-26"
}
```

**Response Body (200 OK):**
```json
{
  "amount": 500.0,
  "merchant": "Zomato",
  "category": "Food & Dining",
  "is_debit": true,
  "date": "2026-12-26",
  "confidence_score": 0.95
}
```

---

## ⚙️ Spring Boot Backend Setup & Deployment

### 1. Environment Variables

Set the following environment variables in your server configuration or `.env` file:

```env
PORT=8080
DEVICE_API_TOKEN=your_shared_device_api_token
GEMINI_API_KEY=your_google_gemini_api_key
```

### 2. Spring Boot Implementation Code Example

**Controller (`TransactionController.java`):**
```java
@RestController
@RequestMapping("/api/v1")
public class TransactionController {

    private final CategorizationService categorizationService;

    @Value("${device.api.token}")
    private String expectedToken;

    public TransactionController(CategorizationService categorizationService) {
        this.categorizationService = categorizationService;
    }

    @PostMapping("/process")
    public ResponseEntity<TransactionResponse> processTransaction(
            @RequestHeader("X-Device-Token") String deviceToken,
            @RequestBody TransactionRequest request) {

        if (!expectedToken.equals(deviceToken)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        TransactionResponse response = categorizationService.categorize(request.getRaw_sms());
        return ResponseEntity.ok(response);
    }
}
```

### 3. Docker Deployment (`Dockerfile`)

```dockerfile
FROM eclipse-temurin:17-jdk-alpine AS build
WORKDIR /app
COPY . .
RUN ./gradlew bootJar --no-daemon

FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
COPY --from=build /app/build/libs/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
```

### 4. Deploying to Render / Railway / AWS
1. Push your Spring Boot repository to GitHub.
2. Create a new Web Service on **Render**.
3. Select Docker or Java environment.
4. Add environment variables: `DEVICE_API_TOKEN` and `GEMINI_API_KEY`.
5. Set start command or container port to `8080`.

---

## 📱 Mobile App Setup

Add these keys to your `local.properties` file in Android Studio:

```properties
API_BASE_URL=https://your-spring-boot-app.onrender.com/
DEVICE_API_TOKEN=your_shared_device_api_token
```

To run locally using an emulator connected to your localhost Spring Boot app:

```properties
API_BASE_URL=http://10.0.2.2:8080/
DEVICE_API_TOKEN=your_shared_device_api_token
```

---

## 🧪 Testing

Run unit tests via Gradle:

```bash
./gradlew test
```
