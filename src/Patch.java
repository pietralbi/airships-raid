import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import jdk.internal.org.objectweb.asm.*;
import jdk.internal.org.objectweb.asm.tree.*;

/** Build-time only. The game runs on Java 8 and does not need ASM. */
public final class Patch implements Opcodes {
    private static final String GAME = "com/zarkonnen/airships/";
    private static final String RAID = "raid/Raid";
    private static final String WORLD = GAME + "CampaignWorld";
    private static final String SCREEN = GAME + "StrategicScreen";
    private static final String CITY = GAME + "City";
    private static final String ADAPTER = GAME + "TakeoverOptionsAdapter";
    private static final String METHOD = GAME + "TakeoverMethod";
    private static final String LIST = "Ljava/util/ArrayList;";
    private static final String JSON = "Lorg/json/JSONObject;";
    private static final String PAIR = "Lcom/zarkonnen/catengine/util/Utils$Pair;";
    private static final String PENDING = "Lraid/Raid;";
    private static final String CAMPAIGN = RAID + "$Campaign";
    private static final String INCOME = RAID + "$Income";
    private static final String[] FIELDS = {
        "uncontested", "attackerWon", "defenderWon", "intercept", "attackers", "defenders",
        "x", "y", "lostShips", "city", "claim", "victor"
    };
    private static final String[] TYPES = {
        "Z", "Z", "Z", "Z", LIST, LIST, "D", "D", LIST, type(CITY), PAIR, type(GAME + "Empire")
    };

    private static String type(String name) { return "L" + name + ";"; }
    private static VarInsnNode load(int slot) { return new VarInsnNode(ALOAD, slot); }
    private static FieldInsnNode field(String owner, String name, String desc) {
        return new FieldInsnNode(GETFIELD, owner, name, desc);
    }
    private static MethodInsnNode call(String name, String desc) {
        return new MethodInsnNode(INVOKESTATIC, RAID, name, desc, false);
    }
    private static InsnList code(AbstractInsnNode... nodes) {
        InsnList list = new InsnList();
        for (AbstractInsnNode node : nodes) list.add(node);
        return list;
    }
    private static MethodNode method(ClassNode cls, String name, String prefix) {
        List<MethodNode> matches = new ArrayList<>();
        for (MethodNode m : cls.methods) {
            if (m.name.equals(name) && m.desc.startsWith(prefix)) matches.add(m);
        }
        if (matches.size() != 1) throw new IllegalStateException(cls.name + "." + name);
        return matches.get(0);
    }
    private static AbstractInsnNode find(MethodNode m, String owner, String name) {
        AbstractInsnNode found = null;
        for (AbstractInsnNode node : m.instructions.toArray()) {
            if (node instanceof FieldInsnNode f && f.owner.equals(owner) && f.name.equals(name)
                    || node instanceof MethodInsnNode c && c.owner.equals(owner) && c.name.equals(name)) {
                if (found != null) throw new IllegalStateException("Ambiguous " + name);
                found = node;
            }
        }
        if (found == null) throw new IllegalStateException("Missing " + name);
        return found;
    }
    private static AbstractInsnNode next(AbstractInsnNode node) {
        do { node = node.getNext(); } while (node.getOpcode() < 0);
        return node;
    }
    private static AbstractInsnNode previous(AbstractInsnNode node) {
        do { node = node.getPrevious(); } while (node.getOpcode() < 0);
        return node;
    }
    private static void guard(MethodNode m, InsnList check, int result) {
        LabelNode vanilla = new LabelNode();
        check.add(new JumpInsnNode(IFEQ, vanilla));
        if (result == IRETURN) check.add(new InsnNode(ICONST_1));
        if (result == ARETURN) check.add(new InsnNode(ACONST_NULL));
        check.add(new InsnNode(result));
        check.add(vanilla);
        m.instructions.insert(check);
    }
    private static InsnList waiting() {
        return code(load(0), field(SCREEN, "w", type(WORLD)), call("waiting", "(" + type(WORLD) + ")Z"));
    }

