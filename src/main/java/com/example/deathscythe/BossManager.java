package com.example.deathscythe;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.WeatherType;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Evoker;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.WitherSkeleton;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 世界 Boss：青冥墮仙 · 枯玄真君（第一階段版本）
 */
public class BossManager implements Listener {

    // ===== 數值設定（想調整就改這裡）=====
    static final double ARENA_RADIUS = 40.0;        // 戰場半徑（格）
    static final double HP_BASE = 2500;             // 基礎血量
    static final double HP_PER_PLAYER = 500;        // 召喚時戰場內每多一位玩家 +500
    static final double HP_MAX = 5000;              // 血量上限
    static final double PROJECTILE_RESIST = 0.5;    // 遠程彈射物抗性 50%

    static final double STAB_DAMAGE = 12.0;         // 御劍穿心
    static final double THUNDER_DAMAGE = 8.0;       // 天罡雷劫
    static final double SLASH_DAMAGE = 10.0;        // 疾風瞬殺
    static final double BOUNDARY_DAMAGE = 4.0;      // 跑出結界每秒受到的傷害

    // ---- 第二階段 ----
    static final int PILLAR_COUNT = 4;              // 枯骨靈劍柱數量
    static final double PILLAR_HP_BASE = 120;       // 每根劍柱血量（每多一位玩家 +40%）
    static final int PILLAR_TIME_TICKS = 600;       // 擊碎劍柱的時限：30 秒
    static final double PILLAR_SHIELD = 0.15;       // 劍柱存活時 Boss 受到的傷害比例（85% 減傷）
    static final double PILLAR_WAVE_DAMAGE = 2.0;   // 凋零波傷害（每 2 秒一次）
    static final double STAGGER_BONUS = 1.5;        // 劍柱全碎後 Boss 破防，受到 1.5 倍傷害
    static final int STAGGER_TICKS = 100;           // 破防持續 5 秒
    static final double SKULL_DAMAGE = 6.0;         // 魂刺追擊：凋零頭顱傷害
    static final double SKULL_HEAL = 40.0;          // 每顆命中替 Boss 回復的血量
    static final double STORM_DAMAGE = 1.5;         // 劍刃風暴：每 4 tick 一次的傷害
    // ---- 第三階段 ----
    static final double ULT_DAMAGE = 8.0;           // 九幽萬劍訣：護罩外每 0.5 秒的傷害（無視護甲）
    static final int ULT_INTERVAL_TICKS = 900;      // 大招間隔 45 秒
    static final int RAIN_COUNT = 50;               // 劍雨實體數量
    static final double SHIELD_RADIUS = 3.5;        // 仙光護罩半徑
    static final int MINION_MAX = 8;                // 墮落劍奴同時存在上限

    static final int INTRO_TICKS = 60;              // 登場後 3 秒內無敵
    static final int RITUAL_TICKS = 100;            // 獻祭儀式 5 秒

    static final double HITBOX_SCALE = 1.6;         // 判定框大小（喚魔者本體的 scale）
    static final float MODEL_SCALE = 1.6f;          // 模型大小
    static final double HOVER = 0.5;                // 模型懸浮高度
    static final float BOSS_YAW_OFFSET = 0f;        // 如果 Boss 的臉朝向反了，改成 180
    static final float BOSS_SWORD_SCALE = 4.2f;     // 手上長劍大小
    static final float WHEEL_SWORD_SCALE = 2.2f;    // 劍輪飛劍大小
    static final int WHEEL_COUNT = 12;              // 劍輪飛劍數量
    // =====================================

    private static final Particle.DustOptions WARN_DUST = new Particle.DustOptions(Color.fromRGB(80, 255, 220), 1.3f);
    private static final Particle.DustOptions THUNDER_WARN = new Particle.DustOptions(Color.fromRGB(170, 90, 255), 1.3f);
    private static final Particle.DustOptions THUNDER_DUST = new Particle.DustOptions(Color.fromRGB(120, 230, 255), 1.6f);
    private static final Particle.DustOptions SLASH_A = new Particle.DustOptions(Color.fromRGB(40, 150, 200), 2.0f);
    private static final Particle.DustOptions SLASH_B = new Particle.DustOptions(Color.fromRGB(245, 255, 255), 2.2f);
    private static final Particle.DustOptions SHIELD_DUST = new Particle.DustOptions(Color.fromRGB(110, 255, 225), 1.6f);
    private static final Particle.DustOptions BORDER_DUST = new Particle.DustOptions(Color.fromRGB(140, 60, 220), 1.5f);

    private final DeathScythePlugin plugin;
    private final NamespacedKey matKey;
    private final Set<Display> displays = new HashSet<>();
    private Fight fight;
    private boolean ritualActive = false;

    public BossManager(DeathScythePlugin plugin) {
        this.plugin = plugin;
        this.matKey = new NamespacedKey(plugin, "boss_material");
    }

    public void shutdown() {
        if (fight != null) fight.cleanup();
        for (Display d : new ArrayList<>(displays)) {
            if (d.isValid()) d.remove();
        }
        displays.clear();
    }

    // ---------- 掉落素材 ----------
    private Component line(String s, NamedTextColor c) {
        return Component.text(s, c).decoration(TextDecoration.ITALIC, false);
    }

