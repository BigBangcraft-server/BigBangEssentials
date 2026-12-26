import java.util.*;
import java.util.zip.*;
import java.io.*;
import org.objectweb.asm.*;

/** Compare the remapped Fabric artifact to the actual Cobblemon runtime without starting a game. */
class CheckWingLinks {
    static final String COB = "com/cobblemon/mod/common/";
    static final Set<String> members = new HashSet<>();
    static final Map<String,List<String>> supers = new HashMap<>();
    static final Set<String> references = new TreeSet<>();

    static boolean found(String type, String key) {
        if (type.equals("java/lang/Object") && key.equals(".getClass()Ljava/lang/Class;")) return true;
        if (members.contains(type+key)) return true;
        for (String parent : supers.getOrDefault(type,List.of())) if (found(parent,key)) return true;
        return false;
    }

    static void scan(ZipFile zip, String name, boolean caller) throws IOException {
        try (var stream = zip.getInputStream(zip.getEntry(name))) {
            var reader = new ClassReader(stream);
            String type = reader.getClassName();
            if (!caller) {
                var parents = new ArrayList<>(Arrays.asList(reader.getInterfaces()));
                if (reader.getSuperName() != null) parents.add(reader.getSuperName());
                supers.put(type,parents);
            }
            reader.accept(new ClassVisitor(Opcodes.ASM9) {
                @Override public FieldVisitor visitField(int a,String n,String d,String s,Object v) {
                    members.add(type+"."+n+d);
                    return null;
                }
                @Override public MethodVisitor visitMethod(int a,String n,String d,String s,String[] ex) {
                    members.add(type+"."+n+d);
                    if (!caller) return null;
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override public void visitFieldInsn(int op,String o,String n,String d) { check(o,n,d); }
                        @Override public void visitMethodInsn(int op,String o,String n,String d,boolean itf) { check(o,n,d); }
                        void check(String o,String n,String d) {
                            // Inherited Minecraft methods are verified by Loom.
                            if (o.startsWith(COB) && !n.startsWith("method_")) references.add(o+"."+n+d);
                        }
                    };
                }
            },ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES | (caller ? 0 : ClassReader.SKIP_CODE));
        }
    }

    public static void main(String[] args) throws IOException {
        try (var mod = new ZipFile(args[0]); var runtime = new ZipFile(args[1]); var eggs = new ZipFile(args[2])) {
            var entries = mod.entries();
            while (entries.hasMoreElements()) {
                String path = entries.nextElement().getName();
                if (path.contains("/economy/gems/wings/") && path.endsWith(".class")) scan(mod,path,true);
            }
            var queue = new ArrayDeque<String>();
            for (var ref : references) queue.add(ref.substring(0,ref.indexOf('.')));
            while (!queue.isEmpty()) {
                var type = queue.remove();
                if (supers.containsKey(type) || !type.startsWith(COB)) continue;
                if (runtime.getEntry(type+".class") == null) throw new AssertionError(type);
                scan(runtime,type+".class",false);
                queue.addAll(supers.get(type));
            }
            if (references.size() < 35 || eggs.getEntry("ludichat/cobbreeding/PokemonEgg.class") == null)
                throw new AssertionError("Missing connector or egg item");
            for (var ref : references) {
                int i = ref.indexOf('.');
                if (!found(ref.substring(0,i),ref.substring(i))) throw new AssertionError(ref);
            }
            System.out.println("Cobblemon ABI OK: " + references.size() + " references, Cobbreeding item present");
        }
    }
}
