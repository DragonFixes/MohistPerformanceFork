package com.mohistmc.asm;

import cpw.mods.modlauncher.serviceapi.ILaunchPluginService;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.ArrayList;
import java.util.List;

/**
 * Routes TeamProjectE's shared team knowledge through {@code com.mohistmc.optimizations.TeamKnowledgeCache}, which
 * reuses one immutable copy of the knowledge set until it changes. See that class for why.
 * <p>
 * {@code KnowledgeData$Sharing} gains a snapshot field set in its constructor and {@code getKnowledge} returns the
 * snapshot. {@code addKnowledge} and {@code removeKnowledge} invalidate it only when their boolean result says the
 * set changed, since ProjectExpansion calls {@code addKnowledge} for every item a Transmutation Interface receives.
 * Every other instance method that reads or writes the {@code knowledge} field invalidates it on entry and before
 * each return; invalidating in read-only methods such as {@code save} costs one rebuild and keeps the patch correct
 * for any other mutation path. The class is left untouched if the field or {@code getKnowledge} is missing or
 * shaped differently.
 */
public class TeamKnowledgeImplementer implements Implementer {

    private static final Logger LOGGER = LogManager.getLogger("ForgeFastPaper");

    private static final String SHARING = "cn/leomc/teamprojecte/KnowledgeData$Sharing";
    private static final String KNOWLEDGE_FIELD = "knowledge";
    private static final String KNOWLEDGE_DESC = "Ljava/util/Set;";
    private static final String GET_KNOWLEDGE = "getKnowledge";
    private static final String GET_KNOWLEDGE_DESC = "(Ljava/util/UUID;)Ljava/util/Set;";

    private static final String SNAPSHOT = "com/mohistmc/optimizations/TeamKnowledgeCache$Snapshot";
    private static final String SNAPSHOT_DESC = "L" + SNAPSHOT + ";";
    private static final String SNAPSHOT_FIELD = "tenet$knowledgeSnapshot";

    /** Mutators whose boolean result says whether the set changed; they invalidate only when it did. */
    private static final java.util.Set<String> REPORTS_CHANGE = java.util.Set.of("addKnowledge", "removeKnowledge");

    @Override
    public boolean processClass(ClassNode node, ILaunchPluginService.ITransformerLoader transformerLoader) {
        if (!SHARING.equals(node.name)) {
            return false;
        }
        if (hasField(node, SNAPSHOT_FIELD)) {
            return false;
        }
        MethodNode get = findMethod(node, GET_KNOWLEDGE, GET_KNOWLEDGE_DESC);
        FieldNode knowledge = findField(node, KNOWLEDGE_FIELD);
        if (get == null || (get.access & Opcodes.ACC_STATIC) != 0 || knowledge == null
                || !KNOWLEDGE_DESC.equals(knowledge.desc) || (knowledge.access & Opcodes.ACC_STATIC) != 0) {
            LOGGER.warn("TeamProjectE shared knowledge has an unexpected shape; knowledge snapshot cache disabled");
            return false;
        }

        node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL, SNAPSHOT_FIELD, SNAPSHOT_DESC, null, null));

        for (MethodNode method : node.methods) {
            if ("<init>".equals(method.name)) {
                for (AbstractInsnNode ret : returns(method)) {
                    InsnList init = new InsnList();
                    init.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    init.add(new TypeInsnNode(Opcodes.NEW, SNAPSHOT));
                    init.add(new InsnNode(Opcodes.DUP));
                    init.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, SNAPSHOT, "<init>", "()V", false));
                    init.add(new FieldInsnNode(Opcodes.PUTFIELD, SHARING, SNAPSHOT_FIELD, SNAPSHOT_DESC));
                    method.instructions.insertBefore(ret, init);
                }
                method.maxStack += 3;
            } else if (method != get && (method.access & Opcodes.ACC_STATIC) == 0 && touchesKnowledge(method)
                    && REPORTS_CHANGE.contains(method.name) && "Z".equals(Type.getReturnType(method.desc).getDescriptor())) {
                // Stack before IRETURN: [changed]. DUP, then hand the copy to invalidateIf: no branch, so the
                // method's stack map frames stay valid.
                for (AbstractInsnNode ret : returns(method)) {
                    InsnList hook = new InsnList();
                    hook.add(new InsnNode(Opcodes.DUP));
                    hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    hook.add(new FieldInsnNode(Opcodes.GETFIELD, SHARING, SNAPSHOT_FIELD, SNAPSHOT_DESC));
                    hook.add(new InsnNode(Opcodes.SWAP));
                    hook.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, SNAPSHOT, "invalidateIf", "(Z)V", false));
                    method.instructions.insertBefore(ret, hook);
                }
                method.maxStack += 2;
            } else if (method != get && (method.access & Opcodes.ACC_STATIC) == 0 && touchesKnowledge(method)) {
                method.instructions.insert(invalidate());
                for (AbstractInsnNode ret : returns(method)) {
                    method.instructions.insertBefore(ret, invalidate());
                }
                method.maxStack += 1;
            }
        }

        get.instructions.clear();
        get.tryCatchBlocks.clear();
        if (get.localVariables != null) {
            get.localVariables.clear();
        }
        get.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        get.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, SHARING, SNAPSHOT_FIELD, SNAPSHOT_DESC));
        get.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        get.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, SHARING, KNOWLEDGE_FIELD, KNOWLEDGE_DESC));
        get.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, SNAPSHOT, "get",
                "(Ljava/util/Collection;)Ljava/util/Set;", false));
        get.instructions.add(new InsnNode(Opcodes.ARETURN));
        get.maxStack = 2;
        get.maxLocals = Math.max(get.maxLocals, 2);

        LOGGER.info("Enabled the knowledge snapshot cache for TeamProjectE shared knowledge");
        return true;
    }

    private static InsnList invalidate() {
        InsnList list = new InsnList();
        list.add(new VarInsnNode(Opcodes.ALOAD, 0));
        list.add(new FieldInsnNode(Opcodes.GETFIELD, SHARING, SNAPSHOT_FIELD, SNAPSHOT_DESC));
        list.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, SNAPSHOT, "invalidate", "()V", false));
        return list;
    }

    private static boolean touchesKnowledge(MethodNode method) {
        for (AbstractInsnNode insn : method.instructions) {
            if (insn instanceof FieldInsnNode field && SHARING.equals(field.owner)
                    && KNOWLEDGE_FIELD.equals(field.name)) {
                return true;
            }
        }
        return false;
    }

    private static List<AbstractInsnNode> returns(MethodNode method) {
        List<AbstractInsnNode> result = new ArrayList<>();
        for (AbstractInsnNode insn : method.instructions) {
            int op = insn.getOpcode();
            if (op >= Opcodes.IRETURN && op <= Opcodes.RETURN) {
                result.add(insn);
            }
        }
        return result;
    }

    private static boolean hasField(ClassNode node, String name) {
        return findField(node, name) != null;
    }

    private static FieldNode findField(ClassNode node, String name) {
        if (node.fields != null) {
            for (FieldNode field : node.fields) {
                if (field.name.equals(name)) {
                    return field;
                }
            }
        }
        return null;
    }

    private static MethodNode findMethod(ClassNode node, String name, String desc) {
        for (MethodNode method : node.methods) {
            if (method.name.equals(name) && method.desc.equals(desc)) {
                return method;
            }
        }
        return null;
    }
}
