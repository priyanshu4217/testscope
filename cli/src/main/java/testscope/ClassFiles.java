package testscope;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Set;
import java.util.TreeSet;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

/** Reads compiled classes. */
final class ClassFiles {
    private ClassFiles() {}

    /**
     * Fingerprint of a class that ignores line numbers, so adding a comment doesn't count as a change.
     * ASM's SKIP_DEBUG flag is not used because it also drops parameter names, which frameworks such as
     * Spring and Jackson can read while the program runs.
     */
    static String fingerprint(byte[] classFile) {
        ClassWriter withoutLines = new ClassWriter(0);
        try {
            new ClassReader(classFile).accept(new ClassVisitor(Opcodes.ASM9, withoutLines) {
                @Override
                public void visitSource(String source, String debug) {
                    super.visitSource(source, null); // "debug" holds Kotlin's line mapping
                }

                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] ex) {
                    return new MethodVisitor(Opcodes.ASM9, super.visitMethod(access, name, desc, signature, ex)) {
                        @Override
                        public void visitLineNumber(int line, Label start) {}
                    };
                }
            }, 0);
        } catch (RuntimeException unreadable) {
            return sha256(classFile); // for example a class format newer than ASM knows: stay strict
        }
        return sha256(withoutLines.toByteArray());
    }

    /** Names of every class mentioned in this class's code. */
    static Set<String> references(byte[] classFile) {
        Set<String> names = new TreeSet<>();
        Remapper collector = new Remapper() {
            @Override
            public String map(String internalName) {
                names.add(internalName.replace('/', '.'));
                return internalName;
            }
        };
        try {
            new ClassReader(classFile).accept(new ClassRemapper(new ClassWriter(0), collector), 0);
        } catch (RuntimeException unreadable) {
            // Only used to explain decisions, never to make them.
        }
        return names;
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes), 0, 16);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
