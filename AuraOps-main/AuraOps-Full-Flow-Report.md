# AuraOps Full System Architecture & Flow Report

## 1. System Overview

AuraOps is an AI-driven automated remediation platform for GitHub CI/CD workflows. The system is conceptually divided into two major functional halves:
1. **User Portal (Frontend & Node.js BFF)**: Where developers manage their GitHub projects, configure settings, and handle their authentication.
2. **Core AI Engine (Java Spring Boot)**: The background worker that listens to GitHub webhooks, processes failure logs, consults OpenAI, and autonomously proposes code fixes via Pull Requests.

---

## 2. Frontend Flow (React + Vite)

The frontend is a modern Single Page Application built with React 19, initialized via Vite, and styled with vanilla CSS + Framer Motion for premium animations.

### Key Screens & Routing
- **Landing Page (`/`)**: Main marketing page highlighting the automated PR capabilities.
- **Authentication (`/login`, `/signup`)**: User registration and login flows.
  - **Password Recovery**: Implements a 3-step secure flow. Users can request an OTP on the login page; the system prompts for a 6-digit OTP (valid for 1 minute) and allows password reset.
- **Protected Area** (Wrapped in `<ProtectedRoute />` requiring a valid JWT):
  - **Dashboard (`/dashboard`)**: Displays a list of monitered repositories and overview statistics.
  - **Project Detail (`/projects/:id`)**: Shows specific configuration details for a given repository (e.g., GitHub Personal Access Tokens and active conditions).

### Technology Stack
- **State/Routing**: `react-router-dom`
- **UI/UX**: `framer-motion` for page transitions, `lucide-react` for iconography, `react-hot-toast` for toast notifications.

---

## 3. Web Backend Flow (Node.js + Express)

To serve the frontend efficiently, AuraOps uses a Node.js Express server (`frontend/server.js`) acting as a Backend-For-Frontend (BFF).

### Core Features
- **User Authentication**: 
  - Uses `bcryptjs` to securely hash user passwords.
  - Generates JSON Web Tokens (`jsonwebtoken`) valid for 1 day upon successful login or registration.
- **Secure Password Reset via OTP**:
  - Exposes `/api/auth/forgot-password` and `/api/auth/reset-password`.
  - Uses `nodemailer` to send a securely generated 6-digit OTP via a dedicated Gmail service account to the user's email.
  - Temporarily stores the OTP in the database with a strict 60-second expiration.
- **REST CRUD APIs**: Provides endpoints to create, read, update, and delete monitored `Project` configurations.

---

## 4. Database Schema (MongoDB Atlas)

Both the Node.js API and the Java AI Engine connect to a shared MongoDB Atlas instance (`auraops_db`).

### Collections
1. **`users`**
   - `name` (String)
   - `email` (String, unique)
   - `password` (String, bcrypt hashed)
   - `resetOtp` (String, temporarily stores the 6-digit code)
   - `resetOtpExpires` (Date, dictates the 1-minute validity)
   
2. **`projects`**
   - `userId` (String, mapping back to the owner)
   - `name` (String)
   - `repoUrl` (String)
   - `condition` (String, e.g., "On build failure")
   - `githubPat` (String, the GitHub Personal Access Token to authorize PRs)
   - `createdAt` (Date)

---

## 5. Core AI Workflow (Java Spring Boot)

This is the fully automated background worker responsible for standardizing logs and executing fixes.

1. **Webhook Reception**
   - The Spring application exposes `POST /webhook/github`.
   - It filters out noise, strictly processing `workflow_run` events where the `conclusion` equals `failure`.
2. **Log Extraction & Diagnosis**
   - Using the repository details and Run ID from the webhook, `GitHubActionsService` uses the REST API to download a `.zip` of the action logs.
   - `ErrorExtractor` unzips these logs in-memory and scans for "Error Blocks" (e.g., fatal stack traces, maven compilation issues).
3. **AI Path Generation (Two-Tier System)**
   - *Tier 1 (Rule-Based)*: Checks against a localized dictionary of known syntax bugs.
   - *Tier 2 (AI-Driven)*: Calls the OpenAI API (`gpt-4o`) via `OpenAiClient`. The AI is strictly instructed to return a structured JSON `FixPlan` consisting of:
     - Target file path.
     - The exact string to find.
     - The exact string to replace it with.
4. **Security Guardrails**
   - `AiFixGuard` runs the `FixPlan` through a security filter. It denies any attempt by the AI to modify protected directories (`.git/`, `infra/`, `secrets/`) or critical binaries.
5. **Automated PR Deployment**
   - Covered by `GitHubPRService`, the system generates a unique branch (e.g., `auraops-ai-fix-12345-timestamp`).
   - It pulls down the target Java classes, applies the replacement patch, commits via Base64 encoding to the GitHub REST API, and opens a Pull Request back to the `main` branch with a summary of the fix.
