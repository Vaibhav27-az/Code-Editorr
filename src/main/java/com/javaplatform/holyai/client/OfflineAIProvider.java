package com.javaplatform.holyai.client;

import com.javaplatform.holyai.memory.Message;
import java.util.*;

/**
 * A fully offline AIProvider for HolyAI.
 * Uses RAG context (injected by AICodeAssistant via system messages),
 * keyword matching, and code analysis to answer Java questions locally.
 * No API key or internet connection required.
 */
public class OfflineAIProvider implements AIProvider {

    @Override
    public String generateResponse(List<Message> messages) {
        String userQuestion = "";
        String ragContext    = "";
        String codeContext   = "";

        // Extract parts from the message list built by AICodeAssistant
        for (Message m : messages) {
            switch (m.getRole()) {
                case "user":
                    userQuestion = m.getContent();
                    break;
                case "system":
                    String sys = m.getContent();
                    // RAG context is injected between these markers
                    if (sys.contains("--- CONTEXT")) {
                        int start = sys.indexOf("--- CONTEXT");
                        int end   = sys.indexOf("---", start + 5);
                        if (end > start) ragContext += sys.substring(start, end).trim() + "\n";
                    }
                    // Code context is appended to user query by AIAssistantTab
                    if (sys.contains("Code Context:")) {
                        int idx = sys.indexOf("Code Context:");
                        codeContext += sys.substring(idx + 13).trim();
                    }
                    break;
                default:
                    break;
            }
        }

        // Also check if user message contains code block
        if (userQuestion.contains("Code Context:")) {
            int idx = userQuestion.indexOf("Code Context:");
            codeContext   = userQuestion.substring(idx + 13).trim();
            userQuestion  = userQuestion.substring(0, idx).trim();
        }

        return buildAnswer(userQuestion, ragContext, codeContext);
    }

    // ── Core answer builder ───────────────────────────────────────────────────

    private String buildAnswer(String question, String ragContext, String code) {
        StringBuilder sb = new StringBuilder();
        String q = question.toLowerCase();

        // 1. If RAG found relevant docs, lead with that
        if (!ragContext.isBlank()) {
            String docs = ragContext.replace("--- CONTEXT (Use this to answer if relevant) ---", "").trim();
            if (!docs.isBlank()) {
                sb.append("📚 From your project knowledge base:\n\n");
                sb.append(docs).append("\n\n");
            }
        }

        // 2. Code analysis if code was provided
        if (!code.isBlank()) {
            String codeAnalysis = analyseCode(code);
            if (!codeAnalysis.isBlank()) {
                sb.append("🔍 Code Analysis:\n").append(codeAnalysis).append("\n\n");
            }
        }

        // 3. Keyword-based Java knowledge tips
        sb.append(getTip(q, code));

        // 4. Footer
        sb.append("\n\n---\n");
        sb.append("💡 Tip: Add a Gemini or Groq API key in config.properties for full AI-powered answers.");

        return sb.toString();
    }

    // ── Keyword → tip mapping ─────────────────────────────────────────────────

