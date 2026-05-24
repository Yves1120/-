package com.interview.coach.agent;

import dev.langchain4j.agent.tool.Tool;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class CodeExecutionTool {

    private static final List<String> DANGEROUS_PATTERNS = List.of(
            "Runtime.getRuntime().exec",
            "ProcessBuilder",
            "new File(",
            "FileOutputStream",
            "FileInputStream",
            "FileWriter",
            "FileReader",
            "System.exit",
            "Thread.sleep",
            "java.lang.reflect",
            "java.net.Socket",
            "java.net.ServerSocket",
            "Class.forName",
            "ClassLoader",
            "System.setSecurityManager",
            "Runtime.getRuntime()",
            "new URL(",
            "URLConnection",
            "java.net.URL",
            "HttpURLConnection",
            "java.net.http",
            "ProcessHandle",
            "Desktop.getDesktop()",
            "ScriptEngineManager",
            "ScriptEngine",
            "com.sun.",
            "sun.misc.Unsafe",
            "MethodHandle",
            "defineClass",
            "invoke(",
            "FilePermission",
            "AccessController",
            "SecurityManager",
            "instantiate(",
            "newInstance(",
            "java.util.prefs",
            "javax.script"
    );

    private static final long EXECUTION_TIMEOUT_SECONDS = 5;
    private static final int MAX_CODE_LENGTH = 5000;

    @Tool("验证代码执行结果是否与预期输出匹配。参数：code-要执行的代码，language-编程语言，expectedOutput-预期输出")
    public String verifyCode(String code, String language, String expectedOutput) {
        if (code == null || code.length() > MAX_CODE_LENGTH) {
            return "代码长度超过限制（最大" + MAX_CODE_LENGTH + "字符）";
        }
        String securityCheck = checkCodeSecurity(code);
        if (securityCheck != null) {
            return securityCheck;
        }

        if (!"java".equalsIgnoreCase(language)) {
            return simulateNonJavaExecution(code, language, expectedOutput);
        }

        return executeJavaCode(code, expectedOutput);
    }

    @Tool("分析代码质量，包括语法正确性、常见模式、潜在问题和复杂度提示。参数：code-要分析的代码，language-编程语言")
    public String analyzeCode(String code, String language) {
        if (code == null || code.length() > MAX_CODE_LENGTH) {
            return "代码长度超过限制（最大" + MAX_CODE_LENGTH + "字符）";
        }
        StringBuilder analysis = new StringBuilder();

        analysis.append("=== 代码分析报告 ===\n");
        analysis.append("语言: ").append(language).append("\n\n");

        analysis.append(analyzeSyntaxCorrectness(code, language));
        analysis.append(analyzeCommonPatterns(code, language));
        analysis.append(analyzePotentialBugs(code, language));
        analysis.append(analyzeComplexity(code, language));

        return analysis.toString();
    }

    private String checkCodeSecurity(String code) {
        if (code.matches(".*\\\\u[0-9a-fA-F]{4}.*")) {
            return "代码执行失败：检测到Unicode转义字符，不允许使用";
        }
        for (String pattern : DANGEROUS_PATTERNS) {
            if (code.contains(pattern)) {
                return "代码执行失败：检测到不安全操作 - " + pattern + " 不被允许执行";
            }
        }
        return null;
    }

    private String executeJavaCode(String code, String expectedOutput) {
        String className = extractClassName(code);
        if (className == null) {
            return "代码执行失败：无法识别类名，请确保代码包含public class定义";
        }

        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("java_exec_");
            Path sourceFile = tempDir.resolve(className + ".java");
            Files.writeString(sourceFile, code);

            ProcessBuilder compilePb = new ProcessBuilder("javac", sourceFile.toString());
            compilePb.directory(tempDir.toFile());
            compilePb.redirectErrorStream(true);
            Process compileProcess = compilePb.start();

            boolean compileFinished = compileProcess.waitFor(EXECUTION_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (!compileFinished) {
                compileProcess.destroyForcibly();
                return "代码执行失败：编译超时（超过" + EXECUTION_TIMEOUT_SECONDS + "秒）";
            }

            int compileExitCode = compileProcess.exitValue();
            if (compileExitCode != 0) {
                String compileError = readProcessOutput(compileProcess);
                return "代码执行失败：编译错误 - " + compileError.trim();
            }

            ProcessBuilder runPb = new ProcessBuilder("java", "-cp", tempDir.toString(), className);
            runPb.directory(tempDir.toFile());
            runPb.redirectErrorStream(true);
            Process runProcess = runPb.start();

            boolean runFinished = runProcess.waitFor(EXECUTION_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (!runFinished) {
                runProcess.destroyForcibly();
                return "代码执行失败：运行超时（超过" + EXECUTION_TIMEOUT_SECONDS + "秒），可能存在死循环";
            }

            int runExitCode = runProcess.exitValue();
            String actualOutput = readProcessOutput(runProcess).trim();

            if (runExitCode != 0) {
                return "代码执行失败：运行时错误 - " + actualOutput;
            }

            if (expectedOutput != null && actualOutput.equals(expectedOutput.trim())) {
                return "代码执行成功，输出匹配预期结果";
            } else if (expectedOutput != null) {
                return "代码执行成功，但输出不匹配预期结果\n预期输出: " + expectedOutput.trim() + "\n实际输出: " + actualOutput;
            } else {
                return "代码执行成功，实际输出: " + actualOutput;
            }
        } catch (Exception e) {
            return "代码执行失败：" + e.getMessage();
        } finally {
            if (tempDir != null) {
                cleanupTempDir(tempDir, className);
            }
        }
    }

    private String simulateNonJavaExecution(String code, String language, String expectedOutput) {
        StringBuilder result = new StringBuilder();
        result.append("=== 模拟执行结果 ===\n");
        result.append("语言: ").append(language).append("\n");
        result.append("注意: 当前仅支持Java代码的实际执行，以下为模拟分析\n\n");

        String securityCheck = checkCodeSecurity(code);
        if (securityCheck != null) {
            result.append(securityCheck);
            return result.toString();
        }

        boolean hasMainMethod = code.contains("main") || code.contains("def main") || code.contains("function main");
        boolean hasPrintStatement = code.contains("print") || code.contains("console.log") || code.contains("printf") || code.contains("cout");

        if (hasMainMethod || hasPrintStatement) {
            result.append("代码结构看起来可以执行\n");
            if (expectedOutput != null && !expectedOutput.trim().isEmpty()) {
                result.append("预期输出: ").append(expectedOutput.trim()).append("\n");
                result.append("建议在实际环境中验证输出是否匹配");
            }
        } else {
            result.append("代码可能缺少入口函数或输出语句\n");
            result.append("建议添加main函数和输出语句后重新验证");
        }

        return result.toString();
    }

    private String analyzeSyntaxCorrectness(String code, String language) {
        StringBuilder sb = new StringBuilder();
        sb.append("--- 语法正确性 ---\n");

        if ("java".equalsIgnoreCase(language)) {
            int openBraces = countChar(code, '{');
            int closeBraces = countChar(code, '}');
            int openParens = countChar(code, '(');
            int closeParens = countChar(code, ')');
            int openBrackets = countChar(code, '[');
            int closeBrackets = countChar(code, ']');

            if (openBraces != closeBraces) {
                sb.append("⚠ 大括号不匹配: { 有 ").append(openBraces).append(" 个, } 有 ").append(closeBraces).append(" 个\n");
            } else {
                sb.append("✓ 大括号匹配\n");
            }

            if (openParens != closeParens) {
                sb.append("⚠ 圆括号不匹配: ( 有 ").append(openParens).append(" 个, ) 有 ").append(closeParens).append(" 个\n");
            } else {
                sb.append("✓ 圆括号匹配\n");
            }

            if (openBrackets != closeBrackets) {
                sb.append("⚠ 方括号不匹配: [ 有 ").append(openBrackets).append(" 个, ] 有 ").append(closeBrackets).append(" 个\n");
            } else {
                sb.append("✓ 方括号匹配\n");
            }

            if (!code.contains("class ")) {
                sb.append("⚠ 未检测到类定义\n");
            }

            if (!code.contains(";")) {
                sb.append("⚠ 未检测到分号，可能缺少语句终止符\n");
            }
        } else {
            sb.append("当前仅对Java代码进行详细语法分析\n");
        }

        sb.append("\n");
        return sb.toString();
    }

    private String analyzeCommonPatterns(String code, String language) {
        StringBuilder sb = new StringBuilder();
        sb.append("--- 常见模式 ---\n");

        if (code.contains("for (") || code.contains("for(")) {
            sb.append("✓ 检测到for循环\n");
        }
        if (code.contains("while (") || code.contains("while(")) {
            sb.append("✓ 检测到while循环\n");
        }
        if (code.contains("if (") || code.contains("if(")) {
            sb.append("✓ 检测到条件判断\n");
        }
        if (code.contains("switch (") || code.contains("switch(")) {
            sb.append("✓ 检测到switch语句\n");
        }
        if (code.contains("try {") || code.contains("try{")) {
            sb.append("✓ 检测到异常处理\n");
        }
        if (code.contains("interface ")) {
            sb.append("✓ 检测到接口定义\n");
        }
        if (code.contains("extends ")) {
            sb.append("✓ 检测到继承\n");
        }
        if (code.contains("implements ")) {
            sb.append("✓ 检测到接口实现\n");
        }
        if (code.contains("Stream") || code.contains("stream()")) {
            sb.append("✓ 检测到Stream API使用\n");
        }
        if (code.contains("Optional")) {
            sb.append("✓ 检测到Optional使用\n");
        }

        sb.append("\n");
        return sb.toString();
    }

    private String analyzePotentialBugs(String code, String language) {
        StringBuilder sb = new StringBuilder();
        sb.append("--- 潜在问题 ---\n");

        if (code.contains("== null") || code.contains("!= null")) {
            sb.append("⚠ 存在null检查，注意空指针异常风险\n");
        } else if (code.contains(".") && !code.contains("System.")) {
            sb.append("⚠ 未检测到null检查，可能存在空指针异常风险\n");
        }

        if (code.contains(".get(") && !code.contains(".orElse")) {
            sb.append("⚠ 使用Optional.get()未配合orElse，可能抛出NoSuchElementException\n");
        }

        Pattern arrayAccessPattern = Pattern.compile("\\w+\\[\\w+\\]");
        Matcher matcher = arrayAccessPattern.matcher(code);
        if (matcher.find() && !code.contains(".length")) {
            sb.append("⚠ 数组访问未检测到边界检查，可能存在数组越界风险\n");
        }

        if (code.contains("Integer.parseInt") || code.contains("Double.parseDouble")) {
            sb.append("⚠ 数字类型转换，注意NumberFormatException\n");
        }

        if (code.contains("/ 0") || code.contains("/0")) {
            sb.append("⚠ 可能存在除零错误\n");
        }

        if (code.contains("ArrayList<") && code.contains(".remove(")) {
            sb.append("⚠ ArrayList遍历时删除元素可能导致ConcurrentModificationException\n");
        }

        if (code.contains("HashMap<") && !code.contains("ConcurrentHashMap")) {
            sb.append("⚠ 使用HashMap注意线程安全问题\n");
        }

        if (code.contains("== ") && code.contains("new ")) {
            sb.append("⚠ 使用==比较对象引用而非值，建议使用equals()\n");
        }

        sb.append("\n");
        return sb.toString();
    }

    private String analyzeComplexity(String code, String language) {
        StringBuilder sb = new StringBuilder();
        sb.append("--- 复杂度提示 ---\n");

        int nestedLoopCount = countNestedLoops(code);
        if (nestedLoopCount >= 2) {
            sb.append("⚠ 检测到").append(nestedLoopCount).append("层嵌套循环，时间复杂度可能为O(n^").append(nestedLoopCount).append(")\n");
        } else if (nestedLoopCount == 1) {
            sb.append("✓ 检测到单层循环，时间复杂度可能为O(n)\n");
        }

        if (code.contains("Arrays.sort") || code.contains("Collections.sort")) {
            sb.append("✓ 使用排序操作，时间复杂度至少为O(n log n)\n");
        }

        if (code.contains("HashMap") || code.contains("HashSet")) {
            sb.append("✓ 使用哈希数据结构，查找操作平均为O(1)\n");
        }

        if (code.contains("TreeMap") || code.contains("TreeSet")) {
            sb.append("✓ 使用树形数据结构，查找操作为O(log n)\n");
        }

        if (code.contains("recursion") || containsRecursiveCall(code)) {
            sb.append("⚠ 检测到递归调用，注意栈溢出风险和重复计算问题\n");
        }

        if (code.contains("new int[") || code.contains("new String[") || code.contains("new Integer[")) {
            sb.append("ℹ 检测到数组分配，注意空间复杂度\n");
        }

        sb.append("\n");
        return sb.toString();
    }

    private String extractClassName(String code) {
        Pattern pubPattern = Pattern.compile("public\\s+class\\s+(\\w+)");
        Matcher matcher = pubPattern.matcher(code);
        if (matcher.find()) {
            return matcher.group(1);
        }
        Pattern defPattern = Pattern.compile("class\\s+(\\w+)");
        Matcher defMatcher = defPattern.matcher(code);
        if (defMatcher.find()) {
            return defMatcher.group(1);
        }
        return null;
    }

    private String readProcessOutput(Process process) throws Exception {
        StringBuilder output = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                output.append(line).append("\n");
            }
        }
        return output.toString();
    }

    private void cleanupTempDir(Path tempDir, String className) {
        try {
            if (className != null) {
                Files.deleteIfExists(tempDir.resolve(className + ".java"));
                Files.deleteIfExists(tempDir.resolve(className + ".class"));
            }
            Files.deleteIfExists(tempDir);
        } catch (Exception ignored) {
        }
    }

    private int countChar(String code, char c) {
        int count = 0;
        for (char ch : code.toCharArray()) {
            if (ch == c) count++;
        }
        return count;
    }

    private int countNestedLoops(String code) {
        int maxDepth = 0;
        int currentDepth = 0;
        String[] lines = code.split("\n");
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.startsWith("for (") || trimmed.startsWith("for(") ||
                trimmed.startsWith("while (") || trimmed.startsWith("while(")) {
                currentDepth++;
                if (currentDepth > maxDepth) {
                    maxDepth = currentDepth;
                }
            }
            if (trimmed.equals("}")) {
                if (currentDepth > 0) {
                    currentDepth--;
                }
            }
        }
        return maxDepth;
    }

    private boolean containsRecursiveCall(String code) {
        Pattern methodPattern = Pattern.compile("(?:public|private|protected)?\\s+(?:static\\s+)?(?:\\w+(?:<[^>]+>)?)\\s+(\\w+)\\s*\\(");
        Matcher matcher = methodPattern.matcher(code);
        while (matcher.find()) {
            String methodName = matcher.group(1);
            if (code.contains(methodName + "(") && code.indexOf(methodName + "(") != matcher.start()) {
                return true;
            }
        }
        return false;
    }
}