    private static void campaign(ClassNode cls) {
        cls.interfaces.add(CAMPAIGN);
        cls.fields.add(new FieldNode(ACC_PRIVATE | ACC_TRANSIENT, "raidState", PENDING, null, null));
        MethodNode getter = new MethodNode(ACC_PUBLIC, "raidPending", "()" + PENDING, null, null);
        getter.instructions.add(code(load(0), field(WORLD, "raidState", PENDING), new InsnNode(ARETURN)));
        cls.methods.add(getter);
        MethodNode setter = new MethodNode(ACC_PUBLIC, "raidPending", "(" + PENDING + ")V", null, null);
        setter.instructions.add(code(load(0), load(1), new FieldInsnNode(PUTFIELD, WORLD, "raidState", PENDING),
                new InsnNode(RETURN)));
        cls.methods.add(setter);
        MethodNode tick = method(cls, "tick", "(I");
        LabelNode normal = new LabelNode();
        tick.instructions.insert(code(load(0), call("waiting", "(" + type(WORLD) + ")Z"),
                new JumpInsnNode(IFEQ, normal), new InsnNode(ICONST_0), new InsnNode(IRETURN), normal));

        MethodNode post = method(cls, "postCombat", "(Z)");
        AbstractInsnNode winner = find(post, GAME + "WorldMap", "conqueror");
        AbstractInsnNode branch = winner;
        for (int i = 0; i < 7; i++) branch = next(branch);
        if (branch.getOpcode() != IFNULL || !(previous(branch) instanceof VarInsnNode v) || v.var != 14) {
            throw new IllegalStateException("Unexpected winner branch");
        }
        LabelNode skipTransfer = ((JumpInsnNode) branch).label;
        LabelNode transfer = new LabelNode();
        LabelNode start = new LabelNode();
        int state = post.maxLocals;
        // On the second invocation, restore only the live locals. Never replay combat effects.
        InsnList resume = code(load(0), field(WORLD, "raidState", PENDING), new VarInsnNode(ASTORE, state),
                load(state), new JumpInsnNode(IFNULL, start), load(state), field(RAID, "resolving", "Z"),
                new JumpInsnNode(IFNE, transfer), new InsnNode(ACONST_NULL), new InsnNode(ARETURN), transfer);
        InsnList suspend = code(load(0));
        int slot = 1;
        for (int i = 0; i < FIELDS.length; i++) {
            Type t = Type.getType(TYPES[i]);
            resume.add(load(state));
            resume.add(field(RAID, FIELDS[i], TYPES[i]));
            resume.add(new VarInsnNode(t.getOpcode(ISTORE), slot));
            suspend.add(new VarInsnNode(t.getOpcode(ILOAD), slot));
            slot += t.getSize();
        }
        LabelNode conquer = new LabelNode();
        resume.add(code(load(state), field(RAID, "raiding", "Z"), new JumpInsnNode(IFNE, skipTransfer),
                new JumpInsnNode(GOTO, conquer), start));
        post.instructions.insert(resume);
        suspend.add(call("defer", "(" + type(WORLD) + String.join("", TYPES) + ")Z"));
        suspend.add(code(new JumpInsnNode(IFEQ, conquer), new InsnNode(ACONST_NULL), new InsnNode(ARETURN), conquer));
        post.instructions.insert(branch, suspend);
        // Suppress the normal conquest notification when no player outcome is shown.
        AbstractInsnNode message = find(post, GAME + "MapLocation$MessageType", "CONQUEST");
        AbstractInsnNode guard = message;
        while (guard.getOpcode() != IFNONNULL) guard = previous(guard);
        LabelNode afterNotice = ((JumpInsnNode) guard).label;
        LabelNode vanilla = new LabelNode();
        post.instructions.insert(guard, code(load(0), field(WORLD, "raidState", PENDING),
                new JumpInsnNode(IFNULL, vanilla), load(0), field(WORLD, "raidState", PENDING),
                field(RAID, "raiding", "Z"), new JumpInsnNode(IFNE, afterNotice), vanilla));
    }

