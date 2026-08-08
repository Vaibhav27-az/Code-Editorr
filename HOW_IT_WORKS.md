# How It Works: Project Workflow & Implementation

This document explains exactly what has been built in this project, how the core features operate under the hood, and the technical implementation details of how the code runs.

## 1. What We Have Built
We have developed an **Enterprise-Grade Collaborative Java Learning Platform**. It is a comprehensive desktop application designed to help users learn Java programming by providing an all-in-one environment. 

### Key Features Implemented:
* **Interactive Code Editor:** A built-in editor where users can write Java code.
* **Dynamic Java Compiler:** The ability to compile and run Java code directly within the application without needing external command-line tools.
* **AI Coding Assistant:** Integration with Google Gemini to analyze errors, explain code, and provide hints.
* **Real-time Collaboration:** Features for users to chat with each other via text and communicate through TCP-based video relay calls using their webcams.

---

## 2. How the Code is Running (The Compilation Engine)

The most complex part of this application is how it executes user-submitted Java code. This is handled by the `CompilerService.java` module. Here is the step-by-step workflow of how it runs:

### Step 1: Code Extraction
When a user clicks "Run", the application takes the raw string of code from the UI. It uses a Regular Expression (Regex) to scan the code and dynamically find the name of the `public class`. This is necessary because Java requires the file name to match the public class name.

### Step 2: Temporary File Creation
The system creates a secure temporary directory on the user's operating system (e.g., `javaplatform_...`) and saves the extracted code into a `.java` file inside this directory.

### Step 3: In-Memory Compilation
Instead of running a shell script, the application uses Java's built-in `javax.tools.JavaCompiler` API. It compiles the `.java` file into a `.class` bytecode file directly. If there are syntax errors, the `DiagnosticCollector` captures the exact line numbers and error messages to display to the user.

### Step 4: Sandboxed Execution & Timeout
Once compiled successfully, the application uses a `ProcessBuilder` to launch a new, isolated JVM (Java Virtual Machine) sub-process to run the `.class` file. 
* **Timeout Protection:** To prevent malicious code or infinite loops (e.g., `while(true)`) from freezing the main application, the process is given a strict **10-second time limit**. If it exceeds this limit, the process is forcibly destroyed (`process.destroyForcibly()`).
* **Asynchronous Output:** The standard output (`stdout`) and error output (`stderr`) of this sub-process are read asynchronously using background threads (`ExecutorService`). This ensures the user interface remains responsive while the code is running.

---

## 3. What Things We Have Done Inside This Project

Here is a breakdown of the specific technical implementations across the project's modules:

### A. The User Interface (View Module)
* **Technology:** JavaFX (`org.openjfx`)
* **Implementation:** We built a tabbed interface separating different functionalities. We created `MainWindow.java` as the shell, with specific tabs like `CompilerTab`, `ChatTab`, `VideoTab`, and `AIAssistantTab`. We utilized JavaFX's event-driven model to link button clicks to background services.

### B. The AI Assistant (Service Module)
* **Technology:** `java.net.http.HttpClient`, `org.json`
* **Implementation:** In `AIService.java`, we implemented an asynchronous HTTP client to send POST requests to the **Google Gemini 1.5 Flash API**. We structured the JSON payload to include system prompts instructing the AI to act as a friendly Java tutor. 
* **Fallback Mechanism:** We implemented a resilient offline mode. If the user lacks an internet connection or an API key, the system falls back to `ErrorAnalyser.java`, which uses hardcoded rules to parse common Java exceptions (like `NullPointerException`) and provide helpful explanations.

### C. Real-Time Video & Chat (Server & View Modules)
* **Technology:** TCP Sockets, `com.github.sarxos` (Webcam Capture), JPEG Encoding
* **Implementation:** 
  * For **Video**, we use the `sarxos` library in `VideoService.java` to access the local machine's webcam hardware and capture QVGA frames at 12 FPS. Frames are JPEG-encoded and transmitted via TCP to `VideoRelayServer.java`, which relays video streams between peers in the same room. Room IDs are created by encoding the creator's IP address as a base-36 string, allowing peers to discover and connect directly. The server supports up to 6 users per room and handles frame relay without additional processing delays. When a joiner receives the Room ID, it decodes back to the creator's IP address for direct TCP connection on port 9002.
  * For **Chat**, we built `ChatServer.java` utilizing standard Java TCP Sockets to broadcast text messages instantly between connected users, enabling live collaboration.

### D. Advanced AI Infrastructure (HolyAI Module)
* **Implementation:** We laid the groundwork for an advanced agentic framework (located in the `holyai` package). This includes components for RAG (Retrieval-Augmented Generation) and RL (Reinforcement Learning), designed to give the AI assistant a persistent memory of the user's coding habits and the ability to retrieve context from a wider codebase.