    private String getTip(String q, String code) {
        // Exceptions & errors
        if (q.contains("nullpointer") || q.contains("npe") || q.contains("null pointer")) {
            return "🚫 NullPointerException Fix:\n" +
                   "• Check every object before calling methods on it: if (obj != null)\n" +
                   "• Use Optional<T> to safely wrap nullable values\n" +
                   "• Enable Java's helpful NullPointerException messages (JDK 14+)\n" +
                   "• Common causes: uninitialised fields, returned null from a method, empty Collection\n\n" +
                   "Example fix:\n" +
                   "  String name = user.getName(); // ❌ user might be null\n" +
                   "  String name = (user != null) ? user.getName() : \"Unknown\"; // ✅";
        }
        if (q.contains("arrayindex") || q.contains("array index") || q.contains("out of bounds")) {
            return "📏 ArrayIndexOutOfBoundsException Fix:\n" +
                   "• Arrays are 0-indexed: valid indices are 0 to array.length - 1\n" +
                   "• Use array.length in your loop condition, not array.length - 1\n" +
                   "• Prefer enhanced for-each: for (int x : arr) to avoid index errors\n\n" +
                   "Example:\n" +
                   "  for (int i = 0; i < arr.length; i++) { ... } // ✅\n" +
                   "  for (int i = 0; i <= arr.length; i++) { ... } // ❌ off by one";
        }
        if (q.contains("classcast") || q.contains("class cast")) {
            return "🔄 ClassCastException Fix:\n" +
                   "• Use instanceof before casting: if (obj instanceof String s)\n" +
                   "• Prefer generics to avoid raw types\n" +
                   "• Check your collection type parameters";
        }
        if (q.contains("stackoverflow") || q.contains("stack overflow")) {
            return "♾ StackOverflowError Fix:\n" +
                   "• You have infinite recursion — your recursive method never reaches a base case\n" +
                   "• Every recursive method needs a clear stopping condition\n\n" +
                   "Example:\n" +
                   "  int factorial(int n) {\n" +
                   "    if (n <= 1) return 1; // ✅ base case\n" +
                   "    return n * factorial(n - 1);\n" +
                   "  }";
        }
        if (q.contains("concurrentmodification")) {
            return "🔄 ConcurrentModificationException Fix:\n" +
                   "• Don't remove items from a list while iterating it with for-each\n" +
                   "• Use Iterator.remove() or removeIf() instead:\n" +
                   "  list.removeIf(item -> item.equals(\"remove_me\")); // ✅";
        }

        // Data structures
        if (q.contains("arraylist") || q.contains("linked list") || q.contains("linkedlist")) {
            return "📋 List Comparison:\n" +
                   "• ArrayList: fast random access O(1), slow insert/delete in middle O(n)\n" +
                   "• LinkedList: fast insert/delete O(1), slow random access O(n)\n" +
                   "• Use ArrayList for most cases; LinkedList only for queue/deque operations\n\n" +
                   "Common methods:\n" +
                   "  list.add(item)    // add to end\n" +
                   "  list.get(index)   // get by index\n" +
                   "  list.remove(index) // remove by index\n" +
                   "  list.size()       // number of elements";
        }
        if (q.contains("hashmap") || q.contains("map") || q.contains("dictionary")) {
            return "🗺 HashMap Usage:\n" +
                   "  Map<String, Integer> map = new HashMap<>();\n" +
                   "  map.put(\"key\", 42);          // add\n" +
                   "  int val = map.get(\"key\");    // retrieve\n" +
                   "  map.getOrDefault(\"k\", 0);    // safe retrieve\n" +
                   "  map.containsKey(\"key\");      // check existence\n" +
                   "  for (Map.Entry<String,Integer> e : map.entrySet()) { ... } // iterate";
        }

        // OOP concepts
        if (q.contains("interface") || q.contains("abstract") || q.contains("inheritance")) {
            return "🏗 OOP — Interface vs Abstract Class:\n" +
                   "• Interface: defines a contract, use when unrelated classes share behaviour\n" +
                   "  → A class can implement multiple interfaces\n" +
                   "• Abstract class: partial implementation, use for related classes sharing code\n" +
                   "  → A class can only extend one abstract class\n\n" +
                   "Rule of thumb:\n" +
                   "  'Can do' → Interface (Runnable, Comparable)\n" +
                   "  'Is a'   → Abstract class (Animal → Dog)";
        }
        if (q.contains("constructor") || q.contains("object") || q.contains("instance")) {
            return "🏗 Constructors & Objects:\n" +
                   "  public class Car {\n" +
                   "    private String brand;\n" +
                   "    public Car(String brand) {  // constructor\n" +
                   "      this.brand = brand;\n" +
                   "    }\n" +
                   "  }\n" +
                   "  Car c = new Car(\"Toyota\"); // create object\n\n" +
                   "• this.field = field avoids shadowing\n" +
                   "• Use getters/setters for encapsulation";
        }

        // Control flow
        if (q.contains("loop") || q.contains("for") || q.contains("while") || q.contains("iterate")) {
            return "🔁 Loop Patterns in Java:\n" +
                   "  // Classic for\n" +
                   "  for (int i = 0; i < n; i++) { ... }\n\n" +
                   "  // Enhanced for-each (recommended for collections)\n" +
                   "  for (String s : list) { ... }\n\n" +
                   "  // While loop\n" +
                   "  while (condition) { ... }\n\n" +
                   "  // Stream (functional style)\n" +
                   "  list.stream().filter(x -> x > 0).forEach(System.out::println);";
        }

        // Exception handling
        if (q.contains("exception") || q.contains("try") || q.contains("catch") || q.contains("throw")) {
            return "🛡 Exception Handling:\n" +
                   "  try {\n" +
                   "    // risky code\n" +
                   "  } catch (SpecificException e) {\n" +
                   "    System.err.println(e.getMessage());\n" +
                   "  } finally {\n" +
                   "    // always runs (cleanup)\n" +
                   "  }\n\n" +
                   "• Catch specific exceptions before general ones\n" +
                   "• Use e.printStackTrace() for debugging\n" +
                   "• Create custom exceptions by extending RuntimeException";
        }

        // Generics / streams
        if (q.contains("stream") || q.contains("lambda") || q.contains("functional")) {
            return "🌊 Java Streams & Lambdas:\n" +
                   "  List<Integer> nums = List.of(1, 2, 3, 4, 5);\n\n" +
                   "  // Filter + Map + Collect\n" +
                   "  List<Integer> evens = nums.stream()\n" +
                   "      .filter(n -> n % 2 == 0)\n" +
                   "      .map(n -> n * 2)\n" +
                   "      .collect(Collectors.toList());\n\n" +
                   "  // Sum\n" +
                   "  int sum = nums.stream().mapToInt(Integer::intValue).sum();";
        }

        // String operations
        if (q.contains("string") || q.contains("text") || q.contains("char")) {
            return "📝 String Operations:\n" +
                   "  str.length()            // length\n" +
                   "  str.charAt(i)           // character at index\n" +
                   "  str.substring(0, 5)     // substring\n" +
                   "  str.contains(\"hello\")   // check substring\n" +
                   "  str.equals(other)       // compare (not ==)\n" +
                   "  str.toLowerCase()       // case convert\n" +
                   "  str.trim()              // remove whitespace\n" +
                   "  String.format(\"%s=%d\", key, val) // format\n\n" +
                   "⚠ Never compare Strings with == — use .equals()";
        }

        // Generic/debugging tips
        if (q.contains("debug") || q.contains("error") || q.contains("fix") || q.contains("why")
                || q.contains("problem") || q.contains("wrong") || q.contains("issue") || q.contains("help")) {
            return "🔧 General Debugging Tips:\n" +
                   "• Read the full error message — the first line tells you the problem\n" +
                   "• Look at the line number in the stack trace\n" +
                   "• Add System.out.println() to print variable values at each step\n" +
                   "• Check: is the object null? Is the index valid? Is the type correct?\n" +
                   "• Use your IDE's debugger — set breakpoints and step through the code\n" +
                   "• Isolate the problem: comment out code until the error disappears";
        }

        // Default
        return "🤖 HolyAI — Offline Mode\n\n" +
               "I'm running without an external AI, but I can still help!\n\n" +
               "Try asking about:\n" +
               "• A specific Java error (NullPointerException, StackOverflow, etc.)\n" +
               "• Data structures (ArrayList, HashMap, LinkedList)\n" +
               "• OOP concepts (interfaces, abstract classes, constructors)\n" +
               "• Loops, streams, lambdas, exceptions, Strings\n" +
               "• Paste your code below and ask 'what's wrong with this?'";
    }

