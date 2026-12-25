package ru.nosmiworld.rtpafk;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class NosmiRtpAfk extends JavaPlugin implements CommandExecutor, TabCompleter, Listener {

    private Economy econ;
    private final Map<UUID, Location> pos1 = new HashMap<>();
    private final Map<UUID, Location> pos2 = new HashMap<>();
    private final Map<UUID, Long> rtpCooldown = new HashMap<>();

    private String afkWorld;
    private int minX, minY, minZ, maxX, maxY, maxZ;
    private boolean hasZone = false;
    private final String GUI_TITLE = color("&8&lВыбор телепортации (РТП)");

    @Override
    public void onEnable() {
        saveDefaultConfig();
        initConfigDefaults();
        setupEconomy();
        loadZone();

        getServer().getPluginManager().registerEvents(this, this);
        Objects.requireNonNull(getCommand("afkbassein")).setExecutor(this);
        Objects.requireNonNull(getCommand("afkbassein")).setTabCompleter(this);
        Objects.requireNonNull(getCommand("rtp")).setExecutor(this);
        Objects.requireNonNull(getCommand("rtp")).setTabCompleter(this);

        Bukkit.getScheduler().runTaskTimer(this, () -> {
            if (!hasZone || afkWorld == null) return;
            World w = Bukkit.getWorld(afkWorld);
            if (w == null) return;

            int minReward = getConfig().getInt("afk.min-reward", 20);
            int maxReward = getConfig().getInt("afk.max-reward", 100);
            String cmdTemplate = getConfig().getString("afk.command", "nosmiki дать %player% %amount%");

            for (Player p : Bukkit.getOnlinePlayers()) {
                if (!p.getWorld().equals(w)) continue;
                Location loc = p.getLocation();
                int x = loc.getBlockX();
                int y = loc.getBlockY();
                int z = loc.getBlockZ();

                if (x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ) {
                    int reward = ThreadLocalRandom.current().nextInt(minReward, maxReward + 1);
                    String cmd = cmdTemplate
                            .replace("%player%", p.getName())
                            .replace("%amount%", String.valueOf(reward));
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
                    p.sendActionBar(color("&6&lАФК-БАССЕЙН &8» &fВы получили &e+" + reward + " носмиков&f!"));
                }
            }
        }, 100L, 100L);
    }

    private void initConfigDefaults() {
        getConfig().addDefault("rtp.world", "world");
        getConfig().addDefault("rtp.cooldown-seconds", 15);
        getConfig().addDefault("rtp.near.max-radius", 1000);
        getConfig().addDefault("rtp.far.max-radius", 3500);
        getConfig().addDefault("rtp.far.cost", 250000.0);
        getConfig().addDefault("rtp.player.cost", 250000.0);
        getConfig().addDefault("rtp.player.min-offset", 30);
        getConfig().addDefault("rtp.player.max-offset", 80);
        getConfig().addDefault("afk.min-reward", 20);
        getConfig().addDefault("afk.max-reward", 100);
        getConfig().addDefault("afk.command", "nosmiki дать %player% %amount%");
        getConfig().options().copyDefaults(true);
        saveConfig();
    }

    private boolean setupEconomy() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) return false;
        RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp == null) return false;
        econ = rsp.getProvider();
        return econ != null;
    }

    private void loadZone() {
        if (!getConfig().contains("afk.zone.world")) {
            hasZone = false;
            return;
        }
        afkWorld = getConfig().getString("afk.zone.world");
        minX = getConfig().getInt("afk.zone.minX");
        minY = getConfig().getInt("afk.zone.minY");
        minZ = getConfig().getInt("afk.zone.minZ");
        maxX = getConfig().getInt("afk.zone.maxX");
        maxY = getConfig().getInt("afk.zone.maxY");
        maxZ = getConfig().getInt("afk.zone.maxZ");
        hasZone = true;
    }

    private void openRtpMenu(Player p) {
        Inventory inv = Bukkit.createInventory(null, 54, GUI_TITLE);

        ItemStack glass = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
        ItemMeta gm = glass.getItemMeta();
        if (gm != null) {
            gm.setDisplayName(" ");
            glass.setItemMeta(gm);
        }
        for (int i = 0; i < 54; i++) inv.setItem(i, glass);

        // Карточка 1: Ближняя (слоты 9..11, 18..20, 27..29 -> CMD 1001..1009)
        int[] nearSlots = {9, 10, 11, 18, 19, 20, 27, 28, 29};
        for (int i = 0; i < 9; i++) {
            inv.setItem(nearSlots[i], createCardPiece(1001 + i, "&a&lБЛИЖНЯЯ ТЕЛЕПОРТАЦИЯ",
                    List.of("&7Радиус: &fдо 1,000 блоков", "&7Цена: &aБесплатно", "", "&eНажмите, чтобы телепортироваться!")));
        }

        // Карточка 2: Дальняя (слоты 12..14, 21..23, 30..32 -> CMD 1010..1018)
        int[] farSlots = {12, 13, 14, 21, 22, 23, 30, 31, 32};
        for (int i = 0; i < 9; i++) {
            inv.setItem(farSlots[i], createCardPiece(1010 + i, "&5&lДАЛЬНЯЯ ТЕЛЕПОРТАЦИЯ",
                    List.of("&7Радиус: &fдо 3,500 блоков", "&7Цена: &6250,000$", "", "&eНажмите, чтобы телепортироваться!")));
        }

        // Карточка 3: Рядом с игроком (слоты 15..17, 24..26, 33..35 -> CMD 1019..1027)
        int[] playerSlots = {15, 16, 17, 24, 25, 26, 33, 34, 35};
        for (int i = 0; i < 9; i++) {
            inv.setItem(playerSlots[i], createCardPiece(1019 + i, "&6&lРЯДОМ С ИГРОКОМ",
                    List.of("&7Дистанция: &f30–80 блоков от игрока", "&7Цена: &6250,000$", "", "&eНажмите, чтобы телепортироваться!")));
        }

        p.openInventory(inv);
    }

    private ItemStack createCardPiece(int cmd, String name, List<String> lore) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setCustomModelData(cmd);
            meta.setDisplayName(color(name));
            List<String> coloredLore = new ArrayList<>();
            for (String line : lore) coloredLore.add(color(line));
            meta.setLore(coloredLore);
            item.setItemMeta(meta);
        }
        return item;
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent e) {
        if (!e.getView().getTitle().equals(GUI_TITLE)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        ItemStack clicked = e.getCurrentItem();
        if (clicked == null || clicked.getType() != Material.PAPER || !clicked.hasItemMeta()) return;
        ItemMeta meta = clicked.getItemMeta();
        if (!meta.hasCustomModelData()) return;

        int cmd = meta.getCustomModelData();
        p.closeInventory();
        if (cmd >= 1001 && cmd <= 1009) {
            executeRtp(p, "near");
        } else if (cmd >= 1010 && cmd <= 1018) {
            executeRtp(p, "far");
        } else if (cmd >= 1019 && cmd <= 1027) {
            executeRtp(p, "player");
        }
    }
    private ItemStack getWand() {
        ItemStack wand = new ItemStack(Material.BLAZE_ROD);
        ItemMeta meta = wand.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(color("&6&lТопорик АФК-бассейна"));
            meta.setLore(List.of(
                    color("&7ЛКМ по блоку — Точка 1"),
                    color("&7ПКМ по блоку — Точка 2"),
                    color("&eДалее введи: /afkbassein set")
            ));
            wand.setItemMeta(meta);
        }
        return wand;
    }

    @EventHandler
    public void onWandClick(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (!p.hasPermission("nosmi.afkbassein.admin")) return;
        ItemStack item = e.getItem();
        if (item == null || item.getType() != Material.BLAZE_ROD || !item.hasItemMeta()) return;
        if (!color("&6&lТопорик АФК-бассейна").equals(item.getItemMeta().getDisplayName())) return;
        if (e.getClickedBlock() == null) return;

        e.setCancelled(true);
        Location loc = e.getClickedBlock().getLocation();
        if (e.getAction() == Action.LEFT_CLICK_BLOCK) {
            pos1.put(p.getUniqueId(), loc);
            p.sendMessage(color("&6[АФК] &fТочка 1 установлена: &e" + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ()));
        } else if (e.getAction() == Action.RIGHT_CLICK_BLOCK) {
            pos2.put(p.getUniqueId(), loc);
            p.sendMessage(color("&6[АФК] &fТочка 2 установлена: &e" + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ()));
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Только для игроков.");
            return true;
        }

        if (command.getName().equalsIgnoreCase("afkbassein")) {
            if (args.length == 0) {
                p.sendMessage(color("&6/afkbassein wand &7- получить выделялку"));
                p.sendMessage(color("&6/afkbassein set &7- сохранить зону бассейна"));
                p.sendMessage(color("&6/afkbassein min <число> &7- минимум носмиков (сейчас: " + getConfig().getInt("afk.min-reward") + ")"));
                p.sendMessage(color("&6/afkbassein max <число> &7- максимум носмиков (сейчас: " + getConfig().getInt("afk.max-reward") + ")"));
                return true;
            }
            switch (args[0].toLowerCase()) {
                case "wand" -> {
                    p.getInventory().addItem(getWand());
                    p.sendMessage(color("&6[АФК] &fВы получили инструмент. Выделите 2 угла ЛКМ и ПКМ, затем введите &e/afkbassein set"));
                }
                case "set" -> {
                    Location l1 = pos1.get(p.getUniqueId());
                    Location l2 = pos2.get(p.getUniqueId());
                    if (l1 == null || l2 == null || !Objects.equals(l1.getWorld(), l2.getWorld())) {
                        p.sendMessage(color("&c[АФК] Сначала выделите обе точки в одном мире!"));
                        return true;
                    }
                    getConfig().set("afk.zone.world", l1.getWorld().getName());
                    getConfig().set("afk.zone.minX", Math.min(l1.getBlockX(), l2.getBlockX()));
                    getConfig().set("afk.zone.minY", Math.min(l1.getBlockY(), l2.getBlockY()));
                    getConfig().set("afk.zone.minZ", Math.min(l1.getBlockZ(), l2.getBlockZ()));
                    getConfig().set("afk.zone.maxX", Math.max(l1.getBlockX(), l2.getBlockX()));
                    getConfig().set("afk.zone.maxY", Math.max(l1.getBlockY(), l2.getBlockY()));
                    getConfig().set("afk.zone.maxZ", Math.max(l1.getBlockZ(), l2.getBlockZ()));
                    saveConfig();
                    loadZone();
                    p.sendMessage(color("&a[АФК] Зона АФК-бассейна успешно сохранена!"));
                }
                case "min" -> {
                    if (args.length < 2) return true;
                    int val = Integer.parseInt(args[1]);
                    getConfig().set("afk.min-reward", val);
                    saveConfig();
                    p.sendMessage(color("&a[АФК] Минимальная награда: &e" + val + " носмиков"));
                }
                case "max" -> {
                    if (args.length < 2) return true;
                    int val = Integer.parseInt(args[1]);
                    getConfig().set("afk.max-reward", val);
                    saveConfig();
                    p.sendMessage(color("&a[АФК] Максимальная награда: &e" + val + " носмиков"));
                }
            }
            return true;
        }

        if (command.getName().equalsIgnoreCase("rtp")) {
            if (args.length == 0) {
                openRtpMenu(p);
                return true;
            }
            executeRtp(p, args[0].toLowerCase());
            return true;
        }
        return true;
    }

    private void executeRtp(Player p, String mode) {
        if (econ == null) setupEconomy();

        long now = System.currentTimeMillis();
        int cd = getConfig().getInt("rtp.cooldown-seconds", 15);
        if (!p.hasPermission("nosmi.rtp.bypass") && rtpCooldown.containsKey(p.getUniqueId())) {
            long left = (rtpCooldown.get(p.getUniqueId()) - now) / 1000;
            if (left > 0) {
                p.sendMessage(color("&c[РТП] Подождите ещё &e" + left + " сек. &cперед следующей телепортацией!"));
                return;
            }
        }

        World targetWorld = Bukkit.getWorld(getConfig().getString("rtp.world", "world"));
        if (targetWorld == null) {
            p.sendMessage(color("&c[РТП] Мир выживания не найден!"));
            return;
        }

        switch (mode) {
            case "near", "default" -> {
                int radius = getConfig().getInt("rtp.near.max-radius", 1000);
                Location safe = findSafeLocation(targetWorld, 0, 0, 100, radius);
                if (safe == null) {
                    p.sendMessage(color("&c[РТП] Не удалось найти безопасное место, попробуйте ещё раз."));
                    return;
                }
                p.teleport(safe);
                rtpCooldown.put(p.getUniqueId(), now + cd * 1000L);
                p.sendMessage(color("&6[РТП] &fВы телепортированы (Ближняя): &e" + safe.getBlockX() + ", " + safe.getBlockY() + ", " + safe.getBlockZ()));
            }
            case "far" -> {
                if (econ == null) {
                    p.sendMessage(color("&c[РТП] Экономика Vault не подключена на сервере!"));
                    return;
                }
                double cost = getConfig().getDouble("rtp.far.cost", 250000.0);
                if (!econ.has(p, cost)) {
                    p.sendMessage(color("&c[РТП] Недостаточно средств! Дальняя телепортация стоит &e250,000$&c."));
                    return;
                }
                int radius = getConfig().getInt("rtp.far.max-radius", 3500);
                Location safe = findSafeLocation(targetWorld, 0, 0, 1500, radius);
                if (safe == null) {
                    p.sendMessage(color("&c[РТП] Не удалось найти безопасное место, деньги не списаны."));
                    return;
                }
                econ.withdrawPlayer(p, cost);
                p.teleport(safe);
                rtpCooldown.put(p.getUniqueId(), now + cd * 1000L);
                p.sendMessage(color("&6[РТП] &fВы телепортированы (Дальняя) за &e250,000$&f: &e" + safe.getBlockX() + ", " + safe.getBlockY() + ", " + safe.getBlockZ()));
            }
            case "player" -> {
                if (econ == null) {
                    p.sendMessage(color("&c[РТП] Экономика Vault не подключена на сервере!"));
                    return;
                }
                double cost = getConfig().getDouble("rtp.player.cost", 250000.0);
                if (!econ.has(p, cost)) {
                    p.sendMessage(color("&c[РТП] Недостаточно средств! Телепортация к игроку стоит &e250,000$&c."));
                    return;
                }
                List<Player> candidates = new ArrayList<>();
                for (Player online : targetWorld.getPlayers()) {
                    if (!online.equals(p) && online.getGameMode() == GameMode.SURVIVAL) {
                        candidates.add(online);
                    }
                }
                if (candidates.isEmpty()) {
                    p.sendMessage(color("&c[РТП] В мире выживания сейчас нет подходящих игроков!"));
                    return;
                }
                Player target = candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
                int minOff = getConfig().getInt("rtp.player.min-offset", 30);
                int maxOff = getConfig().getInt("rtp.player.max-offset", 80);
                Location safe = findSafeLocation(targetWorld, target.getLocation().getBlockX(), target.getLocation().getBlockZ(), minOff, maxOff);
                if (safe == null) {
                    p.sendMessage(color("&c[РТП] Не удалось подобрать безопасную точку рядом с игроком, деньги не списаны."));
                    return;
                }
                econ.withdrawPlayer(p, cost);
                p.teleport(safe);
                rtpCooldown.put(p.getUniqueId(), now + cd * 1000L);
                p.sendMessage(color("&6[РТП] &fВы телепортированы рядом с игроком за &e250,000$&f: &e" + safe.getBlockX() + ", " + safe.getBlockY() + ", " + safe.getBlockZ()));
            }
            default -> openRtpMenu(p);
        }
    }

    private Location findSafeLocation(World world, int centerX, int centerZ, int minRadius, int maxRadius) {
        ThreadLocalRandom rand = ThreadLocalRandom.current();
        for (int i = 0; i < 25; i++) {
            double angle = rand.nextDouble() * 2 * Math.PI;
            int dist = rand.nextInt(minRadius, maxRadius + 1);
            int x = centerX + (int) (Math.cos(angle) * dist);
            int z = centerZ + (int) (Math.sin(angle) * dist);

            Block highest = world.getHighestBlockAt(x, z);
            Material mat = highest.getType();
            if (mat.isSolid() && mat != Material.LAVA && mat != Material.WATER && mat != Material.MAGMA_BLOCK && mat != Material.CACTUS) {
                return new Location(world, x + 0.5, highest.getY() + 1.0, z + 0.5);
            }
        }
        return null;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (command.getName().equalsIgnoreCase("afkbassein") && args.length == 1) {
            return List.of("wand", "set", "min", "max");
        }
        if (command.getName().equalsIgnoreCase("rtp") && args.length == 1) {
            return List.of("near", "far", "player");
        }
        return Collections.emptyList();
    }

    private String color(String s) {
        return ChatColor.translateAlternateColorCodes('&', s);
    }
}