    private static void city(ClassNode cls) {
        cls.interfaces.add(INCOME);
        MethodNode original = method(cls, "adjustedIncome", "(");
        MethodNode copy = new MethodNode(ACC_PUBLIC | ACC_STRICT, "raidIncome", original.desc, null, null);
        original.accept(copy);
        // Keep all native income modifiers except devastation and temporary takeover state.
        for (AbstractInsnNode node : copy.instructions.toArray()) {
            if (node instanceof FieldInsnNode f && f.owner.equals(CITY) && f.getOpcode() == GETFIELD
                    && List.of("economicDamage", "takeoverMethod", "takeoverNeeded").contains(f.name)) {
                copy.instructions.insertBefore(node, new InsnNode(POP));
                copy.instructions.set(node, new InsnNode(f.name.equals("takeoverMethod") ? ACONST_NULL : ICONST_0));
            }
        }
        cls.methods.add(copy);
    }

    private static void screen(ClassNode cls) {
        guard(method(cls, "modalUp", "()"), waiting(), IRETURN);
        for (String name : List.of("save", "saveAs", "emergencySave", "autosaveIfNeeded")) {
            guard(method(cls, name, "("), waiting(), RETURN);
        }
        MethodNode input = method(cls, "input", "(");
        guard(input, code(load(0), load(1), load(0), field(SCREEN, "takeoverScrollBar", type(GAME + "ScrollBar")),
                load(0), field(SCREEN, "cityDetailWidth", "I"),
                call("input", "(" + type(SCREEN) + "Lcom/zarkonnen/catengine/Input;" + type(GAME + "ScrollBar") + "I)Z")), RETURN);
        MethodNode render = method(cls, "render", "(");
        AbstractInsnNode menu = find(render, SCREEN, "renderCityMenu");
        while (!(menu instanceof FieldInsnNode f && f.name.equals("menuCity"))) menu = previous(menu);
        render.instructions.insertBefore(previous(menu), code(load(0), call("show", "(" + type(SCREEN) + ")Z"),
                new InsnNode(POP)));
        MethodNode panel = method(cls, "renderCityMenu", "(");
        AbstractInsnNode need = find(panel, CITY, "takeoverNeeded");
        AbstractInsnNode begin = previous(need);
        while (!(begin instanceof FieldInsnNode cities && cities.owner.equals(GAME + "Empire") && cities.name.equals("cities"))) {
            begin = previous(begin);
        }
        for (int i = 0; i < 3; i++) begin = previous(begin);
        LabelNode display = new LabelNode();
        panel.instructions.insert(next(need), display);
        panel.instructions.insertBefore(begin, code(load(0), load(5), call("panel", "(" + type(SCREEN)
                + type(CITY) + ")Z"), new JumpInsnNode(IFNE, display)));
        AbstractInsnNode available = find(panel, METHOD, "getAvailable");
        panel.instructions.insert(available, code(load(0), load(5), call("options", "(" + LIST
                + type(SCREEN) + type(CITY) + ")" + LIST)));
    }

    private static void adapter(ClassNode cls) {
        String prefix = "(" + type(METHOD);
        for (String name : List.of("getHeight", "draw")) {
            MethodNode m = method(cls, name, prefix);
            AbstractInsnNode previousOwner = find(m, CITY, "previousOwner");
            m.instructions.insertBefore(previousOwner, load(0));
            m.instructions.set(previousOwner, call("defender", "(" + type(CITY) + type(ADAPTER) + ")" + type(GAME + "Empire")));
        }
        MethodNode draw = method(cls, "draw", prefix);
        AbstractInsnNode title = find(draw, GAME + "Lang", "_t");
        draw.instructions.insertBefore(title, load(0));
        draw.instructions.set(title, call("heading", "(Ljava/lang/String;[Ljava/lang/Object;"
                + type(ADAPTER) + ")Ljava/lang/String;"));
    }