    // ── Code analyser ─────────────────────────────────────────────────────────

    private String analyseCode(String code) {
        StringBuilder hints = new StringBuilder();
        String[] lines = code.split("\n");

        boolean hasClass      = code.contains("class ");
        boolean hasMain       = code.contains("public static void main");
        boolean hasTryCatch   = code.contains("try {") || code.contains("try{");
        boolean hasNullCheck  = code.contains("!= null") || code.contains("== null");
        boolean usesScanner   = code.contains("Scanner") || code.contains("nextLine");

        // Detect unclosed resources
        if (usesScanner && !code.contains(".close()") && !code.contains("try-with-resources") && !code.contains("try (")) {
            hints.append("⚠ Scanner is not closed. Use try-with-resources:\n");
            hints.append("  try (Scanner sc = new Scanner(System.in)) { ... }\n\n");
        }

        // Detect == for String comparison
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.contains("== \"") || trimmed.contains("==\"") || trimmed.contains("\"==")) {
                hints.append("⚠ String comparison with == detected. Use .equals() instead:\n");
                hints.append("  if (str.equals(\"value\")) // ✅\n\n");
                break;
            }
        }

        // Detect potential infinite loops
        for (String line : lines) {
            if ((line.contains("while(true)") || line.contains("while (true)"))
                    && !code.contains("break")) {
                hints.append("⚠ Infinite loop detected (while(true) with no break). Add a break condition.\n\n");
                break;
            }
        }

        // Detect missing return in non-void methods (simple heuristic)
        if (code.contains("int ") || code.contains("String ") || code.contains("boolean ")) {
            if (!code.contains("return") && !code.contains("void")) {
                hints.append("⚠ Method may be missing a return statement.\n\n");
            }
        }

        if (hints.length() == 0 && hasClass) {
            hints.append("✅ No obvious issues detected.\n");
            if (hasMain) hints.append("✅ Entry point (main method) found.\n");
            if (hasTryCatch) hints.append("✅ Exception handling detected.\n");
            if (hasNullCheck) hints.append("✅ Null checks found.\n");
        }

        return hints.toString().trim();
    }
}
