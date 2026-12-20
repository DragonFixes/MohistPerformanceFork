package com.mohistmc.asm;

import cpw.mods.modlauncher.serviceapi.ILaunchPluginService;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.Opcodes;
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

/**
 * Routes ProjectExpansion's Transmutation Interface item handler through
 * {@code com.mohistmc.optimizations.TransmutationInterfaceCache}, which caches slot reads and item EMC values.
 * See that class for why. The block entity gains the slot cache field and accessors, and, when {@code getMaxCount}
 * has the expected shape, an EMC value cache with its own accessors and the lookup in that method redirected
 * through it. The item handler
 * is checked for the exact members it needs and left untouched if any is missing, so a ProjectExpansion version
 * with a different shape runs unmodified rather than breaking. The cache checks at runtime that the block entity
 * was patched, so the two classes can be patched independently.
 */
public class TransmutationInterfaceImplementer implements Implementer {

    private static final Logger LOGGER = LogManager.getLogger("ForgeFastPaper");

    private static final String OUTER = "cool/furry/mc/forge/projectexpansion/block/entity/BlockEntityTransmutationInterface";
    private static final String INNER = OUTER + "$ItemHandler";
    private static final String CACHE = "com/mohistmc/optimizations/TransmutationInterfaceCache";
    private static final String HOLDER = CACHE + "$Holder";
    private static final String SOURCE = CACHE + "$Source";

    private static final String STACK = "Lnet/minecraft/world/item/ItemStack;";
    private static final String SLOTS = "L" + CACHE + "$Slots;";
    private static final String CACHE_FIELD = "tenet$slots";
    private static final String UNCACHED = "tenet$uncachedStackInSlot";

    private static final String EMC_HOLDER = CACHE + "$EmcHolder";
    private static final String EMC_VALUES = "L" + CACHE + "$EmcValues;";
    private static final String EMC_FIELD = "tenet$emcValues";
    private static final String MAX_COUNT = "getMaxCount";
    private static final String EMC_PROXY = "moze_intel/projecte/api/proxy/IEMCProxy";
    private static final String ITEM_INFO = "moze_intel/projecte/api/ItemInfo";
    private static final String EMC_VALUE_DESC = "(L" + ITEM_INFO + ";)J";
    private static final String BIG_INTEGER = "java/math/BigInteger";
    private static final String BIG_INTEGER_DIVIDE_DESC = "(Ljava/math/BigInteger;)Ljava/math/BigInteger;";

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
        if (node.interfaces.contains(HOLDER)) {
            return false;
        }

