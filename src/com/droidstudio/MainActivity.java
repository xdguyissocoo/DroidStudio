package com.droidstudio;

import android.app.Activity;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.util.Arrays;

/**
 * DroidStudio - VS Code-like Android IDE.
 * Live preview tab + Quick Build button that builds a signed APK on-device
 * using the installed Android toolchain (aapt2 / javac / d8 / apksigner).
 */
public class MainActivity extends Activity {



    // Views
    private TextView tvStatusBar;
    private TextView tvOutput;
    private LinearLayout sidebarRoot;
    private ScrollView sidebarScroll;
    private LinearLayout tabBar;
    private TextView tabCode;
    private TextView tabPreview;
    private ScrollView editorScroll;
    private EditText codeEditor;
    private TextView lineNumbers;
    private WebView previewWebView;
    private Button btnQuickBuild;
    private Button btnOpenProject;
    private Button btnSave;

    // State
    private String PROJECTS_ROOT;
    private File currentProject = null;
    private File currentFile = null;
    private boolean tabCodeActive = true;
    private String language = "java";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        PROJECTS_ROOT = getFilesDir().getAbsolutePath() + "/projects";
        new File(PROJECTS_ROOT).mkdirs();

        tvStatusBar = findViewById(R.id.tv_status_bar);
        tvOutput = findViewById(R.id.tv_output);
        sidebarRoot = findViewById(R.id.sidebar_root);
        sidebarScroll = findViewById(R.id.sidebar_scroll);
        tabBar = findViewById(R.id.tab_bar);
        tabCode = findViewById(R.id.tab_code);
        tabPreview = findViewById(R.id.tab_preview);
        editorScroll = findViewById(R.id.editor_scroll);
        codeEditor = findViewById(R.id.code_editor);
        lineNumbers = findViewById(R.id.line_numbers);
        previewWebView = findViewById(R.id.preview_webview);
        btnQuickBuild = findViewById(R.id.btn_quick_build);
        btnOpenProject = findViewById(R.id.btn_open_project);
        btnSave = findViewById(R.id.btn_save);

        TextView tvTitle = findViewById(R.id.tv_title);
        tvTitle.setText("DroidStudio");

        codeEditor.setTextColor(0xFFD4D4D4);
        codeEditor.setTextSize(14f);
        codeEditor.setBackgroundColor(0xFF1E1E1E);
        codeEditor.setPadding(8, 8, 8, 8);

        lineNumbers.setTextColor(0xFF858585);
        lineNumbers.setTextSize(14f);
        lineNumbers.setBackgroundColor(0xFF252526);
        lineNumbers.setPadding(4, 4, 4, 4);

        tvStatusBar.setText("No project open");
        tvStatusBar.setTextColor(0xFFCCCCCC);
        tvStatusBar.setTextSize(12f);

        tvOutput.setTextColor(0xFFCE9178);
        tvOutput.setTextSize(12f);
        tvOutput.setBackgroundColor(0xFF1E1E1E);
        tvOutput.setPadding(8, 4, 8, 4);

        tabCode.setText("Code");
        tabPreview.setText("Preview");
        tabCode.setTextSize(14f);
        tabPreview.setTextSize(14f);
        tabCode.setTextColor(0xFFDCDCAA);
        tabPreview.setTextColor(0xFF858585);

        btnQuickBuild.setText("Build APK");
        btnOpenProject.setText("Open Project");
        btnSave.setText("Save");

