package com.droidstudio;

import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.graphics.Typeface;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lightweight syntax highlighter for Java, XML, HTML, Dart, Kotlin.
 * Uses regex patterns - fast enough for phone screens.
 */
public final class SyntaxHighlighter {

    // VS Code theme colors (from colors.xml)
    private static final int C_KEYWORD = 0xFFC586C0;      // purple
    private static final int C_TYPE    = 0xFF4EC9B0;      // teal
    private static final int C_STRING  = 0xFFCE9178;      // orange-brown
    private static final int C_NUMBER  = 0xFFB5CEA8;      // light green
    private static final int C_COMMENT = 0xFF6A9955;      // green
    private static final int C_FUNCTION = 0xFFDCDCAA;     // yellow
    private static final int C_CLASS   = 0xFF4EC9B0;      // teal
    private static final int C_VAR     = 0xFF9CDCFE;      // light blue
    private static final int C_CONST   = 0xFF4FC1FF;      // cyan
    private static final int C_TAG     = 0xFF569CD6;      // blue (HTML/XML tag)
    private static final int C_ATTR    = 0xFF9CDCFE;      // light blue (attribute)
    private static final int C_ATTR_VAL = 0xFFCE9178;     // orange-brown (attr value)
    private static final int C_BRACKET = 0xFFD4D4D4;      // default
    private static final int C_REGEX   = 0xFFD16969;      // red

    // Pre-compiled patterns (language-agnostic)
    private static final Pattern P_COMMENT_SL = Pattern.compile("//.*");
    private static final Pattern P_COMMENT_ML = Pattern.compile("/\\*.*?\\*/", Pattern.DOTALL);
    private static final Pattern P_STRING_DQ = Pattern.compile("\"(?:\\\\.|[^\"\\\\])*\"");
    private static final Pattern P_STRING_SQ = Pattern.compile("'(?:\\\\.|[^'\\\\])*'");
    private static final Pattern P_NUMBER = Pattern.compile("\\b\\d+(\\.\\d+)?\\b");
    private static final Pattern P_HEX = Pattern.compile("\\b0x[0-9a-fA-F]+\\b");

    // Language-specific keyword patterns
    private static final Pattern P_JAVA_KW = Pattern.compile(
        "\\b(abstract|assert|boolean|break|byte|case|catch|char|class|const|continue|default|do|double|else|enum|extends|final|finally|float|for|goto|if|implements|import|instanceof|int|interface|long|native|new|package|private|protected|public|return|short|static|strictfp|super|switch|synchronized|this|throw|throws|transient|try|void|volatile|while|true|false|null)\\b"
    );
    private static final Pattern P_JAVA_TYPE = Pattern.compile(
        "\\b(String|Object|Integer|Long|Double|Float|Boolean|Byte|Character|Short|List|Set|Map|ArrayList|HashMap|HashSet|Runnable|Thread|Exception|Error|Throwable|Activity|Context|View|ViewGroup|Bundle|Intent|Handler|Looper|Message|Log|Toast|TextView|Button|EditText|ImageView|LinearLayout|RelativeLayout|ScrollView|Adapter|LayoutInflater|Resources|SharedPreferences|Editor|Build|Manifest|R|android\\.|java\\.|javax\\.|kotlin\\.)\\b"
    );
    private static final Pattern P_XML_TAG = Pattern.compile("</?([a-zA-Z_][a-zA-Z0-9_:.-]*)\\b");
    private static final Pattern P_XML_ATTR = Pattern.compile("\\b([a-zA-Z_:][a-zA-Z0-9_:.-]*)\\s*=");
    private static final Pattern P_DART_KW = Pattern.compile(
        "\\b(var|final|const|void|dynamic|int|double|String|bool|List|Set|Map|Future|Stream|async|await|if|else|for|while|do|switch|case|default|break|continue|return|throw|try|catch|finally|class|extends|implements|with|mixin|abstract|interface|enum|import|export|library|part|static|final|const|factory|operator|get|set|new|this|super|null|true|false)\\b"
    );
    private static final Pattern P_KOTLIN_KW = Pattern.compile(
        "\\b(package|import|class|interface|object|fun|val|var|when|if|else|for|while|do|return|break|continue|throw|try|catch|finally|as|is|in|super|this|null|true|false|const|lateinit|by|where|reified|inline|tailrec|operator|data|sealed|open|abstract|final|enum|annotation|companion|init|get|set|field|property|param|setparam|delegate|internal|expect|actual|suspend|typealias|private|protected|public|internal)\\b"
    );

