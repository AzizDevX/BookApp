# BookApp 📚

Modern bilingual (**English & French**) Android Book Store platform built with **Kotlin + XML (Material 3)**, **Room Database**, and **Cloudinary**.

## 👥 Team Structure
- **User App (Android - Kotlin + XML)**:
  - **Authentication**: Email/Password login, Register with **6-digit email verification code** & **60s anti-spam cooldowns**, Google Sign-In, and optional **Face ID / Biometric** login linked securely inside Settings.
  - **Profile & Settings**: Bilingual (`EN` / `FR`), Cloudinary profile photo upload/auto-cleanup/clear, Favorites list, and **Tunisia Shipping Addresses** (all 24 governorates, multiple addresses, atomic default switching).
  - **Storefront, Cart & Orders**: Home, Discover, Book Details, Cart (*Panier*), **Cash on Delivery** checkout, and Order History tracking (`Pending` → `Processing` → `Shipped` → `Delivered`).
- **Admin Dashboard**: Local book and user management dashboard with catalog metrics.
- **Middleware / Backend**: API layer for syncing books, users, and order statuses.

---

## 🔐 Admin Dashboard (Local Demo)

Sign in from the regular login screen with **admin@bookapp.com** and **Admin123!** to open the admin dashboard. It supports adding, editing, and removing books, setting per-book stock quantities, viewing registered users, and removing a user with their local orders, addresses, favorites, and cart items. Seeded books and existing zero-stock books receive randomized quantities from 1 to 50; existing quantities set by an admin are preserved. Cart additions and checkout validate available stock, successful orders decrement it, and cancellations restore it. Books become unavailable to customers when stock reaches zero. The sales statistics screen reports on a selected book or category, supports a date range, stores saved reports in local history, and exports PDF files. New orders save book and category snapshots; older orders without item details are shown separately as unattributed sales. Book covers are suggested from Open Library using the title and author; admins can replace a suggestion with an image from the device gallery.

This is a local demo login backed by the app and Room database; it is not secure production authorization. Replace it with server-side authentication and role checks before deploying the dashboard.

---

## 🛠️ Tech Stack (User App)
- **Language & UI**: Kotlin, XML, ViewBinding, Material 3, Edge-to-Edge System Bars
- **Local Database**: **AndroidX Room (`2.6.1`) + KSP** (`users`, `addresses`, `books` with inventory counts, `favorites`, `cart_items`, `orders`, `order_items`, and local sales-report history)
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