        btnOpenProject.setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){ openProjectChooser(); }});
        btnSave.setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){ saveCurrentFile(); }});
        btnQuickBuild.setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){ buildAPK(); }});

        tabCode.setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){ switchTab(true); }});
        tabPreview.setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){ switchTab(false); }});

        codeEditor.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int a) {
                updateLineNumbers();
                updateLivePreview();
            }
            @Override public void afterTextChanged(android.text.Editable e) {}
        });

        updateStatus("DroidStudio ready - open a project");
        switchTab(true);
    }

    /* ---------- UI ---------- */

    private void switchTab(boolean codeTab) {
        tabCodeActive = codeTab;
        if (codeTab) {
            tabCode.setTextColor(0xFFDCDCAA);
            tabPreview.setTextColor(0xFF858585);
            tabCode.setBackgroundColor(0xFF2D2D2D);
            tabPreview.setBackgroundColor(0xFF252526);
            editorScroll.setVisibility(View.VISIBLE);
            previewWebView.setVisibility(View.GONE);
            updateLineNumbers();
        } else {
            tabCode.setTextColor(0xFF858585);
            tabPreview.setTextColor(0xFFDCDCAA);
            tabCode.setBackgroundColor(0xFF252526);
            tabPreview.setBackgroundColor(0xFF2D2D2D);
            editorScroll.setVisibility(View.GONE);
            previewWebView.setVisibility(View.VISIBLE);
            updateLivePreview();
        }
    }

    private void updateLineNumbers() {
        String text = codeEditor.getText().toString();
        String[] lines = text.split("\n", -1);
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i <= lines.length; i++) {
            sb.append(i).append("\n");
        }
        lineNumbers.setText(sb.toString());
    }

    private void updateLivePreview() {
        String content = codeEditor.getText().toString();
        String mime = "text/html";
        String base = "file:///android_asset/";
        String body;
        if (language.equals("html")) {
            body = content;
        } else if (language.equals("js")) {
            body = "<!DOCTYPE html><html><body><script>" + content + "</script></body></html>";
        } else if (language.equals("dart") || language.equals("java") || language.equals("kotlin") || language.equals("xml")) {
            body = "<!DOCTYPE html><html><head><style>body{color:#D4D4D4;background:#1E1E1E;font-family:monospace;padding:1em}</style></head><body><pre>" +
                    android.text.Html.escapeHtml(content) + "</pre></body></html>";
        } else {
            body = "<h2>Preview</h2><p>No live preview for ." + language + " files.</p>";
        }
        previewWebView.loadDataWithBaseURL(base, body, mime, "UTF-8", null);
    }

    private void updateStatus(String msg) {
        tvStatusBar.setText(msg);
    }

    private void logOutput(String msg) {
        tvOutput.append(msg + "\n");
        findViewById(R.id.output_scroll).post(new Runnable(){@Override public void run(){ ((ScrollView) findViewById(R.id.output_scroll)).fullScroll(ScrollView.FOCUS_DOWN); }});
    }

    private void refreshSidebar() {
        sidebarRoot.removeAllViews();
        if (currentProject == null) {
            return;
        }
        TextView header = new TextView(this);
        header.setText(currentProject.getName());
        header.setTextColor(0xFFD4D4D4);
        header.setTextSize(16f);
        header.setPadding(8, 8, 8, 4);
        header.setBackgroundColor(0xFF333333);
        sidebarRoot.addView(header);

        File[] files = currentProject.listFiles();
        if (files != null) {
            Arrays.sort(files);
            for (File f : files) {
                if (f.isHidden() || f.getName().equals(".git")) continue;
                Button b = new Button(this);
                b.setText(f.isDirectory() ? "📁 " + f.getName() : f.getName());
                b.setTextSize(14f);
                b.setTextColor(0xFFCCCCCC);
                b.setBackgroundColor(0xFF252526);
                b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                b.setPadding(12, 8, 8, 8);
                b.setSingleLine(true);
                b.setEllipsize(TextUtils.TruncateAt.END);
                b.setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){ openFile(f); }});
                sidebarRoot.addView(b);
            }
        }
    }

    private void openFile(File f) {
        if (f == null || !f.isFile()) return;
        currentFile = f;
        language = detectLanguage(f.getName());
        String content = readFile(f);
        codeEditor.setText(content);
        updateLineNumbers();
        updateStatus(f.getName() + "  •  " + language);
        switchTab(tabCodeActive);
        logOutput("Opened: " + f.getAbsolutePath());
    }

    /* ---------- Project handling ---------- */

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

    private void openProjectChooser() {
        File root = new File(PROJECTS_ROOT);
        File[] dirs = root.listFiles(new java.io.FilenameFilter(){@Override public boolean accept(File dir, String name){ return new File(dir, name).isDirectory(); }});
        java.util.List<File> list = new java.util.ArrayList<>();
        if (dirs != null) {
            for (File d : dirs) list.add(d);
        }
        if (list.isEmpty()) {
            Toast.makeText(this, "No projects found. Create one.", Toast.LENGTH_SHORT).show();
            createNewProject();
            return;
        }
        final String[] names = new String[list.size()];
        for (int i = 0; i < list.size(); i++) names[i] = list.get(i).getName();
        android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(this);
        b.setTitle("Open Project");
        b.setItems(names, new android.content.DialogInterface.OnClickListener(){@Override public void onClick(android.content.DialogInterface dialog, int which){ openProject(list.get(which)); }});
        b.setNegativeButton("New Project", new android.content.DialogInterface.OnClickListener(){@Override public void onClick(android.content.DialogInterface dialog, int which){ createNewProject(); }});
        b.setPositiveButton("Refresh", null);
        b.show();
    }

    private void createNewProject() {
        android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(this);
        b.setTitle("New Project");
        final android.widget.EditText input = new android.widget.EditText(this);
        input.setHint("Project name (e.g. MyApp)");
        b.setView(input);
        b.setPositiveButton("Create", new android.content.DialogInterface.OnClickListener(){@Override public void onClick(android.content.DialogInterface dialog, int which){
            String name = input.getText().toString().trim();
            if (name.isEmpty()) { Toast.makeText(MainActivity.this, "Enter a name", Toast.LENGTH_SHORT).show(); return; }
            File projDir = new File(PROJECTS_ROOT, name);
            if (projDir.exists()) { Toast.makeText(MainActivity.this, "Project exists", Toast.LENGTH_SHORT).show(); return; }
            projDir.mkdirs();
            new File(projDir, "src").mkdirs();
            new File(projDir, "res").mkdirs();
            writeFile(new File(projDir, "src/Main.java"),
                "public class Main {\n    public static void main(String[] args) {\n        System.out.println(\"Hello DroidStudio\");\n    }\n}\n");
            writeFile(new File(projDir, "README.md"), "# " + name + "\n\nHello from DroidStudio!\n");
            ensureBuildScript(projDir);
            openProject(projDir);
        }});
        b.setNegativeButton("Cancel", null);
        b.show();
    }

    private void openProject(File projDir) {
        currentProject = projDir;
        currentFile = null;
        refreshSidebar();
        ensureBuildScript(projDir);
        updateStatus("Project: " + projDir.getName());
        logOutput("Opened project: " + projDir.getAbsolutePath());
    }

    /** Make sure the project has a working build script. */
    private void ensureBuildScript(File projDir) {
        File buildSh = new File(projDir, "build.sh");
        if (buildSh.exists()) return;
        String script = "#!/bin/sh\n" +
                "set -eu\n" +
                "ROOT=\"$(cd \"$(dirname \"$0\")\" && pwd)\"\n" +
                "AJAR=\"$ROOT/libs/android.jar\"\n" +
                "BUILD=\"$ROOT/build\"\n" +
                "rm -rf \"$BUILD\"\n" +
                "mkdir -p \"$BUILD/gen\" \"$BUILD/classes\" \"$BUILD/dex\"\n" +
                "echo \"1/6 compile resources\"\n" +
                "aapt2 compile --dir \"$ROOT/res\" -o \"$BUILD/res.zip\"\n" +
                "echo \"2/6 link base.apk\"\n" +
                "aapt2 link --manifest \"$ROOT/AndroidManifest.xml\" -I \"$AJAR\" --java \"$BUILD/gen\" --min-sdk-version 24 --target-sdk-version 33 -o \"$BUILD/base.apk\" \"$BUILD/res.zip\"\n" +
                "echo \"3/6 compile java\"\n" +
                "find \"$ROOT/src\" \"$BUILD/gen\" -name '*.java' > \"$BUILD/sources.txt\"\n" +
                "javac -source 8 -target 8 -encoding UTF-8 -bootclasspath \"$AJAR\" -classpath \"$AJAR\" -d \"$BUILD/classes\" @\"$BUILD/sources.txt\"\n" +
                "echo \"4/6 dex\"\n" +
                "find \"$BUILD/classes\" -name '*.class' > \"$BUILD/classes.txt\"\n" +
                "d8 --lib \"$AJAR\" --min-api 24 --output \"$BUILD/dex\" @\"$BUILD/classes.txt\"\n" +
                "(cd \"$BUILD/dex\" && zip -q -X \"$BUILD/base.apk\" classes.dex)\n" +
                "echo \"5/6 sign\"\n" +
                "mkdir -p \"$ROOT/keystore\"\n" +
                "if [ ! -f \"$ROOT/keystore/droidstudio.jks\" ]; then\n" +
                "  keytool -genkeypair -keystore \"$ROOT/keystore/droidstudio.jks\" -storepass droidstudio -keypass droidstudio -alias droidstudio -keyalg RSA -keysize 2048 -validity 10000 -dname \"CN=DroidStudio\" -noprompt >/dev/null 2>&1\n" +
                "fi\n" +
                "apksigner sign --ks \"$ROOT/keystore/droidstudio.jks\" --ks-pass pass:droidstudio --key-pass pass:droidstudio --out \"$ROOT/app-debug.apk\" \"$BUILD/base.apk\"\n" +
                "echo \"6/6 done -> $ROOT/app-debug.apk\"\n";
        writeFile(buildSh, script);
        buildSh.setExecutable(true);
    }

    private void saveCurrentFile() {
        if (currentFile == null) return;
        writeFile(currentFile, codeEditor.getText().toString());
        Toast.makeText(this, "Saved " + currentFile.getName(), Toast.LENGTH_SHORT).show();
        logOutput("Saved: " + currentFile.getAbsolutePath());
    }

    /* ---------- Build APK ---------- */

    private void buildAPK() {
        saveCurrentFile();
        if (currentProject == null) {
            Toast.makeText(this, "Open a project first", Toast.LENGTH_SHORT).show();
            return;
        }
        // Flutter project? try flutter build apk if flutter is available
        final boolean isFlutter = new File(currentProject, "pubspec.yaml").exists();
        File buildScript = new File(currentProject, "build.sh");
        if (!buildScript.exists()) ensureBuildScript(currentProject);
        buildScript.setExecutable(true);

        new Thread(new Runnable(){@Override public void run() {
            try {
                runOnUiThread(new Runnable(){@Override public void run(){ btnQuickBuild.setEnabled(false); logOutput(isFlutter ? "Flutter project detected. Building..." : "Building APK..."); }});
                Process p;
                if (isFlutter && commandExists("flutter")) {
                    p = Runtime.getRuntime().exec(new String[]{"sh","-c","cd " + shellQuote(currentProject.getAbsolutePath()) + " && flutter build apk --debug 2>&1"});
                } else if (isFlutter) {
                    runOnUiThread(new Runnable(){@Override public void run(){ logOutput("Flutter SDK not found on device. Install Flutter to build Flutter projects."); logOutput("Falling back to build.sh if present..."); }});
                    p = Runtime.getRuntime().exec(new String[]{"/system/bin/sh", buildScript.getAbsolutePath()});
                } else {
                    p = Runtime.getRuntime().exec(new String[]{"/system/bin/sh", buildScript.getAbsolutePath()});
                }
                BufferedReader out = new BufferedReader(new InputStreamReader(p.getInputStream()));
                String line;
                while ((line = out.readLine()) != null) {
                    final String l = line;
                    runOnUiThread(new Runnable(){@Override public void run(){ logOutput(l); }});
                }
                out.close();
                BufferedReader err = new BufferedReader(new InputStreamReader(p.getErrorStream()));
                while ((line = err.readLine()) != null) {
                    final String l = line;
                    runOnUiThread(new Runnable(){@Override public void run(){ logOutput("ERR: " + l); }});
                }
                err.close();
                int code = p.waitFor();
                final int exitCode = code;
                runOnUiThread(new Runnable(){@Override public void run(){
                    btnQuickBuild.setEnabled(true);
                    File apk = isFlutter ? new File(currentProject, "build/app/outputs/flutter-apk/app-debug.apk") : new File(currentProject, "app-debug.apk");
                    if (!apk.exists()) apk = new File(currentProject, "app-debug.apk");
                    if (apk.exists()) {
                        long size = apk.length();
                        String dl = "/sdcard/Download/" + apk.getName();
                        try {
                            java.io.InputStream inS = new java.io.FileInputStream(apk);
                            java.io.OutputStream outS = new java.io.FileOutputStream(dl);
                            byte[] buf = new byte[8192]; int n;
                            while ((n = inS.read(buf)) > 0) outS.write(buf, 0, n);
                            inS.close(); outS.close();
                            logOutput("Copied to " + dl);
                        } catch (Exception ex) {
                            logOutput("Saved at " + apk.getAbsolutePath() + " (copy to Downloads failed: " + ex.getMessage() + ")");
                        }
                        logOutput("Build complete (exit " + exitCode + "): " + apk.getAbsolutePath() + " (" + size + " bytes)");
                        Toast.makeText(MainActivity.this, "APK built: " + size + " bytes", Toast.LENGTH_LONG).show();
                    } else {
                        logOutput("Build finished (exit " + exitCode + ") but APK not found. Check output above.");
                        Toast.makeText(MainActivity.this, "Build finished. APK not found - see output.", Toast.LENGTH_LONG).show();
                    }
                }});
            } catch (Exception e) {
                final String em = e.getMessage();
                runOnUiThread(new Runnable(){@Override public void run(){ btnQuickBuild.setEnabled(true); logOutput("Build error: " + em); Toast.makeText(MainActivity.this, "Build error: " + em, Toast.LENGTH_LONG).show(); }});
            }
        }}).start();
    }

    private boolean commandExists(String cmd) {
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"sh","-c","command -v " + cmd});
            return p.waitFor() == 0;
        } catch (Exception e) { return false; }
    }
    private String shellQuote(String s) { return "'" + s.replace("'","'\\''") + "'"; }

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
        try (FileOutputStream fos = new FileOutputStream(f)) {
            fos.write(content.getBytes("UTF-8"));
        } catch (Exception e) { logOutput("Write failed: " + e.getMessage()); }
    }
}