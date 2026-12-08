# BookApp 📚

Modern bilingual (**English & French**) Android Book Store platform built with **Kotlin + XML (Material 3)**, **Room Database**, and **Cloudinary**.

## 👥 Team Structure
- **User App (Android - Kotlin + XML)**:
  - **Authentication**: Email/Password login, Register with **6-digit email verification code** & **60s anti-spam cooldowns**, Google Sign-In, and optional **Face ID / Biometric** login linked securely inside Settings.
  - **Profile & Settings**: Bilingual (`EN` / `FR`), Cloudinary profile photo upload/auto-cleanup/clear, Favorites list, and **Tunisia Shipping Addresses** (all 24 governorates, multiple addresses, atomic default switching).
  - **Storefront, Cart & Orders**: Home, Discover, Book Details, Cart (*Panier*), **Cash on Delivery** checkout, and Order History tracking (`Pending` → `Processing` → `Shipped` → `Delivered`).
- **Admin Dashboard**: Book management, order management, and live status updates.
- **Middleware / Backend**: API layer for syncing books, users, and order statuses.

---

## 🛠️ Tech Stack (User App)
- **Language & UI**: Kotlin, XML, ViewBinding, Material 3, Edge-to-Edge System Bars
- **Local Database**: **AndroidX Room (`2.6.1`) + KSP** (`users`, `addresses`, `books`, `favorites`, `cart_items`, `orders`)
- **Navigation**: Jetpack Navigation Component (`nav_graph.xml`)
- **Security & Auth**: SHA-256 password hashing, `androidx.biometric:biometric`, Google Sign-In (`play-services-auth`)
- **Media**: **Cloudinary** unsigned image upload & token deletion + **Glide**

---

## 🎨 Shared Design System (User App + Admin Dashboard)

| Token | Hex | Usage |
| :--- | :--- | :--- |
| **Primary (Deep Navy)** | `#141E61` | Headers, Hero Banner, Face ID button, active navigation & icons |
| **Accent (Warm Orange)** | `#F59316` | Primary CTAs (`Login`, `Shop Now`, `Add to Cart`, `Save Address`), active timeline dots |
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
3. Click **Sync Project with Gradle Files** (`local.properties` will be generated automatically).
4. Run on an Android emulator or physical device (`minSdk 24`).
