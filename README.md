# ☕ Brew Haven Cafe Management System

An AI-enhanced cafe management web application built with **Java, Spring Boot, MySQL, and JavaScript**. The project demonstrates cafe operations, role-based access, online order management, and AI-powered dining assistance.

🌐 **Live Demo:** https://brew-haven-backend-p31l.onrender.com

📦 **GitHub Repository:** https://github.com/girijakadam/Brew-Haven-Cafe-management-system

---

## 📌 Project Overview

Brew Haven Cafe Management System is a full-stack web application designed to demonstrate how technology and AI can improve cafe operations and customer experience.

The application provides separate experiences for customers, staff, and administrators. Customers can explore the menu and place orders, while staff and administrators can access their respective management features.

An AI-powered Cafe Dining Advisor adds an intelligent assistance feature to the application.

This project is deployed as a public demonstration for recruiters and portfolio evaluation. Payments are simulated; no real transactions are processed.

## ✨ Key Features

- **Customer Module:** Browse the cafe menu and place test orders.
- **Staff Module:** Access staff-specific cafe management features.
- **Admin Module:** Access administrator features.
- **Order Management:** Place and track orders.
- **AI Dining Advisor:** AI-powered assistance for cafe dining.
- **Authentication:** Secure login with role-based access.
- **Responsive Interface:** Web interface built with HTML, CSS, and JavaScript.
- **Demo Accounts:** Dedicated test accounts for recruiter evaluation.

## 🛠️ Technology Stack

| Layer | Technologies |
|---|---|
| Backend | Java 17, Spring Boot 3.3.5 |
| Frontend | HTML5, CSS3, JavaScript |
| Database | MySQL-compatible TiDB Cloud |
| ORM | Spring Data JPA, Hibernate |
| Security | Spring Security, JWT |
| AI Integration | Google Gemini / Groq |
| Build Tool | Maven |
| Deployment | Render, Docker |
| Version Control | Git, GitHub |

## 🧑‍💻 Demo Login Credentials

Use these accounts to explore the different application roles.

| Role | Email | Password |
|---|---|---|
| Customer | customer@brewhaven.com | customer123 |
| Staff | staff@brewhaven.com | staff123 |
| Admin | admin@brewhaven.com | admin123 |

**Note:** These are public demonstration credentials, not private production accounts. Please do not enter real personal or payment information.

## 📸 Application Screenshots

### Homepage
![Homepage](screenshots/homepage.png)

### Registration
![Registration](screenshots/registration.png)

### Login
![Login](screenshots/login.png)

### Customer Dashboard
![Customer Dashboard](screenshots/customer_dashboard.png)

### Order Management
![Order Management](screenshots/order.png)

### Staff Dashboard
![Staff Dashboard](screenshots/staff_dashboard.png)

### Admin Dashboard
![Admin Dashboard](screenshots/admin_dashboard.png)

### Menu Management
![Menu Management](screenshots/menu_management.png) 


## 🚀 Live Demo

Visit the deployed application:

**https://brew-haven-backend-p31l.onrender.com**

1. Open the live website.
2. Navigate to the Sign In page.
3. Select a demo account.
4. Explore the features available for that role.

**Deployment note:** The application uses Render's free instance, which may sleep after inactivity. The first request after a period of inactivity can take longer to load.

## 💻 Run Locally

### Prerequisites

Install the following:

- Java 17 or later
- Maven
- MySQL Server
- Git

### 1. Clone the repository

```bash
git clone https://github.com/girijakadam/Brew-Haven-Cafe-management-system.git
```

### 2. Navigate to the project

```bash
cd Brew-Haven-Cafe-management-system
```

### 3. Configure the database

Create a MySQL database:

```sql
CREATE DATABASE brew_haven;
```

Configure the database connection in your application properties or environment variables.

Example:

```properties
DB_URL=jdbc:mysql://localhost:3306/brew_haven
DB_USERNAME=root
DB_PASSWORD=your_password
```

### 4. Run the application

On Windows Command Prompt:

```cmd
mvn spring-boot:run
```

### 5. Open the application

Visit:

```text
http://localhost:8080
```

## ⚙️ Environment Variables

Configure the following environment variables when deploying or connecting to a database:

| Variable | Purpose |
|---|---|
| `SPRING_PROFILES_ACTIVE` | Selects the Spring profile (`mysql`) |
| `DB_URL` | Database JDBC connection URL |
| `DB_USERNAME` | Database username |
| `DB_PASSWORD` | Database password |
| `JWT_SECRET` | Secret used for JWT signing |
| `APP_DEMO_MODE` | Enables public demo mode |
| `APP_SEED_DEMO_USERS` | Controls demo-user seeding |
| `GEMINI_API_KEY` | Optional Gemini API integration key |
| `GROQ_API_KEY` | Optional Groq API integration key |

**Security:** Never commit database passwords, JWT secrets, or AI API keys to GitHub. Configure secrets through environment variables.

## 🏗️ Project Structure

```text
Brew-Haven-Cafe-management-system/
│
├── src/
│   └── main/
│       ├── java/
│       │   └── ... Spring Boot application code
│       │
│       └── resources/
│           ├── application.properties
│           └── static/
│               ├── HTML files
│               ├── CSS files
│               └── JavaScript files
│
├── Dockerfile
├── .dockerignore
├── pom.xml
└── README.md
```

## ☁️ Deployment

The application is deployed using:

- **Render:** Hosts the Spring Boot application and serves the frontend.
- **TiDB Cloud:** Provides the MySQL-compatible cloud database.
- **Docker:** Packages the application for deployment.

The frontend and backend are served from the same Spring Boot application.

## 🔮 Future Enhancements

- Advanced sales and revenue analytics.
- Inventory and stock management.
- Improved AI-powered recommendations.
- Enhanced reporting and dashboard features.
- Additional automated testing.

## 👨‍💻 Project Purpose

This project was developed as a portfolio and placement project to demonstrate practical skills in full-stack Java development, database integration, application security, AI integration, and cloud deployment.

---

**Brew Haven Cafe Management System**  
*Bringing cafe management and AI together.* ☕