    private ItemStack material(Material base, String model, String id, String name, NamedTextColor color,
                               List<Component> lore, int amount) {
        ItemStack item = new ItemStack(base, amount);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(name, color).decoration(TextDecoration.ITALIC, false));
        meta.lore(lore);
        meta.setItemModel(new NamespacedKey("deathscythe", model));
        meta.getPersistentDataContainer().set(matKey, PersistentDataType.STRING, id);
        item.setItemMeta(meta);
        return item;
    }

    public ItemStack boneItem(int amount) {
        return material(Material.BONE, "withered_bone", "bone", "墮仙之骨", NamedTextColor.DARK_PURPLE,
                List.of(line("枯玄真君遺落的仙骨，", NamedTextColor.GRAY),
                        line("殘留著凋零的死氣。", NamedTextColor.GRAY),
                        Component.empty(),
                        line("用於鍛造「亡魂收割者」", NamedTextColor.DARK_PURPLE)), amount);
    }

    public ItemStack soulItem(int amount) {
        return material(Material.AMETHYST_SHARD, "azure_soul", "soul", "青冥仙魄", NamedTextColor.AQUA,
                List.of(line("凝聚了仙劍意志的魂魄，", NamedTextColor.GRAY),
                        line("散發著幽幽青光。", NamedTextColor.GRAY),
                        Component.empty(),
                        line("用於鍛造「青霄仙劍」", NamedTextColor.AQUA)), amount);
    }

    // ---------- 指令 ----------
    public boolean handleCommand(CommandSender sender, String[] args) {
        if (args.length >= 2 && args[1].equalsIgnoreCase("summon")) {
            if (!(sender instanceof Player p)) {
                sender.sendMessage("只有玩家可以使用。");
                return true;
            }
            if (fight != null || ritualActive) {
                sender.sendMessage("目前已經有一場 Boss 戰了。");
                return true;
            }
            startFight(p.getLocation().clone());
            return true;
        }
        if (args.length >= 2 && args[1].equalsIgnoreCase("kill")) {
            if (fight == null) {
                sender.sendMessage("目前沒有進行中的 Boss 戰。");
            } else {
                fight.cleanup();
                sender.sendMessage("已移除 Boss。");
            }
            return true;
        }
        if (args.length >= 3 && args[1].equalsIgnoreCase("give") && sender instanceof Player p) {
            int amount = 1;
            if (args.length >= 4) {
                try {
                    amount = Math.max(1, Math.min(64, Integer.parseInt(args[3])));
                } catch (NumberFormatException ignored) {
                }
            }
            if (args[2].equalsIgnoreCase("bone")) p.getInventory().addItem(boneItem(amount));
            else if (args[2].equalsIgnoreCase("soul")) p.getInventory().addItem(soulItem(amount));
            else sender.sendMessage("用法：/deathscythe boss give <bone|soul> [數量]");
            return true;
        }
        sender.sendMessage("用法：/deathscythe boss <summon|kill|give>");
        return true;
    }

    // ---------- 祭壇 ----------
    private boolean isAltar(Block lode) {
        Block base = lode.getRelative(0, -1, 0);
        if (base.getType() != Material.CRYING_OBSIDIAN) return false;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                Material m = base.getRelative(dx, 0, dz).getType();
                boolean corner = dx != 0 && dz != 0;
                if (corner) {
                    if (m != Material.CRYING_OBSIDIAN) return false;
                } else if (m != Material.SMOOTH_BASALT && m != Material.DEEPSLATE_BRICKS) {
                    return false;
                }
            }
        }
        return true;
    }

    @EventHandler
    public void onAltarUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Block b = e.getClickedBlock();
        if (b == null || b.getType() != Material.LODESTONE) return;
        Player p = e.getPlayer();
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand.getType() != Material.NETHER_STAR) return;
        if (!isAltar(b)) return;

        e.setCancelled(true);
        if (fight != null || ritualActive) {
            p.sendMessage(Component.text("祭壇已被封印，目前戰場上已經有 Boss 了。", NamedTextColor.RED));
            return;
        }
        if (p.getGameMode() != GameMode.CREATIVE) hand.setAmount(hand.getAmount() - 1);
        startRitual(b.getLocation().add(0.5, 1.0, 0.5));
    }

    private void startRitual(Location altar) {
        ritualActive = true;
        World w = altar.getWorld();
        for (Player p : w.getPlayers()) {
            if (p.getLocation().distanceSquared(altar) <= 60 * 60) {
                p.sendMessage(Component.text("祭壇亮起了詭異的青光……天地間的氣息正在扭曲。", NamedTextColor.DARK_AQUA));
            }
        }
        w.playSound(altar, Sound.ENTITY_ENDER_DRAGON_GROWL, 2f, 0.6f);

        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (t >= RITUAL_TICKS) {
                    ritualActive = false;
                    startFight(altar.clone());
                    cancel();
                    return;
                }
                // 螺旋上升的魂火
                for (int i = 0; i < 3; i++) {
                    double a = t * 0.25 + i * Math.PI * 2 / 3;
                    double rad = 2.5 - t * 0.02;
                    Location l = altar.clone().add(Math.cos(a) * rad, t * 0.06, Math.sin(a) * rad);
                    w.spawnParticle(Particle.SOUL_FIRE_FLAME, l, 2, 0.05, 0.05, 0.05, 0.01);
                    w.spawnParticle(Particle.DUST, l, 1, 0, 0, 0, 0, WARN_DUST);
                }
                if (t % 20 == 0) {
                    ThreadLocalRandom r = ThreadLocalRandom.current();
                    Location l = altar.clone().add(r.nextDouble(-8, 8), 0, r.nextDouble(-8, 8));
                    w.strikeLightningEffect(l);
                }
                t++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void startFight(Location spot) {
        World w = spot.getWorld();
        int n = 0;
        for (Player p : w.getPlayers()) {
            GameMode gm = p.getGameMode();
            if ((gm == GameMode.SURVIVAL || gm == GameMode.ADVENTURE) && !p.isDead()) {
                double dx = p.getLocation().getX() - spot.getX();
                double dz = p.getLocation().getZ() - spot.getZ();
                if (Math.sqrt(dx * dx + dz * dz) <= ARENA_RADIUS) n++;
            }
        }
        double maxHp = Math.max(HP_BASE, Math.min(HP_MAX, HP_BASE + HP_PER_PLAYER * (n - 1)));
        fight = new Fight(spot, maxHp);
    }

    // ---------- 受傷處理 ----------
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBossDamage(EntityDamageEvent e) {
        Fight f = fight;
        if (f == null || f.ended) return;
        UUID id = e.getEntity().getUniqueId();
        boolean isBoss = id.equals(f.mob.getUniqueId());
        Pillar pillar = isBoss ? null : f.pillarOf(id);
        if (!isBoss && pillar == null) return;

        e.setCancelled(true); // 血量由我們自己計算，實體本身不會掉血
        if (isBoss && f.tick < INTRO_TICKS) return;
        if (!(e instanceof EntityDamageByEntityEvent ede)) return;

        Entity damager = ede.getDamager();
        Player src = null;
        boolean projectile = false;
        if (damager instanceof Player p) {
            src = p;
        } else if (damager instanceof Projectile pr) {
            projectile = true;
            if (pr.getShooter() instanceof Player p) src = p;
        }
        if (src == null) return;

        double dmg = e.getFinalDamage();
        if (isBoss) {
            if (projectile) dmg *= (1.0 - PROJECTILE_RESIST);
            dmg *= f.damageTakenMultiplier;
            f.hit(src, dmg);
        } else {
            f.hitPillar(pillar, dmg);
        }
    }

    @EventHandler
    public void onMinionDeath(EntityDeathEvent e) {
        Fight f = fight;
        if (f != null && f.minions.contains(e.getEntity().getUniqueId())) {
            e.getDrops().clear();
            e.setDroppedExp(0);
            f.minions.remove(e.getEntity().getUniqueId());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Fight f = fight;
        if (f != null) {
            f.affected.remove(e.getPlayer().getUniqueId());
            f.barViewers.remove(e.getPlayer().getUniqueId());
        }
    }

    // ---------- 共用工具 ----------
    private static double horiz(Location a, Location b) {
        double dx = a.getX() - b.getX();
        double dz = a.getZ() - b.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    private void ring(World w, Location c, double r, Particle.DustOptions d, int pts) {
        for (int i = 0; i < pts; i++) {
            double a = 2 * Math.PI * i / pts;
            w.spawnParticle(Particle.DUST, c.clone().add(Math.cos(a) * r, 0, Math.sin(a) * r), 1, 0, 0, 0, 0, d);
        }
    }

    private static class Homing {
        ItemDisplay d;
        Vector pos;
        Vector vel;
        Player target;
        int life;
        boolean dead;
    }

    private static class Pillar {
        Evoker mob;
        ItemDisplay disp;
        Location loc;
        double hp, maxHp;
        boolean dead;
    }

    private ItemStack modelItem(String model) {
        ItemStack it = new ItemStack(Material.PAPER);
        ItemMeta m = it.getItemMeta();
        m.setItemModel(new NamespacedKey("deathscythe", model));
        it.setItemMeta(m);
        return it;
    }

    private Transformation scaleOnly(float s) {
        return new Transformation(new Vector3f(0, 0, 0), new Quaternionf(), new Vector3f(s, s, s), new Quaternionf());
    }

    // 旋轉讓貼圖的劍尖指向 dir
    private Transformation orient(Vector dir, double roll, float scale) {
        Vector3f tip = new Vector3f(DeathScythePlugin.TIP_X, DeathScythePlugin.TIP_Y, 0).normalize();
        Vector3f to = new Vector3f((float) dir.getX(), (float) dir.getY(), (float) dir.getZ()).normalize();
        Quaternionf q = new Quaternionf().rotationTo(tip, to);
        Quaternionf rollQ = new Quaternionf().fromAxisAngleRad(to, (float) roll);
        rollQ.mul(q);
        return new Transformation(new Vector3f(0, 0, 0), rollQ, new Vector3f(scale, scale, scale), new Quaternionf());
    }

    private ItemDisplay spawnDisplay(Location l, ItemStack item, Transformation tr, int teleportDuration) {
        ItemDisplay d = l.getWorld().spawn(l, ItemDisplay.class, disp -> {
            disp.setItemStack(item);
            disp.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            disp.setBrightness(new Display.Brightness(15, 15));
            disp.setTeleportDuration(teleportDuration);
            disp.setViewRange(2.0f);
            disp.setPersistent(false);
            disp.setTransformation(tr);
        });
        displays.add(d);
        return d;
    }

    private void removeDisplay(ItemDisplay d) {
        if (d == null) return;
        displays.remove(d);
        if (d.isValid()) d.remove();
    }

    // ==================================================================
    //  戰鬥本體
    // ==================================================================
    private class Fight {
        final World world;
        final Location center;
        final Evoker mob;
        final double maxHp;
        double hp;
        final BossBar bar;
        ItemDisplay body, sword;
        final List<ItemDisplay> wheel = new ArrayList<>();
        final double[] wheelRoll = new double[WHEEL_COUNT];
        Location bossLoc;
        final double groundY;

        int tick = 0;
        int phase = 1;
        int skillCooldown = 90;
        int lastSkill = -1;
        int emptyTicks = 0;
        boolean casting = false;
        boolean ended = false;
        boolean dying = false;
        double damageTakenMultiplier = 1.0;
        double attackMultiplier = 1.0;

        // 第二、三階段狀態
        boolean pendingPillars = false;
        boolean pillarEventActive = false;
        int pillarTimer = 0;
        int stagger = 0;
        boolean stormActive = false;
        boolean ultActive = false;
        int ultTimer = ULT_INTERVAL_TICKS;
        final List<Pillar> pillars = new ArrayList<>();
        final Set<UUID> minions = new HashSet<>();

        final Map<UUID, Double> damage = new HashMap<>();
        final Set<UUID> affected = new HashSet<>();
        final Set<UUID> barViewers = new HashSet<>();
        final List<Chunk> ticketed = new ArrayList<>();
        BukkitRunnable loop;

        Fight(Location spot, double maxHp) {
            this.world = spot.getWorld();
            this.center = spot.clone();
            this.maxHp = maxHp;
            this.hp = maxHp;
            this.groundY = spot.getY();
            this.bossLoc = spot.clone();
            this.bossLoc.setYaw(0f);
            this.bossLoc.setPitch(0f);

            // 保持戰場區塊載入
            int cx = spot.getBlockX() >> 4;
            int cz = spot.getBlockZ() >> 4;
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    Chunk c = world.getChunkAt(cx + dx, cz + dz);
                    c.addPluginChunkTicket(plugin);
                    ticketed.add(c);
                }
            }

            // 隱形的判定本體
            this.mob = world.spawn(bossLoc, Evoker.class, m -> {
                m.setAI(false);
                m.setAware(false);
                m.setSilent(true);
                m.setInvisible(true);
                m.setGravity(false);
                m.setCollidable(false);
                m.setRemoveWhenFarAway(false);
                m.setPersistent(false);
                m.customName(Component.text("枯玄真君"));
                m.setCustomNameVisible(false);
                AttributeInstance sc = m.getAttribute(Attribute.SCALE);
                if (sc != null) sc.setBaseValue(HITBOX_SCALE);
            });

            // 模型
            body = spawnDisplay(bossLoc, modelItem("boss_body"), scaleOnly(MODEL_SCALE), 2);
            sword = spawnDisplay(bossLoc, modelItem("boss_sword"),
                    orient(new Vector(0, 0, 1), 0, BOSS_SWORD_SCALE), 2);
            for (int i = 0; i < WHEEL_COUNT; i++) {
                wheelRoll[i] = ThreadLocalRandom.current().nextDouble() * Math.PI * 2;
                String model = (i % 2 == 0) ? "immortal_sword" : "boss_bone_sword";
                wheel.add(spawnDisplay(bossLoc, modelItem(model),
                        orient(new Vector(0, 1, 0), wheelRoll[i], WHEEL_SWORD_SCALE), 2));
            }

            bar = BossBar.bossBar(barTitle(), 1f, BossBar.Color.PURPLE, BossBar.Overlay.NOTCHED_20);

            // 登場
            world.playSound(bossLoc, Sound.ENTITY_WITHER_SPAWN, 2f, 0.7f);
            world.playSound(bossLoc, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 2f, 0.8f);
            world.strikeLightningEffect(bossLoc);
            Title title = Title.title(
                    Component.text("枯玄真君", NamedTextColor.DARK_PURPLE, TextDecoration.BOLD),
                    Component.text("修仙千載，終入幽冥……這天道，不渡我，我便化身九幽！", NamedTextColor.GRAY),
                    Title.Times.times(Duration.ofMillis(500), Duration.ofSeconds(4), Duration.ofMillis(800)));
            for (Player p : participants()) p.showTitle(title);

            loop = new BukkitRunnable() {
                @Override
                public void run() {
                    tickFight();
                }
            };
            loop.runTaskTimer(plugin, 0L, 1L);
        }

        Component barTitle() {
            Component t = Component.text("青冥墮仙 · 枯玄真君", NamedTextColor.LIGHT_PURPLE, TextDecoration.BOLD)
                    .append(Component.text("  〔第" + phase + "階段〕", NamedTextColor.GRAY));
            if (attackMultiplier > 1.001) {
                t = t.append(Component.text("  攻擊 +" + Math.round((attackMultiplier - 1.0) * 100) + "%", NamedTextColor.RED));
            }
            return t;
        }

        List<Player> participants() {
            List<Player> list = new ArrayList<>();
            for (Player p : world.getPlayers()) {
                if (p.isDead()) continue;
                GameMode gm = p.getGameMode();
                if (gm != GameMode.SURVIVAL && gm != GameMode.ADVENTURE) continue;
                if (horiz(p.getLocation(), center) > ARENA_RADIUS) continue;
                list.add(p);
            }
            return list;
        }

        Vector facingVec() {
            double yaw = Math.toRadians(bossLoc.getYaw() - BOSS_YAW_OFFSET);
            return new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
        }

        void faceTarget(Player t) {
            double dx = t.getLocation().getX() - bossLoc.getX();
            double dz = t.getLocation().getZ() - bossLoc.getZ();
            bossLoc.setYaw((float) Math.toDegrees(Math.atan2(-dx, dz)) + BOSS_YAW_OFFSET);
        }

        // ---------- 每 tick ----------
        void tickFight() {
            if (ended) return;
            if (!mob.isValid()) {
                cleanup();
                return;
            }
            tick++;
            List<Player> ps = participants();
            updateAtmosphere();

            if (ps.isEmpty()) {
                emptyTicks++;
                if (emptyTicks > 300) {
                    Bukkit.broadcast(Component.text("【世界 Boss】枯玄真君吞噬了所有挑戰者，隱入幽冥……", NamedTextColor.DARK_PURPLE));
                    cleanup();
                    return;
                }
            } else {
                emptyTicks = 0;
            }

            Player target = nearest(ps);
            updatePhase();
            updateAttackBonus();
            if (pendingPillars && !casting) {
                pendingPillars = false;
                startPillars(ps);
            }
            if (pillarEventActive) tickPillars(ps);
            if (stagger > 0) {
                stagger--;
                if (stagger == 0) {
                    damageTakenMultiplier = 1.0;
                    casting = false;
                    skillCooldown = 40;
                }
            }
            if (!casting && target != null) moveBoss(target);
            else if (target != null) faceTarget(target);
            mob.teleport(bossLoc);
            updateModels();

            bar.progress((float) Math.max(0.0, Math.min(1.0, hp / maxHp)));
            bar.name(barTitle());

            if (tick % 20 == 0) boundaryDamage();
            if (tick % 10 == 0) boundaryParticles();

            if (tick > INTRO_TICKS && !casting && !ps.isEmpty()) {
                if (phase >= 3) {
                    ultTimer--;
                    if (ultTimer <= 0) {
                        startUltimate(ps);
                        return;
                    }
                }
                skillCooldown--;
                if (skillCooldown <= 0) startSkill(ps);
            }
        }

        Player nearest(List<Player> ps) {
            Player best = null;
            double bd = Double.MAX_VALUE;
            for (Player p : ps) {
                double d = p.getLocation().distanceSquared(bossLoc);
                if (d < bd) {
                    bd = d;
                    best = p;
                }
            }
            return best;
        }

        void updatePhase() {
            double ratio = hp / maxHp;
            int np = ratio > 0.65 ? 1 : (ratio > 0.30 ? 2 : 3);
            while (phase < np) {
                phase++;
                onPhaseStart(phase);
            }
        }

        void announce(String msg) {
            for (Player p : world.getPlayers()) {
                if (horiz(p.getLocation(), center) <= ARENA_RADIUS + 30) {
                    p.sendMessage(Component.text("【枯玄真君】" + msg, NamedTextColor.DARK_PURPLE));
                }
            }
        }

        void onPhaseStart(int ph) {
            world.playSound(bossLoc, Sound.ENTITY_WITHER_BREAK_BLOCK, 2f, 0.6f);
            world.spawnParticle(Particle.SOUL, bossLoc.clone().add(0, 2, 0), 80, 1.2, 1.5, 1.2, 0.08);
            body.setItemStack(modelItem("boss_body2")); // 面具碎裂
            if (ph == 2) {
                announce("面具碎裂了……墨劫墮天，萬劍蝕骨！");
                bar.color(BossBar.Color.RED);
                pendingPillars = true;
            } else {
                announce("仙魔寂滅！萬劍歸宗，此界當盡！");
                bar.color(BossBar.Color.WHITE);
                ultTimer = 300;
            }
        }

        // 死生流轉：第三階段每損失 5% 血量，攻擊力 +10%
        void updateAttackBonus() {
            if (phase < 3) return;
            double ratio = Math.max(0.0, hp / maxHp);
            int steps = (int) Math.floor((0.30 - ratio) / 0.05);
            attackMultiplier = 1.0 + 0.10 * Math.max(0, steps);
        }

        void moveBoss(Player target) {
            Vector to = target.getLocation().toVector().subtract(bossLoc.toVector()).setY(0);
            double d = to.length();
            Vector dir = d > 1.0E-4 ? to.clone().normalize() : new Vector(0, 0, 1);
            double desired = 7.0;
            double speedMul = phase >= 3 ? 1.3 : 1.0;
            if (d > desired + 1) {
                bossLoc.add(dir.clone().multiply(0.22 * speedMul));
            } else if (d < desired - 2) {
                bossLoc.subtract(dir.clone().multiply(0.15));
            } else {
                Vector perp = new Vector(-dir.getZ(), 0, dir.getX());
                bossLoc.add(perp.multiply(0.08));
            }
            // 不要離開戰場中心太遠
            double dc = horiz(bossLoc, center);
            if (dc > ARENA_RADIUS - 6) {
                Vector back = center.toVector().subtract(bossLoc.toVector()).setY(0).normalize();
                bossLoc.add(back.multiply(0.3));
            }
            bossLoc.setY(groundY);
            faceTarget(target);
        }

        // ---------- 模型跟隨 ----------
        void updateModels() {
            double bob = Math.sin(tick * 0.08) * 0.12;
            Vector f = facingVec();
            Vector up = new Vector(0, 1, 0);
            Vector right = f.clone().crossProduct(up).normalize();

            Location bl = bossLoc.clone().add(0, HOVER + 0.5 * MODEL_SCALE + bob, 0);
            bl.setYaw(bossLoc.getYaw());
            bl.setPitch(0f);
            body.teleport(bl);

            // 右手的幽冥劫仙劍
            Vector sdir = f.clone().multiply(0.85).add(new Vector(0, 0.35, 0)).normalize();
            Location sl = bossLoc.clone()
                    .add(right.clone().multiply(1.05))
                    .add(f.clone().multiply(0.5))
                    .add(0, HOVER + 1.25 + bob, 0)
                    .add(sdir.clone().multiply(1.1));
            sword.teleport(sl);
            if (tick % 2 == 0) sword.setTransformation(orient(sdir, 0, BOSS_SWORD_SCALE));

            // 背後的劍輪 / 第三階段的劍翼 / 劍刃風暴時的絞肉機
            Location core = bossLoc.clone().add(0, HOVER + 1.9 + bob, 0).subtract(f.clone().multiply(0.9));
            for (int i = 0; i < wheel.size(); i++) {
                ItemDisplay d = wheel.get(i);
                Location l;
                Vector dirOut;
                float sc = WHEEL_SWORD_SCALE;
                if (stormActive) {
                    double th = i * Math.PI * 2 / wheel.size() + tick * 0.45;
                    l = bossLoc.clone().add(Math.cos(th) * 4.0, HOVER + 1.3, Math.sin(th) * 4.0);
                    dirOut = new Vector(-Math.sin(th), 0, Math.cos(th));
                    sc = 3.0f;
                } else if (phase >= 3) {
                    double side = (i % 2 == 0) ? 1 : -1;
                    int k = i / 2;
                    double a = Math.toRadians(15 + k * 11) + Math.sin(tick * 0.1) * 0.22;
                    dirOut = right.clone().multiply(side * Math.cos(a)).add(up.clone().multiply(Math.sin(a)))
                            .subtract(f.clone().multiply(0.25)).normalize();
                    Location root = core.clone().add(right.clone().multiply(side * 0.5));
                    l = root.add(dirOut.clone().multiply(1.9 + k * 0.25));
                    sc = 3.0f;
                } else {
                    double th = i * Math.PI * 2 / wheel.size() + tick * 0.05;
                    dirOut = right.clone().multiply(Math.cos(th)).add(up.clone().multiply(Math.sin(th)));
                    l = core.clone().add(dirOut.clone().multiply(2.8));
                }
                d.teleport(l);
                if (tick % 2 == 0) d.setTransformation(orient(dirOut, wheelRoll[i], sc));
            }

            // 魂火雙眼與衣角煙霧
            if (tick % 4 == 0) {
                Location head = bossLoc.clone().add(0, HOVER + 2.7 + bob, 0).add(f.clone().multiply(0.45));
                world.spawnParticle(Particle.SOUL_FIRE_FLAME, head.clone().add(right.clone().multiply(0.15)), 1, 0.02, 0.02, 0.02, 0);
                world.spawnParticle(Particle.DUST, head.clone().add(right.clone().multiply(-0.15)), 1, 0.02, 0.02, 0.02, 0,
                        new Particle.DustOptions(Color.fromRGB(190, 80, 255), 1.0f));
                world.spawnParticle(Particle.LARGE_SMOKE, bossLoc.clone().add(0, HOVER + 0.3, 0), 2, 0.6, 0.1, 0.6, 0.01);
            }
        }

        // ---------- 氣氛（只影響戰場附近玩家）----------
        void updateAtmosphere() {
            for (Player p : Bukkit.getOnlinePlayers()) {
                boolean inRange = p.getWorld().equals(world) && horiz(p.getLocation(), center) <= ARENA_RADIUS + 30;
                UUID id = p.getUniqueId();
                if (inRange && !affected.contains(id)) {
                    affected.add(id);
                    p.setPlayerTime(18000, false);
                    p.setPlayerWeather(WeatherType.DOWNFALL);
                    p.showBossBar(bar);
                    barViewers.add(id);
                } else if (!inRange && affected.contains(id)) {
                    affected.remove(id);
                    p.resetPlayerTime();
                    p.resetPlayerWeather();
                    p.hideBossBar(bar);
                    barViewers.remove(id);
                }
            }
        }

        void boundaryDamage() {
            for (Player p : world.getPlayers()) {
                GameMode gm = p.getGameMode();
                if (gm != GameMode.SURVIVAL && gm != GameMode.ADVENTURE) continue;
                double d = horiz(p.getLocation(), center);
                if (d > ARENA_RADIUS && d <= ARENA_RADIUS + 25) {
                    p.damage(BOUNDARY_DAMAGE, mob);
                    Vector back = center.toVector().subtract(p.getLocation().toVector()).setY(0).normalize();
                    p.setVelocity(back.multiply(0.8).setY(0.3));
                    p.sendActionBar(Component.text("結界灼燒著你，快回到戰場！", NamedTextColor.RED));
                }
            }
        }

        void boundaryParticles() {
            for (Player p : world.getPlayers()) {
                double d = horiz(p.getLocation(), center);
                if (d < ARENA_RADIUS - 12 || d > ARENA_RADIUS + 25) continue;
                double a0 = Math.atan2(p.getLocation().getZ() - center.getZ(), p.getLocation().getX() - center.getX());
                for (double a = a0 - 0.4; a <= a0 + 0.4; a += 0.04) {
                    for (int h = 0; h < 3; h++) {
                        Location l = new Location(world, center.getX() + Math.cos(a) * ARENA_RADIUS,
                                p.getLocation().getY() + h * 1.5 - 0.5, center.getZ() + Math.sin(a) * ARENA_RADIUS);
                        world.spawnParticle(Particle.DUST, l, 1, 0, 0, 0, 0, BORDER_DUST);
                    }
                }
            }
        }

        // ---------- 受傷 ----------
        void hit(Player p, double dmg) {
            if (ended || dying) return;
            hp -= dmg;
            damage.merge(p.getUniqueId(), dmg, Double::sum);
            world.playSound(bossLoc, Sound.ENTITY_EVOKER_HURT, 0.8f, 0.6f);
            world.spawnParticle(Particle.SOUL, bossLoc.clone().add(0, HOVER + 1.8, 0), 2, 0.4, 0.5, 0.4, 0.02);
            if (hp <= 0) {
                dying = true;
                hp = 0;
                plugin.getServer().getScheduler().runTask(plugin, this::die);
            }
        }

        // ---------- 技能排程 ----------
        void startSkill(List<Player> ps) {
            ThreadLocalRandom r = ThreadLocalRandom.current();
            List<Integer> pool = new ArrayList<>(List.of(0, 1, 2));
            if (phase >= 2) {
                pool.add(3);
                pool.add(4);
            }
            if (phase >= 3 && minions.size() < MINION_MAX - 3) pool.add(5);
            int pick;
            int guard = 0;
            do {
                pick = pool.get(r.nextInt(pool.size()));
            } while (pick == lastSkill && guard++ < 10);
            lastSkill = pick;
            Player t = ps.get(r.nextInt(ps.size()));
            switch (pick) {
                case 0 -> skillStab(t);
                case 1 -> skillThunder(ps);
                case 2 -> skillDash(t);
                case 3 -> skillSkulls(ps);
                case 4 -> skillStorm();
                default -> skillServants(ps);
            }
        }

        void finishSkill() {
            casting = false;
            double mul = (phase == 1) ? 1.0 : (phase == 2 ? 0.8 : 0.65);
            skillCooldown = (int) ((50 + ThreadLocalRandom.current().nextInt(40)) * mul);
        }

        // ---------- 技能一：御劍穿心 ----------
        void skillStab(Player target) {
            casting = true;
            final Location lock = target.getLocation().clone();
            final List<ItemDisplay> blades = new ArrayList<>();
            ThreadLocalRandom r = ThreadLocalRandom.current();
            for (int i = 0; i < 6; i++) {
                ItemStack it = modelItem(i % 2 == 0 ? "immortal_sword" : "boss_bone_sword");
                blades.add(spawnDisplay(lock.clone().add(0, 4.0, 0), it,
                        orient(new Vector(0, -1, 0), r.nextDouble() * Math.PI * 2, 1.8f), 2));
            }
            world.playSound(lock, Sound.BLOCK_BEACON_ACTIVATE, 1f, 1.8f);
            world.playSound(bossLoc, Sound.ENTITY_EVOKER_PREPARE_ATTACK, 1.5f, 0.7f);

            new BukkitRunnable() {
                int t = 0;

                @Override
                public void run() {
                    if (ended) {
                        for (ItemDisplay d : blades) removeDisplay(d);
                        cancel();
                        return;
                    }
                    if (t < 20 && target.isOnline()) {
                        Location pl = target.getLocation();
                        lock.setX(pl.getX());
                        lock.setY(pl.getY());
                        lock.setZ(pl.getZ());
                    }
                    if (t < 44 && t % 2 == 0) ring(world, lock.clone().add(0, 0.1, 0), 2.2, WARN_DUST, 32);

                    double h;
                    double rad;
                    if (t < 40) {
                        h = 4.0 + Math.sin(t * 0.3) * 0.2;
                        rad = 1.3;
                    } else {
                        h = Math.max(0.2, 4.0 - (t - 39) * 1.0);
                        rad = Math.max(0.0, 1.3 - (t - 39) * 0.35);
                    }
                    for (int i = 0; i < blades.size(); i++) {
                        double a = i * Math.PI / 3 + (t < 40 ? t * 0.15 : 0);
                        blades.get(i).teleport(lock.clone().add(Math.cos(a) * rad, h, Math.sin(a) * rad));
                    }

                    if (t == 44) {
                        world.playSound(lock, Sound.ITEM_TRIDENT_HIT, 1.5f, 0.7f);
                        world.spawnParticle(Particle.END_ROD, lock.clone().add(0, 0.5, 0), 30, 0.8, 0.4, 0.8, 0.2);
                        world.spawnParticle(Particle.CRIT, lock.clone().add(0, 0.5, 0), 25, 0.8, 0.4, 0.8, 0.4);
                        for (Player p : participants()) {
                            if (horiz(p.getLocation(), lock) <= 2.2 && Math.abs(p.getLocation().getY() - lock.getY()) <= 3) {
                                p.damage(STAB_DAMAGE * attackMultiplier, mob);
                            }
                        }
                    }
                    if (t >= 52) {
                        for (ItemDisplay d : blades) removeDisplay(d);
                        finishSkill();
                        cancel();
                        return;
                    }
                    t++;
                }
            }.runTaskTimer(plugin, 0L, 1L);
        }

        // ---------- 技能二：天罡雷劫 ----------
        void skillThunder(List<Player> ps) {
            casting = true;
            ThreadLocalRandom r = ThreadLocalRandom.current();
            final List<Location> spots = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                Player p = ps.get(r.nextInt(ps.size()));
                spots.add(p.getLocation().clone().add(r.nextDouble(-1.5, 1.5), 0, r.nextDouble(-1.5, 1.5)));
            }
            world.playSound(bossLoc, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1.5f, 1.4f);

            new BukkitRunnable() {
                int t = 0;

                @Override
                public void run() {
                    if (ended) {
                        cancel();
                        return;
                    }
                    for (int i = 0; i < spots.size(); i++) {
                        int start = i * 6;
                        int strike = start + 30;
                        Location s = spots.get(i);
                        if (t >= start && t < strike && t % 2 == 0) {
                            ring(world, s.clone().add(0, 0.1, 0), 2.0, THUNDER_WARN, 28);
                        }
                        if (t == strike) thunderStrike(s);
                    }
                    if (t >= 4 * 6 + 30 + 12) {
                        finishSkill();
                        cancel();
                        return;
                    }
                    t++;
                }
            }.runTaskTimer(plugin, 0L, 1L);
        }

        void thunderStrike(Location s) {
            world.strikeLightningEffect(s);
            for (double y = 0; y <= 18; y += 0.5) {
                Location l = s.clone().add(0, y, 0);
                world.spawnParticle(Particle.DUST, l, 2, 0.12, 0, 0.12, 0, THUNDER_DUST);
                if (((int) (y * 2)) % 4 == 0) world.spawnParticle(Particle.END_ROD, l, 1, 0.05, 0, 0.05, 0);
            }
            for (Player p : participants()) {
                if (horiz(p.getLocation(), s) <= 2.3 && Math.abs(p.getLocation().getY() - s.getY()) <= 4) {
                    p.damage(THUNDER_DAMAGE * attackMultiplier, mob);
                    p.setVelocity(new Vector(0, 1.0, 0));
                    p.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, 100, 1));
                }
            }
        }

        // ---------- 技能三：疾風瞬殺 ----------
        void skillDash(Player target) {
            casting = true;
            Vector tdir = target.getLocation().getDirection().setY(0);
            if (tdir.lengthSquared() < 1.0E-6) tdir = new Vector(0, 0, 1);
            tdir.normalize();
            Location dest = target.getLocation().clone().subtract(tdir.multiply(2.2));

            world.spawnParticle(Particle.SOUL_FIRE_FLAME, bossLoc.clone().add(0, 1.5, 0), 40, 0.5, 1.0, 0.5, 0.05);
            bossLoc.setX(dest.getX());
            bossLoc.setZ(dest.getZ());
            bossLoc.setY(groundY);
            faceTarget(target);
            mob.teleport(bossLoc);
            world.playSound(bossLoc, Sound.ENTITY_ENDERMAN_TELEPORT, 1.5f, 0.6f);
            world.spawnParticle(Particle.SOUL_FIRE_FLAME, bossLoc.clone().add(0, 1.5, 0), 40, 0.5, 1.0, 0.5, 0.05);

            new BukkitRunnable() {
                int t = 0;

                @Override
                public void run() {
                    if (ended) {
                        cancel();
                        return;
                    }
                    if (target.isOnline()) faceTarget(target);
                    if (t < 10 && t % 2 == 0) slashArc(1.5, 5.5, 0.6f, true);
                    if (t == 10) slashStrike();
                    if (t >= 22) {
                        finishSkill();
                        cancel();
                        return;
                    }
                    t++;
                }
            }.runTaskTimer(plugin, 0L, 1L);
        }

        // 面前半圓弧光；preview = true 時只畫外緣細線
        void slashArc(double rIn, double rOut, float size, boolean preview) {
            Vector f = facingVec();
            Location base = bossLoc.clone().add(0, 1.2, 0);
            for (int a = -90; a <= 90; a += 6) {
                Vector d = f.clone().rotateAroundY(Math.toRadians(a));
                Location outer = base.clone().add(d.clone().multiply(rOut));
                world.spawnParticle(Particle.DUST, outer, 1, 0, 0, 0, 0, preview ? WARN_DUST : SLASH_B);
                if (!preview) {
                    world.spawnParticle(Particle.DUST, base.clone().add(d.clone().multiply((rIn + rOut) / 2)), 1, 0, 0, 0, 0, SLASH_A);
                    world.spawnParticle(Particle.DUST, base.clone().add(d.clone().multiply(rIn)), 1, 0, 0, 0, 0, SLASH_A);
                }
            }
        }

        void slashStrike() {
            slashArc(1.5, 5.5, 2.0f, false);
            Vector f = facingVec();
            world.playSound(bossLoc, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 2f, 0.5f);
            world.playSound(bossLoc, Sound.ENTITY_WITHER_SHOOT, 1.2f, 1.4f);
            for (int a = -60; a <= 60; a += 30) {
                Vector d = f.clone().rotateAroundY(Math.toRadians(a)).multiply(3.5);
                world.spawnParticle(Particle.SWEEP_ATTACK, bossLoc.clone().add(0, 1.2, 0).add(d), 1, 0, 0, 0, 0);
            }
            for (Player p : participants()) {
                Vector to = p.getLocation().toVector().subtract(bossLoc.toVector()).setY(0);
                double dist = to.length();
                if (dist > 5.5) continue;
                if (dist > 0.5 && to.clone().normalize().dot(f) < 0) continue;
                p.damage(SLASH_DAMAGE * attackMultiplier, mob);
                Vector away = dist > 0.1 ? to.normalize() : f.clone();
                p.setVelocity(away.multiply(1.5).setY(0.45));
            }
        }

        // ---------- 工具 ----------
        double safeY(double x, double z, double fallback) {
            int bx = (int) Math.floor(x);
            int bz = (int) Math.floor(z);
            for (int y = (int) fallback + 6; y >= (int) fallback - 12; y--) {
                if (!world.getBlockAt(bx, y, bz).isPassable() && world.getBlockAt(bx, y + 1, bz).isPassable()) {
                    return y + 1.0;
                }
            }
            return fallback;
        }

        void heal(double amount) {
            if (ended || dying) return;
            hp = Math.min(maxHp, hp + amount);
        }

        Pillar pillarOf(UUID id) {
            for (Pillar p : pillars) {
                if (!p.dead && p.mob != null && p.mob.getUniqueId().equals(id)) return p;
            }
            return null;
        }

        // ---------- 第二階段：凋零劍陣 · 聚魂 ----------
        void startPillars(List<Player> ps) {
            casting = true;
            pillarEventActive = true;
            pillarTimer = PILLAR_TIME_TICKS;
            damageTakenMultiplier = PILLAR_SHIELD;

            bossLoc.setX(center.getX());
            bossLoc.setZ(center.getZ());
            bossLoc.setY(groundY);
            world.playSound(bossLoc, Sound.ENTITY_WITHER_SPAWN, 2f, 0.5f);
            world.strikeLightningEffect(bossLoc);

            int n = Math.max(1, ps.size());
            double hpEach = PILLAR_HP_BASE * (1.0 + 0.4 * (n - 1));
            for (int i = 0; i < PILLAR_COUNT; i++) {
                double a = Math.PI / 4 + i * Math.PI * 2 / PILLAR_COUNT;
                double x = center.getX() + Math.cos(a) * 20;
                double z = center.getZ() + Math.sin(a) * 20;
                Location l = new Location(world, x, safeY(x, z, groundY), z);
                Pillar p = new Pillar();
                p.loc = l;
                p.hp = hpEach;
                p.maxHp = hpEach;
                p.mob = world.spawn(l, Evoker.class, m -> {
                    m.setAI(false);
                    m.setAware(false);
                    m.setSilent(true);
                    m.setInvisible(true);
                    m.setGravity(false);
                    m.setCollidable(false);
                    m.setRemoveWhenFarAway(false);
                    m.setPersistent(false);
                    m.customName(Component.text("枯骨靈劍柱"));
                    m.setCustomNameVisible(false);
                    AttributeInstance sc = m.getAttribute(Attribute.SCALE);
                    if (sc != null) sc.setBaseValue(1.5);
                });
                p.disp = spawnDisplay(l.clone().add(0, 2.6, 0), modelItem("boss_bone_sword"),
                        orient(new Vector(0, 1, 0), 0.0, 7.0f), 2);
                pillars.add(p);
                world.spawnParticle(Particle.SOUL_FIRE_FLAME, l.clone().add(0, 1, 0), 40, 0.5, 1.5, 0.5, 0.05);
            }
            Title t = Title.title(Component.text("凋零劍陣 · 聚魂", NamedTextColor.DARK_PURPLE, TextDecoration.BOLD),
                    Component.text("30 秒內擊碎 4 根枯骨靈劍柱！", NamedTextColor.RED),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofMillis(500)));
            for (Player p : ps) p.showTitle(t);
            announce("四根劍柱已立，擊不碎它們，你們誰也活不過今夜！");
        }

        void tickPillars(List<Player> ps) {
            pillarTimer--;
            int alive = 0;
            for (Pillar p : pillars) {
                if (p.dead) continue;
                alive++;
                world.spawnParticle(Particle.SOUL_FIRE_FLAME, p.loc.clone().add(0, 0.5 + (tick % 20) * 0.2, 0), 1, 0.2, 0, 0.2, 0.01);
                if (tick % 6 == 0) {
                    // 劍柱與 Boss 之間的魂力連線
                    Location from = p.loc.clone().add(0, 4.2, 0);
                    Location to = bossLoc.clone().add(0, HOVER + 1.8, 0);
                    Vector dv = to.toVector().subtract(from.toVector());
                    double len = dv.length();
                    dv.normalize();
                    for (double d = 0; d < len; d += 1.5) {
                        Location l = from.clone().add(dv.clone().multiply(d));
                        world.spawnParticle(Particle.DUST, l, 1, 0, 0, 0, 0, THUNDER_WARN);
                    }
                }
            }

            if (tick % 40 == 0) witherWave(ps);
            if (tick % 10 == 0) {
                int sec = Math.max(0, pillarTimer / 20);
                Component bar2 = Component.text("劍柱剩餘 " + alive + "/" + PILLAR_COUNT + "　剩餘時間 " + sec + " 秒", NamedTextColor.RED);
                for (Player p : ps) p.sendActionBar(bar2);
            }

            if (alive == 0) {
                pillarsBroken();
            } else if (pillarTimer <= 0) {
                startWipe();
            }
        }

        void witherWave(List<Player> ps) {
            world.playSound(bossLoc, Sound.ENTITY_WITHER_AMBIENT, 2f, 0.6f);
            for (double rr : new double[]{4, 9, 14, 19}) {
                ring(world, bossLoc.clone().add(0, 0.2, 0), rr, THUNDER_WARN, (int) (rr * 6));
            }
            for (Player p : ps) {
                p.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, 60, 0));
                p.damage(PILLAR_WAVE_DAMAGE * attackMultiplier, mob);
            }
        }

        void hitPillar(Pillar p, double dmg) {
            if (p.dead || ended) return;
            p.hp -= dmg;
            world.playSound(p.loc, Sound.BLOCK_BONE_BLOCK_BREAK, 1f, 0.7f);
            world.spawnParticle(Particle.CRIT, p.loc.clone().add(0, 2, 0), 6, 0.3, 0.8, 0.3, 0.2);
            if (p.hp <= 0) {
                p.dead = true;
                world.playSound(p.loc, Sound.ENTITY_GENERIC_EXPLODE, 1.5f, 0.8f);
                world.spawnParticle(Particle.SOUL, p.loc.clone().add(0, 2, 0), 60, 0.6, 1.5, 0.6, 0.1);
                world.spawnParticle(Particle.END_ROD, p.loc.clone().add(0, 2, 0), 40, 0.6, 1.5, 0.6, 0.2);
                if (p.mob != null && p.mob.isValid()) p.mob.remove();
                removeDisplay(p.disp);
            }
        }

        void clearPillars() {
            for (Pillar p : pillars) {
                p.dead = true;
                if (p.mob != null && p.mob.isValid()) p.mob.remove();
                removeDisplay(p.disp);
            }
            pillars.clear();
        }

        void pillarsBroken() {
            pillarEventActive = false;
            clearPillars();
            damageTakenMultiplier = STAGGER_BONUS;
            stagger = STAGGER_TICKS;
            announce("劍陣……破了？！");
            world.playSound(bossLoc, Sound.ENTITY_WITHER_HURT, 2f, 0.5f);
            world.spawnParticle(Particle.CRIT, bossLoc.clone().add(0, 2, 0), 80, 1.0, 1.5, 1.0, 0.4);
            Title t = Title.title(Component.text("破陣！", NamedTextColor.GOLD, TextDecoration.BOLD),
                    Component.text("枯玄真君陷入虛弱，全力攻擊！", NamedTextColor.YELLOW),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(400)));
            for (Player p : participants()) p.showTitle(t);
        }

        // 劍柱沒有在時限內擊碎：全場秒殺
        void startWipe() {
            pillarEventActive = false;
            announce("九幽寂滅——無處可逃！");
            Title t = Title.title(Component.text("九幽寂滅", NamedTextColor.DARK_RED, TextDecoration.BOLD),
                    Component.text("無處可逃……", NamedTextColor.GRAY),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(300)));
            for (Player p : participants()) p.showTitle(t);
            world.playSound(bossLoc, Sound.ENTITY_ENDER_DRAGON_GROWL, 2.5f, 0.5f);

            new BukkitRunnable() {
                int t = 0;

                @Override
                public void run() {
                    if (ended) {
                        cancel();
                        return;
                    }
                    double rr = Math.max(0.5, 25 - t * 0.4);
                    ring(world, bossLoc.clone().add(0, 0.3, 0), rr, THUNDER_WARN, (int) (rr * 6) + 12);
                    if (t == 60) {
                        DamageSource src = DamageSource.builder(DamageType.GENERIC_KILL)
                                .withCausingEntity(mob).withDirectEntity(mob).build();
                        world.strikeLightningEffect(bossLoc);
                        for (Player p : participants()) p.damage(9999.0, src);
                        clearPillars();
                        damageTakenMultiplier = 1.0;
                        casting = false;
                        skillCooldown = 100;
                        cancel();
                        return;
                    }
                    t++;
                }
            }.runTaskTimer(plugin, 0L, 1L);
        }

        // ---------- 第二階段：魂刺追擊 ----------
        void skillSkulls(List<Player> ps) {
            casting = true;
            ThreadLocalRandom r = ThreadLocalRandom.current();
            int n = Math.min(10, 4 + ps.size());
            final List<Homing> list = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                Homing h = new Homing();
                h.pos = bossLoc.toVector().add(new Vector(r.nextDouble(-1.5, 1.5), HOVER + 2.5 + r.nextDouble(0, 1.5), r.nextDouble(-1.5, 1.5)));
                h.vel = new Vector(r.nextDouble(-0.2, 0.2), 0.25, r.nextDouble(-0.2, 0.2));
                h.target = ps.get(r.nextInt(ps.size()));
                h.life = 200;
                Location l = new Location(world, h.pos.getX(), h.pos.getY(), h.pos.getZ());
                h.d = spawnDisplay(l, new ItemStack(Material.WITHER_SKELETON_SKULL), scaleOnly(1.4f), 1);
                list.add(h);
            }
            world.playSound(bossLoc, Sound.ENTITY_WITHER_SHOOT, 2f, 0.6f);

            new BukkitRunnable() {
                int t = 0;

                @Override
                public void run() {
                    if (ended) {
                        for (Homing h : list) removeDisplay(h.d);
                        cancel();
                        return;
                    }
                    int alive = 0;
                    for (Homing h : list) {
                        if (h.dead) continue;
                        alive++;
                        h.life--;
                        if (!h.target.isOnline() || h.target.isDead()) {
                            List<Player> cur = participants();
                            if (cur.isEmpty()) h.life = 0;
                            else h.target = cur.get(ThreadLocalRandom.current().nextInt(cur.size()));
                        }
                        Location tl = h.target.getLocation().add(0, 1.0, 0);
                        Vector want = tl.toVector().subtract(h.pos);
                        double dist = want.length();
                        if (t < 20) {
                            h.vel.multiply(0.95);
                        } else {
                            want.normalize();
                            h.vel.multiply(0.88).add(want.multiply(0.11));
                            double sp = h.vel.length();
                            if (sp > 0.6) h.vel.multiply(0.6 / sp);
                        }
                        h.pos.add(h.vel);
                        Location nl = new Location(world, h.pos.getX(), h.pos.getY(), h.pos.getZ());
                        h.d.teleport(nl);
                        if (t % 2 == 0) world.spawnParticle(Particle.SOUL, nl, 1, 0.1, 0.1, 0.1, 0.01);

                        if (t >= 20 && dist < 1.2) {
                            h.target.damage(SKULL_DAMAGE * attackMultiplier, mob);
                            heal(SKULL_HEAL);
                            world.playSound(nl, Sound.ENTITY_WITHER_HURT, 0.8f, 1.5f);
                            world.spawnParticle(Particle.SOUL, nl, 12, 0.3, 0.3, 0.3, 0.05);
                            world.spawnParticle(Particle.SOUL, bossLoc.clone().add(0, HOVER + 2, 0), 6, 0.4, 0.6, 0.4, 0.03);
                            h.dead = true;
                            removeDisplay(h.d);
                        } else if (h.life <= 0) {
                            world.spawnParticle(Particle.LARGE_SMOKE, nl, 6, 0.2, 0.2, 0.2, 0.02);
                            h.dead = true;
                            removeDisplay(h.d);
                        }
                    }
                    if (alive == 0) {
                        finishSkill();
                        cancel();
                        return;
                    }
                    t++;
                }
            }.runTaskTimer(plugin, 0L, 1L);
        }

        // ---------- 第二階段：劍刃風暴 ----------
        void skillStorm() {
            casting = true;
            stormActive = true;
            world.playSound(bossLoc, Sound.ENTITY_ENDER_DRAGON_FLAP, 2f, 0.5f);
            world.playSound(bossLoc, Sound.ENTITY_WITHER_AMBIENT, 2f, 0.5f);

            new BukkitRunnable() {
                int t = 0;

                @Override
                public void run() {
                    if (ended) {
                        stormActive = false;
                        cancel();
                        return;
                    }
                    Location c = bossLoc.clone();
                    if (t % 2 == 0) {
                        ring(world, c.clone().add(0, 0.3, 0), 4.0, SLASH_A, 40);
                        ring(world, c.clone().add(0, 1.3, 0), 4.2, SLASH_B, 40);
                        ring(world, c.clone().add(0, 2.3, 0), 3.8, SLASH_A, 36);
                    }
                    for (Player p : participants()) {
                        double d = horiz(p.getLocation(), c);
                        if (d <= 11 && d > 0.5) {
                            Vector pull = c.toVector().subtract(p.getLocation().toVector()).setY(0).normalize().multiply(0.13);
                            Vector nv = p.getVelocity().add(pull);
                            if (nv.length() > 0.9) nv.normalize().multiply(0.9);
                            p.setVelocity(nv);
                        }
                        if (t >= 10 && t % 4 == 0 && d <= 4.4 && Math.abs(p.getLocation().getY() - c.getY()) <= 3.5) {
                            p.setNoDamageTicks(0);
                            p.damage(STORM_DAMAGE * attackMultiplier, mob);
                            world.spawnParticle(Particle.CRIT, p.getLocation().add(0, 1, 0), 6, 0.3, 0.4, 0.3, 0.3);
                        }
                    }
                    if (t >= 140) {
                        stormActive = false;
                        finishSkill();
                        cancel();
                        return;
                    }
                    t++;
                }
            }.runTaskTimer(plugin, 0L, 1L);
        }

        // ---------- 第三階段：亡者劍侍 ----------
        void skillServants(List<Player> ps) {
            casting = true;
            ThreadLocalRandom r = ThreadLocalRandom.current();
            world.playSound(bossLoc, Sound.ENTITY_WITHER_SPAWN, 1.5f, 1.4f);
            int count = Math.min(4, MINION_MAX - minions.size());
            for (int i = 0; i < count; i++) {
                double a = i * Math.PI * 2 / 4 + r.nextDouble();
                double x = bossLoc.getX() + Math.cos(a) * 3.5;
                double z = bossLoc.getZ() + Math.sin(a) * 3.5;
                Location l = new Location(world, x, safeY(x, z, groundY), z);
                world.spawnParticle(Particle.SOUL_FIRE_FLAME, l.clone().add(0, 1, 0), 30, 0.4, 0.8, 0.4, 0.05);
                Player tgt = ps.get(r.nextInt(ps.size()));
                WitherSkeleton ws = world.spawn(l, WitherSkeleton.class, m -> {
                    m.customName(Component.text("墮落劍奴", NamedTextColor.DARK_GRAY));
                    m.setCustomNameVisible(true);
                    ItemStack blade = new ItemStack(Material.IRON_SWORD);
                    ItemMeta bm = blade.getItemMeta();
                    bm.displayName(Component.text("凋零鐵劍", NamedTextColor.DARK_GRAY));
                    blade.setItemMeta(bm);
                    m.getEquipment().setItemInMainHand(blade);
                    m.getEquipment().setItemInMainHandDropChance(0f);
                    m.setRemoveWhenFarAway(false);
                    m.setPersistent(false);
                    AttributeInstance mh = m.getAttribute(Attribute.MAX_HEALTH);
                    if (mh != null) mh.setBaseValue(60);
                    m.setHealth(60);
                    AttributeInstance ad = m.getAttribute(Attribute.ATTACK_DAMAGE);
                    if (ad != null) ad.setBaseValue(7 * attackMultiplier);
                    AttributeInstance ms = m.getAttribute(Attribute.MOVEMENT_SPEED);
                    if (ms != null) ms.setBaseValue(0.28);
                    m.setTarget(tgt);
                });
                minions.add(ws.getUniqueId());
            }
            new BukkitRunnable() {
                @Override
                public void run() {
                    if (!ended) finishSkill();
                }
            }.runTaskLater(plugin, 40L);
        }

        void clearMinions() {
            for (UUID id : new ArrayList<>(minions)) {
                Entity en = Bukkit.getEntity(id);
                if (en != null && en.isValid()) en.remove();
            }
            minions.clear();
        }

        // ---------- 第三階段大招：九幽萬劍訣 ----------
        void startUltimate(List<Player> ps) {
            casting = true;
            ultActive = true;
            ThreadLocalRandom r = ThreadLocalRandom.current();
            int count = Math.max(2, (ps.size() + 1) / 2 + 1);
            final List<Location> shields = new ArrayList<>();
            int guard = 0;
            while (shields.size() < count && guard++ < 80) {
                double a = r.nextDouble() * Math.PI * 2;
                double d = 5 + r.nextDouble() * 13;
                double x = center.getX() + Math.cos(a) * d;
                double z = center.getZ() + Math.sin(a) * d;
                Location l = new Location(world, x, safeY(x, z, groundY), z);
                boolean ok = true;
                for (Location o : shields) {
                    if (horiz(o, l) < 9) ok = false;
                }
                if (ok) shields.add(l);
            }
            if (shields.isEmpty()) shields.add(center.clone());

            Title t = Title.title(Component.text("九幽萬劍訣", NamedTextColor.DARK_RED, TextDecoration.BOLD),
                    Component.text("躲進青色的仙光護罩！", NamedTextColor.AQUA),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(500)));
            for (Player p : ps) p.showTitle(t);
            announce("天地變色，劍雨將至——");
            world.playSound(bossLoc, Sound.ENTITY_ENDER_DRAGON_GROWL, 3f, 0.5f);
            world.strikeLightningEffect(bossLoc);

            new BukkitRunnable() {
                int tt = 0;
                final List<ItemDisplay> rain = new ArrayList<>();
                final List<Vector> rainPos = new ArrayList<>();

                void clearRain() {
                    for (ItemDisplay d : rain) removeDisplay(d);
                    rain.clear();
                }

                Vector newRainPos() {
                    ThreadLocalRandom rr = ThreadLocalRandom.current();
                    List<Player> cur = participants();
                    double x;
                    double z;
                    if (!cur.isEmpty() && rr.nextInt(10) < 6) {
                        Player p = cur.get(rr.nextInt(cur.size()));
                        x = p.getLocation().getX() + rr.nextDouble(-9, 9);
                        z = p.getLocation().getZ() + rr.nextDouble(-9, 9);
                    } else {
                        double a = rr.nextDouble() * Math.PI * 2;
                        double d = Math.sqrt(rr.nextDouble()) * 22;
                        x = center.getX() + Math.cos(a) * d;
                        z = center.getZ() + Math.sin(a) * d;
                    }
                    return new Vector(x, groundY + 20 + rr.nextDouble(0, 8), z);
                }

                @Override
                public void run() {
                    if (ended) {
                        clearRain();
                        ultActive = false;
                        cancel();
                        return;
                    }
                    ThreadLocalRandom rr = ThreadLocalRandom.current();
                    // 護罩
                    if (tt % 2 == 0) {
                        for (Location s : shields) {
                            ring(world, s.clone().add(0, 0.1, 0), SHIELD_RADIUS, SHIELD_DUST, 40);
                            ring(world, s.clone().add(0, 1.2, 0), SHIELD_RADIUS - 0.5, SHIELD_DUST, 32);
                            ring(world, s.clone().add(0, 2.4, 0), SHIELD_RADIUS - 1.5, SHIELD_DUST, 22);
                            for (int k = 0; k < 4; k++) {
                                double a = rr.nextDouble() * Math.PI * 2;
                                world.spawnParticle(Particle.END_ROD, s.clone().add(Math.cos(a) * SHIELD_RADIUS, 0.2, Math.sin(a) * SHIELD_RADIUS),
                                        0, 0, 1, 0, 0.25);
                            }
                        }
                    }
                    // 劍雨
                    if (tt == 20) {
                        for (int i = 0; i < RAIN_COUNT; i++) {
                            Vector v = newRainPos();
                            Location l = new Location(world, v.getX(), v.getY() - rr.nextDouble(0, 18), v.getZ());
                            ItemStack it = modelItem(i % 2 == 0 ? "immortal_sword" : "boss_bone_sword");
                            rain.add(spawnDisplay(l, it, orient(new Vector(0, -1, 0), rr.nextDouble() * Math.PI * 2, 2.0f), 1));
                            rainPos.add(new Vector(l.getX(), l.getY(), l.getZ()));
                        }
                    }
                    if (tt > 20) {
                        for (int i = 0; i < rain.size(); i++) {
                            Vector v = rainPos.get(i);
                            v.setY(v.getY() - 1.7);
                            if (v.getY() <= groundY + 0.3) {
                                world.spawnParticle(Particle.CRIT, new Location(world, v.getX(), groundY + 0.3, v.getZ()), 3, 0.2, 0.1, 0.2, 0.2);
                                Vector nv = newRainPos();
                                v.setX(nv.getX());
                                v.setY(nv.getY());
                                v.setZ(nv.getZ());
                            }
                            rain.get(i).teleport(new Location(world, v.getX(), v.getY(), v.getZ()));
                        }
                    }
                    // 護罩外的傷害（3 秒預警後開始）
                    if (tt >= 60 && tt % 10 == 0) {
                        DamageSource src = DamageSource.builder(DamageType.MAGIC)
                                .withCausingEntity(mob).withDirectEntity(mob).build();
                        for (Player p : participants()) {
                            boolean safe = false;
                            for (Location s : shields) {
                                if (horiz(p.getLocation(), s) <= SHIELD_RADIUS && Math.abs(p.getLocation().getY() - s.getY()) <= 4) {
                                    safe = true;
                                    break;
                                }
                            }
                            if (!safe) {
                                p.setNoDamageTicks(0);
                                p.damage(ULT_DAMAGE * attackMultiplier, src);
                                world.spawnParticle(Particle.CRIT, p.getLocation().add(0, 1, 0), 10, 0.3, 0.5, 0.3, 0.3);
                            }
                        }
                    }
                    if (tt >= 240) {
                        clearRain();
                        ultActive = false;
                        ultTimer = ULT_INTERVAL_TICKS;
                        finishSkill();
                        cancel();
                        return;
                    }
                    tt++;
                }
            }.runTaskTimer(plugin, 0L, 1L);
        }

        // ---------- 死亡與獎勵 ----------
        void die() {
            if (ended) return;
            ended = true;
            Location fx = bossLoc.clone().add(0, HOVER + 1.5, 0);
            world.playSound(fx, Sound.ENTITY_ENDER_DRAGON_DEATH, 2f, 1.2f);
            world.spawnParticle(Particle.SOUL, fx, 150, 1.5, 1.8, 1.5, 0.15);
            world.spawnParticle(Particle.END_ROD, fx, 120, 2.0, 2.0, 2.0, 0.3);
            world.strikeLightningEffect(fx);

            double threshold = maxHp * 0.01;
            List<String> names = new ArrayList<>();
            ThreadLocalRandom r = ThreadLocalRandom.current();
            for (Map.Entry<UUID, Double> en : damage.entrySet()) {
                if (en.getValue() < threshold) continue;
                Player p = Bukkit.getPlayer(en.getKey());
                if (p == null || !p.isOnline()) continue;
                names.add(p.getName());
                int bones = 2 + r.nextInt(3);
                int souls = 2 + r.nextInt(3);
                give(p, boneItem(bones));
                give(p, soulItem(souls));
                p.sendMessage(Component.text("你獲得了 墮仙之骨 x" + bones + "、青冥仙魄 x" + souls + "！", NamedTextColor.GOLD));
                p.showTitle(Title.title(Component.text("擊殺成功", NamedTextColor.GOLD, TextDecoration.BOLD),
                        Component.text("枯玄真君已隕落", NamedTextColor.GRAY),
                        Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofMillis(600))));
            }
            String who = names.isEmpty() ? "無名之輩" : String.join("、", names);
            Bukkit.broadcast(Component.text("【世界 Boss】青冥墮仙・枯玄真君已被 " + who + " 擊敗！", NamedTextColor.GOLD));
            cleanup();
        }

        void give(Player p, ItemStack item) {
            Map<Integer, ItemStack> left = p.getInventory().addItem(item);
            for (ItemStack rest : left.values()) p.getWorld().dropItemNaturally(p.getLocation(), rest);
        }

        // ---------- 收尾 ----------
        void cleanup() {
            ended = true;
            if (loop != null) loop.cancel();
            if (mob.isValid()) mob.remove();
            clearPillars();
            clearMinions();
            removeDisplay(body);
            removeDisplay(sword);
            for (ItemDisplay d : wheel) removeDisplay(d);
            for (UUID id : new ArrayList<>(affected)) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) {
                    p.resetPlayerTime();
                    p.resetPlayerWeather();
                    p.hideBossBar(bar);
                }
            }
            affected.clear();
            barViewers.clear();
            for (Chunk c : ticketed) c.removePluginChunkTicket(plugin);
            ticketed.clear();
            if (fight == this) fight = null;
        }
    }
}
