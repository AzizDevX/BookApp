# BookApp 📚

Modern bilingual (**English & French**) Android Book Store platform built with **Kotlin + XML (Material 3)**.

## 👥 Team Structure
- **User App (Android - Kotlin + XML)**: Authentication (Email, Google Sign-In, Face ID/Biometric), Storefront, Cart (Panier), Credit Card / COD Checkout, Order History & Live Tracking, Profile & Settings.
- **Admin Dashboard**: Book management, order management, and live status updates (`Pending` → `Processing` → `Shipped` → `Delivered` / `Livrée`).
- **Middleware / Backend**: Shared API / database syncing books, users, and order statuses.

---

## 🎨 Shared Design System (User App + Admin Dashboard)

| Token | Hex | Usage |
| :--- | :--- | :--- |
| **Primary (Deep Navy)** | `#141E61` | Headers, Hero Banner, Face ID & Pay buttons, active navigation |
| **Accent (Warm Orange)** | `#F59316` | Primary CTAs (`Login`, `Shop Now`, `Add to Cart`, `Checkout`), active timeline dots |
| **Background** | `#F7F8FC` | Screen canvas |
| **Surface / Card** | `#FFFFFF` | Cards & sheets (`14dp–16dp` corner radius) |
| **Status: Pending** | `#6C757D` (bg `#F1F3F5`) | Order pending |
| **Status: Processing** | `#E67E22` (bg `#FFF3E0`) | Order being prepared |
| **Status: Shipped** | `#1976D2` (bg `#E3F2FD`) | Order shipped |
| **Status: Delivered** | `#2E7D32` (bg `#E8F5E9`) | Order delivered (`Livrée`) |
| **Status: Cancelled** | `#C62828` (bg `#FFEBEE`) | Order cancelled |

---

## 🚀 Getting Started
1. Clone the repository:
   ```bash
   git clone https://github.com/AzizDevX/BookApp.git
   ```
2. Open the folder in **Android Studio**.
3. Let Gradle sync (`local.properties` will be generated automatically with your local Android SDK path).
4. Run on an Android emulator or physical device (`minSdk 24`).
