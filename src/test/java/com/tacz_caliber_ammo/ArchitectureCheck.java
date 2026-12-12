package com.tacz_caliber_ammo;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The dependency rules of ARCHITECTURE.md, checked on the Java sources of {@code src/main/java}.
 * <p>
 * It reads source text, not bytecode, so it runs the same on every node and needs nothing but the JDK.
 * References are imports, static imports, fully qualified names and simple names of classes of the same
 * package, all in code: comments, Javadoc and string literals are ignored, while code that Stonecutter
 * commented out for another node counts as code. The rules speak of the target package names of the
 * restructure (ARCHITECTURE.md section 2); while {@code tools/restructure/moves.tsv} exists,
 * every class is translated from its current name to its target name with that table first.
 * <p>
 * {@link ArchitectureTest} runs the check with every {@code gradlew test}. The layers and modules are
 * declared in {@value #LAYERS_FILE}; the violations that exist today in {@value #BASELINE_FILE}, which
 * may only shrink. The class also runs on its own, without Gradle, to regenerate the baseline or to
 * look at the numbers ({@link #main}).
 */
public final class ArchitectureCheck {
    /** Package of the mod; every name in the rules and reports is relative to it. */
    static final String BASE = "com.tacz_caliber_ammo";
    /** The module of the entry wiring (rule R2): TaczCaliberAmmo and the loader entrypoint. */
    static final String ENTRY = "entry";
    static final String LAYERS_FILE = "src/test/resources/architecture/layers.txt";
    static final String BASELINE_FILE = "src/test/resources/architecture/baseline.txt";
    static final String MOVES_FILE = "tools/restructure/moves.tsv";
    static final String DOC = "ARCHITECTURE.md section 2";

    /**
     * Rule R4: what CONVENTIONS.md lets no file outside {@code platform} contain (the
     * pre-commit self-check). Matched on raw lines, comments included, without regard to case, the
     * way PowerShell's Select-String does.
     */
    static final List<String> VERSION_PATTERNS = List.of(
        "//\\?", "/\\*\\?", "net\\.minecraftforge", "net\\.neoforged", "\\bIdentifier\\b",
        "DeferredRegister", "RegistryObject", "DeferredHolder", "InteractionResultHolder", "registryOrThrow",
        "lookupOrThrow", "getMinBuildHeight", "getMaxBuildHeight");
    private static final Pattern VERSION_SPECIFIC = Pattern.compile(String.join("|", VERSION_PATTERNS), Pattern.CASE_INSENSITIVE);

    private ArchitectureCheck() {
    }

    // ---- layer table -----------------------------------------------------------------------------

    /** A package pattern of the layer table: one package, or a package and its subpackages. */
    record PackagePattern(String pkg, boolean subpackages) {
        static PackagePattern parse(String text) {
            if (text.equals("<root>")) {
                return new PackagePattern("", false);
            }
            if (text.endsWith("..")) {
                return new PackagePattern(text.substring(0, text.length() - 2), true);
            }
            return new PackagePattern(text, false);
        }

        boolean matches(String pkg) {
            if (pkg.equals(this.pkg)) {
                return true;
            }
            return subpackages && (this.pkg.isEmpty() || pkg.startsWith(this.pkg + "."));
        }

        @Override
        public String toString() {
            return pkg.isEmpty() ? "<root>" : subpackages ? pkg + ".." : pkg;
        }
    }

    record Layer(int index, String id, boolean open, String description) {
        String label() {
            return "layer " + id + " (" + description + ")";
        }
    }

    /** A module: its packages, and single classes placed in it although their package belongs to another module. */
    record Module(String name, Layer layer, List<PackagePattern> patterns, List<String> classes) {
    }

    /**
     * An intended reference across the closed content layer ({@code allow <from> -> <to> <reason>}): it lifts rule R1's
     * "across" for that one reference of one class to another.
     */
    record Allowance(String from, String to, String reason, int line) {
    }

    /** Whether a word of a module line names a class (last segment in upper case) rather than a package. */
    static boolean isClassName(String word) {
        return !word.equals("<root>") && !word.endsWith("..") && Character.isUpperCase(simpleName(word).charAt(0));
    }

    /** The layers from the bottom up and their modules, as declared in {@value #LAYERS_FILE}. */
    static final class Layers {
        final List<Layer> layers = new ArrayList<>();
        final List<Module> modules = new ArrayList<>();
        /** Packages that count as client code without a {@code client} segment (rule R3). */
        final List<PackagePattern> clientOnly = new ArrayList<>();
        /** Intended references across the closed content layer. */
        final List<Allowance> allowances = new ArrayList<>();
        /** Classes besides data generation that may use data generation (rule R5): the catalogues that register the generators. */
        final List<String> dataWiring = new ArrayList<>();
        /** Packages with a {@code data} segment that are no data generation (rule R5): the foundation's data formats. */
        final List<PackagePattern> notData = new ArrayList<>();

        static Layers parse(List<String> lines) {
            Layers result = new Layers();
            Set<String> names = new HashSet<>();
            Layer current = null;
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i).strip();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] words = line.split("\\s+");
                String where = "layer table line " + (i + 1) + ": ";
                if (words[0].equals("allow")) {
                    if (words.length < 5 || !words[2].equals("->") || !isClassName(words[1]) || !isClassName(words[3])) {
                        throw new IllegalArgumentException(where + "expected 'allow <from class> -> <to class> <reason>': " + line);
                    }
                    String reason = line.substring(line.indexOf(words[3], line.indexOf("->")) + words[3].length()).strip();
                    for (Allowance other : result.allowances) {
                        if (other.from().equals(words[1]) && other.to().equals(words[3])) {
                            throw new IllegalArgumentException(where + "allowance listed twice: " + line);
                        }
                    }
                    result.allowances.add(new Allowance(words[1], words[3], reason, i + 1));
                    continue;
                }
                if (words[0].equals("client-only")) {
                    for (int w = 1; w < words.length; w++) {
                        result.clientOnly.add(PackagePattern.parse(words[w]));
                    }
                    continue;
                }
                if (words[0].equals("data-wiring")) {
                    for (int w = 1; w < words.length; w++) {
                        if (!isClassName(words[w])) {
                            throw new IllegalArgumentException(where + "expected 'data-wiring <class>...': " + line);
                        }
                        result.dataWiring.add(words[w]);
                    }
                    continue;
                }
                if (words[0].equals("not-data")) {
                    for (int w = 1; w < words.length; w++) {
                        result.notData.add(PackagePattern.parse(words[w]));
                    }
                    continue;
                }
                if (words[0].equals("layer")) {
                    if (words.length < 4 || !(words[2].equals("open") || words[2].equals("closed"))) {
                        throw new IllegalArgumentException(where + "expected 'layer <id> <open|closed> <description>': " + line);
                    }
                    String description = line.substring(line.indexOf(words[2]) + words[2].length()).strip();
                    current = new Layer(result.layers.size(), words[1], words[2].equals("open"), description);
                    result.layers.add(current);
                    continue;
                }
                if (current == null) {
                    throw new IllegalArgumentException(where + "module before the first layer: " + line);
                }
                if (words.length < 2) {
                    throw new IllegalArgumentException(where + "expected '<module> <package pattern>...': " + line);
                }
                if (!names.add(words[0])) {
                    throw new IllegalArgumentException(where + "module " + words[0] + " declared twice");
                }
                List<PackagePattern> patterns = new ArrayList<>();
                List<String> classes = new ArrayList<>();
                for (int w = 1; w < words.length; w++) {
                    if (isClassName(words[w])) {
                        classes.add(words[w]);
                    } else {
                        patterns.add(PackagePattern.parse(words[w]));
                    }
                }
                result.modules.add(new Module(words[0], current, List.copyOf(patterns), List.copyOf(classes)));
            }
            Map<String, String> seen = new HashMap<>();
            for (Module module : result.modules) {
                for (PackagePattern pattern : module.patterns()) {
                    String other = seen.put(pattern.toString(), module.name());
                    if (other != null) {
                        throw new IllegalArgumentException("layer table: pattern " + pattern + " belongs to " + other + " and " + module.name());
                    }
                }
                for (String name : module.classes()) {
                    String other = seen.put(name, module.name());
                    if (other != null) {
                        throw new IllegalArgumentException("layer table: class " + name + " belongs to " + other + " and " + module.name());
                    }
                }
                if (module.name().equals(ENTRY) && module.layer().index() != result.layers.size() - 1) {
                    throw new IllegalArgumentException("layer table: module " + ENTRY + " (rule R2) must be in the top layer");
                }
            }
            return result;
        }

        /** The module of a package: the longest matching pattern wins, a single package before a tree. Null if none. */
        Module moduleOf(String pkg) {
            Module best = null;
            int bestScore = -1;
            for (Module module : modules) {
                for (PackagePattern pattern : module.patterns()) {
                    if (pattern.matches(pkg)) {
                        int score = pattern.pkg().length() * 2 + (pattern.subpackages() ? 0 : 1);
                        if (score > bestScore) {
                            bestScore = score;
                            best = module;
                        }
                    }
                }
            }
            return best;
        }

        /** The module of a class: the module that names it, else the module of its package. Null if none. */
        Module moduleOfClass(String className) {
            for (Module module : modules) {
                if (module.classes().contains(className)) {
                    return module;
                }
            }
            return moduleOf(packageOf(className));
        }

        /** Whether a package holds client code: a {@code client} segment in its name, or declared client-only. */
        boolean isClient(String pkg) {
            return List.of(pkg.split("\\.")).contains("client") || clientOnly.stream().anyMatch(pattern -> pattern.matches(pkg));
        }

        /**
         * Whether a package holds data generation (rule R5): a {@code data} segment in its name, unless declared
         * {@code not-data}.
         */
        boolean isDataGeneration(String pkg) {
            return List.of(pkg.split("\\.")).contains("data") && notData.stream().noneMatch(pattern -> pattern.matches(pkg));
        }

        /** The allowance of the reference {@code from -> to} (target class names), or null. */
        Allowance allowance(String from, String to) {
            for (Allowance allowance : allowances) {
                if (allowance.from().equals(from) && allowance.to().equals(to)) {
                    return allowance;
                }
            }
            return null;
        }

        /** Why {@code from} may not use {@code to} (rule R1), or null if it may. */
        static String forbidden(Module from, Module to) {
            if (from == to) {
                return null;
            }
            int a = from.layer().index();
            int b = to.layer().index();
            if (b < a) {
                return null;
            }
            if (b > a) {
                return "upward: " + from.name() + " in " + from.layer().label() + " may not use " + to.name() + " in the higher "
                    + to.layer().label();
            }
            if (from.layer().open()) {
                return null;
            }
            return "across: " + from.name() + " and " + to.name() + " are modules of the closed " + from.layer().label()
                + ", which may not use each other";
        }
    }

    // ---- move table ------------------------------------------------------------------------------

    /** Current class name to target class name, after {@value #MOVES_FILE} (names relative to {@link #BASE}). */
    static final class Moves {
        static final Moves NONE = new Moves(Map.of(), Map.of());
        final Map<String, String> classRules;
        final Map<String, String> packageRules;

        private Moves(Map<String, String> classRules, Map<String, String> packageRules) {
            this.classRules = classRules;
            this.packageRules = packageRules;
        }

        /** Two columns separated by tabs; {@code #} starts a comment line. A last segment in upper case makes a class rule. */
        static Moves parse(List<String> lines) {
            Map<String, String> classes = new HashMap<>();
            Map<String, String> packages = new HashMap<>();
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i).strip();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] columns = line.split("\t+");
                if (columns.length != 2) {
                    throw new IllegalArgumentException("move table line " + (i + 1) + ": expected two tab-separated columns: " + line);
                }
                String from = columns[0].strip();
                String to = columns[1].strip();
                boolean classRule = Character.isUpperCase(simpleName(from).charAt(0));
                if (classRule != Character.isUpperCase(simpleName(to).charAt(0))
                    || classRule && !simpleName(from).equals(simpleName(to))) {
                    throw new IllegalArgumentException("move table line " + (i + 1) + ": a class keeps its name and moves to a class: " + line);
                }
                Map<String, String> target = classRule ? classes : packages;
                if (target.put(from, to) != null) {
                    throw new IllegalArgumentException("move table line " + (i + 1) + ": " + from + " has two rules");
                }
            }
            return new Moves(Map.copyOf(classes), Map.copyOf(packages));
        }

        /** Target name of a top-level class: its class rule, else the rule of its package, else unchanged. */
        String translate(String className) {
            String byClass = classRules.get(className);
            if (byClass != null) {
                return byClass;
            }
            String pkg = packageOf(className);
            String byPackage = packageRules.get(pkg);
            return byPackage == null ? className : byPackage + "." + simpleName(className);
        }
    }

    static String packageOf(String className) {
        int dot = className.lastIndexOf('.');
        return dot < 0 ? "" : className.substring(0, dot);
    }

    static String simpleName(String className) {
        return className.substring(className.lastIndexOf('.') + 1);
    }


    // ---- source text -----------------------------------------------------------------------------

    /**
     * The code of a Java file with comments, Javadoc and the contents of string and character literals
     * replaced by blanks (line breaks and offsets stay). A block comment that Stonecutter wrote around the
     * code of another node (closed right before the next {@code //?} or {@code /*?} marker) stays code,
     * only its delimiters are blanked, and comments that Stonecutter escaped inside it ({@code /^ ^/})
     * are blanked.
     */
    static String code(String text) {
        char[] out = text.toCharArray();
        strip(text, 0, text.length(), out, false);
        return new String(out);
    }

    private static void strip(String text, int i, int end, char[] out, boolean nested) {
        while (i < end) {
            char c = text.charAt(i);
            if (text.startsWith("//", i)) {
                int j = text.indexOf('\n', i);
                j = j < 0 || j > end ? end : j;
                blank(out, i, j);
                i = j;
            } else if (nested && text.startsWith("/^", i)) {
                int j = text.indexOf("^/", i + 2);
                j = j < 0 || j + 2 > end ? end : j + 2;
                blank(out, i, j);
                i = j;
            } else if (text.startsWith("/*", i)) {
                int j = text.indexOf("*/", i + 2);
                if (j < 0 || j + 2 > end) {
                    blank(out, i, end);
                    return;
                }
                char first = i + 2 < j ? text.charAt(i + 2) : '*';
                String after = text.substring(j + 2, Math.min(j + 5, text.length()));
                if (first != '*' && first != '?' && (after.equals("//?") || after.equals("/*?"))) {
                    blank(out, i, i + 2);
                    blank(out, j, j + 2);
                    strip(text, i + 2, j, out, true);
                } else {
                    blank(out, i, j + 2);
                }
                i = j + 2;
            } else if (text.startsWith("\"\"\"", i)) {
                int j = i + 3;
                while (j < end && !text.startsWith("\"\"\"", j)) {
                    j += text.charAt(j) == '\\' ? 2 : 1;
                }
                blank(out, i + 3, Math.min(j, end));
                i = j + 3;
            } else if (c == '"' || c == '\'') {
                int j = i + 1;
                while (j < end && text.charAt(j) != c && text.charAt(j) != '\n') {
                    j += text.charAt(j) == '\\' ? 2 : 1;
                }
                blank(out, i + 1, Math.min(j, end));
                i = j + 1;
            } else {
                i++;
            }
        }
    }

    private static void blank(char[] out, int from, int to) {
        for (int k = from; k < to && k < out.length; k++) {
            if (out[k] != '\n' && out[k] != '\r') {
                out[k] = ' ';
            }
        }
    }

    private static final String IDENT = "[A-Za-z_$][A-Za-z0-9_$]*";
    private static final Pattern PACKAGE = Pattern.compile("^\\s*package\\s+([\\w.]+)\\s*;", Pattern.MULTILINE);
    private static final Pattern IMPORT = Pattern.compile("^[ \\t]*import\\s+(static\\s+)?([\\w$.]+?)(\\.\\*)?\\s*;", Pattern.MULTILINE);
    private static final Pattern TYPE = Pattern.compile("(?<![\\w$.@])(class|interface|enum)\\s+(" + IDENT + ")|(?<![\\w$.])record\\s+(" + IDENT + ")\\s*[(<]");
    private static final Pattern FQN = Pattern.compile("\\b" + Pattern.quote(BASE) + "((?:\\s*\\.\\s*" + IDENT + ")+)");

    record Import(String name, boolean isStatic, boolean wildcard, int start, int end) {
    }

    /** One Java file: its package, its types and its imports. Names relative to {@link #BASE}. */
    static final class JavaFile {
        final String path;
        final String text;
        final String code;
        final String declaredPackage;
        final List<String> topLevelTypes = new ArrayList<>();
        final Set<String> allTypes = new HashSet<>();
        final List<Import> imports = new ArrayList<>();
        /** The code without the package and import statements: where uses are searched. */
        final String body;

        JavaFile(String path, String text) {
            this.path = path;
            this.text = text;
            this.code = code(text);
            Matcher pkg = PACKAGE.matcher(code);
            this.declaredPackage = pkg.find() ? pkg.group(1) : null;
            char[] body = code.toCharArray();
            if (declaredPackage != null) {
                blank(body, pkg.start(), pkg.end());
            }
            Matcher imp = IMPORT.matcher(code);
            while (imp.find()) {
                imports.add(new Import(imp.group(2), imp.group(1) != null, imp.group(3) != null, imp.start(), imp.end()));
                blank(body, imp.start(), imp.end());
            }
            this.body = new String(body);
            int[] depth = depths(code);
            Matcher type = TYPE.matcher(code);
            while (type.find()) {
                String name = type.group(2) != null ? type.group(2) : type.group(3);
                allTypes.add(name);
                if (depth[type.start()] == 0) {
                    topLevelTypes.add(name);
                }
            }
        }

        /** The package relative to {@link #BASE}, or null when the file is not in the mod's package. */
        String relativePackage() {
            if (declaredPackage == null) {
                return null;
            }
            if (declaredPackage.equals(BASE)) {
                return "";
            }
            return declaredPackage.startsWith(BASE + ".") ? declaredPackage.substring(BASE.length() + 1) : null;
        }

        /** The file's own class (named like the file), relative; null for package-info and the like. */
        String primaryClass() {
            String stem = path.substring(path.lastIndexOf('/') + 1).replaceFirst("\\.java$", "");
            String pkg = relativePackage();
            if (pkg == null || !topLevelTypes.contains(stem)) {
                return null;
            }
            return pkg.isEmpty() ? stem : pkg + "." + stem;
        }
    }

    /** Brace depth before every offset of the code. */
    static int[] depths(String code) {
        int[] depth = new int[code.length() + 1];
        int d = 0;
        for (int i = 0; i < code.length(); i++) {
            depth[i] = d;
            char c = code.charAt(i);
            if (c == '{') {
                d++;
            } else if (c == '}') {
                d--;
            }
        }
        depth[code.length()] = d;
        return depth;
    }

    /** Offsets in {@code body} where {@code name} is used as a simple name (not after a dot). */
    static List<Integer> uses(String body, String name) {
        List<Integer> found = new ArrayList<>();
        Matcher m = Pattern.compile("(?<![\\w$])" + Pattern.quote(name) + "(?![\\w$])").matcher(body);
        while (m.find()) {
            int k = m.start() - 1;
            while (k >= 0 && Character.isWhitespace(body.charAt(k))) {
                k--;
            }
            if (k < 0 || body.charAt(k) != '.') {
                found.add(m.start());
            }
        }
        return found;
    }

    // further conditions may follow with &&, but no ||, which would let the code run without the guard
    private static final Pattern GUARD_CONDITION = Pattern.compile("(?s)\\s*[\\w.]*isPhysicalClient\\(\\)\\s*(&&[^|]*)?");
    private static final Pattern GUARD_STATEMENT = Pattern.compile(
        "(?s)\\s*(?:(?:return\\s+)?[\\w.]*isPhysicalClient\\(\\)\\s*&&[^|]*|if\\s*\\(\\s*[\\w.]*isPhysicalClient\\(\\)\\s*\\)[^|]*)");

    /**
     * Whether the code at {@code pos} runs only on the physical client: inside {@code if (Platform.isPhysicalClient())}
     * (alone or as the first of {@code &&} conditions), or after {@code Platform.isPhysicalClient() &&} in the same
     * statement. This is how common code reaches the client side of a feature (rule R3).
     */
    static boolean guarded(String code, int pos) {
        int start = pos - 1;
        while (start >= 0 && ";{}".indexOf(code.charAt(start)) < 0) {
            start--;
        }
        if (GUARD_STATEMENT.matcher(code.substring(start + 1, pos)).matches()) {
            return true;
        }
        int depth = 0;
        for (int k = pos - 1; k >= 0; k--) {
            char c = code.charAt(k);
            if (c == '}') {
                depth++;
            } else if (c == '{') {
                if (depth > 0) {
                    depth--;
                    continue;
                }
                String condition = ifCondition(code, k);
                if (condition != null && GUARD_CONDITION.matcher(condition).matches()) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The condition of the {@code if} whose block opens at {@code brace}, or null if that block is no if block. */
    private static String ifCondition(String code, int brace) {
        int k = brace - 1;
        while (k >= 0 && Character.isWhitespace(code.charAt(k))) {
            k--;
        }
        if (k < 0 || code.charAt(k) != ')') {
            return null;
        }
        int close = k;
        int parens = 0;
        for (; k >= 0; k--) {
            char c = code.charAt(k);
            if (c == ')') {
                parens++;
            } else if (c == '(' && --parens == 0) {
                break;
            }
        }
        if (k < 0) {
            return null;
        }
        int open = k;
        k--;
        while (k >= 0 && Character.isWhitespace(code.charAt(k))) {
            k--;
        }
        if (k < 1 || !code.startsWith("if", k - 1) || k >= 2 && Character.isJavaIdentifierPart(code.charAt(k - 2))) {
            return null;
        }
        return code.substring(open + 1, close);
    }

    // ---- scanning --------------------------------------------------------------------------------

    /** A use of one class by another: current names, and whether every use runs only on the client. */
    record Reference(String from, String to, boolean guarded) {
    }

    /** The classes of a source tree and their references, under current and target names. */
    static final class Model {
        final List<JavaFile> files = new ArrayList<>();
        /** Current name of every top-level class to its target name. */
        final Map<String, String> target = new TreeMap<>();
        final Map<String, JavaFile> fileOf = new HashMap<>();
        final List<Reference> references = new ArrayList<>();
        /** Imports that name a class of the mod which the file's code never uses (only Javadoc, or nothing). */
        final List<String> unusedImports = new ArrayList<>();
        final List<String> layoutProblems = new ArrayList<>();

        String targetOf(String className) {
            return target.getOrDefault(className, className);
        }
    }

    /** Reads the {@code .java} files under {@code root}, as paths relative to it with forward slashes. */
    static Map<String, String> readSources(Path root) {
        Map<String, String> sources = new TreeMap<>();
        if (!Files.isDirectory(root)) {
            return sources;
        }
        try (Stream<Path> walk = Files.walk(root)) {
            for (Path file : walk.filter(p -> p.toString().endsWith(".java")).sorted().toList()) {
                sources.put(root.relativize(file).toString().replace('\\', '/'), Files.readString(file, StandardCharsets.UTF_8));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return sources;
    }

    /** Builds the model of one source tree ({@code path -> text}); the references are those of the classes in it. */
    static Model scan(Map<String, String> sources, Moves moves) {
        Model model = new Model();
        Map<String, List<String>> byPackage = new HashMap<>();
        for (Map.Entry<String, String> source : sources.entrySet()) {
            JavaFile file = new JavaFile(source.getKey(), source.getValue());
            model.files.add(file);
            String pkg = file.relativePackage();
            if (pkg == null) {
                continue;
            }
            for (String type : file.topLevelTypes) {
                String name = pkg.isEmpty() ? type : pkg + "." + type;
                model.target.put(name, moves.translate(name));
                model.fileOf.put(name, file);
                byPackage.computeIfAbsent(pkg, key -> new ArrayList<>()).add(name);
            }
        }
        for (JavaFile file : model.files) {
            String from = file.primaryClass();
            if (from == null) {
                continue;
            }
            Map<String, List<Integer>> sites = new TreeMap<>();
            Set<String> importedSimple = new HashSet<>();
            for (Import imp : file.imports) {
                if (!imp.isStatic() && !imp.wildcard()) {
                    importedSimple.add(simpleName(imp.name()));
                }
                String relative = relative(imp.name());
                if (relative == null) {
                    continue;
                }
                String to = resolve(relative, model.target.keySet());
                if (to == null) {
                    continue;
                }
                List<Integer> at;
                if (imp.wildcard()) {
                    at = List.of(imp.start());
                } else {
                    at = uses(file.body, simpleName(imp.name()));
                    if (at.isEmpty()) {
                        model.unusedImports.add(file.path + ": import " + (imp.isStatic() ? "static " : "") + imp.name());
                        continue;
                    }
                }
                sites.computeIfAbsent(to, key -> new ArrayList<>()).addAll(at);
            }
            Matcher fqn = FQN.matcher(file.body);
            while (fqn.find()) {
                String to = resolve(fqn.group(1).replaceAll("\\s", "").substring(1), model.target.keySet());
                if (to != null) {
                    sites.computeIfAbsent(to, key -> new ArrayList<>()).add(fqn.start());
                }
            }
            for (String other : byPackage.getOrDefault(file.relativePackage(), List.of())) {
                String simple = simpleName(other);
                if (model.fileOf.get(other) == file || file.allTypes.contains(simple) || importedSimple.contains(simple)) {
                    continue;
                }
                List<Integer> at = uses(file.body, simple);
                if (!at.isEmpty()) {
                    sites.computeIfAbsent(other, key -> new ArrayList<>()).addAll(at);
                }
            }
            for (Map.Entry<String, List<Integer>> entry : sites.entrySet()) {
                if (model.fileOf.get(entry.getKey()) == file) {
                    continue;
                }
                boolean guarded = entry.getValue().stream().allMatch(pos -> guarded(file.code, pos));
                model.references.add(new Reference(from, entry.getKey(), guarded));
            }
        }
        return model;
    }

    /** A name relative to {@link #BASE}, or null when it is outside the mod. */
    static String relative(String name) {
        if (name.equals(BASE)) {
            return "";
        }
        return name.startsWith(BASE + ".") ? name.substring(BASE.length() + 1) : null;
    }

    /** The top-level class a dotted name starts with (the longest known prefix), or null. */
    static String resolve(String dotted, Set<String> classes) {
        String name = dotted;
        while (true) {
            if (classes.contains(name)) {
                return name;
            }
            int dot = name.lastIndexOf('.');
            if (dot < 0) {
                return null;
            }
            name = name.substring(0, dot);
        }
    }

    // ---- rules -----------------------------------------------------------------------------------

    /** A rule violation, in target names: {@code rule<TAB>from -> to}. */
    record Violation(String rule, String from, String to, String why) {
        String line() {
            return rule + "\t" + from + " -> " + to;
        }
    }

    /** The outcome of the rules on one source tree. */
    static final class Result {
        /** Baselined rules R1 and R3, sorted by line. */
        final List<Violation> violations = new ArrayList<>();
        /** Rules without a baseline: R2, R4, R5, layout, packages missing from the layer table. Each must be empty. */
        final List<String> errors = new ArrayList<>();
        /** The allowances of the layer table that some reference uses. */
        final Set<Allowance> allowed = new HashSet<>();
        /** Target names of the classes outside the entry module that use it (rule R2). */
        final Set<String> entryUsers = new TreeSet<>();
        /** The data-wiring classes of the layer table that use data generation (rule R5). */
        final Set<String> dataWiringUsed = new TreeSet<>();

        List<String> lines() {
            return violations.stream().map(Violation::line).toList();
        }
    }

    /**
     * Applies rules R1-R5 and the layout checks to a scanned tree. R2: the entry wiring (module {@value #ENTRY}) may use
     * every module, and only modules of its own layer, the outer one, may use it. R5: data generation (packages with a
     * {@code data} segment) is used only by data generation and by the data-wiring classes of the layer table.
     */
    static Result check(Model model, Layers layers) {
        Result result = new Result();
        for (Map.Entry<String, String> entry : model.target.entrySet()) {
            String pkg = packageOf(entry.getValue());
            if (layers.moduleOfClass(entry.getValue()) == null) {
                result.errors.add("Layer table: package " + (pkg.isEmpty() ? "<root>" : pkg) + " of " + entry.getValue()
                    + " belongs to no module. Add it to " + LAYERS_FILE + " (" + DOC + ").");
            }
        }
        Map<String, Violation> found = new TreeMap<>();
        Set<String> entryErrors = new TreeSet<>();
        Set<String> dataErrors = new TreeSet<>();
        for (Reference reference : model.references) {
            String from = model.targetOf(reference.from());
            String to = model.targetOf(reference.to());
            Module source = layers.moduleOfClass(from);
            Module destination = layers.moduleOfClass(to);
            if (source != null && destination != null) {
                if (destination.name().equals(ENTRY) && source != destination) {
                    result.entryUsers.add(from);
                    if (source.layer() != destination.layer()) {
                        entryErrors.add("R2 the entry wiring " + to + " is used by " + from + " (" + source.name() + " in " + source.layer().label()
                            + "): only the outer " + destination.layer().label() + " may use it. Use " + BASE + ".core.ModInfo for the mod id and"
                            + " logger, or a registration point that the wiring fills (" + DOC + ").");
                    }
                } else if (!source.name().equals(ENTRY)) {
                    String why = Layers.forbidden(source, destination);
                    Allowance allowance = why != null && why.startsWith("across") ? layers.allowance(from, to) : null;
                    if (allowance != null) {
                        result.allowed.add(allowance);
                    } else if (why != null) {
                        Violation v = new Violation("R1", from, to, why);
                        found.put(v.line(), v);
                    }
                }
            }
            if (layers.isClient(packageOf(to)) && !layers.isClient(packageOf(from)) && !reference.guarded()) {
                Violation v = new Violation("R3", from, to, "client code used by common code outside an isPhysicalClient() guard");
                found.put(v.line(), v);
            }
            if (layers.isDataGeneration(packageOf(to)) && !layers.isDataGeneration(packageOf(from))) {
                if (layers.dataWiring.contains(from)) {
                    result.dataWiringUsed.add(from);
                } else {
                    dataErrors.add("R5 the data generation " + to + " is used by " + from + ": only data generation and the catalogues that"
                        + " register the generators (data-wiring of " + LAYERS_FILE + ") may use it. Register the generator in the"
                        + " catalogue's table (content.Content.gather), or move the code into a data package (ARCHITECTURE.md section 4).");
                }
            }
        }
        result.violations.addAll(found.values());
        result.errors.addAll(entryErrors);
        result.errors.addAll(dataErrors);
        for (String wiring : layers.dataWiring) {
            if (!result.dataWiringUsed.contains(wiring)) {
                result.errors.add("Layer table: the data-wiring class " + wiring + " uses no data generation; remove it from " + LAYERS_FILE
                    + " (" + DOC + ").");
            }
        }
        for (Allowance allowance : layers.allowances) {
            if (!result.allowed.contains(allowance)) {
                result.errors.add("Layer table: the allowance " + allowance.from() + " -> " + allowance.to() + " (line " + allowance.line()
                    + ") matches no reference across the closed content layer; remove it from " + LAYERS_FILE + " (" + DOC + ").");
            }
        }
        for (JavaFile file : model.files) {
            String pkg = file.relativePackage();
            if (pkg == null || pkg.equals("platform") || pkg.startsWith("platform.")) {
                continue;
            }
            String[] lines = file.text.split("\n", -1);
            for (int i = 0; i < lines.length; i++) {
                if (VERSION_SPECIFIC.matcher(lines[i]).find()) {
                    result.errors.add("R4 version condition or version-specific name outside platform: " + file.path + ":" + (i + 1) + ": "
                        + lines[i].strip() + " (CONVENTIONS.md: move it into a semantic platform method)");
                }
            }
        }
        result.errors.addAll(model.layoutProblems);
        return result;
    }

    /** Layout checks of source roots ({@code root path -> path -> text}): package lines match folders, no class twice. */
    static List<String> layout(Map<String, Map<String, String>> roots) {
        List<String> problems = new ArrayList<>();
        Map<String, String> seen = new HashMap<>();
        for (Map.Entry<String, Map<String, String>> root : roots.entrySet()) {
            for (Map.Entry<String, String> source : root.getValue().entrySet()) {
                JavaFile file = new JavaFile(source.getKey(), source.getValue());
                String where = root.getKey() + "/" + file.path;
                String folder = file.path.contains("/") ? file.path.substring(0, file.path.lastIndexOf('/')).replace('/', '.') : "";
                String declared = file.declaredPackage == null ? "" : file.declaredPackage;
                if (!folder.equals(declared)) {
                    problems.add("Layout: " + where + " declares package '" + declared + "' but lies in folder " + folder.replace('.', '/'));
                }
                for (String type : file.topLevelTypes) {
                    String name = declared.isEmpty() ? type : declared + "." + type;
                    String other = seen.put(name, where);
                    if (other != null) {
                        problems.add("Layout: class " + name + " is declared twice: " + other + " and " + where);
                    }
                }
            }
        }
        return problems;
    }

    // ---- baseline --------------------------------------------------------------------------------

    /** The lines of a baseline file that are violations (not comments or blank). */
    static List<String> baselineLines(List<String> lines) {
        return lines.stream().filter(line -> !line.isBlank() && !line.startsWith("#")).toList();
    }

    /** Failure messages for violations missing from the baseline, and for baseline lines that no longer occur. */
    static List<String> compare(Result result, List<String> baseline) {
        List<String> messages = new ArrayList<>();
        Set<String> known = new HashSet<>(baseline);
        for (Violation v : result.violations) {
            if (!known.contains(v.line())) {
                messages.add(v.rule() + " violated by " + v.from() + " -> " + v.to() + " (" + v.why() + "). "
                    + (v.rule().equals("R1")
                    ? "Dependencies only go down (" + DOC + "; layers in " + LAYERS_FILE + "): move the code to the right layer, or invert the dependency with a registration point in the lower layer."
                    : "Common code reaches client classes only through 'if (Platform.isPhysicalClient()) { ...client.SomeClient.bootstrap(); }' (ARCHITECTURE.md sections 2 and 4; " + LAYERS_FILE + ").")
                    + " Do not add it to " + BASELINE_FILE + ".");
            }
        }
        Set<String> current = new HashSet<>(result.lines());
        for (String line : baseline) {
            if (!current.contains(line)) {
                messages.add("Baseline line no longer occurs, remove it from " + BASELINE_FILE + ": " + line.replace('\t', ' '));
            }
        }
        return messages;
    }

    static final String BASELINE_HEADER = """
        # Known violations of the dependency rules (ArchitectureTest, ARCHITECTURE.md section 2).
        #
        # One line per violation: <rule><TAB><from class> -> <to class>, in the TARGET package names of
        # ARCHITECTURE.md section 2, relative to com.tacz_caliber_ammo, so the file is the same
        # before and after the package move. R1: a dependency that goes up a layer or across the closed content
        # layer; R3: client code used by common code outside an isPhysicalClient() guard.
        #
        # The list may only shrink: the test fails on a violation that is not listed, and on a listed line that
        # no longer occurs. Remove lines as the code is fixed (plan step P2 empties the file); never add any.
        # Regenerate it from the repository root, after fixing code only:
        #   java src/test/java/com/tacz_caliber_ammo/ArchitectureCheck.java --write-baseline
        """;

    // ---- the repository --------------------------------------------------------------------------

    /** The repository root: the closest folder holding {@code stonecutter.gradle.kts}, from {@code start} up. */
    static Path findRoot(Path start) {
        for (Path dir = start.toAbsolutePath().normalize(); dir != null; dir = dir.getParent()) {
            if (Files.isRegularFile(dir.resolve("stonecutter.gradle.kts"))) {
                return dir;
            }
        }
        throw new IllegalStateException("No stonecutter.gradle.kts above " + start.toAbsolutePath());
    }

    static List<String> readLines(Path file) {
        try {
            return Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The move table of the repository, or no translation once it is gone (after step P1). */
    static Moves moves(Path root) {
        Path file = root.resolve(MOVES_FILE);
        return Files.isRegularFile(file) ? Moves.parse(readLines(file)) : Moves.NONE;
    }

    /** Scans and checks a repository: references of {@code src/main/java}, layout of all Java source roots. */
    static Result run(Path root, Moves moves, Layers layers) {
        Map<String, String> main = readSources(root.resolve("src/main/java"));
        Model model = scan(main, moves);
        Map<String, Map<String, String>> roots = new LinkedHashMap<>();
        roots.put("src/main/java", main);
        roots.put("src/test/java", readSources(root.resolve("src/test/java")));
        roots.put("src/create05/java", readSources(root.resolve("src/create05/java")));
        model.layoutProblems.addAll(layout(roots));
        return check(model, layers);
    }

    /** Counts for people: violations per rule, R1 per pair of modules, users of the entry wiring. */
    static String report(Result result, Layers layers) {
        StringBuilder out = new StringBuilder();
        Map<String, Long> perRule = result.violations.stream().collect(Collectors.groupingBy(Violation::rule, TreeMap::new, Collectors.counting()));
        out.append("Violations per rule: ").append(perRule).append('\n');
        Map<String, Long> kinds = result.violations.stream().filter(v -> v.rule().equals("R1"))
            .collect(Collectors.groupingBy(v -> v.why().substring(0, v.why().indexOf(':')), TreeMap::new, Collectors.counting()));
        out.append("R1 by kind: ").append(kinds).append('\n');
        Map<String, Long> pairs = result.violations.stream().filter(v -> v.rule().equals("R1"))
            .collect(Collectors.groupingBy(v -> String.format(Locale.ROOT, "%-18s -> %s", layers.moduleOfClass(v.from()).name(),
                layers.moduleOfClass(v.to()).name()), TreeMap::new, Collectors.counting()));
        out.append("R1 by module pair:\n");
        pairs.forEach((pair, count) -> out.append(String.format(Locale.ROOT, "  %3d  %s%n", count, pair)));
        out.append("Allowed references across the closed content layer: ").append(result.allowed.size()).append('\n');
        out.append("Classes outside the entry wiring that use it (R2: only the outer layer may): ").append(result.entryUsers.size())
            .append(result.entryUsers.isEmpty() ? "" : " " + result.entryUsers).append('\n');
        out.append("Data-wiring classes that use data generation (R5): ").append(result.dataWiringUsed.size())
            .append(result.dataWiringUsed.isEmpty() ? "" : " " + result.dataWiringUsed).append('\n');
        return out.toString();
    }

    /**
     * Without Gradle, from anywhere in the repository:
     * <pre>
     * java src/test/java/com/tacz_caliber_ammo/ArchitectureCheck.java [options]
     *   (none)              print the numbers and the check's outcome
     *   --list              print the violations, one per line
     *   --references        print every reference between classes of the mod (target names; "client-guarded" marks R3's guard)
     *   --write-baseline    rewrite the baseline file with today's violations
     *   --root DIR          check another work tree (default: the one holding the current folder)
     *   --no-moves          take class names as they are, even if the move table exists
     *   --layers FILE       use another layer table (e.g. this tree's, for a work tree without one)
     *   --baseline FILE     compare with another baseline file
     * </pre>
     */
    public static void main(String[] args) throws IOException {
        Path root = null;
        Path layersFile = null;
        Path baselineFile = null;
        boolean noMoves = false;
        boolean list = false;
        boolean references = false;
        boolean write = false;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--root" -> root = Path.of(args[++i]);
                case "--layers" -> layersFile = Path.of(args[++i]);
                case "--baseline" -> baselineFile = Path.of(args[++i]);
                case "--no-moves" -> noMoves = true;
                case "--list" -> list = true;
                case "--references" -> references = true;
                case "--write-baseline" -> write = true;
                default -> throw new IllegalArgumentException("Unknown option " + args[i]);
            }
        }
        root = findRoot(root == null ? Path.of("") : root);
        Layers layers = Layers.parse(readLines(layersFile == null ? root.resolve(LAYERS_FILE) : layersFile));
        Moves moves = noMoves ? Moves.NONE : moves(root);
        if (references) {
            Model model = scan(readSources(root.resolve("src/main/java")), moves);
            new TreeSet<>(model.references.stream().map(r -> model.targetOf(r.from()) + " -> " + model.targetOf(r.to())
                + (r.guarded() ? " client-guarded" : "")).toList()).forEach(System.out::println);
            model.unusedImports.forEach(line -> System.out.println("unused import (not counted): " + line));
            return;
        }
        Result result = run(root, moves, layers);
        if (list) {
            result.lines().forEach(line -> System.out.println(line.replace('\t', ' ')));
            return;
        }
        System.out.println("Root: " + root + (moves == Moves.NONE ? " (names as they are)" : " (names translated with " + MOVES_FILE + ")"));
        System.out.print(report(result, layers));
        result.errors.forEach(error -> System.out.println("ERROR " + error));
        if (write) {
            if (!result.errors.isEmpty()) {
                throw new IllegalStateException("Fix the errors above first; they have no baseline.");
            }
            String text = BASELINE_HEADER + result.lines().stream().map(line -> line + "\n").collect(Collectors.joining());
            Files.writeString(root.resolve(BASELINE_FILE), text, StandardCharsets.UTF_8);
            System.out.println("Wrote " + result.violations.size() + " lines to " + BASELINE_FILE);
            return;
        }
        if (baselineFile == null) {
            baselineFile = root.resolve(BASELINE_FILE);
        }
        List<String> baseline = Files.isRegularFile(baselineFile) ? baselineLines(readLines(baselineFile)) : List.of();
        List<String> messages = compare(result, baseline);
        messages.forEach(message -> System.out.println("FAIL " + message));
        System.out.println(result.errors.isEmpty() && messages.isEmpty() ? "Architecture check passed." : "Architecture check FAILED.");
    }
}