        node.interfaces.add(HOLDER);
        node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE, CACHE_FIELD, SLOTS, null, null));

        MethodNode getter = new MethodNode(Opcodes.ACC_PUBLIC, "tenet$getSlots", "()" + SLOTS, null, null);
        getter.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        getter.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, OUTER, CACHE_FIELD, SLOTS));
        getter.instructions.add(new InsnNode(Opcodes.ARETURN));
        getter.maxStack = 1;
        getter.maxLocals = 1;
        node.methods.add(getter);

        MethodNode setter = new MethodNode(Opcodes.ACC_PUBLIC, "tenet$setSlots", "(" + SLOTS + ")V", null, null);
        setter.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        setter.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        setter.instructions.add(new FieldInsnNode(Opcodes.PUTFIELD, OUTER, CACHE_FIELD, SLOTS));
        setter.instructions.add(new InsnNode(Opcodes.RETURN));
        setter.maxStack = 2;
        setter.maxLocals = 2;
        node.methods.add(setter);

        patchEmcLookup(node);
        patchCountQuotient(node);
        return true;
    }

    /**
     * Routes the {@code BigInteger.divide} in {@code getMaxCount} through
     * {@code TransmutationInterfaceCache#countQuotient}, which skips the division whenever the result is known to
     * exceed any int. Skipped unless the method makes exactly one such call and its result goes straight into
     * {@code BigInteger.min} and then {@code intValue}, the only use for which a saturated quotient is equivalent.
     */
    private static void patchCountQuotient(ClassNode node) {
        MethodNode maxCount = findMethod(node, MAX_COUNT, "(I)I");
        if (maxCount == null) {
            return;
        }
        MethodInsnNode divide = null;
        int divides = 0;
        for (AbstractInsnNode insn : maxCount.instructions) {
            if (insn instanceof MethodInsnNode call && BIG_INTEGER.equals(call.owner) && "divide".equals(call.name)) {
                divide = call;
                divides++;
            }
        }
        if (divides != 1 || !BIG_INTEGER_DIVIDE_DESC.equals(divide.desc)) {
            LOGGER.warn("ProjectExpansion Transmutation Interface has an unexpected getMaxCount; count division fast path disabled");
            return;
        }
        // The next two BigInteger calls after the division must be min(...) and intValue().
        String[] expected = {"min", "intValue"};
        int found = 0;
        for (AbstractInsnNode insn = divide.getNext(); insn != null && found < expected.length; insn = insn.getNext()) {
            if (insn instanceof MethodInsnNode call && BIG_INTEGER.equals(call.owner)
                    && call.getOpcode() == Opcodes.INVOKEVIRTUAL) {
                if (!expected[found].equals(call.name)) {
                    break;
                }
                found++;
            }
        }
        if (found != expected.length) {
            LOGGER.warn("ProjectExpansion Transmutation Interface has an unexpected getMaxCount; count division fast path disabled");
            return;
        }
        maxCount.instructions.set(divide, new MethodInsnNode(Opcodes.INVOKESTATIC, CACHE, "countQuotient",
                "(Ljava/math/BigInteger;Ljava/math/BigInteger;)Ljava/math/BigInteger;", false));
        LOGGER.info("Enabled the count division fast path for ProjectExpansion's Transmutation Interface");
    }

    /**
     * Routes the EMC lookup in {@code getMaxCount} through {@code TransmutationInterfaceCache#itemEmc} and adds the
     * members of {@code EmcHolder}. Skipped, leaving only the slot cache, unless {@code getMaxCount(I)I} makes
     * exactly one {@code IEMCProxy#getValue(ItemInfo)} call.
     */
    private static void patchEmcLookup(ClassNode node) {
        MethodNode maxCount = findMethod(node, MAX_COUNT, "(I)I");
        MethodInsnNode lookup = null;
        int lookups = 0;
        if (maxCount != null && (maxCount.access & Opcodes.ACC_STATIC) == 0) {
            for (AbstractInsnNode insn : maxCount.instructions) {
                if (insn instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKEINTERFACE
                        && EMC_PROXY.equals(call.owner) && "getValue".equals(call.name)
                        && EMC_VALUE_DESC.equals(call.desc)) {
                    lookup = call;
                    lookups++;
                }
            }
        }
        if (lookups != 1 || findMethod(node, "tenet$maxCount", "(I)I") != null) {
            LOGGER.warn("ProjectExpansion Transmutation Interface has an unexpected getMaxCount; EMC value cache disabled");
            return;
        }

        // Operand stack at the call is [proxy, info]; add the block entity and the knowledge index (local 1).
        InsnList args = new InsnList();
        args.add(new VarInsnNode(Opcodes.ALOAD, 0));
        args.add(new VarInsnNode(Opcodes.ILOAD, 1));
        maxCount.instructions.insertBefore(lookup, args);
        maxCount.instructions.set(lookup, new MethodInsnNode(Opcodes.INVOKESTATIC, CACHE, "itemEmc",
                "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;I)J", false));
        maxCount.maxStack += 2;

        node.interfaces.add(EMC_HOLDER);
        node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE, EMC_FIELD, EMC_VALUES, null, null));

        MethodNode getter = new MethodNode(Opcodes.ACC_PUBLIC, "tenet$getEmcValues", "()" + EMC_VALUES, null, null);
        getter.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        getter.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, OUTER, EMC_FIELD, EMC_VALUES));
        getter.instructions.add(new InsnNode(Opcodes.ARETURN));
        getter.maxStack = 1;
        getter.maxLocals = 1;
        node.methods.add(getter);

        MethodNode setter = new MethodNode(Opcodes.ACC_PUBLIC, "tenet$setEmcValues", "(" + EMC_VALUES + ")V", null, null);
        setter.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        setter.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        setter.instructions.add(new FieldInsnNode(Opcodes.PUTFIELD, OUTER, EMC_FIELD, EMC_VALUES));
        setter.instructions.add(new InsnNode(Opcodes.RETURN));
        setter.maxStack = 2;
        setter.maxLocals = 2;
        node.methods.add(setter);

        MethodNode live = new MethodNode(Opcodes.ACC_PUBLIC, "tenet$emcValue",
                "(Ljava/lang/Object;Ljava/lang/Object;)J", null, null);
        live.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        live.instructions.add(new TypeInsnNode(Opcodes.CHECKCAST, EMC_PROXY));
        live.instructions.add(new VarInsnNode(Opcodes.ALOAD, 2));
        live.instructions.add(new TypeInsnNode(Opcodes.CHECKCAST, ITEM_INFO));
        live.instructions.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, EMC_PROXY, "getValue", EMC_VALUE_DESC, true));
        live.instructions.add(new InsnNode(Opcodes.LRETURN));
        live.maxStack = 2;
        live.maxLocals = 3;
        node.methods.add(live);

        // getMaxCount is private to the block entity; invokespecial is valid for a private method of the same class.
        MethodNode count = new MethodNode(Opcodes.ACC_PUBLIC, "tenet$maxCount", "(I)I", null, null);
        count.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        count.instructions.add(new VarInsnNode(Opcodes.ILOAD, 1));
        count.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, OUTER, MAX_COUNT, "(I)I", false));
        count.instructions.add(new InsnNode(Opcodes.IRETURN));
        count.maxStack = 2;
        count.maxLocals = 2;
        node.methods.add(count);
        LOGGER.info("Enabled the EMC value cache for ProjectExpansion's Transmutation Interface");
    }

    private static boolean patchItemHandler(ClassNode node) {
        if (node.interfaces.contains(SOURCE)) {
            return false;
        }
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
                || (get.access & Opcodes.ACC_STATIC) != 0 || findMethod(node, UNCACHED, GET_DESC) != null) {
            LOGGER.warn("ProjectExpansion Transmutation Interface has an unexpected shape; slot cache disabled");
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

        // In both descriptors the slot is local 1 and the simulate flag is local 3.
        for (MethodNode transfer : new MethodNode[]{extract, insert}) {
            InsnList hook = new InsnList();
            hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
            hook.add(new FieldInsnNode(Opcodes.GETFIELD, INNER, outer.name, outer.desc));
            hook.add(new VarInsnNode(Opcodes.ILOAD, 1));
            hook.add(new VarInsnNode(Opcodes.ILOAD, 3));
            hook.add(new InsnNode(transfer == extract ? Opcodes.ICONST_1 : Opcodes.ICONST_0));
            hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, CACHE, "onTransfer", "(Ljava/lang/Object;IZZ)V", false));
            transfer.instructions.insert(hook);
            transfer.maxStack = Math.max(transfer.maxStack, 4);
        }
        LOGGER.info("Enabled the per-tick slot cache for ProjectExpansion's Transmutation Interface");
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
