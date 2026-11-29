package pl.obsifarm;

import net.minecraft.block.BarrelBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.NetherPortalBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Pętla farmy obsydianu:
 * /home farma → wejście w portal → (drugi wymiar) wyjście z portalu → rozbicie ramy → zebranie → /home farma …
 * Pełny ekwipunek → /home skrzynki → odłożenie do skrzynek → /home farma.
 */
public final class Bot {
    public enum State {
        IDLE("wyłączony"), HOME("teleport /home"), ENTER_PORTAL("wchodzę w portal"), ARRIVED("po drugiej stronie"),
        STEP_OUT("wychodzę z portalu"), MINE("kopię ramę"), COLLECT("zbieram obsydian"), DEPOSIT("odkładam do skrzynek");
        final String label;
        State(String l) { label = l; }
    }

    private enum HomeTarget { FARM, CHEST }

    private static final double REACH = 4.4;

    public State state = State.IDLE;
    public String lastMessage = "";
    private int ticks;
    private int retries;

    // teleport
    private HomeTarget homeTarget = HomeTarget.FARM;
    private Vec3d homeStartPos;
    private String homeStartDim;

    // portal / rama
    private String enterDim;
    private final List<BlockPos> frame = new ArrayList<>();
    public int frameTotal, frameMined;
    private Vec3d stepTarget;
    private Vec3d moveTarget;
    private int moveTicks;
    private Direction.Axis portalAxis;
    private int sideSign = 1;
    private int frameBottomY;
    private BlockPos breaking;
    private boolean breakStarted;
    private int breakTicks;
    private int obsidianBefore;

    // skrzynki
    private final Set<BlockPos> fullChests = new HashSet<>();
    private BlockPos chest;
    private int lastClickedSlot = -1, sameSlotClicks;

    // statystyki sesji
    public long sessionStart;
    public long sessionObsidian;

    // ------------------------------------------------------------------ sterowanie

    public boolean running() { return state != State.IDLE; }

    public void start(MinecraftClient mc) {
        if (mc.player == null) return;
        if (pickaxeSlot(mc) < 0) { msg(mc, Formatting.RED + "Potrzebny kilof (diamentowy/netherytowy) na pasku!"); return; }
        fullChests.clear();
        sessionStart = System.currentTimeMillis();
        sessionObsidian = 0;
        retries = 0;
        msg(mc, Formatting.GREEN + "Start farmy obsydianu.");
        goHome(mc, HomeTarget.FARM);
    }

    public void stop(MinecraftClient mc, String why) {
        release(mc);
        if (mc.interactionManager != null) mc.interactionManager.cancelBlockBreaking();
        if (state != State.IDLE && why != null) msg(mc, Formatting.YELLOW + "Stop: " + why);
        state = State.IDLE;
        breaking = null;
    }

    private void set(State s) { state = s; ticks = 0; }

    static void msg(MinecraftClient mc, String m) {
        if (mc.player != null) mc.player.sendMessage(Text.literal(Formatting.DARK_PURPLE + "[Obsi] " + Formatting.RESET + m), false);
        ObsiFarm.bot.lastMessage = Formatting.strip(m);
    }

    // ------------------------------------------------------------------ tick

    public void tick(MinecraftClient mc) {
        if (state == State.IDLE) return;
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.world == null) { stop(mc, "brak świata"); return; }
        if (p.isDead()) { stop(mc, "zginąłeś"); return; }
        if (p.getHealth() < ObsiFarm.cfg.minHealth) {
            release(mc);
            p.networkHandler.sendChatCommand(ObsiFarm.cfg.cmdFor(ObsiFarm.cfg.farmHome));
            stop(mc, "mało HP (" + (int) p.getHealth() + ") — wracam na home");
            return;
        }
        // gracz ma otwarte jakieś okno (czat, ekwipunek) — pauza, chyba że to nasza skrzynka
        if (mc.currentScreen != null && state != State.DEPOSIT) { release(mc); return; }

