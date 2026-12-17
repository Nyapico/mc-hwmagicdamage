package net.studiodom.hwmagicdamage;

import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.skills.SkillCaster;
import io.lumine.mythic.bukkit.events.MythicDamageEvent;
import io.lumine.mythic.lib.api.player.MMOPlayerData;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * MythicMobs の damage メカニックで当てた魔法スキルに、唱えたプレイヤーの MythicLib 能力値（magic-damage）を乗せる。
 * スキル側は damage{a=12;tags=HW_MAGIC} のように tags で目印を付ける（独自の element は MythicMobs 有料版専用で、無料版では黙って無視される）。
 */
public final class HwMagicDamage extends JavaPlugin implements Listener {

    private final Set<String> tags = new HashSet<>();
    private List<String> stats = List.of();
    private double maxBonusPercent;
    private boolean debug;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadSettings();
        getServer().getPluginManager().registerEvents(this, this);
    }

    private void loadSettings() {
        reloadConfig();
        tags.clear();
        for (String e : getConfig().getStringList("tags")) tags.add(e.toUpperCase(Locale.ROOT));
        stats = getConfig().getStringList("stats");
        maxBonusPercent = getConfig().getDouble("max-bonus-percent", 0);
        debug = getConfig().getBoolean("debug", false);
        getLogger().info("tags=" + tags + " stats=" + stats + " max-bonus-percent=" + maxBonusPercent);
    }

    // MythicMobs 自身がこのイベントを受けて実際のダメージを与えるので、それより先（LOWEST）に書き換える。HIGH だと効かない（試験台で確認）
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onMythicDamage(MythicDamageEvent event) {
        String tag = matchedTag(event.getDamageMetadata().getTags());
        if (tag == null) return;

        SkillCaster caster = event.getCaster();
        if (caster == null) return;
        AbstractEntity casterEntity = caster.getEntity();
        if (casterEntity == null) return;
        Entity bukkit = casterEntity.getBukkitEntity();
        if (!(bukkit instanceof Player player)) return;

        double bonus = 0;
        try {
            MMOPlayerData data = MMOPlayerData.get(player.getUniqueId());
            for (String stat : stats) bonus += data.getStatMap().getStat(stat);
        } catch (RuntimeException ex) {
            // MythicLib のデータがまだ読まれていない等。元のダメージのまま通す
            return;
        }
        if (maxBonusPercent > 0) bonus = Math.min(bonus, maxBonusPercent);
        if (bonus <= 0) return;

        double before = event.getDamage();
        double after = before * (1 + bonus / 100.0);
        event.setDamage(after);
        if (debug) {
            getLogger().info(String.format(Locale.ROOT, "%s %s +%.1f%%: %.2f -> %.2f",
                    player.getName(), tag, bonus, before, after));
        }
    }

    /** 目印の tag（damage{...;tags=HW_MAGIC}）を探す。独自の element は MythicMobs の有料版でしか使えない */
    private String matchedTag(Collection<String> tags) {
        if (tags == null) return null;
        for (String t : tags) {
            if (t != null && this.tags.contains(t.toUpperCase(Locale.ROOT))) return t;
        }
        return null;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            loadSettings();
            sender.sendMessage("HwMagicDamage: 設定を読み直しました");
            return true;
        }
        return false;
    }
}
