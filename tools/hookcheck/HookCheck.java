import jdk.internal.org.objectweb.asm.ClassReader;
import jdk.internal.org.objectweb.asm.Handle;
import jdk.internal.org.objectweb.asm.Opcodes;
import jdk.internal.org.objectweb.asm.Type;
import jdk.internal.org.objectweb.asm.tree.AbstractInsnNode;
import jdk.internal.org.objectweb.asm.tree.AnnotationNode;
import jdk.internal.org.objectweb.asm.tree.ClassNode;
import jdk.internal.org.objectweb.asm.tree.FieldInsnNode;
import jdk.internal.org.objectweb.asm.tree.FieldNode;
import jdk.internal.org.objectweb.asm.tree.IntInsnNode;
import jdk.internal.org.objectweb.asm.tree.InvokeDynamicInsnNode;
import jdk.internal.org.objectweb.asm.tree.LdcInsnNode;
import jdk.internal.org.objectweb.asm.tree.MethodInsnNode;
import jdk.internal.org.objectweb.asm.tree.MethodNode;
import jdk.internal.org.objectweb.asm.tree.TypeInsnNode;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.jar.Manifest;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public final class HookCheck {
    record Mod(String name, Path root) {
        Path classes() { return root.resolve("build/classes/java/main"); }
        Path resources() { return root.resolve("build/resources/main"); }
        Path sources() { return root.resolve("src/main"); }
    }

    record Jar(String id, String label, String file) {}

    enum Found { YES, UNKNOWN, NO }

    static final class Usage {
        int hooks;
        final Set<String> calls = new HashSet<>();
        final Map<String, Set<String>> problems = new TreeMap<>();
    }

    static final Set<String> OURS = Set.of("pym", "pocket", "suityourself");
    static final Map<String, byte[]> classes = new HashMap<>();
    static final Map<String, Jar> owners = new HashMap<>();
    static final Map<String, Jar> packages = new HashMap<>();
    static final Set<String> seen = new HashSet<>();
    static final List<Map.Entry<String, byte[]>> pending = new ArrayList<>();
    static final Map<String, ClassNode> parsed = new HashMap<>();
    static final List<Jar> jars = new ArrayList<>();
    static final Map<Jar, Map<String, Usage>> usage = new LinkedHashMap<>();
    static final Set<String> warnings = new java.util.LinkedHashSet<>();
    static final Map<String, Jar> ids = new HashMap<>();

    public static void main(String[] args) throws IOException {
        if (args.length == 0) {
            System.out.println("Usage: hook-check <mod jar or mods folder> [more jars or folders]");
            System.out.println("Checks every Pym, Pocket and Suit Yourself hook into those mods against the given versions.");
            System.exit(2);
        }
        Path home = Path.of(System.getProperty("hookcheck.home", ".")).toAbsolutePath().normalize();
        Path projects = home.getParent().getParent().getParent();
        List<Mod> mods = new ArrayList<>();
        for (String[] entry : new String[][]{{"Pym", "pym"}, {"Pocket", "pocket/pocket"}, {"Suit Yourself", "suit-yourself"}}) {
            Mod mod = new Mod(entry[0], projects.resolve(entry[1]));
            if (Files.isDirectory(mod.classes())) mods.add(mod);
            else if (Files.isDirectory(mod.root())) warnings.add(mod.name() + " has no compiled classes; run gradlew compileJava in " + mod.root() + " to include it.");
        }

        for (String arg : args) {
            Path path = Path.of(arg);
            if (!Files.exists(path)) {
                System.out.println("Not found: " + arg);
                System.exit(2);
            }
            loadPath(path);
        }
        for (int i = 0; i < pending.size(); i++) {
            Map.Entry<String, byte[]> nested = pending.get(i);
            load(nested.getValue(), nested.getKey(), false);
        }
        jars.forEach(jar -> usage.put(jar, new LinkedHashMap<>()));

        for (Mod mod : mods) {
            stale(mod);
            Map<String, String> mixins = mixins(mod);
            try (Stream<Path> files = Files.walk(mod.classes())) {
                for (Path file : files.filter(f -> f.toString().endsWith(".class")).toList()) {
                    String name = mod.classes().relativize(file).toString().replace('\\', '/');
                    ClassNode ours = read(Files.readAllBytes(file));
                    name = name.substring(0, name.length() - 6);
                    references(mod, ours);
                    String via = mixins.remove(name);
                    if (via != null) mixin(mod, ours, via);
                }
            }
            for (String missing : mixins.keySet()) warnings.add(mod.name() + " lists mixin " + missing.replace('/', '.') + " but it is not compiled.");
        }

        print();
    }

    static void loadPath(Path path) throws IOException {
        if (Files.isDirectory(path)) {
            try (Stream<Path> files = Files.list(path)) {
                for (Path jar : files.filter(f -> f.toString().endsWith(".jar")).sorted().toList()) loadPath(jar);
            }
            return;
        }
        load(Files.readAllBytes(path), path.getFileName().toString(), true);
    }

    static void load(byte[] bytes, String file, boolean top) throws IOException {
        Map<String, byte[]> found = new LinkedHashMap<>();
        Map<String, byte[]> nested = new LinkedHashMap<>();
        String toml = null;
        Manifest manifest = null;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null; ) {
                String name = entry.getName();
                if (name.endsWith(".class") && !name.startsWith("META-INF/")) found.put(name.substring(0, name.length() - 6), zip.readAllBytes());
                else if (name.equals("META-INF/neoforge.mods.toml")) toml = new String(zip.readAllBytes(), StandardCharsets.UTF_8);
                else if (name.equals("META-INF/MANIFEST.MF")) manifest = new Manifest(new ByteArrayInputStream(zip.readAllBytes()));
                else if (name.startsWith("META-INF/jarjar/") && name.endsWith(".jar")) nested.put(name, zip.readAllBytes());
            }
        }
        if (toml == null && !top) return;
        String id = toml == null ? null : first(toml, "modId");
        if (id != null && (OURS.contains(id) || !seen.add(id))) return;
        String display = toml == null ? null : first(toml, "displayName");
        String version = toml == null ? null : first(toml, "version");
        if (version != null && version.startsWith("${") && manifest != null)
            version = manifest.getMainAttributes().getValue("Implementation-Version");
        String label = display != null ? display : id != null ? id : file.replaceAll("\\.jar$", "");
        if (version != null && !version.startsWith("${")) label += " " + version;
        Jar jar = new Jar(id, label, file);
        jars.add(jar);
        if (id != null) ids.putIfAbsent(id, jar);
        for (Map.Entry<String, byte[]> entry : found.entrySet()) {
            if (classes.putIfAbsent(entry.getKey(), entry.getValue()) == null) owners.put(entry.getKey(), jar);
            String pkg = pkg(entry.getKey());
            if (pkg != null) packages.putIfAbsent(pkg, jar);
        }
        for (Map.Entry<String, byte[]> entry : nested.entrySet())
            pending.add(Map.entry(file + " > " + entry.getKey().substring(16), entry.getValue()));
    }

    static String first(String toml, String key) {
        Matcher matcher = Pattern.compile("(?m)^\\s*" + key + "\\s*=\\s*\"([^\"]*)\"").matcher(toml);
        return matcher.find() ? matcher.group(1) : null;
    }

    static String pkg(String name) {
        int slash = name.lastIndexOf('/');
        return slash < 0 ? null : name.substring(0, slash);
    }

    static Jar jarOf(String name) {
        Jar jar = owners.get(name);
        if (jar != null) return jar;
        String pkg = pkg(name);
        return pkg == null ? null : packages.get(pkg);
    }

    static ClassNode read(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, ClassReader.SKIP_FRAMES);
        return node;
    }

    static ClassNode node(String name) {
        ClassNode node = parsed.get(name);
        if (node != null) return node;
        byte[] bytes = classes.get(name);
        if (bytes == null) return null;
        node = read(bytes);
        parsed.put(name, node);
        return node;
    }

    static Usage use(Jar jar, Mod mod) {
        return usage.get(jar).computeIfAbsent(mod.name(), k -> new Usage());
    }

    static void problem(Jar jar, Mod mod, String what, String who) {
        use(jar, mod).problems.computeIfAbsent(what, k -> new TreeSet<>()).add(who);
    }

    static void stale(Mod mod) throws IOException {
        long source = newest(mod.sources(), ".java", ".json");
        long built = newest(mod.classes(), ".class");
        if (source > built)
            warnings.add(mod.name() + "'s compiled classes are older than its source, so this checks the old code. Run gradlew compileJava in " + mod.root() + " first.");
    }

    static long newest(Path dir, String... endings) throws IOException {
        if (!Files.isDirectory(dir)) return 0L;
        try (Stream<Path> files = Files.walk(dir)) {
            return files.filter(f -> Arrays.stream(endings).anyMatch(e -> f.toString().endsWith(e)))
                    .mapToLong(f -> f.toFile().lastModified()).max().orElse(0L);
        }
    }

    static Map<String, String> mixins(Mod mod) throws IOException {
        Map<String, String> out = new HashMap<>();
        if (!Files.isDirectory(mod.resources())) return out;
        try (Stream<Path> files = Files.list(mod.resources())) {
            for (Path config : files.filter(f -> f.getFileName().toString().endsWith(".mixins.json")).toList()) {
                String[] parts = config.getFileName().toString().split("\\.");
                String via = parts.length == 4 ? parts[1] : "";
                String json = Files.readString(config);
                Matcher pkg = Pattern.compile("\"package\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
                if (!pkg.find()) continue;
                String prefix = pkg.group(1).replace('.', '/') + "/";
                Matcher lists = Pattern.compile("\"(mixins|client|server)\"\\s*:\\s*\\[([^\\]]*)]").matcher(json);
                while (lists.find()) {
                    Matcher names = Pattern.compile("\"([^\"]+)\"").matcher(lists.group(2));
                    while (names.find()) out.put(prefix + names.group(1).replace('.', '/'), via);
                }
            }
        }
        return out;
    }

    static boolean theirs(String name) {
        return name != null && !name.startsWith("[") && jarOf(name) != null;
    }

    static void references(Mod mod, ClassNode ours) {
        String who = simple(ours.name);
        List<String> parents = new ArrayList<>(ours.interfaces);
        if (ours.superName != null) parents.add(ours.superName);
        for (String parent : parents) classRef(mod, parent, who);
        for (MethodNode method : ours.methods) {
            if (method.instructions == null) continue;
            for (AbstractInsnNode insn : method.instructions) {
                if (insn instanceof MethodInsnNode call) memberRef(mod, call.owner, call.name, call.desc, false, who);
                else if (insn instanceof FieldInsnNode field) memberRef(mod, field.owner, field.name, field.desc, true, who);
                else if (insn instanceof TypeInsnNode type) classRef(mod, elementName(type.desc), who);
                else if (insn instanceof LdcInsnNode ldc && ldc.cst instanceof Type type && type.getSort() == Type.OBJECT) classRef(mod, type.getInternalName(), who);
                else if (insn instanceof InvokeDynamicInsnNode indy) {
                    for (Object arg : indy.bsmArgs) {
                        if (arg instanceof Handle handle) {
                            boolean field = handle.getTag() <= Opcodes.H_PUTSTATIC;
                            memberRef(mod, handle.getOwner(), handle.getName(), handle.getDesc(), field, who);
                        }
                    }
                }
            }
        }
    }

    static String elementName(String desc) {
        if (!desc.startsWith("[")) return desc;
        Type type = Type.getType(desc).getElementType();
        return type.getSort() == Type.OBJECT ? type.getInternalName() : null;
    }

    static boolean classRef(Mod mod, String name, String who) {
        if (!theirs(name)) return false;
        Jar jar = jarOf(name);
        use(jar, mod).calls.add(name);
        if (classes.containsKey(name)) return true;
        problem(jar, mod, "class " + name.replace('/', '.') + " is gone", who);
        return false;
    }

    static void memberRef(Mod mod, String owner, String name, String desc, boolean field, String who) {
        if (owner.startsWith("[") || !theirs(owner)) return;
        if (!classRef(mod, owner, who)) return;
        Jar jar = jarOf(owner);
        use(jar, mod).calls.add(owner + "." + name + desc);
        if (member(owner, name, desc, field) == Found.NO)
            problem(jar, mod, pretty(owner, name, desc, field) + " is gone", who);
    }

    static Found member(String owner, String name, String desc, boolean field) {
        if (name.equals("<init>") || name.equals("<clinit>")) {
            ClassNode node = node(owner);
            if (node == null) return Found.UNKNOWN;
            return declares(node, name, desc, false) ? Found.YES : Found.NO;
        }
        return member(owner, name, desc, field, new HashSet<>());
    }

    static Found member(String owner, String name, String desc, boolean field, Set<String> seen) {
        if (!seen.add(owner)) return Found.NO;
        ClassNode node = node(owner);
        if (node == null) return owner.startsWith("java/") ? jdk(owner, name, desc, field) : Found.UNKNOWN;
        if (declares(node, name, desc, field)) return Found.YES;
        Found result = Found.NO;
        List<String> parents = new ArrayList<>(node.interfaces);
        if (node.superName != null) parents.add(0, node.superName);
        for (String parent : parents) {
            Found found = member(parent, name, desc, field, seen);
            if (found == Found.YES) return Found.YES;
            if (found == Found.UNKNOWN) result = Found.UNKNOWN;
        }
        return result;
    }

    static boolean declares(ClassNode node, String name, String desc, boolean field) {
        if (field) {
            for (FieldNode f : node.fields) if (f.name.equals(name) && (desc == null || f.desc.equals(desc))) return true;
        } else {
            for (MethodNode m : node.methods) if (m.name.equals(name) && (desc == null || m.desc.equals(desc))) return true;
        }
        return false;
    }

    static Found jdk(String owner, String name, String desc, boolean field) {
        Class<?> start;
        try {
            start = Class.forName(owner.replace('/', '.'), false, ClassLoader.getPlatformClassLoader());
        } catch (Throwable t) {
            return Found.UNKNOWN;
        }
        Deque<Class<?>> queue = new ArrayDeque<>(List.of(start));
        Set<Class<?>> seen = new HashSet<>();
        while (!queue.isEmpty()) {
            Class<?> type = queue.poll();
            if (!seen.add(type)) continue;
            if (field) {
                for (Field f : type.getDeclaredFields())
                    if (f.getName().equals(name) && (desc == null || Type.getDescriptor(f.getType()).equals(desc))) return Found.YES;
            } else {
                for (Method m : type.getDeclaredMethods())
                    if (m.getName().equals(name) && (desc == null || Type.getMethodDescriptor(m).equals(desc))) return Found.YES;
            }
            if (type.getSuperclass() != null) queue.add(type.getSuperclass());
            queue.addAll(Arrays.asList(type.getInterfaces()));
        }
        return Found.NO;
    }

    static void mixin(Mod mod, ClassNode mixin, String via) {
        AnnotationNode annotation = annotation(mixin.visibleAnnotations, mixin.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/Mixin;");
        if (annotation == null) return;
        List<String> targets = new ArrayList<>();
        for (Object value : list(value(annotation, "value"))) if (value instanceof Type type) targets.add(type.getInternalName());
        for (Object value : list(value(annotation, "targets"))) targets.add(((String) value).replace('.', '/'));
        for (String target : targets) {
            if (!theirs(target)) continue;
            Jar jar = jarOf(target);
            String who = simple(mixin.name);
            ClassNode node = node(target);
            if (node == null) {
                use(jar, mod).hooks++;
                problem(jar, mod, "the class it hooks, " + target.replace('/', '.') + ", is gone", who);
                continue;
            }
            for (MethodNode handler : mixin.methods) {
                List<AnnotationNode> all = all(handler.visibleAnnotations, handler.invisibleAnnotations);
                for (AnnotationNode a : all) {
                    String issue = switch (a.desc) {
                        case "Lorg/spongepowered/asm/mixin/Shadow;" -> shadow(node, a, handler.name, handler.desc, false);
                        case "Lorg/spongepowered/asm/mixin/Overwrite;" -> declares(node, handler.name, handler.desc, false) ? null : "method " + handler.name + " to overwrite is gone";
                        case "Lorg/spongepowered/asm/mixin/gen/Accessor;" -> accessor(node, a, handler.name);
                        case "Lorg/spongepowered/asm/mixin/gen/Invoker;" -> invoker(node, a, handler.name);
                        default -> injector(a) ? injection(node, a, jar, via, mod.name() + "'s " + who) : "";
                    };
                    if ("".equals(issue)) continue;
                    use(jar, mod).hooks++;
                    if (issue != null) problem(jar, mod, issue, who + "." + handler.name);
                }
            }
            for (FieldNode field : mixin.fields) {
                AnnotationNode shadow = annotation(field.visibleAnnotations, field.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/Shadow;");
                if (shadow == null) continue;
                use(jar, mod).hooks++;
                String issue = shadow(node, shadow, field.name, field.desc, true);
                if (issue != null) problem(jar, mod, issue, who + "." + field.name);
            }
        }
    }

    static boolean injector(AnnotationNode a) {
        return a.desc.startsWith("Lorg/spongepowered/asm/mixin/injection/") && value(a, "method") != null
                || a.desc.startsWith("Lcom/llamalad7/mixinextras/injector/");
    }

    static String shadow(ClassNode target, AnnotationNode a, String name, String desc, boolean field) {
        Object prefix = value(a, "prefix");
        String real = name;
        String strip = prefix instanceof String p ? p : "shadow$";
        if (real.startsWith(strip)) real = real.substring(strip.length());
        List<String> names = new ArrayList<>(List.of(real));
        for (Object alias : list(value(a, "aliases"))) names.add((String) alias);
        for (String candidate : names) if (member(target.name, candidate, desc, field) != Found.NO) return null;
        return (field ? "field " : "method ") + real + " is gone";
    }

    static String accessor(ClassNode target, AnnotationNode a, String handler) {
        String name = value(a, "value") instanceof String v && !v.isEmpty() ? v : derive(handler, "get", "set", "is");
        return member(target.name, name, null, true) == Found.NO ? "field " + name + " is gone" : null;
    }

    static String invoker(ClassNode target, AnnotationNode a, String handler) {
        String name = value(a, "value") instanceof String v && !v.isEmpty() ? v : null;
        if (name == null) {
            if (handler.startsWith("new") || handler.startsWith("create")) return null;
            name = derive(handler, "call", "invoke");
        }
        if (name.equals("<init>")) return null;
        return member(target.name, name, null, false) == Found.NO ? "method " + name + " is gone" : null;
    }

    static String derive(String handler, String... prefixes) {
        for (String prefix : prefixes) {
            if (handler.startsWith(prefix) && handler.length() > prefix.length()) {
                String rest = handler.substring(prefix.length());
                return rest.equals(rest.toUpperCase()) ? rest : Character.toLowerCase(rest.charAt(0)) + rest.substring(1);
            }
        }
        return handler;
    }

    static String injection(ClassNode target, AnnotationNode a, Jar jar, String via, String who) {
        List<MethodNode> methods = new ArrayList<>();
        List<String> selectors = new ArrayList<>();
        for (Object selector : list(value(a, "method"))) {
            String text = (String) selector;
            selectors.add(text);
            if (text.startsWith("/")) return null;
            methods.addAll(select(target, text));
        }
        if (methods.isEmpty()) {
            List<String> names = selectors.stream().map(HookCheck::selectorName).toList();
            if (!via.isEmpty() && !via.equals(jar.id())) {
                Jar adder = ids.get(via);
                if (adder == null) {
                    warnings.add(who + " hooks " + String.join(", ", names) + " in " + simple(target.name)
                            + ", which only exists when the '" + via + "' mod is installed; add that mod's jar to check this hook too.");
                    return null;
                }
                if (added(adder, target.name, names)) return null;
            }
            return "method " + String.join(", ", names) + " is gone";
        }

        List<AnnotationNode> ats = annotations(value(a, "at"));
        if (!ats.isEmpty() && ats.stream().noneMatch(at -> at(at, methods))) {
            return "no " + String.join(" or ", ats.stream().map(HookCheck::describe).toList()) + " inside " + selectorName(selectors.get(0));
        }
        List<AnnotationNode> constants = annotations(value(a, "constant"));
        if (!constants.isEmpty() && constants.stream().noneMatch(c -> constant(c, methods))) {
            return "no constant " + constants.stream().map(c -> String.valueOf(c.values.get(1))).toList() + " inside " + selectorName(selectors.get(0));
        }
        return null;
    }

    static boolean added(Jar adder, String target, List<String> names) {
        for (Map.Entry<String, Jar> entry : owners.entrySet()) {
            if (entry.getValue() != adder) continue;
            ClassNode node = node(entry.getKey());
            AnnotationNode mixin = annotation(node.visibleAnnotations, node.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/Mixin;");
            if (mixin == null) continue;
            boolean hits = list(value(mixin, "value")).stream().anyMatch(v -> v instanceof Type t && t.getInternalName().equals(target))
                    || list(value(mixin, "targets")).stream().anyMatch(v -> ((String) v).replace('.', '/').equals(target));
            if (!hits) continue;
            for (MethodNode method : node.methods) {
                if (!names.contains(method.name)) continue;
                if (annotation(method.visibleAnnotations, method.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/Shadow;") == null) return true;
            }
        }
        return false;
    }

    static String selectorName(String selector) {
        String text = selector;
        int semi = text.indexOf(';');
        int paren = text.indexOf('(');
        if (text.startsWith("L") && semi >= 0 && (paren < 0 || semi < paren)) text = text.substring(semi + 1);
        paren = text.indexOf('(');
        return paren < 0 ? text : text.substring(0, paren);
    }

    static List<MethodNode> select(ClassNode target, String selector) {
        String text = selector;
        int semi = text.indexOf(';');
        int paren = text.indexOf('(');
        if (text.startsWith("L") && semi >= 0 && (paren < 0 || semi < paren)) text = text.substring(semi + 1);
        if (text.equals("*")) return target.methods;
        boolean any = text.endsWith("*");
        if (any) text = text.substring(0, text.length() - 1);
        paren = text.indexOf('(');
        String name = paren < 0 ? text : text.substring(0, paren);
        String desc = paren < 0 || any ? null : text.substring(paren);
        List<MethodNode> out = new ArrayList<>();
        for (MethodNode method : target.methods)
            if (method.name.equals(name) && (desc == null || method.desc.equals(desc))) out.add(method);
        return out;
    }

    static boolean at(AnnotationNode at, List<MethodNode> methods) {
        String kind = String.valueOf(value(at, "value"));
        String target = value(at, "target") instanceof String t ? t : null;
        List<?> args = list(value(at, "args"));
        int ordinal = value(at, "ordinal") instanceof Integer o ? o : -1;
        if (!List.of("INVOKE", "INVOKE_ASSIGN", "INVOKE_STRING", "FIELD", "NEW", "CONSTANT").contains(kind)) return true;
        if (kind.equals("CONSTANT") ? args.isEmpty() : target == null) return true;
        for (MethodNode method : methods) {
            int count = 0;
            for (AbstractInsnNode insn : method.instructions) {
                boolean hit = switch (kind) {
                    case "FIELD" -> insn instanceof FieldInsnNode field && reads(field, target);
                    case "NEW" -> insn instanceof TypeInsnNode type && type.getOpcode() == Opcodes.NEW && type.desc.equals(created(target));
                    case "CONSTANT" -> args.stream().anyMatch(arg -> loadsArg(insn, (String) arg));
                    default -> insn instanceof MethodInsnNode call && invokes(call, target);
                };
                if (!hit) continue;
                if (ordinal < 0 || count == ordinal) return true;
                count++;
            }
        }
        return false;
    }

    static boolean invokes(MethodInsnNode call, String target) {
        String[] member = member(target, '(');
        return (member[0] == null || member[0].equals(call.owner)) && member[1].equals(call.name)
                && (member[2] == null || member[2].equals(call.desc));
    }

    static boolean reads(FieldInsnNode field, String target) {
        String[] member = member(target, ':');
        String desc = member[2] == null ? null : member[2].substring(1);
        return (member[0] == null || member[0].equals(field.owner)) && member[1].equals(field.name)
                && (desc == null || desc.equals(field.desc));
    }

    static String[] member(String target, char split) {
        String owner = null;
        String rest = target;
        int semi = rest.indexOf(';');
        int cut = rest.indexOf(split);
        if (rest.startsWith("L") && semi >= 0 && (cut < 0 || semi < cut)) {
            owner = rest.substring(1, semi);
            rest = rest.substring(semi + 1);
        }
        cut = rest.indexOf(split);
        return cut < 0 ? new String[]{owner, rest, null} : new String[]{owner, rest.substring(0, cut), rest.substring(cut)};
    }

    static String created(String target) {
        String text = target;
        if (text.startsWith("(")) text = text.substring(text.indexOf(')') + 1);
        int init = text.indexOf("<init>");
        if (init > 0) text = text.substring(0, init);
        if (text.startsWith("L") && text.endsWith(";")) text = text.substring(1, text.length() - 1);
        return text.replace('.', '/');
    }

    static boolean loadsArg(AbstractInsnNode insn, String arg) {
        int eq = arg.indexOf('=');
        if (eq < 0) return true;
        String kind = arg.substring(0, eq);
        String raw = arg.substring(eq + 1);
        try {
            Object wanted = switch (kind) {
                case "intValue" -> Integer.parseInt(raw);
                case "floatValue" -> Float.parseFloat(raw);
                case "longValue" -> Long.parseLong(raw.replaceAll("[lL]$", ""));
                case "doubleValue" -> Double.parseDouble(raw);
                case "stringValue" -> raw;
                default -> null;
            };
            return wanted == null || loads(insn, wanted);
        } catch (NumberFormatException e) {
            return true;
        }
    }

    static boolean constant(AnnotationNode constant, List<MethodNode> methods) {
        if (constant.values == null || constant.values.size() < 2) return true;
        Object wanted = constant.values.get(1);
        if (!List.of("intValue", "floatValue", "longValue", "doubleValue", "stringValue").contains((String) constant.values.get(0))) return true;
        for (MethodNode method : methods)
            for (AbstractInsnNode insn : method.instructions) if (loads(insn, wanted)) return true;
        return false;
    }

    static boolean loads(AbstractInsnNode insn, Object wanted) {
        if (insn instanceof LdcInsnNode ldc) return wanted.equals(ldc.cst);
        int op = insn.getOpcode();
        if (wanted instanceof Integer value) {
            if (insn instanceof IntInsnNode push && op != Opcodes.NEWARRAY) return push.operand == value;
            return op >= Opcodes.ICONST_M1 && op <= Opcodes.ICONST_5 && op - Opcodes.ICONST_0 == value;
        }
        if (wanted instanceof Float value) return op >= Opcodes.FCONST_0 && op <= Opcodes.FCONST_2 && op - Opcodes.FCONST_0 == value;
        if (wanted instanceof Long value) return op >= Opcodes.LCONST_0 && op <= Opcodes.LCONST_1 && op - Opcodes.LCONST_0 == value;
        if (wanted instanceof Double value) return op >= Opcodes.DCONST_0 && op <= Opcodes.DCONST_1 && op - Opcodes.DCONST_0 == value;
        return false;
    }

    static String describe(AnnotationNode at) {
        String kind = String.valueOf(value(at, "value"));
        String target = value(at, "target") instanceof String t ? t : null;
        if (target == null) {
            List<?> args = list(value(at, "args"));
            return args.isEmpty() ? kind : "constant " + args;
        }
        return switch (kind) {
            case "INVOKE", "INVOKE_ASSIGN", "INVOKE_STRING" -> {
                String[] m = member(target, '(');
                yield "call to " + pretty(m[0], m[1], m[2], false);
            }
            case "FIELD" -> {
                String[] m = member(target, ':');
                yield "use of " + pretty(m[0], m[1], null, true);
            }
            case "NEW" -> "new " + simple(created(target));
            default -> kind + " " + target;
        };
    }

    static String pretty(String owner, String name, String desc, boolean field) {
        String prefix = owner == null ? "" : simple(owner) + ".";
        if (field || desc == null) return prefix + name;
        String args = String.join(", ", Arrays.stream(Type.getArgumentTypes(desc)).map(t -> simple(t.getClassName().replace('.', '/'))).toList());
        if (name.equals("<init>")) return "new " + simple(owner) + "(" + args + ")";
        return prefix + name + "(" + args + ")";
    }

    static String simple(String name) {
        if (name == null) return "?";
        String tail = name.substring(name.lastIndexOf('/') + 1);
        return tail.replace('$', '.');
    }

    static AnnotationNode annotation(List<AnnotationNode> visible, List<AnnotationNode> invisible, String desc) {
        for (AnnotationNode a : all(visible, invisible)) if (a.desc.equals(desc)) return a;
        return null;
    }

    static List<AnnotationNode> all(List<AnnotationNode> visible, List<AnnotationNode> invisible) {
        List<AnnotationNode> out = new ArrayList<>();
        if (visible != null) out.addAll(visible);
        if (invisible != null) out.addAll(invisible);
        return out;
    }

    static Object value(AnnotationNode annotation, String key) {
        if (annotation.values == null) return null;
        for (int i = 0; i + 1 < annotation.values.size(); i += 2)
            if (key.equals(annotation.values.get(i))) return annotation.values.get(i + 1);
        return null;
    }

    static List<?> list(Object value) {
        if (value == null) return List.of();
        return value instanceof List<?> list ? list : List.of(value);
    }

    static List<AnnotationNode> annotations(Object value) {
        List<AnnotationNode> out = new ArrayList<>();
        for (Object entry : list(value)) if (entry instanceof AnnotationNode node) out.add(node);
        return out;
    }

    static void print() {
        int total = 0;
        List<String> untouched = new ArrayList<>();
        for (Jar jar : jars) {
            Map<String, Usage> byMod = usage.get(jar);
            if (byMod.isEmpty()) {
                untouched.add(jar.label());
                continue;
            }
            System.out.println(jar.label() + "  (" + jar.file() + ")");
            for (Map.Entry<String, Usage> entry : byMod.entrySet()) {
                Usage u = entry.getValue();
                int count = u.problems.size();
                total += count;
                String counts = u.hooks + (u.hooks == 1 ? " hook, " : " hooks, ") + u.calls.size() + (u.calls.size() == 1 ? " reference" : " references");
                System.out.println("  " + entry.getKey() + ": " + counts + (count == 0 ? " - all fine" : " - " + count + (count == 1 ? " problem" : " problems")));
                for (Map.Entry<String, Set<String>> problem : u.problems.entrySet()) {
                    List<String> who = new ArrayList<>(problem.getValue());
                    String users = who.size() <= 3 ? String.join(", ", who) : String.join(", ", who.subList(0, 3)) + " and " + (who.size() - 3) + " more";
                    System.out.println("      " + problem.getKey() + "   [" + users + "]");
                }
            }
            System.out.println();
        }
        if (!untouched.isEmpty()) {
            System.out.println("Not touched by Pym, Pocket or Suit Yourself: " + String.join(", ", untouched));
            System.out.println();
        }
        for (String warning : warnings) System.out.println("Note: " + warning);
        if (!warnings.isEmpty()) System.out.println();
        System.out.println(total == 0 ? "No problems found." : total + (total == 1 ? " problem found." : " problems found."));
        System.exit(total == 0 ? 0 : 1);
    }
}