    private static void fleet(ClassNode cls) {
        cls.fields.add(new FieldNode(ACC_PUBLIC, "raidHolding", "Z", null, null));
        MethodNode read = method(cls, "<init>", "(" + JSON);
        read.instructions.insert(find(read, cls.name, "besiege"), code(load(0), load(1),
                new LdcInsnNode("raidHolding"), new InsnNode(ICONST_0),
                new MethodInsnNode(INVOKEVIRTUAL, "org/json/JSONObject", "optBoolean", "(Ljava/lang/String;Z)Z", false),
                new FieldInsnNode(PUTFIELD, cls.name, "raidHolding", "Z")));
        MethodNode write = method(cls, "toJSON", "(");
        AbstractInsnNode put = find(write, cls.name, "besiege");
        while (put.getOpcode() != INVOKEVIRTUAL) put = put.getNext();
        write.instructions.insert(put, code(
                new LdcInsnNode("raidHolding"), load(0), field(cls.name, "raidHolding", "Z"),
                new MethodInsnNode(INVOKEVIRTUAL, "org/json/JSONObject", "put", "(Ljava/lang/String;Z)" + JSON, false)));
        MethodNode travel = method(cls, "doTravelTo", "(");
        for (AbstractInsnNode node : travel.instructions.toArray()) {
            if (node instanceof FieldInsnNode f && f.getOpcode() == PUTFIELD && f.name.equals("location")) {
                travel.instructions.insert(node, code(load(0), new InsnNode(ICONST_0),
                        new FieldInsnNode(PUTFIELD, cls.name, "raidHolding", "Z")));
            }
        }
    }

    private static void cityCombat(ClassNode cls) {
        MethodNode combat = method(cls, "getCityCombat", "(");
        JumpInsnNode skip = (JumpInsnNode) find(combat, GAME + "Fleet", "besiege").getNext();
        combat.instructions.insert(skip, code(load(0), load(1), load(5),
                call("holding", "(" + type(cls.name) + type(GAME + "Empire") + type(GAME + "Fleet") + ")Z"),
                new JumpInsnNode(IFNE, skip.label)));
    }

    public static void main(String[] args) throws Exception {
        Path out = Path.of(args[0]);
        Files.createDirectories(out);
        for (String name : List.of("Fleet", "WorldMap", "CampaignWorld", "City", "StrategicScreen", "TakeoverOptionsAdapter",
                "TakeoverOptionsAdapter$1", "CampaignWorld$51")) {
            try (InputStream source = Patch.class.getResourceAsStream("/" + GAME + name + ".class")) {
                ClassReader reader = new ClassReader(source);
                ClassNode cls = new ClassNode();
                reader.accept(cls, ClassReader.SKIP_FRAMES);
                switch (name) {
                    case "Fleet" -> fleet(cls);
                    case "WorldMap" -> cityCombat(cls);
                    case "CampaignWorld" -> campaign(cls);
                    case "City" -> city(cls);
                    case "StrategicScreen" -> screen(cls);
                    case "TakeoverOptionsAdapter" -> adapter(cls);
                    case "TakeoverOptionsAdapter$1" -> {
                        // Bind the victory at button creation, so a stale click cannot resolve a later battle.
                        cls.fields.add(new FieldNode(ACC_PRIVATE | ACC_FINAL, "raidTicket", "I", null, null));
                        MethodNode init = method(cls, "<init>", "(");
                        AbstractInsnNode end = init.instructions.getLast();
                        while (end.getOpcode() != RETURN) end = previous(end);
                        init.instructions.insertBefore(end, code(load(0), load(1),
                                call("ticket", "(" + type(ADAPTER) + ")I"),
                                new FieldInsnNode(PUTFIELD, cls.name, "raidTicket", "I")));
                        MethodNode run = method(cls, "run", "()");
                        AbstractInsnNode send = find(run, WORLD, "giveCommand");
                        run.instructions.insertBefore(send, code(load(0), field(cls.name, "raidTicket", "I")));
                        run.instructions.set(send, call("send", "(" + type(WORLD) + JSON + "I)V"));
                    }
                    case "CampaignWorld$51" -> guard(method(cls, "run", "(" + JSON),
                            code(load(1), load(3), call("choose", "(" + JSON + type(WORLD) + ")Z")), ARETURN);
                }
                ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_FRAMES) {
                    @Override protected ClassLoader getClassLoader() {
                        return Patch.class.getClassLoader();
                    }
                };
                cls.accept(writer);
                Files.write(out.resolve(name), writer.toByteArray());
            }
        }
    }
}
