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
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
    // =====================================

    private NamespacedKey scytheKey;
    private NamespacedKey recipeKey;
    private final Map<UUID, Long> lastSwing = new HashMap<>();
    private final Map<UUID, Long> lastZone = new HashMap<>();
    private boolean inFan = false;

    @Override
    public void onEnable() {
        scytheKey = new NamespacedKey(this, "death_scythe");
        recipeKey = new NamespacedKey(this, "death_scythe_recipe");

        ShapedRecipe recipe = new ShapedRecipe(recipeKey, createScythe());
        recipe.shape("GNG", "WSW", "GNG");
        recipe.setIngredient('G', Material.GHAST_TEAR);
        recipe.setIngredient('N', Material.NETHERITE_INGOT);
        recipe.setIngredient('W', Material.WITHER_SKELETON_SKULL);
        recipe.setIngredient('S', Material.NETHER_STAR);
        getServer().addRecipe(recipe);

        getServer().getPluginManager().registerEvents(this, this);
    }

    @Override
    public void onDisable() {
        getServer().removeRecipe(recipeKey);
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
        sender.sendMessage("用法：/deathscythe give [玩家]");
        return true;
    }

    // ---------- 合成表解鎖 ----------
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        e.getPlayer().discoverRecipe(recipeKey);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        lastSwing.remove(e.getPlayer().getUniqueId());
        lastZone.remove(e.getPlayer().getUniqueId());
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
        if (isScythe(p.getInventory().getItemInMainHand())) e.setCancelled(true);
    }

    private void fanAttack(Player p) {
        Location origin = p.getLocation();
        Vector dir = origin.getDirection().setY(0);
        if (dir.lengthSquared() < 1.0E-6) dir = new Vector(0, 0, 1);
        dir.normalize();
        World w = p.getWorld();

        // 特效：沿扇形外緣畫一道弧
        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(150, 60, 220), 1.2f);
        for (double a = -FAN_HALF_ANGLE_DEG; a <= FAN_HALF_ANGLE_DEG; a += 8) {
            Vector v = dir.clone().rotateAroundY(Math.toRadians(a)).multiply(FAN_RANGE);
            w.spawnParticle(Particle.DUST, origin.clone().add(v).add(0, 1.0, 0), 1, 0, 0, 0, 0, dust);
        }
        w.playSound(origin, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1f, 0.8f);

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
            }
        } finally {
            inFan = false;
        }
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
        if (!isScythe(p.getInventory().getItemInMainHand())) return;

        e.setCancelled(true); // 避免鋤頭耕地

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
        caster.getWorld().playSound(fixedCenter, Sound.ENTITY_WITHER_SPAWN, 0.6f, 1.6f);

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

                drawZone(w, c);

                if (tick % 20 == 0) {
                    DamageSource src = DamageSource.builder(DamageType.WITHER)
                            .withCausingEntity(caster).withDirectEntity(caster).build();
                    for (LivingEntity t : w.getNearbyLivingEntities(c, ZONE_RADIUS, 2.5, ZONE_RADIUS,
                            en -> en != caster && !(en instanceof ArmorStand) && !en.isDead() && validTarget(en))) {
                        double dx = t.getLocation().getX() - c.getX();
                        double dz = t.getLocation().getZ() - c.getZ();
                        if (Math.sqrt(dx * dx + dz * dz) > ZONE_RADIUS) continue;
                        t.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, WITHER_EFFECT_TICKS, 0));
                        t.damage(ZONE_EXTRA_DPS, src);
                    }
                }
                tick += 5;
            }
        }.runTaskTimer(this, 0L, 5L);
    }

    private void drawZone(World w, Location c) {
        Particle.DustOptions ring = new Particle.DustOptions(Color.fromRGB(70, 0, 110), 1.6f);
        int points = (int) (2 * Math.PI * ZONE_RADIUS / 0.5);
        for (int i = 0; i < points; i++) {
            double a = 2 * Math.PI * i / points;
            Location l = c.clone().add(Math.cos(a) * ZONE_RADIUS, 0.1, Math.sin(a) * ZONE_RADIUS);
            w.spawnParticle(Particle.DUST, l, 1, 0, 0, 0, 0, ring);
        }
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int i = 0; i < 14; i++) {
            double a = r.nextDouble() * 2 * Math.PI;
            double d = Math.sqrt(r.nextDouble()) * ZONE_RADIUS;
            Location l = c.clone().add(Math.cos(a) * d, 0.1, Math.sin(a) * d);
            w.spawnParticle(r.nextBoolean() ? Particle.SMOKE : Particle.SOUL, l, 1, 0.1, 0.3, 0.1, 0.01);
        }
    }
}
