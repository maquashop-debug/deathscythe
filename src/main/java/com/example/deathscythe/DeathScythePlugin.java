package com.example.deathscythe;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.GameMode;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class DeathScythePlugin extends JavaPlugin implements Listener {

    // ===== 數值設定（想調整就改這裡）=====
    private static final double DMG_MIN = 9.0;
    private static final double DMG_MAX = 15.0;
    private static final double ATTACK_SPEED = 1.4;          // 每秒攻擊次數
    private static final double FAN_RANGE = 3.0;             // 扇形半徑（格）
    private static final double FAN_HALF_ANGLE_DEG = 60.0;   // 扇形半角（60 => 總共 120 度）

    private static final double ZONE_RADIUS = 5.0;           // 凋零區域半徑
    private static final int ZONE_DURATION_TICKS = 8 * 20;   // 持續 8 秒
    private static final long ZONE_COOLDOWN_MS = 15_000;     // 技能冷卻 15 秒
    private static final double ZONE_EXTRA_DPS = 0.5;        // 區域額外每秒扣血
    private static final int WITHER_EFFECT_TICKS = 60;       // 每次刷新的凋零效果時間
    private static final boolean ZONE_FOLLOWS_CASTER = false; // true = 區域跟著施放者移動

    // ===== 仙劍設定 =====
    private static final double SWORD_DMG_MIN = 7.0;
    private static final double SWORD_DMG_MAX = 9.0;
    private static final double SWORD_ATTACK_SPEED = 3.0;
    private static final int SWORD_TOTAL = 10000;             // 萬劍歸宗總共射出的劍數
    private static final int SWORD_POOL = 500;                // 同時存在的飛劍實體上限（太卡就調小，總數不變、只是持續更久）
    private static final double SWORD_SKILL_DAMAGE = 2.0;     // 每把劍傷害
    // 每次施放，同一個目標最多承受的總傷害（避免一萬把劍把人秒成灰）
    private static final double SWORD_MAX_DMG_PLAYER = 14.0;  // 對玩家：7 顆心
    private static final double SWORD_MAX_DMG_MOB = 80.0;     // 對生物
    private static final long SWORD_COOLDOWN_MS = 20_000;     // 技能冷卻 20 秒
    private static final double SWORD_RANGE = 15.0;           // 射程（格）
    private static final int SWORD_WINDUP_TICKS = 30;         // 浮起蓄力 1.5 秒
    private static final int SWORD_LAUNCH_SPREAD_TICKS = 40;  // 第一批在 2 秒內陸續不規則射出
    private static final int SWORD_REFORM_MAX_TICKS = 4;      // 飛劍回到陣型後最多再等幾 tick 才射出
    // ===== F 鍵展示設定 =====
    private static final int SHOWCASE_TICKS = 80;             // 展示持續 4 秒
    private static final long SHOWCASE_COOLDOWN_MS = 6_000;   // 展示冷卻 6 秒
    private static final float SWORD_DISPLAY_SIZE = 1.3f;     // 飛劍的大小
    // 貼圖中劍尖的方向（右上角 = 1,1）。如果飛出去時劍尖方向不對，把 TIP_X 改成 -1 試試
    static final float TIP_X = 1f;
    static final float TIP_Y = 1f;
    // =====================================

    private NamespacedKey scytheKey;
    private NamespacedKey recipeKey;
    private final Map<UUID, Long> lastSwing = new HashMap<>();
    private final Map<UUID, Long> lastZone = new HashMap<>();
    private final Map<UUID, Integer> slashCount = new HashMap<>();
    private final Map<UUID, Long> lastSwordSkill = new HashMap<>();
    private final Set<Display> activeDisplays = new HashSet<>();
    private final Map<UUID, Long> lastShowcase = new HashMap<>();
    private static final Particle.DustOptions STREAK = new Particle.DustOptions(Color.fromRGB(150, 240, 255), 1.0f);
    private static final Particle.DustOptions RING_DUST = new Particle.DustOptions(Color.fromRGB(120, 230, 255), 1.4f);
    private static final Particle.DustOptions[] SLASH_COLORS = {
            new Particle.DustOptions(Color.fromRGB(40, 150, 200), 1.5f),
            new Particle.DustOptions(Color.fromRGB(120, 230, 255), 1.7f),
            new Particle.DustOptions(Color.fromRGB(245, 255, 255), 1.9f)
    };
    private BossManager boss;
    private NamespacedKey swordKey;
    private NamespacedKey swordRecipeKey;
    private boolean inFan = false;

    // 斬擊樣式：{傾斜角度, 是否反向}。每揮一次換下一種，所以方向每次都不同
    private static final double[][] SLASH_PATTERNS = {
            {0, 0},     // 水平 左→右
            {45, 0},    // 斜劈（右上→左下）
            {0, 1},     // 水平 右→左
            {-45, 1},   // 反向斜劈
            {80, 0},    // 近乎垂直 下劈
            {-80, 1},   // 近乎垂直 上撩
    };

    @Override
    public void onEnable() {
        scytheKey = new NamespacedKey(this, "death_scythe");
        recipeKey = new NamespacedKey(this, "death_scythe_recipe");
        boss = new BossManager(this);

        ShapedRecipe recipe = new ShapedRecipe(recipeKey, createScythe());
        recipe.shape("GNG", "WSW", "GNG");
        recipe.setIngredient('G', Material.GHAST_TEAR);
        recipe.setIngredient('N', new RecipeChoice.ExactChoice(boss.boneItem(1))); // 墮仙之骨（Boss 掉落）
        recipe.setIngredient('W', Material.WITHER_SKELETON_SKULL);
        recipe.setIngredient('S', Material.NETHER_STAR);
        getServer().addRecipe(recipe);

        swordKey = new NamespacedKey(this, "immortal_sword");
        swordRecipeKey = new NamespacedKey(this, "immortal_sword_recipe");
        ShapedRecipe swordRecipe = new ShapedRecipe(swordRecipeKey, createSword());
        // 仙 = 不死圖騰 + 附魔金蘋果（仙丹）；青碧劍身 = 海洋之心；重量 = 沉重核心；靈氣 = 青冥仙魄（Boss 掉落）；劍身 = 獄髓劍
        swordRecipe.shape("CTC", "HSH", "NAN");
        swordRecipe.setIngredient('C', Material.HEAVY_CORE);
        swordRecipe.setIngredient('T', Material.TOTEM_OF_UNDYING);
        swordRecipe.setIngredient('H', Material.HEART_OF_THE_SEA);
        swordRecipe.setIngredient('S', Material.NETHERITE_SWORD);
        swordRecipe.setIngredient('N', new RecipeChoice.ExactChoice(boss.soulItem(1))); // 青冥仙魄（Boss 掉落）
        swordRecipe.setIngredient('A', Material.ENCHANTED_GOLDEN_APPLE);
        getServer().addRecipe(swordRecipe);

        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().registerEvents(boss, this);
    }

    @Override
    public void onDisable() {
        getServer().removeRecipe(recipeKey);
        getServer().removeRecipe(swordRecipeKey);
        if (boss != null) boss.shutdown();
        for (Display d : new ArrayList<>(activeDisplays)) {
            if (d.isValid()) d.remove();
        }
        activeDisplays.clear();
    }

    // ---------- 物品 ----------
    public ItemStack createScythe() {
        ItemStack item = new ItemStack(Material.NETHERITE_HOE);
        ItemMeta meta = item.getItemMeta();

        meta.displayName(Component.text("亡魂收割者", NamedTextColor.DARK_PURPLE)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                line("傷害：9 ~ 15", NamedTextColor.RED),
                line("攻擊速度：1.4", NamedTextColor.RED),
                line("範圍：前方 3 格扇形", NamedTextColor.RED),
                Component.empty(),
                line("右鍵：凋零領域", NamedTextColor.LIGHT_PURPLE),
                line("以自身為圓心展開凋零區域，", NamedTextColor.GRAY),
                line("敵人踩入會中凋零並每秒額外受到 0.5 點傷害。", NamedTextColor.GRAY),
                line("冷卻：15 秒", NamedTextColor.DARK_GRAY)
        ));

        // 自訂模型（需要資源包）：命名空間 deathscythe，模型 death_scythe
        meta.setItemModel(new NamespacedKey("deathscythe", "death_scythe"));

        // 攻擊速度：玩家基礎 4.0，要變 1.4 就加 -2.6
        meta.addAttributeModifier(Attribute.ATTACK_SPEED, new AttributeModifier(
                new NamespacedKey(this, "scythe_speed"), ATTACK_SPEED - 4.0,
                AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
        // 傷害：這裡只是讓 tooltip/數值接近平均，真正傷害在事件裡隨機 9~15
        meta.addAttributeModifier(Attribute.ATTACK_DAMAGE, new AttributeModifier(
                new NamespacedKey(this, "scythe_damage"), ((DMG_MIN + DMG_MAX) / 2.0) - 1.0,
                AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);

        meta.getPersistentDataContainer().set(scytheKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    public ItemStack createSword() {
        ItemStack item = new ItemStack(Material.DIAMOND_SWORD);
        ItemMeta meta = item.getItemMeta();

        meta.displayName(Component.text("青霄仙劍", NamedTextColor.AQUA)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                line("傷害：7 ~ 9", NamedTextColor.RED),
                line("攻擊速度：3", NamedTextColor.RED),
                Component.empty(),
                line("右鍵：萬劍歸宗", NamedTextColor.GREEN),
                line("身後浮出漫天飛劍，一萬把劍交錯突刺而出，", NamedTextColor.GRAY),
                line("每把飛劍造成 2 點傷害。", NamedTextColor.GRAY),
                line("冷卻：20 秒", NamedTextColor.DARK_GRAY)
        ));

        meta.setItemModel(new NamespacedKey("deathscythe", "immortal_sword"));

        meta.addAttributeModifier(Attribute.ATTACK_SPEED, new AttributeModifier(
                new NamespacedKey(this, "sword_speed"), SWORD_ATTACK_SPEED - 4.0,
                AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
        meta.addAttributeModifier(Attribute.ATTACK_DAMAGE, new AttributeModifier(
                new NamespacedKey(this, "sword_damage"), ((SWORD_DMG_MIN + SWORD_DMG_MAX) / 2.0) - 1.0,
                AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);

        meta.getPersistentDataContainer().set(swordKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    private boolean isSword(ItemStack item) {
        if (item == null || item.getType() == Material.AIR || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(swordKey, PersistentDataType.BYTE);
    }

    private Component line(String s, NamedTextColor c) {
        return Component.text(s, c).decoration(TextDecoration.ITALIC, false);
    }

    private boolean isScythe(ItemStack item) {
        if (item == null || item.getType() == Material.AIR || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(scytheKey, PersistentDataType.BYTE);
    }

    // ---------- 指令 ----------
    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length >= 1 && args[0].equalsIgnoreCase("boss")) {
            return boss.handleCommand(sender, args);
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("give")) {
            Player target = null;
            if (args.length >= 2) target = getServer().getPlayerExact(args[1]);
            else if (sender instanceof Player p) target = p;
            if (target == null) {
                sender.sendMessage("找不到玩家。用法：/deathscythe give [玩家]");
                return true;
            }
            target.getInventory().addItem(createScythe());
            sender.sendMessage("已給予 " + target.getName() + " 亡魂收割者。");
            return true;
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("sword")) {
            Player target = null;
            if (args.length >= 2) target = getServer().getPlayerExact(args[1]);
            else if (sender instanceof Player p) target = p;
            if (target == null) {
                sender.sendMessage("找不到玩家。用法：/deathscythe sword [玩家]");
                return true;
            }
            target.getInventory().addItem(createSword());
            sender.sendMessage("已給予 " + target.getName() + " 青霄仙劍。");
            return true;
        }
        sender.sendMessage("用法：/deathscythe give [玩家]（鐮刀） 或 /deathscythe sword [玩家]（仙劍）");
        return true;
    }

    // ---------- 合成表解鎖 ----------
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        e.getPlayer().discoverRecipe(recipeKey);
        e.getPlayer().discoverRecipe(swordRecipeKey);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        lastSwing.remove(e.getPlayer().getUniqueId());
        lastZone.remove(e.getPlayer().getUniqueId());
        slashCount.remove(e.getPlayer().getUniqueId());
        lastSwordSkill.remove(e.getPlayer().getUniqueId());
        lastShowcase.remove(e.getPlayer().getUniqueId());
    }

    // ---------- 普通攻擊：前方 3 格扇形 ----------
    @EventHandler
    public void onSwing(PlayerAnimationEvent e) {
        if (e.getAnimationType() != PlayerAnimationType.ARM_SWING) return;
        Player p = e.getPlayer();
        if (!isScythe(p.getInventory().getItemInMainHand())) return;

        long now = System.currentTimeMillis();
        long interval = (long) (1000.0 / ATTACK_SPEED);
        Long last = lastSwing.get(p.getUniqueId());
        if (last != null && now - last < interval) return;
        lastSwing.put(p.getUniqueId(), now);

        fanAttack(p);
    }

    // 取消原版單體攻擊，改由扇形攻擊統一處理（避免重複傷害）
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (inFan) return;
        if (!(e.getDamager() instanceof Player p)) return;
        if (e.getCause() != DamageCause.ENTITY_ATTACK && e.getCause() != DamageCause.ENTITY_SWEEP_ATTACK) return;
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (isScythe(hand)) {
            e.setCancelled(true);
        } else if (isSword(hand) && e.getCause() == DamageCause.ENTITY_ATTACK) {
            // 以屬性平均值 8 為基準，隨機縮放成 7~9（冷卻、暴擊、力量等照常計算）
            double mid = (SWORD_DMG_MIN + SWORD_DMG_MAX) / 2.0;
            double roll = SWORD_DMG_MIN + ThreadLocalRandom.current().nextDouble() * (SWORD_DMG_MAX - SWORD_DMG_MIN);
            e.setDamage(e.getDamage() * roll / mid);
        }
    }

    private void fanAttack(Player p) {
        Location origin = p.getLocation();
        Vector dir = origin.getDirection().setY(0);
        if (dir.lengthSquared() < 1.0E-6) dir = new Vector(0, 0, 1);
        dir.normalize();
        World w = p.getWorld();

        // 特效：每次不同方向的斬擊弧
        int n = slashCount.merge(p.getUniqueId(), 1, Integer::sum);
        playSlash(p, dir, n);
        w.playSound(origin, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1f, 0.7f + 0.1f * (n % 4));

        double cosHalf = Math.cos(Math.toRadians(FAN_HALF_ANGLE_DEG));
        final Vector fdir = dir;
        java.util.Collection<LivingEntity> targets = w.getNearbyLivingEntities(origin, FAN_RANGE + 1, 2.5, FAN_RANGE + 1,
                en -> en != p && !(en instanceof ArmorStand) && !en.isDead() && validTarget(en));

        inFan = true;
        try {
            for (LivingEntity t : targets) {
                Vector to = t.getLocation().toVector().subtract(origin.toVector()).setY(0);
                double dist = to.length();
                if (dist > FAN_RANGE + t.getWidth() / 2.0) continue;
                if (dist > 0.6) {
                    double cos = to.clone().normalize().dot(fdir);
                    if (cos < cosHalf) continue;
                }
                double dmg = DMG_MIN + ThreadLocalRandom.current().nextDouble() * (DMG_MAX - DMG_MIN);
                t.damage(dmg, p);
                w.spawnParticle(Particle.CRIT, t.getLocation().add(0, t.getHeight() / 2, 0), 12, 0.3, 0.4, 0.3, 0.25);
                w.spawnParticle(Particle.SOUL, t.getLocation().add(0, t.getHeight() / 2, 0), 5, 0.25, 0.4, 0.25, 0.03);
            }
        } finally {
            inFan = false;
        }
    }

    private void playSlash(Player p, Vector f, int n) {
        double[] pat = SLASH_PATTERNS[n % SLASH_PATTERNS.length];
        final double tilt = Math.toRadians(pat[0]);
        final boolean reverse = pat[1] == 1;
        final Vector right = f.clone().crossProduct(new Vector(0, 1, 0)).normalize();
        final Vector lateral = right.clone().rotateAroundAxis(f, tilt);
        final Location base = p.getLocation().add(0, 1.1, 0);
        final World w = p.getWorld();
        final double[] radii = {1.4, 1.9, 2.4, 2.9};
        final Particle.DustOptions[] colors = {
                new Particle.DustOptions(Color.fromRGB(60, 0, 110), 2.0f),
                new Particle.DustOptions(Color.fromRGB(130, 40, 220), 2.0f),
                new Particle.DustOptions(Color.fromRGB(190, 110, 255), 2.2f),
                new Particle.DustOptions(Color.fromRGB(245, 230, 255), 2.4f)
        };
        final int steps = 4;

        new BukkitRunnable() {
            int step = 0;

            @Override
            public void run() {
                if (step >= steps) {
                    cancel();
                    return;
                }
                double from = -FAN_HALF_ANGLE_DEG + (2 * FAN_HALF_ANGLE_DEG) * step / steps;
                double to = -FAN_HALF_ANGLE_DEG + (2 * FAN_HALF_ANGLE_DEG) * (step + 1) / steps;
                for (double a = from; a <= to; a += 2.5) {
                    double ang = Math.toRadians(reverse ? -a : a);
                    for (int i = 0; i < radii.length; i++) {
                        double r = radii[i];
                        Vector v = f.clone().multiply(Math.cos(ang) * r)
                                .add(lateral.clone().multiply(Math.sin(ang) * r));
                        Location l = base.clone().add(v);
                        w.spawnParticle(Particle.DUST, l, 1, 0, 0, 0, 0, colors[i]);
                        if (i == radii.length - 1) {
                            w.spawnParticle(Particle.CRIT, l, 1, 0.03, 0.03, 0.03, 0.02);
                        }
                    }
                }
                if (step == 1) {
                    w.spawnParticle(Particle.SWEEP_ATTACK, base.clone().add(f.clone().multiply(2.0)), 1, 0, 0, 0, 0);
                }
                step++;
            }
        }.runTaskTimer(this, 0L, 1L);
    }

    private boolean validTarget(LivingEntity en) {
        if (en instanceof Player pl) {
            return pl.getGameMode() != GameMode.CREATIVE && pl.getGameMode() != GameMode.SPECTATOR;
        }
        return true;
    }

    // ---------- 右鍵技能：凋零領域 ----------
    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (!e.getAction().isRightClick()) return;
        Player p = e.getPlayer();
        ItemStack hand = p.getInventory().getItemInMainHand();
        boolean sword = isSword(hand);
        if (!sword && !isScythe(hand)) return;

        // 對箱子、門、工作台等右鍵時保留原本功能（蹲下才強制放技能）
        if (e.getClickedBlock() != null && e.getClickedBlock().getType().isInteractable() && !p.isSneaking()) return;

        e.setCancelled(true); // 避免鋤頭耕地

        if (sword) {
            long nowS = System.currentTimeMillis();
            Long lastS = lastSwordSkill.get(p.getUniqueId());
            if (lastS != null && nowS - lastS < SWORD_COOLDOWN_MS) {
                long left = (SWORD_COOLDOWN_MS - (nowS - lastS) + 999) / 1000;
                p.sendActionBar(Component.text("萬劍歸宗冷卻中：" + left + " 秒", NamedTextColor.GRAY));
                return;
            }
            lastSwordSkill.put(p.getUniqueId(), nowS);
            castSwords(p);
            return;
        }

        long now = System.currentTimeMillis();
        Long last = lastZone.get(p.getUniqueId());
        if (last != null && now - last < ZONE_COOLDOWN_MS) {
            long left = (ZONE_COOLDOWN_MS - (now - last) + 999) / 1000;
            p.sendActionBar(Component.text("凋零領域冷卻中：" + left + " 秒", NamedTextColor.GRAY));
            return;
        }
        lastZone.put(p.getUniqueId(), now);
        castZone(p);
    }

    private void castZone(Player caster) {
        final Location fixedCenter = caster.getLocation().clone();
        fixedCenter.getWorld().playSound(fixedCenter, Sound.ENTITY_WITHER_SPAWN, 0.8f, 1.4f);

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!caster.isOnline() || tick >= ZONE_DURATION_TICKS) {
                    cancel();
                    return;
                }
                Location c = ZONE_FOLLOWS_CASTER ? caster.getLocation() : fixedCenter;
                World w = c.getWorld();

                drawZone(w, c, tick);

                if (tick % 20 == 0) {
                    zoneDamage(caster, w, c);
                }
                tick += 2;
            }
        }.runTaskTimer(this, 0L, 2L);
    }

    private void zoneDamage(Player caster, World w, Location c) {
        DamageSource src = DamageSource.builder(DamageType.WITHER)
                .withCausingEntity(caster).withDirectEntity(caster).build();
        for (LivingEntity t : w.getNearbyLivingEntities(c, ZONE_RADIUS, 3.0, ZONE_RADIUS,
                en -> en != caster && !(en instanceof ArmorStand) && !en.isDead() && validTarget(en))) {
            double dx = t.getLocation().getX() - c.getX();
            double dz = t.getLocation().getZ() - c.getZ();
            if (Math.sqrt(dx * dx + dz * dz) > ZONE_RADIUS) continue;
            t.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, WITHER_EFFECT_TICKS, 0));
            t.setNoDamageTicks(0); // 避免被剛剛的無敵幀吃掉傷害
            t.damage(ZONE_EXTRA_DPS, src);
            w.spawnParticle(Particle.SOUL, t.getLocation().add(0, t.getHeight() / 2, 0), 8, 0.3, 0.5, 0.3, 0.03);
        }
    }

    private void drawZone(World w, Location c, int tick) {
        Particle.DustOptions bright = new Particle.DustOptions(Color.fromRGB(190, 80, 255), 2.4f);
        Particle.DustOptions dark = new Particle.DustOptions(Color.fromRGB(25, 0, 45), 2.6f);
        Particle.DustOptions spoke = new Particle.DustOptions(Color.fromRGB(140, 50, 210), 1.8f);
        double y = c.getY() + 0.15;
        double rot = tick * 0.04;

        // 外圈：亮紫與近黑交錯，兩個高度
        int points = (int) (2 * Math.PI * ZONE_RADIUS / 0.4);
        for (int i = 0; i < points; i++) {
            double a = 2 * Math.PI * i / points;
            double x = c.getX() + Math.cos(a) * ZONE_RADIUS;
            double z = c.getZ() + Math.sin(a) * ZONE_RADIUS;
            Particle.DustOptions o = (i % 2 == 0) ? bright : dark;
            w.spawnParticle(Particle.DUST, new Location(w, x, y, z), 1, 0, 0, 0, 0, o);
            if (i % 2 == 0) {
                w.spawnParticle(Particle.DUST, new Location(w, x, y + 0.7, z), 1, 0, 0, 0, 0, o);
            }
        }

        // 中圈（半徑 60%）
        double r2 = ZONE_RADIUS * 0.6;
        int p2 = (int) (2 * Math.PI * r2 / 0.5);
        for (int i = 0; i < p2; i++) {
            double a = 2 * Math.PI * i / p2 - rot;
            w.spawnParticle(Particle.DUST, new Location(w, c.getX() + Math.cos(a) * r2, y, c.getZ() + Math.sin(a) * r2),
                    1, 0, 0, 0, 0, spoke);
        }

        // 旋轉輻條（六條）
        for (int k = 0; k < 6; k++) {
            double a = rot + k * Math.PI / 3;
            for (double d = 0.8; d <= ZONE_RADIUS; d += 0.7) {
                w.spawnParticle(Particle.DUST, new Location(w, c.getX() + Math.cos(a) * d, y, c.getZ() + Math.sin(a) * d),
                        1, 0, 0, 0, 0, spoke);
            }
        }

        // 邊緣向上噴出的靈魂火焰柱
        for (int i = 0; i < 12; i++) {
            double a = 2 * Math.PI * i / 12 + rot;
            Location l = new Location(w, c.getX() + Math.cos(a) * ZONE_RADIUS, y, c.getZ() + Math.sin(a) * ZONE_RADIUS);
            w.spawnParticle(Particle.SOUL_FIRE_FLAME, l, 0, 0, 1, 0, 0.12);
        }

        // 區域內的黑煙與靈魂
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int i = 0; i < 10; i++) {
            double a = r.nextDouble() * 2 * Math.PI;
            double d = Math.sqrt(r.nextDouble()) * ZONE_RADIUS;
            Location l = new Location(w, c.getX() + Math.cos(a) * d, y, c.getZ() + Math.sin(a) * d);
            w.spawnParticle(r.nextBoolean() ? Particle.LARGE_SMOKE : Particle.SOUL, l, 1, 0.2, 0.2, 0.2, 0.02);
        }
    }

    // ---------- F 鍵展示 ----------
    @EventHandler
    public void onSwapHand(PlayerSwapHandItemsEvent e) {
        ItemStack held = e.getOffHandItem(); // 換手後會到副手 = 目前主手拿的
        boolean sword = isSword(held);
        if (!sword && !isScythe(held)) return;
        e.setCancelled(true);

        Player p = e.getPlayer();
        long now = System.currentTimeMillis();
        Long last = lastShowcase.get(p.getUniqueId());
        if (last != null && now - last < SHOWCASE_COOLDOWN_MS) return;
        lastShowcase.put(p.getUniqueId(), now);
        showcase(p, held.clone(), sword);
    }

    private Location showcaseSpot(Player p, int tick) {
        Location spot = p.getEyeLocation().clone().add(horizontalDir(p).multiply(2.2)).add(0, -0.1 + Math.sin(tick * 0.15) * 0.1, 0);
        spot.setYaw(tick * 14f);
        spot.setPitch(0f);
        return spot;
    }

    private Component buildInfo(ItemStack item) {
        ItemMeta m = item.getItemMeta();
        Component out = Component.empty();
        if (m.displayName() != null) out = out.append(m.displayName());
        List<Component> lore = m.lore();
        if (lore != null) {
            for (Component c : lore) out = out.append(Component.newline()).append(c);
        }
        return out;
    }

    private void showcase(Player p, ItemStack item, boolean sword) {
        World w = p.getWorld();
        Location base = showcaseSpot(p, 0);
        Component info = buildInfo(item);
        float size = sword ? 3.2f : 3.0f;

        ItemDisplay idisp = w.spawn(base, ItemDisplay.class, d -> {
            d.setItemStack(item);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTeleportDuration(2);
            d.setPersistent(false);
            d.setTransformation(new Transformation(new Vector3f(0, 0, 0), new Quaternionf(),
                    new Vector3f(size, size, size), new Quaternionf()));
        });
        TextDisplay tdisp = w.spawn(base.clone().add(0, 2.0, 0), TextDisplay.class, t -> {
            t.text(info);
            t.setBillboard(Display.Billboard.CENTER);
            t.setBackgroundColor(Color.fromARGB(110, 0, 0, 0));
            t.setAlignment(TextDisplay.TextAlignment.CENTER);
            t.setLineWidth(400);
            t.setBrightness(new Display.Brightness(15, 15));
            t.setTeleportDuration(2);
            t.setPersistent(false);
            t.setTransformation(new Transformation(new Vector3f(0, 0, 0), new Quaternionf(),
                    new Vector3f(1.3f, 1.3f, 1.3f), new Quaternionf()));
        });
        activeDisplays.add(idisp);
        activeDisplays.add(tdisp);
        w.playSound(base, Sound.BLOCK_ENCHANTMENT_TABLE_USE, 1f, 1.2f);
        w.playSound(base, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.5f);

        final Particle.DustOptions dust = sword ? RING_DUST : new Particle.DustOptions(Color.fromRGB(170, 70, 255), 1.8f);
        final Particle spark = sword ? Particle.END_ROD : Particle.SOUL_FIRE_FLAME;

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!p.isOnline() || tick >= SHOWCASE_TICKS || !idisp.isValid()) {
                    activeDisplays.remove(idisp);
                    activeDisplays.remove(tdisp);
                    if (idisp.isValid()) idisp.remove();
                    if (tdisp.isValid()) tdisp.remove();
                    cancel();
                    return;
                }
                Location spot = showcaseSpot(p, tick);
                idisp.teleport(spot);
                tdisp.teleport(spot.clone().add(0, 2.0, 0));

                // 環繞光環
                for (int i = 0; i < 18; i++) {
                    double a = tick * 0.12 + i * Math.PI * 2 / 18;
                    double y = Math.sin(a * 2 + tick * 0.1) * 0.5;
                    Location l = spot.clone().add(Math.cos(a) * 1.5, y, Math.sin(a) * 1.5);
                    w.spawnParticle(Particle.DUST, l, 1, 0, 0, 0, 0, dust);
                }
                if (tick % 3 == 0) w.spawnParticle(spark, spot, 3, 0.4, 0.6, 0.4, 0.02);
                tick++;
            }
        }.runTaskTimer(this, 0L, 1L);
    }

    // ---------- 仙劍右鍵技能：萬劍歸宗 ----------
    private static class Blade {
        ItemDisplay disp;
        double lateral, back, height, phase, speed, roll, traveled;
        int id, spawnTick, launchTick, reformState; // reformState: 0 正常 / 1 隱藏待搬移 / 2 已搬移待顯示
        boolean launched, dead;
        Vector pos = new Vector();
        Vector vel = new Vector();
        final Set<UUID> hit = new HashSet<>();
    }

    private Vector horizontalDir(Player p) {
        Vector d = p.getLocation().getDirection().setY(0);
        if (d.lengthSquared() < 1.0E-6) d = new Vector(0, 0, 1);
        return d.normalize();
    }

    // 旋轉讓貼圖的劍尖指向 dir
    private Transformation orient(Vector dir, double roll) {
        Vector3f tip = new Vector3f(TIP_X, TIP_Y, 0).normalize();
        Vector3f to = new Vector3f((float) dir.getX(), (float) dir.getY(), (float) dir.getZ()).normalize();
        Quaternionf q = new Quaternionf().rotationTo(tip, to);
        Quaternionf rollQ = new Quaternionf().fromAxisAngleRad(to, (float) roll);
        rollQ.mul(q);
        return new Transformation(new Vector3f(0, 0, 0), rollQ,
                new Vector3f(SWORD_DISPLAY_SIZE, SWORD_DISPLAY_SIZE, SWORD_DISPLAY_SIZE), new Quaternionf());
    }

    private Transformation hiddenTransform() {
        return new Transformation(new Vector3f(0, 0, 0), new Quaternionf(),
                new Vector3f(0, 0, 0), new Quaternionf());
    }

    // 陣型放在身體兩側偏後上方（像一對劍翼），避免飛劍擋住第一人稱視野
    private void assignFormation(Blade b, ThreadLocalRandom r) {
        double side = r.nextBoolean() ? 1 : -1;
        b.lateral = side * (2.8 + r.nextDouble() * 3.6);
        b.height = 1.6 + r.nextDouble() * 3.4;
        b.back = 0.8 + r.nextDouble() * 2.6;
        b.phase = r.nextDouble() * Math.PI * 2;
        b.speed = 1.8 + r.nextDouble() * 0.6;
        b.roll = r.nextDouble() * Math.PI * 2;
        b.traveled = 0;
        b.hit.clear();
    }

    private void castSwords(Player caster) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        final int pool = Math.min(SWORD_POOL, SWORD_TOTAL);
        final List<Blade> blades = new ArrayList<>();
        for (int i = 0; i < pool; i++) {
            Blade b = new Blade();
            b.id = i;
            assignFormation(b, rnd);
            b.spawnTick = i / 20;
            b.launchTick = SWORD_WINDUP_TICKS + rnd.nextInt(SWORD_LAUNCH_SPREAD_TICKS);
            blades.add(b);
        }
        caster.getWorld().playSound(caster.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 1f, 1.6f);
        caster.getWorld().playSound(caster.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.5f, 1.8f);

        new BukkitRunnable() {
            int tick = 0;
            int tickets = SWORD_TOTAL - pool; // 還能再補射的劍數
            final Map<UUID, Double> dealt = new HashMap<>(); // 本次施放對各目標已造成的傷害

            @Override
            public void run() {
                if (!caster.isOnline() || caster.isDead() || tick > 1500) {
                    cleanup(blades);
                    cancel();
                    return;
                }
                ThreadLocalRandom r = ThreadLocalRandom.current();
                World w = caster.getWorld();
                Location origin = caster.getLocation();
                Location eye = caster.getEyeLocation();
                Vector f = horizontalDir(caster);
                Vector right = f.clone().crossProduct(new Vector(0, 1, 0)).normalize();
                Vector look = eye.getDirection();
                Vector eyeV = eye.toVector();
                java.util.Collection<LivingEntity> cands = null;
                Set<UUID> fxDone = new HashSet<>();
                DamageSource src = DamageSource.builder(DamageType.MAGIC)
                        .withCausingEntity(caster).withDirectEntity(caster).build();
                int alive = 0;

                if (tick <= 12) shockwave(w, origin, tick);
                if (tick >= SWORD_WINDUP_TICKS && tick % 6 == 0) bigSlash(w, eye, look, right);

                for (Blade b : blades) {
                    if (b.dead) continue;
                    alive++;
                    if (tick < b.spawnTick) continue;

                    if (!b.launched) {
                        // 浮在身後的陣型（跟著玩家移動）
                        double bob = Math.sin(tick * 0.2 + b.phase) * 0.12;
                        b.pos = origin.toVector()
                                .add(right.clone().multiply(b.lateral))
                                .subtract(f.clone().multiply(b.back))
                                .add(new Vector(0, b.height + bob, 0));
                        Location l = new Location(w, b.pos.getX(), b.pos.getY(), b.pos.getZ());
                        Vector face = f.clone().add(right.clone().multiply(b.lateral * 0.06)).normalize();

                        if (b.disp == null) {
                            final Transformation tr = orient(face, b.roll);
                            b.disp = w.spawn(l, ItemDisplay.class, d -> {
                                d.setItemStack(createSword());
                                d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
                                d.setBrightness(new Display.Brightness(15, 15));
                                d.setTeleportDuration(3);
                                d.setPersistent(false);
                                d.setTransformation(tr);
                            });
                            activeDisplays.add(b.disp);
                            if (b.id % 4 == 0) w.spawnParticle(Particle.END_ROD, l, 2, 0.1, 0.1, 0.1, 0.02);
                        } else if (b.reformState == 1) {
                            b.disp.setTeleportDuration(0);
                            b.disp.teleport(l);
                            b.reformState = 2;
                        } else if (b.reformState == 2) {
                            b.disp.setTeleportDuration(3);
                            b.disp.setTransformation(orient(face, b.roll));
                            b.disp.teleport(l);
                            b.reformState = 0;
                        } else if ((tick + b.id) % 2 == 0) {
                            b.disp.teleport(l);
                            if ((tick + b.id) % 6 == 0) b.disp.setTransformation(orient(face, b.roll));
                        }

                        if (b.reformState == 0 && tick >= b.launchTick) {
                            // 不規則發射：目標點在前方，左右兩側的劍會往對側偏，形成交錯
                            double tl = -b.lateral * 0.6 + r.nextDouble(-2.5, 2.5);
                            double tv = r.nextDouble(-1.0, 2.5);
                            Vector target = eye.toVector()
                                    .add(look.clone().multiply(SWORD_RANGE))
                                    .add(right.clone().multiply(tl))
                                    .add(new Vector(0, tv, 0));
                            Vector dir = target.subtract(b.pos).normalize();
                            b.vel = dir.clone().multiply(b.speed);
                            b.launched = true;
                            b.disp.setTeleportDuration(1);
                            b.disp.setTransformation(orient(dir, b.roll));
                            if (r.nextInt(12) == 0) {
                                w.playSound(l, Sound.ITEM_TRIDENT_THROW, 0.5f, 1.5f + r.nextFloat() * 0.4f);
                            }
                        }
                        continue;
                    }

                    // 飛行中
                    Vector prev = b.pos.clone();
                    b.pos.add(b.vel);
                    b.traveled += b.speed;
                    Location nl = new Location(w, b.pos.getX(), b.pos.getY(), b.pos.getZ());
                    if (b.traveled > SWORD_RANGE + 2 || !w.getBlockAt(nl).isPassable()) {
                        if (b.id % 4 == 0 && b.pos.distanceSquared(eyeV) > 16) w.spawnParticle(Particle.END_ROD, nl, 2, 0.1, 0.1, 0.1, 0.05);
                        if (tickets > 0) {
                            tickets--;
                            assignFormation(b, r);
                            b.launched = false;
                            b.reformState = 1;
                            b.launchTick = tick + 4 + r.nextInt(SWORD_REFORM_MAX_TICKS + 1);
                            b.disp.setTransformation(hiddenTransform());
                        } else {
                            removeBlade(b);
                        }
                        continue;
                    }
                    b.disp.teleport(nl);

                    // 拖尾光線
                    if ((tick + b.id) % 10 == 0 && b.pos.distanceSquared(eyeV) > 16) {
                        for (int k = 1; k <= 3; k++) {
                            Vector tp = b.pos.clone().subtract(b.vel.clone().multiply(0.45 * k));
                            w.spawnParticle(Particle.DUST, new Location(w, tp.getX(), tp.getY(), tp.getZ()),
                                    1, 0, 0, 0, 0, STREAK);
                        }
                    }

                    if (cands == null) {
                        cands = w.getNearbyLivingEntities(origin, SWORD_RANGE + 6, 12, SWORD_RANGE + 6,
                                en -> en != caster && !(en instanceof ArmorStand) && !en.isDead() && validTarget(en));
                    }
                    Vector mid = prev.clone().add(b.pos).multiply(0.5);
                    for (LivingEntity t : cands) {
                        if (t.isDead() || b.hit.contains(t.getUniqueId())) continue;
                        org.bukkit.util.BoundingBox box = t.getBoundingBox().expand(0.45);
                        if (box.contains(b.pos) || box.contains(mid)) {
                            b.hit.add(t.getUniqueId());
                            double cap = (t instanceof Player) ? SWORD_MAX_DMG_PLAYER : SWORD_MAX_DMG_MOB;
                            double done = dealt.getOrDefault(t.getUniqueId(), 0.0);
                            if (done >= cap) continue; // 這個目標已達本次施放的傷害上限
                            double dmg = Math.min(SWORD_SKILL_DAMAGE, cap - done);
                            dealt.put(t.getUniqueId(), done + dmg);
                            t.setNoDamageTicks(0); // 每把劍都獨立算傷害
                            t.damage(dmg, src);
                            if (fxDone.add(t.getUniqueId())) {
                                Location tl2 = t.getLocation().add(0, t.getHeight() / 2, 0);
                                w.spawnParticle(Particle.SWEEP_ATTACK, tl2, 1, 0.3, 0.3, 0.3, 0);
                                w.spawnParticle(Particle.CRIT, tl2, 8, 0.3, 0.4, 0.3, 0.3);
                            }
                        }
                    }
                }

                if (alive == 0) {
                    cleanup(blades);
                    cancel();
                    return;
                }
                tick++;
            }
        }.runTaskTimer(this, 0L, 1L);
    }

    // 施放瞬間貼地擴散的光環（很淡，不擋視線）
    private void shockwave(World w, Location o, int tick) {
        double rad = 0.5 + tick * 0.9;
        int pts = 28;
        for (int i = 0; i < pts; i++) {
            double a = 2 * Math.PI * i / pts;
            w.spawnParticle(Particle.DUST, o.clone().add(Math.cos(a) * rad, 0.1, Math.sin(a) * rad),
                    1, 0, 0, 0, 0, RING_DUST);
        }
    }

    // 空中橫掃過去的巨大劍氣月牙（每次角度、位置、彎曲方向都不同）
    private void bigSlash(World w, Location eye, Vector look, Vector right) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        Vector lk = look.clone().normalize();
        double tilt = Math.toRadians(r.nextDouble(-80, 80));
        Vector u = right.clone().rotateAroundAxis(lk, tilt);
        Vector wv = lk.clone().crossProduct(u).normalize();
        double radius = r.nextDouble(3.5, 5.5);
        double dist = r.nextDouble(9.0, 14.0);
        double bow = r.nextBoolean() ? 1 : -1;
        Vector center = eye.toVector()
                .add(lk.clone().multiply(dist))
                .add(right.clone().multiply(r.nextDouble(-2.5, 2.5)))
                .add(new Vector(0, r.nextDouble(-1.0, 2.0), 0));

        for (int layer = 0; layer < 2; layer++) {
            double rr = radius * (1 - 0.04 * layer);
            for (int k = 0; k <= 40; k++) {
                double ang = Math.toRadians(-70 + 3.5 * k);
                Vector pt = center.clone()
                        .add(u.clone().multiply(Math.sin(ang) * rr))
                        .add(wv.clone().multiply(bow * (1 - Math.cos(ang)) * rr * 0.6 + layer * 0.12));
                Location l = new Location(w, pt.getX(), pt.getY(), pt.getZ());
                w.spawnParticle(Particle.DUST, l, 1, 0, 0, 0, 0, SLASH_COLORS[layer + 1]);
                if (layer == 1 && k % 6 == 0) w.spawnParticle(Particle.END_ROD, l, 1, 0, 0, 0, 0);
            }
        }
        Location cl = new Location(w, center.getX(), center.getY(), center.getZ());
        w.spawnParticle(Particle.SWEEP_ATTACK, cl, 1, 0, 0, 0, 0);
        w.playSound(cl, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.8f, 0.6f + r.nextFloat() * 0.4f);
    }

    private void removeBlade(Blade b) {
        b.dead = true;
        if (b.disp != null) {
            activeDisplays.remove(b.disp);
            if (b.disp.isValid()) b.disp.remove();
        }
    }

    private void cleanup(List<Blade> blades) {
        for (Blade b : blades) removeBlade(b);
    }
}
