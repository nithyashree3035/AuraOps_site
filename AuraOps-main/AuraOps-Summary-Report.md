# AuraOps Project Report

## Overview
**AuraOps** is an automated, AI-driven assistant for GitHub Actions. It is a Java-based Spring Boot application `(com.auraops.AuraOps)` that monitors your GitHub repositories via webhooks and automatically proposes Pull Requests with code or configuration patches when a Continuous Integration (CI) workflow fails. 

The core mission of the project is to bridge the gap between encountering an action failure and fixing it by identifying the error, generating a strict fix plan, and opening a PR completely autonomously.

## Core Flow & Functionality
The application executes a well-defined pipeline when a CI failure occurs:
1. **Receives Webhook**: Listens for GitHub webhooks and identifies failed GitHub Action runs.
2. **Extracts Logs**: Downloads and parses the raw logs from the failed actions.
3. **Diagnoses Errors**: Identifies exactly what failed within the log files.
4. **Generates Fix Plan**: Uses a two-tier system (Rule-Based and AI-Driven) to formulate a precise patch to fix the code.
5. **Deploys Fix Workspace**: Creates a new, unique branch, commits the suggested patches, and opens a Pull Request for user review.

---

## Technical Architecture & Working Functions

Below is a detailed breakdown of the working functions and services within the codebase:

### 1. Webhook Management (`GithubWebhookController.java`)
- **`handleGithubWebhook()`**: Serves as the main entry point for GitHub webhooks. It aggressively filters incoming events, parsing the JSON payload to look specifically for:
  - Event type: `workflow_run`
  - Action status: `completed`
  - Conclusion: `failure`
- When a matching failure is detected, it extracts the repository's full name and run ID, then immediately triggers the `GitHubActionsService`.

### 2. Log Processing & Error Extraction (`GitHubActionsService.java` & `ErrorExtractor.java`)
- **`downloadRunLogsZip()`**: Connects back to the GitHub API using a Bearer token to download the zip payload of the logs for the specific failed Run ID.
- **`unzipToText()`**: Unzips the log archive in memory and concatenates the files into a standardized plain-text format.
- **`ErrorExtractor` *(Utility)***: Scans through the massive plain-text log files and accurately isolates concise "Error Blocks" that represent the core compilation, deployment, or runtime issues that crashed the build.

### 3. Automated Fix Planning (`GitHubActionsService.java`, `AiFixPlanner.java`, `OpenAiClient.java`)
The system creates a **FixPlan** object which documents what needs to be changed. It does this via `buildPlanWithAiFallback()`:
- **Tier 1: Rule-Based Planner**: Uses `RuleBasedFixPlanner` to check if the error is a known issue with an exact, guaranteed fix (e.g., standard typos).
- **Tier 2: AI Planner Backing**: If no rule applies, the application builds a prompt combining the error context, repository context, and strict output requirements, then sends it to the `OpenAiClient`.
- **`OpenAiClient.generateFixPlan()`**: Manages the HTTP communication with the OpenAI API. It aggressively forces the AI model (configured via properties, often `gpt-5`) to output a highly specific structured JSON containing the planned file path, operation type (only `REPLACE`), "find" text, and "replace" text.

### 4. AI Guardrails & Security (`AiFixGuard.java`)
- **`sanitize(FixPlan plan)`**: Acts as a strict firewall for AI suggestions. It analyzes the AI's patching intentions and blocks any attempts to:
  - Modify system folders, binaries, or protected directories (e.g., `target/`, `.git/`, `.class`, `.jar`).
  - Modify sensitive configurations.
  - Ensures changes are strictly confined to allowed paths such as `src/` and `pom.xml`.

### 5. GitHub Branching and PR Execution (`GitHubPRService.java`)
Once a valid and sanitized FixPlan is produced, the PR Service executes the Git operations via API calls:
- **`uniqueBranchName()` & `createBranch()`**: Generates a timestamped unique branch (e.g. `auraops-ai-fix-{runid}-{timestamp}`) and branches it off `main`.
- **`upsertFile()`**: Reads the specific file defined in the patch, performs the automated string replacement, and writes the newly modified file back to the remote repository on the new branch using Base64 encoding. It also contains hardcoded fallbacks for specific dependency bugs.
- **`createPR()`**: Automatically rolls all committed fixes into a new Pull Request titled indicating it's an AI autofix with the AI's summarized explanation of precisely what was fixed and a confidence score.

## Current Setup & Configuration
The project is built on **Java 21**, uses **Spring Boot 4.0.3**, and leverages `spring-boot-starter-web` for its webhook endpoints. It relies internally on `RestTemplate` to coordinate with both the external GitHub and OpenAI REST APIs.

The system is highly protected against concurrent duplicates using a `ConcurrentHashMap` set (`processingRunIds`) ensuring a single CI run id is only processed and patched once.
