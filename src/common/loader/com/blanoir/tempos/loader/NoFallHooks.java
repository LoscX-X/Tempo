package com.blanoir.tempos.loader;

import static com.blanoir.tempos.loader.HookInstructions.call;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.ArrayList;
import java.util.List;

/** Narrow sendPosition installer; VERSION_SPECIFIC owns its independent hook marker. */
public final class NoFallHooks {
    private static final String LOCAL_PLAYER = "net/minecraft/client/player/LocalPlayer";
    private static final int GROUND_READS = 6;

    private NoFallHooks() {}

    public static boolean loadSendPositionGround(MethodNode method, String id) {
        if (!method.name.equals("sendPosition") || !method.desc.equals("()V")
                || (method.access & Opcodes.ACC_STATIC) != 0) return false;
        List<MethodInsnNode> reads = new ArrayList<>();
        for (AbstractInsnNode instruction : method.instructions) {
            if (instruction instanceof MethodInsnNode invocation
                    && invocation.getOpcode() == Opcodes.INVOKEVIRTUAL
                    && invocation.owner.equals(LOCAL_PLAYER) && invocation.name.equals("onGround")
                    && invocation.desc.equals("()Z") && !invocation.itf) {
                reads.add(invocation);
            }
        }
        // Validate the complete native shape before changing instructions or local slots.
        if (reads.size() != GROUND_READS) return false;
        int original = method.maxLocals++;
        for (MethodInsnNode read : reads) {
            InsnList hook = new InsnList();
            hook.add(new VarInsnNode(Opcodes.ISTORE, original));
            hook.add(new LdcInsnNode(id));
            hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
            hook.add(new InsnNode(Opcodes.ACONST_NULL));
            hook.add(new VarInsnNode(Opcodes.ILOAD, original));
            hook.add(call("onBooleanValue", "(Ljava/lang/String;Ljava/lang/Object;Ljava/lang/Object;Z)Z"));
            method.instructions.insert(read, hook);
        }
        return true;
    }
}