        // wpadł do lawy / płonie — natychmiast /home (nowy cykl)
        if ((p.isInLava() || (p.isOnFire() && state != State.HOME)) && state != State.HOME && state != State.DEPOSIT) {
            msg(mc, Formatting.RED + "Lawa/ogień! Natychmiast /home.");
            if (mc.interactionManager != null) mc.interactionManager.cancelBlockBreaking();
            breaking = null;
            goHome(mc, HomeTarget.FARM);
            return;
        }

        ticks++;
        switch (state) {
            case HOME -> tickHome(mc, p);
            case ENTER_PORTAL -> tickEnter(mc, p);
            case ARRIVED -> tickArrived(mc, p);
            case STEP_OUT -> tickStepOut(mc, p);
            case MINE -> tickMine(mc, p);
            case COLLECT -> tickCollect(mc, p);
            case DEPOSIT -> tickDeposit(mc, p);
            default -> {}
        }
    }

    // ------------------------------------------------------------------ home

    private void goHome(MinecraftClient mc, HomeTarget t) {
        release(mc);
        homeTarget = t;
        ClientPlayerEntity p = mc.player;
        homeStartPos = p.getEntityPos();
        homeStartDim = dim(mc);
        String name = t == HomeTarget.FARM ? ObsiFarm.cfg.farmHome : ObsiFarm.cfg.chestHome;
        p.networkHandler.sendChatCommand(ObsiFarm.cfg.cmdFor(name));
        set(State.HOME);
    }

    private void tickHome(MinecraftClient mc, ClientPlayerEntity p) {
        boolean moved = !dim(mc).equals(homeStartDim) || p.getEntityPos().distanceTo(homeStartPos) > 3;
        boolean alreadyThere = ticks > 60 && (homeTarget == HomeTarget.FARM ? !portals(mc, 5).isEmpty() : !chests(mc).isEmpty());
        if ((moved && ticks > 10) || alreadyThere) {
            retries = 0;
            if (homeTarget == HomeTarget.FARM) {
                enterDim = dim(mc);
                set(State.ENTER_PORTAL);
            } else {
                chest = null;
                set(State.DEPOSIT);
            }
            return;
        }
        if (ticks > ObsiFarm.cfg.teleportTimeoutSec * 20) {
            if (++retries > 3) { stop(mc, "/home nie działa (sprawdź nazwę: /obsi home <nazwa>)"); return; }
            goHome(mc, homeTarget);
        }
    }

    // ------------------------------------------------------------------ portal

    private void tickEnter(MinecraftClient mc, ClientPlayerEntity p) {
        if (!dim(mc).equals(enterDim)) {
            release(mc);
            set(State.ARRIVED);
            return;
        }
        List<BlockPos> ps = portals(mc, 7);
        if (ps.isEmpty()) {
            if (ticks > 40) { msg(mc, Formatting.RED + "Nie widzę portalu przy home — ponawiam /home."); goHome(mc, HomeTarget.FARM); }
            return;
        }
        boolean inside = isPortal(mc, p.getBlockPos()) || isPortal(mc, p.getBlockPos().up());
        if (inside) {
            release(mc); // stój w portalu, aż przeniesie (4 s w survivalu)
        } else {
            BlockPos t = ps.stream().min(Comparator.comparingDouble(b -> Vec3d.ofBottomCenter(b).squaredDistanceTo(p.getEntityPos()))).get();
            face(p, Vec3d.ofCenter(t), true);
            press(mc, true, false, p.horizontalCollision && p.isOnGround());
        }
        if (ticks > 30 * 20) {
            if (++retries > 3) { stop(mc, "nie mogę przejść przez portal"); return; }
            goHome(mc, HomeTarget.FARM);
        }
    }

    private void tickArrived(MinecraftClient mc, ClientPlayerEntity p) {
        if (ticks < 30) return; // doładowanie chunków
        List<BlockPos> ps = portals(mc, 5);
        if (ps.isEmpty()) {
            msg(mc, Formatting.RED + "Po drugiej stronie nie ma portalu — wracam.");
            goHome(mc, HomeTarget.FARM);
            return;
        }
        Set<BlockPos> portalSet = new HashSet<>(ps);
        Direction.Axis axis = mc.world.getBlockState(ps.get(0)).get(NetherPortalBlock.AXIS);
        frame.clear();
        Set<BlockPos> seen = new HashSet<>();
        for (BlockPos b : ps) {
            for (int d1 = -1; d1 <= 1; d1++) {
                for (int dy = -1; dy <= 1; dy++) {
                    if (d1 == 0 && dy == 0) continue;
                    if (!ObsiFarm.cfg.mineCorners && d1 != 0 && dy != 0) continue;
                    BlockPos q = axis == Direction.Axis.X ? b.add(d1, dy, 0) : b.add(0, dy, d1);
                    if (portalSet.contains(q) || !seen.add(q)) continue;
                    if (mc.world.getBlockState(q).isOf(Blocks.OBSIDIAN)) frame.add(q.toImmutable());
                }
            }
        }
        frameTotal = frame.size();
        portalAxis = axis;
        frameBottomY = frame.stream().mapToInt(BlockPos::getY).min().orElse(0);
        moveTarget = null;
        frameMined = 0;
        obsidianBefore = count(mc, Blocks.OBSIDIAN.asItem());

        // wyjdź z portalu prostopadle, na stronę z podłogą
        int minY = ps.stream().mapToInt(BlockPos::getY).min().getAsInt();
        double ca = ps.stream().filter(b -> b.getY() == minY).mapToDouble(b -> axis == Direction.Axis.X ? b.getX() + 0.5 : b.getZ() + 0.5).average().orElse(0);
        BlockPos any = ps.get(0);
        stepTarget = null;
        for (int sgn : new int[]{1, -1}) {
            Vec3d c = axis == Direction.Axis.X
                    ? new Vec3d(ca, minY, any.getZ() + 0.5 + sgn)
                    : new Vec3d(any.getX() + 0.5 + sgn, minY, ca);
            BlockPos feet = BlockPos.ofFloored(c);
            if (safeStand(mc, feet)) { stepTarget = c; sideSign = sgn; break; }
        }
        if (stepTarget == null) msg(mc, Formatting.YELLOW + "Brak bezpiecznego miejsca obok portalu — kopię ze środka.");
        set(stepTarget != null ? State.STEP_OUT : State.MINE);
    }

    private boolean safeStand(MinecraftClient mc, BlockPos feet) {
        BlockState below = mc.world.getBlockState(feet.down());
        boolean floor = below.isSolidBlock(mc.world, feet.down()) || below.isOf(Blocks.OBSIDIAN);
        boolean free = mc.world.getBlockState(feet).getCollisionShape(mc.world, feet).isEmpty()
                && mc.world.getBlockState(feet.up()).getCollisionShape(mc.world, feet.up()).isEmpty()
                && mc.world.getFluidState(feet).isEmpty() && mc.world.getFluidState(feet.up()).isEmpty();
        return floor && free;
    }

    private void tickStepOut(MinecraftClient mc, ClientPlayerEntity p) {
        double dx = stepTarget.x - p.getX(), dz = stepTarget.z - p.getZ();
        if (dx * dx + dz * dz < 0.09 || ticks > 80) {
            release(mc);
            set(State.MINE);
            return;
        }
        face(p, new Vec3d(stepTarget.x, p.getEyeY(), stepTarget.z), true);
        press(mc, true, ObsiFarm.cfg.sneakOnOtherSide, false);
    }

    // ------------------------------------------------------------------ kopanie

    private void tickMine(MinecraftClient mc, ClientPlayerEntity p) {
        press(mc, false, ObsiFarm.cfg.sneakOnOtherSide, false);
        if (breaking != null && !mc.world.getBlockState(breaking).isOf(Blocks.OBSIDIAN)) {
            frameMined++;
            breaking = null;
        }
        if (moveTarget != null) {
            // podejdź pod blok dolnego rzędu, żeby złapać to, co z niego wypadnie
            double dx = moveTarget.x - p.getX(), dz = moveTarget.z - p.getZ();
            if (dx * dx + dz * dz < 0.04 || ++moveTicks > 50) { moveTarget = null; release(mc); }
            else { face(p, new Vec3d(moveTarget.x, p.getEyeY(), moveTarget.z), true); press(mc, true, true, false); return; }
        }
        if (breaking == null) {
            Vec3d eye = p.getEyePos();
            // od góry do dołu: obsydian z wyższych rzędów spada na dolny rząd ramy, który kopiemy na końcu
            breaking = frame.stream()
                    .filter(b -> mc.world.getBlockState(b).isOf(Blocks.OBSIDIAN))
                    .filter(b -> Vec3d.ofCenter(b).distanceTo(eye) <= REACH + (b.getY() == frameBottomY ? 1.5 : 0))
                    .min(Comparator.comparingInt((BlockPos b) -> -b.getY())
                            .thenComparingDouble(b -> Vec3d.ofCenter(b).squaredDistanceTo(eye)))
                    .orElse(null);
            breakStarted = false;
            breakTicks = 0;
            if (breaking != null && breaking.getY() == frameBottomY && stepTarget != null) {
                Vec3d stand = portalAxis == Direction.Axis.X
                        ? new Vec3d(breaking.getX() + 0.5, breaking.getY() + 1, breaking.getZ() + 0.5 + sideSign)
                        : new Vec3d(breaking.getX() + 0.5 + sideSign, breaking.getY() + 1, breaking.getZ() + 0.5);
                double dx = stand.x - p.getX(), dz = stand.z - p.getZ();
                if (dx * dx + dz * dz > 0.04 && safeStand(mc, BlockPos.ofFloored(stand))) {
                    moveTarget = stand;
                    moveTicks = 0;
                    BlockPos keep = breaking;
                    breaking = null;
                    if (keep != null) return;
                }
            }
            if (breaking == null) {
                mc.interactionManager.cancelBlockBreaking();
                set(State.COLLECT);
                return;
            }
        }
        int slot = pickaxeSlot(mc);
        if (slot < 0) { stop(mc, "brak kilofa"); return; }
        if (p.getInventory().getSelectedSlot() != slot) p.getInventory().setSelectedSlot(slot);

        Vec3d c = Vec3d.ofCenter(breaking);
        face(p, c, false);
        Direction side = Direction.getFacing(p.getEyePos().x - c.x, p.getEyePos().y - c.y, p.getEyePos().z - c.z);
        if (!breakStarted) {
            mc.interactionManager.attackBlock(breaking, side);
            breakStarted = true;
        } else {
            mc.interactionManager.updateBlockBreakingProgress(breaking, side);
        }
        p.swingHand(Hand.MAIN_HAND);
        if (++breakTicks > 60 * 20) {
            msg(mc, Formatting.RED + "Nie mogę rozbić bloku " + breaking.toShortString() + " — pomijam.");
            frame.remove(breaking);
            breaking = null;
            mc.interactionManager.cancelBlockBreaking();
        }
    }

    // ------------------------------------------------------------------ zbieranie

    private void tickCollect(MinecraftClient mc, ClientPlayerEntity p) {
        ItemEntity target = null;
        double best = 1e9;
        for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof ItemEntity ie) || !isDeposit(ie.getStack())) continue;
            double dy = Math.abs(e.getY() - p.getY());
            double d = e.squaredDistanceTo(p);
            if (dy >= 2 || d >= 25 || d >= best) continue;
            // tylko przedmioty leżące na bezpiecznym podłożu (nie idź nad lawę / przepaść)
            BlockPos at = BlockPos.ofFloored(ie.getX(), p.getY(), ie.getZ());
            if (!safeStand(mc, at)) continue;
            best = d; target = ie;
        }
        boolean timeUp = ticks > ObsiFarm.cfg.collectSec * 20;
        if (target == null && ticks > 15 || timeUp) {
            release(mc);
            int now = count(mc, Blocks.OBSIDIAN.asItem());
            int gained = Math.max(0, now - obsidianBefore);
            sessionObsidian += gained;
            ObsiFarm.cfg.totalObsidian += gained;
            ObsiFarm.cfg.totalCycles++;
            ObsiFarm.cfg.save();
            if (inventoryFull(mc)) {
                if (ObsiFarm.cfg.chestHome == null || ObsiFarm.cfg.chestHome.isBlank()) { stop(mc, "pełny ekwipunek (brak home skrzynek)"); return; }
                msg(mc, "Pełny ekwipunek — idę do skrzynek.");
                goHome(mc, HomeTarget.CHEST);
            } else {
                goHome(mc, HomeTarget.FARM);
            }
            return;
        }
        if (target != null) {
            face(p, target.getEntityPos().add(0, 0.2, 0), true);
            press(mc, true, ObsiFarm.cfg.sneakOnOtherSide, false);
        } else {
            press(mc, false, ObsiFarm.cfg.sneakOnOtherSide, false);
        }
    }

    // ------------------------------------------------------------------ skrzynki

    private void tickDeposit(MinecraftClient mc, ClientPlayerEntity p) {
        if (mc.currentScreen instanceof HandledScreen<?> hs && hs.getScreenHandler() != p.playerScreenHandler) {
            release(mc);
            if (ticks % 2 != 0) return;
            ScreenHandler h = hs.getScreenHandler();
            Slot next = null;
            for (Slot s : h.slots) {
                if (s.inventory == p.getInventory() && isDeposit(s.getStack())) { next = s; break; }
            }
            if (next == null) {
                p.closeHandledScreen();
                msg(mc, Formatting.GREEN + "Odłożone. Wracam na farmę.");
                goHome(mc, HomeTarget.FARM);
                return;
            }
            if (next.id == lastClickedSlot) sameSlotClicks++; else { lastClickedSlot = next.id; sameSlotClicks = 0; }
            if (sameSlotClicks > 3) { // skrzynka pełna
                if (chest != null) fullChests.add(chest);
                chest = null;
                p.closeHandledScreen();
                ticks = 0;
                return;
            }
            mc.interactionManager.clickSlot(h.syncId, next.id, 0, SlotActionType.QUICK_MOVE, p);
            return;
        }
        if (!hasDeposit(mc)) { goHome(mc, HomeTarget.FARM); return; }

        if (chest == null) {
            chest = chests(mc).stream().filter(b -> !fullChests.contains(b)).findFirst().orElse(null);
            lastClickedSlot = -1;
            sameSlotClicks = 0;
            if (chest == null) {
                if (ticks < 60) return; // świat po teleporcie jeszcze się ładuje
                stop(mc, "wszystkie skrzynki pełne / brak skrzynek przy home");
                return;
            }
            ticks = 0;
        }
        Vec3d c = Vec3d.ofCenter(chest);
        if (c.distanceTo(p.getEyePos()) > REACH) {
            face(p, c, true);
            press(mc, true, false, p.horizontalCollision && p.isOnGround());
            if (ticks > 100) { fullChests.add(chest); chest = null; }
            return;
        }
        release(mc);
        face(p, c, false);
        if (ticks % 20 == 1) {
            Direction side = Direction.getFacing(p.getEyePos().x - c.x, p.getEyePos().y - c.y, p.getEyePos().z - c.z);
            mc.interactionManager.interactBlock(p, Hand.MAIN_HAND, new BlockHitResult(c, side, chest, false));
        }
        if (ticks > 80) { fullChests.add(chest); chest = null; } // nie chce się otworzyć
    }

    // ------------------------------------------------------------------ pomocnicze

    static String dim(MinecraftClient mc) {
        return mc.world == null ? "" : mc.world.getRegistryKey().getValue().toString();
    }

    private static boolean isPortal(MinecraftClient mc, BlockPos b) {
        return mc.world.getBlockState(b).isOf(Blocks.NETHER_PORTAL);
    }

    private static List<BlockPos> portals(MinecraftClient mc, int r) {
        List<BlockPos> out = new ArrayList<>();
        for (BlockPos b : BlockPos.iterateOutwards(mc.player.getBlockPos(), r, r, r)) {
            if (isPortal(mc, b)) out.add(b.toImmutable());
        }
        return out;
    }

    private static List<BlockPos> chests(MinecraftClient mc) {
        List<BlockPos> out = new ArrayList<>();
        for (BlockPos b : BlockPos.iterateOutwards(mc.player.getBlockPos(), 6, 3, 6)) {
            Block bl = mc.world.getBlockState(b).getBlock();
            if (bl instanceof ChestBlock || bl instanceof BarrelBlock) out.add(b.toImmutable());
        }
        return out;
    }

    private static int pickaxeSlot(MinecraftClient mc) {
        BlockState obs = Blocks.OBSIDIAN.getDefaultState();
        int best = -1;
        float bestSpeed = 0;
        for (int i = 0; i < 9; i++) {
            ItemStack s = mc.player.getInventory().getStack(i);
            if (!s.isEmpty() && s.isSuitableFor(obs)) {
                float sp = s.getMiningSpeedMultiplier(obs);
                if (sp > bestSpeed) { bestSpeed = sp; best = i; }
            }
        }
        return best;
    }

    static boolean isDeposit(ItemStack s) {
        if (s.isEmpty()) return false;
        return ObsiFarm.cfg.depositItems.contains(Registries.ITEM.getId(s.getItem()).toString());
    }

    private static boolean hasDeposit(MinecraftClient mc) {
        for (int i = 0; i < 36; i++) if (isDeposit(mc.player.getInventory().getStack(i))) return true;
        return false;
    }

    static int count(MinecraftClient mc, net.minecraft.item.Item item) {
        int n = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack s = mc.player.getInventory().getStack(i);
            if (s.isOf(item)) n += s.getCount();
        }
        return n;
    }

    static int freeSlots(MinecraftClient mc) {
        int n = 0;
        for (int i = 0; i < 36; i++) if (mc.player.getInventory().getStack(i).isEmpty()) n++;
        return n;
    }

    private static boolean inventoryFull(MinecraftClient mc) {
        int free = freeSlots(mc);
        if (free > ObsiFarm.cfg.depositWhenFreeSlots) return false;
        if (ObsiFarm.cfg.depositWhenFreeSlots > 0) return true;
        // 0 wolnych: pełny, jeśli w niepełnych stackach obsydianu zmieści się mniej niż jedna rama
        int room = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack s = mc.player.getInventory().getStack(i);
            if (s.isOf(Blocks.OBSIDIAN.asItem())) room += s.getMaxCount() - s.getCount();
        }
        return room < 14;
    }

    private static void face(ClientPlayerEntity p, Vec3d t, boolean flat) {
        Vec3d e = p.getEyePos();
        double dx = t.x - e.x, dy = t.y - e.y, dz = t.z - e.z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = flat ? 0f : (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        p.setYaw(yaw);
        p.setPitch(MathHelper.clamp(pitch, -90f, 90f));
        p.setHeadYaw(yaw);
    }

    private static void press(MinecraftClient mc, boolean forward, boolean sneak, boolean jump) {
        mc.options.forwardKey.setPressed(forward);
        mc.options.sneakKey.setPressed(sneak);
        mc.options.jumpKey.setPressed(jump);
    }

    static void release(MinecraftClient mc) {
        press(mc, false, false, false);
    }

    public String status(MinecraftClient mc) {
        String s = state.label;
        if (state == State.MINE) s += " " + frameMined + "/" + frameTotal;
        return s;
    }
}
