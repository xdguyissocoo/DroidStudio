package com.droidstudio;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * DroidStudio - VS Code-inspired mobile Android IDE with an embedded Linux
 * build environment and an AI assistant that can generate/fix project files.
 */
public class MainActivity extends Activity {

    private static final int MODE_CODE = 0;
    private static final int MODE_PREVIEW = 1;
    private static final int MODE_TERMINAL = 2;
    private static final int MODE_AI = 3;

    private static final String AI_SYSTEM_PROMPT =
            "You are DroidStudio AI, an expert Android developer inside a mobile IDE.\n" +
            "The on-device build pipeline is: aapt2 compile/link (Android API 33, minSdk 24, targetSdk 33) " +
            "-> Eclipse Java Compiler (Java 8 source/target) -> D8 -> apksigner.\n" +
            "Constraints: NO Gradle, NO Kotlin, NO AndroidX, NO external libraries, NO Maven. " +
            "Only android.jar platform APIs and your project's own files.\n" +
            "When editing the project, output COMPLETE file contents in fenced blocks like this:\n" +
            "```file:src/com/example/myapp/MainActivity.java\n" +
            "// entire file content\n" +
            "```\n" +
            "Use paths relative to the project root. Include AndroidManifest.xml, res/layout/*.xml, " +
            "res/values/strings.xml and src/<package>/*.java as required. Reference resources via your " +
            "manifest's own package R class. Keep code minimal, self-contained, and compilable. " +
            "Explain briefly outside the code blocks.";

    // Views
    private TextView tvStatusBar;
    private TextView tvOutput;
    private LinearLayout sidebarRoot;
    private TextView tabCode;
    private TextView tabPreview;
    private TextView tabTerminal;
    private TextView tabAi;
    private LinearLayout terminalPanel;
    private EditText etTerminal;
    private Button btnTermRun;
    private TextView tvTerminal;
    private ScrollView terminalScroll;
    private LinearLayout aiPanel;
    private LinearLayout aiSettingsBox;
    private Button btnAiSettings;
    private Spinner spAiProvider;
    private EditText etAiKey;
    private EditText etAiUrl;
    private EditText etAiModel;
    private EditText etAiPrompt;
    private TextView tvAiChat;
    private ScrollView aiScroll;
    private Button btnAiSend;
    private Button btnAiGenerate;
    private Button btnAiFix;
    private Button btnAiClear;
    private CheckBox cbAiAutoBuild;
    private ScrollView editorScroll;
    private EditText codeEditor;
    private TextView lineNumbers;
    private WebView previewWebView;
    private Button btnQuickBuild;
    private Button btnOpenProject;
    private Button btnSave;
    private Button btnInstall;

    // State
    private String PROJECTS_ROOT;
    private File currentProject = null;
    private File currentFile = null;
    private int activeMode = MODE_CODE;
    private String language = "java";
    private boolean aiBusy = false;
    private final Set<String> collapsedDirs = new HashSet<String>();
    private final Handler uiHandler = new Handler();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        PROJECTS_ROOT = new File(getFilesDir(), "projects").getAbsolutePath();
        new File(PROJECTS_ROOT).mkdirs();

        tvStatusBar = findViewById(R.id.tv_status_bar);
        tvOutput = findViewById(R.id.tv_output);
        sidebarRoot = findViewById(R.id.sidebar_root);
        tabCode = findViewById(R.id.tab_code);
        tabPreview = findViewById(R.id.tab_preview);
        tabTerminal = findViewById(R.id.tab_terminal);
        tabAi = findViewById(R.id.tab_ai);
        terminalPanel = findViewById(R.id.terminal_panel);
        etTerminal = findViewById(R.id.et_terminal);
        btnTermRun = findViewById(R.id.btn_term_run);
        tvTerminal = findViewById(R.id.tv_terminal);
        terminalScroll = findViewById(R.id.terminal_scroll);
        aiPanel = findViewById(R.id.ai_panel);
        aiSettingsBox = findViewById(R.id.ai_settings_box);
        btnAiSettings = findViewById(R.id.btn_ai_settings);
        spAiProvider = findViewById(R.id.sp_ai_provider);
        etAiKey = findViewById(R.id.et_ai_key);
        etAiUrl = findViewById(R.id.et_ai_url);
        etAiModel = findViewById(R.id.et_ai_model);
        etAiPrompt = findViewById(R.id.et_ai_prompt);
        tvAiChat = findViewById(R.id.tv_ai_chat);
        aiScroll = findViewById(R.id.ai_scroll);
        btnAiSend = findViewById(R.id.btn_ai_send);
        btnAiGenerate = findViewById(R.id.btn_ai_generate);
        btnAiFix = findViewById(R.id.btn_ai_fix);
        btnAiClear = findViewById(R.id.btn_ai_clear);
        cbAiAutoBuild = findViewById(R.id.cb_ai_autobuild);
        editorScroll = findViewById(R.id.editor_scroll);
        codeEditor = findViewById(R.id.code_editor);
        lineNumbers = findViewById(R.id.line_numbers);
        previewWebView = findViewById(R.id.preview_webview);
        btnQuickBuild = findViewById(R.id.btn_quick_build);
        btnOpenProject = findViewById(R.id.btn_open_project);
        btnSave = findViewById(R.id.btn_save);
        btnInstall = findViewById(R.id.btn_install);