    private SyntaxHighlighter() {}

    /**
     * Highlight code based on file extension.
     */
    public static Spannable highlight(String code, String fileName) {
        SpannableStringBuilder sb = new SpannableStringBuilder(code);
        String ext = fileName != null && fileName.contains(".") ? fileName.substring(fileName.lastIndexOf('.') + 1).toLowerCase() : "";
        boolean isXml = "xml".equals(ext) || "html".equals(ext) || "xhtml".equals(ext) || "svg".equals(ext) || "manifest".equals(ext) || "layout".equals(ext) || "menu".equals(ext);
        boolean isJava = "java".equals(ext);
        boolean isDart = "dart".equals(ext);
        boolean isKotlin = "kt".equals(ext) || "kts".equals(ext);

        // 1. Multi-line comments first (so they don't interfere)
        applyPattern(sb, P_COMMENT_ML, C_COMMENT);

        // 2. Single-line comments
        applyPattern(sb, P_COMMENT_SL, C_COMMENT);

        // 3. Strings
        applyPattern(sb, P_STRING_DQ, C_STRING);
        applyPattern(sb, P_STRING_SQ, C_STRING);

        // 4. Numbers
        applyPattern(sb, P_NUMBER, C_NUMBER);
        applyPattern(sb, P_HEX, C_NUMBER);

        if (isXml) {
            applyXml(sb);
        } else if (isJava) {
            applyJava(sb);
        } else if (isDart) {
            applyPattern(sb, P_DART_KW, C_KEYWORD);
        } else if (isKotlin) {
            applyPattern(sb, P_KOTLIN_KW, C_KEYWORD);
        }

        return sb;
    }

    private static void applyXml(SpannableStringBuilder sb) {
        // Tags
        Matcher m = P_XML_TAG.matcher(sb);
        while (m.find()) {
            // tag name is group 1
            int start = m.start(1);
            int end = m.end(1);
            if (start >= 0 && end <= sb.length()) {
                sb.setSpan(new ForegroundColorSpan(C_TAG), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        // Attributes
        m = P_XML_ATTR.matcher(sb);
        while (m.find()) {
            int start = m.start(1);
            int end = m.end(1);
            if (start >= 0 && end <= sb.length()) {
                sb.setSpan(new ForegroundColorSpan(C_ATTR), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        // Attribute values (already covered by string patterns)
    }

    private static void applyJava(SpannableStringBuilder sb) {
        applyPattern(sb, P_JAVA_KW, C_KEYWORD);
        applyPattern(sb, P_JAVA_TYPE, C_TYPE);
        // Function calls: word followed by (
        Pattern pFn = Pattern.compile("\\b([a-zA-Z_][a-zA-Z0-9_]*)\\s*\\(");
        Matcher m = pFn.matcher(sb);
        while (m.find()) {
            int start = m.start(1);
            int end = m.end(1);
            // Exclude keywords that are not function calls
            String word = sb.subSequence(start, end).toString();
            if (!isJavaKeyword(word)) {
                sb.setSpan(new ForegroundColorSpan(C_FUNCTION), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        // Class names after 'class' or 'interface'
        Pattern pClass = Pattern.compile("\\b(class|interface)\\s+([a-zA-Z_][a-zA-Z0-9_]*)");
        m = pClass.matcher(sb);
        while (m.find()) {
            int start = m.start(2);
            int end = m.end(2);
            sb.setSpan(new ForegroundColorSpan(C_CLASS), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    private static boolean isJavaKeyword(String s) {
        return P_JAVA_KW.matcher(s).matches();
    }

    private static void applyPattern(SpannableStringBuilder sb, Pattern p, int color) {
        Matcher m = p.matcher(sb);
        while (m.find()) {
            int start = m.start();
            int end = m.end();
            if (start < end && end <= sb.length()) {
                sb.setSpan(new ForegroundColorSpan(color), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
    }
}