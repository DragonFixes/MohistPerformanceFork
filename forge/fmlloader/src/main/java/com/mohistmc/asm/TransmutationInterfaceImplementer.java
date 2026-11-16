package com.mohistmc.asm;

import cpw.mods.modlauncher.serviceapi.ILaunchPluginService;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Routes ProjectExpansion's Transmutation Interface item handler through
 * {@code com.mohistmc.optimizations.TransmutationInterfaceCache}, which caches slot reads for one tick.
 * See that class for why. Each class is checked for the exact members it needs and left untouched if any is
 * missing, so a ProjectExpansion version with a different shape runs unmodified rather than breaking. The cache
 * also checks at runtime that the block entity was patched, so the two classes can be patched independently.
 */
public class TransmutationInterfaceImplementer implements Implementer {

    private static final Logger LOGGER = LogManager.getLogger("Tenet");

    private static final String OUTER = "cool/furry/mc/forge/projectexpansion/block/entity/BlockEntityTransmutationInterface";
    private static final String INNER = OUTER + "$ItemHandler";
    private static final String CACHE = "com/mohistmc/optimizations/TransmutationInterfaceCache";
    private static final String HOLDER = CACHE + "$Holder";
    private static final String SOURCE = CACHE + "$Source";

    private static final String STACK = "Lnet/minecraft/world/item/ItemStack;";
    private static final String STACK_ARRAY = "[" + STACK;
    private static final String CACHE_FIELD = "tenet$slotCache";
    private static final String UNCACHED = "tenet$uncachedStackInSlot";

    private static final String TICK_DESC = "(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;"
            + "Lnet/minecraft/world/level/block/state/BlockState;L" + OUTER + ";)V";
    private static final String GET_DESC = "(I)" + STACK;
    private static final String EXTRACT_DESC = "(IIZ)" + STACK;
    private static final String INSERT_DESC = "(I" + STACK + "Z)" + STACK;

    @Override
    public boolean processClass(ClassNode node, ILaunchPluginService.ITransformerLoader transformerLoader) {
        if (OUTER.equals(node.name)) {
            return patchBlockEntity(node);
        }
        if (INNER.equals(node.name)) {
            return patchItemHandler(node);
        }
        return false;
    }

    private static boolean patchBlockEntity(ClassNode node) {
        MethodNode tick = findMethod(node, "tickServer", TICK_DESC);
        if (tick == null || (tick.access & Opcodes.ACC_STATIC) != 0 || node.interfaces.contains(HOLDER)) {
            LOGGER.warn("ProjectExpansion Transmutation Interface has an unexpected shape; slot cache disabled");
            return false;
        }

        node.interfaces.add(HOLDER);
        node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE, CACHE_FIELD, STACK_ARRAY, null, null));

        MethodNode getter = new MethodNode(Opcodes.ACC_PUBLIC, "tenet$getSlotCache", "()" + STACK_ARRAY, null, null);
        getter.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        getter.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, OUTER, CACHE_FIELD, STACK_ARRAY));
        getter.instructions.add(new InsnNode(Opcodes.ARETURN));
        getter.maxStack = 1;
        getter.maxLocals = 1;
        node.methods.add(getter);

        MethodNode setter = new MethodNode(Opcodes.ACC_PUBLIC, "tenet$setSlotCache", "(" + STACK_ARRAY + ")V", null, null);
        setter.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        setter.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        setter.instructions.add(new FieldInsnNode(Opcodes.PUTFIELD, OUTER, CACHE_FIELD, STACK_ARRAY));
        setter.instructions.add(new InsnNode(Opcodes.RETURN));
        setter.maxStack = 2;
        setter.maxLocals = 2;
        node.methods.add(setter);

        // The mod already drops its per-tick knowledge list at the start of tickServer; the slot cache shares that lifetime.
        InsnList clear = new InsnList();
        clear.add(new VarInsnNode(Opcodes.ALOAD, 0));
        clear.add(new InsnNode(Opcodes.ACONST_NULL));
        clear.add(new FieldInsnNode(Opcodes.PUTFIELD, OUTER, CACHE_FIELD, STACK_ARRAY));
        tick.instructions.insert(clear);
        tick.maxStack = Math.max(tick.maxStack, 2);

        LOGGER.info("Enabled the per-tick slot cache for ProjectExpansion's Transmutation Interface");
        return true;
    }

    private static boolean patchItemHandler(ClassNode node) {
        MethodNode get = findMethod(node, "getStackInSlot", GET_DESC);
        MethodNode extract = findMethod(node, "extractItem", EXTRACT_DESC);
        MethodNode insert = findMethod(node, "insertItem", INSERT_DESC);
        FieldNode outer = null;
        if (node.fields != null) {
            for (FieldNode field : node.fields) {
                if (("L" + OUTER + ";").equals(field.desc) && (field.access & Opcodes.ACC_STATIC) == 0) {
                    outer = field;
                    break;
                }
            }
        }
        if (get == null || extract == null || insert == null || outer == null
                || (get.access & Opcodes.ACC_STATIC) != 0 || node.interfaces.contains(SOURCE)
                || findMethod(node, UNCACHED, GET_DESC) != null) {
            return false;
        }

        node.interfaces.add(SOURCE);
        get.name = UNCACHED;
        get.access = (get.access & ~(Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED)) | Opcodes.ACC_PUBLIC;

        MethodNode cached = new MethodNode(Opcodes.ACC_PUBLIC, "getStackInSlot", GET_DESC, null, null);
        cached.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        cached.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, INNER, outer.name, outer.desc));
        cached.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        cached.instructions.add(new VarInsnNode(Opcodes.ILOAD, 1));
        cached.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, CACHE, "getStackInSlot",
                "(Ljava/lang/Object;Lnet/minecraftforge/items/IItemHandler;I)" + STACK, false));
        cached.instructions.add(new InsnNode(Opcodes.ARETURN));
        cached.maxStack = 3;
        cached.maxLocals = 2;
        node.methods.add(cached);

        // In both descriptors the simulate flag is local 3.
        for (MethodNode transfer : new MethodNode[]{extract, insert}) {
            InsnList hook = new InsnList();
            hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
            hook.add(new FieldInsnNode(Opcodes.GETFIELD, INNER, outer.name, outer.desc));
            hook.add(new VarInsnNode(Opcodes.ILOAD, 3));
            hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, CACHE, "onTransfer", "(Ljava/lang/Object;Z)V", false));
            transfer.instructions.insert(hook);
            transfer.maxStack = Math.max(transfer.maxStack, 2);
        }
        return true;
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