        ((TextView) findViewById(R.id.tv_title)).setText("DroidStudio");
        codeEditor.setTextSize(14f);
        codeEditor.setTypeface(android.graphics.Typeface.MONOSPACE);
        lineNumbers.setTextSize(14f);
        lineNumbers.setTypeface(android.graphics.Typeface.MONOSPACE);
        tvStatusBar.setTextSize(12f);
        tvOutput.setTextSize(12f);
        tvOutput.setTypeface(android.graphics.Typeface.MONOSPACE);
        tabCode.setTextSize(14f);
        tabPreview.setTextSize(14f);
        tabTerminal.setTextSize(14f);
        tabAi.setTextSize(14f);
        btnQuickBuild.setText("Build APK");
        btnOpenProject.setText("Projects");
        btnSave.setText("Save");
        btnInstall.setText("Install");

        btnOpenProject.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openProjectChooser(); }
        });
        btnSave.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { saveCurrentFile(); }
        });
        btnQuickBuild.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { buildAPK(); }
        });
        btnInstall.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { installLastApk(); }
        });
        tabCode.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { switchTab(MODE_CODE); }
        });
        tabPreview.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { switchTab(MODE_PREVIEW); }
        });
        tabTerminal.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { switchTab(MODE_TERMINAL); }
        });
        tabAi.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { switchTab(MODE_AI); }
        });
        btnTermRun.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { runTerminalCommand(); }
        });
        etTerminal.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent event) {
                runTerminalCommand();
                return true;
            }
        });

        // AI assistant wiring
        loadAiSettings();
        btnAiSettings.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean show = aiSettingsBox.getVisibility() != View.VISIBLE;
                aiSettingsBox.setVisibility(show ? View.VISIBLE : View.GONE);
                btnAiSettings.setText(show ? "Hide Key" : "API Key");
            }
        });
        findViewById(R.id.btn_ai_save).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                saveAiSettings();
                aiSettingsBox.setVisibility(View.GONE);
                btnAiSettings.setText("API Key");
            }
        });
        spAiProvider.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int pos, long id) {
                if (etAiUrl.getText().toString().trim().isEmpty()) {
                    etAiUrl.setHint(AiHelper.defaultUrl(pos));
                }
                if (etAiModel.getText().toString().trim().isEmpty()) {
                    etAiModel.setHint(AiHelper.defaultModel(pos));
                }
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
        btnAiSend.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { askAi("chat"); }
        });
        btnAiGenerate.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { askAi("generate"); }
        });
        btnAiFix.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { askAi("fix"); }
        });
        btnAiClear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { tvAiChat.setText(""); }
        });
        etAiPrompt.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent event) {
                askAi("chat");
                return true;
            }
        });
        appendAi("DroidStudio AI ready.\n" +
                "1) Tap API Key, pick a provider (OpenAI / Gemini / OpenRouter / Groq), paste your key and tap Save Key.\n" +
                "2) Describe an app and tap Generate App, or tap Fix Error after a failed build.\n" +
                "AI writes files into your project; with Auto-build on, it builds the APK automatically.\n\n");

        codeEditor.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int a) {
                updateLineNumbers();
                if (activeMode == MODE_PREVIEW) updateLivePreview();
            }
            @Override public void afterTextChanged(android.text.Editable e) {}
        });

        switchTab(MODE_CODE);
        logOutput("DroidStudio v1.2 - embedded Linux toolchain + AI assistant starting...");
        updateStatus("Installing Linux toolchain...");

        new Thread(new Runnable() {
            @Override public void run() {
                final boolean ok = LinuxEnv.install(MainActivity.this, new LinuxEnv.Log() {
                    @Override public void line(final String l) {
                        runOnUiThread(new Runnable() {
                            @Override public void run() { logOutput("[env] " + l); }
                        });
                    }
                });
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        logOutput(ok
                                ? "Embedded toolchain ready: aapt2, busybox, ecj, d8, apksigner, android.jar"
                                : "Toolchain install failed - check available storage");
                        updateStatus(ok ? "Linux toolchain ready" : "Toolchain error");
                        ensureSampleProject();
                    }
                });
            }
        }).start();
    }

    /* ---------- AI settings & chat ---------- */

    private void loadAiSettings() {
        spAiProvider.setSelection(AiHelper.getProvider(this));
        etAiKey.setText(AiHelper.getKey(this));
        etAiUrl.setText(AiHelper.getBaseUrl(this));
        etAiModel.setText(AiHelper.getModel(this));
        int p = spAiProvider.getSelectedItemPosition();
        etAiUrl.setHint(AiHelper.defaultUrl(p));
        etAiModel.setHint(AiHelper.defaultModel(p));
        boolean needsKey = AiHelper.getKey(this).isEmpty();
        aiSettingsBox.setVisibility(needsKey ? View.VISIBLE : View.GONE);
        btnAiSettings.setText(needsKey ? "Hide Key" : "API Key");
    }

    private void saveAiSettings() {
        int p = spAiProvider.getSelectedItemPosition();
        AiHelper.saveSettings(this, p,
                etAiKey.getText().toString(),
                etAiUrl.getText().toString(),
                etAiModel.getText().toString());
        updateStatus(AiHelper.getKey(this).isEmpty()
                ? "AI key cleared" : "AI key saved (" + AiHelper.defaultModel(p) + ")");
        Toast.makeText(this, "AI settings saved privately on this device", Toast.LENGTH_SHORT).show();
    }

    private void appendAi(final String text) {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                tvAiChat.append(text);
                aiScroll.post(new Runnable() {
                    @Override public void run() { aiScroll.fullScroll(ScrollView.FOCUS_DOWN); }
                });
            }
        });
    }

    private void setAiBusy(final boolean busy) {
        aiBusy = busy;
        runOnUiThread(new Runnable() {
            @Override public void run() {
                btnAiSend.setEnabled(!busy);
                btnAiGenerate.setEnabled(!busy);
                btnAiFix.setEnabled(!busy);
            }
        });
    }

    private void askAi(final String action) {
        if (aiBusy) return;
        saveCurrentFile();
        if (currentProject == null) {
            Toast.makeText(this, "Open a project first", Toast.LENGTH_SHORT).show();
            return;
        }
        final String typed = etAiPrompt.getText().toString().trim();
        String userPrompt;
        if ("fix".equals(action)) {
            userPrompt = "Fix the build error in this project and output complete corrected file blocks.\n\n" +
                    "BUILD LOG:\n" + tail(readFile(new File(getFilesDir(), "build.log")), 4500) +
                    "\n\nPROJECT CONTEXT:\n" + projectContext();
            etAiPrompt.setText("");
        } else if ("generate".equals(action)) {
            String desc = typed.isEmpty()
                    ? "Create a complete, polished Android app: a simple calculator with a display and number/operator buttons."
                    : typed;
            userPrompt = "Create a COMPLETE working Android application for this request:\n" + desc +
                    "\n\nOutput ALL files needed to build it (AndroidManifest.xml, res/values/strings.xml, " +
                    "res/layout/*.xml, src/<package>/*.java) as complete ```file:... blocks. " +
                    "Replace/remove the old sample files as needed.\n\nCURRENT PROJECT:\n" + projectContext();
            etAiPrompt.setText("");
        } else {
            if (typed.isEmpty()) {
                Toast.makeText(this, "Type a message for AI", Toast.LENGTH_SHORT).show();
                return;
            }
            userPrompt = typed + "\n\nPROJECT CONTEXT:\n" + projectContext();
            etAiPrompt.setText("");
        }

        final int provider = spAiProvider.getSelectedItemPosition();
        final String key = etAiKey.getText().toString();
        final String url = etAiUrl.getText().toString();
        final String model = etAiModel.getText().toString();
        final String finalPrompt = userPrompt;

        appendAi("\n> " + ("generate".equals(action) ? "[Generate App] " : ("fix".equals(action) ? "[Fix Error] " : ""))
                + (typed.isEmpty() ? "(using project context)" : typed) + "\n");
        setAiBusy(true);
        updateStatus("AI thinking...");

        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final String reply = AiHelper.callApi(provider, url, key, model, AI_SYSTEM_PROMPT, finalPrompt);
                    appendAi(reply + "\n");
                    final List<String> files = AiHelper.applyFiles(currentProject, reply);
                    uiHandler.post(new Runnable() {
                        @Override public void run() {
                            if (!files.isEmpty()) {
                                refreshSidebar();
                                logOutput("AI wrote " + files.size() + " file(s): " + files);
                                appendAi("\n[Applied " + files.size() + " file(s) to " + currentProject.getName() + "]\n");
                                if (cbAiAutoBuild.isChecked()) {
                                    Toast.makeText(MainActivity.this,
                                            "AI updated " + files.size() + " file(s) - building APK...",
                                            Toast.LENGTH_SHORT).show();
                                    switchTab(MODE_CODE);
                                    buildAPK();
                                } else {
                                    Toast.makeText(MainActivity.this,
                                            "AI updated " + files.size() + " file(s) - tap Build APK",
                                            Toast.LENGTH_LONG).show();
                                }
                            } else {
                                updateStatus("AI replied");
                            }
                        }
                    });
                } catch (final Exception e) {
                    appendAi("\n[AI error] " + (e.getMessage() == null ? e.toString() : e.getMessage()) + "\n");
                    uiHandler.post(new Runnable() {
                        @Override public void run() {
                            updateStatus("AI error");
                            Toast.makeText(MainActivity.this, "AI error: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        }
                    });
                } finally {
                    setAiBusy(false);
                }
            }
        }).start();
    }

    private String projectContext() {
        StringBuilder sb = new StringBuilder();
        sb.append("Project: ").append(currentProject.getName()).append("\nFiles:\n");
        listRelative(currentProject, "", sb, 0);
        if (currentFile != null && currentFile.isFile()) {
            sb.append("\nCurrent file: ").append(relativePath(currentFile))
                    .append("\n```\n").append(tail(readFile(currentFile), 9000)).append("\n```\n");
        }
        return tail(sb.toString(), 11000);
    }

    private void listRelative(File dir, String prefix, StringBuilder sb, int depth) {
        if (depth > 5) return;
        File[] fs = dir.listFiles();
        if (fs == null) return;
        Arrays.sort(fs);
        for (File f : fs) {
            String name = f.getName();
            if (f.isHidden() || name.equals("build") || name.equals(".git") || name.equals("libs")) continue;
            sb.append(prefix).append(name).append(f.isDirectory() ? "/" : "").append('\n');
            if (f.isDirectory()) listRelative(f, prefix + name + "/", sb, depth + 1);
        }
    }

    private String relativePath(File f) {
        String base = currentProject.getAbsolutePath() + File.separator;
        String path = f.getAbsolutePath();
        return path.startsWith(base) ? path.substring(base.length()) : path;
    }

    private String tail(String s, int max) {
        if (s == null) return "";
        if (s.length() <= max) return s;
        return "[...truncated...]\n" + s.substring(s.length() - max);
    }

    /* ---------- UI tabs ---------- */

    private void switchTab(int mode) {
        activeMode = mode;
        int activeFg = 0xFFDCDCAA, inactiveFg = 0xFF858585;
        int activeBg = 0xFF2D2D2D, inactiveBg = 0xFF252526;

        tabCode.setTextColor(mode == MODE_CODE ? activeFg : inactiveFg);
        tabPreview.setTextColor(mode == MODE_PREVIEW ? activeFg : inactiveFg);
        tabTerminal.setTextColor(mode == MODE_TERMINAL ? activeFg : inactiveFg);
        tabAi.setTextColor(mode == MODE_AI ? activeFg : inactiveFg);
        tabCode.setBackgroundColor(mode == MODE_CODE ? activeBg : inactiveBg);
        tabPreview.setBackgroundColor(mode == MODE_PREVIEW ? activeBg : inactiveBg);
        tabTerminal.setBackgroundColor(mode == MODE_TERMINAL ? activeBg : inactiveBg);
        tabAi.setBackgroundColor(mode == MODE_AI ? activeBg : inactiveBg);

        editorScroll.setVisibility(mode == MODE_CODE ? View.VISIBLE : View.GONE);
        previewWebView.setVisibility(mode == MODE_PREVIEW ? View.VISIBLE : View.GONE);
        terminalPanel.setVisibility(mode == MODE_TERMINAL ? View.VISIBLE : View.GONE);
        aiPanel.setVisibility(mode == MODE_AI ? View.VISIBLE : View.GONE);

        if (mode == MODE_TERMINAL) {
            if (tvTerminal.getText().length() == 0) {
                tvTerminal.append("DroidStudio Linux Terminal (busybox + Android build tools)\n");
                tvTerminal.append("Type 'help' for commands, 'build' to compile the current project.\n\n");
            }
        } else if (mode == MODE_CODE) {
            updateLineNumbers();
        } else if (mode == MODE_PREVIEW) {
            updateLivePreview();
        } else if (mode == MODE_AI) {
            aiScroll.post(new Runnable() {
                @Override public void run() { aiScroll.fullScroll(ScrollView.FOCUS_DOWN); }
            });
        }
    }

    private void updateLineNumbers() {
        int lines = codeEditor.getText().toString().split("\n", -1).length;
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i <= lines; i++) sb.append(i).append("\n");
        lineNumbers.setText(sb.toString());
    }

    private void updateLivePreview() {
        String content = codeEditor.getText().toString();
        String body;
        if ("html".equals(language) || "htm".equals(language)) {
            body = content;
        } else if ("js".equals(language)) {
            body = "<!DOCTYPE html><html><body style='background:#1e1e1e;color:#d4d4d4;font-family:monospace'>"
                    + "<div id='out'></div><script>console.log=function(s){document.getElementById('out').innerText+=s+'\\n'};"
                    + content + "</script></body></html>";
        } else {
            body = "<!DOCTYPE html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'>"
                    + "<style>body{color:#D4D4D4;background:#1E1E1E;font-family:monospace;padding:12px;white-space:pre-wrap}"
                    + "</style></head><body>" + android.text.Html.escapeHtml(content) + "</body></html>";
        }
        previewWebView.loadDataWithBaseURL("file:///android_asset/", body, "text/html", "UTF-8", null);
    }

    private void updateStatus(String msg) {
        tvStatusBar.setText(msg);
    }

    private void logOutput(String msg) {
        if (msg == null || msg.isEmpty()) return;
        tvOutput.append(msg + "\n");
        final ScrollView scroll = findViewById(R.id.output_scroll);
        scroll.post(new Runnable() {
            @Override public void run() { scroll.fullScroll(ScrollView.FOCUS_DOWN); }
        });
    }

    /* ---------- File explorer ---------- */

    private void refreshSidebar() {
        sidebarRoot.removeAllViews();
        if (currentProject == null) return;

        TextView header = new TextView(this);
        header.setText("EXPLORER  •  " + currentProject.getName());
        header.setTextColor(0xFFCCCCCC);
        header.setTextSize(12f);
        header.setPadding(8, 10, 8, 8);
        header.setBackgroundColor(0xFF333333);
        sidebarRoot.addView(header);

        addDirToSidebar(currentProject, 0);
    }

    private void addDirToSidebar(File dir, int depth) {
        File[] files = dir.listFiles();
        if (files == null) return;
        Arrays.sort(files, new java.util.Comparator<File>() {
            @Override public int compare(File a, File b) {
                if (a.isDirectory() != b.isDirectory()) return a.isDirectory() ? -1 : 1;
                return a.getName().compareToIgnoreCase(b.getName());
            }
        });
        for (final File f : files) {
            String name = f.getName();
            if (f.isHidden() || name.equals("build") || name.equals(".git") || name.equals("libs")) continue;
            boolean collapsed = collapsedDirs.contains(f.getAbsolutePath());
            Button b = new Button(this);
            b.setText(f.isDirectory() ? (collapsed ? "▸ " : "▾ ") + name : "  " + name);
            b.setTextSize(12f);
            b.setTextColor(f.isDirectory() ? 0xFF9CDCFE : (currentFile != null && currentFile.equals(f) ? 0xFFDCDCAA : 0xFFCCCCCC));
            b.setBackgroundColor(0xFF252526);
            b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            int pad = dp(6 + depth * 10);
            b.setPadding(pad, dp(4), dp(4), dp(4));
            b.setSingleLine(true);
            b.setEllipsize(TextUtils.TruncateAt.END);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (f.isDirectory()) {
                        String key = f.getAbsolutePath();
                        if (!collapsedDirs.add(key)) collapsedDirs.remove(key);
                        refreshSidebar();
                    } else {
                        openFile(f);
                    }
                }
            });
            sidebarRoot.addView(b);
            if (f.isDirectory() && !collapsed) addDirToSidebar(f, depth + 1);
        }
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private void openFile(File f) {
        if (f == null || !f.isFile()) return;
        saveCurrentFile();
        currentFile = f;
        language = detectLanguage(f.getName());
        String content = readFile(f);
        codeEditor.setText(SyntaxHighlighter.highlight(content, f.getName()));
        updateLineNumbers();
        updateStatus(f.getName() + "  •  " + language);
        switchTab(MODE_CODE);
        refreshSidebar();
        logOutput("Opened: " + f.getAbsolutePath());
    }

    private String detectLanguage(String name) {
        String n = name.toLowerCase();
        if (n.endsWith(".html") || n.endsWith(".htm")) return "html";
        if (n.endsWith(".js")) return "js";
        if (n.endsWith(".dart")) return "dart";
        if (n.endsWith(".xml")) return "xml";
        if (n.endsWith(".kt") || n.endsWith(".kts")) return "kotlin";
        if (n.endsWith(".java")) return "java";
        return "text";
    }

    /* ---------- Projects & templates ---------- */

    private void ensureSampleProject() {
        File sample = new File(PROJECTS_ROOT, "HelloDroid");
        if (!sample.isDirectory()) {
            createAndroidProject(sample, "HelloDroid", "com.example.hellodroid");
        }
        if (currentProject == null) {
            openProject(sample);
            File main = new File(sample, "src/com/example/hellodroid/MainActivity.java");
            if (main.isFile()) openFile(main);
        }
    }

    private void openProjectChooser() {
        final List<File> list = new ArrayList<File>();
        File[] dirs = new File(PROJECTS_ROOT).listFiles(new java.io.FilenameFilter() {
            @Override public boolean accept(File dir, String name) { return new File(dir, name).isDirectory(); }
        });
        if (dirs != null) {
            Arrays.sort(dirs);
            for (File d : dirs) list.add(d);
        }
        final String[] names = new String[list.size() + 1];
        for (int i = 0; i < list.size(); i++) names[i] = list.get(i).getName() + "/";
        names[list.size()] = "+ New Project...";
        new AlertDialog.Builder(this)
                .setTitle("Projects")
                .setItems(names, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        if (which == list.size()) chooseTemplate();
                        else openProject(list.get(which));
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void chooseTemplate() {
        final String[] templates = {"Android App (Java)", "Flutter App (Dart)", "HTML / Web Page"};
        new AlertDialog.Builder(this)
                .setTitle("New Project Template")
                .setItems(templates, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        promptProjectName(which);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void promptProjectName(final int template) {
        final EditText input = new EditText(this);
        input.setHint("Project name (e.g. MyApp)");
        input.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle("Project Name")
                .setView(input)
                .setPositiveButton("Create", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        String name = input.getText().toString().trim().replaceAll("[^a-zA-Z0-9_]", "");
                        if (name.isEmpty()) {
                            Toast.makeText(MainActivity.this, "Enter a valid name", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        File dir = new File(PROJECTS_ROOT, name);
                        if (dir.exists()) {
                            Toast.makeText(MainActivity.this, "Project already exists", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (template == 0) {
                            createAndroidProject(dir, name, "com.example." + name.toLowerCase());
                        } else if (template == 1) {
                            createFlutterProject(dir, name);
                        } else {
                            createWebProject(dir, name);
                        }
                        openProject(dir);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void createAndroidProject(File dir, String name, String pkg) {
        dir.mkdirs();
        String javaDir = pkg.replace('.', '/');
        new File(dir, "src/" + javaDir).mkdirs();
        new File(dir, "res/layout").mkdirs();
        new File(dir, "res/values").mkdirs();

        writeFile(new File(dir, "AndroidManifest.xml"),
                "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
                "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\"\n" +
                "    package=\"" + pkg + "\">\n" +
                "    <application android:label=\"@string/app_name\" android:theme=\"@android:style/Theme.Material.Light\">\n" +
                "        <activity android:name=\".MainActivity\" android:exported=\"true\">\n" +
                "            <intent-filter>\n" +
                "                <action android:name=\"android.intent.action.MAIN\" />\n" +
                "                <category android:name=\"android.intent.category.LAUNCHER\" />\n" +
                "            </intent-filter>\n" +
                "        </activity>\n" +
                "    </application>\n" +
                "</manifest>\n");

        writeFile(new File(dir, "res/values/strings.xml"),
                "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
                "<resources>\n" +
                "    <string name=\"app_name\">" + name + "</string>\n" +
                "    <string name=\"hello\">Hello from " + name + "!</string>\n" +
                "</resources>\n");

        writeFile(new File(dir, "res/layout/activity_main.xml"),
                "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
                "<LinearLayout xmlns:android=\"http://schemas.android.com/apk/res/android\"\n" +
                "    android:layout_width=\"match_parent\" android:layout_height=\"match_parent\"\n" +
                "    android:orientation=\"vertical\" android:gravity=\"center\" android:padding=\"24dp\">\n" +
                "    <TextView android:id=\"@+id/hello_text\"\n" +
                "        android:layout_width=\"wrap_content\" android:layout_height=\"wrap_content\"\n" +
                "        android:text=\"@string/hello\" android:textSize=\"22sp\" />\n" +
                "</LinearLayout>\n");

        writeFile(new File(dir, "src/" + javaDir + "/MainActivity.java"),
                "package " + pkg + ";\n\n" +
                "import android.app.Activity;\n" +
                "import android.os.Bundle;\n" +
                "import android.widget.TextView;\n\n" +
                "public class MainActivity extends Activity {\n" +
                "    @Override protected void onCreate(Bundle savedInstanceState) {\n" +
                "        super.onCreate(savedInstanceState);\n" +
                "        setContentView(R.layout.activity_main);\n" +
                "        TextView tv = findViewById(R.id.hello_text);\n" +
                "        tv.append(\"\\n\\nBuilt with DroidStudio!\");\n" +
                "    }\n" +
                "}\n");

        writeFile(new File(dir, "README.md"),
                "# " + name + "\n\nAndroid project created in DroidStudio.\n\n" +
                "Tap **Build APK** to compile, dex, package and sign it right on your phone.\n" +
                "The signed APK is saved to `Downloads/DroidStudio/` and can be installed with **Install**.\n");
        ensureBuildScript(dir);
    }

    private void createFlutterProject(File dir, String name) {
        dir.mkdirs();
        new File(dir, "lib").mkdirs();
        writeFile(new File(dir, "pubspec.yaml"),
                "name: " + name.toLowerCase() + "\n" +
                "description: Flutter app created in DroidStudio\n" +
                "version: 1.0.0+1\n\n" +
                "environment:\n  sdk: '>=3.0.0 <4.0.0'\n\n" +
                "dependencies:\n  flutter:\n    sdk: flutter\n");
        writeFile(new File(dir, "lib/main.dart"),
                "import 'package:flutter/material.dart';\n\n" +
                "void main() => runApp(const MyApp());\n\n" +
                "class MyApp extends StatelessWidget {\n" +
                "  const MyApp({super.key});\n" +
                "  @override Widget build(BuildContext context) {\n" +
                "    return MaterialApp(\n" +
                "      home: Scaffold(\n" +
                "        appBar: AppBar(title: const Text('" + name + "')),\n" +
                "        body: const Center(child: Text('Hello from DroidStudio + Flutter!')),\n" +
                "      ),\n" +
                "    );\n" +
                "  }\n" +
                "}\n");
        writeFile(new File(dir, "README.md"),
                "# " + name + " (Flutter)\n\n" +
                "Edit `lib/main.dart` and tap **Build APK**.\n\n" +
                "Flutter builds require the Flutter SDK on the device (e.g. via Termux).\n" +
                "Android (Java) projects build completely offline with the bundled toolchain.\n");
    }

    private void createWebProject(File dir, String name) {
        dir.mkdirs();
        writeFile(new File(dir, "index.html"),
                "<!DOCTYPE html>\n<html>\n<head>\n" +
                "    <meta charset=\"utf-8\">\n" +
                "    <meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">\n" +
                "    <title>" + name + "</title>\n" +
                "    <link rel=\"stylesheet\" href=\"style.css\">\n" +
                "</head>\n<body>\n" +
                "    <h1>Hello from " + name + "!</h1>\n" +
                "    <p>Edit this file and open the <b>Preview</b> tab.</p>\n" +
                "    <script src=\"script.js\"></script>\n" +
                "</body>\n</html>\n");
        writeFile(new File(dir, "style.css"),
                "body { background: #1e1e1e; color: #d4d4d4; font-family: sans-serif; padding: 20px; }\n" +
                "h1 { color: #569cd6; }\n");
        writeFile(new File(dir, "script.js"),
                "console.log('DroidStudio web project ready');\n");
        writeFile(new File(dir, "README.md"), "# " + name + "\n\nOpen `index.html` and tap **Preview** for live rendering.\n");
    }

    private void openProject(File projDir) {
        currentProject = projDir;
        currentFile = null;
        collapsedDirs.clear();
        ensureBuildScript(projDir);
        refreshSidebar();
        updateStatus("Project: " + projDir.getName());
        logOutput("Opened project: " + projDir.getAbsolutePath());
    }

    private void ensureBuildScript(File projDir) {
        File buildSh = new File(projDir, "build.sh");
        if (buildSh.exists()) return;
        writeFile(buildSh, "# DroidStudio builds this project with the embedded toolchain.\n" +
                "# Open the Terminal tab and type: build\n" +
                "# Or tap the Build APK button.\n");
        buildSh.setExecutable(true);
    }

    private void saveCurrentFile() {
        if (currentFile == null) return;
        writeFile(currentFile, codeEditor.getText().toString());
    }

    /* ---------- Build / Terminal / Install ---------- */

    private void buildAPK() {
        saveCurrentFile();
        if (currentProject == null) {
            Toast.makeText(this, "Open a project first", Toast.LENGTH_SHORT).show();
            return;
        }
        File log = new File(getFilesDir(), "build.log");
        try { new FileOutputStream(log).close(); } catch (Exception ignored) {}
        tvOutput.setText("");
        logOutput("Building " + currentProject.getName() + " with embedded Linux toolchain...");
        btnQuickBuild.setEnabled(false);
        updateStatus("Building APK...");

        Intent i = new Intent(this, ToolService.class);
        i.putExtra(ToolService.EXTRA_CMD, ToolService.CMD_BUILD);
        i.putExtra(ToolService.EXTRA_PROJECT, currentProject.getAbsolutePath());
        startService(i);
        pollLog(log, "=== BUILD SUCCESS ===", "=== BUILD FAILED ===", true);
    }

    private void runTerminalCommand() {
        String cmd = etTerminal.getText().toString().trim();
        if (cmd.isEmpty()) return;
        etTerminal.setText("");
        File log = new File(getFilesDir(), "shell.log");
        try { new FileOutputStream(log).close(); } catch (Exception ignored) {}
        tvTerminal.append("$ " + cmd + "\n");
        Intent i = new Intent(this, ToolService.class);
        i.putExtra(ToolService.EXTRA_CMD, ToolService.CMD_SHELL);
        i.putExtra(ToolService.EXTRA_SHELL, cmd);
        i.putExtra(ToolService.EXTRA_PROJECT, currentProject != null
                ? currentProject.getAbsolutePath() : getFilesDir().getAbsolutePath());
        startService(i);
        pollLog(log, "=== SHELL DONE ===", "=== SHELL DONE ===", false);
    }

    private void pollLog(final File log, final String success, final String failure, final boolean isBuild) {
        final int[] lastPos = {0};
        uiHandler.postDelayed(new Runnable() {
            @Override public void run() {
                String text = "";
                try {
                    java.io.FileInputStream fis = new java.io.FileInputStream(log);
                    byte[] buf = new byte[fis.available()];
                    int n = fis.read(buf);
                    fis.close();
                    if (n > 0) text = new String(buf, 0, n, "UTF-8");
                } catch (Exception ignored) {}
                if (text.length() > lastPos[0]) {
                    String fresh = text.substring(lastPos[0]);
                    lastPos[0] = text.length();
                    if (isBuild) {
                        logOutput(fresh.trim());
                    } else {
                        tvTerminal.append(fresh);
                        terminalScroll.post(new Runnable() {
                            @Override public void run() { terminalScroll.fullScroll(ScrollView.FOCUS_DOWN); }
                        });
                    }
                }
                if (text.contains(success) || text.contains(failure)) {
                    btnQuickBuild.setEnabled(true);
                    boolean ok = text.contains(success);
                    updateStatus(ok ? "Build complete" : (isBuild ? "Build failed" : "Shell done"));
                    if (isBuild) {
                        Toast.makeText(MainActivity.this, ok
                                ? "APK built! Tap Install or check Downloads/DroidStudio"
                                : "Build failed - see output panel", Toast.LENGTH_LONG).show();
                    }
                    return;
                }
                uiHandler.postDelayed(this, 300);
            }
        }, 200);
    }

    private void installLastApk() {
        File marker = new File(getFilesDir(), "last_apk.txt");
        if (!marker.exists()) {
            Toast.makeText(this, "Build an APK first", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(ApkProvider.APK_URI, "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "Cannot open installer: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    /* ---------- File IO ---------- */

    private String readFile(File f) {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new java.io.FileInputStream(f), "UTF-8"))) {
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append("\n");
        } catch (Exception e) { return ""; }
        return sb.toString();
    }

    private void writeFile(File f, String content) {
        try {
            if (f.getParentFile() != null) f.getParentFile().mkdirs();
            FileOutputStream fos = new FileOutputStream(f);
            fos.write(content.getBytes("UTF-8"));
            fos.close();
            if (f.getName().endsWith(".sh")) f.setExecutable(true, false);
        } catch (Exception e) {
            logOutput("Write failed: " + e.getMessage());
        }
    }
}
